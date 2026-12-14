using System.Text.Json;
using System.Text.Json.Serialization;

namespace Rapportino.Pipeline;

// Mirrors schema/extraction.schema.json (v1). Keep the two in sync.

public sealed record Extraction(
    int SchemaVersion,
    string? Electrician,
    DateOnly? Date,
    IReadOnlyList<Job> Jobs,
    IReadOnlyList<string> MissingFields);

public sealed record Job(
    string? Customer,
    string? Location,
    IReadOnlyList<Worker> Workers,
    IReadOnlyList<Material> Materials,
    string? Notes);

public sealed record Worker(string? Name, decimal? Hours);

public sealed record Material(string? Item, decimal? Qty, string? Unit);

public static class ExtractionJson
{
    public static readonly JsonSerializerOptions Options = new()
    {
        PropertyNamingPolicy = JsonNamingPolicy.SnakeCaseLower,
        UnmappedMemberHandling = JsonUnmappedMemberHandling.Disallow,
        RespectNullableAnnotations = true,
        RespectRequiredConstructorParameters = true,
        WriteIndented = true,
    };

    public static Extraction Parse(string json)
    {
        var extraction = JsonSerializer.Deserialize<Extraction>(json, Options)
            ?? throw new JsonException("Extraction JSON is null.");
        if (extraction.SchemaVersion != 1)
            throw new JsonException($"Unsupported schema_version {extraction.SchemaVersion}; expected 1.");
        return extraction;
    }
}
