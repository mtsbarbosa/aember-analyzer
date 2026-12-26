import sys,json,collections,math,urllib.parse,urllib.request,glob,os,statistics
from concurrent.futures import ThreadPoolExecutor
sys.path.insert(0,"tools"); from sim_results_io import iter_results
B=glob.glob(".simulations/ae89117c*")[0].split("/")[-1]
r={x["deckUuid"]:x for x in json.load(open(f".simulations/{B}/ratings.json"))}
m=next(iter(iter_results(B)))
if "--keys" in sys.argv: print(json.dumps(m)[:900]); sys.exit()
wins=collections.Counter(); n=collections.Counter()
for m in iter_results(B):
    a,b=m["deckUuidA"],m["deckUuidB"]
    k=tuple(sorted((a,b))); n[k]+=1
    w=a if m["winnerIndex"]==0 else b
    if w==k[0]: wins[k]+=1
def pred(a,b): return r[a]["bradleyTerry"]/(r[a]["bradleyTerry"]+r[b]["bradleyTerry"])
res=[]
for k in n:
    p=pred(*k); o=wins[k]/n[k]
    se=math.sqrt(max(p*(1-p),0.02)/n[k])
    res.append(((o-p)/se,k,p,o))
res.sort(key=lambda t:-abs(t[0]))
def g(p): return json.load(urllib.request.urlopen("http://localhost:8080"+p,timeout=600))
def play(a,b,i):
    x,y=(a,b) if i%2==0 else (b,a)
    q=urllib.parse.urlencode({"seed":700000+i,"aiA":"tactical","aiB":"tactical"})
    return int(g(f"/api/simulate/{x}/{y}?{q}")["winnerIndex"]==(0 if i%2==0 else 1))
N=2000
def rerun(rows,label):
    out=[]
    with ThreadPoolExecutor(12) as ex:
        for z,(a,b),p,o in rows:
            v=sum(ex.map(lambda i:play(a,b,i),range(N)))/N
            if (o<p)!=False and o<p: a,b,p,o,v=b,a,1-p,1-o,1-v
            out.append((v-p,p,o,v,r[a]["deckName"],r[b]["deckName"]))
    out.sort(reverse=True)
    res_=[t[0] for t in out]
    print(f"\n{label}: {len(out)} pairs, mean miss after rerun {100*statistics.mean(map(abs,res_)):.1f} pts, still >10 pts: {sum(abs(x)>0.10 for x in res_)}")
    for d,p,o,v,x,y in out:
        print(f"  {x[:30]:30} over {y[:30]:30} predicted {100*p:3.0f}  30 games {100*o:3.0f}  2000 games {100*v:3.0f}  ({100*d:+.0f})")
rerun(res[:20],"20 largest residuals")
import random
random.seed(1)
keys=random.sample(list(n),60)
errs=[]
with ThreadPoolExecutor(12) as ex:
    for a,b in keys:
        v=sum(ex.map(lambda i:play(a,b,i),range(N)))/N
        errs.append(v-pred(a,b))
sd=statistics.pstdev(errs)
print(f"\n60 random pairs: rating miss sd {100*sd:.1f} pts (binomial noise at 2000 games about 1.1), >10 pts: {sum(abs(e)>0.10 for e in errs)}, >15 pts: {sum(abs(e)>0.15 for e in errs)}")
w=next(u for u in r if r[u]["deckName"].startswith("Wimmer")); bx=next(u for u in r if r[u]["deckName"].startswith("Boxmon"))
v=sum(ThreadPoolExecutor(12).map(lambda i:play(w,bx,i),range(6000)))/6000
print(f"Wimmer over Boxmon: predicted {100*pred(w,bx):.0f}, 6000 games {100*v:.1f}")
