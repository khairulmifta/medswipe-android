# MedSwipe v2 — UI, Navigation, Progress, and Media Specification

Status: implementation specification  
Scope: non-question-bank improvements only  
Target stack: Kotlin, Jetpack Compose, Material 3, Room, DataStore  
Rule: do not modify or replace the current question JSON while the four verification workers are still preparing additions.

## 0. Repository audit and implementation constraint

The current GitHub repository contains project documentation, the master XLSX, two question-bank JSON files, media assets, and a media manifest. At the time this specification was prepared, the repository tree does **not** contain an Android application source tree (`app/`), Gradle wrapper/build files, or an Android CI workflow. The user supplied an `app-debug.apk` in chat, but an APK is a compiled artifact and is not a substitute for the Kotlin source project.

Before coding:
1. Inspect the connected repository and all branches for an existing Android source project.
2. If source exists in another branch/repository, identify it and work from that source; do not create a disconnected second application.
3. If no source is available, report this blocker clearly and ask for the Android Studio/Claude Code project source or repository location. Do not claim to have implemented or built the app from the APK alone.
4. Never overwrite `main`. Work on a feature branch and open a PR.

## 1. Explicitly deferred

Do not update, rewrite, append, reorder, renumber, deduplicate, or replace:
- `questions_verified_344.json`
- `questions_staging_223.json`
- the master XLSX
- question IDs or question content
- media-to-question associations unless a verified media-role audit is provided

The four verification workers are preparing additional VERIFIED questions. The Master session will provide a new, versioned data package later. Implement backward-compatible UI/data support now, with all new question metadata optional and nullable.

Duplicates are acceptable in the current project. Do not remove or merge them.

## 2. Question reading and rich content presentation

### 2.1 Text alignment
- Question stem: justified alignment.
- Main explanation: justified alignment.
- Clinical-data interpretation text: justified alignment.
- Options A–E: start/left alignment for easy scanning.
- Labels, chips, numbers, and compact metadata: normal alignment.
- Use Compose `TextAlign.Justify` where supported. Preserve normal paragraph behavior for explicit hard line breaks and short labels.

### 2.2 Bold important keywords
Prepare renderer support for optional per-question `highlight_terms: List<String>`.
- Bold only exact phrases supplied in `highlight_terms`.
- Case-insensitive matching is acceptable; preserve original letter casing.
- Do not bold every occurrence of generic words or alter original question meaning.
- Handle overlapping terms deterministically (prefer the longest exact match).
- Do not alter current JSON merely to populate this field. Empty or absent field means render ordinary text.
- Add tests for punctuation, repeated terms, overlapping terms, and Indonesian characters.

### 2.3 Real tables, not plain string blocks
Prepare backward-compatible rich-content support:
- Optional `content_blocks` for question/explanation sections.
- Supported block types initially: `paragraph`, `table`, and `image`.
- Table fields: `caption?`, `headers: List<String>`, `rows: List<List<String>>`.
- Validate consistent row cell counts. If malformed, show a readable fallback instead of crashing.
- Compose table UI must have visible cell borders/dividers, distinct header treatment, readable spacing, and horizontal scrolling for wide tables.
- Keep long cell content readable and allow wrapping.
- Do not fabricate missing cells, values, normal ranges, or table entries.
- Keep the existing string field as a backward-compatible fallback. If the current source string contains a recognizable Markdown table, it may be rendered as a table only when parsing is unambiguous; otherwise preserve it as text.
- Do not convert an image of a table into invented editable cells. Display the original image with zoom unless a trustworthy structured table source is available.

### 2.4 Lab values and normal ranges
Prepare an optional `clinical_data` block for future data:
- `parameter`
- `observed_value`
- `unit`
- `reference_range`
- `interpretation` (NORMAL / LOW / HIGH / ABNORMAL / NOT_SPECIFIED)
- `reference_note?`

Display this as a clear “Interpretasi Data Klinis” table in the explanation, but only when actual data is supplied. Never invent values or normal ranges. Ranges are dependent on age, sex, pregnancy, lab method, units, and clinical context; do not apply a universal range unless the question/reference explicitly supports it.

## 3. Image display roles — important

The current `data/media_manifest.csv` contains question ID, media reference, filename, package path, source page, required/available flags, and description. It does not currently define whether each image belongs to the question stem or answer explanation.

Add optional manifest/schema fields (without guessing existing rows):
- `role`: QUESTION_STIMULUS | OPTION_SUPPORT | ANSWER_EXPLANATION | REFERENCE | UNCLASSIFIED
- `display_phase`: BEFORE_ANSWER | AFTER_ANSWER | BOTH | HIDDEN_UNTIL_CLASSIFIED
- `verified_role`: boolean
- `role_evidence`: source page/visual audit note

Rendering rules:
- QUESTION_STIMULUS and OPTION_SUPPORT may appear before answer submission.
- ANSWER_EXPLANATION appears only after submission.
- REFERENCE appears in the explanation/reference area.
- UNCLASSIFIED or unverified role must not be exposed before answering. Put it in an internal review fallback or hide it from the quiz.
- Do not infer role from filename alone.
- Do not expose an answer image before a learner submits an answer.
- Provide tap-to-zoom/full-screen viewing, appropriate content description, and graceful handling of missing files.
- Keep media local/offline; no network download at runtime.

Do not modify current media associations or make role guesses while question updates are deferred. Build the renderer and validation support so a later audited manifest can be imported safely.

## 4. Quiz navigation

### 4.1 Top bar
Add a top app bar on the quiz screen with:
- Back-to-previous-question button (left arrow), disabled on first question.
- Current position, e.g. `12 / 30`.
- Question map button.

Behavior:
- Previous question works without opening the map.
- Returning to a previous question preserves its selected answer and feedback state.
- Moving backward must not create a duplicate answer attempt or erase existing history.
- Do not silently reshuffle the session question order.
- The current session order and position must survive app restart.

### 4.2 Bottom action bar
Provide two large, clearly separated actions:
- `SELESAI`
- `LANJUT`

Requirements:
- Both buttons have comfortable touch targets, adequate width, contrast, and spacing.
- They must remain fully visible above Android's system navigation area on gesture and three-button navigation modes.
- Inspect the existing Scaffold and Material 3 component inset behavior before adding modifiers.
- Apply inset handling once; avoid both overlap and double padding.
- Respect IME visibility if any screen includes editable input.
- Ensure the final question behavior is explicit: `LANJUT` should not silently go out of range; `SELESAI` opens the result/confirmation flow according to the existing UX.

## 5. Persistent progress for each category/subcategory

Progress must represent distinct questions answered at least once, not the number of answer attempts.

For each category and subcategory:
- Never answered: show no progress label.
- Partially answered: show `answeredUnique / totalEligible`, e.g. `5/20`.
- Fully answered: show `20/20` and mark the section green.
- Remain correct after process death, force close, or device restart.
- Review/retry attempts must not increase the unique-question numerator if the question was already answered.
- Denominator is the number of unique playable VERIFIED questions currently assigned to that section in the normal quiz pool.
- Staging questions never count.
- If the eligible bank later grows, recompute the denominator. A former `20/20` may become `20/25` after five new verified questions are imported.
- If a question changes category, recalculate from question IDs rather than retaining stale static counters.

Implementation:
- Use Room as source of truth; do not store only a transient Compose state or static DataStore counter.
- Query distinct `question_id` values with at least one completed normal-quiz attempt, grouped by category/subcategory.
- Preserve existing attempt history and session progress.
- Add database migration if schema changes. Never destructive-reset the DB to add this feature.
- If current schema already supports the required state, reuse it rather than duplicating storage.
- Add tests for partial progress, complete progress, repeated attempts, restart/reopen, adding new questions, and category changes.

## 6. Category icons

Use a consistent, monochrome outline icon set. Preferred source: Lucide icons (ISC license). Use vector assets where practical; do not use emoji.

Suggested semantic mapping:
- CARDIO: heart-pulse
- PULMO: wind
- GASTRO: pill or activity
- NEPHRO: droplets
- ENDO: activity
- HEME: droplet
- INFECT: bug
- RHEUM: bone
- ALLERGY: shield-check
- GERI: user-round
- OTHER: book-open

Requirements:
- Same visual style, stroke weight, baseline, and optical size.
- One-color treatment using the app theme.
- Add the Lucide ISC license notice in the repository if assets/package are used.
- Icons are decorative aids; category names remain visible and accessible.
- Do not invent emoji substitutes.

## 7. Reference links in explanations

- Render available HTTPS/DOI URLs as a compact “Buka Referensi” link/button below the explanation.
- Open via Android browser/Custom Tabs or standard ACTION_VIEW; no embedded WebView is required.
- Validate URL scheme; reject javascript:, file:, intent: or malformed URL values.
- If several references exist, show title, organization/author, year (if present), and an individual link.
- If no URL exists, show citation text without a fake link.
- App must remain usable offline; the link simply opens externally when a connection is available.
- Do not download or call external APIs during quiz runtime.

## 8. Architecture, compatibility, and persistence

- Follow the existing project architecture; do not introduce a second architecture.
- Keep UI, ViewModel, repository, and Room/database concerns separated.
- Preserve the current 344 VERIFIED / 223 staging data behavior unchanged during this task.
- Any new fields must be optional with safe defaults for old JSON.
- Importer must remain idempotent.
- Never clear Room tables or user progress during data import.
- Do not hardcode question IDs in UI.
- Keep the core app fully offline.
- Do not commit signing keys, passwords, tokens, or secrets.

## 9. Test and acceptance checklist

Before PR:
1. Existing verified quiz flow still works.
2. Existing staging restrictions remain intact.
3. Question and explanation render justified; options render start-aligned.
4. Highlight terms render bold without corrupting punctuation/spacing.
5. Structured table renders correctly; wide table scrolls horizontally.
6. Missing/malformed table metadata falls back safely.
7. Previous-question arrow works and preserves answer state.
8. Bottom actions are not obscured by navigation bar in gesture and three-button modes.
9. Image-role rules prevent answer images appearing before submission.
10. Images open in zoom/fullscreen and missing images do not crash.
11. Section progress shows blank, x/total, or total/total as specified.
12. Progress survives force-close/restart.
13. Repeat attempts do not inflate unique progress.
14. Adding future verified questions changes denominator without erasing history.
15. Reference links open safely and do not block offline quiz use.
16. No emoji category icons; all icons have consistent one-color style.
17. Unit tests, lint, and Gradle build pass.

## 10. Delivery requirements

- Work only on branch `feature/medswipe-v2-ui-progress-media`.
- Do not modify question-bank JSON or master XLSX in this task.
- Keep changes scoped to source code, tests, icon assets/licenses, and this documentation.
- Open a Pull Request to `main`; do not merge automatically.
- Report files changed, migrations, tests run, build result, and unresolved blockers.
- Do not claim build success unless Gradle build actually ran and passed.
