#!/usr/bin/env python3
"""Index exported ZIPs, evaluate outcomes, and fit a candidate classifier with labeled sessions."""
import argparse
import csv
import json
import math
import zipfile
from collections import Counter
from pathlib import Path


def load(archives):
    events = []
    for archive in archives:
        with zipfile.ZipFile(archive) as data:
            for name in data.namelist():
                if name.endswith(".jsonl"):
                    events.extend(json.loads(line) for line in data.read(name).splitlines())
    return events


def metrics(events):
    outcomes = Counter(e.get("result") for e in events if e["event"] == "result")
    attempts = Counter(e.get("kind") for e in events if e["event"] == "action")
    rotation = outcomes["새 각도"] + outcomes["이전 각도"]
    removal = outcomes["제거 확인"]
    return {
        "rotation": {"confirmed": rotation, "dispatched": attempts["rotate"]},
        "removal": {"confirmed": removal, "dispatched": attempts["remove"]},
        "transition_observations": sum(e["event"] == "board_after_transition" for e in events),
        "sessions": len({e["session"] for e in events}),
        "stage_completion_rate": None,
        "mean_stage_completion_seconds": None,
        "misrecognition_rate": None,
    }


def features(candidate):
    _, _, color, quality, context = candidate
    return [1, quality / 36, bin(context).count("1") / 12] + [
        int(color == index) for index in range(26)
    ]


def fit(rows, events):
    frames = {e["frame"]: e for e in events if e.get("frame") and "candidates" in e}
    sets = {"train": [], "test": []}
    session_splits = {}
    seen = set()
    for row in rows:
        frame = frames[row["frame"]]
        split = row["split"]
        if session_splits.setdefault(frame["session"], split) != split:
            raise ValueError("A session cannot appear in both splits")
        index = int(row["candidate"])
        label = int(row["screw"])
        key = row["frame"], index
        if key in seen or index < 0 or label not in (0, 1):
            raise ValueError("Duplicate candidate or invalid index/label")
        seen.add(key)
        sets[split].append((features(frame["candidates"][index]), label))
    if any(len(values) < 10 or {label for _, label in values} != {0, 1} for values in sets.values()):
        raise ValueError("Each split needs at least 10 labeled candidates and both classes")
    weights = [0.0] * len(sets["train"][0][0])

    def predict(values):
        score = sum(w * x for w, x in zip(weights, values))
        return 1 / (1 + math.exp(-max(-40, min(40, score))))

    for _ in range(300):
        gradient = [0.0] * len(weights)
        for values, label in sets["train"]:
            error = predict(values) - label
            for index, value in enumerate(values):
                gradient[index] += error * value
        for index, weight in enumerate(weights):
            weights[index] -= 0.3 * (gradient[index] / len(sets["train"]) + 0.01 * weight)
    confusion = Counter(f"{label}->{int(predict(values) >= 0.5)}" for values, label in sets["test"])
    return {"version": 1, "weights": weights, "test_confusion": dict(confusion),
            "test_error_rate": (confusion["0->1"] + confusion["1->0"]) / len(sets["test"])}


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("archives", nargs="+")
    parser.add_argument("--labels", type=Path)
    parser.add_argument("--model", type=Path)
    args = parser.parse_args()
    events = load(args.archives)
    print(json.dumps(metrics(events), ensure_ascii=False, indent=2))
    if args.labels:
        if not args.model:
            parser.error("--labels requires --model")
        with args.labels.open(newline="", encoding="utf-8") as handle:
            report = fit(csv.DictReader(handle), events)
        args.model.write_text(json.dumps(report, indent=2) + "\n", encoding="utf-8")


if __name__ == "__main__":
    main()
