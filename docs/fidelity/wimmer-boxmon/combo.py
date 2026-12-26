# Generosity / Key Abduction audit over verbose matches
import json, urllib.request, urllib.parse, re, collections, sys, pickle
from concurrent.futures import ThreadPoolExecutor
B="http://localhost:8080"
def g(p, dbg=False):
    return json.load(urllib.request.urlopen(urllib.request.Request(B+p, headers={"X-Debug":"true"} if dbg else {}), timeout=300))
D=g("/api/decks")
me,opp=(next(d["uuid"] for d in D if d["name"].startswith(n)) for n in ("Wimmer","Boxmon"))
ai=sys.argv[2] if len(sys.argv)>2 else "tactical"
def play(i):
    first=i%2==0
    x,y=(me,opp) if first else (opp,me)
    q=urllib.parse.urlencode({"seed":9000+i,"aiA":ai if first else "tactical","aiB":"tactical" if first else ai})
    r=g(f"/api/simulate/{x}/{y}?{q}", True)
    return {"i":i,"me":"A" if first else "B","won":r["gameState"]["winnerIndex"]==(0 if first else 1),"rounds":r["gameState"]["round"],"log":[e["message"] for e in r["gameState"]["log"]]}
with ThreadPoolExecutor(12) as ex: games=list(ex.map(play, range(int(sys.argv[1]))))
pickle.dump(games, open("/tmp/wimmer-boxmon/games.pkl","wb"))
print("win", sum(x["won"] for x in games), "/", len(games))
