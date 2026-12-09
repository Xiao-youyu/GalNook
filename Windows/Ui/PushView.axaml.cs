using System;
using System.Linq;
using Avalonia.Controls;
using Avalonia.Interactivity;
using Avalonia.Markup.Xaml;
using Avalonia.Media;
using Avalonia.Threading;
using GalNook.Data;

namespace GalNook.Ui;

public partial class PushView : UserControl
{
    private readonly DispatcherTimer _timer;
    private ToggleSwitch _switch; private StackPanel _addr; private StackPanel _device; private TextBlock _state; private Button _browser;

    public PushView()
    {
        AvaloniaXamlLoader.Load(this);
        _switch = this.FindControl<ToggleSwitch>("EnableSwitch");
        _addr = this.FindControl<StackPanel>("AddrPanel");
        _device = this.FindControl<StackPanel>("DevicePanel");
        _state = this.FindControl<TextBlock>("StateText");
        _browser = this.FindControl<Button>("OpenBrowserBtn");
        _switch.IsChecked = SettingsService.I.PushEnabled;
        _switch.IsCheckedChanged += (_, __) =>
        {
            SettingsService.I.PushEnabled = _switch.IsChecked == true;
            SettingsService.I.Save();
            if (SettingsService.I.PushEnabled) { PushServer.I.Init(); PushServer.I.EnsureStarted(); }
            else PushServer.I.Stop();
        };
        _browser.Click += OnOpenBrowserHandler;
        _timer = new DispatcherTimer { Interval = TimeSpan.FromSeconds(2) };
        _timer.Tick += (_, __) => Refresh();
        _timer.Start();
        Refresh();
    }

    private void OnOpenBrowser(object s, RoutedEventArgs e) => OpenBrowserNow();

    private void OnOpenBrowserHandler(object s, RoutedEventArgs e) => OpenBrowserNow();

    private void OpenBrowserNow()
    {
        try
        {
            var ip = PushServer.I.Addresses().FirstOrDefault();
            if (ip != null)
                System.Diagnostics.Process.Start(new System.Diagnostics.ProcessStartInfo("http://" + ip + ":" + PushServer.Port) { UseShellExecute = true });
        }
        catch { }
    }

    public void InitOnStart()
    {
        if (SettingsService.I.PushEnabled) { PushServer.I.Init(); PushServer.I.EnsureStarted(); }
    }

    private void Refresh()
    {
        bool enabled = SettingsService.I.PushEnabled && _switch.IsChecked == true;
        _addr.Children.Clear();
        _device.Children.Clear();
        if (!enabled)
        {
            _state.Text = "推送服务已关闭。";
            _browser.IsVisible = false;
            return;
        }
        _browser.IsVisible = true;
        var addrs = PushServer.I.Addresses();
        if (addrs.Count == 0)
            _addr.Children.Add(new TextBlock { Text = "没有找到局域网地址，检查一下网络连接。", Foreground = Brushes.Gray, FontSize = 12 });
        int i = 0;
        foreach (var ip in addrs)
        {
            var text = new TextBlock
            {
                Text = "http://" + ip + ":" + PushServer.Port,
                FontSize = i == 0 ? 16 : 13,
                FontWeight = i == 0 ? Avalonia.Media.FontWeight.SemiBold : Avalonia.Media.FontWeight.Normal,
                Foreground = i == 0 ? new SolidColorBrush(Color.FromRgb(0x2F, 0x6B, 0x1F)) : Brushes.Gray,
            };
            _addr.Children.Add(text);
            i++;
        }
        _state.Text = PushServer.I.IsRunning
            ? "服务运行中 · 已推送 " + PushServer.I.Count + " 部作品"
            : "服务未运行";
        var devices = PushServer.I.Devices();
        if (devices.Count == 0)
            _device.Children.Add(new TextBlock { Text = "还没有设备打开这个地址。", Foreground = Brushes.Gray, FontSize = 12 });
        foreach (var d in devices)
            _device.Children.Add(new TextBlock { Text = "· " + d.Name, FontSize = 13 });
    }
}
