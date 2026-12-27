#!/usr/bin/env python3
"""How the AI plays with a setting, not how often it wins (app running). Run it before adopting an A/B winner.

  tools/ai-style.py tactical "tactical:boardControlWeight=0.25"
  tools/ai-style.py --card key-charge tactical "tactical:keyCheatHoldWindow=3"
  tools/ai-style.py --wipes tactical "tactical:wipeWastePenalty=0.25"

Every SPEC plays the same seeds. Without options both sides use it, and the line is per game, both players summed.
--card CARD: the decks holding the card use SPEC against the default AI; plays and discards of it per game.
--wipes: share of tagged wipe plays that do not hit the enemy harder than the player's own side.
"""
import argparse, json, os, random, re, urllib.parse, urllib.request
from concurrent.futures import ThreadPoolExecutor

BASE = os.environ.get("BASE_URL", "http://localhost:8080")
import sim_stats
STATS = {"reaps": "reaps", "fights": "fights", "actionAbilitiesUsed": "actions", "cardsPlayed": "plays",
         "cardsDiscarded": "discards"}


def get(path, debug=False):
    request = urllib.request.Request(BASE + path, headers={"X-Debug": "true"} if debug else {})
    return json.load(urllib.request.urlopen(request, timeout=300))


def simulate(a, b, seed, ai_a, ai_b, debug=False):
    query = urllib.parse.urlencode({"seed": seed, "aiA": ai_a, "aiB": ai_b})
    return get(f"/api/simulate/{a}/{b}?{query}", debug)


def messages(result):
    return [entry["message"] for entry in result["gameState"]["log"]]


def slug(name):
    return re.sub(r"[^a-z0-9-]", "", name.lower().replace(" ", "-"))


def style(specs, pool, games, seed, ex):
    rng = random.Random(seed)
    jobs = [(seed + i, *rng.sample(pool, 2)) for i in range(games)]
    for spec in specs:
        def play(job):
            s, a, b = job
            r = simulate(a, b, s, spec, spec)
            return [sum(p[k] for p in r["statistics"]) for k in STATS] + [r["rounds"]]
        total = [sum(column) / games for column in zip(*ex.map(play, jobs))]
        print(f"{spec}\n    " + "  ".join(f"{n} {v:.2f}" for n, v in zip([*STATS.values(), "rounds"], total))
              + f"  fights/reap {total[1] / total[0]:.3f}", flush=True)


def card_use(specs, pool, card, games, seed, ex):
    holders = [d for d in pool if any(c["cardId"] == card for c in get(f"/api/decks/{d}")["cards"])]
    if not holders: raise SystemExit(f"no pool deck holds {card}")
    rng = random.Random(seed)
    jobs = [(seed + i, holders[i % len(holders)], rng.choice([d for d in pool if d != holders[i % len(holders)]]))
            for i in range(games)]
    print(f"{card}: {len(holders)} decks, {games} games")
    for spec in specs:
        def play(job):
            s, deck, opponent = job
            log = messages(simulate(deck, opponent, s, spec, "tactical", debug=True))
            # Plays are logged by name ("plays Mimicry as X"), discards by card id.
            plays = sum(1 for m in log if m.startswith("Player A plays ")
                        and slug(re.split(r" as | \(", m[len("Player A plays "):])[0]) == card)
            return plays, sum(1 for m in log if m == f"Player A discards {card}")
        plays, discards = (sum(column) / games for column in zip(*ex.map(play, jobs)))
        print(f"  {spec:60} plays {plays:.2f}  discards {discards:.2f}", flush=True)


def wipes(specs, pool, games, seed, ex):
    rng = random.Random(seed)
    jobs = [(seed + i, *rng.sample(pool, 2)) for i in range(games)]
    for spec in specs:
        def play(job):
            s, a, b = job
            found = (re.search(r"hitsEnemy=([\d.]+) hitsOwn=([\d.]+)", m)
                     for m in messages(simulate(a, b, s, spec, spec, debug=True)) if "tactical AI: play " in m)
            return [(float(f[1]), float(f[2])) for f in found if f]
        hit = [x for result in ex.map(play, jobs) for x in result]
        poor = sum(enemy <= own for enemy, own in hit) / max(1, len(hit))
        print(f"{spec}\n    wipe plays {len(hit) / games:.3f} a game, not hitting the enemy harder {poor:.1%}", flush=True)


def main():
    ap = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    ap.add_argument("specs", nargs="+", help='"tactical" or "tactical:name=value,..."')
    ap.add_argument("--card", action="append", help="card id; repeatable")
    ap.add_argument("--wipes", action="store_true")
    ap.add_argument("--games", type=int, help="default 20000, with --card 3000, with --wipes 4000")
    ap.add_argument("--seed", type=int, default=700_000)
    ap.add_argument("--pool", default="all")
    a = ap.parse_args()
    pool = [m if isinstance(m, str) else m["deckUuid"] for m in get(f"/api/pools/{a.pool}")["deckUuids"]]
    with ThreadPoolExecutor(os.cpu_count() or 4) as ex:
        if a.card:
            for card in a.card: card_use(a.specs, pool, card, a.games or 3000, a.seed, ex)
        if a.wipes: wipes(a.specs, pool, a.games or 4000, a.seed, ex)
        if not a.card and not a.wipes: style(a.specs, pool, a.games or 20_000, a.seed, ex)


if __name__ == "__main__":
    sim_stats.track("probe")  # counted in docs/statistics.md
    main()
