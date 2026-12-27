#!/bin/bash
# Uygulamalar satırı odaktayken çalıştır (~20 sn): hızlı gezinme, kare aralıkları, çökme, bellek.
H=$(cd "$(dirname "$0")" && pwd); D=${SUARE_TV:?SUARE_TV=adres:5555 ver}; T=$(mktemp)
adb -s $D push "$H/gezinme.txt" /data/local/tmp/m.txt >/dev/null 2>&1 </dev/null
adb -s $D shell '
dumpsys window | grep mCurrentFocus | grep -q com.suare.launcher || { echo SUARE ONDE DEGIL; exit; }
logcat -c 2>/dev/null
L=$(dumpsys SurfaceFlinger --list | grep "com.suare.launcher/com.suare.launcher.MainActivity" | tail -1)
dumpsys SurfaceFlinger --latency-clear "$L"
monkey -f /data/local/tmp/m.txt 1 >/dev/null 2>&1 & M=$!
i=0; while [ $i -lt 32 ] && kill -0 $M 2>/dev/null; do sleep 1; dumpsys SurfaceFlinger --latency "$L"; i=$((i+1)); done
echo "cokme: $(logcat -d -b crash | grep -c com.suare.launcher)"
dumpsys meminfo com.suare.launcher | grep TOTAL | head -1; rm -f /data/local/tmp/m.txt' </dev/null > "$T"
python3 - "$T" <<'P'
import sys
t=set()
for l in open(sys.argv[1]):
    p=l.split()
    if len(p)==3 and all(x.isdigit() for x in p):
        if 0<int(p[1])<9e18: t.add(int(p[1]))
    elif len(p)>1: print(l.strip())
t=sorted(t); g=[(i,(a-t[0])/1e9,round((b-a)/16.667e6)) for i,(a,b) in enumerate(zip(t,t[1:]))]
print("aralik",len(g),"tam",sum(n<=1 for *_,n in g))
for i,s,n in g:
    if n>1: print(f"  {s:.2f} sn: {n} kare")  # ~3 sn'de bir 6-8 kare: liste başında hareketsiz an, takılma değil
P
rm -f "$T"
