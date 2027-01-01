import json
import os
import unittest

from support import UUIDS, ToolTestCase, load_tool, read, run_tool, write_json

discounts = load_tool("matchup_discounts.py")


class MatchupDiscountsTest(ToolTestCase):
    def write(self, entries):
        write_json(os.path.join(self.fx.deck_pool, "matchup-discounts.json"), {"discounts": entries})

    def entry(self, over="u1", against="u2", points=20, reason="Ether Spider is real", **more):
        return {"over": over, "against": against, "points": points, "reason": reason, **more}

    def ratings(self):
        return [{"deckUuid": u, "bradleyTerry": 1.0} for u in UUIDS]

    def results(self, over_wins, losses, over="u1", against="u2"):
        # seats alternate: the winner is a seat, the discount is about a deck
        out = []
        for i in range(over_wins + losses):
            won = i < over_wins
            a, b = (over, against) if i % 2 == 0 else (against, over)
            out.append({"deckUuidA": a, "deckUuidB": b, "winnerIndex": 0 if (a == over) == won else 1})
        return out

    def test_a_discount_only_shrinks_a_positive_gap(self):
        self.assertAlmostEqual(discounts.counted(0.36, 20), 0.16)
        self.assertEqual(discounts.counted(0.10, 20), 0.0)    # never past zero
        self.assertEqual(discounts.counted(-0.30, 20), -0.30)  # the gap changed direction

    def test_rows_count_by_deck_and_say_whether_still_needed(self):
        row, = discounts.rows([self.entry()], self.ratings(), self.results(26, 4))
        self.assertEqual((row["wins"], row["games"]), (26, 30))
        self.assertAlmostEqual(row["expected"], 0.5)
        self.assertAlmostEqual(row["countedGap"], 26 / 30 - 0.7)
        self.assertEqual(row["status"], "not flagged")
        self.assertEqual(discounts.rows([self.entry(points=5)], self.ratings(), self.results(26, 4))[0]["status"],
                         "still flagged")
        self.assertEqual(discounts.rows([self.entry()], self.ratings(), self.results(18, 12))[0]["status"],
                         "no longer needed")
        self.assertEqual(discounts.rows([self.entry()], self.ratings(), self.results(4, 1))[0]["status"],
                         "too few games")
        self.assertEqual(discounts.rows([self.entry(against="elsewhere")], self.ratings(), []), [])

    def test_loading(self):
        self.assertEqual(discounts.load(self.fx.root), [])   # no file
        self.write([self.entry()])
        self.assertEqual(discounts.load(self.fx.root)[0]["points"], 20)
        for broken in ([self.entry(points=0)], [self.entry(reason=" ")], [self.entry(against="u1")],
                       [self.entry(), self.entry(over="u2", against="u1")]):
            self.write(broken)
            with self.assertRaises(SystemExit):
                discounts.load(self.fx.root)

    def test_another_ladder_marks_a_measured_discount_stale(self):
        entries = [self.entry(batch="old"), self.entry(over="u3", against="u4")]
        for batch, stale in (("old", [False, False]), ("new", [True, False])):
            self.assertEqual([r["stale"] for r in discounts.rows(entries, self.ratings(), [], batch)], stale)

    def test_an_entry_can_be_kept_to_one_ladder(self):
        self.write([self.entry(pool="all"), self.entry(pool="wc", points=5)])
        entries = discounts.load(self.fx.root)
        self.assertEqual([e["points"] for e in discounts.for_pool(entries, "all")], [20])
        self.assertEqual(discounts.for_pool(entries, "cota"), [])
        self.assertEqual(len(discounts.for_pool([self.entry()], "cota")), 1)   # no pool: every ladder
        for broken in ([self.entry(pool="nope")], [self.entry(), self.entry(pool="all")],
                       [self.entry(pool="all"), self.entry(pool="all")]):
            self.write(broken)
            with self.assertRaises(SystemExit):
                discounts.load(self.fx.root)

    def test_report_and_page_carry_them(self):
        self.fx.batch("new", ratings=[(u, 50.0, 0) for u in UUIDS],
                      matches=[("u1", "u2", 0)] * 13 + [("u1", "u2", 1)])
        self.write([self.entry(date="2026-01-01", batch="old"), self.entry(over="u3", against="elsewhere")])
        report = os.path.join(self.fx.root, "ladder.md")
        write_json(os.path.join(self.fx.deck_pool, "cota-tiers.json"), {})
        run_tool(self.tool("ladder-report.py"), "new", "--tiers", os.path.join(self.fx.deck_pool, "cota-tiers.json"),
                 "--out", report)
        text = read(report)
        self.assertIn("## Discounted matchups", text)
        self.assertIn("| ◆ Deck One | Deck Two | 13-1 | 50% | +43 | −20 | +23 | not flagged, stale | Ether Spider is real |", text)
        self.assertNotIn("elsewhere", text)

        page = os.path.join(self.fx.root, "page.html")
        run_tool(self.tool("ladder-html.py"), "new", "--out", page)
        payload = json.loads(read(page).split('<script id="data" type="application/json">')[1].split("</script>")[0])
        self.assertEqual([(d["over"], d["against"], d["points"]) for d in payload["discounts"]], [("u1", "u2", 20)])


if __name__ == "__main__":
    unittest.main()
