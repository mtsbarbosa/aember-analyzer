"""clean-simulations.py keeps the newest N report-bearing batches per pool and never touches a batch that is still
RUNNING/PENDING (regression: the cleaner once deleted a live ladder and the app kept writing into the rmtree)."""
import os
import unittest
from unittest import mock

from support import UUIDS, ToolTestCase, load_tool, run_tool


class CleanSimulationsTest(ToolTestCase):
    def setUp(self):
        super().setUp()
        self.fx.pool("cota", UUIDS)
        self.cleaner = load_tool("clean-simulations.py")

    def clean(self, keep="2"):
        run_tool(self.cleaner, "--root", self.fx.sim, "--keep", keep)

    def left(self):
        return sorted(os.listdir(self.fx.sim))

    def test_keeps_newest_n_per_pool_and_deletes_older(self):
        self.fx.batch("a", completed="2026-01-01T00:00:00Z", report=True)
        self.fx.batch("b", completed="2026-01-02T00:00:00Z", report=True)
        self.fx.batch("c", completed="2026-01-03T00:00:00Z", report=True)
        self.clean()
        self.assertEqual(self.left(), ["b", "c", "pools"])

    def test_running_and_pending_batches_are_never_deleted(self):
        self.fx.batch("old-running", completed="2026-01-01T00:00:00Z", status="RUNNING")
        self.fx.batch("old-pending", completed="2026-01-01T00:00:00Z", status="PENDING")
        self.fx.batch("a", completed="2026-01-02T00:00:00Z", report=True)
        self.fx.batch("b", completed="2026-01-03T00:00:00Z", report=True)
        self.clean()
        self.assertEqual(self.left(), ["a", "b", "old-pending", "old-running", "pools"])

    def test_batch_finishing_during_the_scan_is_kept(self):
        # The app writes the report and then marks the batch completed; both can happen while the cleaner looks.
        self.fx.batch("finishing", completed="2026-01-09T00:00:00Z", status="RUNNING")
        list_pools = self.cleaner.current_pools

        def finish_then_list_pools(root):
            self.fx.batch("finishing", completed="2026-01-09T00:00:00Z", report=True)
            return list_pools(root)

        with mock.patch.object(self.cleaner, "current_pools", finish_then_list_pools):
            self.clean()
        self.assertIn("finishing", self.left())

    def test_retired_pool_composition_is_deleted(self):
        # The batch's deck set matches no stored pool: the pool has changed since it ran.
        self.fx.batch("retired", pool=["zz1", "zz2"], completed="2026-01-05T00:00:00Z", report=True)
        self.fx.batch("current", completed="2026-01-06T00:00:00Z", report=True)
        self.clean()
        self.assertEqual(self.left(), ["current", "pools"])


if __name__ == "__main__":
    unittest.main()
