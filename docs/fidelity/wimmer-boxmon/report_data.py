import json,re,glob,os,sys,pickle,collections,math
sys.path.insert(0,"/tmp/wimmer-boxmon")
from toon import game
K="/home/mateus/work/keyteki/master-vault-data/packs/"
pack={}
for f in ("CotA","AoA"):
    for c in json.load(open(K+f+".json"))["cards"]: pack.setdefault(c["id"],c)
san=lambda x: re.sub(r"[^a-z0-9-]","",x.lower())
files=sorted(glob.glob(os.path.expanduser("~/Downloads/keyteki-companion/20261226_*Wimmer*.toon")))
decks={}; H={"W":collections.Counter(),"B":collections.Counter()}; per=[]
for f in files:
    d=game(f); msgs=[m for _,_,m in d["msgs"]]; who={p["name"]:p["deckName"] for p in d["players"]}
    W=next(n for n in who if who[n].startswith("Wimmer")); B=next(n for n in who if n!=W)
    for p in d["players"]:
        k="W" if p["name"]==W else "B"; decks[k]=(p["deckName"],p["deckCards"])
    stat={}
    for k,n in (("W",W),("B",B)):
        turns=sum(bool(re.match(n+r" chooses \w+ as their active house",m)) for m in msgs)
        reaps=fights=0; forges=[]; houses=[]
        for m in msgs:
            if re.match(n+r" uses (.+?) to reap with \1$",m): reaps+=1; H[k]["#reaps"]+=1
            if re.match(n+r" uses (.+?) to make \1 fight ",m): fights+=1; H[k]["#fights"]+=1
            x=re.match(n+r" (plays|discards) (.+)$",m)
            if x:
                name=x.group(2).split(" as ")[0]; H[k][(x.group(1),name)]+=1
            if re.match(n+r" forges the ",m): H[k]["#forges"]+=1
            r=re.match(n+r" chooses (\w+) as their active house",m)
            if r: houses.append(r.group(1)[:2]); H[k]["#house "+r.group(1)]+=1
        H[k]["#turns"]+=turns
        stat[k]=dict(turns=turns,reaps=reaps,fights=fights,houses="".join(h[0].upper() if h!="lo" else "L" for h in houses))
    end=next((m for m in reversed(msgs) if re.match(r"\S+: \d+ amber",m)),"")
    keys={W:None,B:None}
    for n in (W,B):
        x=re.search(re.escape(n)+r": \d+ amber \((\d+) key",end); keys[n]=int(x.group(1)) if x else None
    first=next(m for m in msgs if re.match(r"\S+ chooses \w+ as their",m)).split()[0]
    per.append(dict(t=os.path.basename(f)[9:15],first="Wimmer" if first==W else "Boxmon",win=who.get(d.get("winner"),"?")[:6],
        seatW="recorded (hand visible)" if any("c" in r for o in d["observations"][:40] for r in o["players"][W].get("hand",[])) else "other (hand hidden)",
        W=stat["W"],B=stat["B"],kW=keys[W],kB=keys[B]))
n=len(files)
# sim
G=pickle.load(open("/tmp/wimmer-boxmon/games.pkl","rb"))
M={"W":collections.Counter(),"B":collections.Counter()}; names={}
for k,(dn,cl) in decks.items(): names[k]={pack[c["id"]]["name"]:c for c in cl if c["id"] in pack}
slugs={k:{san(c['id']):pack[c['id']]['name'] for c in cl} for k,(dn,cl) in decks.items()}
for g in G:
    w=g["me"]; side={w:"W",("B" if w=="A" else "A"):"B"}
    for m in g["log"]:
        x=re.match(r"Player (\w) (.*)$",m)
        if not x: continue
        k=side[x.group(1)]; rest=x.group(2)
        y=re.match(r"(plays|discards) (.+?)(?: as .*| \(.*)?$",rest)
        d_=re.match(r"discards ([a-z0-9-]+)$",rest)
        if d_ and d_.group(1) in slugs[k]: M[k][("discards",slugs[k][d_.group(1)])]+=1
        elif y and y.group(1)=="plays" and y.group(2) in names[k]: M[k][("plays",y.group(2))]+=1
        elif rest.startswith("reaps with "): M[k]["#reaps"]+=1
        elif rest.startswith("fights with "): M[k]["#fights"]+=1
        elif rest.startswith("forges a key"): M[k]["#forges"]+=1
        else:
            r=re.match(r"chooses (\w+)$",rest)
            if r: M[k]["#house "+r.group(1).lower()]+=1; M[k]["#turns"]+=1
ng=len(G)
slugs={k:{san(c['id']):pack[c['id']]['name'] for c in cl} for k,(dn,cl) in decks.items()}
out=[]
out.append("### Game by game\n\n| Start | First player | Winner | Wimmer seat | Turns W/B | Keys W/B at last summary | Reaps W/B | Fights W/B | Wimmer houses | Boxmon houses |\n|---|---|---|---|---|---|---|---|---|---|")
for p in per:
    t=p["t"]; out.append(f"| {t[:2]}:{t[2:4]}:{t[4:]} | {p['first']} | {p['win']} | {p['seatW']} | {p['W']['turns']}/{p['B']['turns']} | {p['kW']}/{p['kB']} | {p['W']['reaps']}/{p['B']['reaps']} | {p['W']['fights']}/{p['B']['fights']} | {p['W']['houses']} | {p['B']['houses']} |")
for k,label in (("W","Wimmer"),("B","Boxmon")):
    out.append(f"\n### {label}: per game, your {n} games against {ng} sim games\n\n| Measure | You | Sim |\n|---|---|---|")
    for key in ("#turns","#reaps","#fights","#forges"):
        sv=M[k][key]/ng; out.append(f"| {key[1:]} | {H[k][key]/n:.2f} | {sv:.2f} |")
    for h in sorted({x[7:] for x in list(H[k])+list(M[k]) if isinstance(x,str) and x.startswith("#house ")}):
        out.append(f"| turns of {h} | {H[k]['#house '+h]/n:.2f} | {M[k]['#house '+h]/ng:.2f} |")
    out.append(f"\n| Card ({label}) | House | Type | Pips | Copies | Plays you | Plays sim | Discards you | Discards sim |\n|---|---|---|---|---|---|---|---|---|")
    _,cl=decks[k]
    for c in sorted(cl,key=lambda c:(pack[c["id"]]["house"],pack[c["id"]]["name"])):
        p=pack[c["id"]]; nm=p["name"]
        out.append(f"| {nm} | {p['house']} | {p['type']} | {p.get('amber',0)} | {c['count']} | {H[k][('plays',nm)]/n:.2f} | {M[k][('plays',nm)]/ng:.2f} | {H[k][('discards',nm)]/n:.2f} | {M[k][('discards',nm)]/ng:.2f} |")
open("/tmp/wimmer-boxmon/tables.md","w").write("\n".join(out)+"\n")
txt=[]
for k,label in (("W","Wimmer, the Boar of Penville (AoA 435, deck of the owner's S+ tier)"),("B","Boxmon, the Raving Tower Butcher (CotA 341)")):
    txt.append(f"\n### {label}\n")
    _,cl=decks[k]
    for c in sorted(cl,key=lambda c:(pack[c["id"]]["house"],pack[c["id"]]["name"])):
        p=pack[c["id"]]
        stats=f", power {p['power']}" if p.get("power") is not None else ""
        arm=f", armor {p['armor']}" if p.get("armor") else ""
        t=(p.get("text") or "").replace("\r"," ").replace("\n"," ").replace("\u000b"," ")
        txt.append(f"- **{p['name']}** x{c['count']} ({p['house']}, {p['type']}{stats}{arm}, {p.get('amber',0)} pip): {t}")
open("/tmp/wimmer-boxmon/decks.md","w").write("\n".join(txt)+"\n")
print("ok")
