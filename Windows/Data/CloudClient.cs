using System;
using System.Collections.Generic;
using System.IO;
using System.Text;
using System.Text.Json;
using System.Threading.Tasks;
using GalNook.Core;

namespace GalNook.Data;

/**
 * GalNook 云链路（与手机版同一套账号与云文件服务）：
 * 账号走 Supabase GoTrue（邮箱注册/登录，注册带昵称进 user_metadata，服务端已开邮箱验证，
 * 验证邮件发到邮箱后点链接才算激活）；云文件走自家 Worker 反代（地址自配）：
 * 列表 / 16MB 分片上传 / 口令与链接分享 / 口令兑换下载 / 删除 / 重命名。
 * 与手机端 CloudFiles.kt 协议一致，两个端共用同一批文件与口令。
 */
public class CloudException : Exception
{
    public CloudException(string msg) : base(msg) { }
}

public static class CloudClient
{
    // 开源版不内置任何地址与密钥：自建 Supabase 项目与 Worker 后，把三个占位改成自己的值。
    public const string WorkerBase = "";
    public const string SupabaseBase = "";
    public const string PublishableKey = "";

    /**
     * 登录/注册的多线路：国内家宽普遍解析不了 supabase.co（DNS 污染/直连不通），
     * 所以先走自家 Worker 的 /auth 反代（与手机端同款策略），
     * 失败再退回 Supabase 直连兜底。
     */
    private static readonly string[] AuthBases =
    {
        WorkerBase + "/auth",
        SupabaseBase + "/auth",
    };

    public record CloudFile(string Id, string Name, long Size, long CreatedAt);
    public record ShareInfo(string Token, string Kind, long ExpiresInSeconds);
    public record ResolvedDownload(string Name, long Size, string Url);

    // ---------------- 会话 ----------------

    public sealed class Session
    {
        public string AccessToken;
        public string RefreshToken;
        public string Email;
        public string Nickname;
        public long ExpiresAt;
    }

    private static Session _current;
    private static readonly object Gate = new();

    public static bool IsSignedIn => Current() != null;

    public static string DisplayName()
    {
        var s = Current();
        var nick = s?.Nickname;
        return string.IsNullOrWhiteSpace(nick) ? s?.Email : nick;
    }

    public static string Email() => Current()?.Email;

    /** 恢复持久化会话（程序启动时调一次）。 */
    public static void Restore()
    {
        var st = SettingsService.I;
        if (string.IsNullOrEmpty(st.CloudRefreshToken)) { _current = null; return; }
        _current = new Session
        {
            AccessToken = st.CloudAccessToken,
            RefreshToken = st.CloudRefreshToken,
            Email = st.CloudEmail,
            Nickname = st.CloudNickname,
            ExpiresAt = st.CloudExpiresAt,
        };
    }

    private static void Persist(Session s)
    {
        var st = SettingsService.I;
        st.CloudEmail = s?.Email;
        st.CloudNickname = s?.Nickname;
        st.CloudAccessToken = s?.AccessToken;
        st.CloudRefreshToken = s?.RefreshToken;
        st.CloudExpiresAt = s?.ExpiresAt ?? 0;
        st.Save();
    }

    public static Session Current()
    {
        lock (Gate) return _current;
    }

    private static void SetSession(Session s)
    {
        lock (Gate) _current = s;
        Persist(s);
    }

    public static void SignOut()
    {
        SetSession(null);
    }

    /** 走 /auth 多线路发 POST：反代优先、直连兜底，全部失败抛最后一个错误。 */
    private static async Task<string> AuthPost(string pathWithQuery, string body)
    {
        Exception last = null;
        foreach (var b in AuthBases)
        {
            try
            {
                return await Http.PostJsonAsync(b + pathWithQuery, body, AuthHeaders(), 30000);
            }
            catch (Exception e) { last = e; }
        }
        throw last ?? new CloudException("登录服务连不上");
    }

    private static Dictionary<string, string> AuthHeaders() => new()
    {
        ["apikey"] = PublishableKey,
        ["X-Client-Info"] = "galnook-win",
    };

    /** 注册：服务端开了 Confirm email——成功响应里通常没有 session，提示去邮箱点验证链接。 */
    public static async Task<bool> SignUp(string email, string password, string nickname)
    {
        var body = JsonSerializer.Serialize(new Dictionary<string, object>
        {
            ["email"] = email,
            ["password"] = password,
            ["data"] = new Dictionary<string, object> { ["nickname"] = nickname },
        });
        var text = await AuthPost("/v1/signup", body);
        using var doc = JsonDocument.Parse(text);
        var root = doc.RootElement;
        bool hasSession = root.TryGetProperty("access_token", out var at) && at.ValueKind == JsonValueKind.String;
        if (!hasSession)
        {
            // 需要邮箱验证：无 session，返回 false 让 UI 提示「去邮箱点验证链接」。
            return false;
        }
        SaveSession(root);
        return true;
    }

    public static async Task SignIn(string email, string password)
    {
        var body = JsonSerializer.Serialize(new Dictionary<string, object> { ["email"] = email, ["password"] = password });
        var text = await AuthPost("/v1/token?grant_type=password", body);
        using var doc = JsonDocument.Parse(text);
        SaveSession(doc.RootElement);
    }

    private static void SaveSession(JsonElement root)
    {
        string access = root.TryGetProperty("access_token", out var a) && a.ValueKind == JsonValueKind.String ? a.GetString() : null;
        string refresh = root.TryGetProperty("refresh_token", out var r) && r.ValueKind == JsonValueKind.String ? r.GetString() : null;
        long expiresIn = root.TryGetProperty("expires_in", out var e) && e.ValueKind == JsonValueKind.Number ? e.GetInt64() : 3600;
        if (string.IsNullOrEmpty(access)) throw new CloudException("登录响应里没有会话，请重试");
        string email = null, nick = null;
        if (root.TryGetProperty("user", out var user) && user.ValueKind == JsonValueKind.Object)
        {
            email = user.TryGetProperty("email", out var em) && em.ValueKind == JsonValueKind.String ? em.GetString() : null;
            if (user.TryGetProperty("user_metadata", out var meta) && meta.ValueKind == JsonValueKind.Object
                && meta.TryGetProperty("nickname", out var nk) && nk.ValueKind == JsonValueKind.String)
                nick = nk.GetString();
        }
        SetSession(new Session
        {
            AccessToken = access,
            RefreshToken = refresh,
            Email = email,
            Nickname = nick,
            ExpiresAt = DateTimeOffset.UtcNow.ToUnixTimeSeconds() + expiresIn,
        });
    }

    /** 会话保活：临期（或被服务端拒）就刷新一次。返回 null 表示成功。 */
    public static async Task<string> EnsureFresh(bool force = false)
    {
        var s = Current();
        if (s == null) return "未登录";
        if (!force && s.ExpiresAt - DateTimeOffset.UtcNow.ToUnixTimeSeconds() > 120 && !string.IsNullOrEmpty(s.AccessToken)) return null;
        if (string.IsNullOrEmpty(s.RefreshToken)) return "没有刷新令牌";
        try
        {
            var body = JsonSerializer.Serialize(new Dictionary<string, object> { ["refresh_token"] = s.RefreshToken });
            var text = await AuthPost("/v1/token?grant_type=refresh_token", body);
            using var doc = JsonDocument.Parse(text);
            SaveSession(doc.RootElement);
            return null;
        }
        catch (Exception ex)
        {
            return ex.Message;
        }
    }

    // ---------------- 云文件 ----------------

    private static async Task<string> RequireBearer()
    {
        if (!IsSignedIn) throw new CloudException("云文件需要先登录：到「云文件」页登录或注册一个云账号");
        var reason = await EnsureFresh();
        if (reason != null) throw new CloudException("登录状态已过期（" + reason + "）。\n请退出登录后重新登录。");
        return "Bearer " + Current().AccessToken;
    }

    private static string ReadError(Exception e) => e is CloudException ce ? ce.Message : (e is HttpFailure hf ? "HTTP " + hf.Status + ": " + Trunc(hf.Body) : e.Message);

    private static string Trunc(string s) => string.IsNullOrEmpty(s) ? "" : s.Length > 300 ? s.Substring(0, 300) : s;

    private static async Task<string> AuthedJson(string method, string path, string payload)
    {
        string bearer = await RequireBearer();
        try
        {
            return method == "GET"
                ? await Http.GetAsync(WorkerBase + path, new Dictionary<string, string> { ["Authorization"] = bearer }, 30000)
                : await Http.PostJsonAsync(WorkerBase + path, payload, new Dictionary<string, string> { ["Authorization"] = bearer }, 60000);
        }
        catch (HttpFailure hf) when (hf.Status == 401)
        {
            // 服务端拒了会话：强制刷新一次重试，仍 401 才抛给界面。
            var reason = await EnsureFresh(true);
            if (reason != null) throw new CloudException("登录状态已过期（" + reason + "）。\n请退出登录后重新登录。");
            bearer = "Bearer " + Current().AccessToken;
            return method == "GET"
                ? await Http.GetAsync(WorkerBase + path, new Dictionary<string, string> { ["Authorization"] = bearer }, 30000)
                : await Http.PostJsonAsync(WorkerBase + path, payload, new Dictionary<string, string> { ["Authorization"] = bearer }, 60000);
        }
        catch (HttpFailure hf)
        {
            throw new CloudException("HTTP " + hf.Status + ": " + Trunc(hf.Body));
        }
        catch (CloudException) { throw; }
        catch (Exception ex) { throw new CloudException(ReadError(ex)); }
    }

    private static CloudFile ParseFile(JsonElement o) => new(
        o.TryGetProperty("id", out var i) ? i.GetString() : null,
        o.TryGetProperty("name", out var n) ? n.GetString() : null,
        o.TryGetProperty("size", out var sz) && sz.ValueKind == JsonValueKind.Number ? sz.GetInt64() : 0,
        o.TryGetProperty("created_at", out var ca) && ca.ValueKind == JsonValueKind.Number ? ca.GetInt64() : 0);

    public static async Task<List<CloudFile>> List()
    {
        var text = await AuthedJson("GET", "/files/list", null);
        using var doc = JsonDocument.Parse(text);
        var list = new List<CloudFile>();
        if (doc.RootElement.TryGetProperty("files", out var arr) && arr.ValueKind == JsonValueKind.Array)
            foreach (var o in arr.EnumerateArray()) list.Add(ParseFile(o));
        return list;
    }

    /**
     * 分片上传本地文件（16MB 分片绕开免费档 100MB 请求体上限），onProgress 0..1。
     * 失败时删除半成品任务，列表里不留垃圾。
     */
    public static async Task<CloudFile> Upload(string filePath, Action<double> onProgress)
    {
        var info = new FileInfo(filePath);
        if (!info.Exists || info.Length <= 0) throw new CloudException("无法确定文件大小，上传取消");
        long totalSize = info.Length;
        string display = Path.GetFileName(filePath);

        var applyText = await AuthedJson("POST", "/files/upload-url",
            JsonSerializer.Serialize(new Dictionary<string, object> { ["name"] = display, ["size"] = totalSize }));
        string fileId;
        long partSize;
        using (var doc = JsonDocument.Parse(applyText))
        {
            fileId = doc.RootElement.TryGetProperty("fileId", out var fi) ? fi.GetString() : null;
            partSize = doc.RootElement.TryGetProperty("partSize", out var ps) && ps.ValueKind == JsonValueKind.Number ? ps.GetInt64() : 16L * 1024 * 1024;
        }
        if (string.IsNullOrEmpty(fileId)) throw new CloudException("上传申请失败：服务端没返回任务 ID");

        try
        {
            int partNumber = 0;
            long sent = 0;
            using (var input = info.OpenRead())
            {
                var buf = new byte[partSize];
                while (sent < totalSize)
                {
                    partNumber += 1;
                    int want = (int)Math.Min(partSize, totalSize - sent);
                    int filled = 0;
                    while (filled < want)
                    {
                        int n = input.Read(buf, filled, want - filled);
                        if (n <= 0) break;
                        filled += n;
                    }
                    if (filled <= 0) break;
                    string url = WorkerBase + "/files/upload/" + fileId + "/part/" + partNumber;
                    string bearer = await RequireBearer();
                    await Http.PutAsync(url, buf[..filled], new Dictionary<string, string> { ["Authorization"] = bearer }, 300000);
                    sent += filled;
                    onProgress?.Invoke((double)sent / totalSize);
                }
            }
            await AuthedJson("POST", "/files/upload/" + fileId + "/complete", "{}");
            var files = await List();
            return files.Find(f => f.Id == fileId) ?? new CloudFile(fileId, display, totalSize, 0);
        }
        catch (Exception e)
        {
            try { await Delete(fileId); } catch { }
            throw new CloudException(e is CloudException ce ? ce.Message : "上传失败：" + ReadError(e));
        }
    }

    /** 分享：kind = "code"（口令，24 小时）或 "link"（复制内容分享，7 天）。 */
    public static async Task<ShareInfo> Share(string fileId, string kind)
    {
        var text = await AuthedJson("POST", "/files/share",
            JsonSerializer.Serialize(new Dictionary<string, object> { ["fileId"] = fileId, ["kind"] = kind }));
        using var doc = JsonDocument.Parse(text);
        var r = doc.RootElement;
        return new ShareInfo(
            r.TryGetProperty("token", out var t) ? t.GetString() : null,
            r.TryGetProperty("kind", out var k) ? k.GetString() : kind,
            r.TryGetProperty("expiresInSeconds", out var ex) && ex.ValueKind == JsonValueKind.Number ? ex.GetInt64() : 0);
    }

    /** 口令兑换：返回 1 小时有效的直下地址。 */
    public static async Task<ResolvedDownload> Redeem(string code)
    {
        var text = await AuthedJson("POST", "/files/redeem",
            JsonSerializer.Serialize(new Dictionary<string, object> { ["code"] = code }));
        using var doc = JsonDocument.Parse(text);
        var r = doc.RootElement;
        string token = r.TryGetProperty("dlToken", out var t) ? t.GetString() : null;
        if (string.IsNullOrEmpty(token)) throw new CloudException("口令无效或已过期");
        return new ResolvedDownload(
            r.TryGetProperty("name", out var n) ? n.GetString() : "file",
            r.TryGetProperty("size", out var sz) && sz.ValueKind == JsonValueKind.Number ? sz.GetInt64() : 0,
            WorkerBase + "/files/dl/" + token);
    }

    /** 分享码解析（免登录）：只用于弹确认框时查名字。 */
    public static async Task<(string Name, long Size)> Info(string token)
    {
        var text = await Http.GetAsync(WorkerBase + "/files/info/" + token, null, 30000);
        using var doc = JsonDocument.Parse(text);
        return (
            doc.RootElement.TryGetProperty("name", out var n) ? n.GetString() : null,
            doc.RootElement.TryGetProperty("size", out var sz) && sz.ValueKind == JsonValueKind.Number ? sz.GetInt64() : 0);
    }

    /** 所有者下载：要一个 1 小时有效的直下地址，返回 (文件名, url)。 */
    public static async Task<(string Name, string Url)> OwnerDownload(string fileId)
    {
        var text = await AuthedJson("POST", "/files/get",
            JsonSerializer.Serialize(new Dictionary<string, object> { ["fileId"] = fileId }));
        using var doc = JsonDocument.Parse(text);
        string name = doc.RootElement.TryGetProperty("name", out var n) ? n.GetString() : "file";
        string url = doc.RootElement.TryGetProperty("url", out var u) ? u.GetString() : null;
        if (string.IsNullOrEmpty(url)) throw new CloudException("服务端没返回下载地址");
        return (name, url);
    }

    public static async Task Delete(string fileId)
    {
        await AuthedJson("POST", "/files/delete", JsonSerializer.Serialize(new Dictionary<string, object> { ["fileId"] = fileId }));
    }

    public static async Task Rename(string fileId, string newName)
    {
        await AuthedJson("POST", "/files/rename", JsonSerializer.Serialize(new Dictionary<string, object> { ["fileId"] = fileId, ["name"] = newName }));
    }

    /** 下载到目标目录（默认下载目录），返回落盘路径。 */
    public static async Task<string> DownloadTo(ResolvedDownload target, string dir, Action<long, long> onProgress = null)
    {
        Directory.CreateDirectory(dir);
        string safe = string.Join("_", (target.Name ?? "file").Split(Path.GetInvalidFileNameChars()));
        string dest = Path.Combine(dir, safe);
        string bearer = await RequireBearer();
        await DownloadUrl(target.Url, dest, bearer, onProgress);
        return dest;
    }

    /** 流式下载到文件（大文件友好，进度回调 (已下, 总量)）。 */
    private static async Task DownloadUrl(string url, string dest, string bearer, Action<long, long> onProgress)
    {
        using var req = new System.Net.Http.HttpRequestMessage(System.Net.Http.HttpMethod.Get, url);
        if (!string.IsNullOrEmpty(bearer)) req.Headers.TryAddWithoutValidation("Authorization", bearer);
        using var resp = await Http.Client.GetAsync(req.RequestUri, System.Net.Http.HttpCompletionOption.ResponseHeadersRead);
        resp.EnsureSuccessStatusCode();
        long total = resp.Content.Headers.ContentLength ?? -1;
        await using var src = await resp.Content.ReadAsStreamAsync();
        await using var dst = File.Create(dest);
        var buf = new byte[81920];
        long done = 0;
        int n;
        while ((n = await src.ReadAsync(buf, 0, buf.Length)) > 0)
        {
            await dst.WriteAsync(buf, 0, n);
            done += n;
            onProgress?.Invoke(done, total);
        }
    }

    /** 分享文本模板：剪贴板识别只认这一段里的 GNSHARE- 令牌（与手机端一致）。 */
    public static string ShareText(string name, string token) =>
        "【GalNook】有人分享了一个资源「" + name + "」，打开 GalNook 即可下载：" + token;

    public static string ExtractToken(string text)
    {
        var m = System.Text.RegularExpressions.Regex.Match(text ?? "", "GNSHARE-[A-Z0-9]{12}");
        return m.Success ? m.Value : null;
    }
}
