import unittest
from tools.dataset import fit, metrics


class DatasetTest(unittest.TestCase):
    def test_unconfirmed_dispatch_stays_in_denominator(self):
        summary = metrics([
            {"event": "action", "kind": "rotate", "session": "a"},
            {"event": "action", "kind": "rotate", "session": "a"},
            {"event": "result", "result": "새 각도", "session": "a"},
        ])
        self.assertEqual(summary["rotation"], {"confirmed": 1, "dispatched": 2})
        self.assertIsNone(summary["stage_completion_rate"])

    def test_fit_and_evaluate_with_separate_sessions(self):
        frames, labels = [], []
        for split in ("train", "test"):
            for index in range(20):
                name = f"{split}{index}"
                label = index % 2
                frames.append({"frame": name, "session": split,
                               "candidates": [[10, 20, label, 30, 1]]})
                labels.append({"frame": name, "candidate": "0", "screw": str(label), "split": split})
        self.assertEqual(fit(labels, frames)["test_error_rate"], 0)
        labels[0]["split"] = "test"
        with self.assertRaises(ValueError):
            fit(labels, frames)

    def test_unlabeled_corpus_refused(self):
        with self.assertRaises(ValueError):
            fit([], [])
