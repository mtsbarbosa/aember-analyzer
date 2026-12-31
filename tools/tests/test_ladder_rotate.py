import datetime
import os
import shutil
import unittest

from support import ToolTestCase, load_tool, output_of, run_tool


def stamp(day):
    """The file-name stamp of the [day]th day of 2026."""
    date = datetime.date(2026, 1, 1) + datetime.timedelta(days=day - 1)
    return f"{date:%Y%m%d}__10_00_00"


class LadderRotateTest(ToolTestCase):
    def setUp(self):
        super().setUp()
        self.rotate = self.tool("ladder-rotate.py")
        self.fidelity = os.path.join(self.fx.root, "docs", "fidelity")
        os.makedirs(self.fidelity)
        for pool in ("cota", "aoa"):
            self.put(self.fx.root, f"{pool}-pool.txt")

    def put(self, directory, name):
        with open(os.path.join(directory, name), "w") as f:
            f.write("x")

    def page(self, day, pool):
        self.put(self.fx.deck_pool, f"{stamp(day)}-{pool}-ladder.html")

    def comparison(self, day, label):
        self.put(self.fidelity, f"{stamp(day)}-ladder-{label}.txt")

    def pages(self):
        return sorted(os.listdir(self.fx.deck_pool))

    def comparisons(self):
        return sorted(os.listdir(self.fidelity))

    def run_rotate(self, *args):
        return output_of(run_tool, self.rotate, *args)

    def publish_history(self, count, pool="cota"):
        for day in range(1, count + 1):
            self.page(day, pool)
            self.comparison(day, f"{pool}-vs-abc")

    def test_with_nothing_published_there_is_nothing_to_do(self):
        shutil.rmtree(os.path.join(self.fx.root, "docs"))  # not even the folders
        printed = self.run_rotate()
        self.assertIn("deleted 0 old ladder pages and 0 old comparison tables", printed)
        self.assertFalse(os.path.exists(os.path.join(self.fx.root, "docs")))

    def test_up_to_the_limit_nothing_is_deleted(self):
        for count in (1, self.rotate.KEEP - 1, self.rotate.KEEP):
            with self.subTest(count=count):
                self.publish_history(count)
                printed = self.run_rotate()
                self.assertIn("deleted 0 old ladder pages and 0 old comparison tables", printed)
                self.assertEqual((len(self.pages()), len(self.comparisons())), (count, count))

    def test_everything_over_the_limit_goes_at_once(self):
        keep = self.rotate.KEEP
        for count in (keep + 1, 2 * keep, 2 * keep + 10):
            with self.subTest(count=count):
                self.publish_history(count)
                printed = self.run_rotate()
                self.assertIn(f"deleted {count - keep} old ladder pages and {count - keep} old comparison tables",
                              printed)
                newest = range(count - keep + 1, count + 1)
                self.assertEqual(self.pages(), [f"{stamp(d)}-cota-ladder.html" for d in newest])
                self.assertEqual(self.comparisons(), [f"{stamp(d)}-ladder-cota-vs-abc.txt" for d in newest])

    def test_keeps_the_newest_of_each_pool(self):
        for day in (3, 1, 2):
            self.page(day, "cota")
            self.comparison(day, "cota-vs-abc")
        self.page(1, "aoa")  # older than every cota file, but the newest of its own pool
        self.comparison(1, "aoa-vs-abc")
        printed = self.run_rotate("--keep", "2")
        self.assertEqual(self.pages(), [f"{stamp(1)}-aoa-ladder.html", f"{stamp(2)}-cota-ladder.html",
                                        f"{stamp(3)}-cota-ladder.html"])
        self.assertEqual(self.comparisons(), [f"{stamp(1)}-ladder-aoa-vs-abc.txt",
                                              f"{stamp(2)}-ladder-cota-vs-abc.txt",
                                              f"{stamp(3)}-ladder-cota-vs-abc.txt"])
        self.assertIn("deleted 1 old ladder pages and 1 old comparison tables", printed)

    def test_a_comparison_without_a_pool_counts_as_cota(self):
        self.comparison(1, "phase3-scan-vs-batche")
        self.comparison(2, "batchd-vs-batchc")
        self.comparison(3, "cota-vs-abc")
        self.comparison(1, "all-vs-abc")
        self.run_rotate("--keep", "1")
        self.assertEqual(self.comparisons(), [f"{stamp(1)}-ladder-all-vs-abc.txt",
                                              f"{stamp(3)}-ladder-cota-vs-abc.txt"])

    def test_other_files_are_never_touched(self):
        pages = ["cota-ladder.html", "cota-ladder.md", "cota.md", "ladder.css", "ladder.js", "matchup-discounts.json"]
        for name in pages:
            self.put(self.fx.deck_pool, name)
        reports = ["anomaly-fix-log.md", "ai-sweep-2026-01-01.tsv", "20260101__10_00_00-notes.txt"]
        for name in reports:
            self.put(self.fidelity, name)
        for day in (1, 2):
            self.page(day, "cota")
            self.comparison(day, "cota-vs-abc")
        self.run_rotate("--keep", "1")
        self.assertEqual(self.pages(), sorted(pages + [f"{stamp(2)}-cota-ladder.html"]))
        self.assertEqual(self.comparisons(), sorted(reports + [f"{stamp(2)}-ladder-cota-vs-abc.txt"]))

    def test_dry_run_deletes_nothing(self):
        for day in (1, 2):
            self.page(day, "cota")
        printed = self.run_rotate("--keep", "1", "--dry-run")
        self.assertEqual(len(self.pages()), 2)
        self.assertIn(os.path.join("docs", "deck-pool", f"{stamp(1)}-cota-ladder.html"), printed)
        self.assertNotIn(stamp(2), printed)
        self.assertIn("would delete 1 old ladder pages and 0 old comparison tables", printed)

    def test_the_default_keeps_enough_for_the_set_history_chart(self):
        self.assertGreaterEqual(self.rotate.KEEP, load_tool("ladder-html.py").HISTORY_LENGTH)
        for day in range(1, self.rotate.KEEP + 3):
            self.page(day, "all")
        self.run_rotate()
        self.assertEqual(len(self.pages()), self.rotate.KEEP)
        self.assertEqual(self.pages()[0], f"{stamp(3)}-all-ladder.html")

    def test_keeping_nothing_is_refused(self):
        self.page(1, "cota")
        with self.assertRaises(SystemExit):
            self.run_rotate("--keep", "0")
        self.assertEqual(len(self.pages()), 1)


if __name__ == "__main__":
    unittest.main()
