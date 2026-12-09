using System;
using System.Collections.Generic;
using System.Text.Json;
using System.Threading.Tasks;
using GalNook.Core;

namespace GalNook.Data;

/** VNDB Kana API——次选数据源。NextMoe 不可用时自动降级到这里。 */
public class VndbClient
{
    private readonly string _endpoint = "https://api.vndb.org/kana/vn";
    private const string Fields = "id,title,alttitle,image.url,image.thumbnail,released,rating,votecount,developers.name,titles.lang,titles.title,titles.latin";

    public List<WorkSummary> Search(string query, int limit = 24)
    {
        var body = "{\"filters\":[\"search\",\"=\",\"" + JsonEsc(query) + "\"],\"fields\":\"" + Fields + "\",\"results\":" + limit + ",\"sort\":\"searchrank\"}";
        return Parse(Http.PostJson(_endpoint, body));
    }

    public List<WorkSummary> Page(int page, int limit = 24)
    {
        var body = "{\"filters\":[],\"fields\":\"" + Fields + "\",\"results\":" + limit + ",\"sort\":\"rating\",\"page\":" + page + "}";
        return Parse(Http.PostJson(_endpoint, body));
    }

    public WorkSummary ById(string vndbId)
    {
        var body = "{\"filters\":[\"id\",\"=\",\"" + JsonEsc(vndbId) + "\"],\"fields\":\"" + Fields + "\",\"results\":1}";
        return Parse(Http.PostJson(_endpoint, body)).Count > 0 ? Parse(Http.PostJson(_endpoint, body))[0] : null;
    }

    private List<WorkSummary> Parse(string json)
    {
        var list = new List<WorkSummary>();
        using var root = JsonDocument.Parse(json);
        if (!root.RootElement.TryGetProperty("results", out var arr) || arr.ValueKind != JsonValueKind.Array) return list;
        foreach (var o in arr.EnumerateArray())
        {
            double rating = o.TryGetProperty("rating", out var r) && r.ValueKind == JsonValueKind.Number ? r.GetDouble() : double.NaN;
            string company = null;
            if (o.TryGetProperty("developers", out var dev) && dev.ValueKind == JsonValueKind.Array)
            {
                foreach (var d in dev.EnumerateArray())
                {
                    if (d.TryGetProperty("name", out var dn) && dn.ValueKind == JsonValueKind.String) company = dn.GetString();
                    break;
                }
            }
            list.Add(new WorkSummary
            {
                Id = "vndb:" + S(o, "id"),
                Title = S(o, "title"),
                TitleZh = ZhTitle(o),
                Company = company,
                ReleaseDate = S(o, "released"),
                CoverUrl = Obj(o, "image") is { } im && S(im, "url") is { Length: > 0 } iu ? iu : null,
                Ratings = double.IsNaN(rating)
                    ? new List<WorkRating>()
                    : new List<WorkRating> { new() { Source = GalSource.Vndb, SourceKey = "vndb", Score = rating, Scale = 100.0, Votes = o.TryGetProperty("votecount", out var vc) && vc.ValueKind == JsonValueKind.Number ? vc.GetInt32() : 0 } },
                Source = GalSource.Vndb,
            });
        }
        return list;
    }

    private static string ZhTitle(JsonElement o)
    {
        if (!o.TryGetProperty("titles", out var titles) || titles.ValueKind != JsonValueKind.Array) return null;
        foreach (var t in titles.EnumerateArray())
        {
            string lang = S(t, "lang");
            if (lang == "zh-Hans" || lang == "zh")
            {
                string v = S(t, "title");
                return string.IsNullOrEmpty(v) ? null : v;
            }
        }
        return null;
    }

    private static string S(JsonElement o, string key) =>
        o.TryGetProperty(key, out var v) && v.ValueKind == JsonValueKind.String ? v.GetString() : null;

    private static JsonElement? Obj(JsonElement o, string key) =>
        o.TryGetProperty(key, out var v) && v.ValueKind == JsonValueKind.Object ? v : (JsonElement?)null;

    private static string JsonEsc(string s)
    {
        var sb = new System.Text.StringBuilder();
        foreach (var c in s ?? "")
        {
            if (c == 34 || c == 92) sb.Append((char)92);
            sb.Append(c);
        }
        return sb.ToString();
    }
}
