import io
import unittest
import urllib.error
from unittest import mock

from support import load_tool, output_of, run_tool


class PositionsTest(unittest.TestCase):
    def setUp(self):
        self.positions = load_tool("positions.py")

    def test_record_counts_the_rollout_games(self):
        answer = {"positions": 10, "matches": 5, "seconds": 1, "rejected": 0, "games": 4000}
        with mock.patch.object(self.positions, "post", return_value=answer) as post, \
                mock.patch.object(self.positions.sim_stats, "add") as add:
            out = output_of(run_tool, self.positions, "record", "house-1", "--positions", "10", "--per-match", "3")
        path, body = post.call_args.args
        self.assertEqual(path, "/api/positions/record")
        self.assertEqual((body["name"], body["positions"], body["perMatch"], body["kind"]), ("house-1", 10, 3, "house"))
        add.assert_called_once_with("positions", 4000)
        self.assertIn("10 positions from 5 matches", out)

    def test_screen_lists_the_worst_choices(self):
        answer = [{"ai": "tactical:x=1", "positions": 10, "changed": 2, "better": 1, "worse": 1, "gain": -0.5,
                   "half": 0.2, "unknown": 0,
                   "worst": [{"id": "p7", "base": "DIS", "variant": "MARS", "valueBase": 60, "valueVariant": 40}]}]
        with mock.patch.object(self.positions, "post", return_value=answer) as post:
            out = output_of(run_tool, self.positions, "screen", "house-1", "--b", "tactical:x=1", "--show")
        self.assertEqual(post.call_args.args, ("/api/positions/house-1/screen",
                                               {"ai": ["tactical:x=1"], "base": "tactical"}))
        self.assertIn("2 choices differ (1 better, 1 worse), gain -0.500", out)
        self.assertIn("p7: DIS (60%) -> MARS (40%)", out)

    def test_an_error_of_the_app_is_shown(self):
        error = urllib.error.HTTPError("url", 400, "bad", {}, io.BytesIO(b"no such library"))
        with mock.patch.object(self.positions.urllib.request, "urlopen", side_effect=error):
            with self.assertRaisesRegex(SystemExit, "400: no such library"):
                self.positions.post("/api/positions/x/screen", {})


if __name__ == "__main__":
    unittest.main()
