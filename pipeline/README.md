# pipeline/ — Stage A local tool (.NET 10)

Voice message → transcript → extraction JSON → Macedonian report → **a person checks it** → sent.

| Step | Status | Where |
|---|---|---|
| 1. Transcribe (Whisper large-v3, compare TurboScribe) | optional in the API, or paste by hand | `src/Rapportino.Api/Processing/Transcriber.cs` |
| 2. Extract (LLM + `glossary.md` + 5–10 examples) | Claude in the API (no examples yet), or by hand | `src/Rapportino.Api/Processing/Extractor.cs` |
| 3. Render report (text) | done | `src/Rapportino.Pipeline/ReportRenderer.cs` + `Templates/report.mk.scriban` |
| 3b. Render report (PDF) | not written | — |
| 4. Human review before sending | review page | `src/Rapportino.Api` — see its README |

The library (`Rapportino.Pipeline`) holds the code that moves to Azure in Stage B. The CLI is only the local driver.

## Layout
```
schema/extraction.schema.json    extraction schema v1 (shared with eval/)
schema/example.extraction.json   made-up example, also used by tests
src/Rapportino.Pipeline/         models, report renderer, follow-up question
  Templates/report.mk.scriban    report wording and layout (edit this to change the text)
src/Rapportino.Cli/              `rapportino render <extraction.json>`
src/Rapportino.Api/              server: phone uploads, processing, review page (README inside)
tests/Rapportino.Pipeline.Tests/
tests/Rapportino.Api.Tests/      needs the dev Postgres container (see src/Rapportino.Api/README.md)
```

## Run
```powershell
dotnet run --project src/Rapportino.Cli -- render schema/example.extraction.json
```
```powershell
dotnet run --project src/Rapportino.Cli -- render my.json --template my-draft.scriban --out report.txt
```
```powershell
dotnet test
```

## Schema rules (v1)
- Anything the electrician did not say is `null`, and its path goes into `missing_fields` (most important first). The LLM must never guess a value.
- Units are normalised: `m`, `ком`, `ролна`, `пакет`, `кутија`, `kg`, `l`.
- Hours are decimals (`час и пол` → `1.5`). Approximate amounts (`дваесетина`) keep the number and are also listed in `missing_fields`.
- Change the schema and `Extraction.cs` together, and bump `schema_version`.

## Report rules (from CLAUDE.md)
- Macedonian, formal Вие. Unknown values show as `?`.
- At most **one** follow-up question: the first entry of `missing_fields`. When there is a question, the report asks it *instead of* the generic "please check" line, so the electrician never gets two asks at once.
- Never call the service "fully automatic" in anything the electrician sees.
- Audio is deleted after transcription. Keep it for `eval/` only with the electrician's OK.
