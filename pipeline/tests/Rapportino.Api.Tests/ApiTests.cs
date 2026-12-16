using System.Net;
using System.Net.Http.Headers;
using System.Net.Http.Json;
using System.Text.Json;
using Microsoft.AspNetCore.Hosting;
using Microsoft.AspNetCore.Mvc.Testing;
using Microsoft.AspNetCore.TestHost;
using Microsoft.EntityFrameworkCore;
using Microsoft.Extensions.DependencyInjection;
using Rapportino.Api.Data;
using Rapportino.Api.Processing;
using Rapportino.Pipeline;

namespace Rapportino.Api.Tests;

public sealed class FakeTranscriber : ITranscriber
{
    public const string Normal = "Денеска бев кај Петровски во Карпош ... и кај Марија, ставив прекинувачи.";

    public bool Enabled { get; set; } = true;
    public Exception? Throw { get; set; }

    /// <summary>Something a person does while Whisper is still reading the file.</summary>
    public Func<Task>? Meanwhile { get; set; }

    public async Task<string> Transcribe(string audioPath, CancellationToken ct)
    {
        await using var reading = AudioStore.OpenRead(audioPath);
        if (Meanwhile is not null) await Meanwhile();
        return Throw is not null ? throw Throw : Normal;
    }
}

public sealed class FakeExtractor : IExtractor
{
    public bool Enabled { get; set; } = true;
    public Exception? Throw { get; set; }

    /// <summary>The client Claude was told about in the last call.</summary>
    public string? Client { get; private set; }

    public Task<Extraction> Extract(string transcript, string electrician, string? client, DateOnly messageDate, CancellationToken ct)
    {
        Client = client;
        return Throw is not null ? Task.FromException<Extraction>(Throw) : Task.FromResult(ApiFactory.Example());
    }
}

/// <summary>Runs the API against a throwaway "rapportino_test" database in the dev Postgres container.</summary>
public sealed class ApiFactory : WebApplicationFactory<Program>
{
    public static readonly string Db = Environment.GetEnvironmentVariable("RAPPORTINO_TEST_DB")
        ?? "Host=localhost;Port=55432;Database=rapportino_test;Username=rapportino;Password=rapportino-dev";

    public const string AdminKey = "test-admin-key";
    public string AudioDir { get; } = Path.Combine(Path.GetTempPath(), "rapportino-test-audio-" + Guid.NewGuid().ToString("N"));
    public FakeTranscriber Transcriber { get; } = new();
    public FakeExtractor Extractor { get; } = new();

    public static Extraction Example() => ExtractionJson.Parse(File.ReadAllText(
        Path.Combine(AppContext.BaseDirectory, "..", "..", "..", "..", "..", "schema", "example.extraction.json")));

    public ApiFactory()
    {
        // Fresh tables for every test run.
        using var db = new AppDb(new DbContextOptionsBuilder<AppDb>().UseNpgsql(Db).Options);
        db.Database.EnsureDeleted();
    }

    protected override void ConfigureWebHost(IWebHostBuilder builder)
    {
        builder.UseEnvironment("Testing");
        builder.UseSetting("ConnectionStrings:Db", Db);
        builder.UseSetting("Admin:Key", AdminKey);
        builder.UseSetting("Processing:Enabled", "false");
        builder.UseSetting("Accounts:AttemptsPerMinute", "100000");
        builder.UseSetting("Storage:AudioDir", AudioDir);
        builder.ConfigureTestServices(s =>
        {
            s.AddSingleton<ITranscriber>(Transcriber);
            s.AddSingleton<IExtractor>(Extractor);
        });
    }

    public HttpClient Admin()
    {
        var c = CreateClient();
        c.DefaultRequestHeaders.Add("X-Admin-Key", AdminKey);
        return c;
    }

    /// <summary>The reviewer sends these checked drafts as one day's report.</summary>
    public Task<HttpResponseMessage> Send(params Guid[] notes) => Admin().PostAsJsonAsync("/admin/reports/send", new { notes });

    /// <summary>The reports on the phone, newest day first.</summary>
    public static async Task<JsonElement[]> Reports(HttpClient phone) =>
        (await phone.GetFromJsonAsync<JsonElement>("/api/reports")).EnumerateArray().ToArray();

    private static int _lastPhone = 100_000;

    /// <summary>A logged-in phone of a newly registered electrician.</summary>
    public async Task<HttpClient> Phone(string name = "Горан")
    {
        var phone = $"+38970{Interlocked.Increment(ref _lastPhone):D6}";
        var res = await CreateClient().PostAsJsonAsync("/api/account/register",
            new { fullName = name, phone, password = "test-password", occupation = "electrician" });
        res.EnsureSuccessStatusCode();
        var token = (await res.Content.ReadFromJsonAsync<JsonElement>()).GetProperty("token").GetString();
        var c = CreateClient();
        c.DefaultRequestHeaders.Authorization = new AuthenticationHeaderValue("Bearer", token);
        return c;
    }

    public async Task RunPending()
    {
        await using var scope = Services.CreateAsyncScope();
        await scope.ServiceProvider.GetRequiredService<NoteProcessor>().RunPending(CancellationToken.None);
    }

    public async Task<VoiceNote> Note(Guid id)
    {
        await using var scope = Services.CreateAsyncScope();
        return await scope.ServiceProvider.GetRequiredService<AppDb>().VoiceNotes.AsNoTracking().SingleAsync(n => n.Id == id);
    }

    protected override void Dispose(bool disposing)
    {
        base.Dispose(disposing);
        if (Directory.Exists(AudioDir)) Directory.Delete(AudioDir, recursive: true);
    }
}

/// <summary>One server and one database for all test classes, so they run one after another.</summary>
[CollectionDefinition("api")]
public sealed class ApiCollection : ICollectionFixture<ApiFactory>;

[Collection("api")]
public class ApiTests
{
    private readonly ApiFactory _f;

    public ApiTests(ApiFactory f)
    {
        _f = f;
        _f.Transcriber.Enabled = true;
        _f.Transcriber.Throw = null;
        _f.Transcriber.Meanwhile = null;
        _f.Extractor.Enabled = true;
        _f.Extractor.Throw = null;
    }

    private static MultipartFormDataContent Audio(string fileName)
    {
        var form = new MultipartFormDataContent();
        form.Add(new ByteArrayContent([0, 0, 0, 24, 102, 116, 121, 112]), "audio", fileName);
        return form;
    }

    private static async Task<Guid> Upload(HttpClient phone, string fileName)
    {
        var res = await phone.PostAsync("/api/notes", Audio(fileName));
        Assert.True(res.IsSuccessStatusCode, await res.Content.ReadAsStringAsync());
        return (await res.Content.ReadFromJsonAsync<JsonElement>()).GetProperty("id").GetGuid();
    }

    [Fact]
    public async Task Phone_calls_need_a_valid_token()
    {
        var anon = _f.CreateClient();
        Assert.Equal(HttpStatusCode.Unauthorized, (await anon.PostAsync("/api/notes", Audio("note-1.m4a"))).StatusCode);

        anon.DefaultRequestHeaders.Authorization = new AuthenticationHeaderValue("Bearer", "made-up");
        Assert.Equal(HttpStatusCode.Unauthorized, (await anon.GetAsync("/api/reports")).StatusCode);
    }

    [Fact]
    public async Task Review_calls_need_the_admin_key()
    {
        Assert.Equal(HttpStatusCode.Unauthorized, (await _f.CreateClient().GetAsync("/admin/notes")).StatusCode);
    }

    [Fact]
    public async Task Voice_note_goes_from_phone_to_checked_report_and_back()
    {
        var phone = await _f.Phone();
        var id = await Upload(phone, "note-100.m4a");
        var stored = await _f.Note(id);
        Assert.True(File.Exists(stored.AudioPath));

        await _f.RunPending();

        var note = await _f.Note(id);
        Assert.Equal(NoteStatus.ReadyForReview, note.Status);
        Assert.Null(note.AudioPath);
        Assert.False(File.Exists(stored.AudioPath), "Audio must be deleted after transcription.");

        // Nothing reaches the phone until a person approves it.
        Assert.Empty(await ApiFactory.Reports(phone));
        Assert.Equal(HttpStatusCode.NoContent, (await _f.Send(id)).StatusCode);

        var report = (await ApiFactory.Reports(phone))[0];
        Assert.Equal("2026-11-23", report.GetProperty("id").GetString());
        Assert.Equal("Петровски", report.GetProperty("jobs")[0].GetProperty("customer").GetString());
        var question = report.GetProperty("question");
        Assert.Equal("jobs[1].materials[1].qty", question.GetProperty("path").GetString());
        Assert.Contains("Марија", question.GetProperty("text").GetString());
        Assert.Equal(4, question.GetProperty("options").GetArrayLength());

        var answered = await (await phone.PostAsJsonAsync("/api/reports/2026-11-23/answer", new { value = "2" })).Content.ReadFromJsonAsync<JsonElement>();
        Assert.Equal(JsonValueKind.Null, answered.GetProperty("question").ValueKind);
        Assert.Equal(2, answered.GetProperty("jobs")[1].GetProperty("materials")[1].GetProperty("qty").GetDecimal());

        var confirmed = await (await phone.PostAsync("/api/reports/2026-11-23/confirm", null)).Content.ReadFromJsonAsync<JsonElement>();
        Assert.True(confirmed.GetProperty("confirmed").GetBoolean());
        Assert.Equal(NoteStatus.Confirmed, (await _f.Note(id)).Status);
    }

    [Fact]
    public async Task A_repeated_answer_does_not_land_on_the_next_question()
    {
        var phone = await _f.Phone();
        var id = await Upload(phone, "note-800.m4a");
        await _f.RunPending();
        const string json = """
            {"schema_version":1,"electrician":"Горан","date":"2026-12-16",
             "jobs":[{"customer":null,"location":null,"workers":[{"name":"Горан","hours":4}],"materials":[],"notes":null}],
             "missing_fields":["jobs[0].customer","jobs[0].location"]}
            """;
        (await _f.Admin().PutAsJsonAsync($"/admin/notes/{id}/extraction", new { text = json })).EnsureSuccessStatusCode();
        await _f.Send(id);

        var answer = new { path = "jobs[0].customer", value = "Петревски" };
        var first = await (await phone.PostAsJsonAsync("/api/reports/2026-12-16/answer", answer)).Content.ReadFromJsonAsync<JsonElement>();
        Assert.Equal("Петревски", first.GetProperty("jobs")[0].GetProperty("customer").GetString());
        Assert.Equal("jobs[0].location", first.GetProperty("question").GetProperty("path").GetString());

        Assert.Equal(HttpStatusCode.Conflict, (await phone.PostAsJsonAsync("/api/reports/2026-12-16/answer", answer)).StatusCode);
        var latest = (await ApiFactory.Reports(phone))[0];
        Assert.Equal(JsonValueKind.Null, latest.GetProperty("jobs")[0].GetProperty("location").ValueKind);
    }

    [Fact]
    public async Task Upload_retry_with_the_same_file_does_not_make_a_second_note()
    {
        var phone = await _f.Phone();
        Assert.Equal(await Upload(phone, "note-200.m4a"), await Upload(phone, "note-200.m4a"));
    }

    [Fact]
    public async Task An_electrician_cannot_touch_someone_elses_report()
    {
        var goran = await _f.Phone("Горан");
        var other = await _f.Phone("Драган");
        var id = await Upload(goran, "note-300.m4a");
        await _f.RunPending();
        await _f.Send(id);

        Assert.Empty(await ApiFactory.Reports(other));
        Assert.Equal(HttpStatusCode.NotFound, (await other.PostAsync("/api/reports/2026-11-23/confirm", null)).StatusCode);
    }

    [Fact]
    public async Task Without_whisper_and_claude_a_person_does_both_steps()
    {
        _f.Transcriber.Enabled = false;
        _f.Extractor.Enabled = false;
        var admin = _f.Admin();
        var id = await Upload(await _f.Phone(), "note-400.m4a");

        await _f.RunPending();
        Assert.Equal(NoteStatus.Received, (await _f.Note(id)).Status);
        Assert.Equal(HttpStatusCode.Conflict, (await _f.Send(id)).StatusCode);

        // Listening needs the audio; saving the transcript removes it.
        Assert.Equal(HttpStatusCode.OK, (await admin.GetAsync($"/admin/notes/{id}/audio")).StatusCode);
        await admin.PutAsJsonAsync($"/admin/notes/{id}/transcript", new { text = "Денеска кај Петровски..." });
        Assert.Equal(HttpStatusCode.NotFound, (await admin.GetAsync($"/admin/notes/{id}/audio")).StatusCode);
        Assert.Equal(HttpStatusCode.Conflict, (await admin.PostAsync($"/admin/notes/{id}/extract", null)).StatusCode);

        var bad = await admin.PutAsJsonAsync($"/admin/notes/{id}/extraction", new { text = "{\"schema_version\": 1}" });
        Assert.Equal(HttpStatusCode.Conflict, bad.StatusCode);

        var json = JsonSerializer.Serialize(ApiFactory.Example(), ExtractionJson.Options);
        Assert.Equal(HttpStatusCode.NoContent, (await admin.PutAsJsonAsync($"/admin/notes/{id}/extraction", new { text = json })).StatusCode);

        var detail = await admin.GetFromJsonAsync<JsonElement>($"/admin/notes/{id}");
        Assert.Equal("ReadyForReview", detail.GetProperty("status").GetString());
        Assert.Contains("Петровски", detail.GetProperty("day").GetProperty("reportText").GetString());
    }

    [Fact]
    public async Task A_failing_step_is_recorded_and_stops_after_three_tries()
    {
        _f.Extractor.Throw = new InvalidOperationException("Claude is down");
        var id = await Upload(await _f.Phone(), "note-500.m4a");

        for (var i = 0; i < 5; i++) await _f.RunPending();

        var note = await _f.Note(id);
        Assert.Equal(NoteStatus.Transcribed, note.Status);
        Assert.Equal(VoiceNote.MaxAttempts, note.Attempts);
        Assert.Equal("Claude is down", note.Error);
    }

    [Fact]
    public async Task No_speech_keeps_the_audio_for_a_person_and_can_be_discarded()
    {
        _f.Transcriber.Throw = new NoSpeechException("No speech heard.");
        var id = await Upload(await _f.Phone(), "note-600.m4a");

        await _f.RunPending();

        var note = await _f.Note(id);
        Assert.Equal(NoteStatus.Received, note.Status);
        Assert.Equal(VoiceNote.MaxAttempts, note.Attempts); // trying again would give the same answer
        Assert.Equal("No speech heard.", note.Error);
        Assert.Null(note.Transcript);
        Assert.True(File.Exists(note.AudioPath));

        Assert.Equal(HttpStatusCode.NoContent, (await _f.Admin().DeleteAsync($"/admin/notes/{id}")).StatusCode);
        Assert.False(File.Exists(note.AudioPath));
        Assert.Equal(HttpStatusCode.NotFound, (await _f.Admin().GetAsync($"/admin/notes/{id}")).StatusCode);
    }

    [Theory]
    [InlineData(false)]
    [InlineData(true)] // and Whisper fails on it
    public async Task A_note_can_be_discarded_while_it_is_being_transcribed(bool whisperFails)
    {
        await _f.RunPending(); // nothing left over from other tests
        var id = await Upload(await _f.Phone(), "note-900.m4a");
        var path = (await _f.Note(id)).AudioPath;
        if (whisperFails) _f.Transcriber.Throw = new InvalidOperationException("Whisper is down.");
        HttpStatusCode? discarded = null;
        _f.Transcriber.Meanwhile = async () => discarded = (await _f.Admin().DeleteAsync($"/admin/notes/{id}")).StatusCode;

        await _f.RunPending();

        Assert.Equal(HttpStatusCode.NoContent, discarded);
        Assert.Equal(HttpStatusCode.NotFound, (await _f.Admin().GetAsync($"/admin/notes/{id}")).StatusCode);
        Assert.False(File.Exists(path));
    }

    [Fact]
    public async Task A_transcript_typed_by_hand_is_not_overwritten_by_whisper()
    {
        await _f.RunPending();
        _f.Extractor.Enabled = false;
        var id = await Upload(await _f.Phone(), "note-910.m4a");
        _f.Transcriber.Meanwhile = () => _f.Admin().PutAsJsonAsync($"/admin/notes/{id}/transcript", new { text = "Напишано рачно." });

        await _f.RunPending();

        Assert.Equal("Напишано рачно.", (await _f.Note(id)).Transcript);
    }

    [Fact]
    public async Task A_report_already_on_the_phone_cannot_be_discarded()
    {
        var id = await Upload(await _f.Phone(), "note-700.m4a");
        await _f.RunPending();
        await _f.Send(id);

        Assert.Equal(HttpStatusCode.Conflict, (await _f.Admin().DeleteAsync($"/admin/notes/{id}")).StatusCode);
    }

    private const string Hint = "Електричар, извештај. Кабел ППЈ 3x2,5, штекер, прекинувач, разводна кутија, автоматски осигурувач, табла, метри, парчиња.";

    [Theory]
    // What Whisper really returned for a 1.3 second recording on 16 Dec 2026.
    [InlineData("Кабел ППЈ 3x2,5, штекер, прекинувач, разводна кутија, автоматски осигурувач, табла, метри, парчиња.", true)]
    [InlineData("Кабел ППЈ", true)]
    [InlineData("", true)]
    [InlineData(" ... ", true)]
    [InlineData("Денеска бев кај Петровски. штекер, прекинувач, разводна кутија, автоматски осигурувач, табла", true)]
    [InlineData("Кај Марија ставив штекер, прекинувач и разводна кутија, 3 часа.", false)]
    [InlineData(FakeTranscriber.Normal, false)]
    public void Empty_or_hint_repeating_transcripts_are_not_speech(string text, bool noSpeech)
    {
        Assert.Equal(noSpeech, WhisperHttpTranscriber.IsNotSpeech(text, Hint));
    }

    [Fact]
    public void Output_schema_drops_validation_only_keywords()
    {
        var text = JsonSerializer.Serialize(ClaudeExtractor.OutputSchema(File.ReadAllText(
            Path.Combine(AppContext.BaseDirectory, "extraction.schema.json"))));
        foreach (var keyword in new[] { "\"pattern\"", "\"format\"", "\"minimum\"", "\"$schema\"", "\"const\"" })
            Assert.DoesNotContain(keyword, text);
        Assert.Contains("\"missing_fields\"", text);
        Assert.Contains("\"$defs\"", text);
    }
}
