using System.Text.Json;
using System.Text.Json.Serialization;
using Microsoft.EntityFrameworkCore;
using Rapportino.Api;
using Rapportino.Api.Data;
using Rapportino.Api.Processing;
using Rapportino.Pipeline;

// Voice notes in, checked reports out. See README.md for the flow.
var builder = WebApplication.CreateBuilder(args);

builder.Services.AddDbContext<AppDb>(o => o.UseNpgsql(builder.Configuration.GetConnectionString("Db")));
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

// Validation phase: create the tables if missing. Switch to EF migrations before real data needs upgrading.
await using (var scope = app.Services.CreateAsyncScope())
{
    var db = scope.ServiceProvider.GetRequiredService<AppDb>();
    await db.Database.EnsureCreatedAsync();
    await DevSeed.Run(db, app.Configuration, app.Environment);
}

app.UseDefaultFiles();
app.UseStaticFiles();
app.MapGet("/health", () => Results.Ok("ok"));
app.MapPhone();
app.MapReview();

app.Run();

/// <summary>Development only: one electrician whose token the debug app build uses.</summary>
static class DevSeed
{
    public static async Task Run(AppDb db, IConfiguration config, IHostEnvironment env)
    {
        if (!env.IsDevelopment() || config["DevElectrician:Token"] is not { Length: > 0 } token) return;
        var hash = Auth.Hash(token);
        if (await db.Electricians.AnyAsync(e => e.TokenHash == hash)) return;
        db.Electricians.Add(new Electrician { Name = config["DevElectrician:Name"] ?? "Dev", TokenHash = hash });
        await db.SaveChangesAsync();
    }
}

public partial class Program;
