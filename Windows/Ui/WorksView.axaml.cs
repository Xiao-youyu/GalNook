using System;
using System.Collections.Generic;
using System.Linq;
using System.Threading.Tasks;
using Avalonia;
using Avalonia.Controls;
using Avalonia.Controls.Primitives;
using Avalonia.Interactivity;
using Avalonia.Layout;
using Avalonia.Markup.Xaml;
using Avalonia.Media;
using Avalonia.Threading;
using GalNook.Core;
using GalNook.Data;

namespace GalNook.Ui;

public partial class WorksView : UserControl
{
    public event Action<WorkSummary> OpenWorkRequest;

    private readonly NextMoeClient _nextMoe = new();
    private readonly VndbClient _vndb = new();
    private readonly SearchGalClient _searchGal;
    private string _cursor;
    private bool _loading;
    private DispatcherTimer _debounce;
    private int _debounceTick;

    private TextBox _search; private WrapPanel _works; private WrapPanel _companyPanel;
    private TextBlock _status; private Button _more; private StackPanel _companyBlock;
    private ToggleButton _modeWork; private ToggleButton _modeCompany; private ToggleButton _modeFav; private ToggleButton _r18;
    private ComboBox _sort;

    private static readonly (string Key, string Label)[] Sorts =
    {
        ("popularity", "热门"), ("all", "最新"), ("rating_nextmoe", "NextMoe评分"), ("rating_vndb", "VNDB评分"), ("rating_erogamescape", "批评空间"),
    };

    public WorksView()
    {
        _searchGal = new SearchGalClient(SettingsService.I.SearchGalBase);
        AvaloniaXamlLoader.Load(this);
        _search = this.FindControl<TextBox>("SearchBox");
        _works = this.FindControl<WrapPanel>("WorksPanel");
        _companyPanel = this.FindControl<WrapPanel>("CompanyPanel");
        _companyBlock = this.FindControl<StackPanel>("CompanyBlock");
        _status = this.FindControl<TextBlock>("StatusText");
        _more = this.FindControl<Button>("MoreBtn");
        _modeWork = this.FindControl<ToggleButton>("ModeWork");
        _modeCompany = this.FindControl<ToggleButton>("ModeCompany");
        _modeFav = this.FindControl<ToggleButton>("ModeFav");
        _r18 = this.FindControl<ToggleButton>("R18Chip");
        _sort = this.FindControl<ComboBox>("SortBox");
        foreach (var s in Sorts) _sort.Items.Add(s.Label);
        _sort.SelectedIndex = 0;
        _r18.IsChecked = SettingsService.I.R18;
        _search.TextChanged += (_, __) =>
        {
            int tick = ++_debounceTick;
            Task.Delay(500).ContinueWith(_ =>
            {
                if (tick == _debounceTick) Dispatcher.UIThread.Post(() => { if (tick == _debounceTick) Reload(); });
            });
        };
        Reload();
    }

    private string Sort => Sorts[Math.Max(0, _sort.SelectedIndex)].Key;
    private string Mode => _modeFav.IsChecked == true ? "fav" : _modeCompany.IsChecked == true ? "company" : "work";

    private void OnSearch(object s, RoutedEventArgs e) => Reload();

    private void OnMode(object s, RoutedEventArgs e)
    {
        var clicked = (ToggleButton)s;
        // 单选：点亮的保留，其余熄灭
        foreach (var tb in new[] { _modeWork, _modeCompany, _modeFav })
            if (tb != clicked) tb.IsChecked = false;
        if (clicked.IsChecked != true) clicked.IsChecked = true;
        Reload();
    }

    private void OnSort(object s, SelectionChangedEventArgs e) => Reload();

    private void OnR18(object s, RoutedEventArgs e)
    {
        if (_r18.IsChecked == true)
        {
            // 开启 R18 时弹与手机端一致的提醒，3 秒后才能点继续
            _r18.IsChecked = false;
            OverlayService.Show(new R18Notice(() =>
            {
                SettingsService.I.R18 = true;
                SettingsService.I.Save();
                _r18.IsChecked = true;
                Dispatcher.UIThread.Post(Reload);
            }, onDecline: null));
            return;
        }
        SettingsService.I.R18 = false;
        SettingsService.I.Save();
        Reload();
    }

    private void OnMore(object s, RoutedEventArgs e) { if (_cursor != null) LoadPage(_cursor); }

    private void Reload() { _cursor = null; LoadPage(null); }

    private void SetStatus(string msg)
    {
        _status.Text = msg ?? "";
        _status.IsVisible = !string.IsNullOrEmpty(msg);
    }

    private void LoadPage(string cursor)
    {
        if (_loading) return;
        _loading = true;
        _more.IsVisible = false;
        string query = _search.Text?.Trim() ?? "";
        string sort = Sort;
        string mode = Mode;
        bool r18 = SettingsService.I.R18;
        if (cursor == null)
        {
            _lastQuery = query;
            _works.Children.Clear();
            _companyPanel.Children.Clear();
            _companyBlock.IsVisible = false;
            if (mode == "fav") ShowFavorites(query);
            else if (mode == "work") SetStatus("正在加载…");
            else SetStatus("正在搜索会社…");
        }
        if (mode == "fav") { _loading = false; return; }

        _ = Task.Run(async () =>
        {
            List<WorkSummary> items = null;
            string next = null;
            string error = null;
            List<NextMoeClient.CompanyHit> companies = null;
            try
            {
                if (mode == "company")
                {
                    if (cursor == null && !string.IsNullOrWhiteSpace(query))
                        companies = _nextMoe.SearchCompanies(query);
                }
                else
                {
                    var page = _nextMoe.ListWorks(
                        query: string.IsNullOrWhiteSpace(query) ? null : query,
                        sort: sort, cursor: cursor, limit: 24, nsfw: r18);
                    items = page.Items;
                    next = page.NextCursor;
                    if ((items == null || items.Count == 0) && string.IsNullOrWhiteSpace(query) && !r18)
                    {
                        var p2 = _nextMoe.ListWorks(sort: sort, cursor: cursor, limit: 24, nsfw: true);
                        items = p2.Items.Where(w => !string.IsNullOrEmpty(w.TitleZh)).Take(24).ToList();
                        next = p2.NextCursor;
                    }
                    if ((items == null || items.Count == 0) && cursor == null)
                    {
                        try
                        {
                            items = _vndb.Search(string.IsNullOrWhiteSpace(query) ? "visual novel" : query, 24);
                            if (items.Count == 0 && !string.IsNullOrWhiteSpace(query)) items = _vndb.Page(1, 24);
                        }
                        catch { /* VNDB 也失败就按空结果展示 */ }
                    }
                }
            }
            catch (Exception ex) { error = ex.Message ?? ex.GetType().Name; }

            Dispatcher.UIThread.Post(() =>
            {
                _loading = false;
                if (mode != Mode) return; // 用户已切换模式，丢弃旧结果
                if (companies != null)
                {
                    foreach (var c in companies) _companyPanel.Children.Add(CompanyCard(c));
                    _companyBlock.IsVisible = companies.Count > 0;
                    SetStatus(companies.Count == 0 ? "没有命中这家会社，换个名字试试。" : null);
                    return;
                }
                if (error != null && (items == null || items.Count == 0))
                {
                    SetStatus("加载失败：" + error);
                    return;
                }
                if (cursor == null && items != null && items.Count == 0)
                {
                    SetStatus("没有找到作品。");
                    return;
                }
                SetStatus(null);
                if (items != null)
                    foreach (var w in items) _works.Children.Add(WorkCard(w));
                _cursor = next;
                _more.IsVisible = next != null;
            });
        });
    }

    private string _lastQuery = "";

    private void ShowFavorites(string filter)
    {
        _more.IsVisible = false;
        var items = FavoritesService.I.Items;
        if (!string.IsNullOrWhiteSpace(filter))
            items = items.Where(f => ((f.TitleZh ?? "") + (f.Title ?? "")).Contains(filter, StringComparison.OrdinalIgnoreCase)).ToList();
        if (items.Count == 0)
        {
            SetStatus(string.IsNullOrWhiteSpace(filter) ? "还没有收藏。在作品详情页点「收藏」加进来。" : "收藏里没有匹配的作品。");
            return;
        }
        SetStatus(null);
        foreach (var f in items)
        {
            double score = double.TryParse(f.RatingText, out var sc) ? sc : 0;
            double scale = f.RatingScale switch { "/5" => 5.0, "/10" => 10.0, _ => 100.0 };
            var summary = new WorkSummary
            {
                Id = f.Id, Title = f.Title, TitleZh = f.TitleZh, CoverUrl = f.CoverUrl,
                Company = f.Company, ReleaseDate = f.ReleaseDate,
                Ratings = new System.Collections.Generic.List<WorkRating>(),
            };
            if (f.RatingText != null && score > 0)
                summary.Ratings.Add(new WorkRating { Source = GalSource.Other, SourceKey = f.RatingSource ?? "评分", Score = score, Scale = scale });
            _works.Children.Add(WorkCard(summary, fromFav: true));
        }
    }

    private Control CompanyCard(NextMoeClient.CompanyHit c)
    {
        var btn = new Button
        {
            Content = new StackPanel
            {
                Children =
                {
                    new TextBlock { Text = c.Name ?? c.Id, FontWeight = FontWeight.SemiBold },
                    new TextBlock { Text = string.IsNullOrEmpty(c.Latin) ? (c.Kind ?? "") : c.Latin, FontSize = 11, Classes = { "muted" } },
                },
            },
            Background = Brushes.Transparent,
        };
        btn.Click += (_, __) =>
        {
            _modeCompany.IsChecked = false; _modeWork.IsChecked = true;
            LoadWorksByCompany(c);
        };
        return new Border { Classes = { "companychip" }, Child = btn };
    }

    private void LoadWorksByCompany(NextMoeClient.CompanyHit c)
    {
        _works.Children.Clear();
        _companyBlock.IsVisible = false;
        SetStatus("正在加载 " + c.Name + " 的作品…");
        _loading = true;
        _ = Task.Run(async () =>
        {
            List<WorkSummary> items = null;
            string error = null;
            try
            {
                var page = _nextMoe.ListWorks(companyId: c.Id, sort: "popularity", limit: 36, nsfw: true);
                items = page.Items;
            }
            catch (Exception ex) { error = ex.Message; }
            Dispatcher.UIThread.Post(() =>
            {
                _loading = false;
                if (error != null && (items == null || items.Count == 0)) { SetStatus("加载失败：" + error); return; }
                SetStatus(null);
                if (items != null)
                    foreach (var w in items) _works.Children.Add(WorkCard(w));
                if (items is { Count: 0 }) SetStatus("这家会社还没有收录的作品。");
            });
        });
    }

    private Control WorkCard(WorkSummary w, bool fromFav = false)
    {
        var cover = new Image { Width = 168, Height = 236, Stretch = Avalonia.Media.Stretch.UniformToFill };
        var coverBorder = new Border
        {
            Child = cover,
            CornerRadius = new CornerRadius(12),
            ClipToBounds = true,
            Background = new SolidColorBrush(Color.FromRgb(0xE6, 0xE9, 0xDD)),
            Width = 168, Height = 236,
        };
        var title = new TextBlock
        {
            Text = w.DisplayTitle,
            FontWeight = FontWeight.SemiBold,
            FontSize = 13,
            TextWrapping = TextWrapping.Wrap,
            MaxHeight = 40,
            Margin = new Thickness(2, 10, 0, 0),
        };
        var meta = new TextBlock
        {
            Text = string.Join(" · ", new[] { w.Company, w.ReleaseDate is { Length: >= 4 } rd ? rd.Substring(0, Math.Min(10, rd.Length)) : w.ReleaseDate }.Where(x => !string.IsNullOrEmpty(x))),
            FontSize = 11,
            Classes = { "muted" },
            TextTrimming = TextTrimming.CharacterEllipsis,
            Margin = new Thickness(2, 4, 0, 0),
        };
        var stack = new StackPanel { Children = { coverBorder, title, meta } };
        var rating = w.Best;
        if (rating != null)
        {
            stack.Children.Add(new Border
            {
                Background = new SolidColorBrush(Color.FromRgb(0xDF, 0xF0, 0xD2)),
                CornerRadius = new CornerRadius(7),
                Padding = new Thickness(9, 4),
                HorizontalAlignment = HorizontalAlignment.Left,
                Margin = new Thickness(2, 8, 0, 0),
                Child = new TextBlock
                {
                    Text = rating.SourceLabel + " " + rating.Display + rating.ScaleLabel,
                    FontSize = 11,
                    Foreground = new SolidColorBrush(Color.FromRgb(0x18, 0x2E, 0x0E)),
                },
            });
        }
        var card = new Border
        {
            Classes = { "workcard" },
            Child = stack,
            Width = 168,
            Margin = new Thickness(0, 0, 16, 20),
        };
        card.PointerReleased += (_, __) => OpenWorkRequest?.Invoke(w);
        _ = Task.Run(async () =>
        {
            var bmp = await ImageCache.I.GetAsync(w.CoverUrl);
            if (bmp != null) Dispatcher.UIThread.Post(() => cover.Source = bmp);
        });
        return card;
    }
}
