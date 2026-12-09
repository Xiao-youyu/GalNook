using System;
using System.Collections.Concurrent;
using System.IO;
using System.Threading.Tasks;
using Avalonia.Media.Imaging;
using GalNook.Core;

namespace GalNook.Data;

/** 网络图片缓存：Http.GetBytes + Bitmap 解码，失败返回 null 占位。 */
public class ImageCache
{
    public static readonly ImageCache I = new();
    private readonly ConcurrentDictionary<string, Bitmap> _cache = new();

    public Bitmap GetSync(string url)
    {
        if (string.IsNullOrWhiteSpace(url)) return null;
        return _cache.GetOrAdd(url, u =>
        {
            try
            {
                var bytes = Http.GetBytes(u, null, 20000);
                using var ms = new MemoryStream(bytes);
                return new Bitmap(ms);
            }
            catch { return null; }
        });
    }

    public Task<Bitmap> GetAsync(string url) => Task.Run(() => GetSync(url));
}
