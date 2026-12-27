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

    def run_ab(self, *args):
        return output_of(run_tool, self.ab, *args, "--workers", "1")

    def test_a_variant_that_always_wins_is_measured_as_such(self):
        out = self.run_ab("--decks", "Alpha", "--b", "tactical:better=true", "--games", "4")
        # A wins the two games from seat 0, B all four.
        self.assertIn("A 50.0%  B 100.0%  diff +50.0%", out)
        self.assertIn("all 1 decks, 4 paired games: B - A = +50.00%", out)

    def test_both_variants_play_the_same_seats_and_seeds(self):
        self.run_ab("--decks", "Alpha", "--b", "tactical:better=true", "--games", "4", "--seed", "70")
        sims = [p for p in self.api.requests if "/simulate/" in p]
        base = [p.replace("tactical%3Abetter%3Dtrue", "tactical") for p in sims[4:]]
        self.assertEqual(sims[:4], base)
        self.assertEqual([p.split("seed=")[1].split("&")[0] for p in sims[:4]], ["70", "71", "72", "73"])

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
