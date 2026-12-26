import json,re,pickle,collections,glob,os,sys
sys.path.insert(0,"/tmp/wimmer-boxmon")
from toon import game
S="/tmp/wimmer-boxmon"
# Wimmer creatures facing Boxmon at the start of each Boxmon turn
H=[];Hn=collections.defaultdict(list)
for p in json.load(open(S+"/positions.json")):
    n=sum(c["type"]=="creature" for c in p["opp"]["play"]); H.append(n); Hn[p["turn"]].append(n)
G=pickle.load(open(S+"/games.pkl","rb")); sim=[];Sn=collections.defaultdict(list); reaps=turns=0
for g in G:
    w=g["me"]; box="B" if w=="A" else "A"; wi="0" if w=="A" else "1"; cnt=0; cur=None; k=0
    for m in g["log"]:
        t=re.match(r"--- Turn \d+ / Round \d+ - Player (\w)",m)
        if t:
            cur=t.group(1)
            if cur==box: k+=1; sim.append(cnt); Sn[k].append(cnt)
            else: turns+=1
        elif m.startswith("board: snapshot"): cnt=int(re.search("P"+wi+r"=(\d+)/",m).group(1))
        elif cur==w and m.startswith("Player "+w+" reaps with"): reaps+=1
hr=ht=0
for f in sorted(glob.glob(os.path.expanduser("~/Downloads/keyteki-companion/20261226_*Wimmer*.toon"))):
    d=game(f); msgs=[m for _,_,m in d["msgs"]]; who={p["name"]:p["deckName"] for p in d["players"]}
    wn=next(n for n in who if who[n].startswith("Wimmer"))
    ht+=sum(bool(re.match(wn+r" chooses \w+ as their",m)) for m in msgs)
    hr+=sum(bool(re.match(wn+r" uses (.+?) to reap with \1$",m)) for m in msgs)
f=lambda x: sum(x)/len(x)
print(f"Wimmer creatures when Boxmon starts: you {f(H):.2f}, sim {f(sim):.2f}; 6 or more: you {sum(x>=6 for x in H)/len(H):.0%}, sim {sum(x>=6 for x in sim)/len(sim):.0%}")
for t in range(2,9): print(f"  Boxmon turn {t}: you {f(Hn[t]):.1f} ({len(Hn[t])} games), sim {f(Sn[t]):.1f}")
print(f"Wimmer reaps per turn: you {hr/ht:.2f}, sim {reaps/turns:.2f}")
