using System;
using System.Collections.Concurrent;
using System.Collections.Generic;
using System.IO;
using System.Linq;
using System.Net;
using System.Net.NetworkInformation;
using System.Net.Sockets;
using System.Text;
using System.Text.Json;
using System.Threading;
using System.Threading.Tasks;
using GalNook.Core;

namespace GalNook.Data;

/**
 * 局域网推送：手机上把作品「推」过来，电脑或其他设备访问 http://<IP>:8787 即可看到。
 * 设备打开页面后保持一条长轮询连接；不引第三方 HTTP 库，TcpListener 手写极简 Web 服务。
 * 响应必须先 flush 头部再写正文（ERR_INVALID_HTTP_RESPONSE 的教训）。
 */
public class PushServer
{
    public static readonly PushServer I = new();
    public const int Port = 8787;
    private const int DeviceTtlMs = 30_000;

    public class PushedResource { public string Site { get; set; } public string Name { get; set; } public string Url { get; set; } }
    public class PushedWork
    {
        public string Id { get; set; } public string Title { get; set; } public string Company { get; set; }
        public string ReleaseDate { get; set; } public string Cover { get; set; } public string Rating { get; set; }
        public List<PushedResource> Resources { get; set; } = new();
        public long PushedAt { get; set; }
    }
    public class DeviceInfo { public string Did { get; set; } public string Name { get; set; } public long LastSeen { get; set; } }

    private readonly List<PushedWork> _works = new();
    private readonly ConcurrentDictionary<string, DeviceInfo> _clients = new();
    private readonly ConcurrentDictionary<string, string> _pending = new();
    private TcpListener _listener;
    private volatile bool _running;
    private byte[] _iconPng;

    public void Init()
    {
        if (_iconPng == null) _iconPng = LoadIcon();
        try
        {
            var file = Path.Combine(Environment.GetFolderPath(Environment.SpecialFolder.ApplicationData), "GalNook", "pushed.json");
            if (File.Exists(file))
            {
                var arr = JsonSerializer.Deserialize<List<PushedWork>>(File.ReadAllText(file));
                if (arr != null) lock (_works) { _works.AddRange(arr.Where(w => w != null)); }
            }
        }
        catch { }
    }

    /** 应用图标：Assets/icon.png（抹茶绿圆角方），嵌入 exe。 */
    public static byte[] LoadIcon()
    {
        try
        {
            using var s = Avalonia.Platform.AssetLoader.Open(new Uri("avares://GalNook/Assets/icon.png"));
            using var ms = new MemoryStream();
            s.CopyTo(ms);
            return ms.ToArray();
        }
        catch { return null; }
    }

    public bool IsRunning => _running;
    public int Count { get { lock (_works) return _works.Count; } }
    public List<PushedWork> Works { get { lock (_works) return _works.ToList(); } }
    public PushedWork Find(string id) { lock (_works) return _works.FirstOrDefault(w => w.Id == id); }

    /** 推一个作品；重复推同一 id 覆盖。 */
    public bool Push(PushedWork work)
    {
        lock (_works)
        {
            _works.RemoveAll(w => w.Id == work.Id);
            _works.Insert(0, work);
            if (_works.Count > 50) _works.RemoveAt(_works.Count - 1);
        }
        Persist();
        EnsureStarted();
        return true;
    }

    public void Remove(string id)
    {
        lock (_works) _works.RemoveAll(w => w.Id == id);
        Persist();
    }

    public void PushTo(string did, string workId)
    {
        if (!string.IsNullOrWhiteSpace(did) && !string.IsNullOrWhiteSpace(workId)) _pending[did] = workId;
    }

    public List<DeviceInfo> Devices()
    {
        var now = Environment.TickCount64;
        var list = _clients.Values.Where(d => now - d.LastSeen <= DeviceTtlMs).OrderByDescending(d => d.LastSeen).ToList();
        foreach (var k in _clients.Keys.ToList())
            if (_clients.TryGetValue(k, out var info) && now - info.LastSeen > DeviceTtlMs)
                _clients.TryRemove(k, out _);
        return list;
    }

    public List<string> Addresses()
    {
        var outList = new List<string>();
        try
        {
            foreach (var ni in NetworkInterface.GetAllNetworkInterfaces())
            {
                if (ni.OperationalStatus != OperationalStatus.Up || ni.NetworkInterfaceType == NetworkInterfaceType.Loopback) continue;
                foreach (var ia in ni.GetIPProperties().UnicastAddresses)
                {
                    var ip = ia.Address;
                    if (ip.AddressFamily == AddressFamily.InterNetwork && IsPrivateV4(ip))
                        if (!outList.Contains(ip.ToString())) outList.Add(ip.ToString());
                }
            }
        }
        catch { }
        return outList.OrderByDescending(a => a.StartsWith("192.168.")).ToList();
    }

    public void EnsureStarted()
    {
        if (_running) return;
        _running = true;
        _ = Task.Run(() =>
        {
            try
            {
                _listener = new TcpListener(IPAddress.Any, Port);
                _listener.Start();
                while (_running)
                {
                    var client = _listener.AcceptTcpClient();
                    _ = Task.Run(() => Handle(client));
                }
            }
            catch { }
            finally { _running = false; }
        });
    }

    private static bool IsPrivateV4(IPAddress ip)
    {
        var b = ip.GetAddressBytes();
        return b.Length == 4 && (b[0] == 10 || b[0] == 192 && b[1] == 168 || b[0] == 172 && b[1] >= 16 && b[1] <= 31);
    }

    public void Stop()
    {
        _running = false;
        try { _listener?.Stop(); } catch { }
        _clients.Clear();
        _pending.Clear();
    }

    private void Persist()
    {
        try
        {
            var dir = Path.Combine(Environment.GetFolderPath(Environment.SpecialFolder.ApplicationData), "GalNook");
            Directory.CreateDirectory(dir);
            lock (_works)
                File.WriteAllText(Path.Combine(dir, "pushed.json"), JsonSerializer.Serialize(_works));
        }
        catch { }
    }

    private static string DeviceName(string ua)
    {
        var u = (ua ?? "").ToLowerInvariant();
        var device = u.Contains("ipad") ? "iPad"
            : u.Contains("iphone") ? "iPhone"
            : u.Contains("android") ? "Android 手机"
            : u.Contains("macintosh") || u.Contains("mac os") ? "Mac"
            : u.Contains("windows") ? "Windows 电脑"
            : u.Contains("linux") ? "Linux 电脑"
            : "未知设备";
        var browser = u.Contains("edg/") ? "Edge"
            : u.Contains("firefox/") ? "Firefox"
            : u.Contains("chrome/") ? "Chrome"
            : u.Contains("safari/") ? "Safari"
            : "浏览器";
        return device + " · " + browser;
    }

    private static string Query(string path, string key)
    {
        int qi = path.IndexOf('?');
        if (qi < 0) return "";
        foreach (var pair in path.Substring(qi + 1).Split('&'))
            if (pair.StartsWith(key + "="))
                return Uri.UnescapeDataString(pair.Substring(key.Length + 1)).Trim();
        return "";
    }

    private async void Handle(TcpClient client)
    {
        try
        {
            client.ReceiveTimeout = 35000;
            var stream = client.GetStream();
            var reader = new StreamReader(stream, Encoding.UTF8);
            string requestLine = await reader.ReadLineAsync();
            if (requestLine == null) { client.Close(); return; }
            var parts = requestLine.Split(' ');
            var rawPath = parts.Length >= 2 ? parts[1] : "/";
            string ua = "";
            string line;
            while (!string.IsNullOrEmpty(line = await reader.ReadLineAsync()))
                if (line.StartsWith("User-Agent:", StringComparison.OrdinalIgnoreCase))
                    ua = line.Substring(line.IndexOf(':') + 1).Trim();

            if (rawPath.StartsWith("/icon.png"))
            {
                var bytes = _iconPng;
                if (bytes != null) await Respond(stream, bytes, "image/png");
            }
            else if (rawPath.StartsWith("/poll"))
            {
                await HandlePoll(stream, Query(rawPath, "did"), ua);
            }
            else if (rawPath.StartsWith("/work"))
            {
                await Respond(stream, Encoding.UTF8.GetBytes(WorkPage(Query(rawPath, "id"))), "text/html; charset=utf-8");
            }
            else if (rawPath.StartsWith("/remove"))
            {
                var id = Query(rawPath, "id");
                if (!string.IsNullOrEmpty(id)) Remove(id);
                await Respond(stream, Encoding.UTF8.GetBytes(Page()), "text/html; charset=utf-8");
            }
            else
            {
                await Respond(stream, Encoding.UTF8.GetBytes(Page()), "text/html; charset=utf-8");
            }
        }
        catch { }
        finally { try { client.Close(); } catch { } }
    }

    /** 长轮询：挂着等手机端的推送指令，最多 25 秒。 */
    private async Task HandlePoll(NetworkStream stream, string did, string ua)
    {
        if (string.IsNullOrWhiteSpace(did))
        {
            await Respond(stream, "{}"u8.ToArray(), "application/json");
            return;
        }
        var name = DeviceName(ua);
        var deadline = Environment.TickCount64 + 25_000;
        string workId = null;
        _clients[did] = new DeviceInfo { Did = did, Name = name, LastSeen = Environment.TickCount64 };
        while (_running && Environment.TickCount64 < deadline)
        {
            if (_pending.TryRemove(did, out workId) && workId != null) break;
            _clients[did] = new DeviceInfo { Did = did, Name = name, LastSeen = Environment.TickCount64 };
            await Task.Delay(300).ConfigureAwait(false);
        }
        if (workId == null) _pending.TryRemove(did, out workId);
        await Respond(stream, Encoding.UTF8.GetBytes("{\"work\":\"" + (workId ?? "") + "\"}"), "application/json");
    }

    private static async Task Respond(NetworkStream stream, byte[] bytes, string contentType)
    {
        var head = Encoding.ASCII.GetBytes(
            "HTTP/1.1 200 OK\r\n" +
            "Content-Type: " + contentType + "\r\n" +
            "Content-Length: " + bytes.Length + "\r\n" +
            "Cache-Control: no-store\r\n" +
            "Connection: close\r\n\r\n");
        await stream.WriteAsync(head, 0, head.Length);
        await stream.FlushAsync();
        await stream.WriteAsync(bytes, 0, bytes.Length);
        await stream.FlushAsync();
    }

    /** 线路按资源站分组：默认整站折叠，点站名展开（与手机 App 下载弹窗一致）。 */
    private static string ResGroupsHtml(List<PushedResource> res)
    {
        if (res == null || res.Count == 0) return "";
        var sb = new StringBuilder();
        foreach (var grp in res.GroupBy(r => r.Site))
        {
            sb.Append("<details class=\"grp\"><summary>");
            sb.Append("<span class=\"site\">").Append(Esc(grp.Key)).Append("</span>");
            sb.Append("<span class=\"cnt\">").Append(grp.Count()).Append(" 条线路</span>");
            sb.Append("</summary><div class=\"lines\">");
            foreach (var r in grp)
                sb.Append("<div><a href=\"").Append(Esc(r.Url)).Append("\" target=\"_blank\" rel=\"noopener\">")
                  .Append(Esc(r.Name)).Append("</a></div>");
            sb.Append("</div></details>");
        }
        return sb.ToString();
    }

    private static string Esc(string s) =>
        (s ?? "").Replace("&", "&amp;").Replace("<", "&lt;").Replace(">", "&gt;").Replace("\"", "&quot;");

    private static string Css()
    {
        var sb = new StringBuilder();
        sb.Append("*{box-sizing:border-box}");
        sb.Append("body{margin:0;background:#f5f5f0;color:#21261e;");
        sb.Append("font-family:system-ui,-apple-system,\"Segoe UI\",Roboto,\"PingFang SC\",\"Microsoft YaHei\",sans-serif;");
        sb.Append("-webkit-font-smoothing:antialiased}");
        sb.Append("a{color:#2f6b1f;text-decoration:none}a:hover{text-decoration:underline}");
        sb.Append(".head{border-bottom:1px solid #e3e3da}");
        sb.Append(".headin{max-width:900px;margin:0 auto;padding:26px 20px 20px;display:flex;align-items:center;gap:14px}");
        sb.Append(".headin img{width:44px;height:44px;border-radius:10px;display:block}");
        sb.Append("h1{font-size:19px;margin:0;font-weight:700;letter-spacing:.2px}");
        sb.Append(".sub{font-size:13px;color:#75796e;margin-top:3px}");
        sb.Append(".main{max-width:900px;margin:0 auto;padding:8px 20px 72px}");
        sb.Append(".count{font-size:12px;color:#75796e;padding:18px 0 2px}");
        sb.Append("@media(min-width:760px){.grid{column-count:2;column-gap:44px}}");
        sb.Append("article{break-inside:avoid;padding:20px 0;border-bottom:1px solid #e6e6de;position:relative}");
        sb.Append(".row{display:flex;gap:14px}");
        sb.Append("img.cover{width:92px;height:129px;object-fit:cover;border-radius:6px;background:#e8e8e0;flex:none}");
        sb.Append(".info{min-width:0;flex:1}");
        sb.Append(".info h2{font-size:15px;margin:0 0 6px;font-weight:600;line-height:1.45}");
        sb.Append(".meta{font-size:12px;color:#75796e;line-height:1.7}");
        sb.Append(".rm{position:absolute;top:20px;right:0;font-size:12px;color:#9a5048}");
        sb.Append(".res{margin:10px 0 0;padding-left:106px}");
        sb.Append("details.grp{margin:8px 0 0;border:1px solid #e6e6de;border-radius:8px;background:#fbfbf8;overflow:hidden}");
        sb.Append("details.grp summary{cursor:pointer;font-size:13px;padding:10px 12px;display:flex;align-items:center;gap:8px;list-style:none}");
        sb.Append("details.grp summary::-webkit-details-marker{display:none}");
        sb.Append("details.grp summary::after{content:\"+\";margin-left:auto;color:#9a9d92;font-size:15px}");
        sb.Append("details.grp[open] summary::after{content:\"\\2212\"}");
        sb.Append(".cnt{color:#75796e;font-size:12px;margin-left:auto}");
        sb.Append(".lines{margin:0;padding:2px 12px 10px 14px}");
        sb.Append(".lines div{margin:6px 0;font-size:13px;line-height:1.6;overflow-wrap:anywhere}");
        sb.Append(".site{font-size:11px;color:#54733e;letter-spacing:.3px}");
        sb.Append(".site::before{content:\"\\25AA\";margin-right:5px;color:#9db884}");
        sb.Append(".empty{padding:72px 0;text-align:center;color:#75796e;font-size:14px}");
        sb.Append(".empty b{display:block;font-size:15px;color:#21261e;margin-bottom:6px;font-weight:600}");
        sb.Append(".foot{max-width:900px;margin:0 auto;padding:0 20px 40px;font-size:12px;color:#9a9d92}");
        return sb.ToString();
    }

    private static string Head()
    {
        var sb = new StringBuilder();
        sb.Append("<!doctype html><html lang=\"zh\"><head><meta charset=\"utf-8\">");
        sb.Append("<meta name=\"viewport\" content=\"width=device-width,initial-scale=1\">");
        sb.Append("<title>GalNook推送页</title>");
        sb.Append("<link rel=\"icon\" type=\"image/png\" href=\"/icon.png\">");
        sb.Append("<style>").Append(Css()).Append("</style></head><body>");
        sb.Append("<header class=\"head\"><div class=\"headin\">");
        sb.Append("<img src=\"/icon.png\" alt=\"\">");
        sb.Append("<div><h1>GalNook推送页</h1><div class=\"sub\">来自手机 GalNook 的作品与下载线路</div></div>");
        sb.Append("</div></header>");
        return sb.ToString();
    }

    private string Page()
    {
        var works = Works;
        var sb = new StringBuilder();
        sb.Append(Head());
        sb.Append("<div class=\"main\"><div class=\"count\">");
        sb.Append(works.Count == 0 ? "" : "已推送 " + works.Count + " 部作品");
        sb.Append("</div><div class=\"grid\">");
        if (works.Count == 0)
            sb.Append("<div class=\"empty\"><b>这里还没有作品</b>在手机上打开作品详情页，点右上角「推送」即可把它发到这个页面。</div>");
        foreach (var w in works)
        {
            sb.Append("<article>");
            sb.Append("<a class=\"rm\" href=\"/remove?id=").Append(Esc(w.Id)).Append("\" onclick=\"return confirm('从推送列表移除这部作品？')\">移除</a>");
            sb.Append("<div class=\"row\">");
            if (!string.IsNullOrEmpty(w.Cover))
                sb.Append("<img class=\"cover\" src=\"").Append(Esc(w.Cover)).Append("\" loading=\"lazy\" alt=\"\" onerror=\"this.style.display='none'\">");
            sb.Append("<div class=\"info\"><h2><a href=\"/work?id=").Append(Esc(w.Id)).Append("\">").Append(Esc(w.Title)).Append("</a></h2>");
            var meta = new List<string>();
            if (!string.IsNullOrEmpty(w.Company)) meta.Add(Esc(w.Company));
            if (!string.IsNullOrEmpty(w.ReleaseDate)) meta.Add(Esc(w.ReleaseDate));
            if (!string.IsNullOrEmpty(w.Rating)) meta.Add("评分 " + Esc(w.Rating));
            if (meta.Count > 0) sb.Append("<div class=\"meta\">").Append(string.Join(" · ", meta)).Append("</div>");
            sb.Append("</div></div>");
            sb.Append("<div class=\"res\">");
            if (w.Resources.Count == 0)
                sb.Append("<div class=\"meta\">推送时还没查到下载线路，在手机上打开这部作品的下载弹窗，再点一次「推送」就会更新。</div>");
            else
                sb.Append(ResGroupsHtml(w.Resources));
            sb.Append("</div></article>");
        }
        sb.Append("</div></div>");
        sb.Append("<div class=\"foot\">手机与访问设备需在同一局域网；线路链接来自资源站，有效性以站点为准。</div>");
        sb.Append("<script>");
        sb.Append("var did=localStorage.getItem('gn_did');");
        sb.Append("if(!did){did=Math.random().toString(36).slice(2)+Date.now().toString(36);localStorage.setItem('gn_did',did);}");
        sb.Append("function poll(){fetch('/poll?did='+encodeURIComponent(did)).then(function(r){return r.json();}).then(function(j){");
        sb.Append("if(j&&j.work){location.href='/work?id='+encodeURIComponent(j.work);return;}");
        sb.Append("poll();}).catch(function(){setTimeout(poll,2000);});}");
        sb.Append("poll();");
        sb.Append("</script>");
        sb.Append("</body></html>");
        return sb.ToString();
    }

    private string WorkPage(string id)
    {
        var w = Find(id);
        var sb = new StringBuilder();
        sb.Append(Head());
        sb.Append("<div class=\"main\">");
        sb.Append("<div class=\"count\"><a href=\"/\">← 返回推送列表</a></div>");
        if (w == null)
        {
            sb.Append("<div class=\"empty\"><b>作品不存在</b>它可能已被手机端移除，或推送后应用退出了共享。</div>");
        }
        else
        {
            sb.Append("<article>");
            sb.Append("<div class=\"row\">");
            if (!string.IsNullOrEmpty(w.Cover))
                sb.Append("<img class=\"cover\" src=\"").Append(Esc(w.Cover)).Append("\" loading=\"lazy\" alt=\"\" onerror=\"this.style.display='none'\">");
            sb.Append("<div class=\"info\"><h2>").Append(Esc(w.Title)).Append("</h2>");
            var meta = new List<string>();
            if (!string.IsNullOrEmpty(w.Company)) meta.Add(Esc(w.Company));
            if (!string.IsNullOrEmpty(w.ReleaseDate)) meta.Add(Esc(w.ReleaseDate));
            if (!string.IsNullOrEmpty(w.Rating)) meta.Add("评分 " + Esc(w.Rating));
            if (meta.Count > 0) sb.Append("<div class=\"meta\">").Append(string.Join(" · ", meta)).Append("</div>");
            sb.Append("</div></div>");
            sb.Append("<div class=\"res\">");
            if (w.Resources.Count == 0)
                sb.Append("<div class=\"meta\">这部作品还没有下载线路，在手机上打开下载弹窗后重新推送即可更新。</div>");
            else
                sb.Append(ResGroupsHtml(w.Resources));
            sb.Append("</div></article>");
        }
        sb.Append("</div><div class=\"foot\">手机与访问设备需在同一局域网；线路链接来自资源站，有效性以站点为准。</div>");
        sb.Append("</body></html>");
        return sb.ToString();
    }
}
