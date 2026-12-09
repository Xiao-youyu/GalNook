using System;
using System.Collections.Generic;
using System.IO;
using System.Linq;
using System.Threading.Tasks;
using Avalonia;
using Avalonia.Controls;
using Avalonia.Interactivity;
using Avalonia.Layout;
using Avalonia.Markup.Xaml;
using Avalonia.Media;
using Avalonia.Threading;
using GalNook.Core;
using GalNook.Data;

namespace GalNook.Ui;

public partial class DetailView : UserControl
{
    public event Action BackRequest;

    private readonly NextMoeClient _nextMoe = new();
    private readonly WalkthroughClient _walkthrough = new();
    private readonly SearchGalClient _searchGal;

    public WorkSummary Detail { get; private set; }

    private TextBlock _title; private TextBlock _titleAlt; private Image _cover;
    private TextBlock _ratingText; private TextBlock _ratingSub; private TextBlock _ratingScale;
    private Border _ratingCard; private TextBlock _meta;
    private StackPanel _overview; private WrapPanel _charPanel; private TextBlock _charStatus;
    private StackPanel _galleryPanel;
    private readonly List<NextMoeClient.Screenshot> _galleryShots = new();
    private string _galleryWorkId; private string _galleryCursor; private bool _galleryLoading;
    private StackPanel _walkPanel; private Button _back;
    private Button _favBtn; private TextBlock _favIcon; private TextBlock _favLabel;
    private Dictionary<string, WalkthroughChart> _chartCache = new();

    public DetailView()
    {
        _searchGal = new SearchGalClient(SettingsService.I.SearchGalBase);
        AvaloniaXamlLoader.Load(this);
        _title = this.FindControl<TextBlock>("TitleText");
        _titleAlt = this.FindControl<TextBlock>("TitleAlt");
        _cover = this.FindControl<Image>("Cover");
        _ratingText = this.FindControl<TextBlock>("RatingText");
        _ratingSub = this.FindControl<TextBlock>("RatingSub");
        _ratingScale = this.FindControl<TextBlock>("RatingScale");
        _ratingCard = this.FindControl<Border>("RatingCard");
        _meta = this.FindControl<TextBlock>("MetaText");
        _overview = this.FindControl<StackPanel>("OverviewPanel");
        _charPanel = this.FindControl<WrapPanel>("CharPanel");
        _charStatus = this.FindControl<TextBlock>("CharStatus");
        _walkPanel = this.FindControl<StackPanel>("WalkPanel");
        _galleryPanel = this.FindControl<StackPanel>("GalleryPanel");
        _back = this.FindControl<Button>("BackBtn");
        _favBtn = this.FindControl<Button>("FavBtn");
        _favIcon = this.FindControl<TextBlock>("FavIcon");
        _favLabel = this.FindControl<TextBlock>("FavLabel");
    }

    public void Open(WorkSummary w)
    {
        Detail = w;
        _title.Text = w.DisplayTitle;
        _titleAlt.Text = string.IsNullOrEmpty(w.TitleZh) ? w.Title : w.Title;
        _cover.Source = null;
        _ratingCard.IsVisible = false;
        _meta.Text = string.Join(" · ", new[] { w.Company, w.ReleaseDate }.Where(x => !string.IsNullOrEmpty(x)));
        _overview.Children.Clear();
        _charPanel.Children.Clear();
        _walkPanel.Children.Clear();
        _charStatus.Text = "正在加载角色…";
        _overview.Children.Add(new TextBlock { Text = "正在加载详情（NextMoe 首次可能较慢）…", Foreground = Brushes.Gray });
        RefreshFav(w.Id);
        LinesPreloader.Warm(w, _searchGal);
        LoadWalkthrough(w);
        ResetGallery(w);

        _ = Task.Run(async () =>
        {
            // 详情缓存（vc-Win 1.0.5）：NextMoe view=full 单次 2–5 秒，重复点开同一作品
            // 直接吃本地缓存秒进；未命中才发网络请求，成功后写回缓存（7 天过期）。
            var cached = DetailCache.Get(w.Id);
            if (cached != null)
            {
                Dispatcher.UIThread.Post(() =>
                {
                    if (Detail != w) return;
                    BuildOverview(cached, null);
                    BuildCharacters(cached.Characters, null);
                });
                return;
            }

            WorkDetail d = null;
            string error = null;
            try { d = _nextMoe.WorkDetail(w.Id, nsfw: SettingsService.I.R18); }
            catch (Exception ex) { error = ex.Message; }
            if (d != null) DetailCache.Put(w.Id, d);
            Dispatcher.UIThread.Post(() =>
            {
                if (Detail != w) return;
                BuildOverview(d, error);
            });

            List<Character> chars = new();
            string charErr = null;
            try { chars = _nextMoe.Characters(w.Id, nsfw: SettingsService.I.R18); }
            catch (Exception ex) { charErr = ex.Message; }
            Dispatcher.UIThread.Post(() =>
            {
                if (Detail != w) return;
                BuildCharacters(chars, charErr);
            });
        });

        var coverUrl = w.CoverUrl;
        _ = Task.Run(async () =>
        {
            var bmp = await ImageCache.I.GetAsync(coverUrl);
            if (bmp != null) Dispatcher.UIThread.Post(() => { if (Detail == w) _cover.Source = bmp; });
        });
    }

    private void OnFav(object s, RoutedEventArgs e)
    {
        if (Detail == null) return;
        FavoritesService.I.Toggle(Detail);
        RefreshFav(Detail.Id);
    }

    private void RefreshFav(string id)
    {
        bool fav = FavoritesService.I.IsFav(id);
        _favLabel.Text = fav ? "已收藏" : "收藏";
        _favIcon.Text = fav ? "\uE735" : "\uE734";
        _favIcon.Foreground = fav ? new SolidColorBrush(Color.FromRgb(0xE8, 0xA3, 0x1D)) : null;
    }

    private void OnBack(object s, RoutedEventArgs e) => BackRequest?.Invoke();

    private void OnLines(object s, RoutedEventArgs e)
    {
        OverlayService.Show(new DownloadLinesWindow(Detail, _searchGal));
    }

    private void OnPush(object s, RoutedEventArgs e)
    {
        OverlayService.Show(new PushToDeviceWindow(Detail));
    }

    private void BuildOverview(WorkDetail d, string error)
    {
        _overview.Children.Clear();
        if (d == null)
        {
            _overview.Children.Add(new TextBlock
            {
                Text = string.IsNullOrEmpty(error) ? "NextMoe 没有收录这部作品的详情。" : "详情加载失败：" + error,
                Foreground = string.IsNullOrEmpty(error) ? Brushes.Gray : new SolidColorBrush(Color.FromRgb(0xBA, 0x1A, 0x1A)),
                TextWrapping = TextWrapping.Wrap,
            });
            return;
        }

        var rating = d.Summary?.Best ?? Detail?.Best;
        if (rating != null)
        {
            _ratingText.Text = rating.Display;
            _ratingScale.Text = rating.ScaleLabel;
            _ratingSub.Text = rating.SourceLabel + (rating.Votes > 0 ? " · " + rating.Votes + " 人评分" : "");
            _ratingCard.IsVisible = true;
        }

        if (!string.IsNullOrEmpty(d.Intro))
        {
            _overview.Children.Add(new TextBlock { Text = "简介", FontWeight = FontWeight.SemiBold, Margin = new Thickness(0, 0, 0, 8) });
            _overview.Children.Add(new SelectableTextBlock { Text = d.Intro, TextWrapping = TextWrapping.Wrap });
        }

        if (d.Tags.Count > 0)
        {
            _overview.Children.Add(new TextBlock { Text = "标签", FontWeight = FontWeight.SemiBold, Margin = new Thickness(0, 16, 0, 8) });
            var wp = new WrapPanel();
            foreach (var t in d.Tags)
                wp.Children.Add(new Border
                {
                    Background = new SolidColorBrush(Color.FromRgb(0xE9, 0xF2, 0xDE)),
                    CornerRadius = new Avalonia.CornerRadius(999),
                    Padding = new Thickness(11, 5),
                    Margin = new Thickness(0, 0, 8, 8),
                    Child = new TextBlock { Text = t.Name + (t.IsSexual ? " ·R" : ""), FontSize = 12, Foreground = new SolidColorBrush(Color.FromRgb(0x2A, 0x4D, 0x18)) },
                });
            _overview.Children.Add(wp);
        }

        if (d.Companies.Count > 0)
        {
            _overview.Children.Add(new TextBlock { Text = "会社", FontWeight = FontWeight.SemiBold, Margin = new Thickness(0, 16, 0, 8) });
            foreach (var c in d.Companies)
                _overview.Children.Add(new TextBlock
                {
                    Text = c.Name + (string.IsNullOrEmpty(c.Role) ? "" : " · " + c.Role),
                    FontSize = 12,
                    Classes = { "muted" },
                });
        }

        if (d.Relations.Count > 0)
        {
            _overview.Children.Add(new TextBlock { Text = "关联作品", FontWeight = FontWeight.SemiBold, Margin = new Thickness(0, 16, 0, 8) });
            var wp = new WrapPanel();
            foreach (var r in d.Relations.Take(12))
            {
                var b = new Border
                {
                    Classes = { "companychip" },
                    Child = new StackPanel
                    {
                        Children =
                        {
                            new TextBlock { Text = r.Title, FontWeight = FontWeight.Medium, FontSize = 12, TextTrimming = TextTrimming.CharacterEllipsis },
                            new TextBlock { Text = r.RelationType, FontSize = 11, Classes = { "muted" } },
                        },
                    },
                };
                var summary = new WorkSummary { Id = r.WorkId, Title = r.Title, TitleZh = r.Title, CoverUrl = r.CoverUrl };
                b.PointerReleased += (_, __) => Open(summary);
                wp.Children.Add(b);
            }
            _overview.Children.Add(wp);
        }
    }

    private void BuildCharacters(List<Character> chars, string error)
    {
        _charPanel.Children.Clear();
        if (chars == null || chars.Count == 0)
        {
            _charStatus.Text = error != null ? "角色加载失败：" + error + "（可以切走再切回角色页重试）" : "暂无角色数据。";
            return;
        }
        _charStatus.Text = null;
        foreach (var c in chars)
        {
            var img = new Image { Width = 132, Height = 172, Stretch = Stretch.UniformToFill };
            var border = new Border
            {
                Child = img,
                CornerRadius = new Avalonia.CornerRadius(14),
                ClipToBounds = true,
                Background = new SolidColorBrush(Color.FromRgb(0xE6, 0xE9, 0xDD)),
                Width = 132, Height = 172,
                BorderBrush = new Avalonia.Media.Immutable.ImmutableSolidColorBrush(Color.FromRgb(0xDD, 0xE3, 0xD0)),
                BorderThickness = new Thickness(1),
            };
            var card = new StackPanel { Children = { border } };
            card.Children.Add(new TextBlock { Text = c.Name, FontSize = 12, FontWeight = FontWeight.Medium, Margin = new Thickness(2, 8, 0, 0), TextTrimming = TextTrimming.CharacterEllipsis });
            if (c.Cvs.Count > 0)
                card.Children.Add(new TextBlock { Text = "CV " + c.Cvs[0], FontSize = 11, Classes = { "muted" }, TextTrimming = TextTrimming.CharacterEllipsis, Margin = new Thickness(2, 2, 0, 0) });
            var wrap = new Border { Child = card, Width = 132, Margin = new Thickness(0, 0, 16, 16), Background = Brushes.Transparent, CornerRadius = new Avalonia.CornerRadius(12) };
            wrap.PointerReleased += (_, __) =>
            {
                OverlayService.Show(new CharacterWindow(c, Detail?.DisplayTitle));
            };
            _charPanel.Children.Add(wrap);
            _ = Task.Run(async () =>
            {
                var bmp = await ImageCache.I.GetAsync(c.ImageUrl ?? c.BustUrl);
                if (bmp != null) Dispatcher.UIThread.Post(() => img.Source = bmp);
            });
        }
    }

    private void LoadWalkthrough(WorkSummary w)
    {
        _walkPanel.Children.Clear();
        var status = new TextBlock { Text = "正在加载攻略路线（接口较慢，4–30 秒）…", Classes = { "muted" }, Margin = new Thickness(0, 0, 0, 10) };
        _walkPanel.Children.Add(status);
        bool nsfw = SettingsService.I.R18;
        _ = Task.Run(async () =>
        {
            List<WalkthroughSummary> list = new();
            string error = null;
            try { list = _walkthrough.List(w.Id, nsfw: nsfw); }
            catch (Exception ex) { error = ex.Message ?? ex.GetType().Name; }
            Dispatcher.UIThread.Post(() =>
            {
                if (Detail != w) return;
                RenderWalkthroughList(w, list, error, nsfw);
            });
        });
    }

    private void RenderWalkthroughList(WorkSummary w, List<WalkthroughSummary> list, string error, bool nsfw)
    {
        _walkPanel.Children.Clear();
        if (list.Count == 0)
        {
            _walkPanel.Children.Add(new TextBlock
            {
                Text = string.IsNullOrEmpty(error)
                    ? "NextMoe 没有收录这部作品的攻略路线。"
                    : "攻略加载失败：" + error + "\n\nNextMoe 攻略接口较慢且偶发失败，可以点下面的按钮重试。",
                TextWrapping = TextWrapping.Wrap,
                Classes = { "muted" },
            });
            var retry = new Button { Content = "重试", Classes = { "tonal" }, Margin = new Thickness(0, 10, 0, 0), HorizontalAlignment = HorizontalAlignment.Left };
            retry.Click += (_, __) => LoadWalkthrough(w);
            _walkPanel.Children.Add(retry);
            return;
        }
        _walkPanel.Children.Add(new TextBlock { Text = list.Count + " 份攻略 · 点击展开", Classes = { "muted" }, Margin = new Thickness(0, 0, 0, 10) });
        foreach (var s in list)
        {
            var captured = s;
            var head = new StackPanel();
            var title = "攻略 · " + (s.Source ?? "来源未知") + (string.IsNullOrEmpty(s.Lang) ? "" : " · " + s.Lang);
            head.Children.Add(new TextBlock { Text = title, FontWeight = FontWeight.SemiBold });
            head.Children.Add(new TextBlock { Text = s.SegmentCount + " 段 · " + s.EndingCount + " 个结局" + (s.Characters.Count > 0 ? " · " + string.Join("/", s.Characters.Take(4).Select(cc => cc.Name)) : ""), FontSize = 11, Classes = { "muted" } });
            var body = new StackPanel { Margin = new Thickness(4, 8, 0, 4), IsVisible = false };
            var exp = new Expander { Classes = { "group" }, Header = head, Content = body, IsExpanded = false, Margin = new Thickness(0, 0, 0, 8) };
            exp.Expanded += (_, __) =>
            {
                body.IsVisible = true;
                LoadChart(captured, body, nsfw);
            };
            exp.Collapsed += (_, __) => body.IsVisible = false;
            _walkPanel.Children.Add(exp);
        }
    }

    private void LoadChart(WalkthroughSummary s, StackPanel body, bool nsfw)
    {
        if (body.Children.Count > 0)
        {
            if (body.Children[0] is TextBlock tb && tb.Text == "加载失败") body.Children.Clear();
            else return; // 已加载过
        }
        body.Children.Clear();
        if (_chartCache.TryGetValue(s.Id, out var cached)) { RenderChart(cached, body); return; }
        body.Children.Add(new TextBlock { Text = "正在拉取攻略正文…" });
        var work = Detail;
        _ = Task.Run(async () =>
        {
            WalkthroughChart chart = null;
            string error = null;
            try { chart = _walkthrough.Chart(s.Id, nsfw: nsfw); }
            catch (Exception ex) { error = ex.Message ?? ex.GetType().Name; }
            Dispatcher.UIThread.Post(() =>
            {
                if (Detail != work) return;
                body.Children.Clear();
                if (chart == null) { body.Children.Add(new TextBlock { Text = "加载失败：" + error, Classes = { "muted" } }); return; }
                _chartCache[s.Id] = chart;
                RenderChart(chart, body);
            });
        });
    }

    private void RenderChart(WalkthroughChart chart, StackPanel body)
    {
        var endings = chart.Endings.ToDictionary(x => x.Key ?? "", x => x.Name ?? x.Key ?? "");
        var green = Color.FromRgb(0x35, 0x71, 0x1F);
        var greenBg = Color.FromRgb(0xE9, 0xF3, 0xDE);
        var amber = Color.FromRgb(0x8A, 0x62, 0x0A);
        var amberBg = Color.FromRgb(0xFA, 0xF0, 0xDC);
        var red = Color.FromRgb(0xB3, 0x26, 0x1E);
        var redBg = Color.FromRgb(0xFB, 0xE9, 0xE7);
        var grayBg = Color.FromRgb(0xF1, 0xF3, 0xEC);
        var grayFg = Color.FromRgb(0x44, 0x4A, 0x3D);

        Border Chip(string text, Color bg, Color fg) => new Border
        {
            Background = new SolidColorBrush(bg),
            CornerRadius = new CornerRadius(9),
            Padding = new Thickness(10, 3),
            Margin = new Thickness(0, 0, 6, 6),
            Child = new TextBlock { Text = text, FontSize = 11.5, Foreground = new SolidColorBrush(fg) },
        };

        // 结局一览：按结局类型上色的胶囊行（TRUE/女主绿、BAD 红、普通灰），替代原来的纯文字列表
        if (chart.Endings.Count > 0)
        {
            var wrap = new WrapPanel { Margin = new Thickness(0, 0, 0, 4) };
            foreach (var e in chart.Endings)
            {
                var (bg, fg) = e.Type switch
                {
                    EndingType.Bad => (redBg, red),
                    EndingType.TrueEnd => (greenBg, green),
                    EndingType.Heroine => (greenBg, green),
                    _ => (grayBg, grayFg),
                };
                wrap.Children.Add(Chip((e.Name ?? e.Key) + " · " + EndingLabel(e.Type), bg, fg));
            }
            body.Children.Add(new StackPanel
            {
                Children =
                {
                    new TextBlock { Text = "结局一览 · " + chart.Endings.Count + " 个", FontWeight = FontWeight.SemiBold, Margin = new Thickness(0, 2, 0, 8) },
                    wrap,
                },
            });
        }

        int secIndex = 0;
        foreach (var sec in chart.Sections)
        {
            secIndex++;
            var segs = chart.Segments.Where(x => (x.SectionKey ?? "") == (sec.Key ?? "")).ToList();
            var head = new StackPanel { Orientation = Orientation.Horizontal, Spacing = 8, Margin = new Thickness(0, 14, 0, 8) };
            head.Children.Add(new Border
            {
                Background = new SolidColorBrush(greenBg),
                CornerRadius = new CornerRadius(8),
                Padding = new Thickness(9, 2),
                VerticalAlignment = VerticalAlignment.Center,
                Child = new TextBlock { Text = secIndex.ToString(), FontWeight = FontWeight.Bold, FontSize = 12, Foreground = new SolidColorBrush(green) },
            });
            head.Children.Add(new TextBlock
            {
                Text = (sec.Title ?? sec.Key ?? ("章节 " + secIndex)) + (segs.Count > 0 ? " · " + segs.Count + " 段" : ""),
                FontWeight = FontWeight.SemiBold,
                VerticalAlignment = VerticalAlignment.Center,
            });
            body.Children.Add(head);
            foreach (var seg in segs) AddSegment(seg, body);
        }

        void AddSegment(WtSegment seg, StackPanel parent)
        {
            var card = new Border { Classes = { "softcard" }, Margin = new Thickness(0, 0, 0, 8), Padding = new Thickness(12, 10) };
            var sp = new StackPanel { Spacing = 2 };

            // 段头徽标：进入条件 / 前置结局（原来是一行灰字，容易漏看）
            var badges = new WrapPanel { Margin = new Thickness(0, 0, 0, 6) };
            if (!string.IsNullOrEmpty(seg.Condition))
                badges.Children.Add(Chip("条件：" + seg.Condition, amberBg, amber));
            var who = string.Join(" / ", seg.RequiresEndingKeys
                .Select(k => endings.TryGetValue(k, out var en) ? en : k)
                .Where(x => !string.IsNullOrEmpty(x)));
            if (!string.IsNullOrEmpty(who))
                badges.Children.Add(Chip("前置结局：" + who, amberBg, amber));
            if (badges.Children.Count > 0) sp.Children.Add(badges);

            int stepNo = 0;
            foreach (var step in seg.Steps)
            {
                stepNo++;
                if (step.Type == "choice")
                {
                    // 选择支：主色加粗高亮，其余选项单独一行灰字
                    sp.Children.Add(new TextBlock
                    {
                        Text = stepNo + ". 选择：" + step.Text,
                        FontSize = 13,
                        FontWeight = FontWeight.SemiBold,
                        Foreground = new SolidColorBrush(green),
                        TextWrapping = TextWrapping.Wrap,
                        Margin = new Thickness(0, 3, 0, 0),
                    });
                    if (step.Alternatives is { Count: > 1 })
                        sp.Children.Add(new TextBlock
                        {
                            Text = "其他选项：" + string.Join("、", step.Alternatives.Skip(1)),
                            FontSize = 11.5,
                            Classes = { "muted" },
                            TextWrapping = TextWrapping.Wrap,
                            Margin = new Thickness(16, 1, 0, 0),
                        });
                }
                else if (step.Type == "save")
                {
                    // 存档点：琥珀色行内标签，一眼能认出来
                    sp.Children.Add(new Border
                    {
                        Background = new SolidColorBrush(amberBg),
                        CornerRadius = new CornerRadius(6),
                        Padding = new Thickness(8, 3),
                        HorizontalAlignment = HorizontalAlignment.Left,
                        Margin = new Thickness(0, 3, 0, 0),
                        Child = new TextBlock
                        {
                            Text = stepNo + ". 存档点：" + (step.SaveKey ?? step.Text ?? ""),
                            FontSize = 12,
                            Foreground = new SolidColorBrush(amber),
                        },
                    });
                }
                else
                {
                    sp.Children.Add(new TextBlock
                    {
                        Text = stepNo + ". " + (step.Text ?? ""),
                        FontSize = 12.5,
                        TextWrapping = TextWrapping.Wrap,
                        Margin = new Thickness(0, 3, 0, 0),
                    });
                }
                if (!string.IsNullOrEmpty(step.Remark))
                    sp.Children.Add(new TextBlock
                    {
                        Text = "注：" + step.Remark,
                        FontSize = 11,
                        Classes = { "muted" },
                        TextWrapping = TextWrapping.Wrap,
                        Margin = new Thickness(16, 1, 0, 0),
                    });
            }
            card.Child = sp;
            parent.Children.Add(card);
        }
    }

    static string EndingLabel(EndingType t) => t switch
    {
        EndingType.Bad => "BAD",
        EndingType.TrueEnd => "TRUE",
        EndingType.Heroine => "女主",
        _ => "普通",
    };

    // ==================== 画廊（与手机端 vc78 同源数据） ====================

    private void ResetGallery(WorkSummary w)
    {
        _galleryWorkId = w.Id;
        _galleryCursor = null;
        _galleryShots.Clear();
        _galleryPanel.Children.Clear();
        _galleryPanel.Children.Add(new TextBlock { Text = "正在加载画廊…", Classes = { "muted" } });
        _ = LoadGalleryPage(w, null, append: false);
    }

    private async Task LoadGalleryPage(WorkSummary w, string cursor, bool append)
    {
        if (_galleryLoading) return;
        _galleryLoading = true;
        try
        {
            var page = _nextMoe.Screenshots(w.Id, SettingsService.I.R18, cursor);
            if (_galleryWorkId != w.Id) return;
            if (!append) _galleryShots.Clear();
            _galleryShots.AddRange(page.Items);
            _galleryCursor = page.NextCursor;
            var shots = _galleryShots.ToList();
            Dispatcher.UIThread.Post(() => RenderGallery(w, shots));
        }
        catch (Exception e)
        {
            if (_galleryWorkId != w.Id) return;
            string msg = e.Message ?? e.GetType().Name;
            Dispatcher.UIThread.Post(() =>
            {
                _galleryPanel.Children.Clear();
                _galleryPanel.Children.Add(new TextBlock { Text = "画廊加载失败：" + msg, Classes = { "muted" }, TextWrapping = TextWrapping.Wrap });
                var retry = new Button { Content = "重试", Classes = { "tonal" }, Margin = new Thickness(0, 8, 0, 0) };
                retry.Click += (_, __) =>
                {
                    _galleryPanel.Children.Clear();
                    _galleryPanel.Children.Add(new TextBlock { Text = "正在加载画廊…", Classes = { "muted" } });
                    _ = LoadGalleryPage(w, cursor, append);
                };
                _galleryPanel.Children.Add(retry);
            });
        }
        finally { _galleryLoading = false; }
    }

    private void RenderGallery(WorkSummary w, List<NextMoeClient.Screenshot> shots)
    {
        if (_galleryWorkId != w.Id) return;
        _galleryPanel.Children.Clear();
        if (shots.Count == 0)
        {
            _galleryPanel.Children.Add(new TextBlock
            {
                Text = "暂无画廊图片" + (SettingsService.I.R18 ? "" : "（开启 R18 后会包含敏感内容截图）"),
                Classes = { "muted" },
            });
            return;
        }
        _galleryPanel.Children.Add(new TextBlock
        {
            Text = shots.Count + " 张 · Getchu 优先，其次 VNDB" + (SettingsService.I.R18 ? "" : " · 未开启 R18"),
            Classes = { "muted" },
            Margin = new Thickness(0, 0, 0, 10),
        });
        var grid = new Avalonia.Controls.Primitives.UniformGrid { Columns = 2 };
        foreach (var shot in shots) grid.Children.Add(GalleryTile(shot, w));
        _galleryPanel.Children.Add(grid);
        if (_galleryCursor != null)
        {
            var more = new Button { Content = "加载更多", Classes = { "tonal" }, Margin = new Thickness(0, 12, 0, 0), HorizontalAlignment = HorizontalAlignment.Center };
            more.Click += (_, __) =>
            {
                more.IsEnabled = false;
                _ = LoadGalleryPage(w, _galleryCursor, append: true);
            };
            _galleryPanel.Children.Add(more);
        }
    }

    private Border GalleryTile(NextMoeClient.Screenshot shot, WorkSummary w)
    {
        var img = new Image { Stretch = Stretch.UniformToFill };
        var tile = new Border
        {
            Background = new SolidColorBrush(Color.FromRgb(0xF1, 0xF3, 0xEC)),
            CornerRadius = new CornerRadius(12),
            Height = 200,
            Margin = new Thickness(0, 0, 10, 10),
            ClipToBounds = true,
            Child = img,
            Cursor = Avalonia.Input.Cursor.Parse("Hand"),
        };
        tile.PointerReleased += (_, __) =>
            OverlayService.Show(new StickerWindow(new NextMoeClient.Sticker(shot.Url, shot.Url, shot.Url), "画廊", w.DisplayTitle));
        _ = Task.Run(async () =>
        {
            var bmp = await ImageCache.I.GetAsync(shot.Url);
            if (bmp != null) Dispatcher.UIThread.Post(() => { try { img.Source = bmp; } catch { } });
        });
        return tile;
    }

}


/** 详情磁盘缓存：%APPDATA%\GalNook\details\{id}.json，7 天过期。重复点开同一作品秒进。 */
internal static class DetailCache
{
    private static readonly Dictionary<string, WorkDetail> Memory = new();
    private static readonly object Gate = new();
    private static readonly TimeSpan Ttl = TimeSpan.FromDays(7);

    private static string Dir()
    {
        var dir = Path.Combine(
            Environment.GetFolderPath(Environment.SpecialFolder.ApplicationData), "GalNook", "details");
        Directory.CreateDirectory(dir);
        return dir;
    }

    private static string FileFor(string id) => Path.Combine(Dir(), id.Replace("/", "_") + ".json");

    public static WorkDetail Get(string id)
    {
        if (string.IsNullOrEmpty(id)) return null;
        lock (Gate)
        {
            if (Memory.TryGetValue(id, out var m)) return m;
        }
        try
        {
            var file = FileFor(id);
            if (!File.Exists(file)) return null;
            if (DateTimeOffset.UtcNow - File.GetLastWriteTimeUtc(file) > Ttl) { File.Delete(file); return null; }
            var d = System.Text.Json.JsonSerializer.Deserialize<WorkDetail>(File.ReadAllText(file));
            if (d == null) return null;
            lock (Gate) Memory[id] = d;
            return d;
        }
        catch { return null; }
    }

    public static void Put(string id, WorkDetail d)
    {
        if (string.IsNullOrEmpty(id) || d == null) return;
        lock (Gate) Memory[id] = d;
        try
        {
            File.WriteAllText(FileFor(id), System.Text.Json.JsonSerializer.Serialize(
                d, new System.Text.Json.JsonSerializerOptions { Encoder = System.Text.Encodings.Web.JavaScriptEncoder.UnsafeRelaxedJsonEscaping }));
        }
        catch { }
    }
}
