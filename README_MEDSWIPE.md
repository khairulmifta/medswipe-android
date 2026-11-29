# MedSwipe — Android Native Question Bank

Repository bootstrap for the MedSwipe Android MVP.

## Included data

- `data/question-bank/questions_verified_344.json`: 344 verified, quiz-eligible questions.
- `data/question-bank/questions_staging_223.json`: 223 complete-stem MCQs awaiting medical verification. Do not grade these or expose their answer keys.
- `data/media/`: 37 image assets used by questions.
- `data/media_manifest.csv`: mapping from question IDs to media assets.
- `data/master_question_bank_803.xlsx`: audit master for all 803 extracted records. This is not a runtime asset.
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
