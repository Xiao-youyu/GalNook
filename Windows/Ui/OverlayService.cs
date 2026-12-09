using System;
using System.Collections.Generic;
using Avalonia;
using Avalonia.Controls;
using Avalonia.Layout;
using Avalonia.Media;

namespace GalNook.Ui;

/**
 * 应用内覆盖层弹窗：不弹系统窗口，全部在主窗口上叠暗色遮罩 + 圆角内容卡。
 * 支持叠层（表情包原图叠在角色弹窗上），关闭只关最上层。
 */
public static class OverlayService
{
    private static Panel _host;
    private static ContentControl _slot;
    private static readonly Stack<Control> Stack = new();

    public static void Attach(Panel host, ContentControl slot)
    {
        _host = host;
        _slot = slot;
        Render();
    }

    public static void Show(Control content)
    {
        Stack.Push(content);
        Render();
    }

    public static void CloseTop()
    {
        if (Stack.Count > 0) Stack.Pop();
        Render();
    }

    public static void CloseAll()
    {
        Stack.Clear();
        Render();
    }

    public static bool IsOpen => Stack.Count > 0;

    private static void Render()
    {
        if (_host == null) return;
        if (Stack.Count == 0)
        {
            _host.IsVisible = false;
            _slot.Content = null;
            return;
        }
        var top = Stack.Peek();
        var card = new Border
        {
            Background = Brushes.White,
            CornerRadius = new CornerRadius(18),
            BoxShadow = BoxShadows.Parse("0 18 50 0 #33000000, 0 4 12 0 #22000000"),
            ClipToBounds = true,
            Child = top,
        };
        var close = new Button
        {
            Content = new TextBlock { Text = "\uE711", FontFamily = (FontFamily)Application.Current.Resources["IconFont"], FontSize = 13 },
            Classes = { "iconbtn" },
            Width = 32, Height = 32,
            HorizontalAlignment = HorizontalAlignment.Right,
            VerticalAlignment = VerticalAlignment.Top,
            Margin = new Thickness(0, 12, 12, 0),
        };
        close.Click += (_, __) => CloseTop();
        var layer = new Panel { Children = { card, close } };
        _slot.Content = layer;
        _host.IsVisible = true;
    }
}
