# paired matchup probe: mu.py [--games N] [--seed S] "me:tactical:..." "opp:tactical:..."
import argparse, json, math, statistics, urllib.parse, urllib.request
from concurrent.futures import ThreadPoolExecutor
B = "http://localhost:8080"
g = lambda p: json.load(urllib.request.urlopen(B + p, timeout=300))
ap = argparse.ArgumentParser()
ap.add_argument("variants", nargs="*"); ap.add_argument("--games", type=int, default=2000); ap.add_argument("--seed", type=int, default=5000)
ap.add_argument("--me", default="Wimmer"); ap.add_argument("--opp", default="Boxmon")
a = ap.parse_args()
D = g("/api/decks")
me, opp = (next(d["uuid"] for d in D if d["name"].startswith(n)) for n in (a.me, a.opp))
def play(i, mai, oai):
    first = i % 2 == 0
    x, y = (me, opp) if first else (opp, me)
    q = urllib.parse.urlencode({"seed": a.seed + i, "aiA": mai if first else oai, "aiB": oai if first else mai})
    r = g(f"/api/simulate/{x}/{y}?{q}")
    return int(r["winnerIndex"] == (0 if first else 1))
with ThreadPoolExecutor(16) as ex:
    base = list(ex.map(lambda i: play(i, "tactical", "tactical"), range(a.games)))
    print(f"{a.me} base {100*sum(base)/len(base):.1f}% over {a.games}")
    for v in a.variants:
        side, ai = v.split(":", 1)
        w = list(ex.map(lambda i: play(i, ai if side == "me" else "tactical", ai if side == "opp" else "tactical"), range(a.games)))
        d = [y - x for x, y in zip(base, w)]
        h = 1.96 * statistics.pstdev(d) / math.sqrt(len(d))
        print(f"{v:70} {100*sum(w)/len(w):5.1f}%  diff {100*sum(d)/len(d):+5.1f} ±{100*h:.1f}", flush=True)
