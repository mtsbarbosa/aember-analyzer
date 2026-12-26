import sys,glob,os,re,json,collections
sys.path.insert(0,"/tmp/wimmer-boxmon")
from toon import *
def slug(n): return re.sub(r"[^a-z0-9-]","",n.lower().replace(" ","-"))
out=[]
for path in sorted(glob.glob(os.path.expanduser("~/Downloads/keyteki-companion/20261226_*Wimmer*.toon"))):
    d=game(path); msgs=d["msgs"]; codes=d["codes"]; cards=d["cards"]
    who={p["name"]:p["deckName"] for p in d["players"]}
    me=next(n for n in who if who[n].startswith("Boxmon")); other=next(n for n in who if n!=me)
    full={p["name"]:[c["id"] for c in p["deckCards"] for _ in range(c["count"])] for p in d["players"]}
    n2i={v.get("n"):k for k,v in cards.items()}
    num=0
    for k,(t,i,m) in enumerate(msgs):
        r=re.match(me+r" chooses (\w+) as their active house",m)
        if not r: continue
        num+=1; house=r.group(1)
        end=next((j for j in range(k+1,len(msgs)) if re.match(r"\S+: \d+ amber",msgs[j][2])),len(msgs))
        acts=[x[2] for x in msgs[k+1:end]]
        obs=[o for o in d["observations"] if o.get("activePlayer")==me and o["players"][me].get("ah")==house and o["players"][me].get("ph")=="main" and t-1500<=o["t"]<t+60000]
        if not obs: continue
        o=min(obs,key=lambda o:abs(o["t"]-t))
        def cid(n,row): return codes[n].get(row["c"]) if "c" in row else None
        def side(n):
            P=o["players"][n]; st=P["st"]
            play=[]
            for row in P.get("bp",[]):
                c=cid(n,row); tok=str(row.get("t") or "")
                g=lambda key: int(x.group(1)) if (x:=re.search(key+r":\s*(\d+)",tok)) else 0
                if "{" in tok or tok: pass
                if c is None: continue
                play.append(dict(id=c,type=cards[c]["t"],stun=bool(row.get("s")) or "stun" in tok,raw=row))
            zone=lambda z:[c for c in (cid(n,x) for x in P.get(z,[]) if isinstance(x,dict)) if c]
            return dict(amber=st["a"],keys=sum(bool(v) for v in st["k"].values()),chains=st["ch"],play=play,discard=zone("di"),archives=zone("ar"),hand=zone("hand"),purged=zone("pu"),deck=full[n])
        A,B=side(me),side(other)
        if not A["hand"]:
            A["hand"]=[n2i[x] for a in acts for x in [re.sub(r"^"+me+r" (plays|discards) ","",a)] if a!=x and x in n2i]
            A["handKnown"]=False
        else: A["handKnown"]=True
        used={}
        for c in A["play"]:
            name=cards[c["id"]]["n"]
            did=[]
            for a in acts:
                if a==f"{me} uses {name} to reap with {name}": did.append("reap")
                elif a.startswith(f"{me} uses {name} to make {name} fight "): did.append("fight "+slug(a.split(" fight ")[1]))
            used.setdefault(c["id"],[]).extend(x for x in did if x not in used.get(c["id"],[]) or True) if c["id"] not in used else None
        out.append(dict(game=os.path.basename(path)[9:15],turn=num,house=house,me=A,opp=B,human=used,acts=acts,after=msgs[end][2] if end<len(msgs) else "",me_name=me,kc=o["players"][me]["st"]["kc"]))
san=lambda x: re.sub(r"[^a-z0-9-]","",x.lower())
for p_ in out:
    for side in ("me","opp"):
        S_=p_[side]
        for z in ("hand","discard","archives","purged","deck"): S_[z]=[san(x) for x in S_[z]]
        for c in S_["play"]: c["id"]=san(c["id"])
json.dump(out,open("/tmp/wimmer-boxmon/positions.json","w"))
print(len(out),"positions; known hand:",sum(p["me"]["handKnown"] for p in out))
toks=collections.Counter(str(c["raw"].get("t")) for p in out for s in ("me","opp") for c in p[s]["play"]); print(toks)
p=out[20]; print(p["game"],p["turn"],p["house"],p["me"]["hand"],p["human"])
