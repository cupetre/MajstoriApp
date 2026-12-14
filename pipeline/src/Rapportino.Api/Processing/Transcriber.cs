using System.Net.Http.Headers;
using System.Text.Json;

namespace Rapportino.Api.Processing;

public interface ITranscriber
{
    /// <summary>False when no transcription service is set up: a person pastes the transcript on the review page.</summary>
    bool Enabled { get; }

    Task<string> Transcribe(string audioPath, CancellationToken ct);
}

/// <summary>
/// Whisper large-v3 over the common "/v1/audio/transcriptions" HTTP shape (a hosted Whisper API
/// or a local Whisper server). Set Whisper:Url, Whisper:ApiKey and Whisper:Model to turn it on.
/// </summary>
public sealed class WhisperHttpTranscriber(HttpClient http, IConfiguration config) : ITranscriber
{
    private string? Url => config["Whisper:Url"];

    public bool Enabled => !string.IsNullOrWhiteSpace(Url);

    public async Task<string> Transcribe(string audioPath, CancellationToken ct)
    {
        using var form = new MultipartFormDataContent();
        await using var audio = File.OpenRead(audioPath);
        var file = new StreamContent(audio);
        file.Headers.ContentType = new MediaTypeHeaderValue("audio/mp4");
        form.Add(file, "file", Path.GetFileName(audioPath));
        form.Add(new StringContent(config["Whisper:Model"] ?? "whisper-large-v3"), "model");
        form.Add(new StringContent("mk"), "language");
        form.Add(new StringContent("json"), "response_format");
        // Trade words as a hint, as CLAUDE.md asks (Whisper reads at most ~224 tokens of prompt).
        if (config["Whisper:Prompt"] is { Length: > 0 } prompt) form.Add(new StringContent(prompt), "prompt");

        using var request = new HttpRequestMessage(HttpMethod.Post, Url) { Content = form };
        if (config["Whisper:ApiKey"] is { Length: > 0 } key)
            request.Headers.Authorization = new AuthenticationHeaderValue("Bearer", key);

        using var response = await http.SendAsync(request, ct);
        var body = await response.Content.ReadAsStringAsync(ct);
        if (!response.IsSuccessStatusCode)
            throw new InvalidOperationException($"Whisper returned {(int)response.StatusCode}: {body[..Math.Min(body.Length, 300)]}");

        using var json = JsonDocument.Parse(body);
        return json.RootElement.GetProperty("text").GetString()?.Trim()
            ?? throw new InvalidOperationException("Whisper returned no text.");
    }
}
