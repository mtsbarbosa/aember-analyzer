import subprocess, json, urllib.request
B="http://localhost:8080"
g=lambda p: json.load(urllib.request.urlopen(B+p))
D=g("/api/decks")
S="/tmp/wimmer-boxmon"
for side,name in (("me","Wimmer"),("opp","Boxmon")):
    u=next(d["uuid"] for d in D if d["name"].startswith(name))
    cards=sorted({c["cardId"] for c in g(f"/api/decks/{u}")["cards"]})
    print("==", name, flush=True)
    subprocess.run(["python3", f"{S}/mu.py","--games","4000"]+[f"{side}:tactical:avoidPlays={c}" for c in cards])
