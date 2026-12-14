# Rapportino Bot – North Macedonia

## What this is
A service that turns a voice message into a daily job report, for **independent electricians** (solo, or with 1–2 helpers).
In the evening the electrician sends a voice message on Viber/WhatsApp (where he worked, hours, material used). The next morning he gets the daily job report back, already written.

- It started in Italy (call script v2, Sept 2026). The test now running is in North Macedonia.
- People: Hristijan (me) runs the Macedonian calls and the chat with electricians. Gabriele (partner, based in Slovenia) processes the trial messages.
- Full background from the planning chat: `docs/CONTEXT.md`. Read it before proposing any architecture or product changes.

## Current phase: validation, not product
- Target for the next 6–8 weeks: about 10 electricians paying something, with most of them still sending on day 5 or later.
- Trials are done by hand, or partly automated, so at most 1–2 run at the same time. Anything that speeds up processing raises that limit.
- Do **not** build a CRM or a Viber bot yet. The reasons are in `docs/CONTEXT.md`, sections 7–9.
- Phone app: Hristijan decided on 14 Dec 2026 to start it anyway, Android first (Kotlin + Jetpack Compose in `android/`, design in `docs/APP_DESIGN.md`). The Viber trial stays the main validation; the app mustn't slow it down.

## Build first (Stage A, a local tool)
1. **pipeline/**: audio file (Viber/WhatsApp voice message) → transcript → LLM extraction to JSON → report in Macedonian (text + PDF) → a person checks it before it is sent.
   - Transcription: Whisper large-v3 (local or API). Compare against TurboScribe, which also runs on Whisper.
   - No fine-tuning. Use a prompt with the glossary, 5–10 real examples and the report template.
2. **Extraction schema** (first version):
   `{ electrician, date, jobs: [{ customer, location, workers: [{ name, hours }], materials: [{ item, qty, unit }], notes }], missing_fields: [] }`
3. **eval/**: a test set of {audio, transcript, expected report} plus a script that scores hours, quantities and customer names for each transcription engine.
4. **glossary.md**: Macedonian trade vocabulary and the way electricians say quantities. It goes into the LLM prompt and into Whisper's prompt hints.

Stack: C#/.NET, PostgreSQL and Azure for anything that will run as the product. Python is fine for the eval and transcription experiments.

## Rules
- Everything sent to electricians is in Macedonian, using the formal Вие.
- The bot reads the data back and asks for confirmation, and asks **at most one** follow-up question at a time.
- Privacy: voice messages contain the electricians' customers' names and addresses. Delete the audio after transcription. Keep anything for the test set only with the electrician's OK. Never describe the service as "fully automatic".
- Go/no-go before any trial: at least 9 of 10 test messages come out with correct hours, quantities and customer names.

## Key files and links
- `docs/CONTEXT.md`: decisions, research, the plan and open questions (from the claude.ai planning chat, Nov 2026)
- `docs/SCRIPT_CALL_NORTH-MACEDONIA_EN.md`: the original English call script. It still needs the fixes listed in CONTEXT.md, section 2.
- Call tracker (Claude Sheet): https://claude.ai/artifact/WxQ7hfwvhC8h5c3CzAV1Dz
