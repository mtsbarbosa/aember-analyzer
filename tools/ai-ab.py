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
holders, or --holders-of CARD for all of them. --vs-tag TAG is --vs-card for every card with the tag.

--stop MARGIN ends a variant as soon as its result is clear (see LOOKS below); a variant that runs to the end has a
slightly wider interval than without it, so leave it out for the confirmation run on fresh seeds.

Repeat --b to compare several variants in one run: variant A is played once and shared by all of them.
Matches run in parallel (--workers, default one per CPU); results do not depend on the worker count. Chunks of 500
matches go through `POST /api/simulate/batch` (one HTTP call per chunk, ~2.8x faster than one request per match);
an app without that endpoint falls back to one request per match.

Variants use the `aiA`/`aiB` simulate parameter; `tactical:key=value,...` overrides AISettings fields
(AISettings.withOverrides). Output per deck: win% A vs B, paired difference with a 95% CI (paired
proportions, discordant pairs), and the same split by game length (short = rounds <= median).
Notes: games diverge once the AI choices differ, so pairing mostly shares opponent/seat/seed, not the
whole game; use enough games (300+) and judge the CI, not the point estimate.
"""
import argparse, json, math, os, re, statistics, urllib.error, urllib.parse, urllib.request
from concurrent.futures import ThreadPoolExecutor

BASE = os.environ.get("BASE_URL", "http://localhost:8080")
import sim_stats
WEIGHTS = os.path.join(os.path.dirname(__file__), "..", "src/main/resources/ai/burst-cards.txt")


def get(path):
    return json.load(urllib.request.urlopen(BASE + path, timeout=300))


def post(path, body):
    req = urllib.request.Request(BASE + path, data=json.dumps(body).encode(),
                                 headers={"Content-Type": "application/json"})
    return json.load(urllib.request.urlopen(req, timeout=900))


# Matches per POST /api/simulate/batch call (the server accepts up to 2000 per request, so a
# bigger chunk is safe but the response grows). The batch endpoint runs the whole chunk inside
# the app, which is several times faster than one HTTP request per match.
CHUNK = 500
BATCH = True  # False when the app predates the batch endpoint; play_run falls back per match


def batch_post(specs):
    """One chunk through POST /api/simulate/batch; the raw result dicts in order."""
    global BATCH
    try:
        r = post("/api/simulate/batch", {"matches": specs})
    except urllib.error.HTTPError as e:
        if e.code == 404:  # older app: per-match GETs still work, just slower
            BATCH = False
        raise
    return r["results"]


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


# Early stopping: the games are played in LOOKS equal slices and each variant is judged after every slice. Looking
# repeatedly makes a chance "significant" result likelier, so every look uses the wider Pocock limit (5% two-sided,
# 8 looks) instead of 1.96.
LOOKS, LOOK_Z = 8, 2.512


def verdict(mean, half, margin):
    """What a look settles: a clear gain or loss, no effect as large as the margin, or nothing yet."""
    if mean - half > 0: return "gain"
    if mean + half < 0: return "loss"
    if abs(mean) + half < margin: return "no effect beyond margin"
    return None


def run_stopping(a, targets, opponents, run):
    step = -(-a.games // LOOKS)
    active = list(range(len(a.b)))
    diffs = [{t["uuid"]: [] for t in targets} for _ in a.b]
    results = {}
    for look in range(LOOKS):
        start, end = look * step, min(a.games, (look + 1) * step)
        if not active or start >= end: break
        for t in targets:
            opps = opponents(t)
            if not opps: continue
            jobs = [(i, opps[i % len(opps)]) for i in range(start, end)]
            wa = [int(x[0]) for x in run(t, jobs, a.a)]
            for v in active:
                wb = [int(x[0]) for x in run(t, jobs, a.b[v])]
                diffs[v][t["uuid"]] += [y - x for x, y in zip(wa, wb)]
        for v in list(active):
            pooled = [d for per_deck in diffs[v].values() for d in per_deck]
            mean, half = paired_ci(pooled)
            half *= LOOK_Z / 1.96
            settled = verdict(mean, half, a.stop / 100)
            print(f"look {look + 1}/{LOOKS} [B{v + 1}] {a.b[v]}: {len(pooled)} paired games, B - A = {100*mean:+.2f}% "
                  f"±{100*half:.2f}" + (f"  -> {settled}" if settled else ""), flush=True)
            if settled or end >= a.games:
                results[v] = (mean, half, len(pooled), settled or "undecided at full length")
                active.remove(v)
    print()
    names = {t["uuid"]: t["name"] for t in targets}
    for v, variant in enumerate(a.b):
        mean, half, n, settled = results[v]
        rows = sorted((paired_ci(d) + (names[u],) for u, d in diffs[v].items() if len(d) > 1), key=lambda r: r[0])
        clear = [r for r in rows if abs(r[0]) > r[1]]
        for m, h, name in clear[:5] + clear[-5:] if len(clear) > 10 else clear:
            print(f"  [B{v + 1}] {name[:30]:30} {100*m:+5.1f}% ±{100*h:.1f}")
        print(f"[B{v + 1}] {variant}: all {len(rows)} decks, {n} of {a.games * len(rows)} paired games: "
              f"B - A = {100*mean:+.2f}% ±{100*half:.2f} ({settled}; interval adjusted for {LOOKS} looks)")


def touched(a, targets, opponents, run, ex):
    """The decks in which a variant changed anything during a short pilot: the others cannot move the result."""
    keep = []
    for t in targets:
        opps = opponents(t)
        if not opps: continue
        # Seeds of its own: the games that picked the decks are not counted again in their result.
        jobs = [(1_000_000 + i, opps[i % len(opps)]) for i in range(min(a.touched, a.games))]
        base = [x[2] for x in run(t, jobs, a.a)]
        if any([x[2] for x in run(t, jobs, variant)] != base for variant in a.b):
            keep.append(t)
    share = len(keep) / max(1, len(targets))
    print(f"touched: {len(keep)} of {len(targets)} decks ({a.touched}-game pilot); over all of them an effect below is "
          f"{share:.2f} times as large", flush=True)
    if len(keep) <= 12: print("  " + ", ".join(t["name"][:24] for t in keep))
    return keep


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--decks", help="comma-separated name substrings")
    ap.add_argument("--vs-card", help="attackers mode: every other pool deck plays the variant against each deck holding this card")
    ap.add_argument("--vs-tag", help="like --vs-card, against each deck holding any card with this tag")
    ap.add_argument("--holders-of", help="the decks of the pool that hold this card are the targets")
    ap.add_argument("--holders-tag", help="the decks of the pool that hold any card with this tag in card-tags.txt are the targets")
    ap.add_argument("--top-burst", type=int, help="the N pool decks with the highest burst score")
    ap.add_argument("--a", default="tactical")
    ap.add_argument("--b", action="append", required=True, help="variant to compare with A; repeatable")
    ap.add_argument("--games", type=int, default=300)
    ap.add_argument("--seed", type=int, default=5000)
    ap.add_argument("--pool", default="cota")
    ap.add_argument("--workers", type=int, default=os.cpu_count() or 4)
    ap.add_argument("--touched", type=int, metavar="N", help="first play N games per deck with each variant and go on only "
                    "with the decks where one of them changed a game; a setting used less than once in N games is missed")
    ap.add_argument("--stop", type=float, metavar="MARGIN", help="judge each variant after every eighth of the games and "
                    "stop it on a clear gain or loss, or once no effect as large as MARGIN win-rate points is possible")
    a = ap.parse_args()
    decks = get("/api/decks")
    pj = get(f"/api/pools/{a.pool}")
    pool = {(m.get("deckUuid") or m.get("uuid")) if isinstance(m, dict) else m for m in pj["deckUuids"]}
    pdecks = [d for d in decks if d["uuid"] in pool]
    holds = lambda card: [d for d in pdecks if any(c["cardId"] == card for c in get(f"/api/decks/{d['uuid']}")["cards"])]
    attackers = None

    def holding_tag(tag):
        """The pool decks with a card carrying [tag], with or without a number (DEATH_PAYS=3)."""
        with open(os.path.join(os.path.dirname(__file__), "..", "src/main/resources/catalog/card-tags.txt")) as f:
            tagged = {l.split()[0] for l in f
                      if l.strip() and not l.startswith("#") and any(w.split("=")[0] == tag for w in l.split()[1:])}
        return [d for d in pdecks if any(c["cardId"] in tagged for c in get(f"/api/decks/{d['uuid']}")["cards"])]

    if a.vs_card or a.holders_of:
        holders = holds(a.vs_card or a.holders_of)
        if not holders: raise SystemExit("no pool deck holds that card")
        print("holders:", [h["name"][:20] for h in holders])
    if a.vs_card:
        attackers = holders
        targets = pdecks
    elif a.vs_tag:
        attackers = holding_tag(a.vs_tag)
        if not attackers: raise SystemExit("no pool deck holds that tag")
        print("against holders of", a.vs_tag, ":", len(attackers), "decks")
        targets = pdecks
    elif a.holders_tag:
        targets = holding_tag(a.holders_tag)
        print("holders of", a.holders_tag, ":", len(targets), "decks")
    elif a.holders_of:
        targets = holders
    elif a.top_burst:
        sc = burst_scores(pdecks)
        targets = sorted(pdecks, key=lambda d: -sc[d["uuid"]])[:a.top_burst]
        print("burst scores:", {t["name"][:18]: sc[t["uuid"]] for t in targets})
    else:
        targets = []
        if not a.decks: raise SystemExit("give --decks, --vs-card, --vs-tag, --holders-of or --top-burst")
        for s in a.decks.split(","):
            hit = [d for d in pdecks if s.lower() in d["name"].lower()]
            if len(hit) != 1: raise SystemExit(f"deck '{s}' matches {[d['name'] for d in hit]}")
            targets += hit

    def play(t, opp, i, ai):
        meA = i % 2 == 0
        x, y = (t, opp) if meA else (opp, t)
        q = urllib.parse.urlencode({"seed": a.seed + i, "aiA": ai if meA else "tactical", "aiB": "tactical" if meA else ai})
        r = get(f"/api/simulate/{x['uuid']}/{y['uuid']}?{q}")
        return (r["winnerIndex"] == (0 if meA else 1)), r["rounds"], (r["winnerIndex"], r["rounds"], r["statistics"])

    def play_run(t, jobs, ai):
        """Runs [(i, opp), ...] and returns play()-shaped tuples in order.

        One POST per CHUNK matches through the batch endpoint, chunks in parallel on the same
        executor the per-match path used. Same seeds and specs give the same results through
        either transport; an app without the endpoint falls back to per-match GETs.
        """
        def spec(i, opp):
            meA = i % 2 == 0
            x, y = (t, opp) if meA else (opp, t)
            return (meA, {"deckA": x["uuid"], "deckB": y["uuid"], "seed": a.seed + i,
                          "aiA": ai if meA else "tactical", "aiB": "tactical" if meA else ai})
        if BATCH:
            try:
                pairs = [spec(i, opp) for i, opp in jobs]
                chunks = [pairs[i:i + CHUNK] for i in range(0, len(pairs), CHUNK)] or [[]]
                raw = [x for chunk in ex.map(lambda c: batch_post([s for _, s in c]), chunks) for x in chunk]
                return [(x["winnerIndex"] == (0 if meA else 1), x["rounds"],
                         (x["winnerIndex"], x["rounds"], x["statistics"]))
                        for (meA, _), x in zip(pairs, raw)]
            except urllib.error.HTTPError:
                if BATCH:  # batch_post flips BATCH only for the old-app 404; anything else is real
                    raise
                pass
        return list(ex.map(lambda j: play(t, j[1], j[0], ai), jobs))

    total_d = [[] for _ in a.b]
    with ThreadPoolExecutor(a.workers) as ex:
        if a.touched:
            everyone = len(targets)
            targets = touched(a, targets, lambda t: [d for d in (attackers or pdecks) if d["uuid"] != t["uuid"]], play_run, ex)
            if not targets: return
            # The games saved on the other decks go to the ones left, where they sharpen the result.
            a.games = min(a.games * everyone // len(targets), a.games * 20)
            print(f"  {a.games} games per deck left", flush=True)
        if a.stop is not None:
            run_stopping(a, targets, lambda t: [d for d in (attackers or pdecks) if d["uuid"] != t["uuid"]], play_run)
            return
        for t in targets:
            opps = [d for d in (attackers or pdecks) if d["uuid"] != t["uuid"]]
            if not opps: continue
            jobs = [(i, opps[i % len(opps)]) for i in range(a.games)]
            ra = play_run(t, jobs, a.a)
            wa = [int(x[0]) for x in ra]
            med = statistics.median(x[1] for x in ra)
            for v, variant in enumerate(a.b):
                rb = play_run(t, jobs, variant)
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

if __name__ == "__main__":
    sim_stats.track("ab")  # counted in docs/statistics.md
    main()
