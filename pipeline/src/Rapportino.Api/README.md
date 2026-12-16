# Rapportino.Api — voice notes in, checked reports out

ASP.NET Core (.NET 10) + PostgreSQL. The phone app sends voice notes here; a person checks every draft on the review page before it reaches the phone.

```
phone  ──POST /api/notes──▶  Received ──Whisper or paste──▶  Transcribed ──Claude or by hand──▶  ReadyForReview
                             (audio kept)        audio deleted here                                  │ a person checks
phone  ◀──GET /api/reports─────────  Approved ◀──"Send the day" on the review page─────────────────┘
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
- Log in to the app as the dev electrician "Горан Стојановски" with the phone and password under `DevElectrician` in `appsettings.Development.json`, or register a new account.
- The database is created and upgraded on start (EF migrations), keeping the data. After changing `Data/AppDb.cs`: `dotnet ef migrations add <Name> -o Data/Migrations` in this folder.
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

## Accounts
- Register with full name, phone, password, occupation and (not required) email. Log in with the phone **or** the email plus the password. A number is the same account however it is typed (`070 123 456`, `+389 70 123 456`).
- A phone stays logged in until log out. Passwords are stored hashed, tokens as SHA-256.
- 10 wrong passwords lock the account for 10 minutes; each address gets 20 register/log in calls a minute (`Accounts:AttemptsPerMinute`).
- **Forgotten password:** review page → Accounts → Reset password. Check who is asking first, then tell them the new one. It is shown once and their phones are logged out.
- Errors are codes (`{ "error": "phone_taken" }`); the app has the words. A wrong password is a 400, because phones drop the body of a 401.

## Clients
- Every account has its own clients. The phone makes the id, so a client can be added without signal; the phone sends clients first, then the recordings.
- A recording sent with a `clientId` belongs to that client. **The picked client beats what was heard:** whatever Whisper, Claude or the reviewer writes as customer, the report gets the picked client's name, and neither the customer nor the place is asked about. A place he mentions is kept; otherwise the client's address is used.
- Totals (days, hours, material) count only reports the electrician confirmed.
- Recordings from before the client list have no client and work as they did.

## One report per day
- All recordings for the same work day make one report, one job per recording. The day is the date in the report ("вчера" counts), else the day it was recorded.
- The review page shows the whole day and sends every checked draft of it together. Recordings that aren't ready are listed and left out.
- The phone gets one question at a time across the day, and one "Correct" for all of it.
- A recording sent later for the same day goes to the end of that report, and the day has to be confirmed again.
- The phone lists every unconfirmed day (at most 7), and the newest day after it is confirmed.

## Endpoints
| | Path | Who |
|---|---|---|
| POST | `/api/account/register` `{ fullName, phone, email?, password, occupation }` → token + account | anyone |
| POST | `/api/account/login` `{ login, password }` → token + account | anyone |
| GET | `/api/account` | phone |
| POST | `/api/account/logout` | phone |
| GET | `/api/clients` → clients, last used first, with days and materials | phone |
| PUT | `/api/clients/{id}` `{ name, address?, phone? }` (adds or changes) | phone |
| POST | `/api/notes` (multipart, field `audio`, optional `clientId`; 409 `client_unknown`) | phone, `Authorization: Bearer <token>` |
| GET | `/api/reports` → one per day, newest first | phone |
| POST | `/api/reports/{day}/answer` `{ "path": "jobs[0].customer", "value": "2" }` | phone |
| POST | `/api/reports/{day}/confirm` `{ jobs? }` (409 if a job was added since) | phone |
| GET/PUT/POST | `/admin/notes…` (list, detail, audio, transcript, extract, extraction, retry) | review page, `X-Admin-Key` |
| POST | `/admin/reports/send` `{ notes: [ids] }` (checked drafts of one day) | review page |
| DELETE | `/admin/notes/{id}` | review page (Discard) |
| GET | `/admin/electricians` | review page |
| POST | `/admin/electricians/{id}/reset-password` → new password, shown once | review page |

## Not done yet
- **HTTPS and a real host (Azure). Needed before any real person registers:** without it the password travels unencrypted.
- Changing your own password, and resetting it by SMS or email.
- Things to bring and planned work: a report only has room for work that was done.
- Deleting or merging clients.
- Answering the question by voice; PDF report; sending the report on Viber.
