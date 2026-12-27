import unittest
from unittest import mock

from support import FakeApi, load_tool, output_of, run_tool


def entry(turn, player, message):
    return {"turn": turn, "activePlayerIndex": player, "message": message}


# Player 0's imp arrives on turn 1 and dies in player 1's fight on turn 2, before it could act.
LOG = [
    entry(1, 0, "board: enter imp #1 P0"),
    entry(1, 0, "board: snapshot P0=1/2 P1=0/0"),
    entry(2, 1, "board: enter troll #2 P1"),
    entry(2, 1, "board: fight troll P1 dies=false vs imp P0 dies=true"),
    entry(2, 1, "board: destroyed imp #1 P0"),
    entry(2, 1, "board: leave imp #1 P0"),
    entry(2, 1, "board: snapshot P0=0/0 P1=1/8"),
    entry(3, 0, "nothing to see"),
    entry(4, 1, "board: snapshot P0=0/0 P1=1/8"),
]


class BoardPresenceTest(unittest.TestCase):
    def setUp(self):
        self.board = load_tool("board-presence.py")

    def test_percentile(self):
        self.assertEqual(self.board.pct([], 50), 0.0)
        self.assertEqual(self.board.pct([3, 1, 2], 50), 2)
        self.assertEqual(self.board.pct([0, 10], 70), 7)

    def test_rank_correlation(self):
        self.assertAlmostEqual(self.board.spearman([1, 2, 3], [10, 20, 30]), 1.0)
        self.assertAlmostEqual(self.board.spearman([1, 2, 3], [3, 2, 1]), -1.0)

    def test_reads_a_match_from_the_trace_lines(self):
        seats = {0: self.board.Stats(), 1: self.board.Stats()}
        self.board.analyse(LOG, 1, seats)
        loser, winner = seats[0], seats[1]
        self.assertEqual((winner.wins, loser.wins), (1, 0))
        self.assertEqual((loser.played, loser.lost_opp, loser.dead0), (1, 1, 1))
        self.assertEqual(winner.removed["fight"], 1)
        self.assertEqual((winner.alive_end, winner.life), (1, [1]))   # the troll saw one own turn
        self.assertEqual(winner.diff, [1, 1])
        self.assertEqual(winner.pdiff, [8, 8])

    def test_table_credits_each_deck(self):
        api = FakeApi({"a": ("Alpha", []), "b": ("Beta", [])},
                      result=lambda a, b, q: {"gameState": {"log": LOG, "winnerIndex": 1}})
        with mock.patch.object(self.board, "get", api.get):
            out = output_of(run_tool, self.board, "Alpha", "--matches", "2")
        row = next(line for line in out.splitlines() if line.startswith("Alpha"))
        self.assertIn("50.0", row)          # one win from each seat


if __name__ == "__main__":
    unittest.main()
