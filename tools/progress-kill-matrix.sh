#!/usr/bin/env bash
# 阅读进度「强退丢页」验收矩阵 v2（v1.0.156 起用）
#
#   A 组：翻页后立即 am force-stop（打落盘窗口）
#   B 组：翻页后等 --delay-ms（默认 1500）再 kill（对照）
#
# 判据（码匠 12-13 定）：
#   · 页码只认「详情页续读按钮」和 files/progress.json，**不用 reader tick**
#     （tick 是预取锚点，不是用户停留页）
#   · 固定同一本同一章节：按书名前缀定位；书 id 用详情页 #id 对账
#
# 翻页方式（--flip）：
#   tap-left   点左边缘（RTL 源的下一页）        —— 默认
#   tap-right  点右边缘（LTR 源的下一页）
#   webtoon    连续下拉跨过整张图（禁漫：单页 720x3008，1080 宽下约 4500px 高）
#
# 用法：
#   bash tools/progress-kill-matrix.sh -s emulator-5562 --site hitomi  --group A --runs 5
#   bash tools/progress-kill-matrix.sh -s emulator-5562 --site 禁漫    --group A --runs 5 --flip webtoon

set -uo pipefail
export MSYS_NO_PATHCONV=1
export PYTHONIOENCODING=utf-8

ADB="${ADB:-/d/dev/android-toolchain/sdk/platform-tools/adb.exe}"
SERIAL="${SERIAL:-emulator-5562}"
PKG="${PKG:-com.nmft.hentaiworld.app}"
ACT="$PKG/com.hippo.ehviewer.ui.MainActivity"
SITE="hitomi"
GROUP="A"
RUNS=5
DELAY_MS=1500
FLIP_MODE="tap-left"
KILL_TRIGGER="fixed"   # fixed = 按 A/B 组固定时序；firstframe = 等首帧日志后立刻杀
ROOT=/d/dev/EhViewerPro-smoke
[[ -d "$ROOT" ]] || ROOT=$(cd "$(dirname "$0")/.." && pwd)
PY="${PY:-/c/Users/feng/.dsh/dsh-runtimes/dsh-primary-runtime/dependencies/python/python.exe}"

usage() { sed -n '2,22p' "$0"; exit 0; }
while [[ $# -gt 0 ]]; do
    case "$1" in
        -s|--serial) SERIAL="$2"; shift 2 ;;
        --pkg) PKG="$2"; ACT="$PKG/com.hippo.ehviewer.ui.MainActivity"; shift 2 ;;
        --site) SITE="$2"; shift 2 ;;
        --group) GROUP="$2"; shift 2 ;;
        --runs) RUNS="$2"; shift 2 ;;
        --delay-ms) DELAY_MS="$2"; shift 2 ;;
        --flip) FLIP_MODE="$2"; shift 2 ;;
        --kill) KILL_TRIGGER="$2"; shift 2 ;;
        -h|--help) usage ;;
        *) echo "未知参数：$1"; usage ;;
    esac
done
[[ "$GROUP" == "A" || "$GROUP" == "B" ]] || { echo "--group 只能是 A / B"; exit 2; }

AD() { "$ADB" -s "$SERIAL" "$@" 2>/dev/null | tr -d '\r'; }
EVID="$ROOT/out/progress-matrix/$(date +%Y%m%d-%H%M%S)-${SITE}-${GROUP}-${FLIP_MODE}"
mkdir -p "$EVID"
EVIDW="$(cygpath -w "$EVID" 2>/dev/null || echo "$EVID")"
TSV="$EVID/matrix.tsv"
printf 'run\tstart_page\texpect\tdisk_page\tdetail_page\tverdict\n' >"$TSV"

dump_ui() {
    AD shell uiautomator dump /sdcard/pm.xml >/dev/null 2>&1
    AD shell cat /sdcard/pm.xml >"$EVID/ui.xml" 2>/dev/null
    [[ -s "$EVID/ui.xml" ]]
}
shot() { "$ADB" -s "$SERIAL" exec-out screencap -p >"$EVID/$1.png" 2>/dev/null; }

tap_text() {
    local pat="$1" idx="${2:-0}" attempt xy
    # dump 偶发失败（界面正在重绘）会让点击落空，实测会误报「点不到」——重试三次
    for attempt in 1 2 3; do
        dump_ui || { sleep 0.8; continue; }
        xy=$("$PY" - "$EVIDW/ui.xml" "$pat" "$idx" <<'PY'
import re, sys
import xml.etree.ElementTree as ET
root = ET.parse(sys.argv[1]).getroot(); pat = sys.argv[2]; idx = int(sys.argv[3])
hits = []
for n in root.iter('node'):
    t = (n.get('text') or '').strip()
    if not t or pat not in t: continue
    m = re.match(r'\[(-?\d+),(-?\d+)\]\[(-?\d+),(-?\d+)\]', n.get('bounds') or '')
    if not m: continue
    x1, y1, x2, y2 = map(int, m.groups())
    hits.append((y1, (x1+x2)//2, (y1+y2)//2))
hits.sort()
if len(hits) > idx: print(f"{hits[idx][1]} {hits[idx][2]}")
PY
)
        if [[ -n "$xy" ]]; then
            echo "    [tap] $pat -> $xy"
            AD shell input tap $xy >/dev/null 2>&1
            sleep 2.5
            return 0
        fi
        sleep 0.8
    done
    return 1
}

wait_for_text() {
    local pat="$1" timeout="${2:-20}" i
    for ((i = 0; i < timeout / 2; i++)); do
        if dump_ui && grep -qF "text=\"$pat\"" "$EVID/ui.xml"; then return 0; fi
        sleep 2
    done
    return 1
}

first_card_info() {
    dump_ui || return 1
    "$PY" - "$EVIDW/ui.xml" <<'PY'
import re, sys
import xml.etree.ElementTree as ET
root = ET.parse(sys.argv[1]).getroot()
cards, texts = [], []
for n in root.iter('node'):
    m = re.match(r'\[(-?\d+),(-?\d+)\]\[(-?\d+),(-?\d+)\]', n.get('bounds') or '')
    if not m: continue
    x1, y1, x2, y2 = map(int, m.groups())
    w, h = x2 - x1, y2 - y1
    if n.get('clickable') == 'true' and 180 <= w <= 1080 and 100 <= h <= 900 and y1 >= 400:
        cards.append((y1, x1, x2, y2))
    t = (n.get('text') or '').strip()
    if t and len(t) >= 4: texts.append((x1, y1, x2, y2, t))
cards.sort()
if not cards:
    print("NONE"); raise SystemExit
y1, x1, x2, y2 = cards[0]
title, best = "", -1
for tx1, ty1, tx2, ty2, t in texts:
    if tx1 >= x1 - 20 and ty1 >= y1 and ty2 <= y2 + 260 and len(t) > best:
        best, title = len(t), t
print(f"{(x1+x2)//2} {(y1+y2)//2}\t{title}")
PY
}

find_title_xy() {
    dump_ui || return 1
    "$PY" - "$EVIDW/ui.xml" "$1" <<'PY'
import re, sys
import xml.etree.ElementTree as ET
root = ET.parse(sys.argv[1]).getroot(); want = sys.argv[2]
if not want: raise SystemExit
pref = want[:10]
for n in root.iter('node'):
    t = (n.get('text') or '').strip()
    if not t: continue
    if t != want and want not in t and not (len(pref) >= 8 and t.startswith(pref)): continue
    m = re.match(r'\[(-?\d+),(-?\d+)\]\[(-?\d+),(-?\d+)\]', n.get('bounds') or '')
    if not m: continue
    x1, y1, x2, y2 = map(int, m.groups())
    print(f"{(x1+x2)//2} {(y1+y2)//2}")
    break
PY
}

# 详情页续读页：Read page N / 续读 N / Resume N
detail_resume() {
    dump_ui || return 1
    local v
    v=$(sed -n 's/.*text="Read page \([0-9]*\)".*/\1/p' "$EVID/ui.xml" | head -1)
    [[ -n "$v" ]] && { echo "$v"; return; }
    v=$(sed -n 's/.*text="续读 \([0-9]*\)".*/\1/p' "$EVID/ui.xml" | head -1)
    [[ -n "$v" ]] && { echo "$v"; return; }
    sed -n 's/.*text="Resume \([0-9]*\)\b.*/\1/p' "$EVID/ui.xml" | head -1
}

disk_book_page() {
    [[ -z "${BOOK_ID:-}" ]] && return
    local json
    json=$(AD shell cat "/data/data/$PKG/files/progress.json" 2>/dev/null)
    [[ -z "$json" ]] && { echo ""; return; }
    echo "$json" >"$EVID/progress.json"
    "$PY" - "$EVIDW/progress.json" "${SITE_KEY}:${BOOK_ID}" <<'PY'
import json, sys
try:
    data = json.load(open(sys.argv[1], encoding="utf-8"))
except Exception:
    print(""); raise SystemExit
e = (data.get("entries") or {}).get(sys.argv[2])
print(e.get("page") if e else "")
PY
}

FLIP() {
    case "$FLIP_MODE" in
        tap-left) AD shell input tap 200 1200 >/dev/null 2>&1 ;;
        tap-right) AD shell input tap 1020 1200 >/dev/null 2>&1 ;;
        swipe) AD shell input swipe 200 1200 900 1200 300 >/dev/null 2>&1 ;;
        webtoon)
            local i
            for i in 1 2 3 4 5 6; do
                AD shell input swipe 540 1900 540 1000 120 >/dev/null 2>&1
                sleep 0.15
            done
            ;;
        *) AD shell input tap 200 1200 >/dev/null 2>&1 ;;
    esac
}
FLIP_IN_SHELL() {
    # 在设备端一条 shell 里执行，翻页与 kill 之间不留 adb 往返
    local tail="$1"
    case "$FLIP_MODE" in
        tap-left) AD shell "input tap 200 1200; $tail" >/dev/null 2>&1 ;;
        tap-right) AD shell "input tap 1020 1200; $tail" >/dev/null 2>&1 ;;
        swipe) AD shell "input swipe 200 1200 900 1200 300; $tail" >/dev/null 2>&1 ;;
        webtoon)
            AD shell "input swipe 540 1900 540 1000 120; input swipe 540 1900 540 1000 120; input swipe 540 1900 540 1000 120; input swipe 540 1900 540 1000 120; input swipe 540 1900 540 1000 120; input swipe 540 1900 540 1000 120; $tail" >/dev/null 2>&1 ;;
        *) AD shell "input tap 200 1200; $tail" >/dev/null 2>&1 ;;
    esac
}

to_list() {
    AD shell am force-stop "$PKG" >/dev/null 2>&1; sleep 1
    AD shell am start -n "$ACT" >/dev/null 2>&1
    # 冷启动慢：轮询到「登录页」或「源标签出现」为止，别到点就摸黑点
    local i hit=0
    for ((i = 0; i < 15; i++)); do
        sleep 2
        dump_ui || continue
        if grep -qF 'text="Guest mode"' "$EVID/ui.xml" || grep -qF 'text="游客模式"' "$EVID/ui.xml"; then
            tap_text "Guest mode" >/dev/null 2>&1 || tap_text "游客模式" >/dev/null 2>&1 || true
            sleep 6
            hit=1
            continue
        fi
        if grep -qF "text=\"$SITE\"" "$EVID/ui.xml"; then hit=1; break; fi
    done
    local j
    for j in 1 2 3; do AD shell input swipe 540 700 540 1900 200 >/dev/null 2>&1; sleep 0.4; done
    (( hit == 1 ))
}
open_by_title() {
    local title="$1" i xy
    to_list
    wait_for_text "$SITE" 20 || true
    tap_text "$SITE" >/dev/null 2>&1
    sleep 4
    for i in 1 2 3 4 5; do
        xy=$(find_title_xy "$title")
        if [[ -n "$xy" ]]; then AD shell input tap $xy >/dev/null 2>&1; sleep 7; return 0; fi
        AD shell input swipe 540 1700 540 800 250 >/dev/null 2>&1; sleep 1.2
    done
    local info card
    info=$(first_card_info); card=$(echo "$info" | cut -f1)
    if [[ -n "$card" && "$card" != "NONE" ]]; then
        AD shell input tap $card >/dev/null 2>&1; sleep 7; return 0
    fi
    return 1
}
enter_reader() {
    # 详情页要联网加载，按钮可能 10 秒后才出来：先轮询等它出现，再点
    local i g
    for ((i = 0; i < 12; i++)); do
        for g in "Resume" "续读" "阅读" "Read page" "开始阅读" "继续阅读" "Start reading"; do
            if tap_text "$g" >/dev/null 2>&1; then
                echo "    [enter] $g"
                sleep 6
                return 0
            fi
        done
        sleep 2
    done
    echo "    [enter] 等 24s 也没等到阅读按钮"
    return 1
}

echo "=== 进度强退矩阵 v2：$SITE / $GROUP 组 / $RUNS 次 / 翻页=$FLIP_MODE / 机位 $SERIAL"
echo "包：$PKG 版本=$(AD shell dumpsys package "$PKG" | grep -m1 versionName= | sed 's/.*versionName=//')"
[[ -n "${APK_SHA:-}" ]] && echo "APK_SHA256=$APK_SHA"
echo "证据：$EVID"

AD root >/dev/null 2>&1; sleep 1
AD shell input keyevent KEYCODE_WAKEUP >/dev/null 2>&1
AD shell wm dismiss-keyguard >/dev/null 2>&1
AD shell svc power stayon true >/dev/null 2>&1
AD shell settings put system screen_off_timeout 1800000 >/dev/null 2>&1
AD shell cmd statusbar collapse >/dev/null 2>&1

case "$SITE" in
    E-Hentai|E站|eh) SITE_KEY=eh ;;
    hitomi) SITE_KEY=hitomi ;;
    绅士漫画|htmanga|wnacg) SITE_KEY=htmanga ;;
    nhentai) SITE_KEY=nhentai ;;
    哔咔|picacg) SITE_KEY=picacg ;;
    禁漫|jm) SITE_KEY=jm ;;
    *) SITE_KEY="$SITE" ;;
esac

# ---- 起手 ----
to_list
wait_for_text "$SITE" 25 || { echo "等不到源标签：$SITE"; exit 1; }
tap_text "$SITE" || { echo "点不到源标签：$SITE"; exit 1; }
sleep 6
INFO=""; CARD=""
for _try in 1 2 3 4 5 6 7 8; do
    INFO=$(first_card_info)
    CARD=$(echo "$INFO" | cut -f1)
    [[ -n "$CARD" && "$CARD" != "NONE" ]] && break
    sleep 3
done
TITLE=$(echo "$INFO" | cut -f2)
[[ "$CARD" == "NONE" || -z "$CARD" ]] && { echo "列表没有卡片（源没数据/没联网/还在加载）"; shot "setup-list-empty"; exit 1; }
echo "固定书目：${TITLE:-（标题未取到）}"
echo "$TITLE" >"$EVID/book.txt"
AD shell input tap $CARD >/dev/null 2>&1
sleep 8
BOOK_ID=$(dump_ui >/dev/null 2>&1; sed -n 's/.*text="#\([0-9]\{3,\}\)".*/\1/p' "$EVID/ui.xml" | head -1)
echo "书 id：${BOOK_ID:-未取到}"
START=$(detail_resume)
echo "起手续读：${START:-none}"
shot "setup-detail"
[[ -z "$START" ]] && START=1
enter_reader || { echo "详情页点不进阅读器"; exit 1; }

for ((r = 1; r <= RUNS; r++)); do
    EXPECT=$((START + 1))
    if [[ "$KILL_TRIGGER" == "firstframe" ]]; then
        # 首帧组：等 READER-FIRST-FRAME 真的打出来（页面确定已经画出来）再杀
        BEFORE=$(AD logcat -d -t 500 2>/dev/null | grep -c "READER-FIRST-FRAME")
        FLIP
        KILLED=0
        for _w in $(seq 1 40); do
            NOW=$(AD logcat -d -t 500 2>/dev/null | grep -c "READER-FIRST-FRAME")
            if [ "$NOW" -gt "$BEFORE" ]; then
                AD shell "am force-stop $PKG" >/dev/null 2>&1
                echo "    首帧出现后已 kill（第 $_w 次轮询，约 $((_w * 100))ms 内）"
                KILLED=1
                break
            fi
            sleep 0.1
        done
        [ "$KILLED" = "0" ] && { echo "    !! 3s 内没等到首帧日志"; AD shell "am force-stop $PKG" >/dev/null 2>&1; }
    elif [[ "$GROUP" == "A" ]]; then
        FLIP_IN_SHELL "am force-stop $PKG"
    else
        D="$((DELAY_MS / 1000)).$(printf '%03d' $((DELAY_MS % 1000)))"
        FLIP_IN_SHELL "sleep $D; am force-stop $PKG"
    fi
    sleep 2
    DISK=$(disk_book_page)

    if open_by_title "$TITLE"; then
        RESUME=$(detail_resume)
    else
        RESUME=""
    fi
    shot "run$r-after-kill"
    [[ -z "${RESUME:-}" ]] && RESUME="none"

    VERDICT="?"
    if [[ "$RESUME" != "none" ]]; then
        if (( RESUME >= EXPECT )); then VERDICT="kept"; else VERDICT="LOST($((EXPECT - RESUME)))"; fi
        START=$RESUME
    fi
    printf '%s\t%s\t%s\t%s\t%s\t%s\n' "$r" "$((EXPECT - 1))" "$EXPECT" "${DISK:-none}" "${RESUME}" "$VERDICT" >>"$TSV"
    echo "run$r: 起 $((EXPECT - 1)) 期望 $EXPECT | 磁盘 ${DISK:-none} 续读 ${RESUME} → $VERDICT"
    enter_reader || { echo "run$r 后进不回阅读器，停止"; break; }
done

echo
echo "=== 汇总（$SITE / $GROUP 组 / ${RUNS} 次 / 翻页=$FLIP_MODE）"
echo "书：$TITLE   id: ${BOOK_ID:-?}"
awk -F'\t' 'BEGIN{printf "%-4s %-6s %-6s %-8s %-8s %s\n","run","起","期望","磁盘","续读","判定"} {if(NR>1)printf "%-4s %-6s %-6s %-8s %-8s %s\n",$1,$2,$3,$4,$5,$6}' "$TSV"
echo "TSV：$TSV"
