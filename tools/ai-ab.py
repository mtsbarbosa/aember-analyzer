#!/usr/bin/env python3
"""Paired AI A/B on selected decks (no ladder, no restart): the target deck plays with AI variant A, then
with variant B, against the same opponents, seats and seeds; the opponent always plays default tactical.

  tools/ai-ab.py --top-burst 6 --b "tactical:burstHold=true" --games 300
  tools/ai-ab.py --decks Everlasting,Benedora --a "tactical" --b "tactical:chotaHoldAsKeyCheat=false"
  tools/ai-ab.py --decks Franca --b "tactical:vezymaSelective=false" --b "tactical:useCountTiming=false"
  tools/ai-ab.py --pool wc --vs-card logos-plant --b "tactical:tags=logos-plant:+AMBER_ENGINE=4"

Tag A/B: the `tags` setting ("card:+TAG=3|card:-TAG", entries separated by '|') changes the tags the variant's AI
reads, for cards of the file; the engine and the other side keep the file's tags. A tag that makes a creature worth
attacking (LOCKS_OPPONENT, AMBER_ENGINE) is read by the deck facing the card, so --vs-card CARD makes every other
pool deck play the variant against each pool deck that holds CARD (the usual mode); a tag about the holder's own hand
(SCALING_CONTROL, GREAT_CONTROL: which card to take, archive or discard) is read by the holder: use --decks with the
holders, or --holders-of CARD for all of them.

Repeat --b to compare several variants in one run: variant A is played once and shared by all of them.
Matches run in parallel (--workers, default one per CPU); results do not depend on the worker count.

Variants use the `aiA`/`aiB` simulate parameter; `tactical:key=value,...` overrides AISettings fields
(AISettings.withOverrides). Output per deck: win% A vs B, paired difference with a 95% CI (paired
proportions, discordant pairs), and the same split by game length (short = rounds <= median).
Notes: games diverge once the AI choices differ, so pairing mostly shares opponent/seat/seed, not the
whole game; use enough games (300+) and judge the CI, not the point estimate.
"""
import argparse, json, math, os, re, statistics, urllib.parse, urllib.request
from concurrent.futures import ThreadPoolExecutor

BASE = os.environ.get("BASE_URL", "http://localhost:8080")
import sim_stats; sim_stats.track("ab")  # counted in docs/statistics.md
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
    ap.add_argument("--vs-card", help="attackers mode: every other pool deck plays the variant against each deck holding this card")
    ap.add_argument("--holders-of", help="the decks of the pool that hold this card are the targets")
    ap.add_argument("--holders-tag", help="the decks of the pool that hold any card with this tag in card-tags.txt are the targets")
    ap.add_argument("--top-burst", type=int, help="the N pool decks with the highest burst score")
    ap.add_argument("--a", default="tactical")
    ap.add_argument("--b", action="append", required=True, help="variant to compare with A; repeatable")
    ap.add_argument("--games", type=int, default=300)
    ap.add_argument("--seed", type=int, default=5000)
    ap.add_argument("--pool", default="cota")
    ap.add_argument("--workers", type=int, default=os.cpu_count() or 4)
    a = ap.parse_args()
    decks = get("/api/decks")
    pj = get(f"/api/pools/{a.pool}")
    pool = {(m.get("deckUuid") or m.get("uuid")) if isinstance(m, dict) else m for m in pj["deckUuids"]}
    pdecks = [d for d in decks if d["uuid"] in pool]
    holds = lambda card: [d for d in pdecks if any(c["cardId"] == card for c in get(f"/api/decks/{d['uuid']}")["cards"])]
    attackers = None
    if a.vs_card or a.holders_of:
        holders = holds(a.vs_card or a.holders_of)
        if not holders: raise SystemExit("no pool deck holds that card")
        print("holders:", [h["name"][:20] for h in holders])
    if a.vs_card:
        attackers = holders
        targets = pdecks
    elif a.holders_tag:
        tagged = {l.split()[0] for l in open(os.path.join(os.path.dirname(__file__), "..", "src/main/resources/catalog/card-tags.txt"))
                  if l.strip() and not l.startswith("#") and a.holders_tag in l.split()}
        targets = [d for d in pdecks if any(c["cardId"] in tagged for c in get(f"/api/decks/{d['uuid']}")["cards"])]
        print("holders of", a.holders_tag, ":", len(targets), "decks")
    elif a.holders_of:
        targets = holders
    elif a.top_burst:
        sc = burst_scores(pdecks)
        targets = sorted(pdecks, key=lambda d: -sc[d["uuid"]])[:a.top_burst]
        print("burst scores:", {t["name"][:18]: sc[t["uuid"]] for t in targets})
    else:
        targets = []
        if not a.decks: raise SystemExit("give --decks, --vs-card, --holders-of or --top-burst")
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

    total_d = [[] for _ in a.b]
    with ThreadPoolExecutor(a.workers) as ex:
        for t in targets:
            opps = [d for d in (attackers or pdecks) if d["uuid"] != t["uuid"]]
            if not opps: continue
            jobs = [(i, opps[i % len(opps)]) for i in range(a.games)]
            ra = list(ex.map(lambda j: play(t, j[1], j[0], a.a), jobs))
            wa = [int(x[0]) for x in ra]
            med = statistics.median(x[1] for x in ra)
            for v, variant in enumerate(a.b):
                rb = list(ex.map(lambda j: play(t, j[1], j[0], variant), jobs))
                wb = [int(x[0]) for x in rb]
                d = [y - x for x, y in zip(wa, wb)]
                m, h = paired_ci(d)
                def split(sel):
                    idx = [k for k in range(a.games) if sel(ra[k][1])]
                    if len(idx) < 20: return "n/a"
                    mm, hh = paired_ci([d[k] for k in idx]); return f"{100*mm:+.1f}% ±{100*hh:.1f} (n={len(idx)})"
                total_d[v] += d
                tag = f" [B{v + 1}]" if len(a.b) > 1 else ""
                print(f"{t['name'][:30]:30}{tag} A {100*sum(wa)/len(wa):4.1f}%  B {100*sum(wb)/len(wb):4.1f}%  diff {100*m:+5.1f}% ±{100*h:.1f}"
                      f"   short(<= {med:.0f}r) {split(lambda r: r <= med)}  long {split(lambda r: r > med)}", flush=True)
    print()
    for v, variant in enumerate(a.b):
        m, h = paired_ci(total_d[v])
        tag = f"[B{v + 1}] {variant}: " if len(a.b) > 1 else ""
        print(f"{tag}all {len(targets)} decks, {len(total_d[v])} paired games: B - A = {100*m:+.2f}% ±{100*h:.2f} (95% CI)")

main()
