# android/ — Rapportino phone app (Kotlin + Jetpack Compose)

First version of the app from the design canvas (https://claude.ai/artifact/RGWABbyiyc3Gb6GGNFjNzP).
English UI for now; Macedonian goes in `app/src/main/res/values-mk/strings.xml`.

> CONTEXT.md §7 said "no app yet". On 14 Dec 2026 we chose to start the app anyway, Android first
> (≈57% of phones in MK). The Viber trial stays the main way to validate the idea in parallel.

## Open in Android Studio
File › Open › this `android/` folder. Let Gradle sync, pick the `Medium_Phone_API_37.0` emulator (or a phone with USB debugging), press Run.

From a terminal:
```powershell
.\gradlew.bat assembleDebug
```
```powershell
.\gradlew.bat testDebugUnitTest
```
APK: `app/build/outputs/apk/debug/app-debug.apk`.

## What works / what is sample data
| Screen | Real | Sample / later |
|---|---|---|
| Today | record button, outbox count | the report and jobs |
| Recording | microphone recording (.m4a, mono 16 kHz) into app-private `files/outbox/`, live level bars, timer, cancel = deleted | sending to the server; ticking the 4 items while you talk |
| Report check | answering the one question updates the report; Correct / Fix | the report itself (comes from the pipeline later) |
| Customers | list, file with totals, Call (opens dialer), Map (opens maps) | the customers' data |
| Schedule | week strip, map buttons, add-by-voice opens recording | the jobs; customer notifications (switch disabled) |
| Documents | Quote / Handover / Warranty tabs, finger signature | prices are samples; Save and PDF say "coming" |

## Layout
```
app/src/main/java/mk/rapportino/app/
  MainActivity.kt, AppViewModel.kt
  data/        Model.kt (mirrors pipeline/schema), SampleData.kt, Format.kt
  recording/   VoiceRecorder.kt, Outbox.kt
  ui/          RapportinoApp.kt (4 tabs + routes), Components.kt, Icons.kt, Intents.kt, theme/
  ui/screens/  Today, Record, Review, Customers/Customer, Schedule, Documents
app/src/test/  ModelTest.kt
```

## Rules carried over from CLAUDE.md
- Everything the мајстор sees lives in `strings.xml`. Macedonian uses formal Вие and the trade's words; never "AI" or "fully automatic".
- At most one follow-up question at a time.
- Audio stays in app-private storage (`allowBackup=false`); it is deleted after transcription once the backend exists.
- Big targets (≥ 56 dp), large type, high contrast: used outdoors, with gloves.

## Next
1. Backend endpoint (.NET) to receive voice notes from the outbox, run the pipeline, return the report JSON.
2. Replace SampleData with real reports, customers and schedule (Room database on the phone).
3. `values-mk/strings.xml`.
4. PDF export for quote / handover / warranty, with the signature.
