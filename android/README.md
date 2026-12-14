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
| Today | record button, outbox count, the latest checked report from the server (debug build) | the report in release builds (no server set) |
| Recording | microphone recording (.m4a, mono 16 kHz) into app-private `files/outbox/`, uploaded by WorkManager when there is signal and deleted from the phone once the server has it; cancel = deleted | ticking the 4 items while you talk |
| Report check | the server's report; the answer and Correct go back to the server | answering by voice |
| Customers | list, file with totals, Call (opens dialer), Map (opens maps) | the customers' data |
| Schedule | week strip, map buttons, add-by-voice opens recording | the jobs; customer notifications (switch disabled) |
| Documents | Quote / Handover / Warranty tabs, finger signature | prices are samples; Save and PDF say "coming" |

## Layout
```
app/src/main/java/mk/rapportino/app/
  MainActivity.kt, AppViewModel.kt
  data/        Model.kt (mirrors pipeline/schema), SampleData.kt, Format.kt
  data/Api.kt  the server calls (HttpURLConnection + org.json)
  recording/   VoiceRecorder.kt, Outbox.kt, UploadWorker.kt
  ui/          RapportinoApp.kt (4 tabs + routes), Components.kt, Icons.kt, Intents.kt, theme/
  ui/screens/  Today, Record, Review, Customers/Customer, Schedule, Documents
app/src/test/  ModelTest.kt, ApiParseTest.kt
```

## Rules carried over from CLAUDE.md
- Everything the мајстор sees lives in `strings.xml`. Macedonian uses formal Вие and the trade's words; never "AI" or "fully automatic".
- At most one follow-up question at a time.
- Audio stays in app-private storage (`allowBackup=false`); the server deletes it as soon as a transcript is saved.
- Big targets (≥ 56 dp), large type, high contrast: used outdoors, with gloves.

## Server
Debug builds talk to `pipeline/src/Rapportino.Api` (start it first, see its README) with the dev token.
- Emulator: works as is (`http://10.0.2.2:5080` is the PC).
- Real phone on the same Wi-Fi: add `rapportino.apiUrl=http://<PC's LAN IP>:5080` to `android/local.properties`, rebuild, and allow port 5080 in the Windows firewall.
- Release builds have no server set and show sample data.

## Next
1. Real customers and schedule built from confirmed reports (server + Room database on the phone) instead of SampleData.
2. `values-mk/strings.xml`.
3. PDF export for quote / handover / warranty, with the signature.
