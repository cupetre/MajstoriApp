# Rapportino.Api — voice notes in, checked reports out

ASP.NET Core (.NET 10) + PostgreSQL. The phone app sends voice notes here; a person checks every draft on the review page before it reaches the phone.

```
phone  ──POST /api/notes──▶  Received ──Whisper or paste──▶  Transcribed ──Claude or by hand──▶  ReadyForReview
                             (audio kept)        audio deleted here                                  │ a person checks
phone  ◀──GET /api/reports/latest──  Approved ◀──"Send to phone" on the review page────────────────┘
phone  ──answer / confirm──▶  Confirmed
```

- **Whisper and Claude are optional.** Without them the review page has the manual steps: listen, paste the transcript (e.g. from TurboScribe), fill in or fix the JSON. With them, the background worker does both and the page only needs a check.
- **Audio is deleted as soon as a transcript is saved** (and in any case on approval). CLAUDE.md privacy rule.
- **One question at a time:** the phone gets the first entry of `missing_fields` as a Macedonian question, with 1–4 buttons for piece counts.
- Uploads are safe to retry: the phone's file name identifies the note.

## Run locally
Needs Docker for the dev database (the PostgreSQL 18 already on this PC has a password we don't use):
```powershell
docker start rapportino-pg
```
First time only, instead of the line above:
```powershell
docker run -d --name rapportino-pg -e POSTGRES_USER=rapportino -e POSTGRES_PASSWORD=rapportino-dev -e POSTGRES_DB=rapportino -p 55432:5432 -v rapportino-pgdata:/var/lib/postgresql/data postgres:17
```
Then:
```powershell
dotnet run --project pipeline/src/Rapportino.Api --launch-profile http
```
- Review page: http://localhost:5080 — admin key `dev-admin-key` (from `appsettings.Development.json`).
- The dev electrician "Горан Стојановски" has phone token `dev-goran-token`; the debug app build uses it.
- The server listens on all interfaces on port 5080, so a real phone on the same Wi-Fi can reach it (see android/README.md).

### Turn on Claude (drafts the JSON)
Set an API key before starting the server, or put it in user-secrets. Never commit it.
```powershell
$env:ANTHROPIC_API_KEY = "<your key>"
```
Model `claude-opus-5-5` at high effort, structured output against `schema/extraction.schema.json`, prompt = rules + `glossary.md`. Server-side refusal fallback is on (`fallbacks: "default"`). Not yet run against the live API: check the first drafts closely.

### Whisper (transcribes the audio)
On this PC Whisper large-v3 runs locally in Docker with [speaches](https://speaches.ai/installation/#docker) (CPU image; the GTX 1650's 4 GB is too tight for large-v3). The recordings never leave the PC. `appsettings.Development.json` already points at it, so start it before the server:
```powershell
docker start speaches
```
First time only (then download the model once, about 3 GB, kept in the `hf-hub-cache` volume):
```powershell
docker run --detach --publish 8000:8000 --name speaches --volume hf-hub-cache:/home/ubuntu/.cache/huggingface/hub ghcr.io/speaches-ai/speaches:latest-cpu
```
```powershell
curl.exe -X POST http://localhost:8000/v1/models/Systran/faster-whisper-large-v3
```
If speaches is not running, new notes show an error after 3 tries; paste the transcript by hand as before.

Any other service with the same `/v1/audio/transcriptions` shape works too (set `Whisper:Url`, `Whisper:ApiKey`, `Whisper:Model`). A hosted one receives the audio, so check its data terms first: the messages contain customers' names and addresses.

## Endpoints
| | Path | Who |
|---|---|---|
| POST | `/api/notes` (multipart, field `audio`) | phone, `Authorization: Bearer <token>` |
| GET | `/api/reports/latest` (204 if none) | phone |
| POST | `/api/reports/{id}/answer` `{ "value": "2" }` | phone |
| POST | `/api/reports/{id}/confirm` | phone |
| GET/PUT/POST | `/admin/notes…` (list, detail, audio, transcript, extract, extraction, approve, retry) | review page, `X-Admin-Key` |
| POST | `/admin/electricians` `{ "name": "…" }` → token, shown once | you, when onboarding an electrician |

## Not done yet
- EF migrations (tables are created with `EnsureCreated`; fine while there is no data to keep).
- HTTPS and a real host (Azure) for phones outside the Wi-Fi.
- Answering the question by voice; PDF report; sending the report on Viber.
