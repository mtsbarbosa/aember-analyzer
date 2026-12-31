import os
import re
import unittest

from support import UUIDS, ToolTestCase, read, run_tool


class LadderH2hTest(ToolTestCase):
    def matrix(self, batch, matches, **batch_options):
        """The head-to-head page of a batch with these matches."""
        self.fx.batch(batch, ratings=[(u, 50.0, 0) for u in UUIDS], matches=matches, **batch_options)
        out = os.path.join(self.fx.root, batch + "-h2h.md")
        run_tool(self.tool("ladder-h2h.py"), batch, "--out", out)
        return read(out)

    def test_matrix_symmetric_and_counts(self):
        md = self.matrix("hh", [
            ("u1", "u2", 0), ("u1", "u2", 0), ("u1", "u2", 1),      # u1 2-1 vs u2
            ("u3", "u1", 0),                                        # seat alternation
            ("u2", "u3", None),                                     # draw: not in matrix
        ])
        self.assertIn("| 1 | Deck One |", md)          # row includes rank before the name
        self.assertIn("1 drawn matches are not shown", md)
        matrix_rows = [l for l in md.splitlines() if re.match(r"^\| \d+ \| Deck (One|Two|Three|Four) \|.+—", l)]
        self.assertEqual(len(matrix_rows), 4)          # matrix rows carry the diagonal
        self.assertTrue(any("2-1" in l for l in matrix_rows))
        self.assertTrue(any("1-2" in l for l in matrix_rows))

    def test_reads_legacy_result_files(self):
        """Batches predating the journal layout keep their matches/<id>/result.json files."""
        md = self.matrix("hhleg", [("u1", "u2", 0), ("u1", "u2", 1)], legacy=True)
        self.assertTrue(any("1-1" in l for l in md.splitlines()))


if __name__ == "__main__":
    unittest.main()
