import tempfile
import unittest
from unittest import mock

from support import FakeApi, load_tool, output_of, run_tool


class AiTraceTest(unittest.TestCase):
    def setUp(self):
        self.trace = load_tool("ai-trace.py")
        scratch = tempfile.TemporaryDirectory()
        self.addCleanup(scratch.cleanup)
        self.message = "Player A plays Anger"
        api = FakeApi({"a": ("Alpha", []), "b": ("Beta", [])},
                      result=lambda a, b, q: {"gameState": {"log": [{"round": 1, "message": self.message}]}})
        for name, value in (("get", api.get), ("DIR", scratch.name), ("PROFILES", {"default": ("tactical", (1,))})):
            patcher = mock.patch.object(self.trace, name, value)
            patcher.start()
            self.addCleanup(patcher.stop)

    def compare(self, *args):
        with self.assertRaises(SystemExit) as stopped:
            self.out = output_of(run_tool, self.trace, "compare", "base", *args)
        return stopped.exception.code

    def test_unchanged_logs_pass_and_changed_ones_fail(self):
        self.assertIn("recorded 2 matches", output_of(run_tool, self.trace, "record", "base"))
        self.assertEqual(self.compare(), 0)
        self.message = "Player A plays Punch"
        self.assertEqual(self.compare(), 1)

    def test_note_order_can_be_ignored(self):
        first = "1 Player A's tactical AI: play x, bonus, penalty (score=1.00)"
        second = "1 Player A's tactical AI: play x, penalty, bonus (score=1.00)"
        self.assertNotEqual(first, second)
        self.assertEqual(self.trace.unordered(first), self.trace.unordered(second))
        self.assertEqual(self.trace.unordered("1 Player A plays x"), "1 Player A plays x")


if __name__ == "__main__":
    unittest.main()
