# eval/ — test set and scoring (Python)

Measures whether a transcription engine + extraction prompt gets **hours, quantities and customer names** right.
Go/no-go before any trial (CLAUDE.md): at least **9 of 10** real test messages fully correct.

## Layout
```
cases/<case_id>/
  expected.json     checked extraction (schema v1), written/approved by a person
  transcript.txt    reference transcript, corrected by hand
  meta.json         {"synthetic", "consent", "message_date", "audio", "comment"}
  audio.*           ONLY with the electrician's OK; never committed (.gitignore)
runs/<engine>/      (git-ignored) one run per engine/prompt version
  <case_id>.json            extraction produced by the pipeline
  <case_id>.transcript.txt  that engine's raw transcript (for reading errors)
```
Name engine folders by what changed, e.g. `whisper-large-v3_prompt-v1`, `turboscribe_prompt-v1`.

`cases/example-001` is made up (`"synthetic": true`). It shows the layout and is excluded from the go/no-go count. Delete it once real cases exist.

## Run
```powershell
python -m venv .venv; .venv\Scripts\python -m pip install -r requirements.txt
```
```powershell
.venv\Scripts\python score.py -v
```
```powershell
.venv\Scripts\python -m unittest test_score
```
Exit code is 0 only if every engine scored is GO.

## What counts as correct
- **Customers:** same name after case/punctuation folding. "Петрески" for "Петровски" is wrong.
- **Hours:** exact per worker (to 0.01).
- **Quantities:** same number **and** same unit. Item wording may differ a little ("кабел ППЈ 3x2.5мм" ≈ "кабел ППЈ 3x2,5").
- A case passes only with zero errors: a dropped or invented job, worker or material fails it, and so does a prediction that breaks the schema.

## Privacy
Real messages hold customers' names and addresses. Add a case only with the electrician's OK (`"consent": true` in `meta.json`), and prefer keeping only the transcript and expected JSON, not the audio.
