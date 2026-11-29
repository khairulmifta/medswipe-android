# medswipe-android
Offline-first Android Internal Medicine Quiz App

MedSwipe is an offline Android app for practising Internal Medicine (Ilmu Penyakit Dalam) multiple-choice questions.
Built with Kotlin, Jetpack Compose + Material 3, Room, DataStore and Gradle. See `README_MEDSWIPE.md`
for the data package and `docs/MedSwipe_Guideline_Pembuatan_Aplikasi.docx` for the full specification.

## Layout

```
app/                         Android app (single module)
  src/main/java/com/medswipe/app/
    data/bank/               JSON models, validator, importer (idempotent, transactional)
    data/db/                 Room entities, DAOs, database
    data/repo/               QuizRepository: the only path from UI to data
    data/prefs/              DataStore settings (haptics, auto-next)
    ui/                      Compose screens + ViewModels
  src/test/                  JVM + Robolectric unit tests
data/                        Question bank source of truth (also packaged as APK assets)
tools/validate_question_bank.py   Stand-alone JSON/media validator (used in CI)
.github/workflows/android-ci.yml  Validate, test, lint, assembleDebug, upload APK
```

`data/` is used directly as the asset source (`question-bank/*.json`, `media/*`, `media_manifest.csv`);
`master_question_bank_422.xlsx` (audit workbook) is excluded from the APK.

## Data rules enforced in code

- Only `VERIFIED` questions from the verified bank are playable, graded, counted in statistics and used for review-wrong.
- `data/question-bank/questions_verified.json` holds the production bank: **422** VERIFIED questions (344 + 78 added on
  2026-11-29). 421 are playable; IPD-000536 stays out until its image is classified.
- `questions_staging_223.json` keeps all 223 staging records unchanged. 78 of them were promoted to VERIFIED: an ID in
  both files is imported only as the VERIFIED copy, and the validator accepts that only when
  `docs/audit/question-update-2026-11-29/Latest_Round_Status_223.csv` records it as `ADDED_TO_QUIZ_BANK` with the same key.
- The remaining 145 staging questions are imported with `correctOption`/explanations `null`, `isPlayable = false`.
  The "Soal Dalam Review" screen shows stem + options only and never grades. `source_answer_raw` is not imported.
- UNREADABLE, not-preview-eligible, or missing-required-media staging items are hidden from preview and shown only in the admin review list.
- IDs (`IPD-xxxxxx`) and source metadata are kept unchanged.

## Build

CI (GitHub Actions) builds on every push/PR and uploads `medswipe-debug-apk`.
Locally (JDK 17 + Android SDK 35):

```
./gradlew testDebugUnitTest lintDebug assembleDebug
```

The APK is written to `app/build/outputs/apk/debug/app-debug.apk`.

> The Gradle wrapper JAR (`gradle/wrapper/gradle-wrapper.jar`, `gradlew`, `gradlew.bat`) is not committed yet;
> CI generates it. Download the `gradle-wrapper` artifact from a CI run and commit it to enable `./gradlew` locally.

## v2 presentation, media and progress rules

- Question stem, explanation and clinical-data text are justified; options A–E stay start-aligned.
- Optional bank fields `highlight_terms`, `content_blocks` (with explicit `display_phase`) and `clinical_data`
  are rendered when present and ignored when absent. Unambiguous Markdown pipe tables become real cells;
  anything else is shown as the original text. Parsing rules live in `data/content/ContentRules.kt`.
- Media timing comes only from `data/media_roles.json` (exact `question_id` + `media_ref` + `filename`,
  `verified_role: true`). `QUESTION_STIMULUS`/`OPTION_SUPPORT` → before answer; `ANSWER_EXPLANATION`/`REFERENCE`
  → after answer. Unmapped, unclassified or inconsistent media is hidden, and a verified question whose required
  media is not audited is not playable (currently IPD-000536).
- Category progress = distinct question IDs answered in NORMAL sessions, read from Room history.
- Room v1 → v2 is an additive migration (`MIGRATION_1_2`); no destructive fallback.
- `tools/report_cross_question_refs.py` writes `docs/reports/cross_question_references.{csv,md}`: stems or options
  that depend on another question (e.g. "Sama seperti soal no. 83"). Read-only; nothing is rewritten.
