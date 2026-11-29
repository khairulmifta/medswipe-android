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
EXPECTED = {"verified": 344, "staging": 223, "media": 37}


def main(data_dir: str) -> int:
    errors = []
    banks = {}
    for kind, name in (("verified", "questions_verified_344.json"), ("staging", "questions_staging_223.json")):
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
            if qid in all_ids:
                e.append(f"duplicate id (also in {all_ids[qid]})")
            all_ids[qid] = kind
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

    counts = {k: len(v["questions"]) for k, v in banks.items()}
    print(f"verified={counts['verified']} staging={counts['staging']} media_files={len(media_files)} media_refs={len(refs)}")
    for err in errors:
        print("ERROR", err)
    print("RESULT:", "VALID" if not errors else f"{len(errors)} error(s)")
    return 0 if not errors else 1


if __name__ == "__main__":
    sys.exit(main(sys.argv[1] if len(sys.argv) > 1 else os.path.join(os.path.dirname(__file__), "..", "data")))
