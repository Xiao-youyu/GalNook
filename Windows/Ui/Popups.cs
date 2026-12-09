using System;
using System.Collections.Generic;
using System.IO;
using System.Collections.Concurrent;
using System.Linq;
using System.Threading;
using System.Threading.Tasks;
using Avalonia;
using Avalonia.Controls;
using Avalonia.Layout;
using Avalonia.Media;
using Avalonia.Media.Imaging;
using Avalonia.Threading;
using GalNook.Core;
using GalNook.Data;

namespace GalNook.Ui;

/** 线路查询预热：进详情就后台开查，弹窗打开时若已出结果直接渲染。 */
public static class LinesPreloader
{
    public sealed class LinesResult
    {
        public List<ResourceSource> Sources;
        public string Error;
        public List<SearchGalClient.LineReport> Reports;
        public int Attempts;
        public long ElapsedMs;
    }

    private static readonly ConcurrentDictionary<string, Task<LinesResult>> Tasks = new();

    public static void Warm(WorkSummary w, SearchGalClient searchGal) => Start(w, searchGal);

    public static Task<LinesResult> Start(WorkSummary w, SearchGalClient searchGal, bool force = false)
        => force ? Run(w, searchGal) : Tasks.GetOrAdd(w.Id ?? w.DisplayTitle, _ => Run(w, searchGal));

    private static async Task<LinesResult> Run(WorkSummary w, SearchGalClient searchGal)
    {
        var sw = System.Diagnostics.Stopwatch.StartNew();
        int[] delays = { 0, 2000, 4000 };
        List<ResourceSource> sources = new();
        string error = null;
        List<SearchGalClient.LineReport> reports = new();
        int attempts = 0;
        for (int attempt = 0; attempt < delays.Length; attempt++)
        {
            if (delays[attempt] > 0) await Task.Delay(delays[attempt]);
            attempts = attempt + 1;
            try
            {
                sources = searchGal.Search(w.DisplayTitle, onlyPrimary: SettingsService.I.OnlyPrimarySearchGal);
                error = searchGal.LastError;
                reports = searchGal.LastLineReports ?? reports;
            }
            catch (Exception ex)
            {
                sources = new List<ResourceSource>();
                error = ex.Message ?? ex.GetType().Name;
            }
            if (sources.Count > 0) break;
        }
        sw.Stop();
        var r = new LinesResult { Sources = sources, Error = error, Reports = reports, Attempts = attempts, ElapsedMs = sw.ElapsedMilliseconds };
        return r;
    }
}

/** 可复制的错误覆盖层。 */
public class ErrorWindow : UserControl
{
    public ErrorWindow(AppError e)
    {
        Width = 560;
        var text = new TextBox
        {
            Text = e.Copyable(),
            TextWrapping = TextWrapping.Wrap,
            AcceptsReturn = true,
            IsReadOnly = true,
            Height = 230,
        };
        var copy = new Button { Content = "复制错误信息", Classes = { "accent" } };
        copy.Click += async (_, __) =>
        {
            var tl = TopLevel.GetTopLevel(this);
            if (tl?.Clipboard != null) await tl.Clipboard.SetTextAsync(e.Copyable());
            copy.Content = "已复制";
        };
        var close = new Button { Content = "关闭", Classes = { "tonal" } };
        close.Click += (_, __) => OverlayService.CloseTop();
        Content = new StackPanel
        {
            Margin = new Thickness(22),
            Spacing = 14,
            Children =
            {
                new TextBlock { Text = e.Title, FontSize = 16, FontWeight = FontWeight.Bold },
                text,
                new StackPanel { Orientation = Orientation.Horizontal, HorizontalAlignment = HorizontalAlignment.Right, Spacing = 8, Children = { copy, close } },
            },
        };
    }

    public static void Show(AppError e) => OverlayService.Show(new ErrorWindow(e));
}

/** 下载线路覆盖层：SearchGal 聚合免登录直链；分组与手机端一致；进详情即预热。 */
public class DownloadLinesWindow : UserControl
{
    private static readonly string[] ApkKeywords = { "稻荷", "紫缘", "Galgamex", "真红", "鲲", "TouchGal" };
    private static bool MayContainApk(string platform) => ApkKeywords.Any(k => (platform ?? "").Contains(k, StringComparison.OrdinalIgnoreCase));

    private readonly WorkSummary _work;
    private readonly SearchGalClient _searchGal;
    private readonly Action _onGoDownloads;
    private readonly ScrollViewer _scroll;
    private readonly StackPanel _listPanel;
    private readonly TextBlock _status;
    private readonly ProgressBar _spinner;

    public DownloadLinesWindow(WorkSummary w, SearchGalClient searchGal)
    {
        _work = w;
        _searchGal = searchGal;
        Width = 780;
        Height = 620;
        Background = Brushes.White;

        _cover = new Image { Width = 76, Height = 104, Stretch = Stretch.UniformToFill };
        var coverBorder = new Border
        {
            Child = _cover,
            CornerRadius = new CornerRadius(10),
            ClipToBounds = true,
            Background = new SolidColorBrush(Color.FromRgb(0xE6, 0xE9, 0xDD)),
            Width = 76, Height = 104,
        };
        _status = new TextBlock { Text = "正在查询资源站，公共实例首次要 10–30 秒…", FontSize = 12, Classes = { "muted" }, TextWrapping = TextWrapping.Wrap };
        _spinner = new ProgressBar { IsIndeterminate = true, Height = 4, CornerRadius = new CornerRadius(2), Foreground = new SolidColorBrush(Color.FromRgb(0x35, 0x71, 0x1F)), Margin = new Thickness(0, 8, 0, 0) };
        var headerCard = new Border
        {
            Classes = { "softcard" },
            Margin = new Thickness(16, 16, 16, 10),
            Child = new Grid { ColumnDefinitions = new ColumnDefinitions("Auto,*") },
        };
        ((Grid)headerCard.Child).Children.Add(coverBorder);
        var headerRight = new StackPanel { Margin = new Thickness(14, 0, 0, 0), VerticalAlignment = VerticalAlignment.Center };
        headerRight.Children.Add(new TextBlock { Text = w.DisplayTitle, FontSize = 16, FontWeight = FontWeight.Bold, TextWrapping = TextWrapping.Wrap, MaxHeight = 46 });
        if (!string.IsNullOrEmpty(w.Company) || !string.IsNullOrEmpty(w.ReleaseDate))
            headerRight.Children.Add(new TextBlock
            {
                Text = string.Join(" · ", new[] { w.Company, w.ReleaseDate is { Length: >= 4 } rd ? rd.Substring(0, Math.Min(10, rd.Length)) : w.ReleaseDate }.Where(x => !string.IsNullOrEmpty(x))),
                FontSize = 12, Classes = { "muted" }, Margin = new Thickness(0, 3, 0, 0),
            });
        headerRight.Children.Add(_status);
        headerRight.Children.Add(_spinner);
        Grid.SetColumn(headerRight, 1);
        ((Grid)headerCard.Child).Children.Add(headerRight);

        _listPanel = new StackPanel();
        _scroll = new ScrollViewer { Content = _listPanel };
        var bottomBar = new Border
        {
            Background = new SolidColorBrush(Color.FromRgb(0xF5, 0xF7, 0xEF)),
            BorderBrush = new SolidColorBrush(Color.FromRgb(0xDD, 0xE3, 0xD0)),
            BorderThickness = new Thickness(0, 1, 0, 0),
            Padding = new Thickness(16, 10),
            Child = new TextBlock { Text = "点「访问」用系统浏览器打开线路；需要登录、网盘或验证的站请在浏览器里操作。", FontSize = 12, Classes = { "muted" }, TextWrapping = TextWrapping.Wrap, VerticalAlignment = VerticalAlignment.Center },
        };

        Content = new DockPanel { Children = { bottomBar, _scroll } };
        DockPanel.SetDock(bottomBar, Dock.Bottom);

        _ = Task.Run(async () =>
        {
            var r = await LinesPreloader.Start(w, searchGal);
            Dispatcher.UIThread.Post(() => { if (_work == w) Render(r); });
        });
        _ = Task.Run(async () =>
        {
            var bmp = await ImageCache.I.GetAsync(w.CoverUrl);
            if (bmp != null) Dispatcher.UIThread.Post(() => { if (_work == w) _cover.Source = bmp; });
        });
    }

    private readonly Image _cover;

    private void SetStatus(string msg) => Dispatcher.UIThread.Post(() => _status.Text = msg);

    private void Render(LinesPreloader.LinesResult r)
    {
        _spinner.IsIndeterminate = false;
        _spinner.IsVisible = false;
        _listPanel.Children.Clear();
        _listPanel.Margin = new Thickness(16, 0, 16, 16);
        var sources = r.Sources ?? new List<ResourceSource>();
        if (sources.Count == 0)
        {
            _status.Text = "查询完成，没有拿到资源（重试 " + r.Attempts + " 次，耗时 " + (r.ElapsedMs / 1000) + " 秒）";
            var sb = new System.Text.StringBuilder();
            sb.AppendLine(string.IsNullOrEmpty(r.Error)
                ? "各资源站都没查到这部作品的免登录直链。可以先确认作品名（试试原名或日文名），或到设置里换 SearchGal 自建实例。"
                : "查询失败：" + r.Error);
            sb.AppendLine();
            if (r.Reports is { Count: > 0 })
            {
                sb.AppendLine("各线路状态：");
                foreach (var rep in r.Reports) sb.AppendLine("· " + rep);
            }
            var errText = new TextBlock { Text = sb.ToString(), TextWrapping = TextWrapping.Wrap, FontSize = 13 };
            var copyBtn = new Button { Content = "复制诊断", Classes = { "tonal" }, Margin = new Thickness(0, 10, 0, 0), HorizontalAlignment = HorizontalAlignment.Left };
            copyBtn.Click += async (_, __) =>
            {
                var tl = TopLevel.GetTopLevel(this);
                if (tl?.Clipboard != null) await tl.Clipboard.SetTextAsync(sb.ToString());
                copyBtn.Content = "已复制";
            };
            var retryBtn = new Button { Content = "重试", Classes = { "accent" }, Margin = new Thickness(0, 10, 0, 0), HorizontalAlignment = HorizontalAlignment.Left };
            retryBtn.Click += async (_, __) =>
            {
                _spinner.IsIndeterminate = true;
                _spinner.IsVisible = true;
                _status.Text = "正在查询资源站，公共实例首次要 10–30 秒…";
                var r2 = await LinesPreloader.Start(_work, _searchGal, force: true);
                Render(r2);
            };
            _listPanel.Children.Add(new StackPanel { Orientation = Orientation.Horizontal, Children = { retryBtn, copyBtn } });
            return;
        }
        _status.Text = "查询完成（重试 " + r.Attempts + " 次，耗时 " + (r.ElapsedMs / 1000) + " 秒）";
        int total = sources.Sum(x => x.Items.Count);
        var head = new StackPanel { Orientation = Orientation.Horizontal, Spacing = 8, Margin = new Thickness(2, 0, 0, 12) };
        head.Children.Add(new Border
        {
            Background = new SolidColorBrush(Color.FromRgb(0xDF, 0xF0, 0xD2)),
            CornerRadius = new CornerRadius(999),
            Padding = new Thickness(12, 5),
            Child = new TextBlock { Text = total + " 条直链", FontSize = 12, Foreground = new SolidColorBrush(Color.FromRgb(0x18, 0x2E, 0x0E)) },
        });
        head.Children.Add(new Border
        {
            Background = new SolidColorBrush(Color.FromRgb(0xE9, 0xF2, 0xDE)),
            CornerRadius = new CornerRadius(999),
            Padding = new Thickness(12, 5),
            Child = new TextBlock { Text = sources.Count + " 个资源站", FontSize = 12, Foreground = new SolidColorBrush(Color.FromRgb(0x2A, 0x4D, 0x18)) },
        });
        head.Children.Add(new TextBlock { Text = "均为免登录聚合结果", FontSize = 12, Classes = { "muted" }, VerticalAlignment = VerticalAlignment.Center });
        // 重试常显：点击绕过结果缓存重新查询（重试按钮放头部，不只在空态可见）。
        var retryHeadBtn = new Button { Content = "重试", Classes = { "tonal" }, VerticalAlignment = VerticalAlignment.Center };
        retryHeadBtn.Click += async (_, __) =>
        {
            _spinner.IsIndeterminate = true;
            _spinner.IsVisible = true;
            _status.Text = "正在查询资源站，公共实例首次要 10–30 秒…";
            _listPanel.Children.Clear();
            var r2 = await LinesPreloader.Start(_work, _searchGal, force: true);
            Render(r2);
        };
        head.Children.Add(retryHeadBtn);
        _listPanel.Children.Add(head);

        var apk = sources.Where(x => MayContainApk(x.Platform)).ToList();
        var other = sources.Where(x => !MayContainApk(x.Platform)).ToList();

        void SectionOne(ResourceSource src)
        {
                var lines = new StackPanel { Margin = new Thickness(6, 2, 6, 6) };
                foreach (var item in src.Items.OrderByDescending(i => i.Name != null && i.Name.Contains("apk", StringComparison.OrdinalIgnoreCase)))
                {
                    var row = new Grid { ColumnDefinitions = new ColumnDefinitions("*,Auto"), Margin = new Thickness(0, 3) };
                    row.Children.Add(new TextBlock { Text = item.Name, FontSize = 12.5, TextWrapping = TextWrapping.Wrap, VerticalAlignment = VerticalAlignment.Center });
                    var dl = new Button { Content = "访问", Classes = { "tonal", "small" } };
                    var captured = item;
                    ToolTip.SetTip(dl, captured.Url);
                    dl.Click += (_, __) =>
                    {
                        try
                        {
                            System.Diagnostics.Process.Start(new System.Diagnostics.ProcessStartInfo(captured.Url) { UseShellExecute = true });
                        }
                        catch (Exception openErr)
                        {
                            SetStatus("浏览器打开失败：" + (openErr.Message ?? openErr.GetType().Name));
                        }
                    };
                    Grid.SetColumn(dl, 1);
                    dl.Margin = new Thickness(10, 0, 0, 0);
                    row.Children.Add(dl);
                    lines.Children.Add(row);
                }
                var summary = new Grid { ColumnDefinitions = new ColumnDefinitions("*,Auto") };
                summary.Children.Add(new TextBlock { Text = src.Platform, FontWeight = FontWeight.SemiBold, FontSize = 13.5, Foreground = new SolidColorBrush(Color.FromRgb(0x2A, 0x4D, 0x18)) });
                summary.Children.Add(new TextBlock { Text = src.Items.Count + " 条", FontSize = 11.5, Classes = { "muted" }, TextAlignment = TextAlignment.Right });
                Grid.SetColumn(summary.Children[1], 1);
                var exp = new Expander
                {
                    Classes = { "group" },
                    Header = summary,
                    Content = lines,
                    IsExpanded = false,
                    Margin = new Thickness(0, 0, 0, 8),
                };
                exp.Expanded += (_, __) => lines.IsVisible = true;
                exp.Collapsed += (_, __) => lines.IsVisible = false;
                _listPanel.Children.Add(exp);
        }

        foreach (var src in apk.Concat(other).ToList()) SectionOne(src);
    }
}

/** 角色详情覆盖层：立绘 + 名字 + CV + 简介 + 表情包（可点开原图保存/复制链接）。 */
public class CharacterWindow : UserControl
{
    private readonly NextMoeClient _nextMoe = new();

    public CharacterWindow(Character c, string workTitle)
    {
        Width = 860;
        Height = 600;
        Background = Brushes.White;

        var titleBar = new StackPanel { Margin = new Thickness(20, 18, 20, 0) };
        titleBar.Children.Add(new TextBlock { Text = c.Name + (workTitle != null ? " · " + workTitle : ""), FontSize = 17, FontWeight = FontWeight.Bold });

        var bust = new Image { Width = 180, Height = 250, Stretch = Stretch.UniformToFill };
        var bustBorder = new Border { Child = bust, CornerRadius = new CornerRadius(14), ClipToBounds = true, Width = 180, Height = 250, Background = new SolidColorBrush(Color.FromRgb(0xE8, 0xE8, 0xE0)) };

        var cvPanel = new WrapPanel { Margin = new Thickness(0, 0, 0, 8) };
        foreach (var cv in c.Cvs)
            cvPanel.Children.Add(new Border
            {
                Background = new SolidColorBrush(Color.FromRgb(0xD6, 0xEB, 0xC7)),
                CornerRadius = new CornerRadius(999),
                Padding = new Thickness(10, 4),
                Margin = new Thickness(0, 0, 6, 6),
                Child = new TextBlock { Text = "CV · " + cv, FontSize = 12, Foreground = new SolidColorBrush(Color.FromRgb(0x18, 0x2E, 0x0E)) },
            });

        var stickerStatus = new TextBlock { Text = "正在从鲲 Galgame 表情包站查询…", FontSize = 12, Classes = { "muted" }, Margin = new Thickness(0, 6, 0, 0) };
        var stickerPanel = new WrapPanel { Margin = new Thickness(0, 6, 0, 0) };

        var right = new StackPanel { Children = { cvPanel, new SelectableTextBlock { Text = string.IsNullOrWhiteSpace(c.Intro) ? "NextMoe 没有提供这个角色的简介文本。" : c.Intro, TextWrapping = TextWrapping.Wrap } } };
        var infoGrid = new Grid { ColumnDefinitions = new ColumnDefinitions("Auto,*"), Children = { bustBorder, right } };
        Grid.SetColumn(right, 1);
        Grid.SetColumn(bustBorder, 0);
        right.Margin = new Thickness(14, 0, 0, 0);

        var scroll = new ScrollViewer
        {
            Margin = new Thickness(20, 10, 20, 18),
            Content = new StackPanel { Children = { infoGrid, new TextBlock { Text = "表情包", FontWeight = FontWeight.SemiBold, Margin = new Thickness(0, 18, 0, 0) }, stickerStatus, stickerPanel } },
        };
        Content = new DockPanel { Children = { titleBar, scroll } };
        DockPanel.SetDock(titleBar, Dock.Top);

        _ = Task.Run(async () =>
        {
            var bmp = await ImageCache.I.GetAsync(c.BustUrl ?? c.ImageUrl);
            if (bmp != null) Dispatcher.UIThread.Post(() => bust.Source = bmp);

            List<NextMoeClient.Sticker> stickers = new();
            string err = null;
            try { stickers = _nextMoe.Stickers(c.Id); }
            catch (Exception ex) { err = ex.Message; }
            Dispatcher.UIThread.Post(() =>
            {
                if (stickers.Count == 0)
                {
                    stickerStatus.Text = err != null ? "表情包查询失败：" + err : "这个角色还没有收录表情包。";
                    return;
                }
                stickerStatus.IsVisible = false;
                foreach (var st in stickers)
                {
                    var img = new Image { Width = 110, Height = 110, Stretch = Stretch.Uniform };
                    var b = new Border
                    {
                        Child = img,
                        Width = 110,
                        Height = 110,
                        CornerRadius = new CornerRadius(10),
                        ClipToBounds = true,
                        Background = new SolidColorBrush(Color.FromRgb(0xF0, 0xF2, 0xE9)),
                        Margin = new Thickness(0, 0, 8, 8),
                    };
                    b.PointerReleased += (_, __) => OverlayService.Show(new StickerWindow(st, c.Name, workTitle));
                    stickerPanel.Children.Add(b);
                    var captured = st.ThumbUrl;
                    _ = Task.Run(async () =>
                    {
                        var bmp2 = await ImageCache.I.GetAsync(captured);
                        if (bmp2 != null) Dispatcher.UIThread.Post(() => img.Source = bmp2);
                    });
                }
            });
        });
    }
}

/** 表情包原图覆盖层：按原始比例完整显示，不裁剪不拉伸；可保存、复制链接。 */
public class StickerWindow : UserControl
{
    public StickerWindow(NextMoeClient.Sticker st, string charName, string workTitle)
    {
        Width = 720;
        Height = 520;
        Background = new SolidColorBrush(Color.FromRgb(0x14, 0x18, 0x0F));

        var img = new Image { Stretch = Stretch.Uniform };
        var msg = new TextBlock { Text = "", Foreground = Brushes.White, FontSize = 12, HorizontalAlignment = HorizontalAlignment.Center, Margin = new Thickness(0, 8, 0, 0) };
        var save = new Button { Content = "保存图片", Classes = { "accent" } };
        save.Click += (_, __) =>
        {
            var saved = SaveImage(st.Url);
            msg.Text = saved ?? "已保存到 " + SettingsService.I.EnsureDownloadDir() + Path.DirectorySeparatorChar + "Pictures";
        };
        var copy = new Button { Content = "复制链接", Classes = { "tonal" } };
        copy.Click += async (_, __) =>
        {
            var tl = TopLevel.GetTopLevel(this);
            if (tl?.Clipboard != null) await tl.Clipboard.SetTextAsync(st.Url);
            msg.Text = "图片链接已复制";
        };
        var close = new Button { Content = "关闭", Classes = { "tonal" } };
        close.Click += (_, __) => OverlayService.CloseTop();

        var bar = new StackPanel
        {
            Orientation = Orientation.Horizontal,
            HorizontalAlignment = HorizontalAlignment.Center,
            Spacing = 8,
            Margin = new Thickness(0, 12, 0, 12),
            Children = { save, copy, close },
        };
        var host = new Border { Background = new SolidColorBrush(Color.FromRgb(0x14, 0x18, 0x0F)), Child = new DockPanel { Children = { bar, msg, img } } };
        DockPanel.SetDock(bar, Dock.Bottom);
        DockPanel.SetDock(msg, Dock.Bottom);
        Content = host;

        _ = Task.Run(async () =>
        {
            Bitmap bmp = null;
            try
            {
                var bytes = Http.GetBytes(st.Url, null, 30000);
                using var ms = new MemoryStream(bytes);
                bmp = new Bitmap(ms);
            }
            catch { }
            if (bmp != null) Dispatcher.UIThread.Post(() => img.Source = bmp);
        });
    }

    private static string SaveImage(string url)
    {
        try
        {
            var bytes = Http.GetBytes(url, null, 30000);
            var dir = Path.Combine(SettingsService.I.EnsureDownloadDir(), "Pictures");
            Directory.CreateDirectory(dir);
            var target = Path.Combine(dir, "galnook-" + DateTime.UtcNow.Ticks.ToString("x") + ".png");
            using var ms = new MemoryStream(bytes);
            var bmp = new Bitmap(ms);
            bmp.Save(target);
            return null;
        }
        catch (Exception e) { return e.Message ?? e.GetType().Name; }
    }
}

/** R18 开启提醒：与手机端一致，3 秒倒计时后才能点「继续开启」。 */
public class R18Notice : UserControl
{
    private readonly Button _ok;
    private readonly Action _onOk;
    private readonly DispatcherTimer _timer;
    private int _left = 3;

    public R18Notice(Action onOk, Action onDecline)
    {
        _onOk = onOk;
        Width = 460;
        Background = Brushes.White;

        _ok = new Button { Content = "继续开启（3）", Classes = { "accent" }, IsEnabled = false };
        _ok.Click += (_, __) =>
        {
            _timer?.Stop();
            OverlayService.CloseTop();
            _onOk?.Invoke();
        };
        var cancel = new Button { Content = "保持关闭", Classes = { "tonal" } };
        cancel.Click += (_, __) =>
        {
            _timer?.Stop();
            OverlayService.CloseTop();
            onDecline?.Invoke();
        };

        Content = new StackPanel
        {
            Margin = new Thickness(24),
            Spacing = 14,
            Children =
            {
                new StackPanel
                {
                    Orientation = Orientation.Horizontal,
                    Spacing = 10,
                    Children =
                    {
                        new TextBlock { Text = "\uE7BA", FontFamily = (FontFamily)Application.Current.Resources["IconFont"], FontSize = 22, Foreground = new SolidColorBrush(Color.FromRgb(0xB0, 0x7D, 0x0A)), VerticalAlignment = VerticalAlignment.Center },
                        new TextBlock { Text = "即将开启 R18 内容", FontSize = 16, FontWeight = FontWeight.Bold, VerticalAlignment = VerticalAlignment.Center },
                    },
                },
                new TextBlock
                {
                    Text = "R18 内容可能包含不适宜未成年人的信息，开启后列表、详情、角色与攻略都会包含此类作品。\n\n请确认你的年龄与所在环境是否合适。",
                    TextWrapping = TextWrapping.Wrap,
                    FontSize = 13,
                },
                new StackPanel { Orientation = Orientation.Horizontal, HorizontalAlignment = HorizontalAlignment.Right, Spacing = 8, Children = { cancel, _ok } },
            },
        };

        _timer = new DispatcherTimer { Interval = TimeSpan.FromSeconds(1) };
        _timer.Tick += (_, __) =>
        {
            _left--;
            if (_left <= 0)
            {
                _timer.Stop();
                _ok.IsEnabled = true;
                _ok.Content = "继续开启";
            }
            else _ok.Content = "继续开启（" + _left + "）";
        };
        _timer.Start();
    }
}

/** 推送到设备：输入手机端推送页地址，取设备列表，把当前作品推过去。 */
public class PushToDeviceWindow : UserControl
{
    private readonly WorkSummary _work;
    private readonly TextBox _addr;
    private readonly TextBlock _status;
    private readonly StackPanel _devices;

    public PushToDeviceWindow(WorkSummary work)
    {
        _work = work;
        Width = 560;
        Height = 460;
        Background = Brushes.White;

        var head = new StackPanel { Margin = new Thickness(20, 18, 20, 0) };
        head.Children.Add(new TextBlock { Text = "推送到设备", FontSize = 17, FontWeight = FontWeight.Bold });
        head.Children.Add(new TextBlock { Text = "把「" + (work.DisplayTitle ?? "") + "」推到其他设备打开。对方设备需先打开它的推送页。", FontSize = 12, Classes = { "muted" }, TextWrapping = TextWrapping.Wrap, Margin = new Thickness(0, 4, 0, 0) });

        _addr = new TextBox { Text = SettingsService.I.PhoneAddr ?? "", Watermark = "http://192.168.x.x:8787", Height = 34 };
        var loadBtn = new Button { Content = "查找设备", Classes = { "accent" }, Margin = new Thickness(8, 0, 0, 0) };
        loadBtn.Click += (_, __) => LoadDevices(loadBtn);

        _status = new TextBlock { Text = "", FontSize = 12, Classes = { "muted" }, TextWrapping = TextWrapping.Wrap, Margin = new Thickness(0, 10, 0, 0) };
        _devices = new StackPanel { Margin = new Thickness(0, 6, 0, 0) };

        var scroll = new ScrollViewer { Margin = new Thickness(20, 12, 20, 16), Content = new StackPanel { Children = { new Grid { ColumnDefinitions = new ColumnDefinitions("*,Auto"), Children = { _addr, loadBtn } }, _status, _devices } } };
        Grid.SetColumn(loadBtn, 1);

        Content = new DockPanel { Children = { head, scroll } };
        DockPanel.SetDock(head, Dock.Top);
    }

    private async void LoadDevices(Button loadBtn)
    {
        var addr = (_addr.Text ?? "").Trim().TrimEnd('/');
        if (string.IsNullOrEmpty(addr) || !(addr.StartsWith("http://") || addr.StartsWith("https://")))
        {
            _status.Text = "请先填对方推送页顶部的局域网地址，例如 http://192.168.1.23:8787";
            return;
        }
        SettingsService.I.PhoneAddr = addr;
        SettingsService.I.Save();
        loadBtn.IsEnabled = false;
        _status.Text = "正在连接 " + addr + " …";
        _devices.Children.Clear();
        try
        {
            var json = Http.Get(addr + "/api/devices", null, 12000);
            var list = new List<(string Did, string Name)>();
            using (var doc = System.Text.Json.JsonDocument.Parse(json))
            {
                if (doc.RootElement.ValueKind == System.Text.Json.JsonValueKind.Array)
                    foreach (var it in doc.RootElement.EnumerateArray())
                    {
                        string did = it.TryGetProperty("did", out var d1) ? d1.GetString() : null;
                        string name = it.TryGetProperty("name", out var d2) ? d2.GetString() : null;
                        if (!string.IsNullOrEmpty(did)) list.Add((did, string.IsNullOrEmpty(name) ? "设备" : name));
                    }
            }
            _status.Text = list.Count == 0 ? "连接成功，但 30 秒内没有设备打开过对方的推送页。请先在手机上打开「推送」页再点查找。" : "找到 " + list.Count + " 台设备：";
            foreach (var (did, name) in list)
            {
                var row = new Grid { ColumnDefinitions = new ColumnDefinitions("*,Auto"), Margin = new Thickness(0, 4) };
                row.Children.Add(new TextBlock { Text = name, VerticalAlignment = VerticalAlignment.Center });
                var push = new Button { Content = "推送", Classes = { "accent", "small" } };
                var captured = did;
                push.Click += (_, __) => DoPush(addr, captured, push);
                Grid.SetColumn(push, 1);
                push.Margin = new Thickness(10, 0, 0, 0);
                row.Children.Add(push);
                _devices.Children.Add(row);
            }
        }
        catch (Exception ex)
        {
            _status.Text = "连接失败：" + (ex.Message ?? ex.GetType().Name) + "\n\n确认对方与电脑在同一局域网，且对方设备的推送页已打开（地址在它推送页顶部显示）。";
        }
        loadBtn.IsEnabled = true;
    }

    private async void DoPush(string addr, string did, Button push)
    {
        push.IsEnabled = false;
        push.Content = "推送中…";
        try
        {
            Http.Get(addr + "/api/push?did=" + Uri.EscapeDataString(did) + "&id=" + Uri.EscapeDataString(_work.Id ?? "") + "&title=" + Uri.EscapeDataString(_work.DisplayTitle ?? "") + "&company=" + Uri.EscapeDataString(_work.Company ?? "") + "&date=" + Uri.EscapeDataString(_work.ReleaseDate ?? "") + "&cover=" + Uri.EscapeDataString(_work.CoverUrl ?? ""), null, 12000);
            push.Content = "已推送";
            _status.Text = "已推送到 " + did + "，对方设备下次打开推送页时会跳到这部作品。";
        }
        catch (Exception ex)
        {
            push.Content = "失败";
            push.IsEnabled = true;
            _status.Text = "推送失败：" + (ex.Message ?? ex.GetType().Name);
        }
    }
}
