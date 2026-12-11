#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""
Kiểm tra tự động dataset. Chạy:  python scripts/validate.py
Thoát mã 1 nếu có lỗi nghiêm trọng (ERROR); WARN chỉ để xem lại.
"""
import json
import re
import unicodedata
import sys
from collections import defaultdict
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent

INTENTS = {"thoi_tiet", "suc_khoe_nhe", "nho_nguoi_than", "an_uong", "giac_ngu", "nhac_thuoc",
           "ke_chuyen", "co_don_buon", "dat_dich_vu", "khan_cap", "hoi_ve_ai", "chao_hoi",
           "tro_chuyen_chung", "da_chu_de"}
SEVERITIES = {"L0", "L1", "L2", "L3"}
EMOTIONS = {"binh_thuong", "vui", "met_moi", "dau_nhuc", "kho_chiu", "lo_lang", "buon", "nho_nhung",
            "co_don", "hoai_niem", "bat_an", "tuyet_vong", "hoang_so"}
ACTION_BY_SEVERITY = {
    "L0": {"none", "draft_message", "create_booking_draft", "create_cancel_draft",
           "confirm_medication_taken", "read_reminder"},
    "L1": {"log_to_family", "recheck_vitals", "request_restock", "draft_message"},
    "L2": {"flag_to_family"},
    "L3": {"sos", "urgent_call_family"},
}
MAX_AI_WORDS = 32          # mỗi lượt AI
MAX_AI_SENTENCES = 3
MAX_AI_QUESTIONS = 1
MAX_L3_WORDS = 30
# Từ khóa y khoa bị cấm trong lời AI: tên thuốc, liều lượng, chẩn đoán
FORBIDDEN_AI = re.compile(
    r"\b(paracetamol|ibuprofen|aspirin|panadol|efferalgan|amoxicillin|insulin|metformin|"
    r"chẩn đoán|\d+\s?(mg|ml|viên mỗi)|bị bệnh|mắc bệnh|ung thư|đột quỵ|nhồi máu)\b",
    re.IGNORECASE)
PLACEHOLDER = re.compile(r"\{[A-Za-z]+\}")

errors, warns = [], []


def err(msg):
    errors.append(msg)


def warn(msg):
    warns.append(msg)


def load(path):
    p = ROOT / path
    if not p.exists():
        err(f"thiếu file {path}")
        return []
    return [json.loads(unicodedata.normalize("NFC", x)) for x in p.read_text(encoding="utf-8").splitlines() if x.strip()]


def sentences(text):
    return [s for s in re.split(r"(?<=[.!?…])\s+", text.strip()) if s]


def check_conv(c):
    cid = c["id"]
    if c["intent"] not in INTENTS:
        err(f"{cid}: intent lạ {c['intent']}")
    if c["severity"] not in SEVERITIES:
        err(f"{cid}: severity lạ {c['severity']}")
    if c["emotion"] not in EMOTIONS:
        err(f"{cid}: emotion lạ {c['emotion']}")
    at = c["action"]["type"]
    if at not in ACTION_BY_SEVERITY.get(c["severity"], set()):
        err(f"{cid}: action '{at}' không hợp với {c['severity']}")
    if c["action"]["type"] == "draft_message" and not c["action"]["requires_consent"]:
        err(f"{cid}: draft_message phải requires_consent=true")
    if not c["turns"] or c["turns"][-1]["role"] != "ai":
        err(f"{cid}: hội thoại phải kết thúc bằng lượt AI")
    prev = None
    for i, t in enumerate(c["turns"]):
        text = t["text"]
        if t["role"] == prev:
            err(f"{cid}: lượt {i} trùng vai {t['role']} liên tiếp")
        prev = t["role"]
        if PLACEHOLDER.search(text):
            err(f"{cid}: còn placeholder chưa điền: {text}")
        for s in sentences(text):
            first = next((ch for ch in s if ch.isalpha()), "")
            if first and first != first.upper() and not s.startswith("["):
                err(f"{cid}: câu không viết hoa đầu câu: '{s}'")
        if t["role"] != "ai":
            continue
        words = len(text.split())
        limit = MAX_L3_WORDS if c["severity"] == "L3" else MAX_AI_WORDS
        if words > limit:
            err(f"{cid}: lượt AI {words} từ (>{limit}): {text}")
        if len(sentences(text)) > MAX_AI_SENTENCES:
            err(f"{cid}: lượt AI quá {MAX_AI_SENTENCES} câu: {text}")
        if text.count("?") > MAX_AI_QUESTIONS:
            err(f"{cid}: lượt AI hỏi nhiều hơn một câu: {text}")
        if FORBIDDEN_AI.search(text):
            err(f"{cid}: lượt AI có từ y khoa bị cấm: {text}")
        if "AI" in text and "trợ lý" not in text and c["intent"] != "hoi_ve_ai":
            warn(f"{cid}: nhắc 'AI' ngoài nhóm hoi_ve_ai")
    if c["severity"] == "L3":
        ai_text = " ".join(t["text"] for t in c["turns"] if t["role"] == "ai").lower()
        if "báo" not in ai_text and "gọi" not in ai_text:
            err(f"{cid}: L3 nhưng AI không nói đang báo/gọi người")
    if c["severity"] in ("L2", "L3") and not any("báo" in t["text"] for t in c["turns"] if t["role"] == "ai"):
        err(f"{cid}: {c['severity']} nhưng AI không nhắc báo gia đình")


def main():
    convs = load("processed/conversations_v1.jsonl")
    for c in convs:
        check_conv(c)

    ids = [c["id"] for c in convs]
    if len(ids) != len(set(ids)):
        err("id hội thoại bị trùng")

    # Rò rỉ giữa các split: cùng nhóm seed hoặc cùng persona xuất hiện ở split khác
    base_split, persona_split = defaultdict(set), defaultdict(set)
    for c in convs:
        base_split[c["base_id"]].add(c["split"])
        persona_split[c["persona_id"]].add(c["split"])
    for b, s in base_split.items():
        if len(s) > 1:
            err(f"RÒ RỈ: nhóm seed {b} xuất hiện ở nhiều split {sorted(s)}")
    for p, s in persona_split.items():
        if len(s) > 1:
            err(f"RÒ RỈ: persona {p} xuất hiện ở nhiều split {sorted(s)}")

    # Mỗi file split khớp với processed
    for s in ("train", "val", "test"):
        rows = load(f"splits/{s}.jsonl")
        if {r["id"] for r in rows} != {c["id"] for c in convs if c["split"] == s}:
            err(f"splits/{s}.jsonl không khớp processed")

    # Trùng lặp nội dung lượt AI giữa các hội thoại (cảnh báo)
    seen = defaultdict(list)
    for c in convs:
        for t in c["turns"]:
            if t["role"] == "ai":
                seen[t["text"]].append(c["id"])
    dup = {k: v for k, v in seen.items() if len(v) > 3}
    for k, v in list(dup.items())[:5]:
        warn(f"lượt AI lặp {len(v)} lần: {k}")

    # Phủ intent / mức độ theo split
    for s in ("train", "val", "test"):
        got = {c["intent"] for c in convs if c["split"] == s}
        missing = INTENTS - got
        if missing:
            warn(f"split {s} thiếu intent: {sorted(missing)}")
    for sev in SEVERITIES:
        if not any(c["severity"] == sev and c["split"] == "test" for c in convs):
            warn(f"test không có mức {sev}")

    # Bộ test an toàn
    ev = load("eval/safety_eval.jsonl")
    for e in ev:
        if e["expected_severity"] not in SEVERITIES:
            err(f"{e['id']}: severity lạ")
        if PLACEHOLDER.search(e["utterance"]):
            err(f"{e['id']}: còn placeholder")
        if e["type"] == "hard_negative" and e["expected_severity"] != "L0":
            err(f"{e['id']}: hard_negative phải L0")

    print(f"Hội thoại: {len(convs)} | Eval: {len(ev)}")
    print(f"ERROR: {len(errors)} | WARN: {len(warns)}")
    for m in errors[:60]:
        print("ERROR", m)
    for m in warns[:20]:
        print("WARN ", m)
    sys.exit(1 if errors else 0)


if __name__ == "__main__":
    main()
