using System;
using System.Collections.Generic;
using System.IO;
using System.IO.Compression;
using System.Net.Http;
using System.Text;
using System.Threading.Tasks;

namespace GalNook.Core;

public class HttpFailure : Exception
{
    public int Status { get; }
    public string Body { get; }
    public HttpFailure(int status, string body, Exception inner = null)
        : base("HTTP " + status + ": " + (body == null ? "" : body.Length > 200 ? body.Substring(0, 200) : body), inner)
    { Status = status; Body = body ?? ""; }
}

/**
 * 极简 HTTP 封装（HttpClient）。应用全部是 JSON over TLS，不引第三方网络库；
 * 每次调用显式超时，一个卡死的源不会拖死界面。
 */
public static class Http
{
    public const string UA = "GalNook-Win/1.0.0 (Windows; +https://github.com/Xiao-youyu/GalNook)";

    internal static readonly HttpClient Client = new(new SocketsHttpHandler
    {
        AutomaticDecompression = System.Net.DecompressionMethods.GZip | System.Net.DecompressionMethods.Deflate,
        AllowAutoRedirect = true,
    })
    { Timeout = TimeSpan.FromSeconds(120), DefaultRequestHeaders = { { "User-Agent", UA } } };

    public static async Task<string> GetAsync(string url, Dictionary<string, string> headers = null, int timeoutMs = 15000)
        => await RequestAsync(url, HttpMethod.Get, null, headers, timeoutMs).ConfigureAwait(false);

    public static string Get(string url, Dictionary<string, string> headers = null, int timeoutMs = 15000)
        => GetAsync(url, headers, timeoutMs).GetAwaiter().GetResult();

    public static async Task<string> PostJsonAsync(string url, string body, Dictionary<string, string> headers = null, int timeoutMs = 15000)
    {
        var h = new Dictionary<string, string>(headers ?? new()) { ["Content-Type"] = "application/json" };
        return await RequestAsync(url, HttpMethod.Post, body, h, timeoutMs).ConfigureAwait(false);
    }

    public static string PostJson(string url, string body, Dictionary<string, string> headers = null, int timeoutMs = 15000)
        => PostJsonAsync(url, body, headers, timeoutMs).GetAwaiter().GetResult();

    /** PUT 原始字节（云文件分片上传用）。 */
    public static async Task PutAsync(string url, byte[] body, Dictionary<string, string> headers = null, int timeoutMs = 300000)
    {
        try
        {
            using var req = new HttpRequestMessage(HttpMethod.Put, url);
            req.Headers.TryAddWithoutValidation("Accept", "application/json");
            Apply(req, headers, timeoutMs);
            req.Content = new ByteArrayContent(body);
            if (headers != null && headers.TryGetValue("Content-Type", out var ct)) req.Content.Headers.TryAddWithoutValidation("Content-Type", ct);
            using var cts = new System.Threading.CancellationTokenSource(TimeSpan.FromMilliseconds(timeoutMs));
            using var resp = await Client.SendAsync(req, cts.Token).ConfigureAwait(false);
            if (!resp.IsSuccessStatusCode)
            {
                var text = await resp.Content.ReadAsStringAsync(cts.Token).ConfigureAwait(false);
                throw new HttpFailure((int)resp.StatusCode, text);
            }
        }
        catch (HttpFailure) { throw; }
        catch (TaskCanceledException) { throw new HttpFailure(-1, "请求超时"); }
        catch (Exception e) { throw new HttpFailure(-1, e.GetType().Name + ": " + e.Message, e); }
    }

    /** x-www-form-urlencoded，SearchGal 的 /gal 只吃这种。 */
    public static async Task<string> PostFormAsync(string url, string body, Dictionary<string, string> headers = null, int timeoutMs = 20000)
    {
        var h = new Dictionary<string, string>(headers ?? new()) { ["Content-Type"] = "application/x-www-form-urlencoded" };
        return await RequestAsync(url, HttpMethod.Post, body, h, timeoutMs).ConfigureAwait(false);
    }

    public static string PostForm(string url, string body, Dictionary<string, string> headers = null, int timeoutMs = 20000)
        => PostFormAsync(url, body, headers, timeoutMs).GetAwaiter().GetResult();

    /** 拉原始字节（图片加载/表情包保存用）。 */
    public static async Task<byte[]> GetBytesAsync(string url, Dictionary<string, string> headers = null, int timeoutMs = 20000)
    {
        using var req = new HttpRequestMessage(HttpMethod.Get, url);
        req.Headers.TryAddWithoutValidation("Accept", "image/*,*/*;q=0.8");
        Apply(req, headers, timeoutMs);
        using var resp = await Client.SendAsync(req, HttpCompletionOption.ResponseHeadersRead).ConfigureAwait(false);
        var bytes = await resp.Content.ReadAsByteArrayAsync().ConfigureAwait(false);
        if (!resp.IsSuccessStatusCode) throw new HttpFailure((int)resp.StatusCode, "bytes " + bytes.Length);
        return bytes;
    }

    public static byte[] GetBytes(string url, Dictionary<string, string> headers = null, int timeoutMs = 20000)
        => GetBytesAsync(url, headers, timeoutMs).GetAwaiter().GetResult();

    private static async Task<string> RequestAsync(string url, HttpMethod method, string body, Dictionary<string, string> headers, int timeoutMs)
    {
        try
        {
            using var req = new HttpRequestMessage(method, url);
            req.Headers.TryAddWithoutValidation("Accept", "application/json");
            Apply(req, headers, timeoutMs);
            if (body != null)
            {
                string mediaType = headers != null && headers.TryGetValue("Content-Type", out var ct) && !string.IsNullOrEmpty(ct)
                    ? ct : "application/json";
                req.Content = new StringContent(body, Encoding.UTF8, mediaType);
            }
            using var cts = new System.Threading.CancellationTokenSource(TimeSpan.FromMilliseconds(timeoutMs));
            using var resp = await Client.SendAsync(req, HttpCompletionOption.ResponseContentRead, cts.Token).ConfigureAwait(false);
            var text = await resp.Content.ReadAsStringAsync(cts.Token).ConfigureAwait(false);
            if (!resp.IsSuccessStatusCode) throw new HttpFailure((int)resp.StatusCode, text);
            return text;
        }
        catch (HttpFailure) { throw; }
        catch (TaskCanceledException) { throw new HttpFailure(-1, "请求超时"); }
        catch (Exception e) { throw new HttpFailure(-1, e.GetType().Name + ": " + e.Message, e); }
    }

    /** 下载/大文件用的独立 client：无限超时（读流自己控）。 */
    private static readonly HttpClient StreamClient = new(new SocketsHttpHandler
    {
        AutomaticDecompression = System.Net.DecompressionMethods.GZip | System.Net.DecompressionMethods.Deflate,
        AllowAutoRedirect = true,
    })
    { Timeout = System.Threading.Timeout.InfiniteTimeSpan, DefaultRequestHeaders = { { "User-Agent", UA } } };

    internal static HttpClient HttpClientForHead() => StreamClient;

    private static void Apply(HttpRequestMessage req, Dictionary<string, string> headers, int timeoutMs)
    {
        if (headers != null)
            foreach (var kv in headers)
                if (kv.Key != "Content-Type")
                    req.Headers.TryAddWithoutValidation(kv.Key, kv.Value);
    }
}
