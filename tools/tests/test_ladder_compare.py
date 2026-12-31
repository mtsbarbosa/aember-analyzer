import os
import unittest

from support import UUIDS, ToolTestCase, read, run_tool, write_json


class LadderCompareTest(ToolTestCase):
    def setUp(self):
        super().setUp()
        self.compare = self.tool("ladder-compare.py")

    def test_movement_between_two_ladders(self):
        self.fx.batch("old", ratings=[(u, s, 1) for u, s in zip(UUIDS, (60.0, 55.0, 50.0, 45.0))])
        self.fx.batch("new", ratings=[(u, s, 1) for u, s in zip(UUIDS, (55.0, 65.0, 50.0, 45.0))],
                      completed="2026-01-02T03:04:05.6Z")
        tiers = os.path.join(self.fx.deck_pool, "cota-tiers.json")
        write_json(tiers, {"u1": 6, "u2": 5, "u3": 2, "u4": 0})
        out = os.path.join(self.fx.root, "docs", "fidelity", "ladder.txt")
        run_tool(self.compare, "old", "new", "--tiers", tiers, "--out", out)
        # The file name carries the new batch's completion time.
        report = read(os.path.join(self.fx.root, "docs", "fidelity", "20260102__03_04_05-ladder.txt"))
        self.assertIn("ladder comparison: old -> new", report)
        self.assertIn("new batch completed: 2026-01-02T03:04:05.6Z", report)
        first = next(line for line in report.splitlines() if "Deck Two" in line)
        self.assertEqual(first.split()[:2], ["1", "S"])          # new rank, tier
        self.assertIn("+10.0", first)
        self.assertIn("tier validation (new, 4 labelled decks)", report)

    def test_the_file_name_of_a_whole_second_has_no_zone_letter(self):
        for uuid in ("old", "new"):
            self.fx.batch(uuid, ratings=[(u, 50.0, 1) for u in UUIDS], completed="2026-01-02T03:04:05Z")
        folder = os.path.join(self.fx.root, "docs", "fidelity")
        run_tool(self.compare, "old", "new", "--out", os.path.join(folder, "ladder.txt"))
        self.assertEqual(os.listdir(folder), ["20260102__03_04_05-ladder.txt"])

    def test_agreement_skips_pairs_the_reference_does_not_order(self):
        self.assertEqual(self.compare.pairwise_agreement({"a": 1, "b": 2, "c": 3}, {"a": 1, "b": 1, "c": 2}), 1.0)
        self.assertEqual(self.compare.pairwise_agreement({"a": 1, "b": 1}, {"a": 1, "b": 2}), 0.5)


if __name__ == "__main__":
    unittest.main()
