import os
import tempfile
import unittest
from unittest import mock

from support import FakeApi, load_tool, output_of, run_tool

DECKS = {"a": ("Alpha", []), "b": ("Beta", [])}


def match(deck_a, deck_b, query):
    """One turn of each side; Alpha does the same things in either seat and wins."""
    me, other = ("A", "B") if deck_a == "a" else ("B", "A")
    messages = [
        f"--- Turn 1 / Round 1 - Player {me} ---",
        f"Player {me} chooses DIS",
        f"Player {me} plays Anger",
        f"Player {me} reaps with dust-imp for 1 amber (Player {me}: 0 -> 1)",
        f"Player {me} steals 2 amber from Player {other}",
        f"Player {me} forges a key! Keys: 1 (Player {me}: 6 -> 0)",
        f"Player {me} discards punch",
        f"Player {other} steals 1 amber from Player {me}",
    ]
    return {"gameState": {"winnerIndex": 0 if me == "A" else 1, "round": 8,
                          "log": [{"message": m, "round": 3} for m in messages]}}


class ProbeDeckTest(unittest.TestCase):
    def setUp(self):
        self.probe = load_tool("probe-deck.py")
        api = FakeApi(DECKS, result=match)
        patcher = mock.patch.object(self.probe, "get", api.get)
        patcher.start()
        self.addCleanup(patcher.stop)

    def test_card_names_are_turned_into_ids(self):
        self.assertEqual(self.probe.slug("Nature's Call"), "nature-s-call")
        self.assertEqual(self.probe.slug("Speed Sigil (enters ready)"), "speed-sigil")
        self.assertEqual(self.probe.slug("Dæmo-Saurus"), "dmo-saurus")

    def test_report_of_both_seats(self):
        with tempfile.TemporaryDirectory() as saved:
            out = output_of(run_tool, self.probe, "Alpha", "--matches", "2", "--save", saved)
            self.assertEqual(sorted(os.listdir(saved)), ["000.json", "001.json"])
        self.assertIn("2-0 (100%)  avg rounds 8.0", out)
        self.assertIn("'reap': 1.0", out)
        self.assertIn("'steal': 2.0", out)
        self.assertIn("'stolen from me': 1.0", out)
        self.assertIn("keys forged per game me: 1.00; mean round of forges: 3.0", out)
        self.assertIn("house choices per game: {'DIS': 1.0}", out)
        self.assertRegex(out, r"anger\s+2\s+100\s+2\s+0\s+0\s+0")
        self.assertRegex(out, r"punch\s+0\s+0\s+0\s+2\s+0\s+0")

    def test_an_unknown_deck_is_refused(self):
        with self.assertRaisesRegex(SystemExit, "deck match"):
            run_tool(self.probe, "Omega")


if __name__ == "__main__":
    unittest.main()
