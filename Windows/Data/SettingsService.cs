using System;
using System.Collections.Generic;
using System.IO;
using System.Text.Json;

namespace GalNook.Data;

/** 设置持久化：%APPDATA%\GalNook\settings.json（推送列表也存这里）。 */
public class SettingsService
{
    public static readonly SettingsService I = new();

    public bool R18 { get; set; }
    public bool OnlyPrimarySearchGal { get; set; } = false;
    public bool MultiThreadDownload { get; set; }
    public bool PushEnabled { get; set; } = true;
    public string SearchGalBase { get; set; } = SearchGalClient.DefaultBase;
    public string DownloadDir { get; set; }
    public string PhoneAddr { get; set; }

    // ---- 云账号会话（GalNook 云文件：登录态持久化，重启免重登）----
    public string CloudEmail { get; set; }
    public string CloudNickname { get; set; }
    public string CloudAccessToken { get; set; }
    public string CloudRefreshToken { get; set; }
    public long CloudExpiresAt { get; set; }

    private readonly string _file;

    public SettingsService()
    {
        var dir = Path.Combine(Environment.GetFolderPath(Environment.SpecialFolder.ApplicationData), "GalNook");
        Directory.CreateDirectory(dir);
        _file = Path.Combine(dir, "settings.json");
        Load();
    }

    private void Load()
    {
        try
        {
            if (!File.Exists(_file)) return;
            using var doc = JsonDocument.Parse(File.ReadAllText(_file));
            var r = doc.RootElement;
            bool Get(string k, bool def) => r.TryGetProperty(k, out var v) && v.ValueKind == JsonValueKind.True;
            R18 = Get("r18", false);
            OnlyPrimarySearchGal = Get("onlyPrimary", false);
            MultiThreadDownload = Get("multiThread", false);
            PushEnabled = Get("pushEnabled", true);
            SearchGalBase = Str(r, "searchGalBase", SearchGalClient.DefaultBase);
            // 开源版不内置默认实例：旧版迁移逻辑已移除，地址由设置页自填
            DownloadDir = Str(r, "downloadDir", null);
            PhoneAddr = Str(r, "phoneAddr", null);
            CloudEmail = Str(r, "cloudEmail", null);
            CloudNickname = Str(r, "cloudNickname", null);
            CloudAccessToken = Str(r, "cloudAccessToken", null);
            CloudRefreshToken = Str(r, "cloudRefreshToken", null);
            if (r.TryGetProperty("cloudExpiresAt", out var ce) && ce.ValueKind == JsonValueKind.Number) CloudExpiresAt = ce.GetInt64();
        }
        catch { }
    }

    public void Save()
    {
        try
        {
            var sb = new System.Text.StringBuilder();
            sb.Append('{');
            sb.Append("\"r18\":").Append(R18 ? "true" : "false").Append(',');
            sb.Append("\"onlyPrimary\":").Append(OnlyPrimarySearchGal ? "true" : "false").Append(',');
            sb.Append("\"multiThread\":").Append(MultiThreadDownload ? "true" : "false").Append(',');
            sb.Append("\"pushEnabled\":").Append(PushEnabled ? "true" : "false").Append(',');
            sb.Append("\"searchGalBase\":").Append(JsonStr(SearchGalBase)).Append(',');
            sb.Append("\"downloadDir\":").Append(JsonStr(DownloadDir ?? "")).Append(',');
            sb.Append("\"phoneAddr\":").Append(JsonStr(PhoneAddr ?? "")).Append(',');
            sb.Append("\"cloudEmail\":").Append(JsonStr(CloudEmail ?? "")).Append(',');
            sb.Append("\"cloudNickname\":").Append(JsonStr(CloudNickname ?? "")).Append(',');
            sb.Append("\"cloudAccessToken\":").Append(JsonStr(CloudAccessToken ?? "")).Append(',');
            sb.Append("\"cloudRefreshToken\":").Append(JsonStr(CloudRefreshToken ?? "")).Append(',');
            sb.Append("\"cloudExpiresAt\":").Append(CloudExpiresAt);
            sb.Append('}');
            File.WriteAllText(_file, sb.ToString());
        }
        catch { }
    }

    /** 下载目录：默认 用户目录\Downloads\GalNook，不存在自动创建。 */
    public string EnsureDownloadDir()
    {
        var dir = DownloadDir;
        if (string.IsNullOrWhiteSpace(dir))
            dir = Path.Combine(Environment.GetFolderPath(Environment.SpecialFolder.UserProfile), "Downloads", "GalNook");
        try { Directory.CreateDirectory(dir); } catch { }
        return dir;
    }

    public string SetDownloadDirExplicit(string dir)
    {
        DownloadDir = dir;
        Save();
        try { Directory.CreateDirectory(dir); } catch { }
        return dir;
    }

    private static string Str(JsonElement r, string key, string def) =>
        r.TryGetProperty(key, out var v) && v.ValueKind == JsonValueKind.String && !string.IsNullOrEmpty(v.GetString()) ? v.GetString() : def;

    private static string JsonStr(string s) =>
        "\"" + System.Text.RegularExpressions.Regex.Replace(s ?? "", "[\"\\\\]", m => "\\" + m.Value) + "\"";
}
