import glob
import os
import shutil
import subprocess
import unittest

from support import TOOLS, UUIDS, Fixture, read

SCRIPTS = ["ladder-publish.sh", "ladder-report.py", "ladder-compare.py", "ladder-html.py",
           "ladder-html.template.html", "ratings_io.py", "sim_results_io.py"]


class LadderPublishTest(unittest.TestCase):
    """The script works on the repository it sits in, so it runs from a copy inside the fixture."""

    def setUp(self):
        self.fx = Fixture()
        self.addCleanup(self.fx.close)
        tools = os.path.join(self.fx.root, "tools")
        os.makedirs(tools)
        for name in SCRIPTS:
            shutil.copy(os.path.join(TOOLS, name), tools)

    def ladder(self, uuid, day, **options):
        self.fx.batch(uuid, ratings=[(u, 50.0 + i, 1) for i, u in enumerate(UUIDS)],
                      matches=[("u1", "u2", 0)], completed=f"2026-01-{day:02d}T00:00:00Z", **options)

    def publish(self, *args):
        return subprocess.run(["bash", os.path.join(self.fx.root, "tools", "ladder-publish.sh"), *args],
                              capture_output=True, text=True)

    def pages(self):
        return sorted(os.listdir(self.fx.deck_pool))

    def test_publishes_the_latest_two_ladders(self):
        self.ladder("older", 1)
        self.ladder("newer", 2)
        done = self.publish()
        self.assertEqual(done.returncode, 0, done.stderr)
        self.assertIn("publishing latest ladder: newer (previous: older)", done.stdout)
        self.assertEqual(self.pages(), ["20260102__00_00_00-cota-ladder.html", "cota-ladder.html",
                                        "cota-ladder.md", "ladder.css", "ladder.js"])
        self.assertEqual(len(glob.glob(os.path.join(self.fx.root, "docs", "fidelity", "*-vs-older.txt"))), 1)

    def test_finds_the_previous_ladder_of_the_same_setup(self):
        self.ladder("same", 1)
        self.ladder("other-setup", 2, config=(10, "tactical", True))
        self.ladder("with-failures", 3, failed=2)
        self.ladder("new", 4)
        done = self.publish("new", "", "aoa")
        self.assertEqual(done.returncode, 0, done.stderr)
        self.assertIn("previous ladder auto-detected: same", done.stdout)
        self.assertIn("new", read(os.path.join(self.fx.deck_pool, "aoa-ladder.md")).splitlines()[2])

    def test_without_a_previous_ladder_nothing_is_written(self):
        self.ladder("only", 1)
        done = self.publish("only")
        self.assertNotEqual(done.returncode, 0)
        self.assertIn("no previous completed ladder", done.stderr)
        self.assertEqual(self.pages(), [])

    def test_an_unknown_batch_is_refused(self):
        done = self.publish("nope", "also-nope")
        self.assertEqual(done.returncode, 1)
        self.assertIn("no batch.json for nope", done.stderr)


if __name__ == "__main__":
    unittest.main()
