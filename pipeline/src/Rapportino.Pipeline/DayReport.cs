using System.Text.RegularExpressions;

namespace Rapportino.Pipeline;

/// <summary>
/// One report for the day out of that day's recordings. Each recording keeps its own extraction;
/// this puts their jobs one after another and translates field paths between the two.
/// </summary>
public static partial class DayReport
{
    [GeneratedRegex(@"^jobs\[(?<j>\d+)\]")]
    private static partial Regex JobPrefix();

    public static Extraction Combine(string? electrician, DateOnly day, IReadOnlyList<Extraction> parts)
    {
        var missing = new List<string>();
        var before = 0;
        foreach (var part in parts)
        {
            // The account and the day are known here, so only questions about jobs remain.
            missing.AddRange(part.MissingFields.Where(p => JobPrefix().IsMatch(p)).Select(p => Shift(p, before)));
            before += part.Jobs.Count;
        }
        return new Extraction(1, electrician, day, parts.SelectMany(p => p.Jobs).ToList(), missing);
    }

    /// <summary>Which recording a path in the day's report is about, and the path within that recording.</summary>
    public static (int Part, string Path) Locate(IReadOnlyList<Extraction> parts, string path)
    {
        if (JobPrefix().Match(path) is { Success: true } m)
        {
            var job = int.Parse(m.Groups["j"].Value);
            var before = 0;
            for (var i = 0; i < parts.Count; before += parts[i++].Jobs.Count)
                if (job < before + parts[i].Jobs.Count) return (i, Shift(path, -before));
        }
        throw new ArgumentException($"'{path}' is not in this report.", nameof(path));
    }

    private static string Shift(string path, int by) =>
        JobPrefix().Replace(path, m => $"jobs[{int.Parse(m.Groups["j"].Value) + by}]");
}
