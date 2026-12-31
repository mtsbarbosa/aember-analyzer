import os
import unittest

from support import ToolTestCase, read, run_tool, write_json


class LadderReportTest(ToolTestCase):
    def setUp(self):
        super().setUp()
        self.report = self.tool("ladder-report.py")

    def test_spearman_and_agreement(self):
        scores = [1.0, 2.0, 3.0, 4.0]          # ladder-report's helpers take lists
        tiers = [0, 1, 5, 6]                   # ascending with the scores
        self.assertAlmostEqual(self.report.spearman(scores, tiers), 1.0, places=9)
        self.assertAlmostEqual(self.report.agreement(scores, tiers), 1.0)
        inverted = list(reversed(tiers))
        self.assertAlmostEqual(self.report.spearman(scores, inverted), -1.0, places=9)
        self.assertAlmostEqual(self.report.agreement(scores, inverted), 0.0)

    def test_load_tiers_merges_all(self):
        def tiers(name):
            return os.path.join(self.fx.deck_pool, name + "-tiers.json")

        write_json(tiers("cota"), {"u1": 6})
        write_json(tiers("aoa"), {"u2": 2})
        self.assertEqual(self.report.load_tiers(tiers("all")), {"u1": 6, "u2": 2})
        self.assertEqual(self.report.load_tiers(tiers("cota")), {"u1": 6})

    def test_output(self):
        self.fx.batch("rep", ratings=[("u1", 70.0, 30), ("u2", 60.0, 20), ("u3", 50.0, 10), ("u4", 40.0, 0)])
        tiers_path = os.path.join(self.fx.deck_pool, "cota-tiers.json")
        write_json(tiers_path, {"u1": 6, "u2": 5, "u3": 2, "u4": 0})
        out = os.path.join(self.fx.deck_pool, "cota-ladder.md")
        run_tool(self.report, "rep", "--tiers", tiers_path, "--out", out)
        md = read(out)
        self.assertIn("4 decks", md)
        data_rows = [l for l in md.splitlines() if l.startswith("| ") and "Rank" not in l and "---" not in l
                     and not l.startswith("|\\*")]
        self.assertEqual(len(data_rows), 4)
        self.assertIn("Deck One", data_rows[0])   # rank 1: highest score
        self.assertIn("Deck Four", data_rows[3])
        self.assertIn("60.0", data_rows[1])
        self.assertIn("Tier validation (4 labelled decks)", md)
        self.assertIn("Spearman **1.00**", md)


if __name__ == "__main__":
    unittest.main()
