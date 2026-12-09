using System;
using System.Collections.Generic;
using System.IO;
using System.Linq;
using System.Threading.Tasks;
using Avalonia.Controls;
using Avalonia.Interactivity;
using Avalonia.Media;
using Avalonia.Platform.Storage;
using Avalonia.Threading;
using GalNook.Data;

namespace GalNook.Ui;

/** 云文件页：登录/注册、分片上传、文件列表、口令下载。与手机版同一套账号与文件。 */
public partial class CloudView : UserControl
{
    private List<CloudClient.CloudFile> _files = new();

    public CloudView()
    {
        InitializeComponent();
        _signInBtn = this.FindControl<Button>("SignInBtn");
        _signUpBtn = this.FindControl<Button>("SignUpBtn");
        _emailBox = this.FindControl<TextBox>("EmailBox");
        _passwordBox = this.FindControl<TextBox>("PasswordBox");
        _nicknameBox = this.FindControl<TextBox>("NicknameBox");
        _authPanel = this.FindControl<StackPanel>("AuthPanel");
        _userPanel = this.FindControl<StackPanel>("UserPanel");
        _userText = this.FindControl<TextBlock>("UserText");
        _statusText = this.FindControl<TextBlock>("StatusText");
        _errText = this.FindControl<TextBlock>("ErrText");
        _fileList = this.FindControl<ItemsControl>("FileList");
        _uploadBar = this.FindControl<ProgressBar>("UploadBar");
        _refreshBtn = this.FindControl<Button>("RefreshBtn");
        _uploadBtn = this.FindControl<Button>("UploadBtn");
        _signOutBtn = this.FindControl<Button>("SignOutBtn");
        _codeBox = this.FindControl<TextBox>("CodeBox");
        _redeemBtn = this.FindControl<Button>("RedeemBtn");

        _signInBtn.Click += async (_, __) => await RunAuth(() => CloudClient.SignIn(_emailBox.Text?.Trim(), _passwordBox.Text), "登录成功");
        _signUpBtn.Click += async (_, __) => await RunAuth(async () =>
        {
            bool ok = await CloudClient.SignUp(_emailBox.Text?.Trim(), _passwordBox.Text, _nicknameBox.Text?.Trim());
            if (!ok) ShowInfo("注册成功！服务端已开启邮箱验证：请去邮箱点验证链接后再登录。");
        }, "注册完成");
        _signOutBtn.Click += (_, __) => { CloudClient.SignOut(); RenderMode(); };
        _refreshBtn.Click += async (_, __) => await LoadFiles();
        _uploadBtn.Click += async (_, __) => await PickAndUpload();
        _redeemBtn.Click += async (_, __) => await RedeemCode();

        CloudClient.Restore();
        RenderMode();
    }

    private readonly Button _signInBtn, _signUpBtn, _signOutBtn, _refreshBtn, _uploadBtn, _redeemBtn;
    private readonly TextBox _emailBox, _passwordBox, _nicknameBox, _codeBox;
    private readonly StackPanel _authPanel, _userPanel;
    private readonly TextBlock _userText, _statusText, _errText;
    private readonly ItemsControl _fileList;
    private readonly ProgressBar _uploadBar;

    private void ShowError(string msg)
    {
        _errText.Text = msg;
        _errText.IsVisible = true;
    }

    private void ShowInfo(string msg)
    {
        _errText.Text = msg;
        _errText.Foreground = Brushes.SeaGreen;
        _errText.IsVisible = true;
    }

    private void ClearMsg()
    {
        _errText.IsVisible = false;
        _errText.Foreground = Brushes.Firebrick;
    }

    private async Task RunAuth(Func<Task> action, string okMsg)
    {
        ClearMsg();
        var email = _emailBox.Text?.Trim();
        if (string.IsNullOrEmpty(email) || string.IsNullOrEmpty(_passwordBox.Text) || _passwordBox.Text.Length < 6)
        {
            ShowError("请填邮箱和至少 6 位的密码。");
            return;
        }
        _signInBtn.IsEnabled = false;
        _signUpBtn.IsEnabled = false;
        try
        {
            await action();
            if (CloudClient.IsSignedIn) { RenderMode(); await LoadFiles(); }
            else if (_errText.IsVisible == false) ShowInfo(okMsg);
        }
        catch (Exception ex)
        {
            ShowError("HTTP 失败：\n" + (ex is CloudException ce ? ce.Message : ex.Message));
        }
        finally
        {
            _signInBtn.IsEnabled = true;
            _signUpBtn.IsEnabled = true;
        }
    }

    /** 页面被切到前台时刷新登录态与文件列表（MainWindow.Select 会调）。 */
    public void Refresh()
    {
        RenderMode();
        if (CloudClient.IsSignedIn) _ = LoadFiles();
    }

    private void RenderMode()
    {
        bool signed = CloudClient.IsSignedIn;
        _authPanel.IsVisible = !signed;
        _userPanel.IsVisible = signed;
        _userText.Text = signed ? ("已登录：" + CloudClient.DisplayName()) : "";
        if (!signed) _fileList.ItemsSource = Array.Empty<object>();
    }

    private async Task LoadFiles()
    {
        ClearMsg();
        try
        {
            _files = await Task.Run(() => CloudClient.List());
            RenderFiles();
        }
        catch (Exception ex)
        {
            ShowError("获取文件列表失败：\n" + (ex is CloudException ce ? ce.Message : ex.Message));
        }
    }

    private void RenderFiles()
    {
        _files = _files.OrderByDescending(f => f.CreatedAt).ToList();
        var rows = new List<Control>();
        if (_files.Count == 0)
            rows.Add(new TextBlock { Text = "云盘还没有文件。点「上传文件」传一个试试。", Foreground = Brushes.Gray, Margin = new Avalonia.Thickness(0, 6) });
        foreach (var f in _files)
        {
            var row = new StackPanel { Orientation = Avalonia.Layout.Orientation.Horizontal, Spacing = 8, Margin = new Avalonia.Thickness(0, 4) };
            row.Children.Add(new TextBlock
            {
                Text = f.Name,
                FontWeight = FontWeight.SemiBold,
                VerticalAlignment = Avalonia.Layout.VerticalAlignment.Center,
                MaxWidth = 380,
                TextTrimming = TextTrimming.CharacterEllipsis,
            });
            row.Children.Add(new TextBlock
            {
                Text = FormatSize(f.Size) + " · " + (f.CreatedAt > 0 ? DateTimeOffset.FromUnixTimeMilliseconds(f.CreatedAt).LocalDateTime.ToString("MM-dd HH:mm") : ""),
                Foreground = Brushes.Gray,
                VerticalAlignment = Avalonia.Layout.VerticalAlignment.Center,
            });
            row.Children.Add(new Button { Content = "下载", Tag = f });
            row.Children.Add(new Button { Content = "生成口令", Tag = f });
            row.Children.Add(new Button { Content = "删除", Tag = f });
            foreach (var btn in row.Children.OfType<Button>())
            {
                var file = (CloudClient.CloudFile)btn.Tag;
                string label = btn.Content as string;
                btn.Click += async (_, __) =>
                {
                    try
                    {
                        if (label == "下载") await OwnerDownload(file);
                        else if (label == "生成口令") await MakeShare(file);
                        else await DeleteFile(file);
                    }
                    catch (Exception ex)
                    {
                        ShowError(ex is CloudException ce ? ce.Message : ex.Message);
                    }
                };
            }
            rows.Add(row);
        }
        _fileList.ItemsSource = rows;
    }

    private static string FormatSize(long b)
    {
        if (b >= 1L << 30) return (b / (double)(1L << 30)).ToString("0.##") + " GB";
        if (b >= 1L << 20) return (b / (double)(1L << 20)).ToString("0.##") + " MB";
        if (b >= 1L << 10) return (b / (double)(1L << 10)).ToString("0.#") + " KB";
        return b + " B";
    }

    private async Task PickAndUpload()
    {
        ClearMsg();
        var top = TopLevel.GetTopLevel(this);
        if (top == null) return;
        var files = await top.StorageProvider.OpenFilePickerAsync(new FilePickerOpenOptions
        {
            Title = "选择要上传的文件",
            AllowMultiple = false,
        });
        if (files.Count == 0) return;
        string path = files[0].TryGetLocalPath();
        if (string.IsNullOrEmpty(path)) return;

        _uploadBtn.IsEnabled = false;
        _uploadBar.IsVisible = true;
        _uploadBar.Value = 0;
        try
        {
            var last = new double[] { 0 };
            var f = await Task.Run(() => CloudClient.Upload(path, p =>
            {
                if (p - last[0] < 0.01 && p < 1) return;
                last[0] = p;
                Dispatcher.UIThread.Post(() => _uploadBar.Value = p);
            }));
            ShowInfo("上传完成：" + f.Name);
            await LoadFiles();
        }
        catch (Exception ex)
        {
            ShowError(ex is CloudException ce ? ce.Message : "上传失败：" + ex.Message);
        }
        finally
        {
            _uploadBtn.IsEnabled = true;
            _uploadBar.IsVisible = false;
        }
    }

    private async Task OwnerDownload(CloudClient.CloudFile f)
    {
        var dir = SettingsService.I.EnsureDownloadDir();
        ShowInfo("正在下载「" + f.Name + "」…");
        var (name, url) = await Task.Run(async () => await CloudClient.OwnerDownload(f.Id));
        var last = new double[] { 0 };
        string dest = await Task.Run(() => CloudClient.DownloadTo(
            new CloudClient.ResolvedDownload(name, f.Size, url), dir, (done, total) =>
            {
                if (total <= 0) return;
                double p = (double)done / total;
                if (p - last[0] < 0.02 && p < 1) return;
                last[0] = p;
                Dispatcher.UIThread.Post(() => { _statusText.Text = "下载 " + (p * 100).ToString("0") + "%"; });
            }));
        _statusText.Text = "登录后可与手机版共用同一批云文件：上传的资源、生成的口令、收藏空间互通。";
        ShowInfo("已下载到 " + dest);
    }

    private async Task MakeShare(CloudClient.CloudFile f)
    {
        var share = await Task.Run(async () => await CloudClient.Share(f.Id, "code"));
        var text = CloudClient.ShareText(f.Name, share.Token);
        if (TopLevel.GetTopLevel(this)?.Clipboard is { } clip)
            await clip.SetTextAsync(text);
        ShowInfo("口令已生成并复制到剪贴板（24 小时有效）：\n" + share.Token);
    }

    private async Task DeleteFile(CloudClient.CloudFile f)
    {
        await Task.Run(() => CloudClient.Delete(f.Id));
        await LoadFiles();
    }

    private async Task RedeemCode()
    {
        ClearMsg();
        string code = CloudClient.ExtractToken(_codeBox.Text) ?? _codeBox.Text?.Trim();
        if (string.IsNullOrEmpty(code)) { ShowError("先粘贴口令或分享文本。"); return; }
        _redeemBtn.IsEnabled = false;
        try
        {
            var target = await Task.Run(async () => await CloudClient.Redeem(code));
            var dir = SettingsService.I.EnsureDownloadDir();
            ShowInfo("开始下载「" + target.Name + "」…");
            var last = new double[] { 0 };
            string dest = await Task.Run(() => CloudClient.DownloadTo(target, dir, (done, total) =>
            {
                if (total <= 0) return;
                double p = (double)done / total;
                if (p - last[0] < 0.02 && p < 1) return;
                last[0] = p;
                Dispatcher.UIThread.Post(() => { _statusText.Text = "口令下载 " + (p * 100).ToString("0") + "%"; });
            }));
            ShowInfo("已下载到 " + dest);
            _statusText.Text = "登录后可与手机版共用同一批云文件：上传的资源、生成的口令、收藏空间互通。";
        }
        catch (Exception ex)
        {
            ShowError(ex is CloudException ce ? ce.Message : "口令下载失败：" + ex.Message);
        }
        finally
        {
            _redeemBtn.IsEnabled = true;
        }
    }
}
