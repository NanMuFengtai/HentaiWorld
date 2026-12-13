#!/usr/bin/env bash
# 1.0.156：翻一页后每 100ms 轮询 progress.json，量落盘延迟
set -u
ADB=/d/dev/android-toolchain/sdk/platform-tools/adb.exe
DEV=emulator-5562
PKG=com.nmft.hentaiworld.app
W=/d/dev/EhViewerPro-smoke
export MSYS_NO_PATHCONV=1
export PYTHONIOENCODING=utf-8
A() { "$ADB" -s "$DEV" "$@" 2>/dev/null | tr -d '\r'; }
PY=/c/Users/feng/.dsh/dsh-runtimes/dsh-primary-runtime/dependencies/python/python.exe
OUT=$W/out/perf/latency-$(date +%H%M%S); mkdir -p "$OUT"

snapshot() {
  A shell cat "/data/data/$PKG/files/progress.json" 2>/dev/null > "$OUT/p.json"
  "$PY" - "$(cygpath -w "$OUT/p.json")" <<'PY'
import json, sys
try:
    d = json.load(open(sys.argv[1], encoding="utf-8"))
except Exception:
    print(""); raise SystemExit
best = max(((k, v) for k, v in (d.get("entries") or {}).items()), key=lambda kv: kv[1].get("updatedAt", 0), default=None)
print(f"{best[0]}={best[1].get('page')}" if best else "")
PY
}

A root >/dev/null 2>&1; sleep 1
BASE=$(snapshot)
echo "翻页前：${BASE:-none}"
A shell input tap 60 1200 >/dev/null
T0=$(date +%s%3N)
for i in $(seq 1 20); do
  S=$(snapshot); T=$(date +%s%3N)
  echo "$((T-T0))ms ${S:-none}" | tee -a "$OUT/poll.txt"
  [ -n "$S" ] && [ "$S" != "$BASE" ] && break
  sleep 0.1
done
echo "证据：$OUT/poll.txt"
