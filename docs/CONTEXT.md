# Rapportino Bot (North Macedonia): context from the planning chat

Source: a claude.ai planning conversation, 17–24 Nov 2026. Facts about Viber, the app stores and market share were checked on the web at that time, and links are given. Re-check anything about prices or policy before relying on it.

---

## 1. Decisions so far
- **Run the validation first, then build.** The trials stay manual or partly automated until the numbers justify more.
- **Viber is the likely channel in MK.** Confirm by checking 15–20 real electricians' numbers before calling.
- **No mobile app or CRM yet.** "No app to install" is the core of the pitch. A CRM/dashboard can grow later underneath the voice input (section 7).
- **No LLM training.** An off-the-shelf LLM with a good prompt does the extraction. Collect voice messages from day one for the test set, the glossary and the prompt examples.
- **TurboScribe is OK for the manual trial phase.** It runs on Whisper, so automate later with Whisper directly.
- **The real money is probably in Italy, Slovenia and Croatia.** Electricians pay more there, and Italy already has the *rapportino* habit. MK is the cheap test market and the development base.

## 2. Call script: fixes needed before the first call
1. **Contradiction.** The Step 2 filter says "already digital = not a fit, exit", but the objection "I already have software" pitches the trial anyway. Keep the exit, and use that objection only for "half and half".
2. **The objection answer calls it a "bot"** ("the bot reads the data back") while section 7 says a person processes everything. Change to "we read it back to you and you confirm".
3. **The privacy answer must be true during the trial.** "Audio deleted right away, dedicated server" doesn't describe WhatsApp/Viber plus Gabriele's PC. MK's data protection law follows GDPR closely.
4. **"Send to this same number" needs a clear owner.** Decide who receives the messages, how they reach the processing step, and who sends the report back.
5. **Monthly promise.** Step 4's "at the end of the month you know hours and material per customer": drop it, or say "that's where it's heading", until it exists.
6. **Opening.** Ask for the person by name, not "[company]". Cut "you're an established name here".
7. **"I'm not interested" comeback** sounds like a challenge in Macedonian. Softer version: "Fair enough. Can I tell you in one sentence what it is, and then you decide?"
8. **Stop dialling after 2 yeses a day.** Don't promise "tonight" and then say "tomorrow".
9. **Have a sample report in Macedonian** ready to send right after a yes.
10. **Add an honest data line**, e.g. „Пораките ги користиме само за вашиот извештај и за да го подобриме системот. Никој друг не ги гледа.“ Only say "the audio is deleted" if it really is.
11. **Use the trade's own words:** мајстор, работа, часови, материјал, кабел, штекери/приклучници, прекинувачи, табла, комбе. Never: решение, апликација, платформа, вештачка интелигенција.

## 3. Risks specific to Macedonia
- **The pain from Italy may not apply.** Often the customer buys the material and the electrician charges only for labour, so "material eats your margin" may not land. Rewrite Step 3 from the electricians' own words after 5–10 calls. Possible real pains: forgetting what to charge, arguing with customers over hours.
- **A written record can feel like a tax trail (УЈП)** in a cash-heavy trade. Answer: "it's only for you, nobody else sees it."
- **"Free" makes people suspicious.** Have a line ready: "We're testing it with a few electricians before we set a price."
- **Albanian-speaking areas** (Tetovo, Gostivar, Struga): Albanian transcription is untested. Start with Macedonian-speaking towns.
- **How they pay:** registered businesses may prefer an invoice (фактура, with ДДВ) paid by bank transfer over a card subscription.

## 4. Plan and targets
| When | Target |
|---|---|
| Week 1 | 50+ numbers in the tracker, 10 test voice messages recorded and checked (go/no-go), script translated |
| Weeks 2–3 | 60–80 calls → about 25 reached → 6–8 trials (max 1–2 at a time) |
| Weeks 3–5 | At least half of trials still sending on day 5 |
| Weeks 6–8 | Price conversations (ask what they'd pay first), aiming for about 10 paying |

Trial routine: voice message in the evening → report by 07:30 the next morning → if something is unclear, ask one short question → no chasing if nothing arrives → short call on day 3 ("useful? what would you change?") → day 7 price talk, only with those still sending.

Reading the numbers: no trials means the pitch or target is wrong. Trials that drop off mean the product is wrong. Usage without payment means the offer is wrong.

## 5. Where to find electricians
- **Classifieds:** pazar3.mk, reklama5.mk. Best source, solo electricians with mobile numbers.
- **Facebook:** local town groups and electricians' pages. Call the number listed. Never mass-message (it's spam, and Viber's rules ban unsolicited messages).
- **Google Maps** ("електричар" + town): skews to shops and firms. First batch gathered for Skopje, Bitola, Prilep, Štip and Strumica; Kumanovo and Veles returned nothing useful.
- **Electrical supply shops** (Elektrometal, Elektroelement, Alfa Elektronik, LONI…): a partner channel for introductions and a flyer or QR code at the counter.
- **Chamber of crafts (Занаетчиска комора, regional chambers):** keeps the crafts register. Approach as a partner once there are happy users to point to.
- **Referrals:** ask on every call, whatever the outcome.
- Call times to test and log: 7–8, 12–13, 16–17.

## 6. Viber: facts checked Nov 2026
- New bots need commercial terms since 5 Feb 2024. You apply to Viber or a partner, and approval isn't guaranteed. (https://help.viber.com/hc/articles/15247629658525, https://sleekflow.io/blog/viber-api)
- Fee: EUR 100 per bot per month per partner docs; Viber's page has said EUR 115. Confirm with Viber.
- A session lasts 24h from the user's last message, with unlimited messages inside it. Messages the bot starts are billed per message, by country. (https://support.infobip.com/docs/viber/bots)
- A bot cannot cold-message phone numbers. The user must message it first.
- **To verify:** can a user *record* a voice message (hold the button) inside a bot chat, or only send an audio file? Partner docs list Audio among incoming types. If recording isn't possible, "hold the button and talk" won't work on Viber.
- Timing works out: a message at 18:00 and a report by 07:30 stays inside the session, so the report is free. A 17:30 reminder would be a paid bot-initiated message.
- Never automate a personal Viber account with unofficial tools (against the terms, and the number gets banned).

## 7. Mobile app / CRM decision
- Not now: it goes against the pitch, it's months of work before there's proof, and the stores take a cut (≈15% on subscriptions for small developers on both Apple and Google, as of Nov 2026). MK mobile share is about 57% Android and 43% iOS (StatCounter, Jul 2026), so both platforms would be needed.
- Later, as a **back office** (web app/PWA first, Angular): jobs, totals per customer, monthly reports, PDF export, billed directly by invoice.
- A native app makes sense only as a fallback input (one big record button, offline recording) if Viber bot chats can't record voice, or the bot fee doesn't pay off. If so, .NET MAUI.
- Product order: daily report → totals per job and customer (margin) → quote/invoice from the job data (фактура, ДДВ) → customer history and dashboard, i.e. the "CRM" grows underneath. Sell the result, not "a CRM".
- Competitors (Jobber, ServiceTitan, Tradify, Fergus…) target English-speaking markets and firms with offices. The advantages here are voice in the local language and local paperwork.

## 8. Transcription and LLM
- TurboScribe runs on OpenAI Whisper and has a free tier of 3 files/day; unlimited costs $10/mo yearly or $20/mo monthly. Its public API is unclear, so don't build on it. Delete files there after transcribing.
- Use the collected voice messages for: (1) a test set of audio + transcript + checked report, to measure accuracy and compare engines; (2) a trade glossary for the prompt and Whisper's prompt hints; (3) few-shot examples; (4) maybe fine-tuning Whisper much later, only if the same errors keep coming back after hundreds of messages.

## 9. Architecture for Stage B (when 3+ electricians keep sending for 2+ weeks)
Viber webhook (HTTPS; .NET on Azure Functions/App Service) → download audio → transcription → LLM extracts structured JSON → validation finds missing or odd fields → one follow-up question in the chat → report as text + PDF → PostgreSQL per electrician/customer → audio deleted after transcription.
Rough cost: Viber bot fee plus a small per-message transcription/LLM cost. About 8–10 paying users at €10–15/month cover the bot fee.

## 10. Agent features in the chat (later)
1. Read back before saving, with buttons ✅ Точно / ✏️ Поправи.
2. Ask only about missing fields, one at a time ("Колку метри кабел?").
3. Remember customers ("кај Петровски" = the same job as last week), with running totals.
4. Answer questions in plain words: "Колку имам кај Петровски?" → hours and material so far.
5. Photo of a delivery note or receipt → items added to the job's materials.
6. Monthly summary per customer as a PDF.
7. Helpers send their own voice messages to the same bot, and the owner gets one combined report.
The bot only sees what is sent to it. It can't read the electrician's other chats.

## 11. Open questions
- Viber vs WhatsApp share among real electricians (check before calling).
- Whether a voice message can be recorded inside a Viber bot chat.
- Macedonian transcription accuracy on real, noisy messages (the go/no-go test).
- Who receives the messages and how they reach the processing step during the trial.
- Pricing, and invoice vs card.
- Whether Gabriele's Italian setup can be reused, or the pipeline is rebuilt here.
