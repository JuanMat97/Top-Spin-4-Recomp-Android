import csv, sys, collections, re
rows = list(csv.DictReader(open(sys.argv[1], encoding='utf-8')))
N = int(sys.argv[2]) if len(sys.argv) > 2 else 600
frames = sorted({int(r['frame']) for r in rows if (r.get('frame') or '').isdigit()})
keep = set(frames[-N:])
tot = collections.defaultdict(float); cnt = collections.Counter(); fr = []
for r in rows:
    if r.get('label') is None or not (r.get('frame') or '').isdigit(): continue
    f = int(r['frame'])
    if f not in keep: continue
    if r['item'] == 'frame':
        fr.append(float(r['gpu_ms'] or 0)); continue
    lab = r['item'] + ' ' + r['label']
    tot[lab] += float(r['gpu_ms'] or 0); cnt[lab] += 1
n = len(keep)
fr.sort()
print(f"cuadros {n}  gpu/cuadro media {sum(fr)/len(fr):.2f} ms  p50 {fr[len(fr)//2]:.2f}  p95 {fr[int(len(fr)*.95)]:.2f}  max {fr[-1]:.2f}")
suma = sum(tot.values())/n
print(f"suma de spans por cuadro {suma:.2f} ms")
for lab, t in sorted(tot.items(), key=lambda x: -x[1])[:22]:
    print(f"{t/n:7.3f} ms/cuadro  {100*t/n/suma:5.1f}%  x{cnt[lab]/n:5.1f}/cuadro  {lab}")
