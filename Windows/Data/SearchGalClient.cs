using System;
using System.Collections.Generic;
using System.Linq;
using System.Net;
using System.Text.Json;
using System.Threading.Tasks;
using GalNook.Core;

namespace GalNook.Data;

/**
 * SearchGal 聚合搜索（2DFan 等资源站不再直连，改由它聚合）。
 * 响应体是多行 JSON：{total}/{progress,result{name,tags,items[{name,url}]}}/{done}。
 * 站点一律保留（登录/魔法站也展示，点开走浏览器）；每源截断并按 url 全局去重。
 */
public class SearchGalClient
{
    /** 实例地址：开源版不内置任何线路，设置页自填。 */
    public const string DefaultBase = "";
    /** 补充线路：开源版不内置，需自行添加。 */
    private static readonly string[] ExtraLines = System.Array.Empty<string>();
    /** 单个源最多展示条数（实测有源一次返回 200 条）。 */
    private const int MaxPerPlatform = 40;

    private readonly string _baseUrl;
    public string LastError { get; private set; }


    /** 每条线路的查询结果（弹窗里展示给用户，可复制）。 */
    public sealed class LineReport
    {
        public string Line { get; init; }
        public int Count { get; init; }
        public string Error { get; init; }
        public override string ToString() => Line + "：" + (Count > 0 ? Count + " 条" : "无结果") + (string.IsNullOrEmpty(Error) ? "" : "（" + Error + "）");
    }

    public List<LineReport> LastLineReports { get; private set; } = new();

    public SearchGalClient(string baseUrl = DefaultBase) => _baseUrl = baseUrl;

    public List<ResourceSource> Search(string keyword, bool onlyPrimary = false)
    {
        if (string.IsNullOrWhiteSpace(keyword)) return new();
        LastError = null;
        var lines = (onlyPrimary ? new[] { _baseUrl } : new[] { _baseUrl }.Concat(ExtraLines))
            .Select(l => l.TrimEnd('/')).Where(l => !string.IsNullOrWhiteSpace(l)).Distinct().ToList();
        var reports = new List<LineReport>();
        // 三条线路并发查询，同名站取条目多的那份：自建实例（最新版）部分站点适配器失效、
        // 同站条目也常少于官方旧版部署，netlify/0721 旧版用于补缺与兜底。
        var tasks = lines.Select(line => Task.Run(() =>
        {
            try
            {
                var s = Fetch(line, keyword);
                lock (reports) reports.Add(new LineReport { Line = line, Count = s.Count });
                return s;
            }
            catch (Exception t)
            {
                lock (reports) reports.Add(new LineReport { Line = line, Count = 0, Error = t.Message ?? t.GetType().Name });
                LastError = LastError ?? t.Message;
                return new List<ResourceSource>();
            }
        })).ToArray();
        Task.WaitAll(tasks);
        var perLine = tasks.Select(t => t.Result).ToList();
        if (perLine.All(p => p.Count == 0)) LastError = LastError ?? "线路无返回";
        var best = new Dictionary<string, ResourceSource>();
        foreach (var sources in perLine)
            foreach (var s in sources)
                if (!best.TryGetValue(s.Platform, out var cur) || s.Items.Count > cur.Items.Count) best[s.Platform] = s;
        var chosen = new HashSet<string>();
        var outList = new List<ResourceSource>();
        foreach (var sources in perLine)
            foreach (var s in sources)
                if (chosen.Add(s.Platform) && ReferenceEquals(best[s.Platform], s)) outList.Add(s);
        LastLineReports = reports;
        return outList;
    }

    private List<ResourceSource> Fetch(string line, string keyword)
    {
        string body = "game=" + WebUtility.UrlEncode(keyword);
        // 实测：站点 SSE 流 10–40 秒完成；45 秒截断，避免单条线路挂死拖满全场（三线并发取最慢线）。
        string raw = Http.PostForm(line + "/gal", body, null, 45000);
        var outList = new List<ResourceSource>();
        var seenUrls = new HashSet<string>();
        foreach (var rawLine in raw.Split('\n'))
        {
            var text = rawLine.Trim();
            if (text.StartsWith("data:")) text = text.Substring(5).Trim();
            if (!text.StartsWith("{")) continue;
            JsonDocument doc;
            try { doc = JsonDocument.Parse(text); } catch { continue; }
            using (doc)
            {
                if (!doc.RootElement.TryGetProperty("result", out var result) || result.ValueKind != JsonValueKind.Object) continue;
                var tags = new List<string>();
                if (result.TryGetProperty("tags", out var tarr) && tarr.ValueKind == JsonValueKind.Array)
                    foreach (var t in tarr.EnumerateArray())
                        if (t.ValueKind == JsonValueKind.String && !string.IsNullOrEmpty(t.GetString())) tags.Add(t.GetString());
                var items = new List<ResourceItem>();
                if (result.TryGetProperty("items", out var iarr) && iarr.ValueKind == JsonValueKind.Array)
                    foreach (var it in iarr.EnumerateArray())
                    {
                        string url = it.TryGetProperty("url", out var u) && u.ValueKind == JsonValueKind.String ? u.GetString() : null;
                        string name = it.TryGetProperty("name", out var n) && n.ValueKind == JsonValueKind.String ? n.GetString() : null;
                        if (string.IsNullOrEmpty(url) || !seenUrls.Add(url)) continue;
                        items.Add(new ResourceItem { Name = name ?? "", Url = url });
                    }
                if (items.Count == 0) continue;
                string platform = result.TryGetProperty("name", out var pn) && pn.ValueKind == JsonValueKind.String && !string.IsNullOrEmpty(pn.GetString()) ? pn.GetString() : "资源站";
                outList.Add(new ResourceSource { Platform = platform, Tags = tags, Items = items.Take(MaxPerPlatform).ToList() });
            }
        }
        return outList;
    }
}
