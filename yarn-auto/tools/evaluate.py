"""Private Yarn Auto training/export evaluator. Source images stay in their input ZIP."""
import argparse
import csv
import io
import json
import zipfile
from collections import Counter, defaultdict

TASKS = {"object", "color", "number"}


def events(archives):
    for archive in archives:
        with zipfile.ZipFile(archive) as bundle:
            for name in bundle.namelist():
                if name.endswith(".jsonl"):
                    for line in bundle.read(name).splitlines():
                        yield json.loads(line)


def summarize(rows):
    counts = Counter()
    for row in rows:
        event = row["event"]
        counts[event] += 1
        if event == "result" and row.get("result", "").startswith("verified"):
            counts["confirmed"] += 1
        if row.get("free", 5) < 2 and event == "result":
            counts["low_slots_after_action"] += 1
    return {
        "actions": counts["action"],
        "verified_removals": counts["confirmed"],
        "removal_confirmation_rate": counts["confirmed"] / counts["action"] if counts["action"] else None,
        "observed_low_slot_rate": counts["low_slots_after_action"] / counts["result"] if counts["result"] else None,
        "stage_button_clicks": counts["stage_button"],
        "wrong_tap_rate": None,
        "stage_completion_rate": None,
        "mean_stage_seconds": None,
    }


def evaluate(archives, labels):
    from PIL import Image

    images = {}
    for archive in archives:
        with zipfile.ZipFile(archive) as bundle:
            for name in bundle.namelist():
                if name.endswith(".jpg"):
                    if name in images:
                        raise ValueError("duplicate frame; omit repeated exports")
                    images[name] = bundle.read(name)
    splits = {"session": {}, "stage": {}}
    training = defaultdict(list)
    assessment = []
    seen = set()

    for row in labels:
        if row["task"] not in TASKS or row["split"] not in ("train", "test"):
            raise ValueError("invalid task or split")
        if not row["frame"].startswith(row["session"] + "-"):
            raise ValueError("frame/session mismatch")
        for unit, assignments in splits.items():
            key = row[unit]
            if not key or assignments.setdefault(key, row["split"]) != row["split"]:
                raise ValueError(f"{unit} must be present in exactly one split")
        box = tuple(int(row[key]) for key in ("left", "top", "right", "bottom"))
        identity = (row["frame"], row["task"], box)
        if identity in seen:
            raise ValueError("duplicate crop")
        seen.add(identity)
        image = Image.open(io.BytesIO(images[row["frame"]])).convert("RGB")
        left, top, right, bottom = box
        if not 0 <= left < right <= image.width or not 0 <= top < bottom <= image.height:
            raise ValueError("crop outside frame")
        patch = image.crop(box).resize((12, 12))
        features = [v / 255 for pixel in patch.getdata() for v in pixel]
        if row["split"] == "train":
            training[row["task"], row["label"]].append(features)
        else:
            assessment.append((row, features))

    centers = {key: [sum(values) / len(group) for values in zip(*group)]
               for key, group in training.items() if len(group) >= 3}
    scores = defaultdict(Counter)
    for row, features in assessment:
        task = row["task"]
        options = [(label, values) for (kind, label), values in centers.items() if kind == task]
        if len(options) < 2 or (task, row["label"]) not in centers:
            raise ValueError(f"insufficient training classes for {task}")
        prediction = min(options, key=lambda item: sum((a - b) ** 2 for a, b in zip(item[1], features)))[0]
        scores[task]["tested"] += 1
        scores[task]["model_correct"] += prediction == row["label"]
        scores[task]["rules_correct"] += row["rule"] == row["label"]
    if not scores:
        raise ValueError("no held-out labels")
    return scores, [{"task": task, "label": label, "centroid": value}
                    for (task, label), value in centers.items()]


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("archives", nargs="+")
    parser.add_argument("--labels")
    parser.add_argument("--model")
    args = parser.parse_args()
    print(json.dumps(summarize(events(args.archives)), indent=2))
    if args.labels:
        with open(args.labels, encoding="utf-8", newline="") as handle:
            scores, model = evaluate(args.archives, csv.DictReader(handle))
        print(json.dumps(scores, indent=2))
        if args.model:
            with open(args.model, "w", encoding="utf-8") as handle:
                json.dump({"type": "labeled-crop-centroids-v1", "classes": model}, handle)


if __name__ == "__main__":
    main()
