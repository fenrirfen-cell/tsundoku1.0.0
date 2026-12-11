import unittest
from score_benchmark import score


class ScoreTests(unittest.TestCase):
    def test_missing_and_wrong_format_count(self):
        truth = {str(i): {"format": "Novel", "accepted_ids": ["mu:" + str(i)]} for i in range(4)}
        results = {
            "0": {"ranked_ids": ["mu:0"], "elapsed_ms": 100},
            "1": {"ranked_ids": ["al:1", "mu:1"], "elapsed_ms": 300},
            "2": {"ranked_ids": ["al:2"], "elapsed_ms": 500},
        }
        r = score(truth, results)["All"]
        self.assertEqual((r["cases"], r["top1"], r["top5"], r["missing"]), (4, 1, 2, 1))
        self.assertEqual(r["p95_ms"], 500)

    def test_reject_extra_cases(self):
        with self.assertRaises(ValueError):
            score({"a": {"accepted_ids": ["al:1"]}}, {"b": {}})

    def test_aliases_and_dedup(self):
        r = score({"a": {"accepted_ids": ["al:1", "mu:2"]}},
                  {"a": {"ranked_ids": ["al:3", "al:3", "mu:2"]}})["All"]
        self.assertEqual((r["top1"], r["top5"]), (0, 1))


if __name__ == "__main__":
    unittest.main()
