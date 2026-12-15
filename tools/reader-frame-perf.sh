#!/usr/bin/env bash
# 从列表导航进阅读器，然后 10 次来回翻页，统计 READER-FIRST-FRAME 的 ms
set -u
ADB=/d/dev/android-toolchain/sdk/platform-tools/adb.exe
DEV=emulator-5562
PKG=com.nmft.hentaiworld.app
W=/d/dev/EhViewerPro-smoke
export MSYS_NO_PATHCONV=1
export PYTHONIOENCODING=utf-8
A() { "$ADB" -s "$DEV" "$@" 2>/dev/null | tr -d '\r'; }
PY=/c/Users/feng/.dsh/dsh-runtimes/dsh-primary-runtime/dependencies/python/python.exe
OUT=$W/out/perf/reader-$(date +%H%M%S); mkdir -p "$OUT"
dump() { A shell uiautomator dump /sdcard/p.xml >/dev/null 2>&1; A shell cat /sdcard/p.xml > "$OUT/ui.xml"; }

find_xy() {  # $1 = pattern
  dump
  "$PY" - "$(cygpath -w "$OUT/ui.xml")" "$1" <<'PY'
import re, sys
import xml.etree.ElementTree as ET
root = ET.parse(sys.argv[1]).getroot(); pat = sys.argv[2]
for n in root.iter('node'):
    t = (n.get('text') or '').strip()
    if not t or pat not in t: continue
    m = re.match(r'\[(-?\d+),(-?\d+)\]\[(-?\d+),(-?\d+)\]', n.get('bounds') or '')
    if not m: continue
    x1,y1,x2,y2 = map(int, m.groups())
    print(f"{(x1+x2)//2} {(y1+y2)//2}"); raise SystemExit
PY
}
find_card() {
  dump
  "$PY" - "$(cygpath -w "$OUT/ui.xml")" <<'PY'
import re, sys
import xml.etree.ElementTree as ET
root = ET.parse(sys.argv[1]).getroot(); c=[]
for n in root.iter('node'):
    m = re.match(r'\[(-?\d+),(-?\d+)\]\[(-?\d+),(-?\d+)\]', n.get('bounds') or '')
    if not m or n.get('clickable') != 'true': continue
    x1,y1,x2,y2 = map(int,m.groups())
    if 200 <= (x2-x1) <= 430 and (y2-y1) >= 280 and y1 >= 400:
        c.append((y1,(x1+x2)//2,(y1+y2)//2))
c.sort()
print(f"{c[0][1]} {c[0][2]}" if c else "")
PY
}

XY=$(find_xy "Resume")
[ -z "$XY" ] && XY=$(find_xy "Start reading")
if [ -z "$XY" ]; then
  CARD=$(find_card)
  [ -z "$CARD" ] && { echo "列表也没卡片"; exit 1; }
  echo "点卡片 $CARD"; A shell input tap $CARD >/dev/null; sleep 9
  XY=$(find_xy "Resume"); [ -z "$XY" ] && XY=$(find_xy "Start reading")
fi
[ -z "$XY" ] && { echo "详情页没阅读按钮"; exit 1; }
echo "进阅读器：$XY"; A shell input tap $XY >/dev/null; sleep 10

echo "=== 清 logcat，连翻 10 次（左右交替）"
A logcat -c >/dev/null 2>&1
for i in $(seq 1 10); do
  if [ $((i % 2)) -eq 1 ]; then A shell input tap 60 1200 >/dev/null; else A shell input tap 1020 1200 >/dev/null; fi
  sleep 1.1
done
sleep 2
A logcat -d > "$OUT/logcat.txt" 2>/dev/null
echo "--- READER-FIRST-FRAME（最后 12 行）"
grep "READER-FIRST-FRAME" "$OUT/logcat.txt" | tail -12
echo "--- 统计（ms）"
grep -o 'ms=[0-9]*' "$OUT/logcat.txt" | cut -d= -f2 | sort -n | awk '
{a[NR]=$1}
END{
  if (NR==0) { print "没有数据"; exit }
  printf "n=%d min=%d 中位数=%d max=%d\n", NR, a[1], a[int((NR+1)/2)], a[NR]
}'
echo "证据：$OUT"
