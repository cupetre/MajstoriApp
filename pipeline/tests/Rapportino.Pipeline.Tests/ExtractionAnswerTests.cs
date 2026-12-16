using Rapportino.Pipeline;

public class ExtractionAnswerTests
{
    private static Extraction Example() =>
        ExtractionJson.Parse(File.ReadAllText(Path.Combine(AppContext.BaseDirectory, "..", "..", "..", "..", "..", "schema", "example.extraction.json")));

    [Fact]
    public void Current_path_is_the_first_missing_field()
    {
        Assert.Equal("jobs[1].materials[1].qty", ExtractionAnswer.CurrentPath(Example()));
    }

    [Fact]
    public void Answering_fills_the_value_and_clears_the_question()
    {
        var e = ExtractionAnswer.Apply(Example(), "jobs[1].materials[1].qty", "2");

        Assert.Equal(2m, e.Jobs[1].Materials[1].Qty);
        Assert.Empty(e.MissingFields);
        Assert.Null(FollowUpQuestion.For(e));
    }

    [Fact]
    public void Hours_accept_a_decimal_comma()
    {
        var e = ExtractionAnswer.Apply(Example(), "jobs[0].workers[1].hours", "6,5");
        Assert.Equal(6.5m, e.Jobs[0].Workers[1].Hours);
    }

    [Theory]
    [InlineData("Метри", "m")]
    [InlineData("парчиња", "ком")]
    [InlineData("кила", "kg")]
    [InlineData("ролна", "ролна")]
    public void Units_are_accepted_as_people_type_them(string typed, string unit)
    {
        var e = ExtractionAnswer.Apply(Example(), "jobs[0].materials[0].unit", typed);
        Assert.Equal(unit, e.Jobs[0].Materials[0].Unit);
    }

    [Fact]
    public void Pieces_get_quick_answer_buttons_and_metres_do_not()
    {
        var e = Example();
        Assert.Equal([1, 2, 3, 4], ExtractionAnswer.Options(e, "jobs[1].materials[1].qty"));
        Assert.Empty(ExtractionAnswer.Options(e, "jobs[0].materials[0].qty"));
    }

    [Theory]
    [InlineData("jobs[1].materials[1].qty", "0")]
    [InlineData("jobs[1].materials[1].qty", "a few")]
    [InlineData("jobs[0].workers[0].hours", "30")]
    [InlineData("jobs[9].customer", "Петровски")]
    [InlineData("jobs[0].materials[0].unit", "metres")]
    [InlineData("jobs[0].customer", "  ")]
    public void Bad_answers_are_rejected(string path, string value)
    {
        Assert.Throws<ArgumentException>(() => ExtractionAnswer.Apply(Example(), path, value));
    }
}
