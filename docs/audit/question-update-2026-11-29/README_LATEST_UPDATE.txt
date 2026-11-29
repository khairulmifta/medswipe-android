MEDSWIPE — LATEST QUESTION UPDATE
Date: 29 November 2026

WHAT IS INCLUDED
- MedSwipe_Quiz_Ready_Final_422.json: complete production bank (344 previous questions + 78 newly approved questions).
- MedSwipe_Quiz_Ready_New_78.json: only the 78 new quiz-ready questions, with Master QC exclusions documented in metadata.
- MedSwipe_Bank_Soal_Master_Updated_422.xlsx: updated master workbook, including the latest verification register, final quiz-ready sheet, hold queue, media manifest, and round-specific audit sheets.
- Latest_Round_Status_223.csv: consolidated status/disposition for every one of the 223 questions assigned to the four workers.
- Latest_Production_Exclusions.csv: six worker-VERIFIED records not admitted to the production quiz bank, with reasons.
- Latest_Question_Duplicate_Audit.csv: exact duplicates, near-duplicate candidates, and the cross-bank answer conflict.
- Final_Media_Manifest_Updated.csv: existing media manifest plus three assets linked to new questions.
- Latest_Media_Role_Additions.json: three role/display-phase entries to merge into the app's existing data/media_roles.json.
- media/: 37 media assets from the current import package, including the three new question-linked assets.
- worker_source/: the four original worker ZIPs supplied for this round.

ROUND RESULTS
All 223 assigned records have a final worker status:
- VERIFIED: 84
- AMBIGUOUS: 101
- SOURCE_CONFLICT: 33
- UNREADABLE: 5
- NEEDS_REVIEW remaining: 0

The worker JSON files contain 83 VERIFIED items. One additional medically VERIFIED item (IPD-000175) is present in the worker workbook but was not exported to quiz JSON because option E is literally "Lupa". It is therefore not quiz-ready.

MASTER QC AND PRODUCTION DECISION
- Prior production bank: 344 questions.
- New app-ready additions: 78.
- Updated production bank: 422 questions.
- Six worker-VERIFIED records were excluded from the new bank:
  * IPD-000009: required media B01-M001 is missing from the supplied media archive.
  * IPD-000026: exact duplicate of IPD-000024; retain IPD-000024.
  * IPD-000027: exact duplicate of IPD-000025; retain IPD-000025.
  * IPD-000175: source option E is "Lupa"; replace with a valid distractor before quiz use.
  * IPD-000237: answer conflict with existing IPD-000471 (Kolangitis versus Kolesistitis); requires adjudication before use.
  * IPD-000749: exact duplicate of IPD-000224; retain IPD-000224.
- Thirty-six near-duplicate pairs were flagged for inspection but retained. They were not automatically merged because they are not exact duplicates and repeated questions are allowed in the app.
- The duplicate audit contains 40 rows: 3 exact-duplicate decisions, 36 near-duplicate candidates, and 1 cross-bank answer conflict.

NEW MEDIA DISPLAY PHASES
- IPD-000414 — hypertension classification chart: ANSWER_EXPLANATION / AFTER_ANSWER.
- IPD-000472 — GerdQ form: ANSWER_EXPLANATION / AFTER_ANSWER.
- IPD-000561 — Gottron's papules image: QUESTION_STIMULUS / BEFORE_ANSWER.
All three files are present in the 37-asset media folder.

QC SCOPE AND LIMITATIONS
The Master consolidation checked schema completeness, A-E options, answer-key presence, explanation/reference fields, question-ID uniqueness, exact duplicates, near-duplicate candidates, missing required media, media availability, and conflicts against the existing 344-question production bank. Clinical verification statuses and rationale were supplied by the four worker outputs; this consolidation is not a new independent clinical peer review of every question. Ambiguous, source-conflict, and unreadable items remain out of the production JSON.

APP INTEGRATION NOTE
Use MedSwipe_Quiz_Ready_Final_422.json as the full updated production bank, or MedSwipe_Quiz_Ready_New_78.json to merge only the additions into an existing 344-question bank. Merge Latest_Media_Role_Additions.json into the app's current data/media_roles.json before enabling the three new media associations. Keep IPD-000009, IPD-000175, and IPD-000237 excluded until their specific issues are resolved. Do not expose unclassified media.
