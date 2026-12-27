import glob
import json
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
        self.assertIn("publishing latest ladder: newer", done.stdout)
        self.assertIn("previous ladder auto-detected: older", done.stdout)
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

    def pool_file(self, name, uuids):
        with open(os.path.join(self.fx.root, f"{name}-pool.txt"), "w") as f:
            f.write("# seed list\n" + "".join(u + "\n" for u in uuids))

    def rerun_answers(self, response, batch=None):
        """A stand-in for rerun-ladder.sh: notes the pool, drops [batch] on disk and prints [response]."""
        root = self.fx.root
        if batch:
            self.ladder(batch, 5)
            shutil.move(os.path.join(self.fx.sim, batch), os.path.join(root, "pending"))
        with open(os.path.join(root, "tools", "rerun-ladder.sh"), "w") as f:
            f.write(f'echo "$POOL" > "{root}/rerun-pool"\n'
                    + (f'mv "{root}/pending" "{self.fx.sim}/{batch}"\n' if batch else "")
                    + f"echo '{json.dumps(response)}'\n")

    def baseline_pages(self):
        return ["20260105__00_00_00-aoa-ladder.html", "aoa-ladder.html", "aoa-ladder.md", "ladder.css", "ladder.js"]

    def test_without_a_previous_ladder_it_publishes_a_baseline(self):
        self.ladder("only", 1)
        done = self.publish("only")
        self.assertEqual(done.returncode, 0, done.stderr)
        self.assertIn("publishing the baseline", done.stdout)
        self.assertEqual(self.pages(), ["20260101__00_00_00-cota-ladder.html", "cota-ladder.html",
                                        "cota-ladder.md", "ladder.css", "ladder.js"])
        self.assertEqual(glob.glob(os.path.join(self.fx.root, "docs", "fidelity", "*")), [])

    def test_runs_a_ladder_when_there_is_none(self):
        self.rerun_answers({"batchUuid": "fresh", "status": "COMPLETED", "timedOut": False, "failedCount": 0},
                           batch="fresh")
        done = self.publish("", "", "aoa")
        self.assertEqual(done.returncode, 0, done.stderr)
        self.assertEqual(read(os.path.join(self.fx.root, "rerun-pool")).strip(), "aoa")
        self.assertIn("publishing the baseline", done.stdout)
        self.assertEqual(self.pages(), self.baseline_pages())

    def test_another_pools_ladder_is_not_published_under_this_name(self):
        self.pool_file("cota", UUIDS)
        self.pool_file("aoa", UUIDS[:2])
        self.ladder("cota-run", 9)
        self.rerun_answers({"batchUuid": "fresh", "status": "COMPLETED"}, batch="fresh")
        # the fresh batch of the fixture carries the aoa decks
        meta_path = os.path.join(self.fx.root, "pending", "batch.json")
        meta = json.loads(read(meta_path))
        meta["deckPool"] = meta["deckPool"][:2]
        with open(meta_path, "w") as f:
            json.dump(meta, f)
        done = self.publish("", "", "aoa")
        self.assertEqual(done.returncode, 0, done.stderr)
        self.assertIn("publishing latest ladder: fresh", done.stdout)
        self.assertEqual(self.pages(), self.baseline_pages())

    def test_a_failed_ladder_run_writes_nothing(self):
        self.rerun_answers({"error": "Pool deck not imported: u1"})
        done = self.publish()
        self.assertNotEqual(done.returncode, 0)
        self.assertIn("Pool deck not imported: u1", done.stderr)
        self.assertEqual(self.pages(), [])

    def test_a_previous_ladder_that_is_not_on_disk_is_refused(self):
        self.ladder("only", 1)
        done = self.publish("only", "gone")
        self.assertEqual(done.returncode, 1)
        self.assertIn("no batch.json for previous ladder gone", done.stderr)
        self.assertEqual(self.pages(), [])

    def test_an_unknown_batch_is_refused(self):
        done = self.publish("nope", "also-nope")
        self.assertEqual(done.returncode, 1)
        self.assertIn("no batch.json for nope", done.stderr)


if __name__ == "__main__":
    unittest.main()
