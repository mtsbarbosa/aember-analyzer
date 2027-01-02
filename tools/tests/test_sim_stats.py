import json
import os
import unittest
import urllib.error
import urllib.request
from pathlib import Path
from unittest import mock

from support import UUIDS, ToolTestCase, load_tool


class SimStatsTest(ToolTestCase):
    def setUp(self):
        super().setUp()
        self.stats = self.tool("sim_stats.py")
        self.state = Path(self.fx.root) / "docs" / "statistics.json"
        self.report = Path(self.fx.root) / "docs" / "statistics.md"
        for name, value in (("ROOT", Path(self.fx.root)), ("STATE", self.state), ("REPORT", self.report)):
            patcher = mock.patch.object(self.stats, name, value)
            patcher.start()
            self.addCleanup(patcher.stop)

    def tracked(self):
        return json.loads(self.state.read_text())["tracked"]

    def test_add_accumulates_and_renders_the_page(self):
        self.stats.add("ab", 100)
        self.stats.add("ab", 50)
        self.stats.add("ladder", 0)
        self.assertEqual(self.tracked(), {"ab": 150})
        self.assertIn("| Paired A/B tests | 150 |", self.report.read_text())

    def test_track_counts_only_simulations_that_answered(self):
        saved = []
        with mock.patch.object(urllib.request, "urlopen", lambda req, *a, **kw: "response"), \
                mock.patch.object(self.stats.atexit, "register", saved.append):
            self.stats.track("probe")
            urllib.request.urlopen("http://app/api/simulate/a/b?seed=1")
            urllib.request.urlopen(urllib.request.Request("http://app/api/simulate/a/b?seed=2"))
            urllib.request.urlopen("http://app/api/decks")
            saved[0]()
        self.assertEqual(self.tracked(), {"probe": 2})

    def test_track_counts_every_match_of_a_batch_request(self):
        saved = []

        def app(req, *a, **kw):
            if b"broken" in req.data:
                raise urllib.error.HTTPError(req.full_url, 400, "a match failed", None, None)
            return "response"

        def batch(*decks):
            body = json.dumps({"matches": [{"deckA": d} for d in decks]}).encode()
            return urllib.request.Request("http://app/api/simulate/batch", data=body)

        with mock.patch.object(urllib.request, "urlopen", app), \
                mock.patch.object(self.stats.atexit, "register", saved.append):
            self.stats.track("ab")
            urllib.request.urlopen(batch("a", "b", "c"))
            urllib.request.urlopen(batch("d", "e"))
            with self.assertRaises(urllib.error.HTTPError):
                urllib.request.urlopen(batch("broken"))
            saved[0]()
        self.assertEqual(self.tracked(), {"ab": 5})

    def test_first_player_matches_java_util_random(self):
        # new java.util.Random(seed); nextInt(2); nextInt(2)
        self.assertEqual([self.stats.first_player(seed) for seed in (0, 1, 42, 12345)], [1, 0, 0, 1])

    def test_facts_of_a_ladder(self):
        game = {"reaps": 3, "fights": 1, "cardsPlayed": 5, "cardsDiscarded": 1, "keysForged": 3,
                "housesChosen": {"DIS": 4}}
        bdir = self.fx.batch("facts", ratings=[(u, 50.0 + i, 1) for i, u in enumerate(UUIDS)])
        with open(os.path.join(bdir, "matches.jsonl"), "w") as f:
            for seed, winner in ((1, 0), (2, 1)):
                f.write(json.dumps({"deckUuidA": "u1", "deckUuidB": "u2", "winnerIndex": winner, "seed": seed,
                                    "rounds": 9, "endCause": "KEYS", "statistics": [game, game]}) + "\n")
        self.stats.facts("facts")
        sections = dict(json.loads(self.state.read_text())["facts"]["sections"])
        self.assertIn(["Matches in this ladder", "2"], sections["The games"])
        self.assertIn(["Keys forged", "12"], sections["The games"])
        self.assertIn("## Curious statistics", self.report.read_text())


if __name__ == "__main__":
    unittest.main()
