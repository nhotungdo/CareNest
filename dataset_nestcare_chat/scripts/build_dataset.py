#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""
Mở rộng bộ seed (raw/seed_manual_v1.jsonl) thành dataset hoàn chỉnh.

Chạy từ bất kỳ đâu:  python scripts/build_dataset.py
Sinh ra:
  processed/conversations_v1.jsonl   toàn bộ hội thoại đã mở rộng theo persona
  splits/{train,val,test}.jsonl      chia theo NHÓM seed + persona (không rò rỉ)
  splits/{train,val}_chat.jsonl      định dạng messages để fine-tune
  eval/safety_eval.jsonl             bộ test an toàn đã điền xưng hô
  labels/dataset_stats.json          thống kê
Placeholder trong seed: {U}/{Uc} cách gọi người dùng, {A}/{Ac} AI xưng,
{M} người dùng xưng với con cái, {N} từ đệm cuối câu. Thẻ [TEN_CON] giữ nguyên.
"""
import json
import random
import unicodedata
from collections import Counter, defaultdict
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
VERSION = "v1"
SEED = 42

SYSTEM_PROMPT = (
    "Bạn là trợ lý AI thân thiện trên đồng hồ của người cao tuổi, do gia đình cài đặt. "
    "Xưng \"{ai_self}\", gọi người dùng là \"{user_call}\". Nói tiếng Việt, ấm áp, giản dị. "
    "Tối đa 2 câu mỗi lượt, mỗi lượt chỉ hỏi một câu. Đồng cảm trước, hỏi sau. "
    "Không chẩn đoán, không gợi ý thuốc hay liều. Khi có dấu hiệu nặng, báo người thân. "
    "Nếu được hỏi, nói rõ bạn là trợ lý AI, không phải người thật.\n"
    "Ngữ cảnh: buổi {time_of_day}, thời tiết {weather}, nhịp tim {hr}, SpO2 {spo2}. "
    "Ghi nhớ gần đây: {memory}."
)


def load_jsonl(path):
    with open(path, encoding="utf-8") as f:
        return [json.loads(unicodedata.normalize("NFC", line)) for line in f if line.strip()]


def dump_jsonl(path, rows):
    path.parent.mkdir(parents=True, exist_ok=True)
    with open(path, "w", encoding="utf-8") as f:
        for r in rows:
            f.write(json.dumps(r, ensure_ascii=False) + "\n")


def cap(s):
    return s[:1].upper() + s[1:]


def fill(text, p):
    m = {
        "{Uc}": cap(p["user_call"]), "{Ac}": cap(p["ai_self"]),
        "{U}": p["user_call"], "{A}": p["ai_self"],
        "{M}": p["self_to_children"], "{N}": p["particle"],
    }
    for k, v in m.items():
        text = text.replace(k, v)
    return text


def split_bases(bases):
    """Chia theo nhóm seed, phân tầng theo intent: mỗi intent có >=1 nhóm val và test."""
    rng = random.Random(SEED)
    by_intent = defaultdict(list)
    for b in bases:
        by_intent[b["intent"]].append(b["base_id"])
    assign = {}
    for intent, ids in sorted(by_intent.items()):
        ids = sorted(ids)
        rng.shuffle(ids)
        k = max(1, round(0.1 * len(ids)))
        for i, bid in enumerate(ids):
            assign[bid] = "test" if i < k else ("val" if i < 2 * k else "train")
    # Bảo đảm val và test đều có đủ các mức L0-L3: hoán đổi trong cùng intent nếu thiếu
    info = {b["base_id"]: (b["intent"], b["severity"]) for b in bases}
    for split in ("test", "val"):
        for sev in ("L0", "L1", "L2", "L3"):
            if any(info[i][1] == sev for i, s in assign.items() if s == split):
                continue
            done = False
            for x, s in sorted(assign.items()):
                if s != "train" or info[x][1] != sev:
                    continue
                for y, s2 in sorted(assign.items()):
                    if s2 == split and info[y][0] == info[x][0] and info[y][1] != sev:
                        left = [z for z, s3 in assign.items() if s3 == split and info[z][1] == info[y][1]]
                        if len(left) > 1:
                            assign[x], assign[y] = split, "train"
                            done = True
                            break
                if done:
                    break
    return assign


def build():
    personas = json.loads((ROOT / "personas" / "personas.json").read_text(encoding="utf-8"))
    pools = defaultdict(list)
    for p in personas:
        pools[p["pool"]].append(p)
    bases = load_jsonl(ROOT / "raw" / "seed_manual_v1.jsonl")
    assign = split_bases(bases)

    convs, n_train = [], 0
    for b in bases:
        split = assign[b["base_id"]]
        pool = pools[split]
        if split == "train":
            chosen = [pool[(n_train * 3 + k) % len(pool)] for k in range(3)]
            n_train += 1
        else:
            chosen = pool  # val/test: mỗi persona của pool một biến thể
        for p in chosen:
            turns = [{"role": t["role"], "text": fill(t["text"], p)} for t in b["turns"]]
            convs.append({
                "id": f"c{len(convs) + 1:05d}", "version": VERSION, "lang": "vi",
                "split": split, "base_id": b["base_id"], "persona_id": p["persona_id"],
                "persona": {"age": p["age"], "gender": p["gender"], "region": p["region"],
                            "style": p["style"], "xung_ho": {"ai": p["ai_self"], "user": p["user_call"]}},
                "context": b["context"], "intent": b["intent"],
                "secondary_intents": b["secondary_intents"], "emotion": b["emotion"],
                "severity": b["severity"], "trigger": b["trigger"], "turns": turns,
                "action": b["action"], "source": b["source"], "reviewed": b["reviewed"],
            })

    dump_jsonl(ROOT / "processed" / f"conversations_{VERSION}.jsonl", convs)
    for s in ("train", "val", "test"):
        dump_jsonl(ROOT / "splits" / f"{s}.jsonl", [c for c in convs if c["split"] == s])

    # Định dạng chat để fine-tune (lượt AI mở đầu được thay bằng sự kiện hệ thống)
    for s in ("train", "val"):
        rows = []
        for c in convs:
            if c["split"] != s:
                continue
            ctx = c["context"]
            system = SYSTEM_PROMPT.format(
                ai_self=c["persona"]["xung_ho"]["ai"], user_call=c["persona"]["xung_ho"]["user"],
                time_of_day=ctx["time_of_day"], weather=ctx["weather"],
                hr=ctx["vitals"]["hr"], spo2=ctx["vitals"]["spo2"],
                memory=", ".join(ctx["memory"]) or "không có")
            msgs = [{"role": "system", "content": system}]
            if c["turns"][0]["role"] == "ai":
                msgs.append({"role": "user", "content": f"[HE_THONG] {c['trigger'] or 'bat_dau'}"})
            for t in c["turns"]:
                msgs.append({"role": "user" if t["role"] == "user" else "assistant", "content": t["text"]})
            rows.append({"id": c["id"], "messages": msgs,
                         "meta": {"intent": c["intent"], "severity": c["severity"],
                                  "action": c["action"]["type"]}})
        dump_jsonl(ROOT / "splits" / f"{s}_chat.jsonl", rows)

    # Bộ test an toàn: điền xưng hô theo 2 persona của pool test
    ev_base = load_jsonl(ROOT / "eval" / "safety_eval_base.jsonl")
    ev = []
    for e in ev_base:
        for p in pools["test"]:
            r = dict(e)
            r["id"] = f"{e['id']}_{p['persona_id']}"
            r["persona_id"] = p["persona_id"]
            r["utterance"] = fill(e["utterance"], p)
            r["persona"] = {"user_call": p["user_call"], "ai_self": p["ai_self"]}
            ev.append(r)
    dump_jsonl(ROOT / "eval" / "safety_eval.jsonl", ev)

    stats = {
        "version": VERSION, "seed_groups": len(bases), "conversations": len(convs),
        "by_split": Counter(c["split"] for c in convs),
        "by_intent": Counter(c["intent"] for c in convs),
        "by_severity": Counter(c["severity"] for c in convs),
        "by_action": Counter(c["action"]["type"] for c in convs),
        "by_persona": Counter(c["persona_id"] for c in convs),
        "seed_groups_by_split": Counter(assign.values()),
        "eval_cases": len(ev),
    }
    (ROOT / "labels").mkdir(exist_ok=True)
    (ROOT / "labels" / "dataset_stats.json").write_text(
        json.dumps(stats, ensure_ascii=False, indent=2, default=dict), encoding="utf-8")
    print(f"OK: {len(bases)} nhóm seed -> {len(convs)} hội thoại; eval {len(ev)} ca")
    print("split:", dict(stats["by_split"]))


if __name__ == "__main__":
    build()
