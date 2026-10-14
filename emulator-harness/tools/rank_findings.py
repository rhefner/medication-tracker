#!/usr/bin/env python3
"""Combine + normalize critic findings, score by severity x scenario-frequency, rank."""
import json, os, re, collections

CR = "/home/hef/pillo-android/emulator-harness/runs/iter1/critics"
RUNS = "/home/hef/pillo-android/emulator-harness/runs/iter1"
SEV = {"blocker":5,"critical":5,"sev5":5,"high":4,"major":4,"sev4":4,"medium":3,"sev3":3,
       "low":2,"minor":2,"sev2":2,"info":1}

def norm_ev(e):
    """Return list of existing absolute evidence paths from a raw evidence value."""
    out=[]
    items = e if isinstance(e,list) else ([e] if isinstance(e,str) else [])
    for x in items:
        if not isinstance(x,str): continue
        cands=[x]
        if not x.startswith('/'):
            cands=[os.path.join(RUNS,x), os.path.join(RUNS,'..',x), os.path.join(CR,x), os.path.join('/home/hef/pillo-android',x)]
        for c in cands:
            if os.path.exists(c): out.append(c); break
    return sorted(set(out))

def scen_key(s): return re.split(r'[,(/]', s or '')[0].strip().lower()

all_f=[]
for name in ["usability","visual-pillo","accessibility","delight"]:
    p=os.path.join(CR,f"{name}.json")
    d=json.load(open(p))
    if name=="accessibility":
        items=d["evidence"]
        recs=[("accessibility",x) for x in items]
    elif name=="usability":
        recs=[("usability",x) for x in d if isinstance(x,dict)]
    else:
        recs=[(name,x) for x in d["findings"] if isinstance(x,dict)]
    for area,x in recs:
        if area=="accessibility":
            all_f.append(dict(area="accessibility",
                severity=SEV.get(str(x.get("severity","")).lower(),4),
                friction=x.get("finding",""),
                evidence=norm_ev(x.get("evidence",[])) or norm_ev(x.get("files",[])),
                fix=x.get("fix_sketch") or x.get("fix",""),
                scenario=x.get("scenario") or "create-med, dose-actions, alarm-ring, first-run",
                extra={k:v for k,v in x.items() if k in ("verification","files")}))
        else:
            sev=x.get("severity")
            sev=SEV.get(str(sev).lower(), sev if isinstance(sev,int) else 3)
            all_f.append(dict(area=x.get("area") or area, severity=sev,
                friction=x.get("friction") or x.get("finding",""),
                evidence=norm_ev(x.get("evidence",[])),
                fix=x.get("fix_sketch") or x.get("fix",""),
                scenario=x.get("scenario",""),
                reference=x.get("reference_frame","")))

print(f"total raw: {len(all_f)}; severity dist {collections.Counter(f['severity'] for f in all_f)}")
print("no-evidence findings:", sum(1 for f in all_f if not f['evidence']))

# frequency: how many distinct findings touch each scenario
freq=collections.Counter()
for f in all_f:
    for s in re.split(r'[,/&]| and ', f['scenario']):
        s=s.strip().lower()
        for k in ("first-run","create-med","dose-actions","alarm-ring","history-filter"):
            if k in s: freq[k]+=1
print("scenario frequency:", dict(freq))

# score = severity * (1 + 0.25*distinct scenarios touched)
def score(f):
    n=len({k for k in ("first-run","create-med","dose-actions","alarm-ring","history-filter") if k in f['scenario'].lower()})
    return f['severity']*(1+0.25*n)
for f in all_f: f['score']=round(score(f),2)
all_f.sort(key=lambda f:(-f['score'],-f['severity']))

with open(os.path.join(CR,"combined-ranked.json"),"w") as fh:
    json.dump(all_f,fh,indent=1)
print("\nTOP 12:")
for i,f in enumerate(all_f[:12],1):
    print(f"{i:2}. s{f['severity']} x{f['score']:4} [{f['area']:<12}] {f['friction'][:95]}")
