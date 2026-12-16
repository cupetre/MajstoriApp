namespace Rapportino.Pipeline.Tests;

public class DayReportTests
{
    private static readonly DateOnly Day = new(2026, 12, 15);

    private static Extraction Part(string[] customers, params string[] missing) => new(1, "Горан", Day,
        customers.Select(c => new Job(c, null, [new Worker("Горан", null)], [], null)).ToList(), missing);

    private static readonly Extraction[] Parts =
    [
        Part(["Петровски"], "jobs[0].workers[0].hours"),
        Part(["Марија", "Ана"], "date", "electrician", "jobs[1].materials[2].qty", "jobs[0]"),
    ];

    [Fact]
    public void Jobs_follow_each_other_and_the_missing_fields_point_at_the_same_jobs()
    {
        var day = DayReport.Combine("Горан Стојановски", Day, Parts);

        Assert.Equal("Горан Стојановски", day.Electrician);
        Assert.Equal(Day, day.Date);
        Assert.Equal(["Петровски", "Марија", "Ана"], day.Jobs.Select(j => j.Customer));
        Assert.Equal(["jobs[0].workers[0].hours", "jobs[2].materials[2].qty", "jobs[1]"], day.MissingFields);
    }

    [Theory]
    [InlineData("jobs[0].workers[0].hours", 0, "jobs[0].workers[0].hours")]
    [InlineData("jobs[1]", 1, "jobs[0]")]
    [InlineData("jobs[2].materials[2].qty", 1, "jobs[1].materials[2].qty")]
    public void A_path_in_the_day_leads_back_to_its_recording(string path, int part, string own)
    {
        Assert.Equal((part, own), DayReport.Locate(Parts, path));
    }

    [Theory]
    [InlineData("jobs[3].customer")]
    [InlineData("date")]
    public void A_path_outside_the_day_is_refused(string path)
    {
        Assert.Throws<ArgumentException>(() => DayReport.Locate(Parts, path));
    }
}
