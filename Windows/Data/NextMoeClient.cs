using System;
using System.Collections.Generic;
using System.Linq;
using System.Text.Json;
using System.Threading.Tasks;
using GalNook.Core;

namespace GalNook.Data;

/**
 * NextMoe·未萌 开放 API (v2)——主选数据源。
 * 集合响应没有 {code,data} 外壳，items 就是数组；翻页只有 next_cursor。
 * 带 Bearer 密钥走 60 次/分·50,000 次/日 应用额度。
 */
public class NextMoeClient
{
    public const string DefaultBase = ""; // 开源版不内置线路，设置页或源码自填
    /** NextMoe 应用密钥：开源版不内置，可在 NextMoe 控制台铸造后填入此常量（留空走匿名额度）。 */
    public const string ApiKey = "";

    public string BaseUrl { get; set; } = DefaultBase;
    private string AuthGet(string url, int timeoutMs = 15000) =>
        string.IsNullOrEmpty(ApiKey)
            ? Http.Get(url, null, timeoutMs)
            : Http.Get(url, new Dictionary<string, string> { ["Authorization"] = "Bearer " + ApiKey }, timeoutMs);

    public Task<string> AuthGetAsync(string url, int timeoutMs = 15000) =>
        string.IsNullOrEmpty(ApiKey)
            ? Http.GetAsync(url, null, timeoutMs)
            : Http.GetAsync(url, new Dictionary<string, string> { ["Authorization"] = "Bearer " + ApiKey }, timeoutMs);

    /** 列表只需要标题/封面/评分；include 越多服务端越慢（实测 titles+covers 快一倍）。 */
    private const string IncludeList = "titles,covers,ratings";

    public record Page(List<WorkSummary> Items, string NextCursor);

    public Page ListWorks(
        string query = null, string sort = "popularity", string cursor = null, int limit = 24,
        string tagId = null, string companyId = null, string olang = null, string contentRating = null,
        string platform = null, int? year = null, double? minScore = null, bool nsfw = false)
    {
        var p = new List<(string k, string v)>
        {
            ("limit", limit.ToString()), ("include", IncludeList), ("nsfw", nsfw ? "true" : "false"),
        };
        if (!string.IsNullOrWhiteSpace(query))
        {
            p.Add(("q", query));
            if (sort != "all") p.Add(("sort", sort == "popularity" ? "relevance" : sort));
        }
        else if (sort != "all") p.Add(("sort", sort));
        if (cursor != null) p.Add(("cursor", cursor));
        if (tagId != null) p.Add(("tag_id", tagId));
        if (companyId != null) p.Add(("company_id", companyId));
        if (olang != null) p.Add(("olang", olang));
        if (contentRating != null) p.Add(("content_rating", contentRating));
        if (platform != null) p.Add(("platform", platform));
        if (year != null) p.Add(("year", year.Value.ToString()));
        if (minScore != null) p.Add(("score_min", minScore.Value.ToString()));

        var json = AuthGet(BaseUrl + "/v2/catalog/works?" + Encode(p));
        using var root = JsonDocument.Parse(json);
        var items = new List<WorkSummary>();
        if (root.RootElement.TryGetProperty("items", out var arr) && arr.ValueKind == JsonValueKind.Array)
            foreach (var it in arr.EnumerateArray()) items.Add(ParseSummary(it));
        string next = root.RootElement.TryGetProperty("next_cursor", out var nc) && nc.ValueKind == JsonValueKind.String && !string.IsNullOrWhiteSpace(nc.GetString()) ? nc.GetString() : null;
        return new Page(items, next);
    }

    /** 官方/商店链接（works/{id}/links）。拿不到返回空列表。 */
    public List<(string label, string url)> Links(string workId)
    {
        try
        {
            var root = JsonDocument.Parse(AuthGet(BaseUrl + "/v2/catalog/works/" + workId + "/links", 20000)).RootElement;
            foreach (var keyName in new[] { "items", "links" })
            {
                if (!root.TryGetProperty(keyName, out var arr) || arr.ValueKind != JsonValueKind.Array) continue;
                var list = new List<(string, string)>();
                foreach (var o in arr.EnumerateArray())
                {
                    string url = o.TryGetProperty("url", out var u) && u.ValueKind == JsonValueKind.String ? u.GetString() : null;
                    if (string.IsNullOrEmpty(url)) continue;
                    string label = S(o, "label"); if (string.IsNullOrEmpty(label)) label = S(o, "site"); if (string.IsNullOrEmpty(label)) label = "链接";
                    list.Add((label, url));
                }
                return list;
            }
        }
        catch { }
        return new();
    }

    /**
     * 角色列表。首次经常超时/空返回，这里连取两次；
     * 立绘取 figure，头像取 image（详情页网格 image 优先），CV 取 voices。
     */
    public List<Character> Characters(string workId, bool nsfw = false)
    {
        if (string.IsNullOrEmpty(workId) || workId.StartsWith("vndb:")) return new();
        // NextMoe 的详情系接口在 nsfw=false 口径下对很多作品直接 404（work not found），
        // 第一次失败或为空就换对面口径再试（与 WorkDetail 的双向兜底一致）。
        for (int attempt = 0; attempt < 2; attempt++)
        {
            bool useNsfw = attempt == 0 ? nsfw : !nsfw;
            try
            {
                var cj = JsonDocument.Parse(AuthGet(
                    BaseUrl + "/v2/catalog/works/" + workId + "/characters?limit=40&nsfw=" + (useNsfw ? "true" : "false"),
                    30000)).RootElement;
                var list = new List<Character>();
                if (cj.TryGetProperty("items", out var arr) && arr.ValueKind == JsonValueKind.Array)
                    foreach (var o in arr.EnumerateArray())
                    {
                        string image = Obj(o, "image") is { } io && S(io, "url") is { Length: > 0 } iu ? iu : null;
                        string figure = Obj(o, "figure") is { } fo && S(fo, "url") is { Length: > 0 } fu ? fu : null;
                        var cvs = new List<string>();
                        if (o.TryGetProperty("voices", out var voices) && voices.ValueKind == JsonValueKind.Array)
                            foreach (var v in voices.EnumerateArray())
                            {
                                string n = S(v, "name"); if (string.IsNullOrEmpty(n)) n = S(v, "display_name"); if (string.IsNullOrEmpty(n)) n = S(v, "label");
                                if (!string.IsNullOrEmpty(n)) cvs.Add(n);
                            }
                        list.Add(new Character
                        {
                            Id = S(o, "id"),
                            Name = ZhName(o) ?? S(o, "display_name") ?? "",
                            ImageUrl = image ?? figure,
                            Intro = Blank(S(o, "description")) ? Blank(S(o, "intro")) ? null : S(o, "intro") : S(o, "description"),
                            Cvs = cvs,
                            BustUrl = figure,
                        });
                    }
                if (list.Count > 0) return list;
            }
            catch { }
        }
        return new();
    }

    public WorkDetail WorkDetail(string id, bool nsfw = false)
    {
        JsonElement root;
        try { root = FetchWork(id, nsfw); }
        catch (HttpFailure e) when (e.Status == 404) { root = FetchWork(id, !nsfw); }

        var ratings = ParseRatings(root);
        var tags = new List<Tag>();
        if (root.TryGetProperty("tags", out var tarr) && tarr.ValueKind == JsonValueKind.Array)
            foreach (var o in tarr.EnumerateArray())
                tags.Add(new Tag { Id = S(o, "id"), Name = S(o, "display_name"), IsSexual = BoolOf(o, "is_sexual") });

        var companies = new List<Company>();
        if (root.TryGetProperty("companies", out var carr) && carr.ValueKind == JsonValueKind.Array)
            foreach (var o in carr.EnumerateArray())
                companies.Add(new Company
                {
                    Id = S(o, "id"),
                    Name = ZhName(o) ?? S(o, "display_name"),
                    Kind = Blank(S(o, "company_kind")) ? null : S(o, "company_kind"),
                    Role = Blank(S(o, "attribution_role")) ? null : S(o, "attribution_role"),
                });

        var introList = new List<IntroText>();
        if (root.TryGetProperty("intros", out var iarr) && iarr.ValueKind == JsonValueKind.Array)
            foreach (var o in iarr.EnumerateArray())
            {
                string value = S(o, "value");
                if (string.IsNullOrEmpty(value)) continue;
                introList.Add(new IntroText { Lang = S(o, "lang"), Text = value, Source = Blank(S(o, "source")) ? null : S(o, "source"), IsMachine = BoolOf(o, "is_machine") });
            }
        string intro = introList.FirstOrDefault(x => x.Lang == "zh-Hans")?.Text ?? introList.FirstOrDefault()?.Text;

        var refs = new Dictionary<string, string>();
        if (root.TryGetProperty("refs", out var rarr) && rarr.ValueKind == JsonValueKind.Array)
            foreach (var o in rarr.EnumerateArray())
                refs[S(o, "source")] = S(o, "external_id");

        var relations = new List<Relation>();
        if (root.TryGetProperty("relations", out var relarr) && relarr.ValueKind == JsonValueKind.Array)
            foreach (var o in relarr.EnumerateArray())
            {
                if (!(Obj(o, "work") is { } work)) continue;
                relations.Add(new Relation
                {
                    RelationType = S(o, "relation_type"),
                    Phrase = Blank(S(o, "phrase")) ? S(o, "relation_type") : S(o, "phrase"),
                    WorkId = S(work, "id"),
                    Title = ZhName(work) ?? S(work, "display_name"),
                    CoverUrl = Obj(work, "cover") is { } cov && S(cov, "url") is { Length: > 0 } cu ? cu : null,
                });
            }

        string banner = Obj(root, "banner") is { } b && S(b, "url") is { Length: > 0 } bu ? bu : null;
        string seriesName = Obj(root, "series") is { } se && S(se, "display_name") is { Length: > 0 } sn ? sn : null;
        int? playMinutes = null;
        if (root.TryGetProperty("playtimes", out var parr) && parr.ValueKind == JsonValueKind.Array)
        {
            foreach (var po in parr.EnumerateArray())
            {
                if (po.TryGetProperty("minutes", out var m) && m.ValueKind == JsonValueKind.Number && m.GetInt32() > 0) { playMinutes = m.GetInt32(); break; }
            }
        }

        return new WorkDetail
        {
            Summary = ParseSummary(root, ratings),
            Latin = Blank(S(root, "latin")) ? null : S(root, "latin"),
            Olang = Blank(S(root, "olang")) ? null : S(root, "olang"),
            ContentRating = Blank(S(root, "content_rating")) ? null : S(root, "content_rating"),
            Intro = intro,
            Tags = tags,
            Companies = companies,
            Characters = Characters(id, nsfw),
            PlayMinutes = playMinutes,
            Refs = refs,
            Intros = introList,
            Relations = relations,
            BannerUrl = banner,
            SeriesName = seriesName,
        };
    }

    /** 详情请求本体：标签/简介/关联都要显式 include，否则返回空数组。 */
    private JsonElement FetchWork(string id, bool nsfw) =>
        JsonDocument.Parse(AuthGet(
            BaseUrl + "/v2/catalog/works/" + id + "?view=full&include=tags,intros,relations,covers,playtimes&nsfw=" + (nsfw ? "true" : "false"),
            45000)).RootElement;

    private WorkSummary ParseSummary(JsonElement o, List<WorkRating> ratings = null)
    {
        string company = null;
        if (o.TryGetProperty("companies", out var comps) && comps.ValueKind == JsonValueKind.Array)
        {
            foreach (var c in comps.EnumerateArray())
            {
                company = ZhName(c) ?? S(c, "display_name");
                break;
            }
        }
        return new WorkSummary
        {
            Id = S(o, "id"),
            Title = S(o, "display_name"),
            TitleZh = ZhName(o),
            Company = company,
            ReleaseDate = Blank(S(o, "release_date")) ? null : S(o, "release_date"),
            CoverUrl = Obj(o, "cover") is { } cov && S(cov, "url") is { Length: > 0 } cu ? cu : null,
            Ratings = ratings ?? ParseRatings(o),
            Source = GalSource.NextMoe,
        };
    }

    private List<WorkRating> ParseRatings(JsonElement o)
    {
        var list = new List<WorkRating>();
        if (o.TryGetProperty("ratings", out var arr) && arr.ValueKind == JsonValueKind.Array)
            foreach (var it in arr.EnumerateArray())
            {
                string source = S(it, "source");
                if (!it.TryGetProperty("score", out var sc) || sc.ValueKind != JsonValueKind.Number) continue;
                double score = sc.GetDouble();
                list.Add(new WorkRating
                {
                    Source = GalSourceExt.Of(source),
                    SourceKey = source,
                    Score = score,
                    Scale = ScaleFor.Get(source, score),
                    Votes = it.TryGetProperty("vote_count", out var vc) && vc.ValueKind == JsonValueKind.Number ? vc.GetInt32() : 0,
                });
            }
        return list;
    }

    private static string S(JsonElement o, string key) =>
        o.ValueKind == JsonValueKind.Object && o.TryGetProperty(key, out var v) && v.ValueKind == JsonValueKind.String ? v.GetString() : null;

    private static JsonElement? Obj(JsonElement o, string key) =>
        o.ValueKind == JsonValueKind.Object && o.TryGetProperty(key, out var v) && v.ValueKind == JsonValueKind.Object ? v : (JsonElement?)null;

    private static bool BoolOf(JsonElement o, string key) =>
        o.TryGetProperty(key, out var v) && v.ValueKind == JsonValueKind.True;

    private static bool Blank(string s) => string.IsNullOrEmpty(s);

    private static string ZhName(JsonElement o)
    {
        if (!(Obj(o, "localized") is { } loc)) return null;
        foreach (var lang in new[] { "zh-Hans", "zh-Hant", "zh" })
        {
            if (loc.TryGetProperty(lang, out var entry) && entry.ValueKind == JsonValueKind.Object
                && entry.TryGetProperty("value", out var v) && v.ValueKind == JsonValueKind.String && !string.IsNullOrWhiteSpace(v.GetString()))
                return v.GetString();
        }
        return null;
    }

    /** 会社搜索命中（/v2/catalog/search?object=company）。 */
    public record Screenshot(string Url, int Width, int Height, string Source);
    public record ScreenshotPage(List<Screenshot> Items, string NextCursor);

    /** 作品截图（works/{id}/screenshots）：游标分页，nsfw=true 才含敏感图；与手机端画廊同源。 */
    public ScreenshotPage Screenshots(string workId, bool nsfw, string cursor = null, int limit = 50)
    {
        var p = new List<(string k, string v)> { ("limit", limit.ToString()) };
        if (nsfw) p.Add(("nsfw", "true"));
        if (!string.IsNullOrEmpty(cursor)) p.Add(("cursor", cursor));
        var root = JsonDocument.Parse(AuthGet(BaseUrl + "/v2/catalog/works/" + workId + "/screenshots?" + Encode(p), 20000)).RootElement;
        var items = new List<Screenshot>();
        if (root.TryGetProperty("items", out var arr) && arr.ValueKind == JsonValueKind.Array)
            foreach (var it in arr.EnumerateArray())
            {
                string url = it.TryGetProperty("url", out var u) && u.ValueKind == JsonValueKind.String ? u.GetString() : null;
                if (string.IsNullOrWhiteSpace(url)) continue;
                int w = it.TryGetProperty("width", out var ww) && ww.ValueKind == JsonValueKind.Number ? ww.GetInt32() : 0;
                int h = it.TryGetProperty("height", out var hh) && hh.ValueKind == JsonValueKind.Number ? hh.GetInt32() : 0;
                string src = it.TryGetProperty("source", out var ss) && ss.ValueKind == JsonValueKind.String ? ss.GetString() : null;
                items.Add(new Screenshot(url, w, h, src));
            }
        // 排序与手机端画廊一致：Getchu 优先 → VNDB → 其余（保持原相对顺序）。
        items = items.OrderBy(x => SourceRank(x.Source)).ToList();
        string next = root.TryGetProperty("next_cursor", out var nc) && nc.ValueKind == JsonValueKind.String && !string.IsNullOrWhiteSpace(nc.GetString()) ? nc.GetString() : null;
        return new ScreenshotPage(items, next);
    }

    static int SourceRank(string s) => (s ?? "").ToLowerInvariant() switch
    {
        "getchu" => 0,
        "vndb" => 1,
        _ => 2,
    };

    public record CompanyHit(string Id, string Name, string Latin, string Kind);

    /** 角色表情包（/v2/sticker/characters/{id}/stickers）。 */
    public record Sticker(string Id, string Url, string ThumbUrl);

    /** 按会社名搜会社，点进去用 company_id 反查作品。 */
    public List<CompanyHit> SearchCompanies(string q, int limit = 20)
    {
        if (string.IsNullOrWhiteSpace(q)) return new();
        try
        {
            var root = JsonDocument.Parse(AuthGet(
                BaseUrl + "/v2/catalog/search?object=company&q=" + Enc(q) + "&limit=" + limit + "&nsfw=true", 20000)).RootElement;
            var list = new List<CompanyHit>();
            if (root.TryGetProperty("items", out var arr) && arr.ValueKind == JsonValueKind.Array)
                foreach (var o in arr.EnumerateArray())
                {
                    if (S(o, "target_object") != "company") continue;
                    list.Add(new CompanyHit(
                        S(o, "id"),
                        ZhName(o) ?? S(o, "display_name"),
                        Blank(S(o, "latin")) ? null : S(o, "latin"),
                        Blank(S(o, "tier")) ? null : S(o, "tier")));
                }
            return list;
        }
        catch { return new(); }
    }

    /** 一个角色的全部已发布表情包（thumb 列表用，url 原图查看/下载用）。 */
    public List<Sticker> Stickers(string characterId)
    {
        if (string.IsNullOrEmpty(characterId) || characterId.StartsWith("vndb:")) return new();
        for (int attempt = 0; attempt < 2; attempt++)
        {
            try
            {
                var root = JsonDocument.Parse(AuthGet(
                    BaseUrl + "/v2/sticker/characters/" + characterId + "/stickers?limit=100", 30000)).RootElement;
                var list = new List<Sticker>();
                if (root.TryGetProperty("items", out var arr) && arr.ValueKind == JsonValueKind.Array)
                    foreach (var o in arr.EnumerateArray())
                    {
                        if (!(Obj(o, "image") is { } img)) continue;
                        string url = S(img, "url");
                        if (string.IsNullOrEmpty(url)) continue;
                        string thumb = S(img, "thumb_url");
                        list.Add(new Sticker(S(o, "id"), url, string.IsNullOrEmpty(thumb) ? url : thumb));
                    }
                if (list.Count > 0 || attempt == 1) return list;
            }
            catch { if (attempt == 1) return new(); }
        }
        return new();
    }

    internal static string Encode(List<(string k, string v)> ps) =>
        string.Join("&", ps.Select(p => p.k + "=" + Enc(p.v)));

    internal static string Enc(string s) =>
        Uri.EscapeDataString(s ?? "");
}
