# Phone app: concept and gate (Dec 2026)

Design canvas (brief + clickable prototype of 6 screens): https://claude.ai/artifact/RGWABbyiyc3Gb6GGNFjNzP

## The idea
Talk for one minute in the evening; wake up to the report, the totals per customer and tomorrow's plan.
For мајстори: electricians first, then plumbers, heating/AC installers, mechanics.

## Gate: CONTEXT.md §7 still holds ("no app yet")
Build only when one of these is true:
- 3+ мајстори keep sending for 2+ weeks (Stage B) and ask where to see their totals;
- Viber bot chats can't record voice, or the bot fee doesn't pay off;
- offline recording turns out to matter.

Then: PWA first (link + "add to home screen", no store cut), same .NET + PostgreSQL backend, Viber stays an input. Native (.NET MAUI) only for offline recording.

## Goals
10 paying within 6–8 weeks · most still sending on day 5 · 9/10 reports correct · under 60 s of effort per day · report ready by 07:30.

## Daily loop
1. Evening: hold and talk (30–90 s, works offline)
2. Night: transcript → extraction → person checks (trial)
3. Read-back, at most one question ("Колку прекинувачи кај Марија?")
4. Точно / Поправи (corrections by voice)
5. Saved to the customer's file (running hours and material)
6. Payoff: PDF for the customer, quote, tomorrow's schedule

Four tabs only: Денес · Клиенти · Распоред · Понуди.

## Decided 16 Dec 2026 (Hristijan)
- **Accounts:** register with full name, phone, email, password and occupation; log in with phone or email + password. Built.
- **Client first, then record:** the record button opens his client list (most recent first, "+ New client" on top). He taps a client and talks, so each recording belongs to one client. Several clients in a day = several short recordings, and one report for the day covers them all. Built.
- **Clients:** typed once (only the name is required), then picked. Every job, hour and material links to the client: account → clients → jobs → hours and materials. Nobody sees another account's clients. Built.
- This replaces "talk about the whole day in one go" and removes the "which customer?" question. Watch whether people with many small jobs mind making several recordings.
- **Seen in testing:** two of the first test messages were not finished work but things to bring and a job planned for next week. The daily report has no place for those yet.

## UX principles
One big button · voice in, read back, confirm · 56 px+ targets, 17 px+ text, high contrast (gloves, sunlight) · their words and formal Вие, never "AI" / "fully automatic" · nothing to learn, log in once and stay logged in · private by default, nothing reaches a customer without a tap.

## Feature roadmap
- **Now (Viber, Stage A–B):** daily report text + PDF, read-back, one question, helpers merged.
- **Next (app / back office):** customer file and totals ("Колку имам кај Петровски?"); Распоред by voice with a "don't forget to take" list from yesterday's notes; Понуда drafted from a voice description; Записник (handover sheet) signed on screen; receipt photo → materials; monthly PDF.
- **Later (once people pay):** Фактура with ДДВ; Гарантен лист with expiry reminder; price list and markup; customer notice by link/SMS ("мајсторот доаѓа утре во 8"); periodic-check reminders; Albanian.

Contracts: start with light documents (accepted quote, Записник, warranty sheet). Invoices and full contracts touch УЈП/ДДВ and the "tax trail" fear; add them only when users ask, with templates checked by a local accountant or lawyer.
