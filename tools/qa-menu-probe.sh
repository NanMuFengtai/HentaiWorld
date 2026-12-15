#!/usr/bin/env bash
# 右下快捷菜单探针（12-15 侧栏改造后第一次跑回归前，先跑这个认页面）
#
# 用法：
#   bash tools/qa-menu-probe.sh [-s 序列号] [--pkg 包名]
#
# 做三件事，只读不改页面状态（最后按一次返回关掉面板）：
#   1. 打印当前屏幕尺寸、前台窗口
#   2. 列出右下角区域里所有可点节点（bounds / content-desc / text），以及算出来的入口候选点
#   3. 点一下候选点，dump 两次，把面板里出现的 text / content-desc 全列出来
# 输出直接贴给质检，用来确认「入口按钮 desc」「四个入口的文案」，
# 好把 qa-smoke.sh 的 menu_entry_center / tap_menu_entry 一次对准。
set -uo pipefail
export MSYS_NO_PATHCONV=1

ADB="${ADB:-/d/dev/android-toolchain/sdk/platform-tools/adb.exe}"
SERIAL="${SERIAL:-emulator-5554}"
PKG="com.nmft.hentaiworld.app.debug"
ACTIVITY="com.hippo.ehviewer.ui.MainActivity"
TMP="$(mktemp -d)"
trap 'rm -rf "$TMP"' EXIT

while [[ $# -gt 0 ]]; do
    case "$1" in
        -s) SERIAL="$2"; shift 2 ;;
        --pkg) PKG="$2"; shift 2 ;;
        -h|--help) sed -n '2,12p' "$0" | sed 's/^# \{0,1\}//'; exit 0 ;;
        *) echo "未知参数：$1"; exit 2 ;;
    esac
done

adbdev() { "$ADB" -s "$SERIAL" "$@"; }
dump_ui() {
    adbdev shell uiautomator dump /sdcard/qa-menu-ui.xml >/dev/null 2>&1
    adbdev shell cat /sdcard/qa-menu-ui.xml 2>/dev/null | tr '>' '\n' >"$TMP/ui.lines"
    [[ -s "$TMP/ui.lines" ]]
}

if ! "$ADB" devices 2>/dev/null | tr -d '\r' | awk -v s="$SERIAL" '$1==s && $2=="device"{f=1} END{exit !f}'; then
    echo "没有可用设备：$SERIAL"; exit 2
fi

echo "=== 设备与前台 ==="
adbdev shell wm size 2>/dev/null | tr -d '\r'
adbdev shell dumpsys window 2>/dev/null | grep -m1 'mCurrentFocus' | tr -d '\r'

adbdev shell am start -W -n "$PKG/$ACTIVITY" >/dev/null 2>&1
sleep 3
dump_ui || { echo "读不到界面"; exit 1; }

read -r W H < <(adbdev shell wm size 2>/dev/null | sed -n 's/.*: \([0-9]*\)x\([0-9]*\).*/\1 \2/p' | head -1 | tr -d '\r')
W=${W:-1080}; H=${H:-2400}
echo
echo "=== 全屏可点节点（$W x $H） ==="
grep 'clickable="true"' "$TMP/ui.lines" |
    sed -n 's/.*bounds="\[\([0-9]*\),\([0-9]*\)\]\[\([0-9]*\),\([0-9]*\)\]".*/\1 \2 \3 \4/p' |
    awk -v W="$W" -v H="$H" '{bw=$3-$1; bh=$4-$2; cx=($1+$3)/2; cy=($2+$4)/2;
        if (cx>W*0.5 && cy>H*0.6) printf "  bounds=[%s,%s][%s,%s]  %dx%d  center=%d,%d\n", $1,$2,$3,$4,bw,bh,cx,cy}'

echo
echo "=== 右下候选（desc 命中 + 几何兜底） ==="
C1=$(grep 'clickable="true"' "$TMP/ui.lines" |
    grep -E 'content-desc="[^"]*(菜单|更多|导航|操作|Menu|menu|More|more|Navigation)' |
    sed -n 's/.*bounds="\[\([0-9]*\),\([0-9]*\)\]\[\([0-9]*\),\([0-9]*\)\]".*/\1 \2 \3 \4/p' |
    awk -v W="$W" -v H="$H" '{cx=($1+$3)/2; cy=($2+$4)/2; if (cx>W*0.4 && cy>H*0.4) {printf "%d %d", cx, cy; exit}}')
C2=$(grep 'clickable="true"' "$TMP/ui.lines" |
    sed -n 's/.*bounds="\[\([0-9]*\),\([0-9]*\)\]\[\([0-9]*\),\([0-9]*\)\]".*/\1 \2 \3 \4/p' |
    awk -v W="$W" -v H="$H" '{bw=$3-$1; bh=$4-$2; cx=($1+$3)/2; cy=($2+$4)/2;
        if (bw>=90 && bw<=260 && bh>=90 && bh<=260 && cx>W*0.55 && cy>H*0.70) {
            d=(W-cx)+(H-cy); if (!f || d<bd) {f=1; bd=d; best=cx" "cy}}} END { if (f) print best }')
echo "  desc 命中：${C1:-（无）}"
echo "  几何兜底：${C2:-（无）}"
C="${C1:-$C2}"
if [[ -z "$C" ]]; then echo "找不到入口按钮，面板没法打开"; exit 1; fi

# 面板打开前的入口文案（排除内容区）
adbdev shell input tap ${C% *} ${C#* } >/dev/null 2>&1
sleep 1.6
dump_ui || { echo "点完读不到界面"; exit 1; }

echo
echo "=== 点击入口（$C）后的文本节点（y ≥ 屏高 35%） ==="
grep 'text="[^"]' "$TMP/ui.lines" |
    sed -n 's/.*text="\([^"]*\)".*bounds="\[\([0-9]*\),\([0-9]*\)\]\[\([0-9]*\),\([0-9]*\)\]".*/\2 \3 \4 \5\t\1/p' |
    awk -F'\t' -v H="$H" '{ split($1, b, " "); if (b[2]+0 >= H*0.35) printf "  [%s] %s\n", $1, $2 }'
echo
echo "=== 点击入口后的 content-desc 节点 ==="
grep -o 'content-desc="[^"]*"' "$TMP/ui.lines" | sort -u | sed 's/^/  /'
echo
echo "=== 原始 dump 存到 out/qa-menu-dump.txt ==="
mkdir -p out && cp "$TMP/ui.lines" out/qa-menu-dump.txt
# 关掉面板，别把应用留在菜单打开状态
adbdev shell input keyevent 4 >/dev/null 2>&1
