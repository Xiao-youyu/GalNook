using System;
using Avalonia.Controls;
using Avalonia.Interactivity;
using Avalonia.Markup.Xaml;
using GalNook.Data;

namespace GalNook.Ui;

public partial class SettingsView : UserControl
{
    private ToggleSwitch _r18; private ToggleSwitch _onlyPrimary;
    // 代码里改 IsChecked（初始化、确认开启）时置真，避免 IsCheckedChanged 把自己的
    // 程序化改动当成用户点击：那正是「点确定后又倒计时、R18 永远开不上」的根源。
    private bool _suppressR18Event;

    void SetChecked(bool v)
    {
        _suppressR18Event = true;
        _r18.IsChecked = v;
        _suppressR18Event = false;
    }
    private TextBox _searchGal; private TextBlock _about;

    public SettingsView()
    {
        AvaloniaXamlLoader.Load(this);
        _r18 = this.FindControl<ToggleSwitch>("R18Switch");
        _onlyPrimary = this.FindControl<ToggleSwitch>("OnlyPrimarySwitch");
        _searchGal = this.FindControl<TextBox>("SearchGalBox");
        _about = this.FindControl<TextBlock>("AboutText");

        SetChecked(SettingsService.I.R18);
        _onlyPrimary.IsChecked = SettingsService.I.OnlyPrimarySearchGal;
        _searchGal.Text = SettingsService.I.SearchGalBase;
        _about.Text = "GalNook for Windows " + typeof(SettingsView).Assembly.GetName().Version?.ToString(3);

        _r18.IsCheckedChanged += (_, __) =>
        {
            if (_suppressR18Event) return;
            if (_r18.IsChecked == true)
            {
                // 开启 R18 时弹与手机端一致的提醒，3 秒后才能关闭弹窗
                SetChecked(false);
                OverlayService.Show(new R18Notice(() =>
                {
                    SettingsService.I.R18 = true;
                    SettingsService.I.Save();
                    SetChecked(true);
                }, onDecline: null));
            }
            else
            {
                SettingsService.I.R18 = false;
                SettingsService.I.Save();
            }
        };
        _onlyPrimary.IsCheckedChanged += (_, __) => { SettingsService.I.OnlyPrimarySearchGal = _onlyPrimary.IsChecked == true; SettingsService.I.Save(); };
    }

    private void OnSaveSearchGal(object s, RoutedEventArgs e)
    {
        SettingsService.I.SearchGalBase = _searchGal.Text?.Trim() ?? SearchGalClient.DefaultBase;
        SettingsService.I.Save();
    }

    private void OnGithub(object s, RoutedEventArgs e)
    {
        try { System.Diagnostics.Process.Start(new System.Diagnostics.ProcessStartInfo("https://github.com/Xiao-youyu/GalNook.git") { UseShellExecute = true }); } catch { }
    }
}
