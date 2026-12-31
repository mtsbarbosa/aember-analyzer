#!/usr/bin/env python3
"""Screen AI changes on stored positions (app running).

  tools/positions.py record house-1 --positions 2000 --rollouts 200          # slow, once
  tools/positions.py screen house-1 --b "tactical:houseReadyCreatureFactor=0.5" [--b ...]

Recording plays matches over a pool, keeps some of their decisions (--kind house or main) and labels every legal
option by the mover's win rate over rollouts finished by the tactical AI. Screening asks each AI what it would do in
every stored position and compares the value of its choices with the current AI's (--base). It takes seconds, but it
only judges one decision at a time and by rollouts the current AI played: confirm anything it likes with ai-ab.py.

The library is .simulations/positions/<name>.jsonl.gz. Record again when engine or card changes move the game.
"""
import argparse, json, os, urllib.error, urllib.request

import sim_stats

BASE = os.environ.get("BASE_URL", "http://localhost:8080")


def post(path, body):
    request = urllib.request.Request(BASE + path, json.dumps(body).encode(), {"Content-Type": "application/json"})
    try:
        with urllib.request.urlopen(request) as response:
            return json.load(response)
    except urllib.error.HTTPError as error:
        raise SystemExit(f"{error.code}: {error.read().decode()[:400]}")


def main():
    ap = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    sub = ap.add_subparsers(dest="command", required=True)
    record = sub.add_parser("record")
    record.add_argument("name")
    record.add_argument("--pool", default="all")
    record.add_argument("--positions", type=int, default=1000)
    record.add_argument("--rollouts", type=int, default=200)
    record.add_argument("--seed", type=int, default=1)
    record.add_argument("--kind", choices=["house", "main"], default="house")
    record.add_argument("--per-match", type=int, default=2)
    screen = sub.add_parser("screen")
    screen.add_argument("name")
    screen.add_argument("--b", action="append", required=True)
    screen.add_argument("--base", default="tactical")
    screen.add_argument("--show", action="store_true", help="list the choices that lost most against the base")
    a = ap.parse_args()

    if a.command == "record":
        r = post("/api/positions/record", {"name": a.name, "pool": a.pool, "positions": a.positions,
                                           "rollouts": a.rollouts, "seed": a.seed, "kind": a.kind, "perMatch": a.per_match})
        sim_stats.add("positions", r["games"])
        print(f"{r['positions']} positions from {r['matches']} matches in {r['seconds']} s"
              f" ({r['rejected']} dropped: the stored state did not reproduce the decision)")
        return
    for r in post(f"/api/positions/{a.name}/screen", {"ai": a.b, "base": a.base}):
        print(f"{r['ai']}: {r['positions']} positions, {r['changed']} choices differ ({r['better']} better, "
              f"{r['worse']} worse), gain {r['gain']:+.3f} ±{r['half']:.3f} points of win chance per position"
              + (f", {r['unknown']} skipped" if r["unknown"] else ""))
        if a.show:
            for c in r["worst"]:
                print(f"    {c['id']}: {c['base']} ({c['valueBase']:.0f}%) -> {c['variant']} ({c['valueVariant']:.0f}%)")


if __name__ == "__main__":
    main()
