# MedSwipe v2 — Non-question-bank Improvements

Base source branch: `feature/medswipe-android-mvp`  
Implementation branch: `feature/medswipe-v2-implementation`

## Scope freeze
Question-bank updates are explicitly deferred until the four medical-verification workers return. Do not edit or replace:
- `data/question-bank/questions_verified.json` (was `questions_verified_344.json`; 422 questions since 2026-11-29)
- `data/question-bank/questions_staging_223.json`
- `data/master_question_bank_422.xlsx` (was `master_question_bank_803.xlsx`)
- question stems/options/keys/explanations/IDs
- duplicate policy (the user accepts repeated questions)

Implement UI, persistence, media display control, reference presentation, and backward-compatible support for future content metadata only.

## Source audit
The Android Kotlin/Compose project exists on `feature/medswipe-android-mvp`, not `main`. Start from that branch. Existing source uses Kotlin 2.1.0, Compose BOM 2024.12.01, Room v1, Material 3 Scaffold, JSON importer, and persistent `session_questions` / `answer_attempts` tables. Do not create a separate app.

## Requirements

### 1. Reading layout and rich content
- Question stem: justified.
- Main explanation: justified.
- Clinical-data interpretation: justified.
- Options A–E: left/start aligned.
- Add safe rich-content rendering for paragraphs and structured tables.
- Tables must render as actual cells with clear borders/header, readable wrapping and horizontal scroll when wide.
- Preserve old string-only JSON. If a table string cannot be parsed unambiguously, render it as text; do not fabricate cells.
- Support optional `highlight_terms: string[]`; exact phrase matches become bold. Missing field means no change. Do not edit the current question JSON to populate this yet.
- Support optional `clinical_data` with observed value, unit, reference range and explicit interpretation. Show only supplied ranges/values. Never invent normal values or interpret outside the supplied context.

### 2. Image roles
Current media records do not identify whether an image belongs before or after answer submission. Implement explicit media role/phase support.
- `QUESTION_STIMULUS`, `OPTION_SUPPORT`: before answer.
- `ANSWER_EXPLANATION`, `REFERENCE`: after answer.
- `UNCLASSIFIED`: hidden from normal quiz until classified.
- Tap image to open a larger view; handle missing media safely.
- Keep media local/offline.
A separate audited `media_roles.json` is allowed; do not change question JSON or guess media/question associations.

Initial media audit decisions from Master + source PDF:
- Before answer: IPD-000223 (FNAB), IPD-000353 (larva), IPD-000421 (OWL cell/FNAB), IPD-000492 (thyroid histology, three panels), IPD-000717 (FNAB), IPD-000776 (Auer rods), IPD-000788 (herpetic whitlow).
- After answer: IPD-000292 (SOFA table), IPD-000331 (OA/RA comparison table), IPD-000372 (adrenal cortex zones), IPD-000468 (Kellgren-Lawrence scale), IPD-000471 (gallbladder diagram), IPD-000476 (aplastic anemia criteria table), IPD-000527 (LDL/statin reference), IPD-000536 (Winterbottom sign reference).
These are media display decisions, not answer-key decisions. Keep an evidence note in the role manifest. If a filename/mediaRef does not match the mapping exactly, do not guess.

### 3. Navigation and action bar
- Add previous-question arrow in the quiz top bar; disabled on first question.
- Keep question map button.
- Moving back preserves answer/feedback and does not create an extra attempt.
- Bottom actions “SELESAI” and “LANJUT” should be equal-width, large touch targets and remain above Android system navigation bar in gesture and 3-button modes.
- Apply Material 3 / WindowInsets exactly once; avoid overlap and double padding.

### 4. Persistent section progress
Show progress per category based on unique question IDs ever answered in a NORMAL session:
- Never answered: no progress text.
- Partial: `x/total`.
- Complete: `total/total` and green section treatment.
- Staging and REVIEW_WRONG sessions do not count.
- Retrying an already answered question does not inflate the numerator.
- Counts survive force-close/restart.
- If more VERIFIED questions are imported later, denominator recalculates from currently playable questions; historical unique answers remain.
Use existing Room history (`quiz_sessions` + `session_questions`) if possible. Avoid a new static counter. Add migration only if necessary; never destructive-reset user data.

### 5. Category icons
Use consistent one-color outline icons, no emoji. Prefer Lucide (or local vector equivalents with a compatible license and no heavy runtime dependency):
CARDIO heart-pulse; PULMO wind/lungs; GASTRO stomach/pill; NEPHRO droplet/kidney; ENDO activity; HEME droplet; INFECT bug; RHEUM bone; ALLERGY shield; GERI user; OTHER book-open.
Keep labels visible and icons accessible.

### 6. Reference links
Parse existing references JSON and show citation title/organization/year with a “Buka Referensi” action. Open only safe http/https URLs via external browser/Custom Tabs/intent. No WebView requirement and no runtime network dependency.

### 7. Cross-question references
Do not rewrite bank content now. Add a validation/report mechanism that flags stems such as “sama seperti soal nomor 83” or similar cross-question references for future editorial resolution. Do not silently invent or rewrite their content.

## Acceptance tests
- Old 344 VERIFIED + 223 staging JSON import unchanged.
- Staging remains ungraded and excluded from statistics.
- Justified question/explanation and left-aligned options.
- Highlighting works with optional metadata and safely does nothing if absent.
- Structured tables and lab-data blocks render only with explicit data.
- Previous arrow works and persists answer state.
- Bottom buttons stay above system navigation.
- Before/after image roles are enforced; unclassified media is hidden.
- Image fullscreen view works.
- Category progress survives process death; only distinct normal-session question IDs count.
- Reference links open only safe web URLs.
- All tests, lint and assembleDebug pass.
