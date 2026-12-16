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
| Log in, registration | phone or email + password, stays logged in, log out (person icon on Today) | resetting a password is done on the review page |
| Today | record button, outbox count, the latest checked report from the server (debug build) | the report in release builds (no server set) |
| Recording | microphone recording (.m4a, mono 16 kHz) into app-private `files/outbox/<account>/`, uploaded by WorkManager when there is signal and deleted from the phone once the server has it; cancel = deleted | ticking the 4 items while you talk |
| Report check | the server's report; the answer and Correct go back to the server | answering by voice (typed for now) |
| Clients | pick or add a client before every recording, also without signal (kept in app-private `files/clients/<account>.json`, sent before the recordings); edit; totals from confirmed reports; Call and Map | deleting or merging clients |
| Schedule | week strip, map buttons, add-by-voice opens recording | the jobs; customer notifications (switch disabled) |
| Documents | Quote / Handover / Warranty tabs, finger signature | prices are samples; Save and PDF say "coming" |

## Layout
```
app/src/main/java/mk/rapportino/app/
  MainActivity.kt, AppViewModel.kt
  data/        Model.kt (mirrors pipeline/schema), SampleData.kt, Format.kt
  data/Session.kt  who is logged in on this phone
  data/CustomerStore.kt  the client list on this phone, merged with the server's
  data/Api.kt  the server calls (HttpURLConnection + org.json)
  recording/   VoiceRecorder.kt, Outbox.kt, Sender.kt (what goes out, in which order), UploadWorker.kt
  ui/          RapportinoApp.kt (4 tabs + routes), Components.kt, Icons.kt, Intents.kt, theme/
  ui/screens/  SignIn (log in + register), Today, Record, Review, CustomerScreens (list, pick, form, file), Schedule, Documents
app/src/test/  ModelTest.kt, ApiParseTest.kt, SessionTest.kt, CustomerStoreTest.kt (client list and sending)
```

## Rules carried over from CLAUDE.md
- Everything the мајстор sees lives in `strings.xml`. Macedonian uses formal Вие and the trade's words; never "AI" or "fully automatic".
- At most one follow-up question at a time.
- Audio stays in app-private storage (`allowBackup=false`); the server deletes it as soon as a transcript is saved.
- Big targets (≥ 56 dp), large type, high contrast: used outdoors, with gloves.

## Server
Debug builds talk to `pipeline/src/Rapportino.Api` (start it first; its README says where the dev log in is).
- Emulator: works as is (`http://10.0.2.2:5080` is the PC).
- Real phone over USB: `rapportino.apiUrl=http://localhost:5080` in `android/local.properties`, then `adb reverse tcp:5080 tcp:5080` each time the cable is plugged in.
- Real phone on the same Wi-Fi: add `rapportino.apiUrl=http://<PC's LAN IP>:5080` to `android/local.properties`, rebuild, and allow port 5080 in the Windows firewall.
- Release builds have no server set, so they show sample data and no log in.

## Next
1. One report per day from all that day's recordings (docs/APP_DESIGN.md, "Decided 16 Dec 2026"). Until then the phone shows only the newest report.
2. The schedule from real data.
3. `values-mk/strings.xml`.
4. PDF export for quote / handover / warranty, with the signature.
