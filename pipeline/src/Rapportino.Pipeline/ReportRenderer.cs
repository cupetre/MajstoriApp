using System.Reflection;
using Scriban;
using Scriban.Runtime;

namespace Rapportino.Pipeline;

/// <summary>
/// Renders an <see cref="Extraction"/> as the Macedonian text report.
/// Formatting lives here; wording and layout live in Templates/report.mk.scriban.
/// The output is a draft: a person checks it before it is sent (Stage A).
/// </summary>
public sealed class ReportRenderer
{
    private readonly Template _template;

    public ReportRenderer(string? templateText = null)
    {
        _template = Template.Parse(templateText ?? LoadEmbedded("report.mk.scriban"));
        if (_template.HasErrors)
            throw new InvalidOperationException("Report template errors: " + string.Join("; ", _template.Messages));
    }

    public string Render(Extraction e)
    {
        var hours = e.Jobs.SelectMany(j => j.Workers).Select(w => w.Hours).ToList();

        var model = new ScriptObject
        {
            ["electrician"] = e.Electrician ?? Format.Unknown,
            ["date"] = Format.Date(e.Date),
            ["jobs"] = e.Jobs.Select((j, i) => new ScriptObject
            {
                ["number"] = i + 1,
                ["customer"] = j.Customer ?? Format.Unknown,
                ["location"] = j.Location,
                ["notes"] = j.Notes,
                ["workers"] = j.Workers.Select(w => new ScriptObject
                {
                    ["name"] = w.Name ?? Format.Unknown,
                    ["hours"] = Format.Hours(w.Hours),
                }).ToList(),
                ["materials"] = j.Materials.Select(m => new ScriptObject
                {
                    ["item"] = m.Item ?? Format.Unknown,
                    ["qty"] = $"{Format.Number(m.Qty)} {Format.Unit(m.Unit)}".TrimEnd(),
                }).ToList(),
            }).ToList(),
            ["total_hours"] = Format.Hours(hours.Sum(h => h ?? 0)),
            ["total_incomplete"] = hours.Any(h => h is null),
            ["question"] = FollowUpQuestion.For(e),
        };

        var context = new TemplateContext { StrictVariables = true };
        context.PushGlobal(model);
        return _template.Render(context).Trim() + Environment.NewLine;
    }

    private static string LoadEmbedded(string name)
    {
        var asm = Assembly.GetExecutingAssembly();
        var resource = asm.GetManifestResourceNames().Single(n => n.EndsWith("." + name, StringComparison.Ordinal));
        using var stream = asm.GetManifestResourceStream(resource)!;
        using var reader = new StreamReader(stream);
        return reader.ReadToEnd();
    }
}
