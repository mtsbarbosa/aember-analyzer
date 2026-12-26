import json,re,collections,sys
S="/tmp/wimmer-boxmon"
P=json.load(open(S+"/positions.json"))
ai={}
for block in re.split(r"^#",open(S+"/ai-turns.txt").read(),flags=re.M)[1:]:
    n,*lines=block.strip().split("\n"); ai[int(n)]=lines
san=lambda x: re.sub(r"[^a-z0-9-]","",x.lower().replace(" ","-"))
tot=collections.Counter(); diffs=[]
for n,p in enumerate(P):
    ids={c["id"] for c in p["me"]["play"] if c["type"]=="creature"}
    if not ids: continue
    h=collections.Counter(); a=collections.Counter()
    for l in p["acts"]:
        m=re.match(r"\S+ uses (.+?) to reap with \1$",l)
        if m and san(m.group(1)) in ids: h["reap",san(m.group(1))]+=1
        m=re.match(r"\S+ uses (.+?) to make \1 fight (.+)$",l)
        if m and san(m.group(1)) in ids: h["fight",san(m.group(1))]+=1
    for l in ai[n]:
        m=re.match(r"Player 1 reaps with (\S+)",l)
        if m and m.group(1) in ids: a["reap",m.group(1)]+=1
        m=re.match(r"Player 1 fights with (\S+) against (\S+)",l)
        if m and m.group(1) in ids: a["fight",m.group(1)]+=1
    hr=sum(v for (k,_),v in h.items() if k=="reap"); ar=sum(v for (k,_),v in a.items() if k=="reap")
    hf=sum(v for (k,_),v in h.items() if k=="fight"); af=sum(v for (k,_),v in a.items() if k=="fight")
    tot["human reap"]+=hr; tot["ai reap"]+=ar; tot["human fight"]+=hf; tot["ai fight"]+=af; tot["positions"]+=1
    if ar>hr: diffs.append((ar-hr,n,p,h,a))
print(dict(tot))
for d,n,p,h,a in sorted(diffs,key=lambda x:(-x[0],x[1])):
    me,opp=p["me"],p["opp"]
    fmt=lambda c: ", ".join(f"{k} {i}" + (f" x{v}" if v>1 else "") for (k,i),v in sorted(c.items())) or "nothing"
    bd=lambda s: ", ".join(c["id"]+(" [stunned]" if c["stun"] else "") for c in s["play"] if c["type"]=="creature") or "-"
    print(f"#{n} game {p['game']} turn {p['turn']} {p['house']} +{d} | amber {me['amber']}({me['keys']}k) vs {opp['amber']}({opp['keys']}k) hand {'known' if me['handKnown'] else 'partial'}")
    print("    board:",bd(me),"| enemy:",bd(opp))
    print("    you:",fmt(h)); print("    AI: ",fmt(a))
