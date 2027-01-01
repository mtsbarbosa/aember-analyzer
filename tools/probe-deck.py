#!/usr/bin/env python3
"""Probe one deck with N verbose (X-Debug) matches and print what it actually does.

Needs the app running (./gradlew bootRun). Nothing is written to disk unless --save DIR is given.

  tools/probe-deck.py Ingrid                       # 40 matches vs pool opponents (seat alternating)
  tools/probe-deck.py Patricia --matches 60 --vs Galilee   # only against decks matching "Galilee" (any imported deck, any set)
  tools/probe-deck.py Gold --seed 500 --save /tmp/gold     # keep raw logs for ad-hoc greps

Output: record, rounds, key timing, amber income/loss by source, and a per-card table
(plays, discards, reaps, fights, win-rate when the card was played). Use --card <id> to print
the AI rationale lines mentioning one card.
"""
import argparse, collections, json, os, re, sys, urllib.parse, urllib.request
from concurrent.futures import ThreadPoolExecutor

BASE = os.environ.get("BASE_URL", "http://localhost:8080")
import sim_stats


def get(path, debug=False):
    req = urllib.request.Request(BASE + path, headers={"X-Debug": "true"} if debug else {})
    return json.load(urllib.request.urlopen(req, timeout=300))


def slug(n):
    n = re.sub(r"\s*\((enters ready|enters stunned)\)", "", n)
    n = re.sub(r"\s*\(player [ab] cannot forge.*", "", n, flags=re.I)
    # card ids drop the letter æ (Dæmo-Saurus is dmo-saurus)
    return re.sub(r"[^a-z0-9]+", "-", n.lower().replace("æ", "")).strip("-")


CHEATS = {"key-charge", "chota-hazri", "key-of-darkness"}
BURST = {"full-moon", "natures-call", "hunting-witch", "too-much-to-protect", "battle-fleet", "mother", "library-access", "labwork"}


def turns_of(log):
    """Split the log into turns: dict(round, player, start, end)."""
    idx = [(i, re.match(r"--- Turn (\d+) / Round (\d+) - Player (\w) ---", e["message"])) for i, e in enumerate(log)]
    idx = [(i, m) for i, m in idx if m]
    out = []
    for k, (i, m) in enumerate(idx):
        end = idx[k + 1][0] if k + 1 < len(idx) else len(log)
        out.append({"round": int(m.group(2)), "player": m.group(3), "start": i, "end": end})
    return out


def cheat_audit(r, mine, won, funnel, bursts):
    log = r["gameState"]["log"]
    turns = [t for t in turns_of(log) if t["player"] == mine]
    seen = {}  # cheat -> dict
    for ti, t in enumerate(turns):
        seg = [e["message"] for e in log[t["start"]:t["end"]]]
        hand = next((m for m in seg if m.startswith(f"Player {mine}'s hand: ")), "")
        names = [slug(x) for x in hand.split("hand: ", 1)[-1].split(", ")] if hand else []
        am = None
        for m in seg:
            mm = re.search(r"does not forge a key \(amber: (\d+)", m) if m.startswith(f"Player {mine}") else None
            if mm: am = int(mm.group(1)); break
            mm = re.match(rf"Player {mine} forges a key! Keys: \d+ \(Player {mine}: (\d+) -> (\d+)\)", m)
            if mm: am = int(mm.group(2)); break
        gain = 0; played = []
        for m in seg:
            mm = re.search(rf"\(Player {mine}: (\d+) -> (\d+)", m)
            if mm and int(mm.group(2)) > int(mm.group(1)) and "forges" not in m: gain += int(mm.group(2)) - int(mm.group(1))
            if m.startswith(f"Player {mine} plays "): played.append(slug(m[len(f"Player {mine} plays "):]))
        if gain >= 6: bursts.append((gain, t["round"], [p for p in played if p in BURST or p in CHEATS], won))
        for c in CHEATS:
            if c in names:
                d = seen.setdefault(c, {"first": t["round"], "held": [], "out": None})
                # archives / hand both appear in hand log; amber at the start of turn
                if d["out"] is None:
                    d["held"].append(am if am is not None else -1)
                    if c in played:
                        pi = seg.index(f"Player {mine} plays " + [x for x in seg if x.startswith(f"Player {mine} plays ") and slug(x[len(f"Player {mine} plays "):]) == c][0].split("plays ", 1)[1])
                        forged = any("forges a key" in m and m.startswith(f"Player {mine}") for m in seg[pi:])
                        d["out"] = ("play-forged" if forged else "play-nofork", t["round"], am)
                    elif any(m == f"Player {mine} discards {c}" for m in seg):
                        d["out"] = ("discarded", t["round"], am)
    for c, d in seen.items():
        funnel.append((c, d["first"], d["held"], d["out"], won))


def print_cheat(funnel, bursts, n):
    print("\n== key-cheat funnel (per cheat card seen in hand, my side)")
    by = collections.defaultdict(list)
    for c, first, held, out, won in funnel: by[c].append((first, held, out, won))
    for c, rows in by.items():
        outs = collections.Counter(o[0] if o else "never resolved" for _, _, o, _ in rows)
        print(f"  {c}: seen in {len(rows)}/{n} games; outcomes {dict(outs)}")
        for kind in ("play-forged", "play-nofork", "discarded", "never resolved"):
            sel = [(f, h, o, w) for f, h, o, w in rows if (o[0] if o else "never resolved") == kind]
            if not sel: continue
            rr = [o[1] - f for f, h, o, w in sel if o]
            am = [o[2] for f, h, o, w in sel if o and o[2] is not None]
            print(f"     {kind:15} n={len(sel):3} win%={100*sum(w for *_, w in sel)/len(sel):3.0f}"
                  + (f" turns-held(avg round gap)={sum(rr)/len(rr):.1f} amber-at-resolution avg={sum(am)/max(1,len(am)):.1f}" if rr else ""))
    print("\n== explosion turns (my turn with >= 6 amber gained in one turn)")
    print(f"  {len(bursts)} turns in {n} games; wins in those games: {sum(1 for b in bursts if b[3])}/{len(bursts)}")
    cnt = collections.Counter()
    for g, rd, cards, w in bursts:
        for cd in set(cards): cnt[cd] += 1
    print("  burst/cheat cards played on explosion turns:", dict(cnt.most_common()))
    for g, rd, cards, w in sorted(bursts, reverse=True)[:8]: print(f"   +{g}A round {rd} cards={cards}")


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("deck", help="case-insensitive substring of the deck name")
    ap.add_argument("--matches", type=int, default=40)
    ap.add_argument("--pool", default="cota", help="deck pool to play against (cota, aoa, all)")
    ap.add_argument("--vs", help="opponents: any imported deck whose name contains this (ignores --pool)")
    ap.add_argument("--seed", type=int, default=1000)
    ap.add_argument("--save")
    ap.add_argument("--cheat", action="store_true", help="key-cheat funnel + explosion-turn audit (Steps 1-2 of docs/fidelity/key-cheat-hold-investigation.md)")
    ap.add_argument("--ai", help="AI variant for the probed deck only, e.g. 'tactical:conditionalHold=true' (opponent stays default tactical)")
    ap.add_argument("--card", help="print rationale lines mentioning this card id/name (first 25)")
    a = ap.parse_args()

    decks = get("/api/decks")
    me = [d for d in decks if a.deck.lower() in d["name"].lower()]
    if len(me) != 1:
        sys.exit("deck match: " + str([d["name"] for d in me]))
    me = me[0]
    if a.vs:
        # --vs searches every imported deck, in or out of a pool and of any set
        opps = [d for d in decks if a.vs.lower() in d["name"].lower() and d["uuid"] != me["uuid"]]
    else:
        pj = get(f"/api/pools/{a.pool}")
        members = pj.get("deckUuids", [])
        pool = [(m.get("deckUuid") or m.get("uuid")) if isinstance(m, dict) else m for m in members]
        opps = [d for d in decks if d["uuid"] in pool and d["uuid"] != me["uuid"]]
    if not opps:
        sys.exit("no opponent matches " + (repr(a.vs) if a.vs else f"in pool {a.pool}"))
    jobs = []
    for i in range(a.matches):
        o = opps[i % len(opps)]
        meA = i % 2 == 0  # seat alternation
        jobs.append((i, o, meA))

    def run(j):
        i, o, meA = j
        x, y = (me, o) if meA else (o, me)
        q = f"seed={a.seed + i}"
        if a.ai:
            q += "&" + ("aiA" if meA else "aiB") + "=" + urllib.parse.quote(a.ai)
        r = get(f"/api/simulate/{x['uuid']}/{y['uuid']}?{q}", debug=True)
        return j, r

    with ThreadPoolExecutor(4) as ex:
        results = list(ex.map(run, jobs))

    wins = 0; rounds = []; first_key = []; keys_lost = []
    inc = collections.Counter(); loss = collections.Counter()
    card = collections.defaultdict(lambda: collections.Counter())
    vs_rec = collections.defaultdict(lambda: [0, 0])
    shown = 0
    funnel = []; bursts = []
    keyrounds = {"me": [], "opp": []}; houses = collections.Counter()
    tempo = {"me": collections.Counter(), "opp": collections.Counter()}
    for (i, o, meA), r in results:
        gs = r["gameState"]; log = gs["log"]
        mine = "A" if meA else "B"
        won = gs["winnerIndex"] == (0 if meA else 1)
        wins += won; rounds.append(gs["round"]); vs_rec[o["name"]][0 if won else 1] += 1
        if a.cheat: cheat_audit(r, mine, won, funnel, bursts)
        played = set(); fk = None
        opp = "B" if mine == "A" else "A"
        for e in log:
            m = e["message"]
            if "forges a key" in m:
                side = "me" if m.startswith("Player " + mine) else "opp"
                keyrounds[side].append(e["round"])
                if won or True: pass
            mc = re.match(r"Player (\w) chooses (\w+)$", m)
            if mc and mc.group(1) == mine: houses[mc.group(2)] += 1
            if not m.startswith("Player " + mine) and not m.startswith("Player " + ("B" if mine == "A" else "A")):
                continue
            mine_msg = m.startswith("Player " + mine)
            ts = tempo["me" if mine_msg else "opp"]
            for kind, pat in (("plays", " plays "), ("reaps", " reaps with "), ("fights", " fights with "), ("discards", " discards ")):
                if m[8:8 + len(pat)] == pat or m.startswith("Player " + (mine if mine_msg else opp) + pat): ts[kind] += 1
            if "is destroyed" in m and False: pass
            mm = re.match(r"Player \w (?:reaps with|fights with|plays|discards) ", m)
            if a.card and a.card.lower().replace(" ", "-") in m.lower().replace(" ", "-") and "tactical AI" in m and mine_msg and shown < 25:
                print(f"[match {i}] {m[:230]}"); shown += 1
            if mine_msg:
                up = re.match(rf"Player {mine} upgrades \S+ with (.+)$", m)
                if up:
                    n = slug(up.group(1)); card[n]["plays"] += 1; played.add(n); ts["plays"] += 1
                if m.startswith(f"Player {mine} plays "):
                    n = slug(m[len(f"Player {mine} plays "):]); card[n]["plays"] += 1; played.add(n)
                elif m.startswith(f"Player {mine} discards "):
                    d = m.split("discards ")[1]
                    if re.fullmatch(r"[a-z0-9-]+", d): card[d]["discards"] += 1
                elif m.startswith(f"Player {mine} reaps with "):
                    mt = re.match(r"Player \w reaps with (\S+) for (\d+)", m)
                    if mt: card[slug(mt.group(1))]["reaps"] += 1; inc["reap"] += int(mt.group(2))
                elif m.startswith(f"Player {mine} fights with "):
                    card[slug(m.split("fights with ")[1].split(" against")[0])]["fights"] += 1
                mt = re.match(r"Player \w gains (\d+) amber from bonus", m)
                if mt: inc["bonus icons"] += int(mt.group(1))
                mt = re.match(r"Player \w steals (\d+)", m)
                if mt: inc["steal"] += int(mt.group(1))
                mt = re.match(r"Player \w gains (\d+) amber(?! from bonus)", m)
                if mt and "reaps" not in m: inc["card effects"] += int(mt.group(1))
                if "forges a key" in m and fk is None: fk = gs["round"]
                if "forges a key" in m:
                    first_key = first_key
            else:
                mt = re.match(r"Player \w steals (\d+)", m)
                if mt: loss["stolen from me"] += int(mt.group(1))
                mt = re.match(r"Player \w captures (\d+) amber from Player " + mine, m)
                if mt: loss["captured from me"] += int(mt.group(1))
        for n in played:
            card[n]["games"] += 1; card[n]["gwins"] += won
        if a.save:
            os.makedirs(a.save, exist_ok=True)
            json.dump(r, open(f"{a.save}/{i:03d}.json", "w"))

    n = len(results)
    print(f"\n== {me['name']}  houses={me['houses']}  {wins}-{n-wins} ({100*wins/n:.0f}%)  avg rounds {sum(rounds)/n:.1f}")
    print("amber income per game:", {k: round(v / n, 1) for k, v in inc.most_common()})
    print("amber taken from it per game:", {k: round(v / n, 1) for k, v in loss.most_common()})
    for side in ("me", "opp"):
        k = keyrounds[side]
        k1 = [0]
        print(f"keys forged per game {side}: {len(k)/n:.2f}; mean round of forges: {sum(k)/max(1,len(k)):.1f}")
    for side in ("me", "opp"):
        t = tempo[side]
        print(f"actions per game {side}: plays {t['plays']/n:.1f}  reaps {t['reaps']/n:.1f}  fights {t['fights']/n:.1f}  discards {t['discards']/n:.1f}")
    print("house choices per game:", {h: round(c / n, 1) for h, c in houses.most_common()})
    print("\nrecord by opponent:")
    for k, (w, l) in sorted(vs_rec.items(), key=lambda kv: kv[1][0] / max(1, sum(kv[1]))):
        print(f"  {w}-{l}  {k}")
    if a.cheat: print_cheat(funnel, bursts, n)
    print("\ncard                          games  win%  plays discards reaps fights")
    rows = sorted(card.items(), key=lambda kv: -kv[1]["plays"])
    for name, c in rows:
        if not c["plays"] and not c["discards"]: continue
        g = c["games"]
        print(f"  {name[:28]:28} {g:5} {100*c['gwins']/g if g else 0:5.0f} {c['plays']:6} {c['discards']:8} {c['reaps']:5} {c['fights']:6}")


if __name__ == "__main__":
    sim_stats.track("probe")  # counted in docs/statistics.md
    main()
