using System.Text.Json;
using Microsoft.EntityFrameworkCore;
using Rapportino.Api.Data;
using Rapportino.Api.Processing;
using Rapportino.Pipeline;

namespace Rapportino.Api;

// ---- What the phone receives (camelCase JSON) ----

public sealed record PhoneQuestion(string Path, string Text, IReadOnlyList<int> Options);

/// <summary>ClientId is null for recordings from before the client list.</summary>
public sealed record PhoneJob(
    Guid? ClientId, string? Customer, string? Location,
    IReadOnlyList<Worker> Workers, IReadOnlyList<Material> Materials, string? Notes);

/// <summary>Id is the day itself, "2026-12-16": there is one report per day.</summary>
public sealed record PhoneReport(
    string Id, DateOnly Date, string ReadyAt, bool Confirmed,
    IReadOnlyList<PhoneJob> Jobs, PhoneQuestion? Question, string ReportText);

/// <summary>Path is the question the phone was showing, so a repeated answer never lands on the next question.</summary>
public sealed record AnswerRequest(string Value, string? Path = null);

/// <summary>Jobs is how many the phone was showing, so nobody confirms a job that arrived a moment ago.</summary>
public sealed record ConfirmRequest(int? Jobs = null);

// ---- What the review page receives ----

public sealed record DayNote(Guid Id, string? Client, NoteStatus Status);

public sealed record ReviewDay(DateOnly Date, IReadOnlyList<DayNote> Notes, string? ReportText);

public sealed record SendRequest(IReadOnlyList<Guid> Notes);

/// <summary>All of a day's recordings make one report: checked, sent, answered and confirmed as one.</summary>
public static class Days
{
    /// <summary>More than a week of unconfirmed reports would only bury the new ones.</summary>
    private const int MaxOnPhone = 7;

    public static void MapReports(this WebApplication app)
    {
        var api = app.MapGroup("/api/reports").RequireElectrician();

        // Every day he hasn't confirmed, newest first. The newest day stays after "Correct" too.
        api.MapGet("", async (HttpContext http, AppDb db, ReportRenderer renderer, CancellationToken ct) =>
        {
            var me = http.CurrentElectrician();
            var sent = Sent(db.VoiceNotes.AsNoTracking(), me);
            var newest = await sent.MaxAsync(n => n.Day, ct);
            var days = await sent.Where(n => n.Status == NoteStatus.Approved || n.Day == newest)
                .Select(n => n.Day).Distinct().OrderByDescending(d => d).Take(MaxOnPhone).ToListAsync(ct);
            var notes = await sent.Where(n => days.Contains(n.Day)).ToListAsync(ct);
            return notes.GroupBy(n => n.Day!.Value).OrderByDescending(d => d.Key).Select(d => ForPhone(me, d.Key, InOrder(d), renderer));
        });

        api.MapPost("/{day}/answer", async (DateOnly day, AnswerRequest body, HttpContext http, AppDb db, ReportRenderer renderer, CancellationToken ct) =>
        {
            var me = http.CurrentElectrician();
            var notes = InOrder(await Sent(db.VoiceNotes, me).Where(n => n.Day == day).ToListAsync(ct));
            if (notes.Count == 0) return Results.NotFound();
            var parts = notes.Select(Parse).ToList();
            if (ExtractionAnswer.CurrentPath(DayReport.Combine(me.Name, day, parts)) is not { } path) return Results.Conflict("There is no open question.");
            if (body.Path is { } asked && asked != path) return Results.Conflict("That question was already answered.");
            try
            {
                var (part, own) = DayReport.Locate(parts, path);
                notes[part].ExtractionJson = JsonSerializer.Serialize(ExtractionAnswer.Apply(parts[part], own, body.Value), ExtractionJson.Options);
            }
            catch (Exception ex) when (ex is ArgumentException or FormatException)
            {
                return Results.BadRequest(ex.Message);
            }
            await db.SaveChangesAsync(ct);
            return Results.Ok(ForPhone(me, day, notes, renderer));
        });

        api.MapPost("/{day}/confirm", async (DateOnly day, ConfirmRequest? body, HttpContext http, AppDb db, ReportRenderer renderer, CancellationToken ct) =>
        {
            var me = http.CurrentElectrician();
            var notes = InOrder(await Sent(db.VoiceNotes, me).Where(n => n.Day == day).ToListAsync(ct));
            if (notes.Count == 0) return Results.NotFound();
            if (body?.Jobs is { } seen && seen != notes.Sum(n => Parse(n).Jobs.Count)) return Results.Conflict("The report has changed. Look at it again.");
            foreach (var note in notes)
            {
                note.Status = NoteStatus.Confirmed;
                note.ConfirmedAt ??= DateTimeOffset.UtcNow;
            }
            await db.SaveChangesAsync(ct);
            return Results.Ok(ForPhone(me, day, notes, renderer));
        });
    }

    public static void MapSendDay(this RouteGroupBuilder admin) =>
        // The reviewer names the drafts that were on screen, so one that got ready a moment ago is never sent unseen.
        admin.MapPost("/reports/send", async (SendRequest body, AppDb db, CancellationToken ct) =>
        {
            var ids = body.Notes.Distinct().ToList();
            var notes = await db.VoiceNotes.Where(n => ids.Contains(n.Id)).ToListAsync(ct);
            if (ids.Count == 0 || notes.Count != ids.Count) return Results.NotFound();
            if (notes.Any(n => n.Status != NoteStatus.ReadyForReview)) return Results.Problem("Only checked drafts can be sent.", statusCode: 409);
            if (notes.Select(n => (n.ElectricianId, n.Day)).Distinct().Count() > 1) return Results.Problem("These are not from the same day.", statusCode: 409);

            var now = DateTimeOffset.UtcNow;
            foreach (var note in notes)
            {
                note.Status = NoteStatus.Approved;
                note.ApprovedAt = now;
            }
            try
            {
                await AudioStore.SaveAndDelete(db, notes, ct);
            }
            catch (DbUpdateConcurrencyException)
            {
                return Results.Problem("One of these was just changed. Open it again and retry.", statusCode: 409);
            }
            return Results.NoContent();
        });

    /// <summary>The whole day a recording belongs to, as the reviewer needs it: every recording, and the report so far.</summary>
    public static async Task<ReviewDay> ForReview(AppDb db, VoiceNote note, ReportRenderer renderer, CancellationToken ct)
    {
        var day = DayOf(note);
        // A recording without a draft has no day yet; it counts for the day it was recorded (checked below in local time).
        var from = new DateTimeOffset(day.AddDays(-1), TimeOnly.MinValue, TimeSpan.Zero);
        var to = from.AddDays(3);
        var notes = (await db.VoiceNotes.AsNoTracking().Include(n => n.Client)
                .Where(n => n.ElectricianId == note.ElectricianId && (n.Day == day || n.Day == null && n.ReceivedAt >= from && n.ReceivedAt < to))
                .ToListAsync(ct))
            .Where(n => DayOf(n) == day);
        var ordered = InOrder(notes);

        string? text = null;
        try
        {
            var parts = ordered.Where(n => n.ExtractionJson is not null).Select(Parse).ToList();
            if (parts.Count > 0) text = renderer.Render(DayReport.Combine(note.Electrician!.Name, day, parts));
        }
        catch (JsonException ex)
        {
            text = $"(cannot render: {ex.Message})";
        }
        return new ReviewDay(day, ordered.Select(n => new DayNote(n.Id, n.Client?.Name, n.Status)).ToList(), text);
    }

    public static DateOnly RecordedOn(VoiceNote note) => DateOnly.FromDateTime(Skopje.Local(note.ReceivedAt).DateTime);

    private static DateOnly DayOf(VoiceNote note) => note.Day ?? RecordedOn(note);

    private static IQueryable<VoiceNote> Sent(IQueryable<VoiceNote> notes, Electrician me) =>
        notes.Where(n => n.ElectricianId == me.Id && n.Day != null && (n.Status == NoteStatus.Approved || n.Status == NoteStatus.Confirmed));

    /// <summary>
    /// In the order they were sent, then recorded. Something sent later always goes to the end,
    /// so the jobs already on the phone keep their numbers.
    /// </summary>
    private static List<VoiceNote> InOrder(IEnumerable<VoiceNote> notes) =>
        notes.OrderBy(n => n.ApprovedAt ?? DateTimeOffset.MaxValue).ThenBy(n => n.ReceivedAt).ThenBy(n => n.Id).ToList();

    private static Extraction Parse(VoiceNote note) => ExtractionJson.Parse(note.ExtractionJson!);

    private static PhoneReport ForPhone(Electrician me, DateOnly day, List<VoiceNote> notes, ReportRenderer renderer)
    {
        var parts = notes.Select(Parse).ToList();
        var e = DayReport.Combine(me.Name, day, parts);
        var path = ExtractionAnswer.CurrentPath(e);
        return new PhoneReport(
            day.ToString("yyyy-MM-dd", System.Globalization.CultureInfo.InvariantCulture), day,
            Skopje.Local(notes.Max(n => n.ApprovedAt) ?? notes.Max(n => n.ReceivedAt)).ToString("HH:mm"),
            notes.All(n => n.Status == NoteStatus.Confirmed),
            notes.Zip(parts).SelectMany(x => x.Second.Jobs.Select(j => new PhoneJob(x.First.ClientId, j.Customer, j.Location, j.Workers, j.Materials, j.Notes))).ToList(),
            path is null ? null : new PhoneQuestion(path, FollowUpQuestion.ForPath(e, path)!, ExtractionAnswer.Options(e, path)),
            renderer.Render(e));
    }
}
