import unittest
from score_benchmark import score, canonical_id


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

    def test_separate_title_plot_and_unindexed_denominator(self):
        truth = {
            "title-001": {"accepted_ids": ["al:1"], "format": "Manga"},
            "plot-001": {"accepted_ids": [], "catalog_status": "unindexed", "format": "Novel"},
        }
        report = score(truth, {"title-001": {"ranked_ids": ["al:1"]}})
        self.assertEqual(report["Mode: title"]["top1_pct"], 100)
        self.assertEqual(report["Mode: plot"]["top1_pct"], 0)
        self.assertEqual(report["Mode: plot"]["unindexed"], 1)
        self.assertEqual(report["All"]["top1_pct"], 50)

    def test_source_ids_not_title_based(self):
        self.assertEqual(canonical_id("rr:/fiction/123/old-name"), "rr:123")
        self.assertEqual(canonical_id("rr:https://www.royalroad.com/fiction/123/new-name?x=1"), "rr:123")
        self.assertEqual(canonical_id("wn:/book/some-name_12345"), "wn:12345")
        self.assertEqual(canonical_id("nu:/series/Some-Name/"), "nu:some-name")
        self.assertNotEqual(canonical_id("rr:https://wrong.example/fiction/123"), "rr:123")
        self.assertNotEqual(canonical_id("rr:/fiction/123/one/chapter/456"), "rr:123")
        self.assertNotEqual(canonical_id("wn:/book/name_123"), "rr:123")

    def test_reject_extra_cases(self):
        with self.assertRaises(ValueError):
            score({"a": {"accepted_ids": ["al:1"]}}, {"b": {}})

    def test_aliases_and_dedup(self):
        r = score({"a": {"accepted_ids": ["al:1", "mu:2"]}},
                  {"a": {"ranked_ids": ["al:3", "al:3", "mu:2"]}})["All"]
        self.assertEqual((r["top1"], r["top5"]), (0, 1))


if __name__ == "__main__":
    unittest.main()
