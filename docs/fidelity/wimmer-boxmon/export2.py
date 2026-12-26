import sys,glob,os,re,json,collections,random
sys.path.insert(0,"/tmp/wimmer-boxmon")
from toon import game
san=lambda x: re.sub(r"[^a-z0-9-]","",x.lower())
def tokens(row):
    t=dict(row["t"]) if isinstance(row.get("t"),dict) else {}
    for k,v in row.items():
        m=re.match(r"t\{(.+)\}",k)
        if m:
            names=m.group(1).split(",")
            vals=str(v).split(",") if len(names)>1 else [v]
            t.update({n:int(x) for n,x in zip(names,vals)})
    return t
out=[]; rng=random.Random(11)
for path in sorted(glob.glob(os.path.expanduser("~/Downloads/keyteki-companion/20261226_*Wimmer*.toon"))):
    d=game(path); msgs=d["msgs"]; codes=d["codes"]; cards=d["cards"]
    who={p["name"]:p["deckName"] for p in d["players"]}
    me=next(n for n in who if who[n].startswith("Wimmer")); other=next(n for n in who if n!=me)
    full={p["name"]:[san(c["id"]) for c in p["deckCards"] for _ in range(c["count"])] for p in d["players"]}
    n2i={v.get("n"):san(k) for k,v in cards.items()}
    def cid(n,row): x=codes[n].get(row.get("c")); return san(x) if x else None
    if not any("c" in r for o in d["observations"][:40] for r in o["players"][me].get("hand",[])): continue
    num=0; gturn=0; forced=None
    for k,(t,i,m) in enumerate(msgs):
        c=re.match(r"(\S+) chooses (\w+) as their active house",m)
        if not c: continue
        gturn+=1
        end=next((j for j in range(k+1,len(msgs)) if re.match(r"\S+: \d+ amber",msgs[j][2])),len(msgs))
        acts=[x[2] for x in msgs[k+1:end]]
        if c.group(1)!=me:
            f=next((re.search(r"force "+re.escape(me)+r" to choose (\w+)",a) for a in acts if "to choose" in a and a.startswith(other)),None)
            forced=f.group(1) if f else None
            continue
        num+=1
        obs=[o for o in d["observations"] if o.get("activePlayer")==me and o["players"][me].get("ph") in ("house","key") and o["t"]<=t+200 and o["t"]>t-600000]
        obs=[o for o in obs if o["players"][me]["ph"]=="house"] or obs
        if not obs: print("no obs",path[-30:],num); forced=None; continue
        o=max(obs,key=lambda o:o["t"])
        def side(n,mine):
            P=o["players"][n]; st=P["st"]
            play=[]
            for row in P.get("bp",[]):
                x=cid(n,row)
                if not x: continue
                play.append(dict(id=x,exhausted=bool(row.get("x")),stun=bool(row.get("s")),tokens=tokens(row)))
            zone=lambda z:[x for x in (cid(n,r) for r in P.get(z,[]) if isinstance(r,dict)) if x]
            s=dict(amber=st["a"],keys=sum(bool(v) for v in st["k"].values()),chains=st["ch"],play=play,discard=zone("di"),archives=zone("ar"),purged=zone("pu"),hand=zone("hand"),deck=zone("deck"))
            if not mine:
                unseen=list(full[n])
                for x in [p["id"] for p in play]+s["discard"]+s["purged"]+s["archives"]:
                    if x in unseen: unseen.remove(x)
                rng.shuffle(unseen); h=len(P.get("hand",[])); s["hand"]=unseen[:h]; s["deck"]=unseen[h:]
            return s
        after=msgs[end][2] if end<len(msgs) else ""
        ak=re.search(re.escape(me)+r": (\d+) amber \((\d+) key",after); ok=re.search(re.escape(other)+r": (\d+) amber",after)
        def names(verb): return [n2i.get(a[len(me)+len(verb)+2:],san(a[len(me)+len(verb)+2:])) for a in acts if a.startswith(me+" "+verb+" ")]
        S_=side(me,True)
        out.append(dict(game=os.path.basename(path)[9:15],turn=num,first=gturn==1,house=c.group(2),forced=forced,me=S_,opp=side(other,False),
            plays=names("plays"),discards=names("discards"),reaps=sum(bool(re.match(me+r" uses (.+?) to reap with \1$",a)) for a in acts),
            after=dict(amber=int(ak.group(1)),keys=int(ak.group(2)),opp=int(ok.group(1))) if ak and ok else None,acts=acts))
        forced=None
json.dump(out,open("/tmp/wimmer-boxmon/wpos.json","w"))
print(len(out),"turns;",sum(p["after"] is None for p in out),"without end line; forced:",sum(bool(p["forced"]) for p in out))
p=out[5]; print(p["game"],p["turn"],p["house"],p["me"]["hand"],p["plays"],p["after"])
print([ (x["id"],x["tokens"]) for x in p["me"]["play"]], p["me"]["archives"], len(p["me"]["deck"]), len(p["opp"]["hand"]))
