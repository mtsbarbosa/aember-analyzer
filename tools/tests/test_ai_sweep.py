import os
import tempfile
import types
import unittest
from unittest import mock

from support import FakeApi, load_tool, output_of, run_tool

HEADER = "group\tsetting\tdefault\tvalue\tdecks\tpaired_games\tdiff_pct\tci_pct\tverdict\tseconds\n"
DECKS = {"a": ("Alpha", []), "b": ("Beta", []), "c": ("Gamma", [])}


class AiSweepTest(unittest.TestCase):
    def setUp(self):
        self.sweep = load_tool("ai-sweep.py")
        self.ab = load_tool("ai-ab.py")
        scratch = tempfile.TemporaryDirectory()
        self.addCleanup(scratch.cleanup)
        self.tsv = os.path.join(scratch.name, "sweep.tsv")

    def ai_ab(self, api):
        """subprocess.run for the sweep that runs the real ai-ab in this process, so its output format is the real one."""
        def run(cmd, **_):
            with mock.patch.object(self.ab, "get", api.get), mock.patch.object(self.ab, "post", api.post):
                out = output_of(run_tool, self.ab, *cmd[2:], "--workers", "1")
            return types.SimpleNamespace(returncode=0, stdout=out, stderr="")

        return mock.patch.object(self.sweep.subprocess, "run", run)

    def options(self, **changes):
        options = dict(pool="all", games=16, seed=1, stop=0.5, touched=4, out=self.tsv, confirm=None)
        return types.SimpleNamespace(**{**options, **changes})

    def test_variants(self):
        self.assertEqual(self.sweep.variants("reapWeight", "Double", 1.0), [0.5, 2.0])
        self.assertEqual(self.sweep.variants("elusivePopShare", "Double", 0.6), [0.3, 1.0])
        self.assertEqual(self.sweep.variants("houseShare", "Double", 1.0), [0.5])
        self.assertEqual(self.sweep.variants("minMars", "Int", 0), [1])
        self.assertEqual(self.sweep.variants("bonus", "Double", 0), [0.3, 1.0])

    def test_reads_the_settings_of_the_app(self):
        found = {name: (group, kind) for group, name, kind, _ in self.sweep.settings()}
        self.assertEqual(found["reapWeight"], ("CoreWeights", "Double"))
        self.assertGreater(len(found), 100)

    def test_reads_what_ai_ab_prints_when_stopping(self):
        api = FakeApi(DECKS, winner=lambda a, b, q: 1 if "tactical:x=2" in (q["aiA"], q["aiB"]) and q["aiB"] != "tactical" else 0)
        with self.ai_ab(api):
            rows = self.sweep.run("x", [2], self.options(games=800))
        value, decks, games, mean, half, verdict = rows[0]
        self.assertEqual((value, decks, verdict), (2, 3, "gain"))
        self.assertGreater(float(mean), 0)

    def test_a_setting_that_changes_no_game(self):
        with self.ai_ab(FakeApi(DECKS)):
            rows = self.sweep.run("x", [2, 3], self.options())
        self.assertEqual([r[5] for r in rows], ["changes no game"] * 2)

    def test_a_failing_run_is_an_error(self):
        failed = types.SimpleNamespace(returncode=1, stdout="", stderr="trace\nboom")
        with mock.patch.object(self.sweep.subprocess, "run", lambda *a, **k: failed):
            with self.assertRaisesRegex(RuntimeError, "boom"):
                self.sweep.run("x", [2], self.options())

    def test_confirm_reruns_only_the_gains(self):
        sweep_file = self.tsv + ".sweep"
        with open(sweep_file, "w") as f:
            f.write(HEADER)
            f.write("CoreWeights\treapWeight\t1.0\t2.0\t3\t48\t+1.00\t0.50\tgain\t9\n")
            f.write("CoreWeights\tfightWeight\t1.0\t2.0\t3\t48\t-1.00\t0.50\tloss\t9\n")
        ran = []

        def run(name, values, a):
            ran.append((name, values))
            return [(values[0], 3, "48", "+0.80", "0.40", "gain")]

        with mock.patch.object(self.sweep, "run", run):
            output_of(self.sweep.confirm, self.options(confirm=sweep_file))
            output_of(self.sweep.confirm, self.options(confirm=sweep_file))   # already confirmed: not run again
        self.assertEqual(ran, [("reapWeight", ["2.0"])])
        with open(self.tsv) as f:
            self.assertIn("reapWeight\t1.0\t2.0\t3\t48\t+0.80", f.read())


if __name__ == "__main__":
    unittest.main()
