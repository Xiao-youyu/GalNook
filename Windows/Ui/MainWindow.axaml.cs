using System;
using Avalonia.Controls;
using Avalonia.Controls.Primitives;
using Avalonia.Markup.Xaml;
using Avalonia.Media;
using GalNook.Core;

namespace GalNook.Ui;

public partial class MainWindow : Window
{
    private readonly WorksView _works = new();
    private readonly FavoritesView _favorites = new();
    private readonly PushView _push = new();
    private readonly SettingsView _settings = new();
    private readonly CloudView _cloud = new();
    private readonly DetailView _detail = new();
    private readonly Grid _host;
    private readonly StackPanel _navPanel;

    private static readonly (string Glyph, string Label)[] NavItems =
    {
        ("\uE71D", "作品"),
        ("\uE735", "收藏"),
        ("\uE72E", "推送"),
        ("\uE713", "设置"),
        ("\uE8F4", "云文件"),
    };

    public MainWindow()
    {
        AvaloniaXamlLoader.Load(this);
        _host = this.FindControl<Grid>("Host");
        _navPanel = this.FindControl<StackPanel>("NavPanel");
        OverlayService.Attach(this.FindControl<Panel>("OverlayHost"), this.FindControl<ContentControl>("OverlaySlot"));
        BuildNav();
        foreach (var v in new Control[] { _works, _favorites, _push, _settings, _cloud, _detail })
            _host.Children.Add(v);
        _works.OpenWorkRequest += w => ShowDetail(w);
        _favorites.OpenWorkRequest += w => ShowDetail(w);
        _detail.BackRequest += () => Select(_lastNav);
        Select(0);
        _push.InitOnStart();
    }

    private void BuildNav()
    {
        for (int i = 0; i < NavItems.Length; i++)
        {
            int idx = i;
            var panel = new StackPanel { Orientation = Avalonia.Layout.Orientation.Horizontal, Spacing = 12 };
            panel.Children.Add(new TextBlock { Text = NavItems[i].Glyph, FontFamily = (FontFamily)this.FindResource("IconFont"), FontSize = 16, VerticalAlignment = Avalonia.Layout.VerticalAlignment.Center });
            panel.Children.Add(new TextBlock { Text = NavItems[i].Label, VerticalAlignment = Avalonia.Layout.VerticalAlignment.Center });
            var btn = new ToggleButton { Classes = { "nav" }, Content = panel, Tag = i };
            btn.Click += (_, __) => Select(idx);
            _navPanel.Children.Add(btn);
        }
    }

    private int _lastNav;

    private void Select(int index)
    {
        Control target = index switch
        {
            1 => _favorites,
            2 => _push,
            3 => _settings,
            4 => _cloud,
            _ => _works,
        };
        _lastNav = index;
        if (index == 1) _favorites.Refresh();
        if (index == 4) _cloud.Refresh();
        foreach (var child in _navPanel.Children)
            if (child is ToggleButton tb) tb.IsChecked = tb.Tag as int? == index;
        foreach (Control c in _host.Children) c.IsVisible = c == target;
    }

    private void ShowDetail(WorkSummary w)
    {
        _detail.Open(w);
        foreach (Control c in _host.Children) c.IsVisible = c == _detail;
        foreach (var child in _navPanel.Children)
            if (child is ToggleButton tb) tb.IsChecked = false;
    }
}
