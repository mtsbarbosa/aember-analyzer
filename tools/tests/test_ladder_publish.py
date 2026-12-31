import glob
import json
import os
import shutil
import subprocess
import unittest

from support import TOOLS, UUIDS, Fixture, read

SCRIPTS = ["ladder-publish.sh", "ladder-report.py", "ladder-compare.py", "ladder-html.py",
           "ladder-html.template.html", "ladder-baseline.py", "ladder-rotate.py", "ratings_io.py", "sim_results_io.py", "matchup_discounts.py"]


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

    def test_the_first_publish_of_a_fresh_repository(self):
        shutil.rmtree(os.path.join(self.fx.root, "docs"))  # nothing published yet, not even the folders
        self.ladder("only", 1)
        done = self.publish("only")
        self.assertEqual(done.returncode, 0, done.stderr)
        self.assertIn("deleted 0 old ladder pages and 0 old comparison tables", done.stdout)
        self.assertIn("20260101__00_00_00-cota-ladder.html", self.pages())

    def test_publishing_rotates_everything_over_the_limit(self):
        fidelity = os.path.join(self.fx.root, "docs", "fidelity")
        os.makedirs(fidelity)
        for day in range(1, 31):
            for path in (os.path.join(self.fx.deck_pool, f"202501{day:02d}__00_00_00-aoa-ladder.html"),
                         os.path.join(fidelity, f"202501{day:02d}__00_00_00-ladder-aoa-vs-abc.txt")):
                with open(path, "w") as f:
                    f.write("an old file without data")
        self.ladder("previous", 1)
        self.ladder("new", 2)
        done = self.publish("new", "", "aoa")
        self.assertEqual(done.returncode, 0, done.stderr)
        # 30 old and this one: the 16 oldest go, not only one
        self.assertIn("deleted 16 old ladder pages and 16 old comparison tables", done.stdout)
        stamped = [name for name in self.pages() if name.startswith("20")]
        self.assertEqual(len(stamped), 15)
        self.assertEqual((stamped[0], stamped[-1]),
                         ("20250117__00_00_00-aoa-ladder.html", "20260102__00_00_00-aoa-ladder.html"))
        comparisons = sorted(os.listdir(fidelity))
        self.assertEqual(len(comparisons), 15)
        self.assertEqual((comparisons[0], comparisons[-1]),
                         ("20250117__00_00_00-ladder-aoa-vs-abc.txt", "20260102__00_00_00-ladder-aoa-vs-previous.txt"))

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

    def stored(self, pool="cota"):
        return json.loads(read(os.path.join(self.fx.root, "baselines", pool, "batch.json")))["uuid"]

    def test_publishing_replaces_the_tracked_baseline(self):
        self.ladder("older", 1)
        self.publish("older")
        self.assertEqual(self.stored(), "older")
        self.ladder("newer", 2)
        done = self.publish("newer")
        self.assertEqual(done.returncode, 0, done.stderr)
        self.assertEqual(self.stored(), "newer")

    def test_compares_to_a_baseline_that_is_only_in_the_repository(self):
        self.ladder("published", 1)
        self.publish("published")
        shutil.rmtree(os.path.join(self.fx.sim, "published"))  # as on another machine
        self.ladder("new", 3)
        done = self.publish()
        self.assertEqual(done.returncode, 0, done.stderr)
        self.assertIn("publishing latest ladder: new", done.stdout)
        self.assertIn("previous ladder auto-detected: published", done.stdout)

    def test_the_baseline_wins_over_a_later_unpublished_ladder(self):
        self.ladder("published", 1)
        self.publish("published")
        self.ladder("experiment", 2)
        self.ladder("new", 3)
        done = self.publish("new")
        self.assertIn("previous ladder auto-detected: published", done.stdout)

    def test_with_only_older_runs_than_the_baseline_it_runs_a_ladder(self):
        self.ladder("published", 4)
        self.publish("published")
        shutil.rmtree(os.path.join(self.fx.sim, "published"))  # pulled from another machine
        self.ladder("stale", 1)
        self.rerun_answers({"batchUuid": "fresh", "status": "COMPLETED"}, batch="fresh")
        done = self.publish()
        self.assertEqual(done.returncode, 0, done.stderr)
        self.assertIn("publishing latest ladder: fresh", done.stdout)  # neither "stale" nor the restored copy
        self.assertIn("previous ladder auto-detected: published", done.stdout)
        self.assertEqual(self.stored(), "fresh")

    def test_publishing_an_older_batch_by_id_keeps_the_baseline(self):
        self.ladder("older", 1)
        self.ladder("newer", 2)
        self.publish("newer")
        done = self.publish("older")
        self.assertEqual(done.returncode, 0, done.stderr)
        self.assertEqual(self.stored(), "newer")

    def test_a_baseline_with_other_settings_is_not_compared_with(self):
        self.ladder("same", 1)
        self.ladder("published", 2, config=(10, "tactical", True))
        self.publish("published")
        self.ladder("new", 3)
        done = self.publish("new")
        self.assertIn("previous ladder auto-detected: same", done.stdout)

    def test_an_unknown_batch_is_refused(self):
        done = self.publish("nope", "also-nope")
        self.assertEqual(done.returncode, 1)
        self.assertIn("no batch.json for nope", done.stderr)


if __name__ == "__main__":
    unittest.main()
