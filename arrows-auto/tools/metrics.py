"""Summarize private Arrows Auto event logs. Board-clear detection is a proxy."""
import argparse
from collections import Counter, defaultdict
import json
import zipfile


def report(rows):
    sessions = defaultdict(list)
    for row in rows:
        sessions[row["session"]].append(row)
    count = Counter()
    times = []
    for seq in sessions.values():
        started = None
        for row in sorted(seq, key=lambda r: r["ms"]):
            event = row["event"]
            count[event] += 1
            if event == "result" and row.get("result") == "verified":
                count["verified"] += 1
            if event == "board_start":
                started = row["ms"]
            if event == "board_cleared" and started is not None:
                times.append((row["ms"]-started)/1000)
                started = None
    def ratio(top, bottom):
        return count[top]/count[bottom] if count[bottom] else None
    return {
        "sessions": len(sessions),
        "dispatched": count["action"],
        "verified": count["verified"],
        "verified_removal_rate": ratio("verified", "action"),
        "heart_loss_events": count["heart_loss"],
        "heart_loss_events_per_dispatch": ratio("heart_loss", "action"),
        "detected_clear_rate": ratio("board_cleared", "board_start"),
        "mean_time_to_detected_clear_seconds": sum(times)/len(times) if times else None,
        "arrow_detection_accuracy": None,
        "direction_accuracy": None,
        "collision_accuracy": None,
    }


def main():
    cli = argparse.ArgumentParser()
    cli.add_argument("archive")
    args = cli.parse_args()
    with zipfile.ZipFile(args.archive) as bundle:
        rows = [json.loads(line) for name in bundle.namelist() if name.endswith(".jsonl")
                for line in bundle.read(name).splitlines()]
    print(json.dumps(report(rows), indent=2))


if __name__ == "__main__":
    main()
