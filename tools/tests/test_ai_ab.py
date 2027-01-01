import io
import unittest
from unittest import mock

from support import FakeApi, load_tool, output_of, run_tool

DECKS = {"a": ("Alpha", ["anger"]), "b": ("Beta", ["punch"]), "c": ("Gamma", ["punch"])}


def variant_wins(a, b, query):
    """The side that plays the variant wins; with the default on both sides seat 0 does."""
    return 1 if query["aiB"] == "tactical:better=true" else 0


class AiAbStatisticsTest(unittest.TestCase):
    def setUp(self):
        self.ab = load_tool("ai-ab.py")

    def test_paired_ci(self):
        mean, half = self.ab.paired_ci([1, 0, 1, 0])
        self.assertAlmostEqual(mean, 0.5)
        self.assertAlmostEqual(half, 1.96 * (1 / 3) ** 0.5 / 2)   # sample sd of 1,0,1,0 over sqrt(n)

    def test_a_single_game_has_no_interval(self):
        self.assertEqual(self.ab.paired_ci([1]), (1.0, 0.0))

    def test_verdict(self):
        self.assertEqual(self.ab.verdict(0.02, 0.01, 0.005), "gain")
        self.assertEqual(self.ab.verdict(-0.02, 0.01, 0.005), "loss")
        self.assertEqual(self.ab.verdict(0.001, 0.002, 0.005), "no effect beyond margin")
        self.assertIsNone(self.ab.verdict(0.004, 0.01, 0.005))


class AiAbRunTest(unittest.TestCase):
    def setUp(self):
        self.ab = load_tool("ai-ab.py")
        self.api = FakeApi(DECKS, winner=variant_wins)
        patcher = mock.patch.object(self.ab, "get", self.api.get)
        patcher.start()
        self.addCleanup(patcher.stop)
        post_patcher = mock.patch.object(self.ab, "post", self.api.post)
        post_patcher.start()
        self.addCleanup(post_patcher.stop)
        # load_tool caches the module, so the fallback test's BATCH=False would otherwise leak.
        self.addCleanup(setattr, self.ab, "BATCH", True)

    def run_ab(self, *args):
        return output_of(run_tool, self.ab, *args, "--workers", "1")

    def test_a_variant_that_always_wins_is_measured_as_such(self):
        out = self.run_ab("--decks", "Alpha", "--b", "tactical:better=true", "--games", "4")
        # A wins the two games from seat 0, B all four.
        self.assertIn("A 50.0%  B 100.0%  diff +50.0%", out)
        self.assertIn("all 1 decks, 4 paired games: B - A = +50.00%", out)

    def test_vs_tag_plays_every_other_deck_against_the_holders(self):
        # only Anger (Alpha) carries READY in card-tags.txt
        out = self.run_ab("--vs-tag", "READY", "--b", "tactical:better=true", "--games", "2")
        self.assertIn("against holders of READY : 1 decks", out)
        posted = [m for body in self.api.post_bodies for m in body["matches"]]
        self.assertTrue(all("a" in (m["deckA"], m["deckB"]) for m in posted))
        self.assertEqual({m["deckA"] for m in posted} | {m["deckB"] for m in posted}, {"a", "b", "c"})

    def test_both_variants_play_the_same_seats_and_seeds(self):
        self.run_ab("--decks", "Alpha", "--b", "tactical:better=true", "--games", "4", "--seed", "70")
        posted = [m for body in self.api.post_bodies for m in body["matches"]]
        self.assertEqual(len(posted), 8)

        def normalize(spec):
            """The variant name swapped back to tactical: both runs must look the same."""
            s = dict(spec)
            for side in ("aiA", "aiB"):
                if s[side] == "tactical:better=true": s[side] = "tactical"
            return (s["deckA"], s["deckB"], s["seed"], s["aiA"], s["aiB"])

        self.assertEqual([normalize(m) for m in posted[:4]], [normalize(m) for m in posted[4:]])
        self.assertEqual([m["seed"] for m in posted[:4]], [70, 71, 72, 73])

    def test_matches_go_through_the_batch_endpoint_not_per_match(self):
        self.run_ab("--decks", "Alpha", "--b", "tactical:better=true", "--games", "6")
        self.assertIn("/api/simulate/batch", self.api.requests)
        self.assertNotIn("/api/simulate/a/b", " ".join(self.api.requests))
        posted = [m for body in self.api.post_bodies for m in body["matches"]]
        self.assertEqual(len(posted), 12)  # 6 games, A and B each

    def test_large_runs_are_split_into_chunks_in_order(self):
        self.ab.CHUNK = 3
        out = self.run_ab("--decks", "Alpha", "--b", "tactical:better=true", "--games", "10")
        sizes = [len(body["matches"]) for body in self.api.post_bodies]
        self.assertEqual(sizes, [3, 3, 3, 1] * 2)  # A run and B run, each 10 games in chunks of 3
        posted = [m for body in self.api.post_bodies for m in body["matches"]]
        self.assertEqual([m["seed"] for m in posted], [5000 + i % 10 for i in range(20)])
        self.assertIn("A 50.0%  B 100.0%", out)

    def test_an_app_without_the_batch_endpoint_falls_back_per_match(self):
        import urllib.error
        def no_batch(path, body):
            raise urllib.error.HTTPError(path, 404, "no", {}, io.StringIO("{}"))
        with mock.patch.object(self.ab, "post", no_batch):
            out = self.run_ab("--decks", "Alpha", "--b", "tactical:better=true", "--games", "4")
        self.assertFalse(self.ab.BATCH)
        self.assertIn("all 1 decks, 4 paired games: B - A = +50.00%", out)
        self.assertEqual(len([p for p in self.api.requests if "/api/simulate/" in p]), 8)

    def test_batch_and_fallback_agree(self):
        """The winner rule is deterministic, so both transports must print the same result."""
        batch_out = self.run_ab("--decks", "Alpha", "--b", "tactical:better=true", "--games", "8", "--seed", "90")
        self.ab.BATCH = False
        fallback_out = self.run_ab("--decks", "Alpha", "--b", "tactical:better=true", "--games", "8", "--seed", "90")
        self.assertEqual(batch_out, fallback_out)

    def test_stop_ends_on_a_clear_gain(self):
        out = self.run_ab("--decks", "Alpha", "--b", "tactical:better=true", "--games", "800", "--stop", "0.5")
        self.assertIn("look 1/8", out)
        self.assertNotIn("look 2/8", out)
        self.assertIn("(gain; interval adjusted for 8 looks)", out)
        self.assertIn("100 of 800 paired games", out)

    def test_touched_keeps_only_the_decks_the_variant_changes(self):
        # The variant changes a game only when deck Alpha is the one playing it.
        self.api.winner = lambda a, b, q: 1 if "tactical:better=true" in (q["aiA"], q["aiB"]) and "a" == a else 0
        out = self.run_ab("--decks", "Alpha,Beta", "--b", "tactical:better=true", "--games", "10", "--touched", "4")
        self.assertIn("touched: 1 of 2 decks", out)
        self.assertIn("20 games per deck left", out)   # the games saved on Beta go to Alpha
        self.assertIn("all 1 decks, 20 paired games", out)

    def test_an_ambiguous_deck_name_is_refused(self):
        with self.assertRaisesRegex(SystemExit, "matches"):
            self.run_ab("--decks", "a", "--b", "tactical:better=true")

    def test_holders_of_a_card_are_the_targets(self):
        out = self.run_ab("--holders-of", "anger", "--b", "tactical:better=true", "--games", "2")
        self.assertIn("all 1 decks", out)

    def test_importing_the_tool_counts_nothing(self):
        import urllib.request
        self.assertEqual(urllib.request.urlopen.__module__, "urllib.request")


if __name__ == "__main__":
    unittest.main()
