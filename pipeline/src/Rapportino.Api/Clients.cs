using System.Globalization;
using Microsoft.EntityFrameworkCore;
using Rapportino.Api.Data;
using Rapportino.Pipeline;

namespace Rapportino.Api;

public sealed record ClientRequest(string? Name, string? Address = null, string? Phone = null);

public sealed record ClientDay(DateOnly Date, IReadOnlyList<string> Workers, decimal Hours);

/// <summary>One client of the logged-in electrician, with the totals from his confirmed reports.</summary>
public sealed record PhoneClient(
    Guid Id, string Name, string? Address, string? Phone, DateTimeOffset LastUsedAt,
    IReadOnlyList<ClientDay> Days, IReadOnlyList<Material> Materials);

/// <summary>
/// Each electrician's own clients. He types a client once and picks it before every recording,
/// so the recording and everything in its report belong to that client.
/// </summary>
public static class Clients
{
    private const int MaxText = 200;

    public static void MapClients(this WebApplication app)
    {
        var api = app.MapGroup("/api/clients").RequireElectrician();

        api.MapGet("", async (HttpContext http, AppDb db, CancellationToken ct) =>
        {
            var me = http.CurrentElectrician();
            var clients = await db.Clients.AsNoTracking().Where(c => c.ElectricianId == me.Id).ToListAsync(ct);
            var notes = (await db.VoiceNotes.AsNoTracking().Where(n => n.ElectricianId == me.Id && n.ClientId != null)
                    .Select(n => new { n.ClientId, n.ReceivedAt, Json = n.Status == NoteStatus.Confirmed ? n.ExtractionJson : null })
                    .ToListAsync(ct))
                .ToLookup(n => n.ClientId);

            return clients.Select(c =>
                {
                    var reports = notes[c.Id].Where(n => n.Json is not null)
                        .Select(n => (ExtractionJson.Parse(n.Json!), DateOnly.FromDateTime(Processing.Skopje.Local(n.ReceivedAt).DateTime)))
                        .ToList();
                    var lastUsed = notes[c.Id].Select(n => n.ReceivedAt).Append(c.CreatedAt).Max();
                    return new PhoneClient(c.Id, c.Name, c.Address, c.Phone, lastUsed, Days(reports), Materials(reports));
                })
                .OrderByDescending(c => c.LastUsedAt);
        });

        // The phone makes the id, so a client can be added without signal and sent again safely.
        api.MapPut("/{id:guid}", async (Guid id, ClientRequest body, HttpContext http, AppDb db, CancellationToken ct) =>
        {
            var me = http.CurrentElectrician();
            if (Clean(body.Name) is not { Length: <= MaxText } name) return Results.BadRequest(new { error = "client_name_invalid" });
            if (Clean(body.Address)?.Length > MaxText) return Results.BadRequest(new { error = "client_address_invalid" });
            if (Clean(body.Phone)?.Length > MaxText) return Results.BadRequest(new { error = "client_phone_invalid" });

            var client = await db.Clients.FirstOrDefaultAsync(c => c.Id == id, ct);
            if (client is null) db.Clients.Add(client = new Client { Id = id, ElectricianId = me.Id, Name = name });
            else if (client.ElectricianId != me.Id) return Results.NotFound();

            client.Name = name;
            client.Address = Clean(body.Address);
            client.Phone = Clean(body.Phone);
            await db.SaveChangesAsync(ct);
            return Results.NoContent();
        });
    }

    private static string? Clean(string? text) => string.IsNullOrWhiteSpace(text) ? null : text.Trim();

    /// <summary>
    /// The electrician chose the client himself, so that beats whatever was heard: the client's name goes on the job,
    /// and neither the customer nor the place is asked about. A place he did mention is kept.
    /// </summary>
    public static Extraction Apply(Client client, Extraction e) => e with
    {
        Jobs = e.Jobs.Select(j => j with { Customer = client.Name, Location = Clean(j.Location) ?? client.Address }).ToList(),
        MissingFields = e.MissingFields
            .Where(f => !f.EndsWith("].customer", StringComparison.Ordinal) && !f.EndsWith("].location", StringComparison.Ordinal))
            .ToList(),
    };

    /// <summary>Newest first. Several recordings for one day count as one day.</summary>
    private static List<ClientDay> Days(IEnumerable<(Extraction Report, DateOnly Received)> reports) => reports
        .GroupBy(r => r.Report.Date ?? r.Received, r => r.Report)
        .OrderByDescending(d => d.Key)
        .Select(d =>
        {
            var workers = d.SelectMany(r => r.Jobs).SelectMany(j => j.Workers).ToList();
            return new ClientDay(d.Key, workers.Select(w => w.Name).OfType<string>().Distinct().ToList(), workers.Sum(w => w.Hours ?? 0));
        })
        .ToList();

    /// <summary>Same item and unit add up, in the order they were first used. Unknown only if no amount was ever known.</summary>
    private static List<Material> Materials(IEnumerable<(Extraction Report, DateOnly Received)> reports) => reports
        .OrderBy(r => r.Report.Date ?? r.Received)
        .SelectMany(r => r.Report.Jobs).SelectMany(j => j.Materials)
        .Where(m => Clean(m.Item) is not null)
        .GroupBy(m => (m.Item!.Trim().ToLower(CultureInfo.InvariantCulture), m.Unit))
        .Select(g => new Material(g.First().Item!.Trim(), g.Any(m => m.Qty is not null) ? g.Sum(m => m.Qty ?? 0) : null, g.Key.Unit))
        .ToList();
}
