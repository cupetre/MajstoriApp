using Microsoft.EntityFrameworkCore;
using Rapportino.Api.Data;
using Rapportino.Pipeline;

namespace Rapportino.Api.Processing;

/// <summary>Where voice notes live until they are transcribed. Nothing here is kept after that.</summary>
public sealed class AudioStore(IConfiguration config, IHostEnvironment env)
{
    public string Dir { get; } = Path.GetFullPath(config["Storage:AudioDir"] ?? "data/audio", env.ContentRootPath);

    public async Task<string> Save(Guid id, Stream audio, CancellationToken ct)
    {
        Directory.CreateDirectory(Dir);
        var path = Path.Combine(Dir, $"{id}.m4a");
        await using var file = File.Create(path);
        await audio.CopyToAsync(file, ct);
        return path;
    }

    /// <summary>Reading must not stop someone from discarding the recording meanwhile.</summary>
    public static FileStream OpenRead(string path) =>
        new(path, FileMode.Open, FileAccess.Read, FileShare.Read | FileShare.Delete, 64 * 1024, useAsync: true);

    /// <summary>
    /// Saves the change to the note first and deletes the file after, so a save that is refused
    /// (someone else changed the note) never leaves a note without its recording.
    /// </summary>
    public static async Task SaveAndDelete(AppDb db, IReadOnlyList<VoiceNote> notes, CancellationToken ct)
    {
        var paths = notes.Select(n => n.AudioPath).OfType<string>().ToList();
        foreach (var note in notes) note.AudioPath = null;
        await db.SaveChangesAsync(ct);
        foreach (var path in paths.Where(File.Exists)) File.Delete(path);
    }

    public static Task SaveAndDelete(AppDb db, VoiceNote note, CancellationToken ct) => SaveAndDelete(db, [note], ct);
}

public static class Skopje
{
    private static readonly TimeZoneInfo Zone = Find();

    private static TimeZoneInfo Find()
    {
        try { return TimeZoneInfo.FindSystemTimeZoneById("Europe/Skopje"); }
        catch (TimeZoneNotFoundException) { return TimeZoneInfo.FindSystemTimeZoneById("Central European Standard Time"); }
    }

    public static DateTimeOffset Local(DateTimeOffset t) => TimeZoneInfo.ConvertTime(t, Zone);
}

/// <summary>The steps a voice note goes through. Used by the background worker and by the review page.</summary>
public sealed class NoteProcessor(AppDb db, ITranscriber transcriber, IExtractor extractor, ILogger<NoteProcessor> log)
{
    /// <summary>Saves the transcript and deletes the audio (CLAUDE.md privacy rule).</summary>
    public async Task SaveTranscript(VoiceNote note, string transcript, CancellationToken ct)
    {
        if (note.Status >= NoteStatus.Approved) throw new InvalidOperationException("This report was already sent to the phone.");
        note.Transcript = transcript.Trim();
        if (note.Status < NoteStatus.Transcribed) note.Status = NoteStatus.Transcribed;
        note.Error = null;
        note.Attempts = 0;
        await AudioStore.SaveAndDelete(db, note, ct);
    }

    public async Task Extract(VoiceNote note, CancellationToken ct)
    {
        if (note.Transcript is null) throw new InvalidOperationException("There is no transcript yet.");
        if (note.Status >= NoteStatus.Approved) throw new InvalidOperationException("This report was already sent to the phone.");
        var electrician = note.Electrician ?? await db.Electricians.FindAsync([note.ElectricianId], ct);
        var day = DateOnly.FromDateTime(Skopje.Local(note.ReceivedAt).DateTime);
        var extraction = await extractor.Extract(note.Transcript, electrician!.Name, (await ClientOf(note, ct))?.Name, day, ct);
        await SaveExtraction(note, extraction, ct);
    }

    public async Task SaveExtraction(VoiceNote note, Extraction extraction, CancellationToken ct)
    {
        if (note.Status >= NoteStatus.Approved) throw new InvalidOperationException("This report was already sent to the phone.");
        if (await ClientOf(note, ct) is { } client) extraction = Clients.Apply(client, extraction);
        // The account says who he is and the recording says which day, so neither is worth his one question.
        extraction = extraction with
        {
            Electrician = extraction.Electrician ?? note.Electrician?.Name,
            Date = extraction.Date ?? Days.RecordedOn(note),
            MissingFields = extraction.MissingFields.Where(f => f is not ("electrician" or "date")).ToList(),
        };
        note.Day = extraction.Date;
        note.ExtractionJson = System.Text.Json.JsonSerializer.Serialize(extraction, ExtractionJson.Options);
        note.Status = NoteStatus.ReadyForReview;
        note.Error = null;
        note.Attempts = 0;
        await db.SaveChangesAsync(ct);
    }

    private async Task<Client?> ClientOf(VoiceNote note, CancellationToken ct) =>
        note.Client ?? (note.ClientId is { } id ? await db.Clients.FindAsync([id], ct) : null);

    /// <summary>One pass over notes the automatic steps can move forward. Returns how many moved.</summary>
    public async Task<int> RunPending(CancellationToken ct)
    {
        var moved = 0;
        var notes = await db.VoiceNotes.Include(n => n.Electrician)
            .Where(n => n.Attempts < VoiceNote.MaxAttempts &&
                        (n.Status == NoteStatus.Received && transcriber.Enabled ||
                         n.Status == NoteStatus.Transcribed && extractor.Enabled))
            .OrderBy(n => n.ReceivedAt)
            .Take(10)
            .ToListAsync(ct);

        foreach (var note in notes)
        {
            try
            {
                if (note.Status == NoteStatus.Received)
                    await SaveTranscript(note, await transcriber.Transcribe(note.AudioPath!, ct), ct);
                if (note.Status == NoteStatus.Transcribed && extractor.Enabled)
                    await Extract(note, ct);
                moved++;
            }
            catch (DbUpdateConcurrencyException)
            {
                // A person discarded or changed the note meanwhile: theirs counts, not ours.
                log.LogInformation("Voice note {Id} was changed while it was being processed", note.Id);
                db.Entry(note).State = EntityState.Detached;
            }
            catch (Exception ex) when (ex is not OperationCanceledException)
            {
                log.LogWarning(ex, "Voice note {Id} failed at {Status}", note.Id, note.Status);
                note.Attempts = ex is NoSpeechException ? VoiceNote.MaxAttempts : note.Attempts + 1;
                note.Error = ex.Message;
                try
                {
                    await db.SaveChangesAsync(ct);
                }
                catch (DbUpdateConcurrencyException)
                {
                    db.Entry(note).State = EntityState.Detached;
                }
            }
        }
        return moved;
    }
}

public sealed class NoteWorker(IServiceScopeFactory scopes, IConfiguration config, ILogger<NoteWorker> log) : BackgroundService
{
    protected override async Task ExecuteAsync(CancellationToken ct)
    {
        var every = TimeSpan.FromSeconds(config.GetValue("Processing:PollSeconds", 10));
        while (!ct.IsCancellationRequested)
        {
            try
            {
                await using var scope = scopes.CreateAsyncScope();
                await scope.ServiceProvider.GetRequiredService<NoteProcessor>().RunPending(ct);
            }
            catch (Exception ex) when (ex is not OperationCanceledException)
            {
                log.LogError(ex, "Processing pass failed");
            }
            await Task.Delay(every, ct);
        }
    }
}
