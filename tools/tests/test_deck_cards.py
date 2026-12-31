import json
import os
import tempfile
import unittest
from unittest import mock

from support import FakeApi, load_tool, output_of, run_tool


class DeckCardsTest(unittest.TestCase):
    def test_lists_the_cards_with_their_newest_printing(self):
        tool = load_tool("deck-cards.py")
        api = FakeApi({"a": ("Alpha", ["anger"])})
        with tempfile.TemporaryDirectory() as packs:
            for name, text in (("CotA", "old text"), ("AoA", "new text"), ("WC", None), ("MM", None)):
                cards = [{"id": "anger", "type": "action", "amber": 1, "text": text}] if text else []
                with open(os.path.join(packs, name + ".json"), "w") as f:
                    json.dump({"cards": cards}, f)
            with mock.patch.object(tool, "get", api.get), mock.patch.object(tool, "PACKS", packs):
                out = output_of(run_tool, tool, "alp")
        self.assertIn("Alpha ['DIS']", out)
        self.assertIn("1x anger", out)
        self.assertIn("new text", out)


if __name__ == "__main__":
    unittest.main()
