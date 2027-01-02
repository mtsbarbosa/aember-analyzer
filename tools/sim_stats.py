#!/usr/bin/env python3
"""Keeps docs/statistics.md: how many matches we have simulated, plus curious facts about them.

  python3 tools/sim_stats.py                  re-render docs/statistics.md
  python3 tools/sim_stats.py add <kind> <n>   count n matches under <kind>
  python3 tools/sim_stats.py facts <batch>    recompute the facts from a multi-deck batch in .simulations/

Scripts that call /api/simulate count themselves with `sim_stats.track("<kind>")`; rerun-ladder.sh uses `add`.
State lives in docs/statistics.json; the markdown is generated from it.
"""
import atexit, collections, datetime, fcntl, glob, json, os, sys, threading, urllib.request
from pathlib import Path

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from sim_results_io import iter_results  # noqa: E402

ROOT = Path(__file__).resolve().parent.parent
STATE = ROOT / "docs/statistics.json"
REPORT = ROOT / "docs/statistics.md"
KINDS = {"ladder": "Ladders", "ab": "Paired A/B tests", "probe": "Deck probes", "audit": "Play-order audits",
         "board": "Board-presence runs", "trace": "AI trace replays", "positions": "Position rollouts"}
DEFAULT = {
    "estimated": {"as_of": "2026-12-16", "items": [
        ["Ladders, size known (155 batches)", 5_478_390],
        ["Ladders, size not recorded (16 batches)", 400_000],
        ["Paired A/B tests (rough, 2-4M)", 3_000_000],
        ["Probes, audits, ablations (rough)", 300_000]]},
    "tracked": {}, "facts": None}


def update(change=lambda s: None):
    with open(STATE, "a+") as f:  # locked: several tools or sessions may finish at once
        fcntl.flock(f, fcntl.LOCK_EX)
        f.seek(0)
        text = f.read()
        state = json.loads(text) if text.strip() else json.loads(json.dumps(DEFAULT))
        change(state)
        f.seek(0)
        f.truncate()
        f.write(json.dumps(state, indent=2, ensure_ascii=False) + "\n")
        f.flush()
        REPORT.write_text(render(state))


def add(kind, n):
    if n <= 0:
        return
    def change(s):
        s["tracked"][kind] = s["tracked"].get(kind, 0) + n
    update(change)


def matches_in(req):
    """How many matches one request plays: 0 outside /api/simulate/, a batch call carries them in its body."""
    url = req if isinstance(req, str) else req.full_url
    if url.endswith("/api/simulate/batch"):
        return len(json.loads(req.data)["matches"])
    return 1 if "/api/simulate/" in url else 0


def track(kind):
    """Count the matches of every successful /api/simulate/ request of this process and save the total at exit."""
    count, lock, real = [0], threading.Lock(), urllib.request.urlopen
    def counting(req, *a, **kw):
        res = real(req, *a, **kw)
        n = matches_in(req)
        with lock:
            count[0] += n
        return res
    urllib.request.urlopen = counting
    def save():
        try:
            add(kind, count[0])
        except Exception as e:  # statistics must never break a measurement
            print(f"sim_stats: not recorded ({e})", file=sys.stderr)
    atexit.register(save)


def first_player(seed):
    """firstPlayerIndex as GameEngine draws it: the second nextInt(2) of java.util.Random(seed)."""
    m, mask = 0x5DEECE66D, (1 << 48) - 1
    s = (seed ^ m) & mask
    for _ in range(2):
        s = (s * m + 0xB) & mask
    return s >> 47


def facts(batch):
    d = Path(glob.glob(str(ROOT / f".simulations/{batch}*"))[0])
    meta = json.load(open(d / "batch.json"))
    names = {x["uuid"]: x["name"] for x in meta["deckPool"]}
    ratings = {r["deckUuid"]: r for r in json.load(open(d / "ratings.json"))}
    n = first_wins = timeouts = 0
    rounds, tot = collections.Counter(), collections.Counter()
    picks = collections.Counter()
    deck = collections.defaultdict(collections.Counter)
    houses = collections.defaultdict(set)
    h2h = collections.defaultdict(collections.Counter)
    record = {}
    for r in iter_results(d.name, str(ROOT)):
        w = r["winnerIndex"]
        if w not in (0, 1):
            continue
        n += 1
        ids = (r["deckUuidA"], r["deckUuidB"])
        first_wins += w == first_player(r["seed"])
        timeouts += r["endCause"] != "KEYS"
        rounds[r["rounds"]] += 1
        h2h[frozenset(ids)][ids[w]] += 1
        game = collections.Counter()
        for i, s in enumerate(r["statistics"]):
            houses[ids[i]] |= s["housesChosen"].keys()
            picks.update(s["housesChosen"])
            deck[ids[i]]["games"] += 1
            for k in ("reaps", "fights", "cardsPlayed", "cardsDiscarded", "keysForged"):
                game[k] += s[k]
                deck[ids[i]][k] += s[k]
        tot += game
        for k in ("fights", "cardsPlayed", "reaps"):
            if game[k] > record.get(k, [0])[0]:
                record[k] = [game[k], names[ids[0]], names[ids[1]], r["seed"]]

    out = []
    def section(title, rows):
        out.append([title, rows])
    pct = lambda a, b: f"{100 * a / b:.1f}%"
    ordered = sorted(rounds.elements())
    section("The games", [
        ["Matches in this ladder", f"{n:,}"],
        ["First player wins", pct(first_wins, n)],
        ["Ended on the round limit", f"{timeouts:,} ({pct(timeouts, n)})"],
        ["Median game", f"{ordered[n // 2]} rounds"],
        ["Shortest / longest game", f"{ordered[0]} / {ordered[-1]} rounds"],
        ["Cards played", f"{tot['cardsPlayed']:,} ({tot['cardsPlayed'] / n:.1f} a game)"],
        ["Cards discarded", f"{tot['cardsDiscarded']:,} ({tot['cardsDiscarded'] / n:.1f} a game)"],
        ["Reaps", f"{tot['reaps']:,} ({tot['reaps'] / n:.1f} a game)"],
        ["Fights", f"{tot['fights']:,} ({tot['fights'] / n:.1f} a game)"],
        ["Keys forged", f"{tot['keysForged']:,}"]])
    label = {"fights": "Most fights", "cardsPlayed": "Most cards played", "reaps": "Most reaps"}
    section("Records, single game (both players)",
            [[label[k], f"{v[0]}: {v[1]} vs {v[2]} (seed {v[3]})"] for k, v in record.items()])
    def extreme(title, key, fmt, pick=max):
        u = pick(deck, key=lambda u: deck[u][key] / deck[u]["games"])
        return [title, f"{names[u]} ({fmt.format(deck[u][key] / deck[u]['games'])} a game)"]
    section("Deck personalities", [
        extreme("Most aggressive", "fights", "{:.1f} fights"),
        extreme("Most peaceful", "fights", "{:.1f} fights", min),
        extreme("Biggest reaper", "reaps", "{:.1f} reaps"),
        extreme("Reaps the least", "reaps", "{:.1f} reaps", min),
        extreme("Plays the most cards", "cardsPlayed", "{:.1f} plays"),
        extreme("Discards the most", "cardsDiscarded", "{:.1f} discards")])
    wr = {u: ratings[u]["winRate"] for u in ratings}
    best, worst = max(wr, key=wr.get), min(wr, key=wr.get)
    score = lambda u: ratings[u]["aemberScore"]
    pairs = []
    for k, c in h2h.items():
        a, b = sorted(k, key=score, reverse=True)
        pairs.append((a, b, c[a], c[b]))
    lop = max(pairs, key=lambda x: abs(x[2] - x[3]))
    lw = (lop[0], lop[1], lop[2], lop[3]) if lop[2] >= lop[3] else (lop[1], lop[0], lop[3], lop[2])
    up = max((x for x in pairs if x[3] > x[2]), key=lambda x: score(x[0]) - score(x[1]), default=None)
    rows = [["Best deck", f"{names[best]} ({100 * wr[best]:.1f}% wins)"],
            ["Worst deck", f"{names[worst]} ({100 * wr[worst]:.1f}% wins)"],
            ["Most lopsided pairing", f"{names[lw[0]]} beat {names[lw[1]]} {lw[2]}-{lw[3]}"],
            ["Pairings that ended exactly even", f"{sum(x[2] == x[3] for x in pairs):,} of {len(pairs):,}"]]
    if up:
        rows.append(["Biggest giant-slayer", f"{names[up[1]]} ({score(up[1]):.1f}) beat {names[up[0]]} "
                     f"({score(up[0]):.1f}) {up[3]}-{up[2]}"])
    section("Rivalries (30 games per pairing, so single pairings are noisy)", rows)
    by_house = collections.defaultdict(list)
    for u, hs in houses.items():
        for h in hs:
            by_house[h].append(wr[u])
    section("Houses", [[h.title(), f"chosen {pct(picks[h], sum(picks.values()))} of turns, in {len(v)} decks, "
                        f"which win {100 * sum(v) / len(v):.1f}% on average"]
                       for h, v in sorted(by_house.items(), key=lambda x: -sum(x[1]) / len(x[1]))])
    result = {"batch": d.name, "completed": (meta.get("completedAt") or "")[:10], "sections": out}
    update(lambda s: s.update(facts=result))


def render(s):
    est = s["estimated"]
    e = sum(n for _, n in est["items"])
    t = sum(s["tracked"].values())
    L = ["# Simulation statistics", "",
         "_Generated by `tools/sim_stats.py` from `docs/statistics.json`. Do not edit by hand._", "",
         f"## Matches simulated: ~{(e + t) / 1e6:.2f} million", "",
         f"### Before tracking (estimated, as of {est['as_of']})", "", "| Source | Matches |", "|---|---:|"]
    L += [f"| {k} | ~{n:,} |" for k, n in est["items"]] + [f"| **Subtotal** | **~{e:,}** |"]
    L += ["", "### Counted since then", "", "| Source | Matches |", "|---|---:|"]
    L += [f"| {label} | {s['tracked'].get(k, 0):,} |" for k, label in KINDS.items()] + [f"| **Subtotal** | **{t:,}** |"]
    L += ["", "Counted by `rerun-ladder.sh`, `ai-ab.py`, `probe-deck.py`, `play-order-audit.py`, `board-presence.py` and "
          "`ai-trace.py`. Unit tests, the smoke test and direct API calls are not counted."]
    f = s.get("facts")
    if f:
        L += ["", "## Curious statistics", "",
              f"From ladder `{f['batch']}` ({f['completed']}). Refresh with `python3 tools/sim_stats.py facts <batch>`."]
        for title, rows in f["sections"]:
            L += ["", f"### {title}", "", "| | |", "|---|---|"] + [f"| {k} | {v} |" for k, v in rows]
    return "\n".join(L) + "\n"


if __name__ == "__main__":
    a = sys.argv[1:]
    if a[:1] == ["add"] and len(a) == 3 and a[1] in KINDS:
        add(a[1], int(a[2]))
    elif a[:1] == ["facts"] and len(a) == 2:
        facts(a[1])
    elif not a:
        update()
    else:
        sys.exit(__doc__)
