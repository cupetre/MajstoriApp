using System.Text.Json;
using Rapportino.Pipeline;

namespace Rapportino.Pipeline.Tests;

public class ReportTests
{
    private static readonly string ExamplePath = Path.Combine(
        AppContext.BaseDirectory, "..", "..", "..", "..", "..", "schema", "example.extraction.json");

    private static Extraction Example() => ExtractionJson.Parse(File.ReadAllText(ExamplePath));

    [Fact]
    public void Example_renders_jobs_hours_and_materials_in_macedonian_format()
    {
        var report = new ReportRenderer().Render(Example());

        Assert.Contains("Датум: понеделник, 23.11.2026", report);
        Assert.Contains("1. Петровски, Карпош 2, Скопје", report);
        Assert.Contains("• Дарко: 6,5 ч.", report);
        Assert.Contains("• кабел ППЈ 3x2,5: 50 м", report);
        Assert.Contains("• прекинувач: ? ком.", report);
        Assert.Contains("Вкупно часови за денот: 14 ч.", report);
    }

    [Fact]
    public void Missing_field_produces_exactly_one_question_and_no_confirmation_prompt()
    {
        var report = new ReportRenderer().Render(Example());

        Assert.Single(report.Split('\n'), l => l.TrimEnd().EndsWith('?'));
        Assert.Contains("Прекинувач кај Марија: колку парчиња потрошивте?", report);
        Assert.DoesNotContain("Ве молиме проверете", report);
    }

    [Fact]
    public void Complete_extraction_asks_for_confirmation()
    {
        var e = Example() with { MissingFields = [] };
        var report = new ReportRenderer().Render(e);

        Assert.Contains("Ве молиме проверете дали е сè точно.", report);
        Assert.DoesNotContain("Само едно прашање", report);
    }

    [Fact]
    public void Missing_hours_flags_total_as_incomplete()
    {
        var e = Example();
        var job = e.Jobs[0] with { Workers = [new Worker("Дарко", null)] };
        var report = new ReportRenderer().Render(e with { Jobs = [job, e.Jobs[1]], MissingFields = ["jobs[0].workers[0].hours"] });

        Assert.Contains("(не се внесени сите)", report);
        Assert.Contains("Колку часови работеше Дарко кај Петровски?", report);
    }

    [Theory]
    [InlineData("date", "За кој ден е овој извештај?")]
    [InlineData("jobs[0].workers[0].hours", "Колку часови работевте кај Петровски?")]
    [InlineData("jobs[1].customer", "Кај кого работевте во Аеродром?")]
    [InlineData("jobs[0].location", "Каде беше работата кај Петровски?")]
    [InlineData("jobs[0].materials[0].qty", "Кабел ППЈ 3x2,5 кај Петровски: колку метри потрошивте?")]
    [InlineData("jobs[0].materials[0].unit", "Кабел ППЈ 3x2,5 кај Петровски: во метри или во парчиња?")]
    [InlineData("jobs[9].customer", null)]
    [InlineData("nonsense", null)]
    public void Follow_up_question_per_path(string path, string? expected) =>
        Assert.Equal(expected, FollowUpQuestion.ForPath(Example(), path));

    [Fact]
    public void Unknown_property_is_rejected()
    {
        var json = File.ReadAllText(ExamplePath).Replace("\"electrician\":", "\"extra\": 1, \"electrician\":");
        Assert.Throws<JsonException>(() => ExtractionJson.Parse(json));
    }
}
