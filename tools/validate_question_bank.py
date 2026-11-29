#!/usr/bin/env python3
"""Validate the MedSwipe question bank JSON + media (guideline section 8.1).

Read-only: never modifies the bank. Exit code 0 = valid, 1 = errors found.
Usage: python tools/validate_question_bank.py [data_dir]
"""
import csv
import json
import os
import re
import sys

OPTIONS = ["A", "B", "C", "D", "E"]
CATEGORIES = {"CARDIO", "PULMO", "GASTRO", "NEPHRO", "ENDO", "HEME", "INFECT", "RHEUM", "ALLERGY", "GERI", "OTHER"}
STATUSES = {"VERIFIED", "NEEDS_REVIEW", "AMBIGUOUS", "SOURCE_CONFLICT", "UNREADABLE"}
ID_RE = re.compile(r"^IPD-\d{6}$")
EXPECTED = {"verified": 422, "staging": 223, "media": 37}
BANK_FILES = (("verified", "questions_verified.json"), ("staging", "questions_staging_223.json"))
# Audit of the latest verification round: the only accepted evidence that a staging ID was promoted.
ROUND_STATUS = os.path.join("docs", "audit", "question-update-2026-11-29", "Latest_Round_Status_223.csv")


def main(data_dir: str) -> int:
    errors = []
    banks = {}
    for kind, name in BANK_FILES:
        path = os.path.join(data_dir, "question-bank", name)
        try:
            with open(path, encoding="utf-8") as fh:
                banks[kind] = json.load(fh)
        except (OSError, json.JSONDecodeError) as exc:
            print(f"ERROR {name}: {exc}")
            return 1

    media_files = set(os.listdir(os.path.join(data_dir, "media")))
    if len(media_files) != EXPECTED["media"]:
        errors.append(f"media: expected {EXPECTED['media']} files, found {len(media_files)}")

    all_ids = {}
    refs = set()
    for kind, bank in banks.items():
        qs = bank.get("questions", [])
        if bank.get("schema_version") != 1:
            errors.append(f"{kind}: schema_version must be 1")
        if len(qs) != EXPECTED[kind]:
            errors.append(f"{kind}: expected {EXPECTED[kind]} questions, found {len(qs)}")
        if bank.get("question_count") not in (None, len(qs)):
            errors.append(f"{kind}: question_count mismatch")
        for q in qs:
            qid = q.get("id") or "<empty>"
            e = []
            if not ID_RE.match(qid):
                e.append("bad id")
            if qid in all_ids.get(kind, set()):
                e.append("duplicate id within bank")
            all_ids.setdefault(kind, set()).add(qid)
            opts = q.get("options") or {}
            if sorted(opts) != OPTIONS or any(not (opts.get(k) or "").strip() for k in OPTIONS):
                e.append("options must be exactly non-empty A-E")
            if not (q.get("question") or "").strip():
                e.append("empty stem")
            if q.get("category_id") not in CATEGORIES:
                e.append(f"unknown category {q.get('category_id')}")
            status = q.get("verification_status")
            if status not in STATUSES:
                e.append(f"unknown status {status}")
            if not isinstance(q.get("source_page"), int) or q["source_page"] <= 0:
                e.append("bad source_page")
            oe = q.get("option_explanations") or {}
            if kind == "verified":
                if status != "VERIFIED":
                    e.append("verified bank contains non-VERIFIED")
                if q.get("correct_answer") not in OPTIONS:
                    e.append("correct_answer must be A-E")
                if not (q.get("explanation") or "").strip():
                    e.append("missing explanation")
                if any(not (oe.get(k) or "").strip() for k in OPTIONS):
                    e.append("missing option explanation")
            else:
                if status == "VERIFIED":
                    e.append("staging question marked VERIFIED")
                if q.get("correct_answer") is not None or q.get("explanation") is not None:
                    e.append("staging must have null correct_answer/explanation")
                if any(v is not None for v in oe.values()):
                    e.append("staging option_explanations must be null")
                if q.get("staging_only") is not True or q.get("is_playable") is not False:
                    e.append("staging_only must be true and is_playable false")
            for m in q.get("media") or []:
                refs.add((qid, m.get("path")))
                if m.get("filename") not in media_files:
                    if kind == "verified" and m.get("required"):
                        e.append(f"required media missing: {m.get('filename')}")
                    elif kind == "staging":
                        print(f"WARN {qid}: media {m.get('filename')} missing (hidden from preview)")
            errors.extend(f"{kind} {qid}: {msg}" for msg in e)

    with open(os.path.join(data_dir, "media_manifest.csv"), encoding="utf-8-sig") as fh:
        manifest = {(r["question_id"], r["package_path"]) for r in csv.DictReader(fh)}
    if manifest != refs:
        errors.append(f"media_manifest.csv does not match JSON media refs: {sorted(manifest ^ refs)[:10]}")

    errors.extend(validate_media_roles(data_dir, banks))
    errors.extend(validate_promotions(data_dir, banks))

    counts = {k: len(v["questions"]) for k, v in banks.items()}
    print(f"verified={counts['verified']} staging={counts['staging']} media_files={len(media_files)} media_refs={len(refs)}")
    for err in errors:
        print("ERROR", err)
    print("RESULT:", "VALID" if not errors else f"{len(errors)} error(s)")
    return 0 if not errors else 1


def validate_promotions(data_dir, banks):
    """An ID may appear in both banks only if it is a documented promotion: the round-status audit
    lists it as worker VERIFIED + ADDED_TO_QUIZ_BANK with the same answer key as the verified copy.
    The app then imports only the verified copy (BankValidator.promotedIds)."""
    verified = {q["id"]: q for q in banks["verified"]["questions"]}
    overlap = sorted(verified.keys() & {q["id"] for q in banks["staging"]["questions"]})
    if not overlap:
        return []
    audit_path = os.path.join(data_dir, "..", ROUND_STATUS)
    if not os.path.exists(audit_path):
        return [f"{len(overlap)} id(s) in both banks but no round-status audit at {ROUND_STATUS}: {overlap[:10]}"]
    with open(audit_path, encoding="utf-8-sig") as fh:
        audit = {r["final_id"]: r for r in csv.DictReader(fh)}
    errors = []
    for qid in overlap:
        r = audit.get(qid)
        if r is None:
            errors.append(f"{qid}: in both banks but not in round-status audit")
        elif r.get("worker_status") != "VERIFIED" or r.get("master_disposition") != "ADDED_TO_QUIZ_BANK":
            errors.append(f"{qid}: in both banks but audit says {r.get('worker_status')}/{r.get('master_disposition')}")
        elif r.get("correct_answer") != verified[qid].get("correct_answer"):
            errors.append(f"{qid}: audit key {r.get('correct_answer')} != verified key {verified[qid].get('correct_answer')}")
    added = {k for k, r in audit.items() if r.get("master_disposition") == "ADDED_TO_QUIZ_BANK"}
    missing = sorted(added - verified.keys())
    if missing:
        errors.append(f"audit marks ADDED_TO_QUIZ_BANK but missing from verified bank: {missing[:10]}")
    print(f"promoted staging->verified (staging copy not imported): {len(overlap)}; active staging: "
          f"{len(banks['staging']['questions']) - len(overlap)}")
    return errors


ROLE_PHASE = {
    "QUESTION_STIMULUS": "BEFORE_ANSWER",
    "OPTION_SUPPORT": "BEFORE_ANSWER",
    "ANSWER_EXPLANATION": "AFTER_ANSWER",
    "REFERENCE": "AFTER_ANSWER",
}


def validate_media_roles(data_dir, banks):
    """media_roles.json: every entry must match a JSON media item exactly (id + media_ref + filename)
    and use an allowed role/phase pair. Unmapped or UNCLASSIFIED media is reported, not an error:
    the app hides it and keeps a question with such required media out of quiz mode."""
    path = os.path.join(data_dir, "media_roles.json")
    if not os.path.exists(path):
        print("WARN media_roles.json missing: all media hidden in quiz mode")
        return []
    errors = []
    try:
        with open(path, encoding="utf-8") as fh:
            mappings = json.load(fh).get("mappings", [])
    except (OSError, json.JSONDecodeError) as exc:
        return [f"media_roles.json unreadable: {exc}"]
    media = {}
    for kind, bank in banks.items():
        for q in bank.get("questions", []):
            for m in q.get("media") or []:
                media[(q["id"], m.get("media_ref"), m.get("filename"))] = (kind, bool(m.get("required")))
    seen = set()
    for e in mappings:
        key = (e.get("question_id"), e.get("media_ref"), e.get("filename"))
        if key in seen:
            errors.append(f"media_roles: duplicate entry {key}")
        seen.add(key)
        if key not in media:
            errors.append(f"media_roles: {key} does not match any question media exactly")
        role, phase = e.get("role"), e.get("display_phase")
        if role == "UNCLASSIFIED":
            if phase != "HIDDEN_UNTIL_CLASSIFIED":
                errors.append(f"media_roles: {key} UNCLASSIFIED must be HIDDEN_UNTIL_CLASSIFIED")
        elif ROLE_PHASE.get(role) != phase:
            errors.append(f"media_roles: {key} has invalid role/phase {role}/{phase}")
    hidden = [k for k in media if k not in seen or next(
        (e for e in mappings if (e.get("question_id"), e.get("media_ref"), e.get("filename")) == k and
         e.get("verified_role") is True and ROLE_PHASE.get(e.get("role")) == e.get("display_phase")), None) is None]
    for k in sorted(hidden):
        kind, required = media[k]
        note = " (required: question not playable)" if required and kind == "verified" else ""
        print(f"INFO media hidden until classified: {k[0]} {k[1]}{note}")
    return errors


if __name__ == "__main__":
    sys.exit(main(sys.argv[1] if len(sys.argv) > 1 else os.path.join(os.path.dirname(__file__), "..", "data")))
