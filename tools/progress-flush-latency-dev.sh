#!/usr/bin/env bash
# 设备端 20ms 轮询 progress.json，量真实落盘延迟（不在 adb 往返里耗掉精度）
set -u
ADB=/d/dev/android-toolchain/sdk/platform-tools/adb.exe
DEV=emulator-5562
PKG=com.nmft.hentaiworld.app
W=/d/dev/EhViewerPro-smoke
export MSYS_NO_PATHCONV=1
OUT=$W/out/perf/latency-dev-$(date +%H%M%S); mkdir -p "$OUT"

"$ADB" -s "$DEV" root >/dev/null 2>&1; sleep 1
echo "=== 设备端轮询（点左边缘翻页，20ms 一次）"
"$ADB" -s "$DEV" shell "P=/data/data/$PKG/files/progress.json; T0=\$(date +%s%3N); input tap 60 1200; for i in \$(seq 1 60); do T=\$(date +%s%3N); V=\$(cat \$P 2>/dev/null | grep -o '\"page\":[0-9]*' | tr '\n' ' '); echo \"\$((T-T0)) \$V\"; sleep 0.02; done" 2>/dev/null | tr -d '\r' > "$OUT/poll.txt"
cat "$OUT/poll.txt" | head -20
echo "..."
echo "=== 第一次变化的时刻"
awk 'NR==1 {base=$0; next} { if ($0 != base) { print "在 " $1 "ms 时变成：" substr($0, index($0," ")+1); exit } }' "$OUT/poll.txt"
echo "证据：$OUT/poll.txt"
