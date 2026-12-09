using System;
using System.Collections.Generic;
using System.IO;
using System.Text.Json;

using GalNook.Core;

namespace GalNook.Data;

/** 本地收藏：%APPDATA%\GalNook\favorites.json，从手机端「收藏」移植。 */
public class FavoritesService
{
    public static readonly FavoritesService I = new();

    public class FavItem
    {
        public string Id { get; set; }
        public string Title { get; set; }
        public string TitleZh { get; set; }
        public string CoverUrl { get; set; }
        public string Company { get; set; }
        public string ReleaseDate { get; set; }
        public string RatingText { get; set; }
        public string RatingScale { get; set; }
        public string RatingSource { get; set; }
    }

    private readonly List<FavItem> _items = new();
    private readonly string _file;

    public FavoritesService()
    {
        var dir = Path.Combine(Environment.GetFolderPath(Environment.SpecialFolder.ApplicationData), "GalNook");
        Directory.CreateDirectory(dir);
        _file = Path.Combine(dir, "favorites.json");
        try
        {
            if (!File.Exists(_file)) return;
            using var doc = JsonDocument.Parse(File.ReadAllText(_file));
            if (doc.RootElement.ValueKind != JsonValueKind.Array) return;
            foreach (var e in doc.RootElement.EnumerateArray())
            {
                string S(string k) => e.TryGetProperty(k, out var v) && v.ValueKind == JsonValueKind.String ? v.GetString() : null;
                _items.Add(new FavItem
                {
                    Id = S("id"), Title = S("title"), TitleZh = S("titleZh"), CoverUrl = S("coverUrl"),
                    Company = S("company"), ReleaseDate = S("releaseDate"),
                    RatingText = S("ratingText"), RatingScale = S("ratingScale"), RatingSource = S("ratingSource"),
                });
            }
        }
        catch { }
    }

    public IReadOnlyList<FavItem> Items => _items;

    public bool IsFav(string id) => _items.Exists(f => f.Id == id);

    public bool Toggle(WorkSummary w)
    {
        var existing = _items.FindIndex(f => f.Id == w.Id);
        bool added;
        if (existing >= 0) { _items.RemoveAt(existing); added = false; }
        else
        {
            var r = w.Best;
            _items.Insert(0, new FavItem
            {
                Id = w.Id, Title = w.Title, TitleZh = w.TitleZh, CoverUrl = w.CoverUrl,
                Company = w.Company, ReleaseDate = w.ReleaseDate,
                RatingText = r?.Display, RatingScale = r?.ScaleLabel, RatingSource = r?.SourceLabel,
            });
            added = true;
        }
        Save();
        return added;
    }

    private void Save()
    {
        try
        {
            var sb = new System.Text.StringBuilder("[");
            for (int i = 0; i < _items.Count; i++)
            {
                var f = _items[i];
                sb.Append('{');
                sb.Append("\"id\":").Append(JsonStr(f.Id)).Append(',');
                sb.Append("\"title\":").Append(JsonStr(f.Title)).Append(',');
                sb.Append("\"titleZh\":").Append(JsonStr(f.TitleZh)).Append(',');
                sb.Append("\"coverUrl\":").Append(JsonStr(f.CoverUrl)).Append(',');
                sb.Append("\"company\":").Append(JsonStr(f.Company)).Append(',');
                sb.Append("\"releaseDate\":").Append(JsonStr(f.ReleaseDate)).Append(',');
                sb.Append("\"ratingText\":").Append(JsonStr(f.RatingText)).Append(',');
                sb.Append("\"ratingScale\":").Append(JsonStr(f.RatingScale)).Append(',');
                sb.Append("\"ratingSource\":").Append(JsonStr(f.RatingSource));
                sb.Append('}');
                if (i < _items.Count - 1) sb.Append(',');
            }
            sb.Append(']');
            File.WriteAllText(_file, sb.ToString());
        }
        catch { }
    }

    private static string JsonStr(string s) =>
        "\"" + System.Text.RegularExpressions.Regex.Replace(s ?? "", "[\"\\\\]", m => "\\" + m.Value) + "\"";
}
