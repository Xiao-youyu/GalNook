using System;
using System.Linq;
using System.Threading.Tasks;
using Avalonia;
using Avalonia.Controls;
using Avalonia.Interactivity;
using Avalonia.Layout;
using Avalonia.Markup.Xaml;
using Avalonia.Media;
using Avalonia.Media.Imaging;
using Avalonia.Threading;
using GalNook.Core;
using GalNook.Data;

namespace GalNook.Ui;

public partial class FavoritesView : UserControl
{
    public event Action<WorkSummary> OpenWorkRequest;

    private WrapPanel _works; private TextBlock _status;

    public FavoritesView()
    {
        AvaloniaXamlLoader.Load(this);
        _works = this.FindControl<WrapPanel>("WorksPanel");
        _status = this.FindControl<TextBlock>("StatusText");
    }

    public void Refresh()
    {
        _works.Children.Clear();
        var items = FavoritesService.I.Items;
        if (items.Count == 0)
        {
            _status.Text = "还没有收藏。在作品详情页点「收藏」加进来。";
            _status.IsVisible = true;
            return;
        }
        _status.IsVisible = false;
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
            _works.Children.Add(Card(summary, f));
        }
    }

    private Control Card(WorkSummary w, FavoritesService.FavItem f)
    {
        var cover = new Image { Width = 168, Height = 236, Stretch = Stretch.UniformToFill };
        var coverBorder = new Border
        {
            Child = cover,
            CornerRadius = new CornerRadius(12),
            ClipToBounds = true,
            Background = new SolidColorBrush(Color.FromRgb(0xE6, 0xE9, 0xDD)),
            Width = 168, Height = 236,
        };
        var stack = new StackPanel { Children = { coverBorder } };
        stack.Children.Add(new TextBlock
        {
            Text = w.DisplayTitle,
            FontWeight = FontWeight.SemiBold,
            FontSize = 13,
            TextWrapping = TextWrapping.Wrap,
            MaxHeight = 40,
            Margin = new Thickness(2, 10, 0, 0),
        });
        var meta = new StackPanel { Orientation = Orientation.Horizontal, Margin = new Thickness(2, 6, 0, 0) };
        meta.Children.Add(new TextBlock
        {
            Text = string.Join(" · ", new[] { f.Company, f.ReleaseDate is { Length: >= 4 } rd ? rd.Substring(0, Math.Min(10, rd.Length)) : f.ReleaseDate }.Where(x => !string.IsNullOrEmpty(x))),
            FontSize = 11, Classes = { "muted" }, TextTrimming = TextTrimming.CharacterEllipsis,
        });
        var unfav = new Button { Content = "取消收藏", Classes = { "link", "small" }, Padding = new Thickness(8, 2) };
        var captured = w;
        unfav.Click += (_, __) =>
        {
            FavoritesService.I.Toggle(captured);
            Refresh();
        };
        meta.Children.Add(unfav);
        stack.Children.Add(meta);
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
