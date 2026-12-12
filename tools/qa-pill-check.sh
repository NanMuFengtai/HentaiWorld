#!/usr/bin/env bash
export MSYS_NO_PATHCONV=1
# 1.0.145 首页搜索胶囊遮挡复核：六源 × 四步。
#
# 判据（码匠 12-13 定）：
#   1) 展开态胶囊顶边 y ≥ 63 且 ≤ 71（63 = 状态栏底）；像素扫，不用文字节点
#   2) 下滑收起后第一行内容顶边 ≤ 71（不留空白带）
#   3) 回顶后胶囊回来，位置同 1)
#   4) 点胶囊进搜索页再返回，胶囊位置不变
#   5) 换源（左右滑）后重复 1)
#
# 用法：bash tools/qa-pill-check.sh -s emulator-5554

set -uo pipefail

ADB="${ADB:-/d/dev/android-toolchain/sdk/platform-tools/adb.exe}"
SERIAL="${SERIAL:-emulator-5554}"
PKG="${PKG:-com.nmft.hentaiworld.app}"
ACTIVITY="com.hippo.ehviewer.ui.MainActivity"
STAMP="$(date +%Y%m%d-%H%M%S)"
EVID="$(pwd -W)/out/qa-pill/$STAMP"
TMP="$(mktemp -d)"
trap 'rm -rf "$TMP"' EXIT

ROOT="$(cd "$(dirname "$0")/.." && pwd -W)"   # Windows 形式（D:/dev/...），传给 python 才不会变形
PY="${PY:-/c/Users/feng/.dsh/dsh-runtimes/dsh-primary-runtime/dependencies/python/python.exe}"
STATUS_BAR=63
PILL_MIN=63
PILL_MAX=71

while [[ $# -gt 0 ]]; do
    case "$1" in
        -s) SERIAL="$2"; shift 2 ;;
        --pkg) PKG="$2"; shift 2 ;;
        *) echo "未知参数：$1"; exit 2 ;;
    esac
done

adbdev() { "$ADB" -s "$SERIAL" "$@"; }

dump_ui() {
    adbdev shell uiautomator dump /sdcard/qa-pill.xml >/dev/null 2>&1
    adbdev shell cat /sdcard/qa-pill.xml 2>/dev/null | tr '>' '\n' >"$TMP/ui.lines"
    [[ -s "$TMP/ui.lines" ]]
}

shot() { mkdir -p "$EVID"; adbdev exec-out screencap -p >"$EVID/$1.png" 2>/dev/null || true; }

pill_top() {
    local png="$EVID/$1.png"
    [[ -s "$png" ]] || { echo ""; return 1; }
    PYTHONIOENCODING=utf-8 "$PY" "$ROOT/tools/search-pill-top.py" "$png" 2>/dev/null |
        tr -d '\r' | sed -n 's/^PILL_TOP=//p' | grep -E '^[0-9]+$'
}

content_top() {
    local png="$EVID/$1.png"
    [[ -s "$png" ]] || { echo ""; return 1; }
    PYTHONIOENCODING=utf-8 "$PY" "$ROOT/tools/qa-topbar-probe.py" gap "$png" 2>/dev/null |
        tr -d '\r' | sed -n 's/^CONTENT_TOP=//p' | grep -E '^[0-9]+$'
}

tap_tab() {
    local label="$1" tries="${2:-4}" i c
    for ((i = 1; i <= tries; i++)); do
        dump_ui || return 1
        c=$(grep -F "text=\"$label\"" "$TMP/ui.lines" |
            sed -n 's/.*bounds="\[\([0-9]*\),\([0-9]*\)\]\[\([0-9]*\),\([0-9]*\)\]".*/\1 \2 \3 \4/p' |
            awk '$2 > 200 { printf "%d %d", ($1+$3)/2, ($2+$4)/2; exit }')
        if [[ -n "$c" ]]; then
            adbdev shell input tap $c >/dev/null 2>&1
            sleep 2.5
            return 0
        fi
        if (( i % 2 == 1 )); then
            adbdev shell input swipe 950 300 300 300 250 >/dev/null 2>&1
        else
            adbdev shell input swipe 300 300 950 300 250 >/dev/null 2>&1
        fi
        sleep 1
    done
    return 1
}

scroll_top() {
    local i
    for ((i = 1; i <= 3; i++)); do
        adbdev shell input swipe 540 600 540 1700 180 >/dev/null 2>&1
        sleep 0.5
    done
    sleep 0.8
}

# 退到列表页（搜索页/详情页都会挡在前面；一次 BACK 往往只关掉键盘）
ensure_list() {
    local i fg
    for ((i = 1; i <= 6; i++)); do
        fg=$(adbdev shell dumpsys window 2>/dev/null | grep -m1 mCurrentFocus)
        if [[ "$fg" != *"$PKG"* ]]; then
            # 连按返回会把应用退出去，此时靠 BACK 永远回不来
            adbdev shell am start -W -n "$PKG/$ACTIVITY" >/dev/null 2>&1
            sleep 5
            continue
        fi
        if dump_ui && grep -qF 'text="目标"' "$TMP/ui.lines"; then
            adbdev shell input keyevent KEYCODE_BACK >/dev/null 2>&1
            sleep 1.3
            continue
        fi
        if dump_ui && grep -qF 'text="nhentai"' "$TMP/ui.lines"; then
            return 0
        fi
        adbdev shell input keyevent KEYCODE_BACK >/dev/null 2>&1
        sleep 1.3
    done
    return 1
}

tap_pill() {
    dump_ui || return 1
    local c
    c=$(grep 'text="[^"]' "$TMP/ui.lines" |
        sed -n 's/.*bounds="\[\([0-9]*\),\([0-9]*\)\]\[\([0-9]*\),\([0-9]*\)\]".*/\1 \2 \3 \4/p' |
        awk '$2 >= 40 && $2 < 200 { w = $3 - $1; if (w > best) { best = w; bx = ($1+$3)/2; by = ($2+$4)/2 } } END { if (best > 0) printf "%d %d", bx, by }')
    [[ -z "$c" ]] && return 1
    adbdev shell input tap $c >/dev/null 2>&1
    sleep 2.5
}

RED=()
red() { RED+=("$1"); echo "  ❌ $1"; }
ok() { echo "  ✅ $1"; }

# ---------- 主流程 ----------
if ! "$ADB" devices 2>/dev/null | tr -d '\r' | awk -v s="$SERIAL" '$1==s && $2=="device"{found=1} END{exit !found}'; then
    echo "没有可用设备：$SERIAL"
    exit 2
fi

mkdir -p "$EVID"
echo "=== 1.0.145 搜索胶囊遮挡复核 ==="
echo "设备：$SERIAL  包名：$PKG"
adbdev shell dumpsys package "$PKG" 2>/dev/null | grep -m1 versionName | sed 's/^/版本：/'
echo "证据：$EVID"

# 通知面板/快捷设置会把整个 app 盖住，节点树里全是它——先收起来再跑
adbdev shell cmd statusbar collapse >/dev/null 2>&1
adbdev shell input swipe 540 2200 540 800 200 >/dev/null 2>&1
sleep 1
adbdev shell am start -W -n "$PKG/$ACTIVITY" >/dev/null 2>&1
sleep 6
if dump_ui && grep -qF 'text="游客模式"' "$TMP/ui.lines"; then
    adbdev shell input tap 540 1900 >/dev/null 2>&1
    sleep 3
fi

for site in E-Hentai nhentai hitomi 绅士漫画 哔咔 禁漫; do
    echo
    echo "== $site =="
    if ! ensure_list; then
        adbdev shell am force-stop "$PKG" >/dev/null 2>&1
        adbdev shell am start -W -n "$PKG/$ACTIVITY" >/dev/null 2>&1
        sleep 6
        ensure_list || true
    fi
    scroll_top
    if ! tap_tab "$site" 4; then
        red "$site：标签点点不到（跳过该源）"
        continue
    fi
    sleep 2
    scroll_top

    shot "exp-$site"
    top_y=$(pill_top "exp-$site")
    if [[ -z "$top_y" ]]; then
        red "$site 1) 量不到胶囊顶边（截图 exp-$site.png）"
    elif ! [[ "$top_y" =~ ^[0-9]+$ ]]; then
        red "$site 1) 胶囊顶边不是数字（$top_y）"
    elif (( top_y < PILL_MIN )); then
        red "$site 1) 胶囊顶边 y=${top_y} < ${PILL_MIN}（被状态栏压住）"
    elif (( top_y > PILL_MAX )); then
        red "$site 1) 胶囊顶边 y=${top_y} > ${PILL_MAX}（上方多出空白）"
    else
        ok "$site 1) 展开态胶囊顶边 y=${top_y}"
    fi

    for j in 1 2 3; do
        adbdev shell input swipe 540 1600 540 500 180 >/dev/null 2>&1
        sleep 0.7
    done
    sleep 1.2
    shot "col-$site"
    ct=$(content_top "col-$site")
    if [[ -z "$ct" ]]; then
        red "$site 2) 收起后量不到内容顶边"
    elif ! [[ "$ct" =~ ^[0-9]+$ ]]; then
        red "$site 2) 内容顶边不是数字（$ct）"
    elif (( ct > PILL_MAX )); then
        red "$site 2) 收起后留空白带：内容顶边 y=${ct}（应 ≤${PILL_MAX}）"
    else
        ok "$site 2) 收起后内容顶边 y=${ct}"
    fi

    scroll_top
    sleep 1.2
    shot "back-$site"
    bt=$(pill_top "back-$site")
    if [[ -z "$bt" ]]; then
        red "$site 3) 回顶后量不到胶囊"
    elif ! [[ "$bt" =~ ^[0-9]+$ ]]; then
        red "$site 3) 回顶后胶囊值无效（$bt）"
    elif (( bt < PILL_MIN || bt > PILL_MAX )); then
        red "$site 3) 回顶后胶囊 y=${bt}，不在 [${PILL_MIN},${PILL_MAX}]"
    else
        ok "$site 3) 回顶后胶囊 y=${bt}"
    fi

    if tap_pill; then
        sleep 2
        shot "search-$site"
        ensure_list || true
        sleep 1.5
        scroll_top
        shot "ret-$site"
        rt=$(pill_top "ret-$site")
        if [[ -z "$rt" ]]; then
            red "$site 4) 搜索页返回后量不到胶囊"
        elif ! [[ "$rt" =~ ^[0-9]+$ ]]; then
            red "$site 4) 返回后胶囊值无效（$rt）"
        elif (( rt < PILL_MIN || rt > PILL_MAX )); then
            red "$site 4) 搜索页返回后胶囊 y=${rt}，不在 [${PILL_MIN},${PILL_MAX}]"
        else
            ok "$site 4) 搜索页往返后胶囊 y=${rt}"
        fi
    else
        red "$site 4) 点不到搜索胶囊"
    fi
done

echo
echo "== 换源后复测（左右滑） =="
adbdev shell input swipe 900 1400 160 1400 250 >/dev/null 2>&1
sleep 2.5
scroll_top
shot "after-swipe"
sw=$(pill_top "after-swipe")
if [[ -z "$sw" ]]; then
    red "换源后 5) 量不到胶囊"
elif ! [[ "$sw" =~ ^[0-9]+$ ]]; then
    red "换源后 5) 胶囊值无效（$sw）"
elif (( sw < PILL_MIN || sw > PILL_MAX )); then
    red "换源后 5) 胶囊 y=${sw}，不在 [${PILL_MIN},${PILL_MAX}]"
else
    ok "换源后 5) 胶囊 y=${sw}"
fi

echo
echo "=== 红清单（${#RED[@]} 条）==="
if (( ${#RED[@]} == 0 )); then
    echo "  （无）"
else
    for r in "${RED[@]}"; do echo "  ✗ $r"; done
fi
echo "证据目录：$EVID"
adbdev logcat -d -t 200 >"$EVID/logcat.txt" 2>/dev/null || true
(( ${#RED[@]} > 0 )) && exit 1
exit 0
