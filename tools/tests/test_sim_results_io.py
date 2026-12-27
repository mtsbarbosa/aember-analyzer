import gzip
import json
import os
import unittest

from support import ToolTestCase

import sim_results_io


def line(result):
    return json.dumps(result, separators=(",", ":")) + "\n"


class SimResultsIoTest(ToolTestCase):
    def batch_dir(self, name):
        path = os.path.join(self.fx.sim, name)
        os.makedirs(path)
        return path

    def test_iter_results_skips_torn_trailing_line(self):
        """A crashed batch's journal can end mid-line; the reader skips it."""
        journal = os.path.join(self.batch_dir("torn"), "matches.jsonl.gz")
        with gzip.open(journal, "wt", encoding="utf-8") as f:
            f.write(line({"deckUuidA": "u1", "deckUuidB": "u2", "winnerIndex": 0, "endCause": "KEYS"}))
            f.write('{"deckUuidA": "u1", "seed": 43,')
        results = list(sim_results_io.iter_results("torn", self.fx.root))
        self.assertEqual(len(results), 1)
        self.assertEqual(results[0]["winnerIndex"], 0)

    def test_iter_results_falls_back_to_plain_journal(self):
        """A batch that crashed before compression still has plain matches.jsonl."""
        with open(os.path.join(self.batch_dir("plain"), "matches.jsonl"), "w") as f:
            f.write(line({"winnerIndex": 1, "endCause": "KEYS"}))
        results = list(sim_results_io.iter_results("plain", self.fx.root))
        self.assertEqual(len(results), 1)
        self.assertEqual(results[0]["winnerIndex"], 1)


if __name__ == "__main__":
    unittest.main()
