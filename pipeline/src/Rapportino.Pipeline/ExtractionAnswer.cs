using System.Globalization;
using System.Text.RegularExpressions;

namespace Rapportino.Pipeline;

/// <summary>
/// Writes the electrician's answer to the follow-up question back into the extraction
/// and removes that path from missing_fields, so the next question (if any) comes up.
/// </summary>
public static partial class ExtractionAnswer
{
    [GeneratedRegex(@"^jobs\[(?<j>\d+)\]\.(?:(?<jf>customer|location|notes)|workers\[(?<w>\d+)\]\.(?<wf>name|hours)|materials\[(?<m>\d+)\]\.(?<mf>item|qty|unit))$")]
    private static partial Regex FieldPath();

    private static readonly string[] Units = ["m", "ком", "ролна", "пакет", "кутија", "kg", "l"];

    /// <summary>The path the follow-up question is about: the first missing field.</summary>
    public static string? CurrentPath(Extraction e) =>
        e.MissingFields.FirstOrDefault(p => FollowUpQuestion.ForPath(e, p) is not null);

    /// <summary>Quick-answer buttons for the question at <paramref name="path"/>; empty means answer by voice.</summary>
    public static IReadOnlyList<int> Options(Extraction e, string path)
    {
        var m = FieldPath().Match(path);
        if (!m.Success || m.Groups["mf"].Value != "qty") return [];
        var job = e.Jobs[int.Parse(m.Groups["j"].Value)];
        var mi = int.Parse(m.Groups["m"].Value);
        var unit = mi < job.Materials.Count ? job.Materials[mi].Unit : null;
        return unit is "ком" or "кутија" or "пакет" or "ролна" ? [1, 2, 3, 4] : [];
    }

    public static Extraction Apply(Extraction e, string path, string value)
    {
        value = value.Trim();
        if (value.Length == 0) throw new ArgumentException("The answer is empty.", nameof(value));

        var rest = e.MissingFields.Where(p => p != path).ToList();
        if (path == "electrician") return e with { Electrician = value, MissingFields = rest };
        if (path == "date")
            return e with { Date = DateOnly.ParseExact(value, "yyyy-MM-dd", CultureInfo.InvariantCulture), MissingFields = rest };

        var m = FieldPath().Match(path);
        if (!m.Success) throw new ArgumentException($"Cannot answer '{path}'.", nameof(path));
        var ji = Index(m, "j", e.Jobs.Count, path);
        var job = e.Jobs[ji];

        if (m.Groups["jf"].Success)
        {
            job = m.Groups["jf"].Value switch
            {
                "customer" => job with { Customer = value },
                "location" => job with { Location = value },
                _ => job with { Notes = value },
            };
        }
        else if (m.Groups["w"].Success)
        {
            var wi = Index(m, "w", job.Workers.Count, path);
            var w = job.Workers[wi];
            w = m.Groups["wf"].Value == "name" ? w with { Name = value } : w with { Hours = Hours(value) };
            job = job with { Workers = Replace(job.Workers, wi, w) };
        }
        else
        {
            var mi = Index(m, "m", job.Materials.Count, path);
            var mat = job.Materials[mi];
            mat = m.Groups["mf"].Value switch
            {
                "item" => mat with { Item = value },
                "qty" => mat with { Qty = Positive(value) },
                _ => mat with { Unit = Unit(value) },
            };
            job = job with { Materials = Replace(job.Materials, mi, mat) };
        }

        return e with { Jobs = Replace(e.Jobs, ji, job), MissingFields = rest };
    }

    private static int Index(Match m, string group, int count, string path)
    {
        var i = int.Parse(m.Groups[group].Value);
        return i < count ? i : throw new ArgumentException($"'{path}' points past the end of the report.", nameof(path));
    }

    /// <summary>Accepts the units as people type them: the question itself says "во метри или во парчиња?".</summary>
    private static string Unit(string value) => value.ToLowerInvariant() switch
    {
        "метри" or "метар" or "м" => "m",
        "парчиња" or "парче" or "комада" => "ком",
        "ролни" => "ролна",
        "пакети" => "пакет",
        "кутии" => "кутија",
        "килограми" or "кила" or "кг" => "kg",
        "литри" or "литар" or "л" => "l",
        var u when Units.Contains(u) => u,
        _ => throw new ArgumentException($"Unknown unit '{value}'.", nameof(value)),
    };

    private static decimal Number(string value) =>
        decimal.TryParse(value.Replace(',', '.'), NumberStyles.Number, CultureInfo.InvariantCulture, out var d)
            ? d
            : throw new ArgumentException($"'{value}' is not a number.", nameof(value));

    private static decimal Positive(string value) =>
        Number(value) is > 0 and var d ? d : throw new ArgumentException("A quantity must be above zero.", nameof(value));

    private static decimal Hours(string value) =>
        Number(value) is >= 0 and <= 24 and var d ? d : throw new ArgumentException("Hours must be between 0 and 24.", nameof(value));

    private static List<T> Replace<T>(IReadOnlyList<T> list, int index, T item)
    {
        var copy = list.ToList();
        copy[index] = item;
        return copy;
    }
}
