using System.Net;
using System.Net.Http.Json;
using System.Text.Json;

namespace Rapportino.Api.Tests;

/// <summary>All of a day's recordings make one report: checked, sent and confirmed as one.</summary>
[Collection("api")]
public class DayTests
{
    private static int _file;
    private readonly ApiFactory _f;

    public DayTests(ApiFactory f)
    {
        _f = f;
        _f.Transcriber.Enabled = true;
        _f.Transcriber.Throw = null;
        _f.Transcriber.Meanwhile = null;
        _f.Extractor.Enabled = true;
        _f.Extractor.Throw = null;
    }

    private async Task<Guid> Record(HttpClient phone, string client)
    {
        var id = Guid.NewGuid();
        (await phone.PutAsJsonAsync($"/api/clients/{id}", new { name = client })).EnsureSuccessStatusCode();
        var form = new MultipartFormDataContent { { new StringContent(id.ToString()), "clientId" } };
        form.Add(new ByteArrayContent([0, 0, 0, 24, 102, 116, 121, 112]), "audio", $"note-day-{Interlocked.Increment(ref _file)}.m4a");
        var res = await phone.PostAsync("/api/notes", form);
        res.EnsureSuccessStatusCode();
        return (await res.Content.ReadFromJsonAsync<JsonElement>()).GetProperty("id").GetGuid();
    }

    /// <summary>A recording with a checked draft. Null hours become the question.</summary>
    private async Task<Guid> Draft(HttpClient phone, string client, string? date, decimal? hours)
    {
        var note = await Record(phone, client);
        var json = JsonSerializer.Serialize(new
        {
            schema_version = 1,
            electrician = (string?)null,
            date,
            jobs = new[] { new { customer = client, location = (string?)null, workers = new[] { new { name = "Горан", hours } }, materials = Array.Empty<object>(), notes = (string?)null } },
            missing_fields = new[] { "electrician", "date" }.Concat(hours is null ? ["jobs[0].workers[0].hours"] : Array.Empty<string>()),
        });
        var res = await _f.Admin().PutAsJsonAsync($"/admin/notes/{note}/extraction", new { text = json });
        Assert.True(res.IsSuccessStatusCode, await res.Content.ReadAsStringAsync());
        return note;
    }

    private static string[] Customers(JsonElement report) =>
        report.GetProperty("jobs").EnumerateArray().Select(j => j.GetProperty("customer").GetString()!).ToArray();

    private static string? Question(JsonElement report) =>
        report.GetProperty("question") is { ValueKind: JsonValueKind.Object } q ? q.GetProperty("path").GetString() : null;

    [Fact]
    public async Task Several_recordings_in_a_day_make_one_report()
    {
        var phone = await _f.Phone();
        var a = await Draft(phone, "Петровски", "2026-12-15", 6);
        var b = await Draft(phone, "Марија", "2026-12-15", 1.5m);
        Assert.Equal(HttpStatusCode.NoContent, (await _f.Send(a, b)).StatusCode);

        var report = Assert.Single(await ApiFactory.Reports(phone));
        Assert.Equal("2026-12-15", report.GetProperty("id").GetString());
        Assert.Equal(["Петровски", "Марија"], Customers(report));
        Assert.Contains("7,5", report.GetProperty("reportText").GetString());

        (await phone.PostAsync("/api/reports/2026-12-15/confirm", null)).EnsureSuccessStatusCode();
        Assert.Equal(Data.NoteStatus.Confirmed, (await _f.Note(a)).Status);
        Assert.Equal(Data.NoteStatus.Confirmed, (await _f.Note(b)).Status);
    }

    [Fact]
    public async Task Questions_come_one_at_a_time_and_land_on_the_right_client()
    {
        var phone = await _f.Phone();
        await _f.Send(await Draft(phone, "Петровски", "2026-12-15", null), await Draft(phone, "Марија", "2026-12-15", null));

        var report = Assert.Single(await ApiFactory.Reports(phone));
        Assert.Equal("jobs[0].workers[0].hours", Question(report));

        async Task<JsonElement> Answer(string path, string value) => await (await phone.PostAsJsonAsync(
            "/api/reports/2026-12-15/answer", new { path, value })).EnsureSuccessStatusCode().Content.ReadFromJsonAsync<JsonElement>();
        report = await Answer("jobs[0].workers[0].hours", "6");
        Assert.Equal("jobs[1].workers[0].hours", Question(report));
        Assert.Contains("Марија", report.GetProperty("question").GetProperty("text").GetString());
        report = await Answer("jobs[1].workers[0].hours", "1,5");

        Assert.Null(Question(report));
        var hours = report.GetProperty("jobs").EnumerateArray().Select(j => j.GetProperty("workers")[0].GetProperty("hours").GetDecimal());
        Assert.Equal([6m, 1.5m], hours);
    }

    [Fact]
    public async Task A_late_recording_reopens_the_day_at_the_end_of_the_report()
    {
        var phone = await _f.Phone();
        var late = await Draft(phone, "Марија", "2026-12-15", 2); // recorded first, checked last
        await _f.Send(await Draft(phone, "Петровски", "2026-12-15", 6));
        (await phone.PostAsync("/api/reports/2026-12-15/confirm", null)).EnsureSuccessStatusCode();

        await _f.Send(late);

        var report = Assert.Single(await ApiFactory.Reports(phone));
        Assert.False(report.GetProperty("confirmed").GetBoolean());
        // Jobs he already saw keep their place, so an answer on its way can't land on another client.
        Assert.Equal(["Петровски", "Марија"], Customers(report));
    }

    [Fact]
    public async Task He_only_confirms_what_he_saw()
    {
        var phone = await _f.Phone();
        await _f.Send(await Draft(phone, "Петровски", "2026-12-15", 6));
        var late = await Draft(phone, "Марија", "2026-12-15", 2);
        await _f.Send(late); // arrives while the report with one job is open on the phone

        var res = await phone.PostAsJsonAsync("/api/reports/2026-12-15/confirm", new { jobs = 1 });
        Assert.Equal(HttpStatusCode.Conflict, res.StatusCode);
        Assert.Equal(Data.NoteStatus.Approved, (await _f.Note(late)).Status);
        Assert.Equal(HttpStatusCode.OK, (await phone.PostAsJsonAsync("/api/reports/2026-12-15/confirm", new { jobs = 2 })).StatusCode);
    }

    [Fact]
    public async Task Days_he_has_not_confirmed_stay_on_the_phone()
    {
        var phone = await _f.Phone();
        foreach (var day in new[] { "2026-12-13", "2026-12-14", "2026-12-15" }) await _f.Send(await Draft(phone, "Петровски", day, 6));
        Assert.Equal(["2026-12-15", "2026-12-14", "2026-12-13"], (await ApiFactory.Reports(phone)).Select(r => r.GetProperty("id").GetString()));

        // Once confirmed, only the newest day stays.
        foreach (var day in new[] { "2026-12-13", "2026-12-15" }) (await phone.PostAsync($"/api/reports/{day}/confirm", null)).EnsureSuccessStatusCode();
        Assert.Equal(["2026-12-15", "2026-12-14"], (await ApiFactory.Reports(phone)).Select(r => r.GetProperty("id").GetString()));
    }

    [Fact]
    public async Task Without_a_date_it_is_the_day_it_was_recorded_and_nobody_is_asked()
    {
        var phone = await _f.Phone();
        var note = await Draft(phone, "Петровски", null, 6);
        await _f.Send(note);

        var report = Assert.Single(await ApiFactory.Reports(phone));
        var recorded = DateOnly.FromDateTime(Processing.Skopje.Local((await _f.Note(note)).ReceivedAt).DateTime);
        Assert.Equal(recorded.ToString("yyyy-MM-dd"), report.GetProperty("id").GetString());
        Assert.Null(Question(report)); // the account already says who he is
    }

    [Fact]
    public async Task Only_checked_drafts_of_one_persons_day_can_be_sent_together()
    {
        var goran = await _f.Phone("Горан");
        var ready = await Draft(goran, "Петровски", "2026-12-15", 6);

        Assert.Equal(HttpStatusCode.Conflict, (await _f.Send(ready, await Record(goran, "Марија"))).StatusCode); // no draft yet
        Assert.Equal(HttpStatusCode.Conflict, (await _f.Send(ready, await Draft(goran, "Марија", "2026-12-14", 1))).StatusCode); // another day
        Assert.Equal(HttpStatusCode.Conflict, (await _f.Send(ready, await Draft(await _f.Phone("Драган"), "Ана", "2026-12-15", 1))).StatusCode); // another person
        Assert.Equal(HttpStatusCode.NotFound, (await _f.Send()).StatusCode);
        Assert.Equal(HttpStatusCode.NotFound, (await _f.Send(ready, Guid.NewGuid())).StatusCode);

        Assert.Empty(await ApiFactory.Reports(goran));
        Assert.Equal(HttpStatusCode.NotFound, (await goran.PostAsync("/api/reports/2026-12-15/confirm", null)).StatusCode);
    }

    [Fact]
    public async Task The_reviewer_sees_the_whole_day_and_what_is_not_ready()
    {
        var phone = await _f.Phone();
        var today = DateOnly.FromDateTime(Processing.Skopje.Local(DateTimeOffset.UtcNow).DateTime).ToString("yyyy-MM-dd");
        var a = await Draft(phone, "Петровски", today, 6);
        var b = await Draft(phone, "Марија", today, 2);
        var waiting = await Record(phone, "Ана");
        await Draft(phone, "Стојан", "2026-12-01", 2);

        var day = (await _f.Admin().GetFromJsonAsync<JsonElement>($"/admin/notes/{b}")).GetProperty("day");
        Assert.Equal(today, day.GetProperty("date").GetString());
        var notes = day.GetProperty("notes").EnumerateArray()
            .Select(n => (n.GetProperty("id").GetGuid(), n.GetProperty("client").GetString(), n.GetProperty("status").GetString()));
        Assert.Equal([(a, "Петровски", "ReadyForReview"), (b, "Марија", "ReadyForReview"), (waiting, "Ана", "Received")], notes);

        var text = day.GetProperty("reportText").GetString();
        Assert.Contains("Петровски", text);
        Assert.Contains("Марија", text);
        Assert.DoesNotContain("Стојан", text);
    }
}
