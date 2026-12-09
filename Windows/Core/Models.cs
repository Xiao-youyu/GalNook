using System;
using System.Collections.Generic;
using System.Linq;
using System.Text;

namespace GalNook.Core;

/** 数据来源（评分展示永远带来源）。 */
public enum GalSource { NextMoe, Vndb, Ymgal, Local, Other }

public static class GalSourceExt
{
    public static GalSource Of(string key)
    {
        return (key ?? "").ToLowerInvariant() switch
        {
            "nextmoe" => GalSource.NextMoe,
            "vndb" => GalSource.Vndb,
            "ymgal" or "ymgal.games" => GalSource.Ymgal,
            "local" => GalSource.Local,
            _ => GalSource.Other,
        };
    }
    public static string Label(this GalSource s) => s switch
    {
        GalSource.NextMoe => "NextMoe",
        GalSource.Vndb => "VNDB",
        GalSource.Ymgal => "月幕",
        GalSource.Local => "本地",
        _ => "其它",
    };
}

/** 评分保留原始刻度：4.54/5 和 70/100 不是同一单位。 */
public class WorkRating
{
    public GalSource Source { get; init; }
    public string SourceKey { get; init; }
    public double Score { get; init; }
    public double Scale { get; init; }
    public int Votes { get; init; }

    public string Display => Scale <= 10.0 ? Score.ToString("0.00") : Score.ToString("0");
    public string ScaleLabel => Scale switch { 5.0 => "/5", 10.0 => "/10", _ => "/100" };
    public string SourceLabel => Source == GalSource.Other ? SourceKey : Source.Label();
}

/** 每个作品只显示一个评分：NextMoe 优先，再 VNDB，再别的源。不跨源平均。 */
public static class Ratings
{
    public static WorkRating Primary(this List<WorkRating> list) =>
        list?.FirstOrDefault(r => r.Source == GalSource.NextMoe)
        ?? list?.FirstOrDefault(r => r.Source == GalSource.Vndb)
        ?? list?.FirstOrDefault();
}

public class Tag { public string Id { get; init; } public string Name { get; init; } public bool IsSexual { get; init; } }
public class Company { public string Id { get; init; } public string Name { get; init; } public string Kind { get; init; } public string Role { get; init; } }

public class Character
{
    public string Id { get; init; }
    public string Name { get; init; }
    /** 详情页角色网格头像：image 优先（与手机端前几版一致）。 */
    public string ImageUrl { get; init; }
    public string Intro { get; init; }
    public List<string> Cvs { get; init; } = new();
    /** 角色详情大图：立绘 figure。 */
    public string BustUrl { get; init; }
}

public class Relation { public string RelationType { get; init; } public string Phrase { get; init; } public string WorkId { get; init; } public string Title { get; init; } public string CoverUrl { get; init; } }
public class IntroText { public string Lang { get; init; } public string Text { get; init; } public string Source { get; init; } public bool IsMachine { get; init; } }

public class WorkSummary
{
    public string Id { get; init; }
    public string Title { get; init; }
    public string TitleZh { get; init; }
    public string Company { get; init; }
    public string ReleaseDate { get; init; }
    public string CoverUrl { get; init; }
    public List<WorkRating> Ratings { get; init; } = new();
    public GalSource Source { get; init; }
    public WorkRating Best => Ratings.Primary();
    public string DisplayTitle => string.IsNullOrEmpty(TitleZh) ? Title : TitleZh;
}

public class WorkDetail
{
    public WorkSummary Summary { get; init; }
    public string Latin { get; init; }
    public string Olang { get; init; }
    public string ContentRating { get; init; }
    public string Intro { get; init; }
    public List<Tag> Tags { get; init; } = new();
    public List<Company> Companies { get; init; } = new();
    public List<Character> Characters { get; init; } = new();
    public int? PlayMinutes { get; init; }
    public Dictionary<string, string> Refs { get; init; } = new();
    public List<IntroText> Intros { get; init; } = new();
    public List<Relation> Relations { get; init; } = new();
    public string BannerUrl { get; init; }
    public string SeriesName { get; init; }
}

/** SearchGal 聚合的一个资源站结果。 */
public class ResourceSource { public string Platform { get; init; } public List<string> Tags { get; init; } = new(); public List<ResourceItem> Items { get; init; } = new(); }
public class ResourceItem { public string Name { get; init; } public string Url { get; init; } }

public enum EndingType { Bad, Normal, Heroine, TrueEnd, Other }
public static class EndingTypeExt
{
    public static EndingType Of(string raw) => (raw ?? "").ToLowerInvariant() switch
    {
        "bad" => EndingType.Bad, "normal" => EndingType.Normal, "heroine" => EndingType.Heroine, "true" => EndingType.TrueEnd, _ => EndingType.Other,
    };
    public static string Label(this EndingType t) => t switch
    {
        EndingType.Bad => "BAD END", EndingType.Normal => "NORMAL END", EndingType.Heroine => "角色 END", EndingType.TrueEnd => "TRUE END", _ => "END",
    };
}

public class WtCharacter { public string Key { get; init; } public string Name { get; init; } public string CharacterId { get; init; } }
public class WtSection { public string Key { get; init; } public string Title { get; init; } public List<string> CharacterKeys { get; init; } = new(); }
public class WtEnding { public string Key { get; init; } public string Name { get; init; } public EndingType Type { get; init; } public List<string> CharacterKeys { get; init; } = new(); }
public class WtStep { public string Type { get; init; } public string Text { get; init; } public List<string> Alternatives { get; init; } = new(); public string Remark { get; init; } public string SaveKey { get; init; } }
public class WtSegment
{
    public string Key { get; init; } public string SectionKey { get; init; }
    public string FromNodeType { get; init; } public string FromNodeKey { get; init; }
    public string ToNodeType { get; init; } public string ToNodeKey { get; init; }
    public string Condition { get; init; }
    public List<string> RequiresEndingKeys { get; init; } = new();
    public List<WtStep> Steps { get; init; } = new();
}
public class WalkthroughSummary
{
    public string Id { get; init; } public string WorkId { get; init; } public string Source { get; init; }
    public string SourceUrl { get; init; } public string SourceAuthor { get; init; } public string SourceUpdatedOn { get; init; }
    public string Lang { get; init; } public int EndingCount { get; init; } public int SaveCount { get; init; } public int SegmentCount { get; init; }
    public List<WtCharacter> Characters { get; init; } = new();
}
public class WalkthroughChart
{
    public WalkthroughSummary Summary { get; init; }
    public List<WtSection> Sections { get; init; } = new();
    public List<WtEnding> Endings { get; init; } = new();
    public List<WtSegment> Segments { get; init; } = new();
    public string EntryLabel { get; init; }
}

/** 报错弹窗可复制的错误描述。 */
public class AppError
{
    public string Title { get; init; }
    public string Detail { get; init; }
    public Exception Cause { get; init; }

    public string Copyable()
    {
        var sb = new StringBuilder();
        sb.AppendLine("GalNook 错误报告");
        sb.AppendLine("标题: " + Title);
        sb.AppendLine("详情: " + Detail);
        if (Cause != null)
        {
            sb.AppendLine("异常: " + Cause.GetType().Name + ": " + Cause.Message);
            sb.AppendLine(Cause.ToString());
        }
        return sb.ToString();
    }

    public static AppError From(Exception t, string prefix = "请求失败")
    {
        if (t is HttpFailure f)
            return new AppError { Title = f.Status > 0 ? prefix + " (HTTP " + f.Status + ")" : prefix, Detail = Trunc(f.Body, 600) is { Length: > 0 } b ? b : (f.Message ?? "网络不可用"), Cause = f };
        return new AppError { Title = prefix, Detail = t.Message ?? t.GetType().Name, Cause = t };
    }

    static string Trunc(string s, int n) => s == null ? "" : (s.Length <= n ? s : s.Substring(0, n));
}

/** 各来源评分刻度不同（DLsite 5 分制、批评空间 100 分制），保留原始分值。 */
public static class ScaleFor
{
    public static double Get(string source, double score) => (source ?? "").ToLowerInvariant() switch
    {
        "dlsite" => 5.0,
        "erogamescape" or "vndb" or "steam" => 100.0,
        "bangumi" or "nextmoe" => 10.0,
        _ => score <= 5.0 ? 5.0 : score <= 10.0 ? 10.0 : 100.0,
    };
}
