import json,collections,re,sys
S="/tmp/wimmer-boxmon"
P=json.load(open(S+"/wpos.json")); A=json.load(open(S+"/wai.json"))
ok=[(p,a) for p,a in zip(P,A) if p["after"] is not None]
print("turns compared",len(ok),"of",len(P))
same=sum(a["free"]["house"]==p["house"] for p,a in ok)
print(f"same house chosen: {same}/{len(ok)}")
print("user->ai house:",collections.Counter((p["house"],a["free"]["house"]) for p,a in ok if a["free"]["house"]!=p["house"]))
def tot(label,f):
    plays=collections.Counter(); r=am=forg=opp=nd=np=0
    for p,a in ok:
        v=f(p,a); r+=v["reaps"]; am+=v["amber"]; forg+=v["forged"]; opp+=v["opp"]; np+=len(v["plays"]); nd+=len(v["discards"]); plays.update(v["plays"])
    n=len(ok); print(f"{label:16s} plays {np/n:.2f} discards {nd/n:.2f} reaps {r/n:.2f} | own amber at end {am/n:.2f} keys forged by card {forg} | Boxmon amber {opp/n:.2f}")
    return plays
h=tot("you",lambda p,a:dict(reaps=p["reaps"],amber=p["after"]["amber"],forged=p["after"]["keys"]-p["me"]["keys"],opp=p["after"]["opp"],plays=p["plays"],discards=p["discards"]))
f=tot("AI, own house",lambda p,a:a["free"])
s=tot("AI, your house",lambda p,a:a["same"])
for c in ("standardized-testing","martian-generosity","key-abduction","key-charge","soldiers-to-flowers","phase-shift","duskwitch","flaxia","glimmer"):
    print(f"  {c:22s} you {h[c]:2d}  AI free {f[c]:2d}  AI same house {s[c]:2d}")
print()
for i,(p,a) in enumerate(ok):
    fr=a["free"]; sm=a["same"]
    mine=p["after"]["amber"]+6*(p["after"]["keys"]-p["me"]["keys"]); ai=fr["amber"]+6*fr["forged"]; ai2=sm["amber"]+6*sm["forged"]
    flag="HOUSE" if fr["house"]!=p["house"] else ""
    print(f"#{i:2d} {p['game']} T{p['turn']} you {p['house'][:4]} {mine:3d}/{p['after']['opp']:<3d} AI {fr['house'][:4]} {ai:3d}/{fr['opp']:<3d} AI-yourhouse {ai2:3d}/{sm['opp']:<3d} {flag}{' forced' if p['forced'] else ''}")
