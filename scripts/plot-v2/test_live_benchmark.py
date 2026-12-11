import base64
import json
import tempfile
import unittest
from pathlib import Path
from run_live_benchmark import extract, cases
from prepare_atlas_cases import export


class LiveTests(unittest.TestCase):
    def test_extract(self):
        row = {"case_id": "plot-001", "ranked_ids": ["mu:12"], "elapsed_ms": 100}
        payload = base64.b64encode(json.dumps(row).encode()).decode()
        msg = f"INSTRUMENTATION_STATUS: plot_result={payload}"
        self.assertEqual(extract(msg, "plot-001"), row)
        with self.assertRaises(ValueError):
            extract(msg, "plot-002")
        with self.assertRaises(ValueError):
            extract(msg + "\n" + msg, "plot-001")

    def test_export_does_not_leak_answer(self):
        with tempfile.TemporaryDirectory() as d:
            path = Path(d) / "dataset.py"
            path.write_text('TITLES = [("manga", "title clue", ["answer"])]\nPLOTS = [("novel", "plot clue", ["answer"])]')
            rows = list(export(path))
            self.assertEqual(rows[1], {"case_id": "plot-001", "mode": "plot", "query": "plot clue"})

    def test_reject_truth_in_queries(self):
        with tempfile.TemporaryDirectory() as d:
            path = Path(d) / "queries.jsonl"
            path.write_text(json.dumps({"case_id":"x", "mode":"plot", "query":"clue", "accepted_ids":["al:1"]}))
            with self.assertRaises(ValueError):
                list(cases(path))


if __name__ == "__main__":
    unittest.main()
