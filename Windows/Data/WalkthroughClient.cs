using System;
using System.Collections.Generic;
using System.Linq;
using System.Text.Json;
using System.Threading;
using GalNook.Core;

namespace GalNook.Data;

/**
 * 攻略路线数据源。主力：NextMoe /v2/catalog/walkthroughs（结构化 chart：章节/结局/选项段）。
 * 接口很慢（实测 4–30 秒），R18 作品在 nsfw=false 时会挂到超时，失败或为空再用 nsfw=true 重试一次。
 */
public class WalkthroughClient
{
    private readonly string _baseUrl = ""; // 开源版不内置线路：NextMoe 地址自填
    public bool LastNsfwFallback { get; private set; }

    public WalkthroughSummary ParseSummary(JsonElement o)
    {
        var chars = new List<WtCharacter>();
        if (o.TryGetProperty("characters", out var carr) && carr.ValueKind == JsonValueKind.Array)
            foreach (var c in carr.EnumerateArray())
                chars.Add(new WtCharacter
                {
                    Key = S(c, "key"),
                    Name = Localized(c, "display_name") ?? (Blank(S(c, "display_name")) ? S(c, "name") : S(c, "display_name")),
                    CharacterId = Blank(S(c, "character_id")) ? null : S(c, "character_id"),
                });
        return new WalkthroughSummary
        {
            Id = S(o, "id"),
            WorkId = S(o, "work_id"),
            Source = S(o, "source"),
            SourceUrl = Blank(S(o, "source_url")) ? null : S(o, "source_url"),
            SourceAuthor = Blank(S(o, "source_author")) ? null : S(o, "source_author"),
            SourceUpdatedOn = Blank(S(o, "source_updated_on")) ? null : S(o, "source_updated_on"),
            Lang = S(o, "lang"),
            EndingCount = IntOf(o, "ending_count"),
            SaveCount = IntOf(o, "save_count"),
            SegmentCount = IntOf(o, "segment_count"),
            Characters = chars,
        };
    }

    public List<WalkthroughSummary> List(string workId, bool nsfw = true)
    {
        LastNsfwFallback = false;
        Exception firstError = null;
        var first = FetchOrNull(workId, nsfw, ref firstError);
        if (first is { Count: > 0 }) return first;
        if (!nsfw)
        {
            Exception unused = null;
            var retry = FetchOrNull(workId, true, ref unused);
            if (retry is { Count: > 0 }) { LastNsfwFallback = true; return retry; }
        }
        if (firstError != null) throw firstError;
        return new();
    }

    private List<WalkthroughSummary> FetchOrNull(string workId, bool nsfw, ref Exception lastError)
    {
        if (string.IsNullOrEmpty(_baseUrl)) return new(); // 未配置 NextMoe 地址时直接返回空
        string url = _baseUrl + "/catalog/walkthroughs?work_id=" + NextMoeClient.Enc(workId) + "&limit=20" + (nsfw ? "&nsfw=true" : "");
        // 重试一次，覆盖偶发的连接被重置。
        for (int attempt = 0; attempt < 2; attempt++)
        {
            try
            {
                using var root = JsonDocument.Parse(Http.Get(url, null, 45000));
                if (!root.RootElement.TryGetProperty("items", out var arr) || arr.ValueKind != JsonValueKind.Array) return new();
                var list = new List<WalkthroughSummary>();
                foreach (var it in arr.EnumerateArray()) list.Add(ParseSummary(it));
                return list;
            }
            catch (Exception t)
            {
                lastError = t;
                if (attempt == 0) Thread.Sleep(800);
            }
        }
        return null;
    }

    public WalkthroughChart Chart(string id, bool nsfw = true)
    {
        if (string.IsNullOrEmpty(_baseUrl)) throw new InvalidOperationException("未配置 NextMoe 地址");
        string url = _baseUrl + "/catalog/walkthroughs/" + NextMoeClient.Enc(id) + "?view=full" + (nsfw ? "&nsfw=true" : "");
        using var o = JsonDocument.Parse(Http.Get(url, null, 45000));
        var chart = o.RootElement.TryGetProperty("chart", out var c) && c.ValueKind == JsonValueKind.Object ? c : (JsonElement?)null;
        var ce = chart ?? default;

        var sections = new List<WtSection>();
        foreach (var s in Objects(chart, "sections"))
            sections.Add(new WtSection
            {
                Key = S(s, "key"),
                Title = Localized(s, "title") ?? S(s, "title"),
                CharacterKeys = Strings(s, "character_keys"),
            });

        var endings = new List<WtEnding>();
        foreach (var e in Objects(chart, "endings"))
            endings.Add(new WtEnding
            {
                Key = S(e, "key"),
                Name = Localized(e, "name") ?? S(e, "name"),
                Type = EndingTypeExt.Of(S(e, "ending_type")),
                CharacterKeys = Strings(e, "character_keys"),
            });

        var segments = new List<WtSegment>();
        foreach (var g in Objects(chart, "segments"))
        {
            var from = Obj(g, "from_node");
            var to = Obj(g, "to_node");
            var steps = new List<WtStep>();
            foreach (var st in Objects(g, "steps"))
            {
                string text = Localized(st, "text") ?? S(st, "text");
                if (string.IsNullOrWhiteSpace(text) || text.Equals("null", StringComparison.OrdinalIgnoreCase)) continue;
                var alts = Objects(st, "alternatives")
                    .Select(a => Localized(a, "text") ?? S(a, "text"))
                    .Where(x => !string.IsNullOrWhiteSpace(x) && !x.Equals("null", StringComparison.OrdinalIgnoreCase))
                    .ToList();
                string remark = (Localized(st, "remark") ?? S(st, "remark"));
                if (string.IsNullOrWhiteSpace(remark) || remark.Equals("null", StringComparison.OrdinalIgnoreCase)) remark = null;
                steps.Add(new WtStep { Type = S(st, "step_type"), Text = text, Alternatives = alts, Remark = remark, SaveKey = Blank(S(st, "save_key")) ? null : S(st, "save_key") });
            }
            // 条件优先 condition_localized（中文机翻），再 localized.condition 与原始 condition。
            string condition = LocalizedValue(g, "condition_localized")
                ?? Localized(g, "condition")
                ?? (Blank(S(g, "condition")) || S(g, "condition").Equals("null", StringComparison.OrdinalIgnoreCase) ? null : S(g, "condition"));
            segments.Add(new WtSegment
            {
                Key = S(g, "key"),
                SectionKey = Blank(S(g, "section_key")) ? null : S(g, "section_key"),
                FromNodeType = from is { } f ? S(f, "node_type") : null,
                FromNodeKey = from is { } f2 ? S(f2, "key") : null,
                ToNodeType = to is { } t1 ? S(t1, "node_type") : null,
                ToNodeKey = to is { } t2 ? S(t2, "key") : null,
                Condition = condition,
                RequiresEndingKeys = Strings(g, "requires_ending_keys"),
                Steps = steps,
            });
        }

        JsonElement? entry = Objects(chart, "entries").FirstOrDefault();
        return new WalkthroughChart
        {
            Summary = ParseSummary(o.RootElement),
            Sections = sections,
            Endings = endings,
            Segments = segments,
            EntryLabel = entry is { } en ? (Localized(en, "label") ?? S(en, "label")) : null,
        };
    }

    /** 读取形如 {"zh-Hans":{"value":"..."}} 的本地化字段（机翻也收）。 */
    private static string LocalizedValue(JsonElement o, string key)
    {
        if (!(Obj(o, key) is { } loc)) return null;
        foreach (var lang in new[] { "zh-Hans", "zh-Hant", "zh" })
        {
            if (loc.TryGetProperty(lang, out var entry) && entry.ValueKind == JsonValueKind.Object
                && entry.TryGetProperty("value", out var v) && v.ValueKind == JsonValueKind.String)
            {
                var s = v.GetString();
                if (!string.IsNullOrWhiteSpace(s) && !s.Equals("null", StringComparison.OrdinalIgnoreCase)) return s;
            }
        }
        return null;
    }

    private static string Localized(JsonElement o, string key)
    {
        if (!(Obj(o, "localized") is { } loc)) return null;
        foreach (var lang in new[] { "zh-Hans", "zh-Hant", "zh" })
        {
            if (loc.TryGetProperty(lang, out var entry) && entry.ValueKind == JsonValueKind.Object
                && entry.TryGetProperty("value", out var v) && v.ValueKind == JsonValueKind.String)
            {
                var s = v.GetString();
                if (!string.IsNullOrWhiteSpace(s)) return s;
            }
        }
        return null;
    }

    private static IEnumerable<JsonElement> Objects(JsonElement? parent, string key)
    {
        if (parent is { } p && p.ValueKind == JsonValueKind.Object && p.TryGetProperty(key, out var arr) && arr.ValueKind == JsonValueKind.Array)
            foreach (var it in arr.EnumerateArray())
                if (it.ValueKind == JsonValueKind.Object) yield return it;
    }

    private static List<string> Strings(JsonElement o, string key)
    {
        var list = new List<string>();
        if (o.TryGetProperty(key, out var arr) && arr.ValueKind == JsonValueKind.Array)
            foreach (var it in arr.EnumerateArray())
                if (it.ValueKind == JsonValueKind.String && !string.IsNullOrEmpty(it.GetString())) list.Add(it.GetString());
        return list;
    }

    private static JsonElement? Obj(JsonElement o, string key) =>
        o.ValueKind == JsonValueKind.Object && o.TryGetProperty(key, out var v) && v.ValueKind == JsonValueKind.Object ? v : (JsonElement?)null;

    private static string S(JsonElement o, string key) =>
        o.ValueKind == JsonValueKind.Object && o.TryGetProperty(key, out var v) && v.ValueKind == JsonValueKind.String ? v.GetString() : null;

    private static bool Blank(string s) => string.IsNullOrEmpty(s);

    private static int IntOf(JsonElement o, string key) =>
        o.TryGetProperty(key, out var v) && v.ValueKind == JsonValueKind.Number ? v.GetInt32() : 0;
}
