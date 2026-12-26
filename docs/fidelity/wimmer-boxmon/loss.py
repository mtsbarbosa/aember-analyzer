import re,collections,glob,os,sys,pickle,random
sys.path.insert(0,"/tmp/wimmer-boxmon")
from toon import game
def agg(rows,label):
    n=len(rows)
    print(f"{label}: start {sum(r[0] for r in rows)/n:.2f} | played {sum(r[1] for r in rows)/n:.2f} | lost own turn {sum(r[0]+r[1]-r[2] for r in rows)/n:.2f} | end {sum(r[2] for r in rows)/n:.2f} | lost on Wimmer turn {sum(r[2]-r[3] for r in rows if r[3] is not None)/sum(r[3] is not None for r in rows):.2f}")
H=[]; pergame=[]
for f in sorted(glob.glob(os.path.expanduser("~/Downloads/keyteki-companion/20261226_*Wimmer*.toon"))):
    d=game(f); msgs=d["msgs"]; codes=d["codes"]; cards=d["cards"]; who={p["name"]:p["deckName"] for p in d["players"]}
    me=next(n for n in who if who[n].startswith("Boxmon")); other=next(n for n in who if n!=me)
    creature={v.get("n") for v in cards.values() if v.get("t")=="creature"}
    def count(o): return sum(1 for r in o["players"][me].get("bp",[]) if "c" in r and r["c"] in codes[me] and cards[codes[me][r["c"]]]["t"]=="creature")
    def first(actor,t):
        c=[o for o in d["observations"] if o.get("activePlayer")==actor and o["players"][actor].get("ph")=="main" and o["t"]>=t-1500]
        return min(c,key=lambda o:o["t"]) if c else None
    rows=[]
    for k,(t,i,m) in enumerate(msgs):
        if not re.match(me+r" chooses \w+ as their active house",m): continue
        end=next((j for j in range(k+1,len(msgs)) if re.match(r"\S+: \d+ amber",msgs[j][2])),None)
        if end is None: continue
        a=first(me,t); b=first(other,msgs[end][0])
        if a is None or b is None: continue
        played=sum(1 for _,_,x in msgs[k+1:end] if x.startswith(me+" plays ") and x[len(me)+7:].split(" as ")[0] in creature)
        nxt=next((msgs[j][0] for j in range(end,len(msgs)) if re.match(me+r" chooses ",msgs[j][2])),None)
        c=first(me,nxt) if nxt else None
        wipe=any(re.match(me+r" plays (Gateway to Dis|Three Fates)",x) for _,_,x in msgs[k+1:end]); rows.append((count(a),played,count(b),count(c) if c else None,wipe))
    H+=rows; pergame.append(sum(r[0] for r in rows)/len(rows))
G=pickle.load(open("/tmp/wimmer-boxmon/games.pkl","rb")); sim=[]; simgames=[]
for g in G:
    box="B" if g["me"]=="A" else "A"; bi="1" if box=="B" else "0"
    cnt=0; cur=None; rows=[]; pend=None
    for m in g["log"]:
        t=re.match(r"--- Turn \d+ / Round \d+ - Player (\w)",m)
        if t:
            if cur==box: pend=[start,played,cnt,None,wipe]; rows.append(pend)
            elif pend: pend[3]=cnt
            cur=t.group(1); start=cnt; played=0; wipe=False
        elif cur==box and re.match("Player "+box+r" plays (Gateway to Dis|Three Fates)",m): wipe=True
        elif m.startswith("board: snapshot"): cnt=int(re.search("P"+bi+r"=(\d+)/",m).group(1))
        elif cur==box and m.startswith("board: enter ") and m.endswith("P"+bi): played+=1
    sim+=rows
    if rows: simgames.append([r[0] for r in rows])
agg(H,"your games"); agg(sim,"sim      ")
print("your per-game averages:",[round(x,2) for x in pergame])
random.seed(1)
means=[sum(sum(x)/len(x) for x in random.sample(simgames,len(pergame)))/len(pergame) for _ in range(20000)]
obs=sum(pergame)/len(pergame)
print(f"sim sets of {len(pergame)} games with an average this low: {sum(m<=obs for m in means)/len(means):.1%} (yours {obs:.2f})")

for label,rows in (("your games",H),("sim",sim)):
    n=len(rows); lost=lambda r:r[0]+r[1]-r[2]
    w=[r for r in rows if r[4]]; o=[r for r in rows if not r[4]]
    print(f"{label}: wipe turns {len(w)/n:.0%} | own-turn losses per turn from wipe turns {sum(map(lost,w))/n:.2f}, from other turns {sum(map(lost,o))/n:.2f}")
