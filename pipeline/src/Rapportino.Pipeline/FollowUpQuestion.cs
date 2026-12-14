using System.Text.RegularExpressions;

namespace Rapportino.Pipeline;

/// <summary>
/// Turns the first entry of missing_fields into one short question in Macedonian (formal Вие).
/// Rule from CLAUDE.md: at most one follow-up question at a time.
/// </summary>
public static partial class FollowUpQuestion
{
    [GeneratedRegex(@"^jobs\[(?<j>\d+)\](?:\.(?<jf>customer|location|notes)|\.workers\[(?<w>\d+)\]\.(?<wf>name|hours)|\.materials\[(?<m>\d+)\]\.(?<mf>item|qty|unit))?$")]
    private static partial Regex JobPath();

    public static string? For(Extraction e)
    {
        foreach (var path in e.MissingFields)
        {
            var q = ForPath(e, path);
            if (q is not null) return q;
        }
        return null;
    }

    public static string? ForPath(Extraction e, string path)
    {
        if (path == "electrician") return "Како да Ве запишеме во извештајот (име и презиме)?";
        if (path == "date") return "За кој ден е овој извештај?";

        var m = JobPath().Match(path);
        if (!m.Success) return null;

        var ji = int.Parse(m.Groups["j"].Value);
        if (ji >= e.Jobs.Count) return null;
        var job = e.Jobs[ji];
        var at = job.Customer is { Length: > 0 } c ? $"кај {c}" : $"на работата бр. {ji + 1}";

        if (m.Groups["jf"].Success)
        {
            return m.Groups["jf"].Value switch
            {
                "customer" => job.Location is { Length: > 0 } loc
                    ? $"Кај кого работевте во {loc}?"
                    : $"Кај кого беше работата бр. {ji + 1}?",
                "location" => $"Каде беше работата {at}?",
                _ => $"Што точно работевте {at}?",
            };
        }

        if (m.Groups["w"].Success)
        {
            var wi = int.Parse(m.Groups["w"].Value);
            var worker = wi < job.Workers.Count ? job.Workers[wi] : null;
            if (m.Groups["wf"].Value == "name") return $"Кој уште работеше {at}?";
            var isOwner = worker?.Name is null || worker.Name == e.Electrician;
            return isOwner
                ? $"Колку часови работевте {at}?"
                : $"Колку часови работеше {worker!.Name} {at}?";
        }

        var mi = int.Parse(m.Groups["m"].Value);
        var mat = mi < job.Materials.Count ? job.Materials[mi] : null;
        var item = Capitalize(mat?.Item) ?? "Материјалот";
        return m.Groups["mf"].Value switch
        {
            "item" => $"Кој материјал потрошивте {at}"
                      + (mat?.Qty is { } q ? $" ({Format.Number(q)} {Format.Unit(mat.Unit)})" : "") + "?",
            "unit" => $"{item} {at}: во метри или во парчиња?",
            _ => $"{item} {at}: колку {UnitPlural(mat?.Unit)}потрошивте?",
        };
    }

    private static string UnitPlural(string? unit) => unit switch
    {
        "m" => "метри ",
        "ком" => "парчиња ",
        "ролна" => "ролни ",
        "пакет" => "пакети ",
        "кутија" => "кутии ",
        "kg" => "килограми ",
        "l" => "литри ",
        _ => "",
    };

    private static string? Capitalize(string? s) =>
        string.IsNullOrEmpty(s) ? null : char.ToUpperInvariant(s[0]) + s[1..];
}
