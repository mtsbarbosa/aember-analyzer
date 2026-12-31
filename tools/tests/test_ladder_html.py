import json
import os
import re
import shutil
import subprocess
import unittest

from support import UUIDS, ToolTestCase, read, run_tool, write_json


def payload_of(page):
    return json.loads(re.search(r'<script id="data" type="application/json">(.*?)</script>', page, re.S).group(1))


class LadderHtmlTest(ToolTestCase):
    def setUp(self):
        super().setUp()
        self.html = self.tool("ladder-html.py")

    def build_two_ladders(self):
        self.fx.batch("old", ratings=[(u, s, 0) for u, s in zip(UUIDS, (60.0, 55.0, 50.0, 45.0))],
                      completed="2026-01-01T00:00:00Z")
        self.fx.batch("new", ratings=[(u, s, 0) for u, s in zip(UUIDS, (65.0, 60.0, 55.0, 50.0))],
                      completed="2026-01-02T00:00:00Z",
                      matches=[("u1", "u2", 0), ("u1", "u2", 0), ("u1", "u2", 1),
                               ("u2", "u3", 0), ("u3", "u2", 0), ("u3", "u2", 0)])
        # decoys: failed batch, different config, non-multi
        self.fx.batch("failed", ratings=[(u, 1.0, 0) for u in UUIDS], failed=3, completed="2026-01-03T00:00:00Z")
        self.fx.batch("smoke", ratings=[(u, 1.0, 0) for u in UUIDS], config=(10, "tactical", True),
                      completed="2026-01-04T00:00:00Z")
        self.fx.batch("twodeck", ratings=[(u, 1.0, 0) for u in UUIDS[:2]], batch_type="TWO_DECK",
                      completed="2026-01-05T00:00:00Z")

    def test_spearman_and_agreement(self):
        scores, tiers = {"a": 1.0, "b": 2.0}, {"a": 0, "b": 6}
        self.assertAlmostEqual(self.html.spearman(scores, tiers), 1.0, places=9)
        self.assertAlmostEqual(self.html.pairwise_agreement(scores, tiers), 1.0)

    def test_detect_prev(self):
        self.build_two_ladders()
        self.assertEqual(self.html.detect_prev("new"), "old")

    def test_data_and_template(self):
        self.build_two_ladders()
        tiers_path = os.path.join(self.fx.deck_pool, "cota-tiers.json")
        write_json(tiers_path, {"u1": 6, "u2": 5, "u3": 2, "u4": 0})
        out = os.path.join(self.fx.deck_pool, "cota-ladder.html")
        run_tool(self.html, "new", "--tiers", tiers_path, "--out", out)
        page = read(out)
        self.assertNotIn("__DATA__", page)
        self.assertNotIn("__TITLE__", page)
        # the stylesheet and app script are external, shared next to the page
        self.assertIn('<link rel="stylesheet" href="ladder.css">', page)
        self.assertIn('<script src="ladder.js"></script>', page)
        self.assertTrue(os.path.exists(os.path.join(self.fx.deck_pool, "ladder.css")))
        js_path = os.path.join(self.fx.deck_pool, "ladder.js")
        self.assertTrue(os.path.exists(js_path))
        payload = payload_of(page)
        # decks ordered by score, movement computed against the previous ladder
        self.assertEqual([d["rank"] for d in payload["decks"]], [1, 2, 3, 4])
        self.assertEqual([d["prevRank"] for d in payload["decks"]], [1, 2, 3, 4])
        self.assertAlmostEqual(payload["decks"][0]["delta"], 5.0)
        self.assertEqual(payload["decks"][0]["tier"], 6)
        self.assertEqual(payload["corr"]["rankCorrelation"], 1.0)
        # h2h matrix aligned with the deck order, mirror-symmetric
        m = payload["h2h"]
        self.assertIsNone(m[0][0])
        self.assertEqual(m[0][1], [2, 1])     # u1 2-1 vs u2
        self.assertEqual(m[1][0], [1, 2])
        self.assertEqual(m[2][1], [2, 1])     # u3 beat u2 twice, lost once (seat alternated)
        self.assertEqual(m[1][2], [1, 2])
        self.assertEqual(payload["matches"], 6)
        # previous batch detection skipped failed/smoke/two-deck decoys
        self.assertEqual(payload["prev"]["uuid"], "old")
        # the external JS is at least syntactically valid when node is available
        node = shutil.which("node")
        if node:
            subprocess.run([node, "--check", js_path], check=True, capture_output=True)

    def test_set_history(self):
        with open(os.path.join(self.fx.root, "cota-pool.txt"), "w") as f:
            f.write("u1\nu2\n")
        with open(os.path.join(self.fx.root, "aoa-pool.txt"), "w") as f:
            f.write("u3\nu4\n")
        out = os.path.join(self.fx.deck_pool, "all-ladder.html")
        tiers = os.path.join(self.fx.deck_pool, "all-tiers.json")
        write_json(tiers, {})
        # one with other settings, two comparable ones, and the batch before them published last
        for batch, day, config in (("first", 1, (30, "tactical", True)), ("smoke", 2, (10, "tactical", True)),
                                   ("third", 4, (30, "tactical", True)), ("second", 3, (30, "tactical", True))):
            self.fx.batch(batch, ratings=[(u, s, 0) for u, s in zip(UUIDS, (60.0, 55.0, 50.0, 45.0))],
                          config=config, completed=f"2026-01-0{day}T00:00:00Z", matches=[("u1", "u2", 0)])
            run_tool(self.html, batch, "--tiers", tiers, "--out", out, "--stamp")
        page = read(os.path.join(self.fx.deck_pool, "20260104__00_00_00-all-ladder.html"))
        history = payload_of(page)["setHistory"]
        self.assertEqual([p["batch"] for p in history], ["first", "third"])   # "second" was not out yet
        self.assertEqual(sorted(history[0]["sets"]), ["AoA", "CotA"])
        self.assertEqual(history[0]["sets"]["CotA"]["decks"], 2)
        self.assertAlmostEqual(history[0]["sets"]["CotA"]["score"], 57.5)
        # a later batch is not part of an older one's history
        older = payload_of(read(os.path.join(self.fx.deck_pool, "20260103__00_00_00-all-ladder.html")))
        self.assertEqual([p["batch"] for p in older["setHistory"]], ["first", "second"])
        newest = self.html.load_set_history(self.fx.deck_pool, payload_of(page), limit=2)
        self.assertEqual([p["batch"] for p in newest], ["second", "third"])

    def test_without_prev(self):
        self.fx.batch("solo", ratings=[(u, 50.0, 0) for u in UUIDS],
                      matches=[("u1", "u2", 0), ("u2", "u1", 0)])
        out = os.path.join(self.fx.root, "solo.html")
        run_tool(self.html, "solo", "--out", out)
        payload = payload_of(read(out))
        self.assertIsNone(payload["prev"])
        self.assertIsNone(payload["corr"])

    def test_stamp(self):
        self.fx.batch("stamped", ratings=[(u, 50.0, 0) for u in UUIDS],
                      matches=[("u1", "u2", 0)], completed="2026-01-02T03:04:05.6Z")
        out = os.path.join(self.fx.deck_pool, "cota-ladder.html")
        run_tool(self.html, "stamped", "--out", out, "--stamp")
        run_tool(self.html, "stamped", "--out", out, "--stamp")   # twice: no second stamp on the name
        stamped = os.path.join(self.fx.deck_pool, "20260102__03_04_05-cota-ladder.html")
        self.assertTrue(os.path.exists(stamped))
        self.assertEqual([f for f in os.listdir(self.fx.deck_pool) if f.endswith(".html")],
                         ["20260102__03_04_05-cota-ladder.html"])
        page = read(stamped)
        self.assertNotIn("__DATA__", page)
        self.assertIn("Head-to-head matrix", page)
        # the shared assets live next to the stamped page too
        self.assertTrue(os.path.exists(os.path.join(self.fx.deck_pool, "ladder.js")))


if __name__ == "__main__":
    unittest.main()
