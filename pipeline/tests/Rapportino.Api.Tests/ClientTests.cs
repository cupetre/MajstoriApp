using System.Globalization;
using System.Net;
using System.Net.Http.Json;
using System.Text.Json;

namespace Rapportino.Api.Tests;

[Collection("api")]
public class ClientTests
{
    private readonly ApiFactory _f;

    public ClientTests(ApiFactory f)
    {
        _f = f;
        _f.Transcriber.Enabled = true;
        _f.Transcriber.Throw = null;
        _f.Transcriber.Meanwhile = null;
        _f.Extractor.Enabled = true;
        _f.Extractor.Throw = null;
    }

    private static Task<HttpResponseMessage> Put(HttpClient phone, Guid id, string? name, string? address = null, string? number = null) =>
        phone.PutAsJsonAsync($"/api/clients/{id}", new { name, address, phone = number });

    private static async Task<Guid> Add(HttpClient phone, string name, string? address = null)
    {
        var id = Guid.NewGuid();
        Assert.Equal(HttpStatusCode.NoContent, (await Put(phone, id, name, address)).StatusCode);
        return id;
    }

    private static async Task<JsonElement[]> List(HttpClient phone) =>
        (await phone.GetFromJsonAsync<JsonElement>("/api/clients")).EnumerateArray().ToArray();

    private static Task<HttpResponseMessage> Send(HttpClient phone, string file, string? client)
    {
        var form = new MultipartFormDataContent();
        if (client is not null) form.Add(new StringContent(client), "clientId");
        form.Add(new ByteArrayContent([0, 0, 0, 24, 102, 116, 121, 112]), "audio", file);
        return phone.PostAsync("/api/notes", form);
    }

    private static async Task<Guid> Record(HttpClient phone, string file, Guid client)
    {
        var res = await Send(phone, file, client.ToString());
        Assert.True(res.IsSuccessStatusCode, await res.Content.ReadAsStringAsync());
        return (await res.Content.ReadFromJsonAsync<JsonElement>()).GetProperty("id").GetGuid();
    }

    /// <summary>A person fills in the report and sends it, and the electrician taps "Correct".</summary>
    private async Task Finish(HttpClient phone, Guid note, string json, bool confirm = true)
    {
        var saved = await _f.Admin().PutAsJsonAsync($"/admin/notes/{note}/extraction", new { text = json });
        Assert.True(saved.IsSuccessStatusCode, await saved.Content.ReadAsStringAsync());
        (await _f.Admin().PostAsync($"/admin/notes/{note}/approve", null)).EnsureSuccessStatusCode();
        if (confirm) (await phone.PostAsync($"/api/reports/{note}/confirm", null)).EnsureSuccessStatusCode();
    }

    private static string Day(string date, string workers, string materials = "") => $$"""
        {"schema_version":1,"electrician":"Горан","date":"{{date}}",
         "jobs":[{"customer":"Петровска","location":null,"workers":[{{workers}}],"materials":[{{materials}}],"notes":null}],
         "missing_fields":[]}
        """;

    [Fact]
    public async Task Clients_need_a_logged_in_phone()
    {
        Assert.Equal(HttpStatusCode.Unauthorized, (await _f.CreateClient().GetAsync("/api/clients")).StatusCode);
    }

    [Fact]
    public async Task A_client_typed_once_is_in_the_list()
    {
        var phone = await _f.Phone();
        var id = Guid.NewGuid();
        Assert.Equal(HttpStatusCode.NoContent, (await Put(phone, id, "  Петровски ", "Карпош 2", " 070 111 222 ")).StatusCode);

        var c = Assert.Single(await List(phone));
        Assert.Equal(id, c.GetProperty("id").GetGuid());
        Assert.Equal("Петровски", c.GetProperty("name").GetString());
        Assert.Equal("Карпош 2", c.GetProperty("address").GetString());
        Assert.Equal("070 111 222", c.GetProperty("phone").GetString());
        Assert.Empty(c.GetProperty("days").EnumerateArray());
        Assert.Empty(c.GetProperty("materials").EnumerateArray());
    }

    [Fact]
    public async Task Only_the_name_is_required()
    {
        var phone = await _f.Phone();
        await Put(phone, Guid.NewGuid(), "Марија", " ", "");
        var c = Assert.Single(await List(phone));
        Assert.Equal(JsonValueKind.Null, c.GetProperty("address").ValueKind);
        Assert.Equal(JsonValueKind.Null, c.GetProperty("phone").ValueKind);

        foreach (var bad in new[] { null, "", "   ", new string('а', 201) })
        {
            var res = await Put(phone, Guid.NewGuid(), bad);
            Assert.Equal(HttpStatusCode.BadRequest, res.StatusCode);
            Assert.Equal("client_name_invalid", (await res.Content.ReadFromJsonAsync<JsonElement>()).GetProperty("error").GetString());
        }
    }

    [Fact]
    public async Task Sending_the_same_client_again_updates_it()
    {
        var phone = await _f.Phone();
        var id = await Add(phone, "Петровски");
        await Put(phone, id, "Петровски Јован", "Карпош 2");

        var c = Assert.Single(await List(phone));
        Assert.Equal("Петровски Јован", c.GetProperty("name").GetString());
        Assert.Equal("Карпош 2", c.GetProperty("address").GetString());
    }

    [Fact]
    public async Task Nobody_sees_or_uses_someone_elses_clients()
    {
        var goran = await _f.Phone("Горан");
        var other = await _f.Phone("Драган");
        var id = await Add(goran, "Петровски");

        Assert.Empty(await List(other));
        Assert.Equal(HttpStatusCode.NotFound, (await Put(other, id, "Украден")).StatusCode);
        Assert.Equal("Петровски", Assert.Single(await List(goran)).GetProperty("name").GetString());
        Assert.Equal(HttpStatusCode.Conflict, (await Send(other, "note-c1.m4a", id.ToString())).StatusCode);
    }

    [Fact]
    public async Task A_recording_for_an_unknown_client_is_refused_and_not_stored()
    {
        var phone = await _f.Phone();
        foreach (var unknown in new[] { Guid.NewGuid().ToString(), "not-an-id" })
        {
            var res = await Send(phone, "note-c2.m4a", unknown);
            Assert.Equal(HttpStatusCode.Conflict, res.StatusCode);
            Assert.Equal("client_unknown", (await res.Content.ReadFromJsonAsync<JsonElement>()).GetProperty("error").GetString());
        }

        // Once the client is there, the same file goes through.
        var res2 = await Send(phone, "note-c2.m4a", (await Add(phone, "Марија")).ToString());
        Assert.Equal(HttpStatusCode.Accepted, res2.StatusCode);
    }

    [Fact]
    public async Task The_report_belongs_to_the_chosen_client_whatever_whisper_heard()
    {
        var phone = await _f.Phone();
        var client = await Add(phone, "Петровски Јован", "Карпош 2");
        var note = await Record(phone, "note-c3.m4a", client);
        const string heard = """
            {"schema_version":1,"electrician":"Горан","date":"2026-12-16",
             "jobs":[{"customer":"Петревска","location":null,"workers":[{"name":"Горан","hours":null}],"materials":[],"notes":null}],
             "missing_fields":["jobs[0].customer","jobs[0].location","jobs[0].workers[0].hours"]}
            """;
        await Finish(phone, note, heard, confirm: false);

        var report = await phone.GetFromJsonAsync<JsonElement>("/api/reports/latest");
        Assert.Equal(client, report.GetProperty("clientId").GetGuid());
        Assert.Equal("Петровски Јован", report.GetProperty("jobs")[0].GetProperty("customer").GetString());
        Assert.Equal("Карпош 2", report.GetProperty("jobs")[0].GetProperty("location").GetString());
        // No "which customer?" and no "where?": the only question left is the one that matters.
        Assert.Equal("jobs[0].workers[0].hours", report.GetProperty("question").GetProperty("path").GetString());
    }

    [Fact]
    public async Task A_client_without_an_address_is_not_asked_about_every_time()
    {
        var phone = await _f.Phone();
        var note = await Record(phone, "note-c4.m4a", await Add(phone, "Марија"));
        await Finish(phone, note, """
            {"schema_version":1,"electrician":"Горан","date":"2026-12-16",
             "jobs":[{"customer":null,"location":null,"workers":[{"name":"Горан","hours":2}],"materials":[],"notes":null}],
             "missing_fields":["jobs[0].customer","jobs[0].location"]}
            """, confirm: false);

        var report = await phone.GetFromJsonAsync<JsonElement>("/api/reports/latest");
        Assert.Equal(JsonValueKind.Null, report.GetProperty("question").ValueKind);
        Assert.Equal(JsonValueKind.Null, report.GetProperty("jobs")[0].GetProperty("location").ValueKind);
    }

    [Fact]
    public async Task A_place_he_said_is_kept()
    {
        var phone = await _f.Phone();
        var note = await Record(phone, "note-c5.m4a", await Add(phone, "Петровски", "Карпош 2"));
        await Finish(phone, note, Day("2026-12-16", """{"name":"Горан","hours":2}""").Replace("\"location\":null", "\"location\":\"викендичка, Маврово\""), confirm: false);

        var report = await phone.GetFromJsonAsync<JsonElement>("/api/reports/latest");
        Assert.Equal("викендичка, Маврово", report.GetProperty("jobs")[0].GetProperty("location").GetString());
    }

    [Fact]
    public async Task Confirmed_reports_add_up_in_the_clients_history()
    {
        var phone = await _f.Phone();
        var petrovski = await Add(phone, "Петровски");
        await Add(phone, "Марија");

        await Finish(phone, await Record(phone, "note-d1.m4a", petrovski), Day("2026-12-14",
            """{"name":"Горан","hours":6},{"name":"Дарко","hours":6.5}""",
            """{"item":"кабел","qty":50,"unit":"m"},{"item":"штекер","qty":8,"unit":"ком"}"""));
        await Finish(phone, await Record(phone, "note-d2.m4a", petrovski), Day("2026-12-15",
            """{"name":"Горан","hours":2}""", """{"item":"Кабел","qty":30,"unit":"m"},{"item":"кабел","qty":1,"unit":"ролна"}"""));
        // A second recording for the same day belongs to the same day.
        await Finish(phone, await Record(phone, "note-d3.m4a", petrovski), Day("2026-12-15",
            """{"name":"Горан","hours":1.5},{"name":"Дарко","hours":null}""", """{"item":"прекинувач","qty":null,"unit":"ком"}"""));
        // Not confirmed yet, so it does not count.
        await Finish(phone, await Record(phone, "note-d4.m4a", petrovski), Day("2026-12-16", """{"name":"Горан","hours":9}"""), confirm: false);

        var clients = await List(phone);
        Assert.Equal("Петровски", clients[0].GetProperty("name").GetString()); // used last, so it comes first
        Assert.Empty(clients[1].GetProperty("days").EnumerateArray());

        var days = clients[0].GetProperty("days").EnumerateArray()
            .Select(d => $"{d.GetProperty("date").GetString()} {d.GetProperty("hours").GetDecimal().ToString("0.0", CultureInfo.InvariantCulture)} {string.Join("+", d.GetProperty("workers").EnumerateArray().Select(w => w.GetString()))}");
        Assert.Equal(["2026-12-15 3.5 Горан+Дарко", "2026-12-14 12.5 Горан+Дарко"], days, StringComparer.Ordinal);

        var materials = clients[0].GetProperty("materials").EnumerateArray()
            .Select(m => $"{m.GetProperty("item").GetString()}|{(m.GetProperty("qty") is { ValueKind: JsonValueKind.Number } q ? q.GetDecimal().ToString("0") : "?")}|{m.GetProperty("unit").GetString()}");
        Assert.Equal(["кабел|80|m", "штекер|8|ком", "кабел|1|ролна", "прекинувач|?|ком"], materials, StringComparer.Ordinal);
    }

    [Fact]
    public async Task Claude_is_told_which_client_was_chosen()
    {
        await _f.RunPending(); // nothing left over from other tests
        var phone = await _f.Phone();
        await Record(phone, "note-c7.m4a", await Add(phone, "Петровски Јован"));

        await _f.RunPending();

        Assert.Equal("Петровски Јован", _f.Extractor.Client);
    }

    [Fact]
    public async Task The_review_page_shows_which_client_a_recording_is_for()
    {
        var phone = await _f.Phone();
        var note = await Record(phone, "note-c6.m4a", await Add(phone, "Петровски", "Карпош 2"));

        var detail = await _f.Admin().GetFromJsonAsync<JsonElement>($"/admin/notes/{note}");
        Assert.Equal("Петровски", detail.GetProperty("client").GetProperty("name").GetString());
        Assert.Equal("Карпош 2", detail.GetProperty("client").GetProperty("address").GetString());
        var list = await _f.Admin().GetFromJsonAsync<JsonElement>("/admin/notes");
        Assert.Equal("Петровски", list.EnumerateArray().Single(n => n.GetProperty("id").GetGuid() == note).GetProperty("client").GetString());
    }
}
