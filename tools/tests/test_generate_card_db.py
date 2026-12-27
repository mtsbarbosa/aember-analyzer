import json
import os
import shutil
import subprocess
import tempfile
import unittest

from support import TOOLS, read


@unittest.skipUnless(shutil.which("node"), "node is not installed")
class GenerateCardDbTest(unittest.TestCase):
    """generate-card-db.mjs, run on a one-card keyteki checkout."""

    def test_writes_each_card_with_its_implementation(self):
        with tempfile.TemporaryDirectory() as root:
            packs = os.path.join(root, "master-vault-data", "packs")
            cards = os.path.join(root, "server", "game", "cards", "01-Core")
            os.makedirs(packs)
            os.makedirs(cards)
            with open(os.path.join(packs, "CotA.json"), "w") as f:
                json.dump({"cards": [{"id": "punch", "name": "Punch", "house": "brobnar", "type": "action",
                                      "number": "1", "text": "Play: Deal 3<D>.", "expansion": 341}]}, f)
            with open(os.path.join(cards, "Punch.js"), "w") as f:
                f.write("this.play({ gameAction: ability.actions.dealDamage() });")
            out = os.path.join(root, "out")
            subprocess.run(["node", os.path.join(TOOLS, "generate-card-db.mjs"), "--keyteki", root, "--out", out],
                           capture_output=True, check=True)
            core = read(os.path.join(out, "01-core.md"))
            self.assertIn("**1. Punch** - `punch` (brobnar, action)", core)
            self.assertIn("**Engine:** dealDamage, play (server/game/cards/01-Core/Punch.js)", core)
            self.assertIn("| [01-core.md](01-core.md) | Call of the Archons (CotA) | 1 |",
                          read(os.path.join(out, "00-index.md")))


if __name__ == "__main__":
    unittest.main()
