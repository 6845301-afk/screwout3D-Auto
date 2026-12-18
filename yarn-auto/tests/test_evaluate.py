import unittest

from tools.evaluate import summarize


class MetricsTest(unittest.TestCase):
    def test_pending_actions_remain_in_denominator(self):
        rows = [
            {"event": "action"},
            {"event": "action"},
            {"event": "result", "result": "verified units=10", "free": 1},
        ]
        report = summarize(rows)
        self.assertEqual(report["removal_confirmation_rate"], 0.5)
        self.assertEqual(report["observed_low_slot_rate"], 1)
        self.assertIsNone(report["stage_completion_rate"])

    def test_empty_export(self):
        self.assertIsNone(summarize([])["removal_confirmation_rate"])
