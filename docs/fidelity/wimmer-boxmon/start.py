import json,re,pickle,collections,glob,os,sys
sys.path.insert(0,"/tmp/wimmer-boxmon")
from toon import game
S="/tmp/wimmer-boxmon"
san=lambda x: re.sub(r"[^a-z0-9-]","",x.lower().replace(" ","-"))
P=json.load(open(S+"/positions.json"))
def stats(turns):
    n=len(turns); return n, sum(t[0] for t in turns)/n, sum(t[0]==0 for t in turns)/n, sum(t[1] for t in turns)/n, sum(t[1] for t in turns)/max(1,sum(t[0] for t in turns))
H=collections.defaultdict(list)
for p in P:
    me=p["me_name"]; ids=[c for c in p["me"]["play"] if c["type"]=="creature"]
    reaps=sum(bool(re.match(me+r" uses (.+?) to reap with \1$",a)) for a in p["acts"])
    H[p["game"]].append((len(ids),reaps))
for f in sorted(glob.glob(os.path.expanduser("~/Downloads/keyteki-companion/20261226_1[56]*.toon")))[-2:]:
    d=game(f); msgs=[m for _,_,m in d["msgs"]]; who={p["name"]:p["deckName"] for p in d["players"]}
    box=next(n for n in who if who[n].startswith("Boxmon")); g=os.path.basename(f)[9:15]
    last=next((m for m in reversed(msgs) if re.match(r"\S+: \d+ amber",m)),"")
    fights=sum(bool(re.match(box+r" uses (.+?) to make \1 fight ",m)) for m in msgs)
    print(g,"winner:",who.get(d.get("winner"),d.get("winner")),"| Boxmon pilot",box,"| reaps",sum(r for _,r in H[g]),"fights",fights,"| turns",len(H[g]))
    print("   ",last)
    print("    creatures at turn start / reaps:",H[g])
allh=[t for v in H.values() for t in v]
G=pickle.load(open(S+"/games.pkl","rb")); sim=[]
for g in G:
    w="0" if g["me"]=="A" else "1"; box="B" if g["me"]=="A" else "A"; bi="1" if box=="B" else "0"
    cnt=0; cur=None; reaps=0
    for m in g["log"]:
        t=re.match(r"--- Turn \d+ / Round \d+ - Player (\w)",m)
        if t:
            if cur==box: sim.append((start,reaps))
            cur=t.group(1); reaps=0; start=cnt
        elif m.startswith("board: snapshot"): cnt=int(re.search("P"+bi+r"=(\d+)/",m).group(1))
        elif cur==box and m.startswith("Player "+box+" reaps with"): reaps+=1
    if cur==box: sim.append((start,reaps))
for name,t in (("your games",allh),("sim",sim)):
    n,c,z,r,pc=stats(t); print(f"{name}: {n} Boxmon turns | creatures at turn start {c:.2f} | empty board {z:.0%} | reaps/turn {r:.2f} | reaps per creature {pc:.2f}")
