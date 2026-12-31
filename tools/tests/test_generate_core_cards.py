import os
import tempfile
import unittest
from unittest import mock

from support import TOOLS, load_tool, output_of, read, run_tool

GENERATED = os.path.join(os.path.dirname(TOOLS),
                         "src/main/kotlin/com/aember/analyzer/domain/engine/cards/CoreSetDslCards.kt")


class GenerateCoreCardsTest(unittest.TestCase):
    def setUp(self):
        self.generator = load_tool("generate-core-cards.py")

    def test_names_and_numbers(self):
        self.assertEqual(self.generator.slugify("Nature's Call"), "natures-call")
        self.assertEqual([self.generator.to_int(v) for v in ("a", "three", "12")], [1, 3, 12])

    def test_the_committed_file_is_what_the_generator_writes(self):
        """A hand edit of the generated file would be lost by the next run: put it in an override instead."""
        if not (self.generator.BASE / "packs" / "CotA.json").exists():
            self.skipTest("no keyteki checkout")
        with tempfile.TemporaryDirectory() as scratch, \
                mock.patch.object(self.generator, "OUT", self.generator.OUT):   # main() reassigns it
            out = os.path.join(scratch, "CoreSetDslCards.kt")
            output_of(run_tool, self.generator, "--out", out)
            self.assertEqual(read(out), read(GENERATED))


if __name__ == "__main__":
    unittest.main()
