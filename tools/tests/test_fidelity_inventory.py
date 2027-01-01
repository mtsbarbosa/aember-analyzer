import csv
import json
import os
import unittest
from unittest import mock

from support import ToolTestCase, load_tool, output_of, run_tool

PUNCH_JS = "class Punch extends Card {}\nPunch.id = 'punch';\n// this.play({ target: {} })\n"


class FidelityInventoryTest(ToolTestCase):
    def setUp(self):
        super().setUp()
        self.inventory = load_tool("fidelity-inventory.py")
        self.cards = self.path("cards")
        self.keyteki = self.path("keyteki")
        os.makedirs(self.cards)
        os.makedirs(self.keyteki)
        os.makedirs(self.path("docs", "fidelity"))
        self.write(os.path.join(self.keyteki, "Punch.js"), PUNCH_JS)
        # Everything the tool writes or reads goes to the fixture, not the repository.
        for name, value in (("ROOT", self.fx.root), ("CARDS_DIR", self.cards),
                            ("CONFIG", self.path("cards", "Config.kt")),
                            ("SOURCES_SHA", self.path("docs", "fidelity", "keyteki-sources.sha"))):
            patcher = mock.patch.object(self.inventory, name, value)
            patcher.start()
            self.addCleanup(patcher.stop)

    def path(self, *parts):
        return os.path.join(self.fx.root, *parts)

    def write(self, path, text):
        with open(path, "w") as f:
            f.write(text)

    def test_vanilla_text_is_keyword_only_text(self):
        self.assertTrue(self.inventory.text_is_vanilla(""))
        self.assertTrue(self.inventory.text_is_vanilla("Taunt. (This is a reminder.) Assault 2."))
        self.assertFalse(self.inventory.text_is_vanilla("Play: Draw a card."))

    def test_reads_the_declared_levels(self):
        core = self.path("cards", "CoreSetDslCards.kt")
        self.write(core, 'val x = listOf(\n    card("punch") {\n        fidelity(FidelityLevel.FULL, "ok")\n    }\n)')
        self.write(self.path("cards", "AoaCardsOne.kt"),
                   'val y = listOf(\n    card("one") {\n        full()\n    },\n'
                   '    card("two") {\n        partial("half")\n    }\n)')
        self.assertEqual(self.inventory.parse_dsl_levels(core)["punch"], ("FULL", "ok", False))
        self.assertEqual(self.inventory.parse_set_cards(self.cards, "Aoa"),
                         {"one": ("FULL", ""), "two": ("PARTIAL", "half")})

    def test_reads_cards_made_by_the_gigantic_helper_and_added_on_one_line(self):
        self.write(self.path("cards", "MmCardsBig.kt"),
                   'private fun bothHalves(bottom: String) = listOf(card(bottom, block), card("${bottom}2", block))\n'
                   'val z =\n    bothHalves("big") {\n        full()\n    } + card("search") {\n'
                   '        partial("no search")\n    }\n')
        self.assertEqual(self.inventory.parse_set_cards(self.cards, "Mm"),
                         {"big": ("FULL", ""), "big2": ("FULL", ""), "search": ("PARTIAL", "no search")})

    def inventory_run(self, *extra):
        pack = self.path("pack.json")
        self.write(pack, json.dumps({"cards": [
            {"id": "punch", "name": "Punch", "house": "Brobnar", "type": "action", "text": "Play: Deal 3<D>."}]}))
        return run_tool(self.inventory, "--pack", pack, "--keyteki-cards", self.keyteki,
                        "--keyteki-specs", self.path("specs"), "--overrides", self.path("none.json"),
                        "--out", self.path("docs", "fidelity", "inventory.csv"), *extra)

    def test_writes_the_inventory_and_notices_drift(self):
        for name in ("CoreSetDslCards.kt", "CoreCards.kt", "Config.kt"):
            self.write(self.path("cards", name), "")
        self.assertIn("1 cards ->", output_of(self.inventory_run))
        with open(self.path("docs", "fidelity", "inventory.csv"), newline="") as f:
            row = next(csv.DictReader(f))
        self.assertEqual((row["id"], row["level"], row["source"]), ("punch", "MISSING", "none"))
        self.assertIn("unchanged", output_of(self.inventory_run, "--check-drift"))
        self.write(os.path.join(self.keyteki, "Punch.js"), PUNCH_JS + "// changed\n")
        drifted = []
        out = output_of(lambda: drifted.append(self.inventory_run("--check-drift")))
        self.assertEqual(drifted, [1])
        self.assertIn("punch:", out)


if __name__ == "__main__":
    unittest.main()
