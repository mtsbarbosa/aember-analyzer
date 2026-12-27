import unittest
from unittest import mock

from support import FakeApi, load_tool, output_of, run_tool

DECKS = {"a": ("Alpha", ["key-charge"]), "b": ("Beta", []), "c": ("Gamma", [])}
STATS = {"reaps": 4, "fights": 1, "actionAbilitiesUsed": 0, "cardsPlayed": 7, "cardsDiscarded": 2}


def log(*messages):
    return lambda a, b, q: {"gameState": {"log": [{"message": m} for m in messages]}}


class AiStyleTest(unittest.TestCase):
    def setUp(self):
        self.style = load_tool("ai-style.py")

    def run_style(self, result, *args):
        api = FakeApi(DECKS, result=result)
        with mock.patch.object(self.style, "get", api.get):
            return output_of(run_tool, self.style, *args, "--games", "5")

    def test_counts_per_game_of_both_players(self):
        out = self.run_style(lambda a, b, q: {"statistics": [STATS, STATS]}, "tactical")
        self.assertIn("reaps 8.00", out)
        self.assertIn("plays 14.00", out)
        self.assertIn("fights/reap 0.250", out)

    def test_card_plays_are_found_by_name_and_discards_by_id(self):
        result = log("Player A plays Key Charge", "Player A plays Key Charge (enters ready)",
                     "Player A discards key-charge", "Player B plays Key Charge")
        out = self.run_style(result, "tactical", "--card", "key-charge")
        self.assertIn("key-charge: 1 decks, 5 games", out)
        self.assertIn("plays 2.00  discards 1.00", out)

    def test_wipes_that_do_not_hit_the_enemy_harder(self):
        result = log("Player A's tactical AI: play Gateway to Dis wipe[hitsEnemy=3 hitsOwn=1]",
                     "Player B's tactical AI: play Gateway to Dis wipe[hitsEnemy=1 hitsOwn=1]")
        out = self.run_style(result, "tactical", "--wipes")
        self.assertIn("wipe plays 2.000 a game, not hitting the enemy harder 50.0%", out)


if __name__ == "__main__":
    unittest.main()
