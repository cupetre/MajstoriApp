using System.Net.Http.Headers;
using System.Text.Json;

namespace Rapportino.Api.Processing;

public interface ITranscriber
{
    /// <summary>False when no transcription service is set up: a person pastes the transcript on the review page.</summary>
    bool Enabled { get; }

    Task<string> Transcribe(string audioPath, CancellationToken ct);
}

/// <summary>The recording holds nothing to transcribe. A person decides: listen, or discard the note.</summary>
public sealed class NoSpeechException(string message) : Exception(message);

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
        await using var audio = AudioStore.OpenRead(audioPath);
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
        var text = json.RootElement.GetProperty("text").GetString()?.Trim() ?? "";
        if (IsNotSpeech(text, config["Whisper:Prompt"]))
            throw new NoSpeechException("No clear speech in this recording (too short, silent or too noisy). Listen to it, or discard it.");
        return text;
    }

    /// <summary>
    /// With little or no speech, Whisper returns nothing or repeats our hint as if it had been said,
    /// which would put invented materials in the report. Five hint words in a row count as a repeat:
    /// a false alarm only means a person listens.
    /// </summary>
    public static bool IsNotSpeech(string text, string? hint)
    {
        var said = Words(text);
        if (said.Length == 0) return true;
        var hinted = " " + string.Join(' ', Words(hint ?? "")) + " ";
        if (hinted.Contains(" " + string.Join(' ', said) + " ", StringComparison.Ordinal)) return true; // nothing but hint words
        const int run = 5;
        for (var i = 0; i + run <= said.Length; i++)
            if (hinted.Contains(" " + string.Join(' ', said[i..(i + run)]) + " ", StringComparison.Ordinal)) return true;
        return false;
    }

    private static string[] Words(string text) =>
        [.. System.Text.RegularExpressions.Regex.Matches(text.ToLowerInvariant(), @"[\p{L}\p{N}]+").Select(m => m.Value)];
}
