import json
import os
import shutil
import unittest

from support import UUIDS, ToolTestCase, read


class LadderBaselineTest(ToolTestCase):
    def setUp(self):
        super().setUp()
        self.baseline = self.tool("ladder-baseline.py")
        self.stored = os.path.join(self.fx.root, "baselines", "cota")

    def ladder(self, uuid, day, **options):
        bdir = self.fx.batch(uuid, ratings=[(u, 50.0 + i, 1) for i, u in enumerate(UUIDS)],
                             matches=[("u1", "u2", 0)], completed=f"2026-01-{day:02d}T00:00:00Z", **options)
        meta = json.loads(read(os.path.join(bdir, "batch.json")))
        meta.update(uuid=uuid, pairAggregates=[{"winsA": 1}], deckAggregates=[{"wins": 1}])
        with open(os.path.join(bdir, "batch.json"), "w") as f:
            json.dump(meta, f)

    def meta(self, directory):
        return json.loads(read(os.path.join(directory, "batch.json")))

    def test_saves_only_what_a_comparison_needs(self):
        self.ladder("run", 1)
        self.baseline.save("run", "cota")
        self.assertEqual(sorted(os.listdir(self.stored)), ["batch.json", "ratings.json"])
        self.assertEqual(self.meta(self.stored)["uuid"], "run")
        self.assertNotIn("pairAggregates", self.meta(self.stored))
        self.assertNotIn("deckAggregates", self.meta(self.stored))

    def test_an_older_or_failed_ladder_does_not_replace_it(self):
        self.ladder("current", 5)
        self.ladder("older", 1)
        self.ladder("broken", 9, failed=1)
        for uuid in ("current", "older", "broken"):
            self.baseline.save(uuid, "cota")
        self.assertEqual(self.meta(self.stored)["uuid"], "current")

    def test_restores_a_missing_batch_and_leaves_a_present_one_alone(self):
        self.ladder("run", 1)
        self.baseline.save("run", "cota")
        on_disk = os.path.join(self.fx.sim, "run")
        self.baseline.restore()
        self.assertIn("matches.jsonl.gz", os.listdir(on_disk))
        self.assertIn("pairAggregates", self.meta(on_disk))  # not overwritten by the trimmed copy
        shutil.rmtree(on_disk)
        self.baseline.restore()
        self.assertEqual(sorted(os.listdir(on_disk)), ["batch.json", "ratings.json"])


if __name__ == "__main__":
    unittest.main()
