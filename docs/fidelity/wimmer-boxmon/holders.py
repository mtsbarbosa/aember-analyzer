# paired A/B over every pool deck matching a card filter: holders.py --cards a,b [--all-of] --games N "tactical:..."
import argparse, json, math, statistics, urllib.parse, urllib.request
from concurrent.futures import ThreadPoolExecutor
B="http://localhost:8080"
g=lambda p: json.load(urllib.request.urlopen(B+p, timeout=300))
ap=argparse.ArgumentParser()
ap.add_argument("variants", nargs="+"); ap.add_argument("--cards", required=True); ap.add_argument("--all-of", action="store_true")
ap.add_argument("--games", type=int, default=2000); ap.add_argument("--seed", type=int, default=70000); ap.add_argument("--per-deck", action="store_true")
a=ap.parse_args()
pool=set()
for k in ("cota","aoa","wc"): pool|={(m.get("deckUuid") or m.get("uuid")) if isinstance(m,dict) else m for m in g(f"/api/pools/{k}")["deckUuids"]}
D=[d for d in g("/api/decks") if d["uuid"] in pool]
want=set(a.cards.split(","))
def holds(d):
    ids={c["cardId"] for c in g(f"/api/decks/{d['uuid']}")["cards"]}
    return want<=ids if a.all_of else bool(want&ids)
T=[d for d in D if holds(d)]
print(len(T),"holders", [d["name"][:14] for d in T][:20], flush=True)
def play(t,opp,i,ai):
    first=i%2==0
    x,y=(t,opp) if first else (opp,t)
    q=urllib.parse.urlencode({"seed":a.seed+i,"aiA":ai if first else "tactical","aiB":"tactical" if first else ai})
    return int(g(f"/api/simulate/{x}/{y}?{q}")["winnerIndex"]==(0 if first else 1))
with ThreadPoolExecutor(16) as ex:
    jobs=[(t["uuid"], [d["uuid"] for d in D if d["uuid"]!=t["uuid"]], i, t["name"]) for t in T for i in range(a.games)]
    run=lambda ai: list(ex.map(lambda j: play(j[0], j[1][j[2]%len(j[1])], j[2], ai), jobs))
    base=run("tactical")
    for v in a.variants:
        w=run(v)
        d=[y-x for x,y in zip(base,w)]
        h=1.96*statistics.pstdev(d)/math.sqrt(len(d))
        print(f"{v:80} base {100*sum(base)/len(base):.1f}  diff {100*sum(d)/len(d):+.2f} ±{100*h:.2f}", flush=True)
        if a.per_deck:
            n=a.games
            for k,t in enumerate(T):
                seg=d[k*n:(k+1)*n]; print(f"    {t['name'][:30]:30} {100*sum(seg)/n:+.1f} ±{196*statistics.pstdev(seg)/math.sqrt(n):.1f}")
