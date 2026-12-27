#!/usr/bin/env python3
"""Tests for the ladder report tools (no app, no database; fixture batches only).

Run:  python3 tools/test-ladder-tools.py

Covers ratings_io (legacy scale conversion), the shared stats (Spearman, pairwise
agreement, tier merging), ladder-report.py output, ladder-h2h.py matrix and
ladder-html.py data assembly + prev-batch detection + template rendering. All
fixture batches live in a temp dir; the tools' ROOT is patched there, so the real
`.simulations/` is never touched.
"""
import importlib.util
import json
import os
import re
import shutil
import subprocess
import sys
import tempfile
import unittest

TOOLS = os.path.dirname(os.path.abspath(__file__))
ROOT = os.path.dirname(TOOLS)

DECKS = [
    ("u1", "Deck One"), ("u2", "Deck Two"), ("u3", "Deck Three"), ("u4", "Deck Four"),
]
UUIDS = [u for u, _ in DECKS]


def load_mod(name, filename):
    if name in sys.modules:
        return sys.modules[name]
    spec = importlib.util.spec_from_file_location(name, os.path.join(TOOLS, filename))
    mod = importlib.util.module_from_spec(spec)
    sys.modules[name] = mod
    spec.loader.exec_module(mod)
    return mod


class Fixture:
    """Builds a temp repo root with .simulations/<uuid>/ batches and a docs/deck-pool dir."""

    def __init__(self):
        self.root = tempfile.mkdtemp(prefix="ladder-tools-test-")
        self.sim = os.path.join(self.root, ".simulations")
        os.makedirs(self.sim)
        os.makedirs(os.path.join(self.root, "docs", "deck-pool"))

    def close(self):
        shutil.rmtree(self.root, ignore_errors=True)

    def batch(self, uuid, *, ratings=None, matches=(), completed="2026-01-01T00:00:00Z",
              created="2026-01-01T00:00:00Z", failed=0, status="COMPLETED",
              config=(30, "tactical", True), pool=UUIDS, scale=2, draw=0,
              batch_type="MULTI_DECK", legacy=False, report=False):
        bdir = os.path.join(self.sim, uuid)
        os.makedirs(bdir, exist_ok=True)
        pool_entries = [{"uuid": u, "name": n} for u, n in zip(pool, [d for _, d in DECKS[:len(pool)]])]
        meta = {
            "uuid": uuid, "status": status, "batchType": batch_type, "ai": config[1],
            "matchesPerPairing": config[0], "seatAlternation": config[2],
            "completedCount": len(matches), "failedCount": failed, "draws": draw,
            "avgRounds": 10.0, "avgFidelity": 99.0, "completedAt": completed, "createdAt": created,
            "deckPool": pool_entries,
        }
        json.dump(meta, open(os.path.join(bdir, "batch.json"), "w"))
        if ratings:
            out = []
            for u, aember, wins in ratings:
                r = {"deckUuid": u, "deckName": dict(DECKS)[u], "wins": wins, "losses": 0,
                     "draws": 0, "matches": wins, "winRate": 1.0, "sos": 0.5,
                     "bradleyTerry": 1.0, "aemberScore": aember,
                     "aemberScoreLow": aember - 2, "aemberScoreHigh": aember + 2,
                     "lowConfidence": False}
                if scale == 2:
                    r["scaleVersion"] = 2
                out.append(r)
            json.dump(out, open(os.path.join(bdir, "ratings.json"), "w"))
        if legacy:
            mdir = os.path.join(bdir, "matches")
            os.makedirs(mdir)
            for i, (a, b, winner) in enumerate(matches, 1):
                msub = os.path.join(mdir, f"{i:04d}")
                os.makedirs(msub)
                json.dump({"deckUuidA": a, "deckUuidB": b, "winnerIndex": winner,
                           "endCause": "KEYS" if winner in (0, 1) else "TIMEOUT"},
                          open(os.path.join(msub, "result.json"), "w"))
        elif matches:
            # The journal layout: one minified JSON line per match, compressed.
            lines = "".join(
                json.dumps({"deckUuidA": a, "deckUuidB": b, "winnerIndex": winner,
                            "endCause": "KEYS" if winner in (0, 1) else "TIMEOUT"},
                           separators=(",", ":")) + "\n"
                for a, b, winner in matches)
            import gzip
            with gzip.open(os.path.join(bdir, "matches.jsonl.gz"), "wt", encoding="utf-8") as f:
                f.write(lines)
        if report:
            open(os.path.join(bdir, "fidelity-cards.json"), "w").write("[]")
        return bdir

    def pool(self, name, uuids):
        """A stored deck pool, as the cleaner reads them from pools/<name>.json."""
        os.makedirs(os.path.join(self.sim, "pools"), exist_ok=True)
        json.dump({"deckUuids": list(uuids)}, open(os.path.join(self.sim, "pools", name + ".json"), "w"))


class LadderToolsTest(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        cls.io = load_mod("ratings_io", "ratings_io.py")

    def setUp(self):
        self.fx = Fixture()
        # Patch the shared ROOT so the tools read the fixture root, not the repo.
        self._patched = []
        for mod_name in ("ratings_io",):
            self._patched.append((sys.modules[mod_name], "ROOT", sys.modules[mod_name].ROOT))
        sys.modules["ratings_io"].ROOT = self.fx.root

    def tearDown(self):
        for mod, attr, old in self._patched:
            setattr(mod, attr, old)
        self.fx.close()

    def patch_root(self, mod):
        self._patched.append((mod, "ROOT", mod.ROOT))
        mod.ROOT = self.fx.root

    # ---------- ratings_io ----------

    def test_legacy_scale_conversion(self):
        self.fx.batch("legacy", ratings=[(UUIDS[0], 60.0, 10)], scale=1)
        r = self.io.load_ratings(UUIDS[0] if False else "legacy")[0]
        expected = 50.0 + (60.0 - 50.0) * self.io.LEGACY_TO_CURRENT
        self.assertAlmostEqual(r["aemberScore"], expected, places=9)
        self.assertEqual(r["scaleVersion"], self.io.CURRENT_SCALE)

    def test_current_scale_untouched(self):
        self.fx.batch("modern", ratings=[(UUIDS[0], 61.5, 10)], scale=2)
        r = self.io.load_ratings("modern")[0]
        self.assertAlmostEqual(r["aemberScore"], 61.5)
        self.assertAlmostEqual(r["aemberScoreLow"], 59.5)

    # ---------- ladder-report stats ----------

    def test_spearman_and_agreement(self):
        rep = load_mod("ladder_report", "ladder-report.py")
        scores = [1.0, 2.0, 3.0, 4.0]          # ladder-report's helpers take lists
        tiers = [0, 1, 5, 6]                   # ascending with the scores
        self.assertAlmostEqual(rep.spearman(scores, tiers), 1.0, places=9)
        self.assertAlmostEqual(rep.agreement(scores, tiers), 1.0)
        inverted = list(reversed(tiers))
        self.assertAlmostEqual(rep.spearman(scores, inverted), -1.0, places=9)
        self.assertAlmostEqual(rep.agreement(scores, inverted), 0.0)
        html = load_mod("ladder_html", "ladder-html.py")
        self.assertAlmostEqual(html.spearman({"a": 1.0, "b": 2.0}, {"a": 0, "b": 6}), 1.0, places=9)
        self.assertAlmostEqual(html.pairwise_agreement({"a": 1.0, "b": 2.0}, {"a": 0, "b": 6}), 1.0)

    def test_load_tiers_merges_all(self):
        dp = os.path.join(self.fx.root, "docs", "deck-pool")
        rep = load_mod("ladder_report", "ladder-report.py")
        json.dump({"u1": 6}, open(os.path.join(dp, "cota-tiers.json"), "w"))
        json.dump({"u2": 2}, open(os.path.join(dp, "aoa-tiers.json"), "w"))
        self.assertEqual(rep.load_tiers(os.path.join(dp, "all-tiers.json")), {"u1": 6, "u2": 2})
        self.assertEqual(rep.load_tiers(os.path.join(dp, "cota-tiers.json")), {"u1": 6})

    # ---------- ladder-report.py output ----------

    def test_ladder_report_output(self):
        rep = load_mod("ladder_report", "ladder-report.py")
        self.patch_root(rep)
        self.fx.batch("rep", ratings=[("u1", 70.0, 30), ("u2", 60.0, 20), ("u3", 50.0, 10), ("u4", 40.0, 0)])
        tiers_path = os.path.join(self.fx.root, "docs", "deck-pool", "cota-tiers.json")
        json.dump({"u1": 6, "u2": 5, "u3": 2, "u4": 0}, open(tiers_path, "w"))
        out = os.path.join(self.fx.root, "docs", "deck-pool", "cota-ladder.md")
        argv = sys.argv
        sys.argv = ["ladder-report.py", "rep", "--tiers", tiers_path, "--out", out]
        try:
            rep.main()
        finally:
            sys.argv = argv
        md = open(out).read()
        self.assertIn("4 decks", md)
        data_rows = [l for l in md.splitlines() if l.startswith("| ") and "Rank" not in l and "---" not in l
                     and not l.startswith("|\\*")]
        self.assertEqual(len(data_rows), 4)
        self.assertIn("Deck One", data_rows[0])   # rank 1: highest score
        self.assertIn("Deck Four", data_rows[3])
        self.assertIn("60.0", data_rows[1])
        self.assertIn("Tier validation (4 labelled decks)", md)
        self.assertIn("Spearman **1.00**", md)

    # ---------- ladder-h2h.py ----------

    def test_h2h_matrix_symmetric_and_counts(self):
        h2h = load_mod("ladder_h2h", "ladder-h2h.py")
        self.patch_root(h2h)
        matches = [
            ("u1", "u2", 0), ("u1", "u2", 0), ("u1", "u2", 1),      # u1 2-1 vs u2
            ("u3", "u1", 0),                                        # seat alternation
            ("u2", "u3", None),                                     # draw: not in matrix
        ]
        self.fx.batch("hh", ratings=[(u, 50.0, 0) for u in UUIDS], matches=matches)
        out = os.path.join(self.fx.root, "out-h2h.md")
        argv = sys.argv
        sys.argv = ["ladder-h2h.py", "hh", "--out", out]
        try:
            h2h.main()
        finally:
            sys.argv = argv
        md = open(out).read()
        self.assertIn("| 1 | Deck One |", md)          # row includes rank before the name
        self.assertIn("1 drawn matches are not shown", md)
        matrix_rows = [l for l in md.splitlines() if re.match(r"^\| \d+ \| Deck (One|Two|Three|Four) \|.+—", l)]
        self.assertEqual(len(matrix_rows), 4)          # matrix rows carry the diagonal
        self.assertTrue(any("2-1" in l for l in matrix_rows))
        self.assertTrue(any("1-2" in l for l in matrix_rows))

    def test_h2h_reads_legacy_result_files(self):
        """Batches predating the journal layout keep their matches/<id>/result.json files."""
        h2h = load_mod("ladder_h2h", "ladder-h2h.py")
        self.patch_root(h2h)
        self.fx.batch("hhleg", ratings=[(u, 50.0, 0) for u in UUIDS],
                      matches=[("u1", "u2", 0), ("u1", "u2", 1)], legacy=True)
        out = os.path.join(self.fx.root, "out-h2h-legacy.md")
        argv = sys.argv
        sys.argv = ["ladder-h2h.py", "hhleg", "--out", out]
        try:
            h2h.main()
        finally:
            sys.argv = argv
        md = open(out).read()
        self.assertTrue(any("1-1" in l for l in md.splitlines()))

    def test_iter_results_skips_torn_trailing_line(self):
        """A crashed batch's journal can end mid-line; the reader skips it."""
        import gzip
        import sim_results_io
        bdir = os.path.join(self.fx.sim, "torn")
        os.makedirs(bdir)
        lines = (json.dumps({"deckUuidA": "u1", "deckUuidB": "u2", "winnerIndex": 0, "endCause": "KEYS"},
                            separators=(",", ":")) + "\n"
                 + '{"deckUuidA": "u1", "seed": 43,')
        with gzip.open(os.path.join(bdir, "matches.jsonl.gz"), "wt", encoding="utf-8") as f:
            f.write(lines)
        results = list(sim_results_io.iter_results("torn", self.fx.root))
        self.assertEqual(len(results), 1)
        self.assertEqual(results[0]["winnerIndex"], 0)

    def test_iter_results_falls_back_to_plain_journal(self):
        """A batch that crashed before compression still has plain matches.jsonl."""
        import sim_results_io
        bdir = os.path.join(self.fx.sim, "plain")
        os.makedirs(bdir)
        with open(os.path.join(bdir, "matches.jsonl"), "w") as f:
            f.write(json.dumps({"winnerIndex": 1, "endCause": "KEYS"}, separators=(",", ":")) + "\n")
        results = list(sim_results_io.iter_results("plain", self.fx.root))
        self.assertEqual(len(results), 1)
        self.assertEqual(results[0]["winnerIndex"], 1)

    # ---------- ladder-html.py ----------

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

    def test_detect_prev(self):
        html = load_mod("ladder_html", "ladder-html.py")
        self.patch_root(html)
        self.build_two_ladders()
        self.assertEqual(html.detect_prev("new"), "old")

    def test_ladder_html_data_and_template(self):
        html = load_mod("ladder_html", "ladder-html.py")
        self.patch_root(html)
        self.build_two_ladders()
        tiers_path = os.path.join(self.fx.root, "docs", "deck-pool", "cota-tiers.json")
        json.dump({"u1": 6, "u2": 5, "u3": 2, "u4": 0}, open(tiers_path, "w"))
        out = os.path.join(self.fx.root, "docs", "deck-pool", "cota-ladder.html")
        argv = sys.argv
        sys.argv = ["ladder-html.py", "new", "--tiers", tiers_path, "--out", out]
        try:
            html.main()
        finally:
            sys.argv = argv
        page = open(out).read()
        self.assertNotIn("__DATA__", page)
        self.assertNotIn("__TITLE__", page)
        # the stylesheet and app script are external, shared next to the page
        self.assertIn('<link rel="stylesheet" href="ladder.css">', page)
        self.assertIn('<script src="ladder.js"></script>', page)
        dirn = os.path.dirname(out)
        self.assertTrue(os.path.exists(os.path.join(dirn, "ladder.css")))
        js_path = os.path.join(dirn, "ladder.js")
        self.assertTrue(os.path.exists(js_path))
        payload = json.loads(re.search(
            r'<script id="data" type="application/json">(.*?)</script>', page, re.S).group(1))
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

    def test_ladder_html_without_prev(self):
        html = load_mod("ladder_html", "ladder-html.py")
        self.patch_root(html)
        self.fx.batch("solo", ratings=[(u, 50.0, 0) for u in UUIDS],
                      matches=[("u1", "u2", 0), ("u2", "u1", 0)])
        out = os.path.join(self.fx.root, "solo.html")
        argv = sys.argv
        sys.argv = ["ladder-html.py", "solo", "--out", out]
        try:
            html.main()
        finally:
            sys.argv = argv
        payload = json.loads(re.search(
            r'<script id="data" type="application/json">(.*?)</script>',
            open(out).read(), re.S).group(1))
        self.assertIsNone(payload["prev"])
        self.assertIsNone(payload["corr"])

    def test_ladder_html_stamp(self):
        html = load_mod("ladder_html", "ladder-html.py")
        self.patch_root(html)
        self.fx.batch("stamped", ratings=[(u, 50.0, 0) for u in UUIDS],
                      matches=[("u1", "u2", 0)], completed="2026-01-02T03:04:05.6Z")
        out = os.path.join(self.fx.root, "docs", "deck-pool", "cota-ladder.html")
        argv = sys.argv
        sys.argv = ["ladder-html.py", "stamped", "--out", out, "--stamp"]
        try:
            html.main()
            html.main()   # twice: the already-stamped name must not gain a second stamp
        finally:
            sys.argv = argv
        stamped = os.path.join(self.fx.root, "docs", "deck-pool", "20260102__03_04_05-cota-ladder.html")
        self.assertTrue(os.path.exists(stamped))
        self.assertEqual([f for f in os.listdir(os.path.dirname(stamped)) if f.endswith(".html")],
                         ["20260102__03_04_05-cota-ladder.html"])
        page = open(stamped).read()
        self.assertNotIn("__DATA__", page)
        self.assertIn("Head-to-head matrix", page)
        # the shared assets live next to the stamped page too
        self.assertTrue(os.path.exists(os.path.join(os.path.dirname(stamped), "ladder.js")))

    # ---------- ladder-html-retrofit.py ----------

    def old_style_page(self, payload='{"decks":[]}'):
        """A page in the pre-externalisation layout: the template with inline style/script."""
        html = load_mod("ladder_html", "ladder-html.py")
        t = open(html.TEMPLATE, encoding="utf-8").read()
        return t.replace("__TITLE__", "T").replace("__DATA__", payload)

    def run_retrofit(self, *paths):
        rf = load_mod("ladder_html_retrofit", "ladder-html-retrofit.py")
        argv = sys.argv
        sys.argv = ["ladder-html-retrofit.py"] + list(paths)
        try:
            return rf.main()
        finally:
            sys.argv = argv

    def test_ladder_html_retrofit(self):
        d = os.path.join(self.fx.root, "docs", "deck-pool")
        page_path = os.path.join(d, "cota-ladder.html")
        open(page_path, "w").write(self.old_style_page())
        self.assertEqual(self.run_retrofit(page_path), 0)
        self.assertEqual(self.run_retrofit(page_path), 0)   # idempotent
        page = open(page_path).read()
        self.assertIn('<link rel="stylesheet" href="ladder.css">', page)
        self.assertIn('<script src="ladder.js"></script>', page)
        self.assertNotIn("<style>", page)
        self.assertIn('"decks":[]', page)      # the data payload stays inline
        css = open(os.path.join(d, "ladder.css")).read()
        self.assertIn(":root", css)
        js = open(os.path.join(d, "ladder.js")).read()
        node = shutil.which("node")
        if node:
            with tempfile.NamedTemporaryFile("w", suffix=".js", delete=False) as f:
                f.write(js)
                path = f.name
            try:
                subprocess.run([node, "--check", path], check=True, capture_output=True)
            finally:
                os.unlink(path)

    def test_ladder_html_retrofit_skips_differing_page(self):
        d = os.path.join(self.fx.root, "docs", "deck-pool")
        page_path = os.path.join(d, "cota-ladder.html")
        open(page_path, "w").write(self.old_style_page().replace(":root {", ":root,x {"))
        self.assertEqual(self.run_retrofit(page_path), 1)
        self.assertIn("<style>", open(page_path).read())     # untouched on mismatch
        self.assertFalse(os.path.exists(os.path.join(d, "ladder.css")))


class CleanSimulationsTest(unittest.TestCase):
    """clean-simulations.py keeps the newest N report-bearing batches per pool and
    never touches a batch that is still RUNNING/PENDING (regression: the cleaner
    once deleted a live ladder and the app kept writing into the rmtree)."""

    def setUp(self):
        self.fx = Fixture()
        self.fx.pool("cota", UUIDS)
        self.patched = sys.argv

    def tearDown(self):
        sys.argv = self.patched
        self.fx.close()

    def run_cleaner(self, keep="2"):
        load_mod("clean_simulations", "clean-simulations.py")
        sys.argv = ["clean-simulations.py", "--root", self.fx.sim, "--keep", keep]
        sys.modules["clean_simulations"].main()

    def test_keeps_newest_n_per_pool_and_deletes_older(self):
        self.fx.batch("a", completed="2026-01-01T00:00:00Z", report=True)
        self.fx.batch("b", completed="2026-01-02T00:00:00Z", report=True)
        self.fx.batch("c", completed="2026-01-03T00:00:00Z", report=True)
        self.run_cleaner()
        self.assertEqual(sorted(os.listdir(self.fx.sim)), ["b", "c", "pools"])

    def test_running_and_pending_batches_are_never_deleted(self):
        self.fx.batch("old-running", completed="2026-01-01T00:00:00Z", status="RUNNING")
        self.fx.batch("old-pending", completed="2026-01-01T00:00:00Z", status="PENDING")
        self.fx.batch("a", completed="2026-01-02T00:00:00Z", report=True)
        self.fx.batch("b", completed="2026-01-03T00:00:00Z", report=True)
        self.run_cleaner()
        self.assertEqual(sorted(os.listdir(self.fx.sim)), ["a", "b", "old-pending", "old-running", "pools"])

    def test_batch_finishing_during_the_scan_is_kept(self):
        # The app writes the report and then marks the batch completed; both can happen while the cleaner looks.
        self.fx.batch("finishing", completed="2026-01-09T00:00:00Z", status="RUNNING")
        load_mod("clean_simulations", "clean-simulations.py")
        cleaner = sys.modules["clean_simulations"]
        pools = cleaner.current_pools

        def finish_then_list_pools(root):
            self.fx.batch("finishing", completed="2026-01-09T00:00:00Z", report=True)
            return pools(root)

        cleaner.current_pools = finish_then_list_pools
        sys.argv = ["clean-simulations.py", "--root", self.fx.sim, "--keep", "2"]
        cleaner.main()
        self.assertIn("finishing", os.listdir(self.fx.sim))

    def test_retired_pool_composition_is_deleted(self):
        # The batch's deck set matches no stored pool: the pool has changed since it ran.
        self.fx.batch("retired", pool=["zz1", "zz2"], completed="2026-01-05T00:00:00Z", report=True)
        self.fx.batch("current", completed="2026-01-06T00:00:00Z", report=True)
        self.run_cleaner()
        self.assertEqual(sorted(os.listdir(self.fx.sim)), ["current", "pools"])


if __name__ == "__main__":
    unittest.main(verbosity=2)
