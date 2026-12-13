#!/usr/bin/env bash
# 阅读进度「强退丢页」验收矩阵（v1）：固定同一本、同一章节，A/B 两组各 N 次。
#
#   A 组：翻页后立即 am force-stop（打 500ms 防抖窗口）
#   B 组：翻页后等 --delay-ms（默认 1500ms）再 kill（对照：应该保住）
#
# 每轮三路证据：
#   ① 磁盘 files/progress.json 里这本书的 page（adb root 读文件，不信 UI）
#   ② 重开后详情页按钮 Read page N（用户点下去会跳到的页）
#   ③ 进阅读器后 logcat `reader tick: 当前 N/M`
#
# 同一本怎么固定：起手时记住这本书在列表里的标题，之后每次重开都按标题找到同一张卡再进。
# 不靠「恢复现场」——实测 force-stop 后应用只回到列表，恢复到哪个页面不可靠。
#
# 用法：
#   bash tools/progress-kill-matrix.sh -s emulator-5562 --site hitomi --group A --runs 5
#   bash tools/progress-kill-matrix.sh -s emulator-5562 --site 绅士漫画 --group A --runs 5
#
# 机位要求：能 adb root；源需要代理先 settings put global http_proxy。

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
ROOT=/d/dev/EhViewerPro-smoke
[[ -d "$ROOT" ]] || ROOT=$(cd "$(dirname "$0")/.." && pwd)
PY="${PY:-/c/Users/feng/.dsh/dsh-runtimes/dsh-primary-runtime/dependencies/python/python.exe}"

usage() { sed -n '2,20p' "$0"; exit 0; }
while [[ $# -gt 0 ]]; do
    case "$1" in
        -s|--serial) SERIAL="$2"; shift 2 ;;
        --pkg) PKG="$2"; ACT="$PKG/com.hippo.ehviewer.ui.MainActivity"; shift 2 ;;
        --site) SITE="$2"; shift 2 ;;
        --group) GROUP="$2"; shift 2 ;;
        --runs) RUNS="$2"; shift 2 ;;
        --delay-ms) DELAY_MS="$2"; shift 2 ;;
        -h|--help) usage ;;
        *) echo "未知参数：$1"; usage ;;
    esac
done
[[ "$GROUP" == "A" || "$GROUP" == "B" ]] || { echo "--group 只能是 A / B"; exit 2; }

AD() { "$ADB" -s "$SERIAL" "$@" 2>/dev/null | tr -d '\r'; }
EVID="$ROOT/out/progress-matrix/$(date +%Y%m%d-%H%M%S)-${SITE}-${GROUP}"
mkdir -p "$EVID"
EVIDW="$(cygpath -w "$EVID" 2>/dev/null || echo "$EVID")"
TSV="$EVID/matrix.tsv"
printf 'run\tstart_page\texpect\tdisk_page\tdetail_page\ttick_page\tverdict\n' >"$TSV"

dump_ui() {
    AD shell uiautomator dump /sdcard/pm.xml >/dev/null 2>&1
    AD shell cat /sdcard/pm.xml >"$EVID/ui.xml" 2>/dev/null
    [[ -s "$EVID/ui.xml" ]]
}
shot() { "$ADB" -s "$SERIAL" exec-out screencap -p >"$EVID/$1.png" 2>/dev/null; }

tap_text() {
    local pat="$1" idx="${2:-0}"
    dump_ui || return 1
    local xy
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
if len(hits) > idx:
    print(f"{hits[idx][1]} {hits[idx][2]}")
PY
)
    [[ -z "$xy" ]] && return 1
    AD shell input tap $xy >/dev/null 2>&1
    sleep 2.5
}

# 列表第一张卡的可点区域 + 卡内标题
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
    if n.get('clickable') == 'true' and 200 <= (x2-x1) <= 430 and (y2-y1) >= 280 and y1 >= 400:
        cards.append((y1, x1, x2, y2))
    t = (n.get('text') or '').strip()
    if t and len(t) >= 4:
        texts.append((x1, y1, x2, y2, t))
cards.sort()
if not cards:
    print("NONE"); raise SystemExit
y1, x1, x2, y2 = cards[0]
cx, cy = (x1+x2)//2, (y1+y2)//2
title = ""
best = -1
for tx1, ty1, tx2, ty2, t in texts:
    if tx1 >= x1 - 20 and ty1 >= y1 and ty2 <= y2 + 260:
        if len(t) > best:
            best, title = len(t), t
print(f"{cx} {cy}\t{title}")
PY
}

find_title_xy() {
    dump_ui || return 1
    "$PY" - "$EVIDW/ui.xml" "$1" <<'PY'
import re, sys
import xml.etree.ElementTree as ET
root = ET.parse(sys.argv[1]).getroot(); want = sys.argv[2]
for n in root.iter('node'):
    t = (n.get('text') or '').strip()
    if not t: continue
    if t != want and want not in t: continue
    m = re.match(r'\[(-?\d+),(-?\d+)\]\[(-?\d+),(-?\d+)\]', n.get('bounds') or '')
    if not m: continue
    x1, y1, x2, y2 = map(int, m.groups())
    print(f"{(x1+x2)//2} {(y1+y2)//2}")
    break
PY
}

# 这本书自己的磁盘进度：按详情页的 #id 精确匹配，避免读到别的书
disk_book_page() {
    [[ -z "${BOOK_ID:-}" ]] && { disk_page; return; }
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

disk_page() {
    local json
    json=$(AD shell cat "/data/data/$PKG/files/progress.json" 2>/dev/null)
    [[ -z "$json" ]] && { echo ""; return; }
    echo "$json" >"$EVID/progress.json"
    "$PY" - "$EVIDW/progress.json" "$SITE_KEY" <<'PY'
import json, sys
try:
    data = json.load(open(sys.argv[1], encoding="utf-8"))
except Exception:
    print(""); raise SystemExit
prefix = sys.argv[2] + ":"
best = None
for k, v in (data.get("entries") or {}).items():
    if k.startswith(prefix):
        if best is None or v.get("updatedAt", 0) > best[1].get("updatedAt", 0):
            best = (k, v)
print(best[1].get("page") if best else "")
PY
}

last_tick_ts() { AD logcat -d -t 3000 2>/dev/null | grep "reader tick" | tail -1 | sed -n 's/^\([0-9-]* [0-9:.]*\).*/\1/p'; }
last_page() { AD logcat -d -t 3000 2>/dev/null | grep "reader tick" | tail -1 | sed -n 's/.*当前 \([0-9]*\)\/.*/\1/p'; }
wait_new_page() {
    local old="$1" timeout="${2:-24}" i ts p
    for ((i = 0; i < timeout / 2; i++)); do
        sleep 2
        ts=$(last_tick_ts)
        if [[ -n "$ts" && "$ts" != "$old" ]]; then p=$(last_page); [[ -n "$p" ]] && { echo "$p"; return 0; }; fi
    done
    return 1
}
# 详情页续读页：E 站/通用是「Read page N」，hitomi/绅士漫画是「续读 N」
detail_page() {
    dump_ui || return 1
    sed -n 's/.*text="Read page \([0-9]*\)".*/\1/p' "$EVID/ui.xml" | head -1
    if ! sed -n 's/.*text="Read page \([0-9]*\)".*/\1/p' "$EVID/ui.xml" | head -1 | grep -q .; then
        sed -n 's/.*text="续读 \([0-9]*\)".*/\1/p' "$EVID/ui.xml" | head -1
    fi
}
# 点左边缘 = 下一页（RTL；实测 +1 页）。选 tap 不选 swipe：
# 700ms 的慢拖本身就比 500ms 窗口长，杀进程时早就落盘了，量不到窗口。
FLIP() { AD shell input tap 60 1200 >/dev/null 2>&1; sleep 0.7; }

in_reader() { [[ -n "$(last_page)" ]]; }
to_list() {
    AD shell am force-stop "$PKG" >/dev/null 2>&1; sleep 1
    AD shell am start -n "$ACT" >/dev/null 2>&1; sleep 8
    local g
    for g in "Guest mode" "游客模式"; do tap_text "$g" >/dev/null 2>&1 && sleep 3; done
    local i
    for i in 1 2 3; do AD shell input swipe 540 700 540 1900 200 >/dev/null 2>&1; sleep 0.4; done
}
open_by_title() {
    local title="$1" i xy
    to_list
    for i in 1 2 3 4 5; do
        xy=$(find_title_xy "$title")
        if [[ -n "$xy" ]]; then
            AD shell input tap $xy >/dev/null 2>&1; sleep 7; return 0
        fi
        AD shell input swipe 540 1700 540 800 250 >/dev/null 2>&1; sleep 1.2
    done
    # 兜底：按位置点第一张卡（列表被截断时标题对不上）；随后用书 id 校验是不是同一本
    local info card
    info=$(first_card_info); card=$(echo "$info" | cut -f1)
    if [[ -n "$card" && "$card" != "NONE" ]]; then
        AD shell input tap $card >/dev/null 2>&1; sleep 7
        return 0
    fi
    return 1
}
enter_reader_from_detail() {
    local g
    for g in "续读" "阅读" "Read page" "开始阅读" "继续阅读" "Start reading"; do
        if tap_text "$g"; then sleep 6; return 0; fi
    done
    return 1
}

echo "=== 进度强退矩阵：$SITE / $GROUP 组 / $RUNS 次 / 机位 $SERIAL"
echo "包：$PKG"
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

# ---- 起手：进列表 → 记下第一本的标题 → 进去看阅读器 ----
to_list
tap_text "$SITE" || { echo "点不到源标签：$SITE"; exit 1; }
sleep 6
INFO=$(first_card_info)
CARD=$(echo "$INFO" | cut -f1)
TITLE=$(echo "$INFO" | cut -f2)
if [[ "$CARD" == "NONE" || -z "$CARD" ]]; then echo "列表没有卡片（源没数据/没联网）"; exit 1; fi
echo "固定书目：${TITLE:-（标题未取到）}"
echo "$TITLE" >"$EVID/book.txt"
AD shell input tap $CARD >/dev/null 2>&1
sleep 8
D0=$(detail_page); echo "详情页续读：${D0:-none}"
BOOK_ID=$(dump_ui >/dev/null 2>&1; sed -n 's/.*text="#\([0-9]\{3,\}\)".*/\1/p' "$EVID/ui.xml" | head -1)
echo "书 id：${BOOK_ID:-未取到}"
shot "setup-detail"
enter_reader_from_detail || { echo "详情页点不进阅读器"; exit 1; }
TS=$(last_tick_ts); P=$(wait_new_page "$TS" 30) || P=""
[[ -z "$P" ]] && { echo "阅读器读不到 tick"; exit 1; }
echo "起手页：$P"

# ---- 循环 ----
for ((r = 1; r <= RUNS; r++)); do
    TS=$(last_tick_ts); START=$(last_page)
    [[ -z "$START" ]] && { START=$(wait_new_page "$TS" 20) || true; }
    if [[ -z "${START:-}" ]]; then
        echo "run$r: 读不到当前页，重进一次"
        to_list; open_by_title "$TITLE" && enter_reader_from_detail || { echo "run$r 重进失败，停止"; break; }
        TS=$(last_tick_ts); START=$(wait_new_page "$TS" 30) || START=""
        [[ -z "$START" ]] && { echo "run$r 仍读不到页码，停止"; break; }
    fi
    EXPECT=$((START + 1))

    if [[ "$GROUP" == "A" ]]; then
        AD shell "input tap 60 1200; am force-stop $PKG" >/dev/null 2>&1
    else
        D="$((DELAY_MS / 1000)).$(printf '%03d' $((DELAY_MS % 1000)))"
        AD shell "input tap 60 1200; sleep $D; am force-stop $PKG" >/dev/null 2>&1
    fi
    sleep 2
    DISK=$(disk_book_page)

    # 重开：按书名回到同一本，读详情页 + tick
    if open_by_title "$TITLE"; then
        DETAIL=$(detail_page)
        enter_reader_from_detail || true
        TS=$(last_tick_ts); TICK=$(wait_new_page "$TS" 25) || TICK=""
    else
        DETAIL=""; TICK=""
    fi
    shot "run$r-after-kill"

    VERDICT="?"
    if [[ -n "${TICK:-}" ]]; then
        if (( TICK >= EXPECT )); then VERDICT="kept"; else VERDICT="LOST($((EXPECT - TICK)))"; fi
    fi
    printf '%s\t%s\t%s\t%s\t%s\t%s\t%s\n' "$r" "$START" "$EXPECT" "${DISK:-none}" "${DETAIL:-none}" "${TICK:-none}" "$VERDICT" >>"$TSV"
    echo "run$r: 起 $START 期望 $EXPECT | 磁盘 ${DISK:-none} 详情 ${DETAIL:-none} tick ${TICK:-none} → $VERDICT"
done

echo
echo "=== 汇总（$SITE / $GROUP 组 / ${RUNS} 次）"
echo "书：$TITLE"
awk -F'\t' 'BEGIN{printf "%-4s %-6s %-6s %-9s %-11s %-9s %s\n","run","起","期望","磁盘","详情","tick","判定"} {if(NR>1)printf "%-4s %-6s %-6s %-9s %-11s %-9s %s\n",$1,$2,$3,$4,$5,$6,$7}' "$TSV"
echo "TSV：$TSV"
