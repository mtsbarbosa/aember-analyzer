#!/usr/bin/env python3
"""Set-wide play-order audit (investigation Step 3, generalised beyond one deck).

Plays N verbose matches between random pool pairs (both sides are analysed, so every pool deck is
covered), classifies cards into text families and reports, per family: how often a card of the active
house was in hand at the start of the turn, how often it was played / discarded / left in hand, and
ordering problems visible in the log:

  DRAW      draw effect played AFTER other plays that turn (could have been first)
  READY     ready/use effect played with no friendly reap/fight earlier that turn (nothing to ready)
  PER_PLAY  creatures played after vs before a "each time you play a creature" payout card
  STEAL     steal/capture card played into an opponent with 0 amber (wasted)

  tools/play-order-audit.py --matches 600 [--seed 7000] [--pool cota] [--json out.json]

Needs the app running (./gradlew bootRun). Nothing is written unless --json is given.
Families are rough text regexes on the catalog text: use the numbers to decide which families deserve
a play-timing tag (src/main/resources/ai/play-timing.txt) and an A/B, not as ground truth per card.
"""
import argparse, collections, json, os, random, re, urllib.request
from concurrent.futures import ThreadPoolExecutor

BASE = os.environ.get("BASE_URL", "http://localhost:8080")
import sim_stats
PACKS = os.environ.get("PACK") or ",".join(
    os.path.expanduser(f"~/work/keyteki/master-vault-data/packs/{s}.json") for s in ("CotA", "AoA", "WC", "MM"))


def get(path, debug=False):
    req = urllib.request.Request(BASE + path, headers={"X-Debug": "true"} if debug else {})
    return json.load(urllib.request.urlopen(req, timeout=300))


def slug(n):
    n = re.sub(r"\s*\(enters ready\)", "", n)
    return re.sub(r"[^a-z0-9]+", "-", n.lower()).strip("-")


FAMILIES = {
    "DRAW": re.compile(r"\bdraw (a|an|\d+|that many|up to \d+)\b|\bdraw \w+ cards?\b", re.I),
    "READY": re.compile(r"\bready (a|an|each|up to|\d+|all|another|this)\b(?! and (use|fight))", re.I),
    "PER_PLAY": re.compile(r"(each time|after) you play (a|another|an|each) (non-\w+ |\w+ )?creature|each creature you play", re.I),
    "STEAL": re.compile(r"\bsteal\b|\bcapture\b", re.I),
}


def families_of(card):
    t = card.get("text") or ""
    # only effects of the card itself (play/omni/action), not a reap/fight clause of a creature body
    out = set()
    for f, rx in FAMILIES.items():
        if not rx.search(t): continue
        if f in ("DRAW", "READY", "STEAL") and card["type"] == "creature" and not re.search(r"\bplay:", t, re.I): continue
        out.add(f)
    return out


def analyse(log, cards, fam_of, stats, detail):
    amber = {"A": 0, "B": 0}
    turn_hdr = [i for i, e in enumerate(log) if re.match(r"--- Turn \d+ / Round \d+ - Player \w ---", e["message"])]
    for k, i in enumerate(turn_hdr):
        j = turn_hdr[k + 1] if k + 1 < len(turn_hdr) else len(log)
        side = re.match(r"--- Turn \d+ / Round \d+ - Player (\w) ---", log[i]["message"]).group(1)
        opp = "B" if side == "A" else "A"
        seg = [e["message"] for e in log[i + 1:j]]
        hand = next((m for m in seg if m.startswith(f"Player {side}'s hand: ")), "")
        hs = [slug(x) for x in hand.split("hand: ", 1)[-1].split(", ")] if hand else []
        house = next((m.split(" chooses ")[1] for m in seg if re.fullmatch(rf"Player {side} chooses \w+", m)), None)
        uses = 0; plays = []; disc = []
        for si, m in enumerate(seg):
            for mm in re.finditer(r"Player (\w): (\d+) -> (\d+)", m): amber[mm.group(1)] = int(mm.group(3))
            mm = re.search(r"does not forge a key \(amber: (\d+)", m)
            if mm: amber[side] = int(mm.group(1))
            if m.startswith(f"Player {side} reaps with ") or m.startswith(f"Player {side} fights with "): uses += 1
            if m.startswith(f"Player {side} discards "): disc.append(m.split("discards ")[1])
            up = re.match(rf"Player {side} upgrades \S+ with (.+)$", m)
            if m.startswith(f"Player {side} plays ") or up:
                cid = slug(up.group(1) if up else m[len(f"Player {side} plays "):])
                c = cards.get(cid)
                if c:
                    fams = fam_of(cid)
                    if "READY" in fams and uses == 0 and not stats["_skip"]:
                        stats["READY"]["no_prior_use"] += 1
                    if "DRAW" in fams and plays:
                        stats["DRAW"]["late"] += 1
                    if "STEAL" in fams and amber[opp] == 0:
                        stats["STEAL"]["into_zero"] += 1
                        detail["STEAL"][cid]["into_zero"] += 1
                    if "PER_PLAY" in fams:
                        before = sum(1 for p in plays if cards.get(p, {}).get("type") == "creature")
                        stats["PER_PLAY"]["creatures_before"] += before
                        stats["PER_PLAY"]["_n"] += 1
                        later = [slug(x[len(f"Player {side} plays "):]) for x in seg[si + 1:] if x.startswith(f"Player {side} plays ")]
                        stats["PER_PLAY"]["creatures_after"] += sum(1 for p in later if cards.get(p, {}).get("type") == "creature")
                    for f in fams:
                        stats[f]["played_in_game"] += 1
                        if plays: stats[f]["played_not_first"] += 1
                        detail[f][cid]["played"] += 1
                plays.append(cid)
                if k + 1 < len(turn_hdr):
                    pass
        if not house: continue
        for cid in hs:
            c = cards.get(cid)
            if not c or c["house"].upper() != house.upper(): continue
            for f in fam_of(cid):
                stats[f]["in_hand_active"] += 1
                if cid in plays: pass
                elif cid in disc: stats[f]["discarded"] += 1; detail[f][cid]["discarded"] += 1
                else: stats[f]["held"] += 1; detail[f][cid]["held"] += 1
            detail["ALL"][cid]["in_hand"] += 1


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--matches", type=int, default=600)
    ap.add_argument("--seed", type=int, default=7000)
    ap.add_argument("--pool", default="cota")
    ap.add_argument("--json")
    a = ap.parse_args()
    cards = {}
    for path in PACKS.split(","):
        for c in json.load(open(path))["cards"]:
            cards.setdefault(c["id"], c)
    fam_cache = {}
    def fam_of(cid):
        if cid not in fam_cache: fam_cache[cid] = families_of(cards[cid]) if cid in cards else set()
        return fam_cache[cid]
    pj = get(f"/api/pools/{a.pool}")
    pool = [(m.get("deckUuid") or m.get("uuid")) if isinstance(m, dict) else m for m in pj.get("deckUuids", [])]
    rng = random.Random(a.seed)
    jobs = []
    for i in range(a.matches):
        x, y = rng.sample(pool, 2)
        jobs.append((i, x, y))

    def run(j):
        i, x, y = j
        return get(f"/api/simulate/{x}/{y}?seed={a.seed + i}", debug=True)

    with ThreadPoolExecutor(4) as ex:
        results = list(ex.map(run, jobs))
    stats = collections.defaultdict(collections.Counter)
    detail = collections.defaultdict(lambda: collections.defaultdict(collections.Counter))
    stats["_skip"] = 0
    for r in results:
        analyse(r["gameState"]["log"], cards, fam_of, stats, detail)

    print(f"{len(results)} matches, pool {a.pool} ({len(pool)} decks)\n")
    print(f"{'family':10} {'in hand':>8} {'played%':>8} {'discard%':>9} {'held%':>7}   ordering")
    for f in FAMILIES:
        s = stats[f]
        n = s["in_hand_active"]
        played = n - s["discarded"] - s["held"]
        extra = ""
        if f == "DRAW":
            extra = f"played after other plays: {s['late']}/{s['played_in_game']} ({100*s['late']/max(1,s['played_in_game']):.0f}%)"
        elif f == "READY":
            extra = f"played with no friendly reap/fight yet: {s['no_prior_use']}/{s['played_in_game']} ({100*s['no_prior_use']/max(1,s['played_in_game']):.0f}%)"
        elif f == "PER_PLAY":
            nn = max(1, s["_n"])
            extra = f"creatures before/after the payout card: {s['creatures_before']/nn:.2f} / {s['creatures_after']/nn:.2f} (n={s['_n']})"
        elif f == "STEAL":
            extra = f"into opponent with 0 amber: {s['into_zero']}/{s['played_in_game']} ({100*s['into_zero']/max(1,s['played_in_game']):.0f}%)"
        print(f"{f:10} {n:8} {100*played/max(1,n):7.0f}% {100*s['discarded']/max(1,n):8.0f}% {100*s['held']/max(1,n):6.0f}%   {extra}")
    print("\nper-card discard rate inside each family (>= 25 appearances in hand, top 8 by discard%):")
    for f in FAMILIES:
        rows = []
        for cid, c in detail[f].items():
            tot = c["played"] + c["discarded"] + c["held"]
            if tot >= 25: rows.append((c["discarded"] / tot, cid, c["played"], c["discarded"], c["held"]))
        rows.sort(reverse=True)
        print(f"  {f}: " + ", ".join(f"{cid} {100*d:.0f}% (p{p}/d{x}/h{h})" for d, cid, p, x, h in rows[:8]))
    z = sorted(((c["into_zero"], c["played"], cid) for cid, c in detail["STEAL"].items() if c["into_zero"]), reverse=True)[:10]
    print("\nsteal/capture cards most often played into 0-amber opponents (into-zero / plays):",
          ", ".join(f"{cid} {n}/{p}" for n, p, cid in z))
    if a.json:
        json.dump({f: dict(stats[f]) for f in FAMILIES}, open(a.json, "w"), indent=1)


if __name__ == "__main__":
    sim_stats.track("audit")  # counted in docs/statistics.md
    main()
