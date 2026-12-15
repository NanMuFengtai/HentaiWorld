#!/usr/bin/env bash
# 阅读进度防丢：翻页 → 模拟系统杀进程（am force-stop）→ 重开 → 看续读页码。
#
# 用法：
#   bash tools/progress-kill-check.sh -s emulator-5562 --page 7 --kill immediate
#   bash tools/progress-kill-check.sh -s emulator-5562 --page 7 --kill delay --delay-ms 1500
#
# 页码从哪读（为什么不信 uiautomator 的页码节点）：
#   阅读器底部是 RollingNumber 逐位渲染，dump 里是「291」「1」这种碎节点、RTL 下左右还反过来，
#   拼出来会错（实测 dump 说 1、logcat 说 2）。所以：
#     · 进阅读器后：读 logcat `PageLoader: reader tick: 当前 N/M`（每 ~10s 一行）；
#     · 杀进程重开：读详情页按钮 `Read page N`（这就是用户点下去会跳到的那一页）。
#
# 翻页手势：RTL 阅读方向，左→右慢拖 200→900 / 700ms 稳定 +1 页
#   （快甩会一下翻 2 页，实测过；这个参数是校准出来的，不是猜的）
#
# 判据不是「必须绿」，是量窗口：
#   immediate：翻页后立刻杀 → 那一页还在 500ms 防抖里没落盘 → 期望回到翻页前；
#   delay    ：翻完等 delay-ms 再杀 → 已落盘 → 期望停在新的那页。

set -uo pipefail
export MSYS_NO_PATHCONV=1

ADB="${ADB:-/d/dev/android-toolchain/sdk/platform-tools/adb.exe}"
SERIAL="${SERIAL:-emulator-5562}"
PKG="${PKG:-com.nmft.hentaiworld.app}"
ACT="$PKG/com.hippo.ehviewer.ui.MainActivity"
SITE="nhentai"
TARGET_PAGE=7
KILL_MODE="immediate"
DELAY_MS=1500
ROOT=/d/dev/EhViewerPro-smoke
[[ -d "$ROOT" ]] || ROOT=$(cd "$(dirname "$0")/.." && pwd)
EVID="$ROOT/out/progress-kill/$(date +%Y%m%d-%H%M%S)"
PY="${PY:-/c/Users/feng/.dsh/dsh-runtimes/dsh-primary-runtime/dependencies/python/python.exe}"

usage() { sed -n '2,14p' "$0"; exit 0; }
while [[ $# -gt 0 ]]; do
    case "$1" in
        -s|--serial) SERIAL="$2"; shift 2 ;;
        --pkg) PKG="$2"; ACT="$PKG/com.hippo.ehviewer.ui.MainActivity"; shift 2 ;;
        --site) SITE="$2"; shift 2 ;;
        --page) TARGET_PAGE="$2"; shift 2 ;;
        --kill) KILL_MODE="$2"; shift 2 ;;
        --delay-ms) DELAY_MS="$2"; shift 2 ;;
        -h|--help) usage ;;
        *) echo "未知参数：$1"; usage ;;
    esac
done
[[ "$KILL_MODE" == "immediate" || "$KILL_MODE" == "delay" ]] || { echo "--kill 只能是 immediate / delay"; exit 2; }

AD() { "$ADB" -s "$SERIAL" "$@" 2>/dev/null | tr -d '\r'; }
mkdir -p "$EVID"
EVIDW="$(cygpath -w "$EVID" 2>/dev/null || echo "$EVID")"
die() { echo "失败：$1"; "$ADB" -s "$SERIAL" exec-out screencap -p >"$EVID/fail.png" 2>/dev/null; exit 1; }
shot() { "$ADB" -s "$SERIAL" exec-out screencap -p >"$EVID/$1.png" 2>/dev/null; }

dump_ui() {
    AD shell uiautomator dump /sdcard/pk.xml >/dev/null 2>&1
    AD shell cat /sdcard/pk.xml >"$EVID/ui.xml" 2>/dev/null
    [[ -s "$EVID/ui.xml" ]]
}
# 详情页续读页码：Read page 12 / 继续阅读（第 12 页）
resume_page() {
    dump_ui || return 1
    sed -n 's/.*text="Read page \([0-9]*\)".*/\1/p' "$EVID/ui.xml" | head -1
}
last_tick_ts() { AD logcat -d -t 3000 2>/dev/null | grep "reader tick" | tail -1 | sed -n 's/^\([0-9-]* [0-9:.]*\).*/\1/p'; }
last_page() { AD logcat -d -t 3000 2>/dev/null | grep "reader tick" | tail -1 | sed -n 's/.*当前 \([0-9]*\)\/.*/\1/p'; }
wait_new_page() {
    local old="$1" timeout="${2:-26}" i ts p
    for ((i = 0; i < timeout / 2; i++)); do
        sleep 2
        ts=$(last_tick_ts)
        if [[ -n "$ts" && "$ts" != "$old" ]]; then p=$(last_page); [[ -n "$p" ]] && { echo "$p"; return 0; }; fi
    done
    return 1
}
tap_text() {
    local pat="$1"
    dump_ui || return 1
    local xy
    xy=$("$PY" - "$EVIDW/ui.xml" "$pat" <<'PY'
import re, sys
import xml.etree.ElementTree as ET
root = ET.parse(sys.argv[1]).getroot(); pat = sys.argv[2]
exact = fuzzy = None
for n in root.iter('node'):
    t = (n.get('text') or '').strip()
    if not t: continue
    m = re.match(r'\[(-?\d+),(-?\d+)\]\[(-?\d+),(-?\d+)\]', n.get('bounds') or '')
    if not m: continue
    x1, y1, x2, y2 = map(int, m.groups())
    if t == pat and exact is None: exact = ((x1+x2)//2, (y1+y2)//2)
    if pat in t and fuzzy is None: fuzzy = ((x1+x2)//2, (y1+y2)//2)
hit = exact or fuzzy
print(f"{hit[0]} {hit[1]}" if hit else "")
PY
)
    [[ -z "$xy" ]] && return 1
    AD shell input tap $xy >/dev/null 2>&1
    sleep 2.5
}
FLIP() { AD shell input swipe 200 1200 900 1200 700 >/dev/null 2>&1; sleep 0.7; }

# 进到阅读器：可能停在详情页（重开后恢复现场）、也可能停在列表
enter_reader() {
    AD shell am start -n "$ACT" >/dev/null 2>&1
    sleep 6
    local g
    for g in "Guest mode" "游客模式"; do
        if tap_text "$g"; then sleep 4; break; fi
    done
    # 详情页直接续读
    if tap_text "Read page"; then sleep 5; return 0; fi
    for g in "开始阅读" "继续阅读" "Start reading" "Continue reading"; do
        if tap_text "$g"; then sleep 5; return 0; fi
    done
    # 列表：回到顶层再进
    local i
    for i in 1 2 3; do AD shell input keyevent 4 >/dev/null 2>&1; sleep 1; done
    AD shell am start -n "$ACT" >/dev/null 2>&1; sleep 4
    for i in 1 2 3; do AD shell input swipe 540 700 540 1900 200 >/dev/null 2>&1; sleep 0.4; done
    tap_text "$SITE" || true
    sleep 4
    dump_ui || return 1
    local card
    card=$("$PY" - "$EVIDW/ui.xml" <<'PY'
import re, sys
import xml.etree.ElementTree as ET
root = ET.parse(sys.argv[1]).getroot(); c = []
for n in root.iter('node'):
    m = re.match(r'\[(-?\d+),(-?\d+)\]\[(-?\d+),(-?\d+)\]', n.get('bounds') or '')
    if not m or n.get('clickable') != 'true': continue
    x1, y1, x2, y2 = map(int, m.groups())
    if 200 <= (x2-x1) <= 400 and (y2-y1) >= 300 and y1 >= 400:
        c.append((y1, (x1+x2)//2, (y1+y2)//2))
c.sort()
print(f"{c[0][1]} {c[0][2]}" if c else "")
PY
)
    [[ -z "$card" ]] && return 1
    AD shell input tap $card >/dev/null 2>&1
    sleep 6
    for g in "Read page" "开始阅读" "继续阅读" "Start reading" "Continue reading"; do
        if tap_text "$g"; then sleep 5; return 0; fi
    done
    return 1
}

echo "=== 阅读进度防丢检查"
echo "机位=$SERIAL 包=$PKG 源=$SITE 目标页=$TARGET_PAGE 杀法=$KILL_MODE"
echo "证据：$EVID"
AD shell input keyevent KEYCODE_WAKEUP >/dev/null 2>&1
AD shell wm dismiss-keyguard >/dev/null 2>&1
AD shell svc power stayon true >/dev/null 2>&1
AD shell settings put system screen_off_timeout 1800000 >/dev/null 2>&1
AD shell cmd statusbar collapse >/dev/null 2>&1

AD shell am force-stop "$PKG" >/dev/null 2>&1
sleep 1
enter_reader || die "进阅读器（卡片/续读按钮都点不到）"
TS=$(last_tick_ts); P0=$(last_page)
[[ -z "$P0" ]] && { P0=$(wait_new_page "$TS" 30) || P0=""; }
[[ -z "$P0" ]] && die "阅读器里等不到 reader tick，读不到页码"
echo "进入时页码：$P0"

# 翻到目标页
N=$((TARGET_PAGE - P0))
(( N < 0 )) && N=0
echo "需要翻 $N 次（一次 +1 页）"
i=0
while (( i < N )); do FLIP; i=$((i+1)); done
TS=$(last_tick_ts); CUR=$(wait_new_page "$TS" 30) || CUR=""
[[ -z "$CUR" ]] && CUR=$((P0 + N))
echo "翻完后页码：$CUR"
shot "before-kill"

# ---------- 杀进程 ----------
# 顺序很关键：先用 tick 确认当前页 CUR（可能要等 10s），再翻最后一页，然后按受控延迟杀。
# 不要把翻页塞进 kill 的那条 shell 里——那样没法确认那一页到底翻没翻过去
# （60ms 快甩实测时灵时不灵，会得出假结论）。
FLIP
if [[ "$KILL_MODE" == "immediate" ]]; then
    T0=$(date +%s%3N)
    AD shell "am force-stop $PKG" >/dev/null 2>&1
    T1=$(date +%s%3N)
    echo "翻页后立刻 force-stop（宿主侧只隔一条 adb 往返，约 $((T1-T0))ms，仍在 500ms 窗口内）"
    EXPECT=$CUR
else
    D="$((DELAY_MS / 1000)).$(printf '%03d' $((DELAY_MS % 1000)))"
    AD shell "sleep $D; am force-stop $PKG" >/dev/null 2>&1
    echo "翻页后等 ${DELAY_MS}ms 再 force-stop"
    EXPECT=$((CUR + 1))
fi
sleep 2
JSON=$(AD root >/dev/null 2>&1; sleep 1; AD shell cat "/data/data/$PKG/files/progress.json" 2>/dev/null)
if [[ -n "$JSON" ]]; then echo "$JSON" >"$EVID/progress.json"; echo "progress.json：$JSON"; else echo "progress.json：不存在（这个源没写统一进度表）"; fi

# ---------- 重开看续读 ----------
# 先看详情页按钮（快、且是用户真正点下去会跳到的页）；再看阅读器 tick 复核。
AD shell am start -n "$ACT" >/dev/null 2>&1
sleep 6
DETAIL=$(resume_page)
[[ -n "$DETAIL" ]] && echo "详情页续读按钮：Read page $DETAIL"
enter_reader || die "杀进程后重开进阅读器失败"
TS=$(last_tick_ts); AFTER=$(last_page)
[[ -z "$AFTER" ]] && { AFTER=$(wait_new_page "$TS" 30) || AFTER=""; }
shot "after-kill"

echo
echo "=== 结果"
echo "杀前=${CUR:-?} 期望=$EXPECT 重开续读=${AFTER:-读不到} 杀法=$KILL_MODE"
if [[ -z "$AFTER" ]]; then echo "❌ 判据不成立：重开后详情页读不到「Read page N」"; exit 1; fi
if (( AFTER == EXPECT )); then echo "✅ 与期望一致"; exit 0; fi
echo "⚠️ 差 $((AFTER - EXPECT)) 页（负=丢页）"
exit 1
