#!/usr/bin/env bash
# 临时自测：不起设备，用假 dump 验证 menu_scan / drawer_is_open / quick_menu_is_open / menu_entry_center
set -uo pipefail
cd "$(dirname "$0")/.."
TMP="$(mktemp -d)"
trap 'rm -rf "$TMP"' EXIT

source <(sed -n '
/^_bounds_to_xy()/,/^}/p
/^_exact_xy()/,/^}/p
/^_label_xy()/,/^}/p
/^MENU_COUNT=0/,/^}/p
/^drawer_is_open()/,/^}/p
/^quick_menu_is_open()/,/^}/p
/^menu_entry_center()/,/^}/p
' tools/qa-smoke.sh)

dump_ui() { [[ -s "$TMP/ui.lines" ]]; }
screen_size() { echo "1080 2400"; }
tap_xy() { :; }

node() { echo "<node text=\"$1\" content-desc=\"$2\" clickable=\"$3\" bounds=\"[$4]\"/>"; }

fail=0
chk() { # 期望 实际 名称
    if [[ "$1" == "$2" ]]; then echo "  ok  $3 ($2)"; else echo "  FAIL $3: 期望 $1 实际 $2"; fail=1; fi
}

echo "[1] 新快捷菜单（四项在右下）"
{
    node "主页" "" false "0,100][1080,180"
    node "历史" "" true "820,1850][1040,1930"
    node "收藏" "" true "820,1960][1040,2040"
    node "下载" "" true "820,2070][1040,2150"
    node "设置" "" true "820,2180][1040,2260"
} >"$TMP/ui.lines"
quick_menu_is_open; chk 0 $? "quick_menu_is_open=0"
drawer_is_open; chk 1 $? "drawer_is_open≠0（不是抽屉）"
menu_scan; chk 4 "$MENU_COUNT" "MENU_COUNT"
chk " 历史 下载 设置 全部收藏" "$MENU_NAMES" "MENU_NAMES"

echo "[2] 旧抽屉（四项贴左上半屏 + 关闭导航菜单描述）"
{
    node "" "关闭导航菜单" true "1000,60][1060,120"
    node "历史" "" true "60,420][300,500"
    node "收藏" "" true "60,520][300,600"
    node "下载" "" true "60,620][300,700"
    node "设置" "" true "60,720][300,800"
} >"$TMP/ui.lines"
drawer_is_open; chk 0 $? "drawer_is_open=0（旧抽屉要能认出来）"
quick_menu_is_open; chk 1 $? "quick_menu_is_open≠0（旧抽屉不算新菜单）"

echo "[3] 旧抽屉但没描述、入口在左上半屏"
{
    node "历史" "" true "60,420][300,500"
    node "收藏" "" true "60,520][300,600"
    node "下载" "" true "60,620][300,700"
    node "设置" "" true "60,720][300,800"
} >"$TMP/ui.lines"
drawer_is_open; chk 0 $? "drawer_is_open=0"
quick_menu_is_open; chk 1 $? "quick_menu_is_open≠0"

echo "[4] 内容页（无入口）"
{
    node "主页" "" false "0,100][1080,180"
    node "任天堂" "" false "0,700][1080,800"
} >"$TMP/ui.lines"
drawer_is_open; chk 1 $? "drawer_is_open≠0"
quick_menu_is_open; chk 1 $? "quick_menu_is_open≠0"

echo "[5] 内容页上有「收藏」二级栏目（只有一个名，不算菜单）"
{
    node "主页" "" false "0,340][200,420"
    node "收藏" "" false "400,340][600,420"
    node "历史" "" false "650,900][800,960"
    node "设置" "" false "0,0][10,10"
} >"$TMP/ui.lines"
quick_menu_is_open; chk 1 $? "quick_menu_is_open≠0（不能因零散文本误判）"

echo "[6] 入口按钮：content-desc 命中"
{
    node "随机" "菜单" true "900,1900][1012,2012"
    node "卡片" "" true "900,1900][1012,2012"
} >"$TMP/ui.lines"
chk "956 1956" "$(menu_entry_center)" "menu_entry_center(desc)"

echo "[7] 入口按钮：无 desc，几何兜底取右下角那个"
{
    node "卡片A" "" true "700,1600][820,1720"
    node "卡片B" "" true "880,1800][992,1912"
    node "随机" "" true "880,2000][992,2112"
} >"$TMP/ui.lines"
chk "936 2056" "$(menu_entry_center)" "menu_entry_center(几何)"

echo "[8] QA_MENU_XY 钉坐标"
QA_MENU_XY="123 456" ; export QA_MENU_XY
chk "123 456" "$(menu_entry_center)" "QA_MENU_XY 覆盖"
unset QA_MENU_XY

exit $fail
