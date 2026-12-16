using System.Text.Json;
using Microsoft.EntityFrameworkCore;
using Rapportino.Api.Data;
using Rapportino.Api.Processing;
using Rapportino.Pipeline;

namespace Rapportino.Api;

// ---- What the review page receives ----

public sealed record NoteClient(string Name, string? Address, string? Phone);

public sealed record NoteSummary(Guid Id, string Electrician, string? Client, DateTimeOffset ReceivedAt, NoteStatus Status, bool HasAudio, string? Error);

public sealed record NoteDetail(
    Guid Id, string Electrician, NoteClient? Client, DateTimeOffset ReceivedAt, NoteStatus Status, bool HasAudio, string? Error,
    string? Transcript, string? ExtractionJson, ReviewDay Day,
    bool TranscriberEnabled, bool ExtractorEnabled);

public sealed record TextRequest(string Text);

public static class Endpoints
{
    private const long MaxAudioBytes = 25 * 1024 * 1024;

    public static void MapPhone(this WebApplication app)
    {
        var api = app.MapGroup("/api").RequireElectrician();

        // Safe to retry: the same phone file name returns the note already stored.
        api.MapPost("/notes", async (HttpRequest req, AppDb db, AudioStore store, CancellationToken ct) =>
        {
            var me = req.HttpContext.CurrentElectrician();
            if (!req.HasFormContentType) return Results.BadRequest("Send the audio as multipart/form-data, field 'audio'.");
            var form = await req.ReadFormAsync(ct);
            if (form.Files["audio"] is not { Length: > 0 } audio) return Results.BadRequest("Field 'audio' is missing or empty.");
            if (audio.Length > MaxAudioBytes) return Results.BadRequest("The recording is too long.");

            var clientRef = Path.GetFileName(audio.FileName);
            var existing = await db.VoiceNotes.FirstOrDefaultAsync(n => n.ElectricianId == me.Id && n.ClientRef == clientRef, ct);
            if (existing is not null) return Results.Ok(new { existing.Id, existing.Status });

            // Checked before the audio is stored. The phone sends its clients first, then the recordings.
            Guid? clientId = null;
            if (form["clientId"].ToString() is { Length: > 0 } sent)
            {
                if (!Guid.TryParse(sent, out var chosen) || !await db.Clients.AnyAsync(c => c.Id == chosen && c.ElectricianId == me.Id, ct))
                    return Results.Conflict(new { error = "client_unknown" });
                clientId = chosen;
            }

            var note = new VoiceNote { ElectricianId = me.Id, ClientId = clientId, ClientRef = clientRef };
            await using (var stream = audio.OpenReadStream()) note.AudioPath = await store.Save(note.Id, stream, ct);
            db.VoiceNotes.Add(note);
            await db.SaveChangesAsync(ct);
            return Results.Accepted($"/api/notes/{note.Id}", new { note.Id, note.Status });
        }).DisableAntiforgery();
    }

    public static void MapReview(this WebApplication app)
    {
        var admin = app.MapGroup("/admin").RequireAdmin();

        admin.MapGet("/notes", async (AppDb db, CancellationToken ct) =>
            await db.VoiceNotes.AsNoTracking()
                .OrderByDescending(n => n.ReceivedAt).Take(100)
                .Select(n => new NoteSummary(n.Id, n.Electrician!.Name, n.Client!.Name, n.ReceivedAt, n.Status, n.AudioPath != null, n.Error))
                .ToListAsync(ct));

        admin.MapGet("/notes/{id:guid}", async (Guid id, AppDb db, ReportRenderer renderer, ITranscriber t, IExtractor x, CancellationToken ct) =>
        {
            var n = await db.VoiceNotes.AsNoTracking().Include(v => v.Electrician).Include(v => v.Client).FirstOrDefaultAsync(v => v.Id == id, ct);
            if (n is null) return Results.NotFound();
            return Results.Ok(new NoteDetail(n.Id, n.Electrician!.Name, n.Client is { } c ? new NoteClient(c.Name, c.Address, c.Phone) : null, n.ReceivedAt, n.Status, n.AudioPath != null, n.Error,
                n.Transcript, n.ExtractionJson is null ? null : Pretty(n.ExtractionJson), await Days.ForReview(db, n, renderer, ct), t.Enabled, x.Enabled));
        });

        admin.MapGet("/notes/{id:guid}/audio", async (Guid id, AppDb db, CancellationToken ct) =>
        {
            var n = await db.VoiceNotes.AsNoTracking().FirstOrDefaultAsync(v => v.Id == id, ct);
            return n?.AudioPath is { } path && File.Exists(path) ? Results.File(path, "audio/mp4") : Results.NotFound();
        });

        admin.MapPut("/notes/{id:guid}/transcript", (Guid id, TextRequest body, AppDb db, NoteProcessor p, CancellationToken ct) =>
            OnNote(db, id, ct, n => p.SaveTranscript(n, body.Text, ct)));

        admin.MapPost("/notes/{id:guid}/extract", (Guid id, AppDb db, NoteProcessor p, IExtractor x, CancellationToken ct) =>
            x.Enabled
                ? OnNote(db, id, ct, n => p.Extract(n, ct))
                : Task.FromResult(Results.Problem("Claude is not set up: set ANTHROPIC_API_KEY or fill in the JSON by hand.", statusCode: 409)));

        admin.MapPut("/notes/{id:guid}/extraction", (Guid id, TextRequest body, AppDb db, NoteProcessor p, CancellationToken ct) =>
            OnNote(db, id, ct, n => p.SaveExtraction(n, ExtractionJson.Parse(body.Text), ct)));

        admin.MapSendDay();

        admin.MapPost("/notes/{id:guid}/retry", (Guid id, AppDb db, CancellationToken ct) =>
            OnNote(db, id, ct, async n =>
            {
                n.Attempts = 0;
                n.Error = null;
                await db.SaveChangesAsync(ct);
            }));

        // For accidental recordings: removes the note and its audio for good.
        admin.MapDelete("/notes/{id:guid}", (Guid id, AppDb db, CancellationToken ct) =>
            OnNote(db, id, ct, async n =>
            {
                if (n.Status >= NoteStatus.Approved) throw new InvalidOperationException("This report was already sent to the phone.");
                db.VoiceNotes.Remove(n);
                await AudioStore.SaveAndDelete(db, n, ct);
            }));

        admin.MapGet("/electricians", async (AppDb db, CancellationToken ct) =>
            await db.Electricians.AsNoTracking().OrderByDescending(e => e.CreatedAt)
                .Select(e => new { e.Id, e.Name, e.Phone, e.Email, e.Occupation, e.CreatedAt, Notes = db.VoiceNotes.Count(n => n.ElectricianId == e.Id) })
                .ToListAsync(ct));

        // Forgotten password: a person checks who is asking, then passes on the new password. It is shown once.
        admin.MapPost("/electricians/{id:guid}/reset-password", async (Guid id, AppDb db, Accounts accounts, CancellationToken ct) =>
            await accounts.ResetPassword(id, db, ct) is { } password ? Results.Ok(new { password }) : Results.NotFound());
    }

    private static async Task<IResult> OnNote(AppDb db, Guid id, CancellationToken ct, Func<VoiceNote, Task> action)
    {
        var note = await db.VoiceNotes.Include(n => n.Electrician).FirstOrDefaultAsync(n => n.Id == id, ct);
        if (note is null) return Results.NotFound();
        try
        {
            await action(note);
            return Results.NoContent();
        }
        catch (DbUpdateConcurrencyException)
        {
            return Results.Problem("This note was just changed by another step. Open it again and retry.", statusCode: 409);
        }
        catch (Exception ex) when (ex is InvalidOperationException or JsonException or ArgumentException)
        {
            return Results.Problem(ex.Message, statusCode: 409);
        }
    }

    private static readonly JsonSerializerOptions Readable = new(ExtractionJson.Options)
    {
        Encoder = System.Text.Encodings.Web.JavaScriptEncoder.UnsafeRelaxedJsonEscaping,
    };

    /// <summary>Postgres jsonb reorders keys; show the reviewer the schema's order and real Cyrillic.</summary>
    private static string Pretty(string json)
    {
        try { return JsonSerializer.Serialize(ExtractionJson.Parse(json), Readable); }
        catch (JsonException) { return json; }
    }
}
