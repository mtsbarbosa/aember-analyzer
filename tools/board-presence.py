#!/usr/bin/env python3
"""Board presence of decks, measured from the "board:" trace lines of verbose matches.

Needs the app running. Every match is credited to BOTH decks that played it, so each deck's numbers come from
all its matches (seat alternating, opponents spread over the pool).

  tools/board-presence.py "Quick Syco" --matches 120         # one deck vs the pool
  tools/board-presence.py --all --matches 40                 # every pool deck (table sorted by removal ratio)
  tools/board-presence.py --all --matches 40 --by win        # sort by win rate instead

Per deck:
  played        creatures played per game
  life          own turns a creature survives after the turn it was played (mean, p50, p70, p90, p95; creatures
                still alive at the end count up to the end), dead0 = share that never got to act (dead before the next own turn)
  removed       enemy creatures that left play on this deck's turns per game (fight / effect destroy / bounce-shuffle-other)
  lost          own creatures lost per game (to the opponent's turns / on its own turns = self-inflicted)
  ratio         removed / lost to the opponent's turns: > 1 = the deck takes out more than it loses
  board diff    creatures (and power) on its side minus the opponent's at the end of its own turns, lead% = turns with more creatures
With --all the table also prints the tier of the deck (docs/deck-pool/cota-tiers.json) and the Spearman correlation of
the board-control ratio / board diff with the win rate and with the tier.
"""
import argparse, collections, json, os, re, sys, urllib.request
from concurrent.futures import ThreadPoolExecutor

BASE = os.environ.get("BASE_URL", "http://localhost:8080")
import sim_stats


def get(path, debug=False):
    req = urllib.request.Request(BASE + path, headers={"X-Debug": "true"} if debug else {})
    return json.load(urllib.request.urlopen(req, timeout=300))


def pct(xs, p):
    if not xs: return 0.0
    xs = sorted(xs); k = (len(xs) - 1) * p / 100; lo = int(k); hi = min(lo + 1, len(xs) - 1)
    return xs[lo] + (xs[hi] - xs[lo]) * (k - lo)


def spearman(a, b):
    def rank(v):
        order = sorted(range(len(v)), key=lambda i: v[i]); r = [0.0] * len(v); i = 0
        while i < len(v):
            j = i
            while j + 1 < len(v) and v[order[j + 1]] == v[order[i]]: j += 1
            for k in range(i, j + 1): r[order[k]] = (i + j) / 2
            i = j + 1
        return r
    ra, rb = rank(a), rank(b); n = len(a)
    ma, mb = sum(ra) / n, sum(rb) / n
    num = sum((x - ma) * (y - mb) for x, y in zip(ra, rb))
    den = (sum((x - ma) ** 2 for x in ra) * sum((y - mb) ** 2 for y in rb)) ** 0.5
    return num / den if den else 0.0


class Stats:
    def __init__(self):
        self.games = 0; self.wins = 0; self.played = 0
        self.life = []; self.dead0 = 0; self.alive_end = 0
        self.removed = collections.Counter(); self.lost_opp = 0; self.lost_self = 0
        self.diff = []; self.pdiff = []; self.lead = 0; self.turns = 0


def analyse(log, winner, seat_stats):
    """seat_stats: {0: Stats, 1: Stats} of the two players of one match."""
    turn_owner = {}
    for e in log: turn_owner[e["turn"]] = e["activePlayerIndex"]
    last_turn = max(turn_owner) if turn_owner else 0
    enters = {}      # instance -> (turn, owner)
    destroyed = {}   # instance -> turn
    fight_dies = collections.Counter()   # (turn, cardId, controller) -> count of fight deaths
    for e in log:
        m = e["message"]
        if not m.startswith("board:"): continue
        p = m.split()
        if p[1] == "destroyed": destroyed[p[3]] = e["turn"]
        elif p[1] == "fight":
            # board: fight <att> P<c> dies=<b> vs <def> P<c> dies=<b>
            if p[4] == "dies=true": fight_dies[(e["turn"], p[2], int(p[3][1:]))] += 1
            if p[8] == "dies=true": fight_dies[(e["turn"], p[6], int(p[7][1:]))] += 1
    for pl in (0, 1):
        seat_stats[pl].games += 1; seat_stats[pl].wins += (winner == pl)
    gone = set()
    for e in log:
        m = e["message"]
        if not m.startswith("board:"): continue
        p = m.split(); kind = p[1]; t = e["turn"]; active = e["activePlayerIndex"]
        if kind == "enter":
            owner = int(p[4][1:]); enters[p[3]] = (t, owner, p[2]); seat_stats[owner].played += 1
        elif kind == "leave":
            inst = p[3]; ctrl = int(p[4][1:])
            if inst in gone: continue
            gone.add(inst)
            if inst in enters:
                et, owner, _ = enters[inst]
                own_turns = sum(1 for x in range(et + 1, t + 1) if turn_owner.get(x) == owner)
                seat_stats[owner].life.append(own_turns)
                if own_turns == 0: seat_stats[owner].dead0 += 1
            # who removed it: the active player at that time; fights are attributed to the fight cause
            if ctrl != active:
                how = "fight" if fight_dies.get((t, p[2], ctrl), 0) > 0 else ("effect" if inst in destroyed else "other")
                if how == "fight": fight_dies[(t, p[2], ctrl)] -= 1
                seat_stats[active].removed[how] += 1
                seat_stats[ctrl].lost_opp += 1
            else:
                seat_stats[ctrl].lost_self += 1
        elif kind == "snapshot":
            c = {}
            for tok in p[2:]:
                k, v = tok.split("="); c[int(k[1:])] = [int(x) for x in v.split("/")]
            me, opp = c[active], c[1 - active]
            st = seat_stats[active]
            st.diff.append(me[0] - opp[0]); st.pdiff.append(me[1] - opp[1]); st.turns += 1
            st.lead += me[0] > opp[0]
    for inst, (et, owner, _) in enters.items():
        if inst not in gone:
            own_turns = sum(1 for x in range(et + 1, last_turn + 1) if turn_owner.get(x) == owner)
            seat_stats[owner].life.append(own_turns); seat_stats[owner].alive_end += 1


def run_matches(decks, opps_of, n, seed):
    jobs = []
    k = 0
    for d in decks:
        opps = opps_of(d)
        for i in range(n):
            o = opps[i % len(opps)]
            jobs.append((d, o, i % 2 == 0, seed + k)); k += 1

    def run(j):
        d, o, dA, s = j
        x, y = (d, o) if dA else (o, d)
        return j, get(f"/api/simulate/{x['uuid']}/{y['uuid']}?seed={s}", debug=True)

    with ThreadPoolExecutor(4) as ex:
        return list(ex.map(run, jobs))


def row(name, st):
    n = max(1, st.games)
    life = st.life
    tot_removed = sum(st.removed.values())
    return {
        "name": name, "games": st.games, "win": 100 * st.wins / n, "played": st.played / n,
        "life_mean": sum(life) / max(1, len(life)), "p50": pct(life, 50), "p70": pct(life, 70), "p90": pct(life, 90), "p95": pct(life, 95),
        "dead0": 100 * st.dead0 / max(1, st.played), "alive": 100 * st.alive_end / max(1, st.played),
        "rem": tot_removed / n, "rem_f": st.removed["fight"] / n, "rem_e": st.removed["effect"] / n, "rem_o": st.removed["other"] / n,
        "lost_opp": st.lost_opp / n, "lost_self": st.lost_self / n,
        "ratio": tot_removed / max(1.0, st.lost_opp),
        "diff": sum(st.diff) / max(1, len(st.diff)), "pdiff": sum(st.pdiff) / max(1, len(st.pdiff)),
        "lead": 100 * st.lead / max(1, st.turns),
    }


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("deck", nargs="*", help="deck name substrings")
    ap.add_argument("--all", action="store_true")
    ap.add_argument("--pool", default="cota", help="deck pool (cota, aoa, all)")
    ap.add_argument("--matches", type=int, default=60, help="matches started per deck")
    ap.add_argument("--seed", type=int, default=5000)
    ap.add_argument("--by", default="ratio", choices=["ratio", "win", "life", "diff", "removed"])
    a = ap.parse_args()

    decks = get("/api/decks")
    pool = get(f"/api/pools/{a.pool}").get("deckUuids", [])
    pool = [(m.get("deckUuid") or m.get("uuid")) if isinstance(m, dict) else m for m in pool]
    members = [d for d in decks if d["uuid"] in pool]
    if a.all: chosen = members
    else:
        chosen = [d for d in members if any(s.lower() in d["name"].lower() for s in a.deck)]
        if not chosen: sys.exit("no deck matches " + str(a.deck))
    tiers = {}
    try: tiers = json.load(open(os.path.join(os.path.dirname(__file__), "..", f"docs/deck-pool/{a.pool}-tiers.json")))
    except Exception: pass

    results = run_matches(chosen, lambda d: [o for o in members if o["uuid"] != d["uuid"]], a.matches, a.seed)
    stats = collections.defaultdict(Stats)
    for (d, o, dA, s), r in results:
        gs = r["gameState"]
        a_deck, b_deck = (d, o) if dA else (o, d)
        seat = {0: stats[a_deck["uuid"]], 1: stats[b_deck["uuid"]]}
        # a deck facing itself would share the object: not possible (opponents exclude self)
        analyse(gs["log"], gs["winnerIndex"], seat)

    names = {d["uuid"]: d["name"] for d in decks}
    rows = [dict(row(names[u], st), uuid=u) for u, st in stats.items() if u in {d["uuid"] for d in chosen}]
    key = {"ratio": "ratio", "win": "win", "life": "life_mean", "diff": "diff", "removed": "rem"}[a.by]
    rows.sort(key=lambda r: -r[key])
    print(f"{'deck':24} T  win%  played life(mean p50 p70 p90 p95) dead0% alive% | removed(f/e/o)  lost(opp/self) ratio | diff pdiff lead%")
    for r in rows:
        t = tiers.get(r["uuid"])
        print(f"{r['name'][:24]:24} {('' if t is None else int(t)):>1} {r['win']:5.1f} {r['played']:6.1f}  "
              f"{r['life_mean']:4.1f} {r['p50']:3.0f} {r['p70']:3.0f} {r['p90']:3.0f} {r['p95']:3.0f}   {r['dead0']:5.1f} {r['alive']:5.1f} | "
              f"{r['rem']:4.1f} ({r['rem_f']:.1f}/{r['rem_e']:.1f}/{r['rem_o']:.1f})  {r['lost_opp']:4.1f}/{r['lost_self']:.1f} {r['ratio']:5.2f} | "
              f"{r['diff']:5.2f} {r['pdiff']:6.1f} {r['lead']:5.0f}")
    if a.all and len(rows) >= 5:
        win = [r["win"] for r in rows]
        print("\nSpearman vs win rate:", {m: round(spearman([r[m] for r in rows], win), 2)
                                          for m in ("ratio", "diff", "pdiff", "lead", "life_mean", "rem", "lost_opp", "dead0")})
        tl = [(r, tiers[r["uuid"]]) for r in rows if r["uuid"] in tiers]
        if len(tl) >= 5:
            tv = [t for _, t in tl]
            print("Spearman vs hand tier:", {m: round(spearman([r[m] for r, _ in tl], tv), 2)
                                             for m in ("ratio", "diff", "pdiff", "lead", "life_mean", "rem", "lost_opp", "dead0")})


if __name__ == "__main__":
    sim_stats.track("board")  # counted in docs/statistics.md
    main()
