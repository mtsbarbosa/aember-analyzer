#!/usr/bin/env python3
"""Paired AI A/B on selected decks (no ladder, no restart): the target deck plays with AI variant A, then
with variant B, against the same opponents, seats and seeds; the opponent always plays default tactical.

  tools/ai-ab.py --top-burst 6 --b "tactical:burstHold=true" --games 300
  tools/ai-ab.py --decks Everlasting,Benedora --a "tactical" --b "tactical:chotaHoldAsKeyCheat=false"

Variants use the `aiA`/`aiB` simulate parameter; `tactical:key=value,...` overrides AISettings fields
(AISettings.withOverrides). Output per deck: win% A vs B, paired difference with a 95% CI (paired
proportions, discordant pairs), and the same split by game length (short = rounds <= median).
Notes: games diverge once the AI choices differ, so pairing mostly shares opponent/seat/seed, not the
whole game; use enough games (300+) and judge the CI, not the point estimate.
"""
import argparse, json, math, os, re, statistics, urllib.parse, urllib.request
from concurrent.futures import ThreadPoolExecutor

BASE = os.environ.get("BASE_URL", "http://localhost:8080")
WEIGHTS = os.path.join(os.path.dirname(__file__), "..", "src/main/resources/ai/burst-cards.txt")


def get(path):
    return json.load(urllib.request.urlopen(BASE + path, timeout=300))


def burst_scores(decks):
    w = {}
    for line in open(WEIGHTS):
        line = line.split("#")[0].strip()
        if line:
            k, v = line.split(); w[k] = int(v)
    out = {}
    for d in decks:
        cards = get(f"/api/decks/{d['uuid']}")["cards"]
        out[d["uuid"]] = sum(w.get(c["cardId"], 0) * c["count"] for c in cards)
    return out


def paired_ci(diffs):
    n = len(diffs); m = sum(diffs) / n
    sd = statistics.pstdev(diffs) * math.sqrt(n / (n - 1)) if n > 1 else 0
    se = sd / math.sqrt(n)
    return m, 1.96 * se


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--decks", help="comma-separated name substrings")
    ap.add_argument("--top-burst", type=int, help="the N pool decks with the highest burst score")
    ap.add_argument("--a", default="tactical")
    ap.add_argument("--b", required=True)
    ap.add_argument("--games", type=int, default=300)
    ap.add_argument("--seed", type=int, default=5000)
    ap.add_argument("--pool", default="cota")
    a = ap.parse_args()
    decks = get("/api/decks")
    pj = get(f"/api/pools/{a.pool}")
    pool = {(m.get("deckUuid") or m.get("uuid")) if isinstance(m, dict) else m for m in pj["deckUuids"]}
    pdecks = [d for d in decks if d["uuid"] in pool]
    if a.top_burst:
        sc = burst_scores(pdecks)
        targets = sorted(pdecks, key=lambda d: -sc[d["uuid"]])[:a.top_burst]
        print("burst scores:", {t["name"][:18]: sc[t["uuid"]] for t in targets})
    else:
        targets = []
        for s in a.decks.split(","):
            hit = [d for d in pdecks if s.lower() in d["name"].lower()]
            if len(hit) != 1: raise SystemExit(f"deck '{s}' matches {[d['name'] for d in hit]}")
            targets += hit

    def play(t, opp, i, ai):
        meA = i % 2 == 0
        x, y = (t, opp) if meA else (opp, t)
        q = urllib.parse.urlencode({"seed": a.seed + i, "aiA": ai if meA else "tactical", "aiB": "tactical" if meA else ai})
        r = get(f"/api/simulate/{x['uuid']}/{y['uuid']}?{q}")
        return (r["winnerIndex"] == (0 if meA else 1)), r["rounds"]

    total_d = []
    for t in targets:
        opps = [d for d in pdecks if d["uuid"] != t["uuid"]]
        jobs = [(i, opps[i % len(opps)]) for i in range(a.games)]
        with ThreadPoolExecutor(4) as ex:
            ra = list(ex.map(lambda j: play(t, j[1], j[0], a.a), jobs))
            rb = list(ex.map(lambda j: play(t, j[1], j[0], a.b), jobs))
        wa = [int(x[0]) for x in ra]; wb = [int(x[0]) for x in rb]
        d = [y - x for x, y in zip(wa, wb)]
        m, h = paired_ci(d)
        med = statistics.median(x[1] for x in ra)
        def split(sel):
            idx = [k for k in range(a.games) if sel(ra[k][1])]
            if len(idx) < 20: return "n/a"
            mm, hh = paired_ci([d[k] for k in idx]); return f"{100*mm:+.1f}% ±{100*hh:.1f} (n={len(idx)})"
        total_d += d
        print(f"{t['name'][:30]:30} A {100*sum(wa)/len(wa):4.1f}%  B {100*sum(wb)/len(wb):4.1f}%  diff {100*m:+5.1f}% ±{100*h:.1f}"
              f"   short(<= {med:.0f}r) {split(lambda r: r <= med)}  long {split(lambda r: r > med)}")
    m, h = paired_ci(total_d)
    print(f"\nall {len(targets)} decks, {len(total_d)} paired games: B - A = {100*m:+.2f}% ±{100*h:.2f} (95% CI)")


main()
