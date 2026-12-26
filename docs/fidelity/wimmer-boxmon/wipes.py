import re,glob,os,sys,pickle,collections
sys.path.insert(0,"/tmp/wimmer-boxmon")
from toon import game
W=r"(Gateway to Dis|Three Fates)"
print("your wipes (own destroyed / Wimmer's destroyed):")
tot=collections.defaultdict(list)
for f in sorted(glob.glob(os.path.expanduser("~/Downloads/keyteki-companion/20261226_*Wimmer*.toon"))):
    d=game(f); msgs=[m for _,_,m in d["msgs"]]; codes=d["codes"]; cards=d["cards"]
    who={p["name"]:p["deckName"] for p in d["players"]}
    me=next(n for n in who if who[n].startswith("Boxmon"))
    mine={cards[c]["n"] for c in codes[me].values() if cards[c]["t"]=="creature"}
    for k,m in enumerate(msgs):
        r=re.match(me+r" plays "+W,m)
        if not r: continue
        own=opp=0
        for x in msgs[k+1:k+40]:
            if re.match(r"\S+ (plays|chooses|uses \S.* to (reap|make))",x) or re.match(r"\S+: \d+ amber",x): break
            z=re.match(r"(.+) is destroyed$",x)
            if z: own+=z.group(1) in mine; opp+=z.group(1) not in mine
        tot[r.group(1)].append((own,opp)); print("   ",os.path.basename(f)[9:15],r.group(1),f"{own} / {opp}")
G=pickle.load(open("/tmp/wimmer-boxmon/games.pkl","rb")); sim=collections.defaultdict(list)
for g in G:
    box="B" if g["me"]=="A" else "A"; bi="1" if box=="B" else "0"; l=g["log"]
    for k,m in enumerate(l):
        r=re.match("Player "+box+" plays "+W,m)
        if not r: continue
        own=opp=0
        for x in l[k+1:k+80]:
            if re.match(r"(Player \w('s tactical AI| plays| reaps| fights| uses| ends)|---)",x): break
            z=re.match(r"board: destroyed \S+ #\S+ P(\d)",x)
            if z: own+=z.group(1)==bi; opp+=z.group(1)!=bi
        sim[r.group(1)].append((own,opp))
for n,t in (("yours",tot),("sim",sim)):
    for c,v in sorted(t.items()):
        print(f"{n:6s}{c:15s} plays {len(v):5d} | own {sum(a for a,b in v)/len(v):.2f} / Wimmer {sum(b for a,b in v)/len(v):.2f} | not ahead on the exchange {sum(b<=a for a,b in v)/len(v):.0%}")
