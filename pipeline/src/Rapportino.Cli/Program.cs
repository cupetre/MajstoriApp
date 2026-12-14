using System.Text;
using System.Text.Json;
using Rapportino.Pipeline;

// Stage A local tool. Steps:
//   1. transcribe  audio -> transcript         (not written yet)
//   2. extract     transcript -> JSON          (not written yet: LLM + glossary + few-shot)
//   3. render      JSON -> Macedonian report   (this command)
//   4. review      a person checks the draft before it is sent

Console.OutputEncoding = Encoding.UTF8;

if (args is not ["render", var jsonPath, ..])
{
    Console.Error.WriteLine("Usage: rapportino render <extraction.json> [--template <file.scriban>] [--out <report.txt>]");
    return 2;
}

string? Option(string name)
{
    var i = Array.IndexOf(args, name);
    return i >= 0 && i + 1 < args.Length ? args[i + 1] : null;
}

try
{
    var extraction = ExtractionJson.Parse(File.ReadAllText(jsonPath, Encoding.UTF8));
    var templatePath = Option("--template");
    var renderer = new ReportRenderer(templatePath is null ? null : File.ReadAllText(templatePath, Encoding.UTF8));
    var report = renderer.Render(extraction);

    if (Option("--out") is { } outPath)
    {
        File.WriteAllText(outPath, report, new UTF8Encoding(false));
        Console.Error.WriteLine($"Draft written to {outPath}. Check it before sending.");
    }
    else
    {
        Console.Write(report);
    }
    return 0;
}
catch (Exception ex) when (ex is JsonException or IOException or InvalidOperationException)
{
    Console.Error.WriteLine($"error: {ex.Message}");
    return 1;
}
