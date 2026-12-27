import json
import os
import tempfile
import unittest
from collections import Counter, defaultdict
from unittest import mock

from support import FakeApi, load_tool, output_of, run_tool

CARDS = [
    {"id": "urchin", "type": "creature", "house": "Shadows", "text": "Play: Steal 1<A>."},
    {"id": "library", "type": "action", "house": "Shadows", "text": "Play: Draw 2 cards."},
    {"id": "guard", "type": "creature", "house": "Shadows", "text": "Reap: Steal 1<A>."},
]
MESSAGES = [
    "--- Turn 1 / Round 1 - Player A ---",
    "Player A's hand: Urchin, Library, Guard",
    "Player A chooses SHADOWS",
    "Player A plays Urchin",
    "Player A plays Library",
    "Player A discards guard",
]


class PlayOrderAuditTest(unittest.TestCase):
    def setUp(self):
        self.audit = load_tool("play-order-audit.py")

    def test_families(self):
        families = self.audit.families_of
        self.assertEqual(families(CARDS[0]), {"STEAL"})
        self.assertEqual(families(CARDS[1]), {"DRAW"})
        self.assertEqual(families(CARDS[2]), set())     # a creature's reap text is not a play effect

    def test_reads_ordering_from_a_turn(self):
        cards = {c["id"]: c for c in CARDS}
        stats, detail = defaultdict(Counter), defaultdict(lambda: defaultdict(Counter))
        self.audit.analyse([{"message": m} for m in MESSAGES], cards,
                           lambda card: self.audit.families_of(cards[card]), stats, detail)
        self.assertEqual(stats["STEAL"]["into_zero"], 1)   # the opponent had no amber
        self.assertEqual(stats["DRAW"]["late"], 1)         # played after another card
        self.assertEqual(detail["ALL"]["guard"]["in_hand"], 1)

    def test_run_over_a_pool(self):
        api = FakeApi({"a": ("Alpha", []), "b": ("Beta", [])},
                      result=lambda a, b, q: {"gameState": {"log": [{"message": m} for m in MESSAGES]}})
        with tempfile.TemporaryDirectory() as scratch:
            pack, out_json = os.path.join(scratch, "pack.json"), os.path.join(scratch, "out.json")
            with open(pack, "w") as f:
                json.dump({"cards": CARDS}, f)
            with mock.patch.object(self.audit, "get", api.get), mock.patch.object(self.audit, "PACKS", pack):
                out = output_of(run_tool, self.audit, "--matches", "3", "--json", out_json)
            with open(out_json) as f:
                self.assertEqual(json.load(f)["DRAW"]["late"], 3)
        self.assertIn("3 matches, pool cota (2 decks)", out)
        self.assertIn("into opponent with 0 amber: 3/3 (100%)", out)


if __name__ == "__main__":
    unittest.main()
