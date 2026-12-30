"""Matchup discounts: gaps against the rating model that the owner judges reasonable.

`docs/deck-pool/matchup-discounts.json` is edited by hand and only changes how the reports count a matchup's
deviation (observed win rate minus the Bradley-Terry expectation). Ratings, ranks and baselines never see it.

A discount names the over-performing deck, so it only ever shrinks that deck's positive gap, never below zero; the
other side of the pairing mirrors it, and a gap that has changed direction is left alone. tools/ladder-report.py
lists the discounts of a ladder; the page (tools/ladder-html.template.html) applies the same rule in the browser.
"""
import json
import os
from collections import defaultdict

PATH = os.path.join("docs", "deck-pool", "matchup-discounts.json")
# The page's "Matchup deviations" limits (DEV_THRESHOLD, DEV_MIN_GAMES in the template).
THRESHOLD, MIN_GAMES = 0.25, 12


def load(root):
    """The entries of the discount file under [root]; no file means none. A broken file stops the caller."""
    path = os.path.join(root, PATH)
    if not os.path.exists(path):
        return []
    try:
        with open(path, encoding="utf-8") as f:
            entries = json.load(f)["discounts"]
    except (ValueError, KeyError, TypeError) as e:
        raise SystemExit(f"{path}: not a discount file ({e})")
    seen = set()
    for i, e in enumerate(entries, 1):
        over, against, points = e.get("over"), e.get("against"), e.get("points")
        if not over or not against or over == against:
            raise SystemExit(f"{path}: entry {i} needs two different decks in 'over' and 'against'")
        if isinstance(points, bool) or not isinstance(points, (int, float)) or points <= 0:
            raise SystemExit(f"{path}: entry {i} needs 'points' above 0")
        if not str(e.get("reason") or "").strip():
            raise SystemExit(f"{path}: entry {i} needs a 'reason'")
        pair = frozenset((over, against))
        if pair in seen:
            raise SystemExit(f"{path}: entry {i} repeats a pairing")
        seen.add(pair)
    return entries


def counted(gap, points):
    """The over-performer's gap (a share) after forgiving [points] percentage points."""
    return max(0.0, gap - points / 100) if gap > 0 else gap


def rows(entries, ratings, results):
    """One row per entry whose two decks are both rated, with the numbers of this ladder."""
    strength = {r["deckUuid"]: r.get("bradleyTerry") for r in ratings}
    wins = defaultdict(int)
    for m in results:
        a, b, w = m.get("deckUuidA"), m.get("deckUuidB"), m.get("winnerIndex")
        if w in (0, 1):
            wins[(a, b) if w == 0 else (b, a)] += 1
    out = []
    for e in entries:
        over, against = e["over"], e["against"]
        if over not in strength or against not in strength:
            continue
        won, games = wins[(over, against)], wins[(over, against)] + wins[(against, over)]
        a, b = strength[over], strength[against]
        expected = 0.5 if a is None or b is None else a / (a + b)
        gap = won / games - expected if games else 0.0
        if games < MIN_GAMES:
            status = "too few games"
        elif gap < THRESHOLD:
            status = "no longer needed"
        else:
            status = "still flagged" if counted(gap, e["points"]) >= THRESHOLD else "not flagged"
        out.append({**e, "wins": won, "games": games, "expected": expected,
                    "observed": won / games if games else None, "gap": gap,
                    "countedGap": counted(gap, e["points"]), "status": status})
    return out
