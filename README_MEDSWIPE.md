# MedSwipe — Android Native Question Bank

Repository bootstrap for the MedSwipe Android MVP.

## Included data

- `data/question-bank/questions_verified.json`: 422 verified, quiz-eligible questions (updated 2026-11-29; was 344).
- `data/question-bank/questions_staging_223.json`: 223 complete-stem MCQs awaiting medical verification. Do not grade these or expose their answer keys. 78 of these IDs are now also in the verified bank (promoted); the app imports only their verified copy.
- `data/media/`: 37 image assets used by questions.
- `data/media_manifest.csv`: mapping from question IDs to media assets (20 references).
- `data/media_roles.json`: audited before/after-answer display phase for each media reference.
- `data/master_question_bank_422.xlsx`: latest audit master workbook (verification register, quiz-ready sheet, hold queue, media manifest, round audit sheets). This is not a runtime asset.
- `docs/audit/question-update-2026-11-29/`: round status, production exclusions, duplicate audit, summary and media manifest for the latest update.
- `docs/MedSwipe_Guideline_Pembuatan_Aplikasi.docx`: product and technical specification.
- `CLAUDE_IMPLEMENTATION_PROMPT.txt`: implementation brief for Claude Code.

## First implementation task

Open `CLAUDE_IMPLEMENTATION_PROMPT.txt` and give its full contents to Claude Code after the repository is connected. Claude must inspect the repository before creating or changing files.

## Data safety rules

- Only records marked `VERIFIED` and quiz-eligible may be graded or included in the normal quiz mode.
- Staging questions must have null answer key and explanations, and must not affect scoring/statistics.
- Keep question IDs and source-page metadata unchanged.
- Keep the repository private while source material and the question bank are being developed.
- Do not add the original source PDF to the Android runtime assets.

## Expected Android stack

Kotlin, Jetpack Compose, Material 3, Room, DataStore, Gradle. The app must work offline.
