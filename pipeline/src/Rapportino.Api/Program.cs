using System.Text.Json;
using System.Text.Json.Serialization;
using System.Threading.RateLimiting;
using Microsoft.EntityFrameworkCore;
using Rapportino.Api;
using Rapportino.Api.Data;
using Rapportino.Api.Processing;
using Rapportino.Pipeline;

// Voice notes in, checked reports out. See README.md for the flow.
var builder = WebApplication.CreateBuilder(args);

builder.Services.AddDbContext<AppDb>(o => o.UseNpgsql(builder.Configuration.GetConnectionString("Db")));
builder.Services.AddSingleton<Accounts>();
builder.Services.AddRateLimiter(o =>
{
    o.RejectionStatusCode = StatusCodes.Status429TooManyRequests;
    var perMinute = builder.Configuration.GetValue("Accounts:AttemptsPerMinute", 20);
    o.AddPolicy(Accounts.RateLimit, http => RateLimitPartition.GetFixedWindowLimiter(
        http.Connection.RemoteIpAddress?.ToString() ?? "", _ => new() { PermitLimit = perMinute, Window = TimeSpan.FromMinutes(1) }));
});
builder.Services.AddSingleton<AudioStore>();
builder.Services.AddSingleton(new ReportRenderer());
builder.Services.AddHttpClient<ITranscriber, WhisperHttpTranscriber>(c => c.Timeout = TimeSpan.FromMinutes(5));
builder.Services.AddSingleton<IExtractor, ClaudeExtractor>();
builder.Services.AddScoped<NoteProcessor>();
if (builder.Configuration.GetValue("Processing:Enabled", true)) builder.Services.AddHostedService<NoteWorker>();

builder.Services.ConfigureHttpJsonOptions(o =>
{
    o.SerializerOptions.PropertyNamingPolicy = JsonNamingPolicy.CamelCase;
    o.SerializerOptions.Converters.Add(new JsonStringEnumConverter());
    o.SerializerOptions.Encoder = System.Text.Encodings.Web.JavaScriptEncoder.UnsafeRelaxedJsonEscaping;
});

var app = builder.Build();

// Creates or upgrades the tables, keeping the data.
await using (var scope = app.Services.CreateAsyncScope())
{
    var db = scope.ServiceProvider.GetRequiredService<AppDb>();
    await db.Database.MigrateAsync();
    await DevSeed.Run(db, scope.ServiceProvider.GetRequiredService<Accounts>(), app.Configuration, app.Environment);
}

app.UseRateLimiter();
app.UseDefaultFiles();
app.UseStaticFiles();
app.MapGet("/health", () => Results.Ok("ok"));
app.MapAccounts();
app.MapClients();
app.MapPhone();
app.MapReports();
app.MapReview();

app.Run();

/// <summary>Development only: one account to log in with, from appsettings.Development.json.</summary>
static class DevSeed
{
    public static async Task Run(AppDb db, Accounts accounts, IConfiguration config, IHostEnvironment env)
    {
        if (!env.IsDevelopment() || Accounts.NormalizePhone(config["DevElectrician:Phone"]) is not { } phone) return;
        var dev = await db.Electricians.FirstOrDefaultAsync(e => e.Phone == phone);
        if (dev is null)
            db.Electricians.Add(dev = new Electrician { Name = config["DevElectrician:Name"] ?? "Dev", Phone = phone, Occupation = "electrician" });
        if (dev.PasswordHash == "") accounts.SetPassword(dev, config["DevElectrician:Password"]!);
        await db.SaveChangesAsync();
    }
}

public partial class Program;
