import re,json,glob,os,datetime
def split(s):
    out=[];d=0;cur=""
    for ch in s:
        if ch=="{": d+=1
        if ch=="}": d-=1
        if ch=="," and d==0: out.append(cur); cur=""
        else: cur+=ch
    out.append(cur); return out
def val(s):
    s=s.strip()
    if s.startswith('"'):
        try: return json.loads(s)
        except Exception: return s
    if s=="[]": return []
    if s in("true","false"): return s=="true"
    if s=="null": return None
    return int(s) if re.fullmatch(r"-?\d+",s) else s
def parse(path):
    lines=[l for l in open(path,encoding="utf-8").read().split("\n") if l.strip()]
    ind=lambda l: len(l)-len(l.lstrip(" "))
    def obj(i,level,into):
        while i<len(lines) and ind(lines[i])==level and not lines[i].lstrip().startswith("- "):
            i=entry(i,lines[i].strip(),level,into)
        return i
    def entry(i,text,level,into):
        m=re.match(r'^("(?:[^"\\]|\\.)*"|[^\[\{:]+)(\[\d+\])?(\{.*\})?:(.*)$',text)
        if not m: raise ValueError(f"line {i}: {text}")
        key,n,cols,rest=m.groups(); key=val(key); rest=rest.strip()
        deeper=i+1<len(lines) and ind(lines[i+1])>level
        if cols:
            names=split(cols[1:-1]); rows=[]; i+=1
            while i<len(lines) and ind(lines[i])>level:
                rows.append(dict(zip(names,map(val,split(lines[i].strip()))))); i+=1
            into[key]=rows; return i
        if rest: into[key]=[val(x) for x in split(rest)] if n else val(rest); return i+1
        if not deeper: into[key]=[] if n else {}; return i+1
        sub=ind(lines[i+1])
        if lines[i+1].lstrip().startswith("- "):
            items=[]; i+=1
            while i<len(lines) and ind(lines[i])==sub and lines[i].lstrip().startswith("- "):
                first=lines[i].strip()[2:]
                if re.match(r'^("(?:[^"\\]|\\.)*"|[^\[\{:"]+)(\[\d+\])?(\{.*\})?:',first):
                    item={}; i=entry(i,first,sub+2,item); i=obj(i,sub+2,item); items.append(item)
                else: items.append(val(first)); i+=1
            into[key]=items; return i
        child={}; into[key]=child; return obj(i+1,sub,child)
    root={}; obj(0,0,root); return root
def ms(date): return datetime.datetime.fromisoformat(date.replace("Z","+00:00")).timestamp()*1000
def game(path):
    d=parse(path)
    d["msgs"]=sorted([(ms(e["date"]),i,re.sub(r"\s+"," ",e["message"])) for i,e in enumerate(d["log"]) if isinstance(e.get("message"),str)])
    return d
