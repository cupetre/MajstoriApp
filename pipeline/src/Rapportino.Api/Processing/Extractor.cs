using System.Text.Json;
using System.Text.Json.Nodes;
using Anthropic;
using Anthropic.Models.Beta.Messages;
using Rapportino.Pipeline;

namespace Rapportino.Api.Processing;

public interface IExtractor
{
    /// <summary>False when no Claude credentials are set: a person fills in the JSON on the review page.</summary>
    bool Enabled { get; }

    /// <param name="client">The client he picked before recording, if any.</param>
    Task<Extraction> Extract(string transcript, string electrician, string? client, DateOnly messageDate, CancellationToken ct);
}

/// <summary>
/// Transcript -> extraction JSON with Claude. The prompt carries the rules, glossary.md and the schema;
/// structured output keeps the reply to the schema's shape. A person still checks every draft.
/// </summary>
public sealed class ClaudeExtractor : IExtractor
{
    private const string Model = "claude-opus-5-5";

    private readonly IConfiguration _config;
    private readonly string _glossary;
    private readonly Dictionary<string, JsonElement> _schema;
    private AnthropicClient? _client;

    public ClaudeExtractor(IConfiguration config)
    {
        _config = config;
        var dir = AppContext.BaseDirectory;
        _glossary = File.ReadAllText(Path.Combine(dir, "glossary.md"));
        _schema = OutputSchema(File.ReadAllText(Path.Combine(dir, "extraction.schema.json")));
    }

    private string? ApiKey => _config["Anthropic:ApiKey"] is { Length: > 0 } k ? k : Environment.GetEnvironmentVariable("ANTHROPIC_API_KEY");

    public bool Enabled => !string.IsNullOrWhiteSpace(ApiKey);

    public async Task<Extraction> Extract(string transcript, string electrician, string? client, DateOnly messageDate, CancellationToken ct)
    {
        _client ??= new AnthropicClient { ApiKey = ApiKey };

        var response = await _client.Beta.Messages.Create(new MessageCreateParams
        {
            Model = Model,
            MaxTokens = 16000,
            // Accuracy on hours, quantities and names decides go/no-go, so think more than the default.
            OutputConfig = new BetaOutputConfig
            {
                Effort = Effort.High,
                Format = new BetaJsonOutputFormat { Schema = _schema },
            },
            // If a safety classifier declines, the API retries on its recommended model in the same call.
            Betas = ["server-side-fallback-2026-07-01"],
            Fallbacks = new Default(),
            System = SystemPrompt(),
            Messages =
            [
                new BetaUserMessageParam
                {
                    Content = $"""
                        Message date: {messageDate:yyyy-MM-dd} ({Format.Date(messageDate)})
                        Electrician (account owner): {electrician}
                        Client chosen before recording: {client ?? "(none)"}

                        <transcript>
                        {transcript}
                        </transcript>
                        """,
                },
            ],
        }, ct);

        if (response.StopReason == "refusal")
            throw new InvalidOperationException("Claude declined this message. Fill in the report by hand.");
        if (response.StopReason == "max_tokens")
            throw new InvalidOperationException("Claude's reply was cut off. Try again.");

        var json = string.Concat(response.Content.Select(b => b.Value).OfType<BetaTextBlock>().Select(t => t.Text));
        return ExtractionJson.Parse(json);
    }

    private string SystemPrompt() => $$"""
        You turn an independent electrician's evening voice message into the data for his daily job report.
        The message is in Macedonian and was transcribed automatically, so expect some misheard words.

        Rules:
        - Use only what the message says. Never guess: if a customer, location, hours, quantity or unit is not said or is unclear, write null and put its path in missing_fields.
        - Approximate amounts ("дваесетина", "околу 50") keep the number and also go in missing_fields.
        - Order missing_fields by importance: hours first, then quantities, then customer names, then the rest. The first one becomes the single follow-up question to the electrician.
        - Hours are decimals: "час и пол" = 1.5, "од 8 до 4" = 8.
        - Resolve "денеска" to the message date and "вчера" to the day before.
        - When the electrician says "јас" or speaks about his own work, he is a worker on that job under his own name.
        - If a client was chosen before recording, the whole message is about that client: write exactly one job, with that name as the customer, and never list the customer or location in missing_fields.
        - Otherwise one job per customer or site. Workers and materials belong to the job they were mentioned with.
        - Normalise trade words and units as in the glossary. notes: short Macedonian, what was done and what is left for next time.
        - schema_version is always 1.

        <glossary>
        {{_glossary}}
        </glossary>
        """;

    /// <summary>The checked-in schema minus validation-only keywords that structured output does not need.</summary>
    public static Dictionary<string, JsonElement> OutputSchema(string schemaJson)
    {
        var root = JsonNode.Parse(schemaJson)!.AsObject();
        Strip(root);
        root["properties"]!["schema_version"] = new JsonObject { ["type"] = "integer", ["enum"] = new JsonArray(1) };
        return root.ToDictionary(p => p.Key, p => JsonSerializer.SerializeToElement(p.Value));
    }

    private static readonly string[] ValidationOnly =
        ["$schema", "$id", "title", "format", "pattern", "minimum", "maximum", "exclusiveMinimum", "uniqueItems"];

    private static void Strip(JsonNode? node)
    {
        switch (node)
        {
            case JsonObject obj:
                // No field in the schema is named like one of these keywords, so removing by key is safe.
                foreach (var key in ValidationOnly) obj.Remove(key);
                foreach (var (_, child) in obj.ToList()) Strip(child);
                break;
            case JsonArray arr:
                foreach (var child in arr) Strip(child);
                break;
        }
    }
}
