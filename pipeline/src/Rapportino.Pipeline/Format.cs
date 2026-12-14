using System.Globalization;

namespace Rapportino.Pipeline;

/// <summary>Macedonian display formats. Hard-coded so it does not depend on ICU being present on the host.</summary>
public static class Format
{
    private static readonly NumberFormatInfo Mk = new() { NumberDecimalSeparator = ",", NumberGroupSeparator = "." };

    private static readonly string[] Weekdays =
        ["недела", "понеделник", "вторник", "среда", "четврток", "петок", "сабота"];

    public const string Unknown = "?";

    public static string Number(decimal? value) => value is { } v ? v.ToString("0.##", Mk) : Unknown;

    public static string Hours(decimal? value) => $"{Number(value)} ч.";

    public static string Unit(string? unit) => unit switch
    {
        "m" => "м",
        "ком" => "ком.",
        null => "",
        _ => unit,
    };

    public static string Date(DateOnly? date) =>
        date is { } d ? $"{Weekdays[(int)d.DayOfWeek]}, {d:dd.MM.yyyy}" : Unknown;
}
