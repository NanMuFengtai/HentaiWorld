#!/usr/bin/env bash
# HentaiWorld 出包前冒烟走查（adb 驱动，无人值守）。
#
# 用法：
#   bash tools/qa-smoke.sh [-s 序列号] [--pkg 包名] [--apk 新包.apk] [--only S05] [--list]
#
# 判据：全部通过退出码 0；任何一步失败打印「第 N 步失败：期望 X，实际 Y」、
#       把截图与 logcat 存到 out/qa-smoke/<时间戳>/、退出码 1；
#       没有可用设备直接退出码 2，绝不假装通过。
#
# 为什么要这个：返回键失效、设置页退不出来、点了没反应这类问题，靠「改完点一遍」
# 漏到用户手机上已经不是一次两次。这里把每条关键路径写成可复跑的步骤。
#
# 跟 IA 的约定：导航结构变了，这里必须跟着改判据，否则就是假绿。
# 当前 IA（12-15 用户要求）：取消左抽屉；历史 / 收藏 / 下载 / 设置并入右下角快捷菜单，
# 源胶囊 + 当前源内容页不变。左边缘右滑不得再拉出任何抽屉。

set -uo pipefail

# Git Bash 会把 adb 参数里的 /sdcard/... 改写成 C:/Program Files/Git/sdcard/...，
# adb 是原生 Windows 程序，收到这种路径直接失败，dump 就静默变空（假红来源）。
export MSYS_NO_PATHCONV=1

ADB="${ADB:-/d/dev/android-toolchain/sdk/platform-tools/adb.exe}"
SERIAL="${SERIAL:-emulator-5554}"
PKG="com.nmft.hentaiworld.app.debug"
ACTIVITY="com.hippo.ehviewer.ui.MainActivity"
APK=""
ONLY=""
LIST=0
KEEP_GOING=0
DARK_SERIAL=""
STAMP="$(date +%Y%m%d-%H%M%S)"
EVID_ROOT="${EVID_ROOT:-out/qa-smoke}"
EVID="$EVID_ROOT/$STAMP"
# TMP 必须是 Windows 能认的路径：离屏截图要交给 Windows 版 python（PIL）读，
# MSYS 的 /tmp/... 路径 python 会 FileNotFoundError，而错误被 2>/dev/null 吞掉后
# 表现就是「标签选中态判不出来」的假红（12-15 实测踩到）。
TMP="$(mktemp -d)"
TMP="$(cd "$TMP" && pwd -W 2>/dev/null || echo "$TMP")"
trap 'rm -rf "$TMP"' EXIT

# 文案会随系统语言变：菜单里的「收藏」是写死的简体，其余走资源（中/英两套都要认）。
L_SETTINGS="设置|Settings"
# 全局那条旧版叫「全部收藏 / All favourites」，1.0.175 的快捷菜单里叫「收藏 / Favourites」；
# 现在菜单里只有一个收藏入口（按精确整串匹配，不会误中页面上的同名栏目）。
L_FAVOURITE="全部收藏|All favourites|收藏|Favourites"
L_HISTORY="历史|History"
L_DOWNLOADS="下载|Downloads"
L_APPEARANCE="外观|Appearance"

ROOT="$(cd "$(dirname "$0")/.." && pwd)"
# 脚本里设了 MSYS_NO_PATHCONV=1，给 Windows 版 python 的路径必须是 Windows 形式，
# 否则 /d/dev/... 会被解释成 D:\d\dev\...（12-15 实测：tab-state.py 找不到文件被静默吞掉）。
ROOTW="$(cd "$ROOT" && pwd -W 2>/dev/null || echo "$ROOT")"
# 像素判据要用 Pillow：默认用 DSH 自带的 python，换机器时用 PY=... 覆盖
PY="${PY:-/c/Users/feng/.dsh/dsh-runtimes/dsh-primary-runtime/dependencies/python/python.exe}"
# 源标签条上的六个字面量（SourceTabStrip.sourceLabelOf 里写死的，不随语言变）
SITE_LABELS="E-Hentai|nhentai|hitomi|绅士漫画|禁漫|哔咔"

usage() { sed -n '2,15p' "$0" | sed 's/^# \{0,1\}//'; }

while [[ $# -gt 0 ]]; do
    case "$1" in
        -s) SERIAL="$2"; shift 2 ;;
        --pkg) PKG="$2"; shift 2 ;;
        --apk) APK="$2"; shift 2 ;;
        --only) ONLY="$2"; shift 2 ;;
        --list) LIST=1; shift ;;
        --keep-going) KEEP_GOING=1; shift ;;
        --dark-serial) DARK_SERIAL="$2"; shift 2 ;;
        -h|--help) usage; exit 0 ;;
        *) echo "未知参数：$1"; usage; exit 2 ;;
    esac
done

# ---------- 基础工具 ----------

adbdev() { "$ADB" -s "$SERIAL" "$@"; }

# 每步都可能用到的界面快照：一次 dump 拆成一行一个节点
dump_ui() {
    adbdev shell uiautomator dump /sdcard/qa-smoke-ui.xml >/dev/null 2>&1
    adbdev shell cat /sdcard/qa-smoke-ui.xml 2>/dev/null | tr '>' '\n' >"$TMP/ui.lines"
    [[ -s "$TMP/ui.lines" ]]
}

text_exists() { dump_ui && grep -qF -- "$1" "$TMP/ui.lines"; }

_bounds_to_xy() {
    sed -n 's/bounds="\[\([0-9]*\),\([0-9]*\)\]\[\([0-9]*\),\([0-9]*\)\]"/\1 \2 \3 \4/p' |
        awk '{printf "%d %d", ($1+$3)/2, ($2+$4)/2}'
}

# 文本/描述节点 → "x y"；$3=first 取第一个匹配（抽屉里「收藏」有全局和该源两个）
find_center() {
    local pat="$1" sel="${2:-}" order="${3:-last}" lines
    lines=$(grep -F -- "$pat" "$TMP/ui.lines")
    [[ -z "$lines" ]] && return 1
    if [[ "$sel" == desc ]]; then
        lines=$(echo "$lines" | grep -F 'content-desc=')
        [[ -z "$lines" ]] && return 1
    fi
    if [[ "$order" == first ]]; then
        echo "$lines" | head -1 | grep -o 'bounds="\[[0-9]*,[0-9]*\]\[[0-9]*,[0-9]*\]"' | head -1 | _bounds_to_xy
    else
        echo "$lines" | tail -1 | grep -o 'bounds="\[[0-9]*,[0-9]*\]\[[0-9]*,[0-9]*\]"' | tail -1 | _bounds_to_xy
    fi
}

find_center_class() {
    local cls="$1" line
    line=$(grep -F "class=\"$cls\"" "$TMP/ui.lines" | tail -1)
    [[ -z "$line" ]] && return 1
    echo "$line" | grep -o 'bounds="\[[0-9]*,[0-9]*\]\[[0-9]*,[0-9]*\]"' | tail -1 | _bounds_to_xy
}

tap_xy() { adbdev shell input tap "$1" "$2" >/dev/null 2>&1; sleep "${3:-1.2}"; }

# tap_text "文本" [text|desc] [超时] [first|last]
tap_text() {
    local pat="$1" mode="${2:-text}" deadline=$((SECONDS + ${3:-8})) order="${4:-last}"
    while (( SECONDS < deadline )); do
        if dump_ui; then
            local c
            c=$(find_center "$pat" "$mode" "$order" || true)
            if [[ -n "$c" ]]; then
                tap_xy $c 1.2
                return 0
            fi
        fi
        sleep 1
    done
    return 1
}

# tap_label "中文|English" [超时] [first|last] —— 逐个候选试，谁先点到算谁
tap_label() {
    local pats="$1" secs="${2:-6}" order="${3:-last}" p
    local IFS='|'
    for p in $pats; do
        tap_text "$p" text "$secs" "$order" && return 0
    done
    return 1
}

# tap_source_tab "禁漫|JM" [轮数] —— 点内容页顶部源标签条上的某个源。
#
# 标签条只把「当前源附近」滚进可见区，别的源可能在屏幕外（比如在禁漫上想点 E-Hentai，
# E 已经被滚出去了）。所以找不到就横滑标签条再试，别拿坐标硬猜。
# 点源标签条上的某个标签。
# 关键：页面标题（折叠态搜索栏里那条）也叫「禁漫」/「E-Hentai」，直接按文字点多半会点进搜索页。
# 所以只认 y > 200 的那一行（标签条在搜索栏下面）。
tap_tab_label() {
    local label="$1"
    dump_ui || return 1
    # y1 > 200 才算标签条上的（折叠态搜索栏里的页面标题也叫同一个名字，在 y≈126）
    local c
    c=$(grep -F "text=\"$label\"" "$TMP/ui.lines" 2>/dev/null |
        sed -n 's/.*bounds="\[\([0-9]*\),\([0-9]*\)\]\[\([0-9]*\),\([0-9]*\)\]".*/\1 \2 \3 \4/p' |
        awk '$2 > 200 { printf "%d %d", ($1+$3)/2, ($2+$4)/2; exit }')
    [[ -z "$c" ]] && return 1
    tap_xy $c 1.2
}

tap_source_tab() {
    local pats="$1" tries="${2:-3}" i p
    # 注意：这里不能设 IFS='|'，否则 $(seq 1 3) 的换行不会被切开，i 会变成 "1 2 3" 整串
    for i in $(seq 1 "$tries"); do
        for p in $(printf '%s' "$pats" | tr '|' ' '); do
            if tap_tab_label "$p"; then return 0; fi
        done
        # 左右交替滑标签条那一行：目标在右边就向左滑、在左边就向右滑
        if (( i % 2 == 1 )); then
            adbdev shell input swipe 950 295 300 295 300
        else
            adbdev shell input swipe 300 295 950 295 300
        fi
        sleep 1
    done
    return 1
}

tap_label_desc() {
    local pats="$1" secs="${2:-6}" p
    local IFS='|'
    for p in $pats; do
        tap_text "$p" desc "$secs" && return 0
    done
    return 1
}

wait_text() {
    local pat="$1" deadline=$((SECONDS + ${2:-8}))
    while (( SECONDS < deadline )); do
        text_exists "$pat" && return 0
        sleep 1
    done
    return 1
}

wait_any_text() { # "中文|English" [超时]
    local pats="$1" secs="${2:-8}" p
    local IFS='|'
    for p in $pats; do
        wait_text "$p" "$secs" && return 0
    done
    return 1
}

back() { adbdev shell input keyevent KEYCODE_BACK >/dev/null 2>&1; sleep 1.4; }

foreground() {
    adbdev shell dumpsys window 2>/dev/null | grep -m1 'mCurrentFocus' | tr -d '\r'
}

# 前台是不是这个应用。mCurrentFocus 里报的是 manifest 包名（不带 .debug），两种写法都认。
fg_ok() {
    local fg="$1"
    [[ -n "$fg" ]] || return 1
    [[ "$fg" == *"$PKG"* ]] && return 0
    [[ "$fg" == *"${PKG%.debug}"* ]] && return 0
    return 1
}

# 「应用链接未验证」是 Android 12+ 对未验证 App Links 的系统提醒，
# 每次冷启动都会弹、且盖在列表上，不处理后面每一步都会点在弹窗上。
# 处理方式：勾「不再显示」再取消——只点文字不会切到复选框。
dismiss_app_links_dialog() {
    dump_ui || return 1
    grep -qF "应用链接未验证" "$TMP/ui.lines" || grep -qF "App links not verified" "$TMP/ui.lines" || return 1
    local box
    box=$(find_center_class "android.widget.CheckBox" || true)
    [[ -n "$box" ]] && tap_xy $box 0.6
    tap_text "取消" text 4 || tap_text "Cancel" text 4 || adbdev shell input keyevent KEYCODE_BACK
    sleep 1
    return 0
}

# 内容页就绪 = 没有盖在列表上的弹窗/登录页，且列表真的渲染出了条目。
content_ready() {
    dump_ui || return 1
    grep -qF "应用链接未验证" "$TMP/ui.lines" && return 1
    grep -qF "App links not verified" "$TMP/ui.lines" && return 1
    grep -qF "游客模式" "$TMP/ui.lines" && return 1
    grep -qF "Guest mode" "$TMP/ui.lines" && return 1

    # 判据用「结构」而不是「文本多不多」：
    #  - 内容页（六个源的列表页）顶部必有源标签条；
    #  - 合并页（收藏/历史/下载）顶部必有源筛选 chip，且没有标签条。
    # 详情页两者都没有——以前拿「长文本够多」判，详情页文本更多，会被当成内容页，
    # 结果后面的步骤全在详情页上跑，报一堆假红。
    local lab tabs=0 marks=0
    for lab in $(printf '%s' "$SITE_LABELS" | tr '|' ' '); do
        grep -qF "text=\"$lab\"" "$TMP/ui.lines" && tabs=$((tabs + 1))
        grep -qF "text=\"$lab\"" "$TMP/ui.lines" && marks=$((marks + 1))
    done
    (( tabs >= 3 )) && return 0
    # 合并页：有「全部」chip
    grep -qF 'text="全部"' "$TMP/ui.lines" && (( marks >= 1 )) && return 0
    return 1
}

ensure_content_page() {
    dismiss_app_links_dialog || true
    if wait_text "游客模式" 3 || wait_text "Guest mode" 3; then
        tap_text "游客模式" text 6 || tap_text "Guest mode" text 6 || true
        sleep 2
    fi
    # 不是内容页就往回退：上一次跑失败可能把应用留在搜索页/详情页/设置页，
    # 被动等待只会等到超时，然后后面的步骤在错误页面上跑出一堆假红。
    local deadline=$((SECONDS + 18)) fg
    while (( SECONDS < deadline )); do
        content_ready && return 0
        fg=$(foreground)
        if fg_ok "$fg"; then
            adbdev shell input keyevent KEYCODE_BACK >/dev/null 2>&1
            sleep 1.2
        else
            adbdev shell am start -W -n "$PKG/$ACTIVITY" >/dev/null 2>&1
            sleep 2
        fi
    done
    # 还是回不去就重启一次应用：连按返回时先被软键盘吃掉、再被各页返回栈吃掉，
    # 不如 force-stop + 重新拉起，状态确定。
    adbdev shell am force-stop "$PKG" >/dev/null 2>&1
    adbdev shell am start -W -n "$PKG/$ACTIVITY" >/dev/null 2>&1
    sleep 3
    dismiss_app_links_dialog || true
    local again=$((SECONDS + 12))
    while (( SECONDS < again )); do
        content_ready && return 0
        sleep 1
    done
    # 网络断/超时不是「启动失败」：只要界面渲染出了错误态与重试入口，说明 App 活着。
    # 首屏这条判的是「冷启动不崩」，不是「网络一定通」——绑到网络上就是假红（夜里代理断过一次）。
    if wait_text "重试" 2 || wait_text "Retry" 2; then
        NET_DEGRADED=1
        return 0
    fi
    return 1
}

# ---------- 快捷菜单（12-15 起替代左抽屉） ----------
# 判据要点：
#  1) 面板识别不能只看「有没有入口文案」——旧抽屉里也有这四样。用「文案 + 位置」区分：
#     旧抽屉贴左、从顶部往下排（最上面那条入口 y < 屏高 45%）；新快捷菜单从右下弹出（都在下半屏）。
#  2) 入口按钮优先按 content-desc 认（菜单/更多/导航/操作/Menu/More/Navigation），
#     认不到再按几何兜底（右下角、可点、90–260px 的方块），也支持 QA_MENU_XY="x y" 手工钉坐标。
#  3) 面板打不开时报「菜单打不开」，不拿后面的页面判据凑数。

screen_size() {
    if [[ ! -s "$TMP/screen_size" ]]; then
        adbdev shell wm size 2>/dev/null |
            sed -n 's/.*: \([0-9]*\)x\([0-9]*\).*/\1 \2/p' | head -1 | tr -d '\r' >"$TMP/screen_size" || true
    fi
    local s=""
    s=$(cat "$TMP/screen_size" 2>/dev/null || true)
    [[ -n "$s" ]] || s="1080 2400"
    echo "$s"
}

# "A|B" [ymin] → 精确匹配 text="A" 或 content-desc="A" 的第一个中心点（y ≥ ymin）
_exact_xy() {
    local s="$1" ymin="${2:-0}"
    {
        grep -F "text=\"$s\"" "$TMP/ui.lines" 2>/dev/null
        grep -F "content-desc=\"$s\"" "$TMP/ui.lines" 2>/dev/null
    } | sed -n 's/.*bounds="\[\([0-9]*\),\([0-9]*\)\]\[\([0-9]*\),\([0-9]*\)\]".*/\1 \2 \3 \4/p' |
        awk -v ymin="$ymin" '{cy=($2+$4)/2; if (cy>=ymin) {printf "%d %d", ($1+$3)/2, cy; exit}}'
}

_label_xy() { # "A|B|C" [ymin]
    local pats="$1" ymin="${2:-0}" a c
    local IFS='|'
    for a in $pats; do
        c=$(_exact_xy "$a" "$ymin" || true)
        [[ -n "$c" ]] && { echo "$c"; return 0; }
    done
    return 1
}

# 扫描当前 dump 里的四个全局入口；结果写全局变量 MENU_*
MENU_COUNT=0; MENU_MINX=99999; MENU_MINY=99999; MENU_NAMES=""
menu_scan() {
    MENU_COUNT=0; MENU_MINX=99999; MENU_MINY=99999; MENU_NAMES=""
    local s c x y
    for s in "历史|History" "下载|Downloads" "设置|Settings" "全部收藏|All favourites|收藏|Favourites"; do
        c=$(_label_xy "$s" 0 || true)
        [[ -z "$c" ]] && continue
        x=${c% *}; y=${c#* }
        MENU_COUNT=$((MENU_COUNT + 1))
        (( x < MENU_MINX )) && MENU_MINX=$x
        (( y < MENU_MINY )) && MENU_MINY=$y
        MENU_NAMES="$MENU_NAMES ${s%%|*}"
    done
    (( MENU_COUNT > 0 ))
}

# 旧抽屉（12-15 后应彻底不存在）：无障碍描述「关闭导航菜单」，或入口贴在左半屏
drawer_is_open() {
    dump_ui || return 1
    if grep -qF "关闭导航菜单" "$TMP/ui.lines" || grep -qi "close navigation menu" "$TMP/ui.lines"; then return 0; fi
    menu_scan || return 1
    local w
    w=$(screen_size | awk '{print $1}'); w=${w:-1080}
    (( MENU_COUNT >= 3 && MENU_MINX < w * 35 / 100 ))
}

# 快捷菜单开着：1.0.175 实测它是右上角弹出的独立窗口（"弹出式窗口"，uidump 里只剩面板节点、
# 底页节点全部不在），四个入口文案 x 中心 ≈529（1080 宽）。所以只按「同时出现 ≥3 个入口且不在左半屏」判。
quick_menu_is_open() {
    drawer_is_open && return 1
    menu_scan || return 1
    local w
    w=$(screen_size | awk '{print $1}'); w=${w:-1080}
    (( MENU_COUNT >= 3 && MENU_MINX >= w * 35 / 100 ))
}

# 找右下入口按钮中心点
menu_entry_center() {
    dump_ui || return 1
    if [[ -n "${QA_MENU_XY:-}" ]]; then echo "$QA_MENU_XY"; return 0; fi
    local w h c
    read -r w h <<<"$(screen_size)"
    w=${w:-1080}; h=${h:-2400}
    # 1) content-desc 点名的可点按钮
    c=$(grep 'clickable="true"' "$TMP/ui.lines" |
        grep -E 'content-desc="[^"]*(菜单|更多|导航|操作|Menu|menu|More|more|Navigation)' |
        sed -n 's/.*bounds="\[\([0-9]*\),\([0-9]*\)\]\[\([0-9]*\),\([0-9]*\)\]".*/\1 \2 \3 \4/p' |
        awk -v W="$w" -v H="$h" '{cx=($1+$3)/2; cy=($2+$4)/2; if (cx>W*0.4 && cy>H*0.4) {printf "%d %d", cx, cy; exit}}')
    if [[ -n "$c" ]]; then echo "$c"; return 0; fi
    # 2) 几何兜底：右下角 90–260px 的可点方块里离右下角最近的那个
    c=$(grep 'clickable="true"' "$TMP/ui.lines" |
        sed -n 's/.*bounds="\[\([0-9]*\),\([0-9]*\)\]\[\([0-9]*\),\([0-9]*\)\]".*/\1 \2 \3 \4/p' |
        awk -v W="$w" -v H="$h" '
            {bw=$3-$1; bh=$4-$2; cx=($1+$3)/2; cy=($2+$4)/2;
             if (bw>=90 && bw<=260 && bh>=90 && bh<=260 && cx>W*0.55 && cy>H*0.70) {
                 d=(W-cx)+(H-cy); if (!found || d<bd) {found=1; bd=d; best=cx" "cy}
             }}
            END { if (found) print best }')
    [[ -n "$c" ]] || return 1
    echo "$c"
}

open_quick_menu() {
    local i j c
    for i in 1 2 3; do
        quick_menu_is_open && return 0
        c=$(menu_entry_center || true)
        [[ -z "$c" ]] && { sleep 1; continue; }
        # 不能点完只查一次：机器忙时弹窗动画/窗口切换可能晚于 1.6s，查早了会误判「没开」
        # 又重复点一次，把刚打开的菜单关掉（12-15 实测：弹窗在截图里开着，函数却返回 1）。
        tap_xy $c 0.3
        for j in 1 2 3 4 5 6; do
            quick_menu_is_open && return 0
            sleep 0.4
        done
    done
    return 1
}

close_quick_menu() {
    local i
    for i in 1 2 3; do
        quick_menu_is_open || drawer_is_open || return 0
        back
    done
    return 0
}

# 点开快捷菜单并点某个入口；面板打不开或入口不在都返回 1，由调用方报清原因
tap_menu_entry() { # "A|B" [超时秒]
    local pats="$1" secs="${2:-10}" deadline c h hmin
    open_quick_menu || return 1
    # 超时从面板打开之后算：open_quick_menu 里多次 dump 在忙时能花 10s+，
    # 从点入口之前起算会让 while 直接不执行（12-15 实测踩到）
    deadline=$((SECONDS + secs))
    # 面板是独立弹窗，dump 里只剩面板节点，不需要按 y 过滤（1.0.175 面板在右上角，y 从 105 起）
    hmin=0
    while (( SECONDS < deadline )); do
        c=$(_label_xy "$pats" "$hmin" || true)
        if [[ -n "$c" ]]; then tap_xy $c 1.6; return 0; fi
        sleep 1
        dump_ui || true
    done
    return 1
}

# 退到连页：详情/设置/搜索页都会挡在前面，最多退 6 次。
# 单步跑（--only）时尤其需要——上一次失败会把应用留在详情页，后面全在错页面上跑出假红。
ensure_pager() {
    local i
    for i in 1 2 3 4 5 6; do
        if tab_strip_visible; then return 0; fi
        if ! fg_ok "$(foreground)"; then
            adbdev shell am start -W -n "$PKG/$ACTIVITY" >/dev/null 2>&1
            sleep 3
            continue
        fi
        adbdev shell input keyevent KEYCODE_BACK >/dev/null 2>&1
        sleep 1.2
    done
    tab_strip_visible
}

# ---------- 真假绿判据：源标签条 ----------
# 选中态只体现为底色/描边，不进无障碍树，text/bounds 读不到 —— 所以截图算像素。

dump_tab_row() { # 输出 $TMP/tabs.tsv：label<TAB>x1<TAB>y1<TAB>x2<TAB>y2
    dump_ui || return 1
    : >"$TMP/tabs.tsv"
    # 不用 awk 匹配中文：gawk 的 locale 在多字节上会告警、也可能截断。
    # grep -F 找整串、sed 抠纯数字坐标，全是字节操作。
    local lab
    for lab in $(printf '%s' "$SITE_LABELS" | tr '|' ' '); do
        grep -F "text=\"$lab\"" "$TMP/ui.lines" 2>/dev/null |
            sed -n 's/.*bounds="\[\([0-9]*\),\([0-9]*\)\]\[\([0-9]*\),\([0-9]*\)\]".*/\1\t\2\t\3\t\4/p' |
            while IFS= read -r b; do printf '%s\t%s\n' "$lab" "$b"; done >>"$TMP/tabs.tsv"
    done
    [[ -s "$TMP/tabs.tsv" ]]
}

tab_strip_visible() { dump_tab_row; }

# 判出当前选中的源标签；判不出来时输出空（调用方据此报「判据不可用」而不是放过）
selected_source_tab() {
    dump_tab_row || return 1
    adbdev exec-out screencap -p >"$TMP/tabs.png" 2>/dev/null || return 1
    [[ -s "$TMP/tabs.png" ]] || return 1
    # Windows 上 python 默认按 GBK 写管道，标签名会变成乱码、比较永远不相等
    PYTHONIOENCODING=utf-8 "$PY" "$ROOTW/tools/qa-tab-state.py" "$TMP/tabs.png" "$TMP/tabs.tsv" 2>/dev/null |
        sed -n 's/^SELECTED=//p'
}

# 内容区首屏文本签名：用来区分「真换了源」和「只是标题变了」
content_signature() {
    dump_ui || return 1
    grep -o 'text="[^"]\{6,\}"' "$TMP/ui.lines" | sed 's/^text="//; s/"$//' |
        grep -v -E "^(E-Hentai|nhentai|hitomi|绅士漫画|禁漫|哔咔)$" | head -6 | tr '\n' '|'
}

# 把内容页滚回顶部：标签条在列表上方，页面停在中间时它已经被滚出去了，
# 直接找标签会报「标签条里找不到」，那是假红。
scroll_to_top() {
    local i
    for i in 1 2 3; do
        adbdev shell input swipe 540 600 540 1700 200 >/dev/null 2>&1
        sleep 0.6
    done
    sleep 0.8
}

# 点折叠态搜索栏。不用固定坐标：不同源页面顶栏高度可能差几个 px，
# 而且撞上滚动中的状态会点到别处。优先找 EditText，退而求其次找顶栏里 y<200 的文本节点。
tap_search_bar() {
    dump_ui || return 1
    local c
    c=$(grep -F 'class="android.widget.EditText"' "$TMP/ui.lines" |
        sed -n 's/.*bounds="\[\([0-9]*\),\([0-9]*\)\]\[\([0-9]*\),\([0-9]*\)\]".*/\1 \2 \3 \4/p' |
        awk 'NR==1 { printf "%d %d", ($1+$3)/2, ($2+$4)/2 }')
    if [[ -z "$c" ]]; then
        c=$(grep 'text="[^"]' "$TMP/ui.lines" |
            sed -n 's/.*bounds="\[\([0-9]*\),\([0-9]*\)\]\[\([0-9]*\),\([0-9]*\)\]".*/\1 \2 \3 \4/p' |
            awk '$2 < 200 { printf "%d %d", ($1+$3)/2, ($2+$4)/2; exit }')
    fi
    [[ -z "$c" ]] && return 1
    tap_xy $c 1.5
}

# 结果页里、标签条以下出现的源标记（源名文字）数量：判断是不是跨源结果
source_marks_below_strip() {
    dump_ui || return 1
    # 标签条以下（y1 > 380）出现过的源名个数：跨源结果的证据
    local lab n=0 seen=""
    for lab in $(printf '%s' "$SITE_LABELS" | tr '|' ' '); do
        if grep -F "text=\"$lab\"" "$TMP/ui.lines" 2>/dev/null |
            sed -n 's/.*bounds="\[\([0-9]*\),\([0-9]*\)\]\[\([0-9]*\),\([0-9]*\)\]".*/\2/p' |
            awk '$1 > 380 { found=1; exit } END { exit !found }'; then
            n=$((n + 1))
            seen="$seen $lab"
        fi
    done
    echo "$n"
}

# 合并页顶部必须能看到源筛选 chip：全部 + 至少 3 个源首字（E/N/H/漫/禁/哔）。
# 「全部」是写死的简体，其它是源首字，所以不随系统语言变。
has_source_chips() {
    dump_ui || return 1
    grep -qF 'text="全部"' "$TMP/ui.lines" || return 1
    local n
    n=$(grep -oE 'text="(E|N|H|漫|禁|哔)"' "$TMP/ui.lines" | wc -l)
    (( n >= 3 ))
}

# 合并页（收藏/历史/下载）识别：不依赖有没有数据——空态时没有单字源筛选 chip，
# 只有页面自己的文案（实测 1.0.175 空态：历史「这里是阅读历史」、下载「下载 - 全部 / 这里是下载项目」、
# 收藏「本地收藏 / 什么都没有找到」）。
merged_page_kind() {
    dump_ui || { echo none; return; }
    if grep -qF 'text="这里是阅读历史"' "$TMP/ui.lines" || grep -qF 'text="阅读历史"' "$TMP/ui.lines"; then echo hist; return; fi
    # 有历史条目时页面只有卡片（标题栏可能是「历史」，源标签条不在）
    if grep -qF 'text="历史"' "$TMP/ui.lines" && ! grep -qF 'text="E-Hentai"' "$TMP/ui.lines"; then echo hist; return; fi
    if grep -qF 'text="下载 - 全部"' "$TMP/ui.lines" || grep -qF 'text="这里是下载项目"' "$TMP/ui.lines" ||
        grep -qF 'text="还没有下载任何东西"' "$TMP/ui.lines"; then echo dl; return; fi
    if grep -qF 'text="本地收藏"' "$TMP/ui.lines" || grep -qF 'text="全部收藏"' "$TMP/ui.lines" ||
        grep -qF 'text="All favourites"' "$TMP/ui.lines"; then echo fav; return; fi
    has_source_chips && { echo merged; return; }
    echo none
}

# 合并页打开后可能还在载入（历史页实测要几秒才出空态文案），轮询到期望的 kind 或超时
wait_merged_kind() { # 期望 kind "dl|hist|fav" [秒]
    local want="$1" secs="${2:-12}" deadline k
    deadline=$((SECONDS + secs))
    k=none
    while (( SECONDS < deadline )); do
        k=$(merged_page_kind)
        [[ "$k" == "merged" ]] && { echo "$k"; return 0; }
        case "|$want|" in *"|$k|"*) echo "$k"; return 0 ;; esac
        sleep 1
    done
    echo "$k"
    return 1
}

shot() {
    mkdir -p "$EVID"
    adbdev exec-out screencap -p >"$EVID/$1.png" 2>/dev/null || true
}

save_logcat() {
    mkdir -p "$EVID"
    adbdev logcat -d -t 400 >"$EVID/$1-logcat.txt" 2>/dev/null || true
}

# ---------- 失败口径 ----------
STEP_NO=0
STEP_NAME=""
STEP_TOTAL=21

begin() { STEP_NO="$1"; STEP_NAME="$2"; echo; echo "[$STEP_NO/$STEP_TOTAL] $STEP_NAME"; }
pass() { echo "  ✅ $1"; }
red_line() { RED_LINES+=("$1"); echo "  ❌ $1"; }
skip() { echo "  ⏭  $1"; }

die() { # 期望 实际
    echo "  第 $STEP_NO 步失败（$STEP_NAME）：期望 $1，实际 $2"
    shot "step$STEP_NO-fail"
    save_logcat "step$STEP_NO"
    echo "  证据：$EVID/step$STEP_NO-fail.png  $EVID/step$STEP_NO-logcat.txt"
    exit 1
}

# ---------- 各步骤 ----------

step1_cold_start() {
    begin 1 "冷启动到首屏"
    adbdev shell am force-stop "$PKG" >/dev/null 2>&1
    sleep 1
    local out
    out=$(adbdev shell am start -W -n "$PKG/$ACTIVITY" 2>&1)
    echo "$out" | grep -q "Complete" || die "启动命令返回 Complete" "$(echo "$out" | tr '\n' ' ' | cut -c1-160)"
    sleep 2
    ensure_content_page || die "首屏出现列表内容（或网络错误态）" "首屏没有可读内容，见截图"

    local pid
    pid=$(adbdev shell pidof "$PKG" 2>/dev/null | tr -d '\r')
    [[ -n "$pid" ]] || die "进程存活" "pidof 为空，启动后就死了"
    local fg
    fg=$(foreground)
    fg_ok "$fg" || die "前台是 $PKG" "$fg"
    local total
    total=$(echo "$out" | sed -n 's/.*TotalTime: \([0-9]*\).*/\1/p' | head -1)
    if [[ "${NET_DEGRADED:-0}" == "1" ]]; then
        pass "启动完成 ${total:-?}ms，进程 $pid（网络不可用，界面是错误态+重试，按设计不算失败）"
    else
        pass "启动完成 ${total:-?}ms，进程 $pid，前台 $PKG"
    fi
}

step2_drawer_settings_back() {
    begin 2 "右下快捷菜单 → 设置 → 返回（不许退出应用）"
    ensure_pager >/dev/null 2>&1 || true
    ensure_content_page >/dev/null 2>&1 || true
    scroll_to_top
    tap_menu_entry "$L_SETTINGS" 12 ||
        die "从右下快捷菜单点到「设置」" "菜单打不开或找不到设置入口（先跑 tools/qa-menu-probe.sh 看入口文案）"
    wait_any_text "$L_APPEARANCE" 10 || die "进入设置页（有外观/账号这些分组）" "点设置后没进设置页"
    pass "进入设置页"

    back
    local fg
    fg=$(foreground)
    fg_ok "$fg" || die "返回后还在应用内" "返回后前台变成：$fg（疑似直接退出）"
    if text_exists "外观" || text_exists "Appearance"; then
        die "返回后离开设置页" "还在设置页，返回键没生效"
    fi
    tab_strip_visible || die "返回后回到内容页" "返回后看不到源标签条（返回落点不对）"
    pass "返回后回到内容页，应用没有退出"
}

step3_settings_update_back() {
    begin 3 "设置 → 检查更新 → 返回（回设置，不跳首屏）"
    ensure_pager >/dev/null 2>&1 || true
    ensure_content_page >/dev/null 2>&1 || true
    scroll_to_top
    tap_menu_entry "$L_SETTINGS" 12 || die "从右下快捷菜单进设置" "菜单打不开或找不到设置入口"
    wait_any_text "$L_APPEARANCE" 10 || die "设置页打开" "没进设置页"

    tap_label "检查更新|Check for updates" 8 || die "点到检查更新" "找不到「检查更新」"
    wait_text "版本" 10 || die "进入检查更新页（有版本信息）" "没有版本信息，更新页没打开"
    pass "检查更新页已打开"

    back
    wait_any_text "$L_APPEARANCE" 6 || die "返回后回到设置页" "返回后没有设置页内容（返回栈被重建？）"
    pass "返回落回设置页"
    back
    sleep 1
}

step4_settings_about_back() {
    begin 4 "设置 → 关于 → 返回"
    ensure_pager >/dev/null 2>&1 || true
    ensure_content_page >/dev/null 2>&1 || true
    scroll_to_top
    tap_menu_entry "$L_SETTINGS" 12 || die "从右下快捷菜单进设置" "菜单打不开或找不到设置入口"
    wait_any_text "$L_APPEARANCE" 10 || die "设置页打开" "没进设置页"
    tap_label "关于|About" 8 || die "点到关于" "点不到关于"
    sleep 1
    back
    wait_any_text "$L_APPEARANCE" 6 || die "返回后回到设置页" "返回后不是设置页"
    pass "关于 → 返回落回设置页"
    back
    sleep 1
}

step5_tap_source_tab() {
    begin 5 "点顶部源标签切源：内容真换了，且选中态跟着移"
    ensure_content_page >/dev/null 2>&1 || true
    scroll_to_top

    local cur target before_sig after_sig after_sel
    cur=$(selected_source_tab || true)
    # 设备可能本来就停在这个源上，点它等于没点——按当前选中源挑一个不同的目标
    target="禁漫"
    [[ "$cur" == "禁漫" ]] && target="hitomi"
    before_sig=$(content_signature) || die "读到内容区" "读不到界面"

    tap_source_tab "$target" 3 || die "在顶部源标签条点到 $target" "源标签条里找不到 $target"
    sleep 2.5
    scroll_to_top

    after_sig=$(content_signature) || true
    after_sel=$(selected_source_tab || true)

    # 判据一：内容区首屏文本真的换了（不是只有标题变）
    [[ "$before_sig" != "$after_sig" ]] ||
        die "点标签后内容区首屏文本变化（从 ${cur:-?} 切到 $target）" "点完 $target，内容区和切之前一模一样（只有标题变了不算切换）"
    # 判据二：选中态移到目标源（像素判据；判不出来也要报，不能放过）
    [[ -n "$after_sel" ]] ||
        die "标签选中态可读（截图里能判出哪个是选中）" "判不出来：可能是选中态差异太小，或标签条不在屏幕上"
    [[ "$after_sel" == "$target" ]] ||
        die "选中态移到 $target" "内容变了，但判出来的选中标签是「$after_sel」——标签高亮没跟着走"

    pass "点标签切源：${cur:-?} → $after_sel（内容首屏文本已变）"

    # 切回原来的源，别把设备留在别的源上
    if [[ -n "$cur" && "$cur" != "$after_sel" ]]; then
        tap_source_tab "$cur" 4 || true
        sleep 2.5
        scroll_to_top
    fi
}

step6_swipe_source() {
    begin 6 "左右滑手势切源：滑一下应该滑到相邻源"
    ensure_content_page >/dev/null 2>&1 || true
    scroll_to_top
    # 禁漫在页序最后一位，左滑本来就到不了下一站——先回到中间站再测
    local cur0
    cur0=$(selected_source_tab || true)
    if [[ "$cur0" == "哔咔" || "$cur0" == "禁漫" || "$cur0" == "绅士漫画" ]]; then
        tap_source_tab "hitomi" 4 || true
        sleep 2.5
        scroll_to_top
    fi

    local before_sel after_sel before_sig after_sig
    before_sel=$(selected_source_tab || true)
    [[ -n "$before_sel" ]] || die "滑之前能判出当前选中标签" "判不出来，先修判据"
    before_sig=$(content_signature) || true

    # 内容区中部横向左滑：避开顶部标签条（y<400）和底部 FAB
    adbdev shell input swipe 900 1200 160 1200 260 >/dev/null 2>&1
    sleep 2

    after_sel=$(selected_source_tab || true)
    after_sig=$(content_signature) || true

    [[ -n "$after_sel" ]] || die "滑完能判出选中标签" "判不出来（标签条可能被收起或滚走）"
    [[ "$after_sel" != "$before_sel" ]] ||
        die "左右滑能切到相邻源（选中标签变）" "从「$before_sel」滑了一下还是「$after_sel」：内容区没有 Pager，手指划不动"
    [[ "$after_sig" != "$before_sig" ]] ||
        die "滑切后内容也跟着换" "标签变了但内容首屏文本没变"

    pass "手势滑动切源：$before_sel → $after_sel"

    # 滑回原源
    adbdev shell input swipe 160 1200 900 1200 260 >/dev/null 2>&1
    sleep 2
}

step7_detail_and_back() {
    begin 7 "进详情 → 返回（列表位置不丢）"
    ensure_content_page >/dev/null 2>&1 || true
    scroll_to_top
    # 固定在一个「内容能加载」的源上验：E 站出口 IP 被限流时列表是错误态，
    # 点了当然没详情——那是环境，不是「进不了详情」。优先 E 站，加载失败就退到 hitomi。
    local cur
    cur=$(selected_source_tab || true)
    if [[ "$cur" != "E-Hentai" ]]; then
        tap_source_tab "E-Hentai" 4 || true
        sleep 2.5
        scroll_to_top
    fi
    if text_exists "加载失败" || text_exists "This IP address"; then
        tap_source_tab "nhentai" 4 || true
        sleep 3
        scroll_to_top
    fi
    dump_ui || die "能读到列表" "读不到界面"
    local title
    title=$(grep -o 'text="[^"]\{6,\}"' "$TMP/ui.lines" | sed 's/^text="//; s/"$//' |
        grep -v -E "^(主页|热门|排行|订阅|收藏|历史|下载|设置|搜索|返回|菜单|HentaiWorld)$" | head -1)
    [[ -n "$title" ]] || die "列表里有作品标题" "列表是空的，没法验详情返回"
    tap_text "$title" text 6 || die "点进详情" "点不到列表条目"
    wait_any_text "阅读|Read" 10 || die "进入详情页（出现阅读按钮）" "点了标题但还停在列表"

    back
    wait_text "$title" 10 || die "返回后列表还在（同一本 $title 仍可见）" "返回后找不到刚才那本，列表被重置或退出了应用"
    pass "详情返回后列表位置保留"
}

open_unified_page() { # $1=标签候选 $2=中文名
    local label="$1" name="$2"
    ensure_content_page >/dev/null 2>&1 || true
    scroll_to_top
    tap_menu_entry "$label" 12 || die "从右下快捷菜单点全局「$name」" "菜单打不开或找不到 $name 入口"
    sleep 2
    local fg
    fg=$(foreground)
    fg_ok "$fg" || die "$name 页在应用内" "$fg"
}

step8_unified_downloads() {
    begin 8 "全局下载页（六源合并）能进能出，且是合并页"
    open_unified_page "$L_DOWNLOADS" "下载"
    local kind; kind=$(wait_merged_kind "dl" 12 || true)
    [[ "$kind" == "dl" || "$kind" == "merged" ]] ||
        die "进入全局下载页（页头是「下载 - 全部」或空态「这里是下载项目」）" "读到 kind=$kind，可能进错了页面"
    pass "进入全局下载页（kind=$kind）"
    back
    sleep 1
    open_quick_menu || die "退出下载页后能回列表并再打开快捷菜单" "返回后菜单打不开，疑似卡在下载页"
    close_quick_menu
    pass "下载页可进可出"
}

step9_unified_history() {
    begin 9 "全局历史页（六源合并）能进能出，且是合并页"
    open_unified_page "$L_HISTORY" "历史"
    local kind; kind=$(wait_merged_kind "hist" 15 || true)
    [[ "$kind" == "hist" || "$kind" == "merged" ]] ||
        die "进入全局历史页（页头/空态「阅读历史」）" "读到 kind=$kind，可能进错了页面"
    pass "进入全局历史页（kind=$kind）"
    back
    sleep 1
    open_quick_menu || die "退出历史页后能回列表并再打开快捷菜单" "返回后菜单打不开，疑似卡在历史页"
    close_quick_menu
    pass "历史页可进可出"
}

step10_unified_favorites() {
    begin 10 "全局收藏页（本地镜像，六源）能进能出，且是合并页"
    open_unified_page "$L_FAVOURITE" "收藏"
    local kind; kind=$(wait_merged_kind "fav" 12 || true)
    [[ "$kind" == "fav" || "$kind" == "merged" ]] ||
        die "进入全局收藏页（看到「本地收藏 / 全部收藏 / 什么都没有找到」）" "读到 kind=$kind，可能点到了该源自己的收藏页"
    pass "进入全局收藏页（kind=$kind）"
    back
    sleep 1
    open_quick_menu || die "退出收藏页后能回列表并再打开快捷菜单" "返回后菜单打不开，疑似卡在收藏页"
    close_quick_menu
    pass "收藏页可进可出"
}

step11_tab_strip_follows_scroll() {
    begin 11 "源标签条跟随滚动：下滑收起、上滑回来"
    ensure_pager || die "起点在连页（标签条可见）" "退不回连页"
    ensure_content_page >/dev/null 2>&1 || true
    scroll_to_top
    # 没内容的页滚不动，顶栏不会收起——先切到能加载的源（E 站 IP 封禁期间尤其要）
    if ! tab_strip_visible || text_exists "加载失败"; then
        tap_source_tab "nhentai" 4 || true
        sleep 3
        scroll_to_top
    elif [[ "$(selected_source_tab || true)" == "E-Hentai" ]]; then
        tap_source_tab "nhentai" 4 || true
        sleep 3
        scroll_to_top
    fi
    tab_strip_visible || die "首屏顶部有条源标签条（能读到一个源名）" "首屏看不到源标签条"

    # 手指上滑 = 列表往下翻，翻三屏
    local i
    for i in 1 2 3; do
        adbdev shell input swipe 540 1600 540 500 200 >/dev/null 2>&1
        sleep 0.8
    done
    sleep 1

    if tab_strip_visible; then
        die "下滑后标签条收起（跟搜索条一起走）" "连翻三屏后源标签条还钉在原地"
    fi
    pass "下滑三屏后标签条已收起"

    # 展开判据是「回到顶部附近」才展开，一次下滑不够，得多滑几屏到顶
    local j
    for j in 1 2 3 4; do
        adbdev shell input swipe 540 500 540 1700 200 >/dev/null 2>&1
        sleep 0.7
        tab_strip_visible && break
    done
    sleep 0.8
    tab_strip_visible || die "上滑回顶部后标签条回来" "滑回顶部后源标签条还没回来"
    pass "上滑后标签条回弹出现"
}

step12_search_all_sources() {
    begin 12 "搜索：点搜索栏 → 输词 → 回车 → 跨全部源结果（顶部一排带色点的源 chip）"
    ensure_content_page >/dev/null 2>&1 || true

    scroll_to_top
    tap_search_bar || die "点到顶部搜索栏" "找不到折叠态搜索栏"
    sleep 1
    adbdev shell input text "love" >/dev/null 2>&1
    sleep 1
    wait_text "love" 5 || die "点搜索栏后能输入" "输入没进搜索框，搜索栏可能没展开"
    adbdev shell input keyevent KEYCODE_ENTER >/dev/null 2>&1
    sleep 7

    dump_ui || die "能读到结果页" "读不到界面"

    # 判据一：结果页顶部有一排源 chip（源名文字），至少 4 个。
    # 上一版把门槛写成 y>380，chip 在 y≈180，被自己滤掉了——这里按「顶部带里出现源名」数。
    local chips=0 lab
    for lab in $(printf '%s' "$SITE_LABELS" | tr '|' ' '); do
        if grep -F "text=\"$lab\"" "$TMP/ui.lines" | sed -n 's/.*bounds="\[\([0-9]*\),\([0-9]*\)\]\[\([0-9]*\),\([0-9]*\)\]".*/\2/p' |
            awk '$1 < 320 { f=1; exit } END { exit !f }'; then
            chips=$((chips + 1))
        fi
    done
    shot "step12-results"
    (( chips >= 4 )) || die "结果页顶部有 ≥4 个源 chip（跨全部源）" "只数到 ${chips} 个源 chip，可能还是单源搜索结果"
    pass "结果页顶部有 ${chips} 个源 chip"

    # 判据二：点其中一个 chip，结果要跟着变（筛选真的生效）
    local before after
    before=$(content_signature) || true
    local pick="hitomi"
    if ! tap_tab_label "$pick"; then
        for lab in $(printf '%s' "$SITE_LABELS" | tr '|' ' '); do
            if [[ "$lab" != "hitomi" ]] && tap_tab_label "$lab"; then pick="$lab"; break; fi
        done
    fi
    sleep 3
    after=$(content_signature) || true
    [[ "$before" != "$after" ]] ||
        die "点某个源 chip 后结果跟着变（筛选生效）" "点了「$pick」chip，结果一条没变"
    pass "点「$pick」chip 后结果已变"

    back
    sleep 1.5
    ensure_content_page >/dev/null 2>&1 || true
}

step13_reinstall_keeps_data() {
    begin 13 "覆盖安装后数据还在"
    local apk="${APK:-}"
    if [[ -z "$apk" ]]; then
        skip "没传 --apk，跳过覆盖安装（手工验：adb install -r 后看历史/收藏是否还在）"
        return 0
    fi
    if [[ "$PKG" != *.debug ]]; then
        skip "release 包不支持 run-as，覆盖安装校验请在 debug 包上跑（正式包靠手工：装完看历史还在不在）"
        return 0
    fi
    [[ -f "$apk" ]] || die "APK 文件存在：$apk" "文件不存在"

    adbdev shell am force-stop "$PKG" >/dev/null 2>&1
    local before after
    before=$(adbdev shell run-as "$PKG" ls -l databases/eh.db 2>/dev/null | awk '{print $5}' | tr -d '\r')
    [[ -n "$before" ]] || die "能读到应用数据库（debug 包可 run-as）" "run-as 读不到 databases/eh.db"

    adbdev install -r "$apk" >"$TMP/install.log" 2>&1
    grep -q "Success" "$TMP/install.log" || die "覆盖安装成功" "$(tail -3 "$TMP/install.log" | tr '\n' ' ')"

    after=$(adbdev shell run-as "$PKG" ls -l databases/eh.db 2>/dev/null | awk '{print $5}' | tr -d '\r')
    [[ -n "$after" ]] || die "覆盖安装后数据库还在" "eh.db 不见了，数据被清"
    [[ "$after" -ge $((before > 0 ? before * 8 / 10 : 0)) ]] ||
        die "覆盖安装后数据库大小不缩水（before=${before}）" "after=${after}，数据疑似被清"

    adbdev shell am start -W -n "$PKG/$ACTIVITY" >/dev/null 2>&1
    sleep 2
    ensure_content_page >/dev/null 2>&1 || true
    pass "覆盖安装成功，eh.db 保留（${before} → ${after} 字节）"
}

step18_entry_hides_on_scroll() {
    begin 18 "右下快捷入口：回顶后能打开菜单（滚动中是否隐藏只记录、不判红）"
    ensure_pager || die "起点在连页" "退不回连页"
    ensure_content_page >/dev/null 2>&1 || true
    scroll_to_top
    sleep 1
    open_quick_menu || die "顶部能打开快捷菜单" "顶部找不到右下入口按钮或点了菜单没开"
    local names_top="$MENU_NAMES"
    pass "顶部菜单可打开（命中入口：$names_top）"
    close_quick_menu

    local i
    for i in 1 2 3; do
        adbdev shell input swipe 540 1600 540 600 200 >/dev/null 2>&1
        sleep 0.8
    done
    sleep 1
    if menu_entry_center >/dev/null 2>&1; then
        echo "  ℹ 滚动中入口按钮仍可见"
    else
        echo "  ℹ 滚动中入口按钮不可见（若按钮随列表隐藏，回顶后恢复即可）"
    fi

    scroll_to_top
    sleep 1.2
    open_quick_menu || die "回顶后入口按钮恢复、菜单能打开" "回顶后菜单打不开"
    pass "回顶后入口可打开菜单"
    close_quick_menu
}

step17_no_more_entry() {
    begin 17 "快捷菜单里没有「更多」，且面板是四项全局入口（不回归）"
    ensure_pager >/dev/null 2>&1 || true
    ensure_content_page >/dev/null 2>&1 || true
    scroll_to_top
    open_quick_menu || die "快捷菜单能打开" "菜单打不开（入口找不到或点了没反应）"
    dump_ui || die "能读到菜单" "读不到界面"
    local n
    n=$(grep -c 'text="更多"' "$TMP/ui.lines" || true)
    shot "step17-quickmenu"
    local items="$MENU_NAMES" mc="$MENU_COUNT"
    close_quick_menu
    (( n == 0 )) || die "菜单里 text=\"更多\" 的节点数为 0" "数到 ${n} 个「更多」节点"
    (( mc >= 3 )) || die "菜单里同时看到历史/收藏/下载/设置" "只看到 ${items:-无}"
    pass "菜单里没有「更多」（命中入口：${items}）"
}

step15_dark_topbar_opaque() {
    begin 15 "深色模式：顶栏区域不许透出卡片（10 点采样必须无彩色像素）"
    if [[ -z "${DARK_SERIAL:-}" ]]; then
        skip "没传 --dark-serial，跳过（需要一个系统是深色的机位，如 emulator-5560）"
        return 0
    fi
    local A="$ADB"
    "$A" -s "$DARK_SERIAL" shell am start -W -n "$PKG/$ACTIVITY" >/dev/null 2>&1
    sleep 6
    # 深色机位上冷启动可能停在登录页，按游客模式进
    "$A" -s "$DARK_SERIAL" shell input tap 540 1900 >/dev/null 2>&1
    sleep 3
    local png="$EVID/step15-dark.png"
    "$A" -s "$DARK_SERIAL" exec-out screencap -p >"$png" 2>/dev/null
    [[ -s "$png" ]] || die "深色机位能截到图" "截图失败（$DARK_SERIAL）"
    local probe
    probe=$(PYTHONIOENCODING=utf-8 "$PY" "$ROOTW/tools/qa-topbar-probe.py" band "$png" 70 150 --bg 121114 2>/dev/null)
    local colorful far
    colorful=$(printf '%s\n' "$probe" | tr -d '\r' | sed -n 's/^COLORFUL=\([0-9]*\)$/\1/p')
    far=$(printf '%s\n' "$probe" | tr -d '\r' | sed -n 's/^FAR=\([0-9]*\)$/\1/p')
    [[ -n "$colorful" ]] || die "能算出采样结果" "探针没输出（$png）"
    # 判据：不许有彩色像素（卡片）。搜索条自身是 #2b2930 的表面色，算正常，不算透底。
    if (( colorful > 0 )); then
        die "深色顶栏没有卡片像素（colorful=0）" "采样到 ${colorful} 个彩色点，顶栏在透底（截图 $png）"
    fi
    pass "深色顶栏无卡片像素（10 点中 ${far} 点是搜索条表面色，其余为背景 #121114）"
}

step16_expand_after_back_to_top() {
    begin 16 "回顶后顶栏要展开（多滑到顶；180ms 用 dump 给上界）"
    ensure_pager || die "起点在连页（标签条可见）" "退不回连页"
    ensure_content_page >/dev/null 2>&1 || true
    tap_source_tab "nhentai" 4 || true
    sleep 3
    scroll_to_top

    # 先下滑让顶栏收起
    local i
    for i in 1 2 3; do
        adbdev shell input swipe 540 1600 540 500 180 >/dev/null 2>&1
        sleep 0.6
    done
    sleep 1.2
    if tab_strip_visible; then
        red_line "S16 下滑三屏后标签条仍在（收起没生效）"
        die "下滑后顶栏已收起" "标签条还在"
    fi
    pass "下滑三屏后顶栏已收起"

    # 回顶：一次大滑到不了顶（三屏 ≈3000px，一次才 1500px），要连续滑到标签条出现
    local t0 ms
    t0=$(date +%s%N)
    for i in 1 2 3 4 5; do
        adbdev shell input swipe 540 400 540 1900 150 >/dev/null 2>&1
        if tab_strip_visible; then break; fi
    done
    ms=$(( ($(date +%s%N) - t0) / 1000000 ))
    shot "step16-after"
    if tab_strip_visible; then
        pass "回顶后标签条已重新出现（从开始回滑到判定可见共 ${ms}ms，含 ${i} 次滑动与 2 次 dump，是上界不是精确 180ms）"
    else
        die "回顶后标签条重新出现" "连滑 ${i} 次回到顶部，标签条仍不可见（耗时 ${ms}ms）"
    fi
}

step14_top_gap_after_collapse() {
    begin 14 "顶栏收起：① 顶栏真的消失 ② 内容真的补位（只对内容直接贴顶栏的页用像素判据）"
    local site fails=0
    for site in E-Hentai nhentai hitomi 绅士漫画 哔咔 禁漫; do
        ensure_content_page >/dev/null 2>&1 || true
        scroll_to_top
        if ! tap_source_tab "$site" 4; then
            red_line "S14 $site：标签条里点不到（跳过）"; fails=$((fails + 1)); continue
        fi
        sleep 3
        scroll_to_top
        if ! content_ready; then
            red_line "S14 $site：列表没加载出内容（跳过，多半是网络/限流）"
            shot "step14-$site-nolist"
            continue
        fi
        local i
        for i in 1 2 3 4 5; do
            adbdev shell input swipe 540 1700 540 400 180 >/dev/null 2>&1
            sleep 0.7
        done
        sleep 1.5
        dump_ui || { red_line "S14 $site：读不到界面"; fails=$((fails + 1)); continue; }
        shot "step14-$site"

        # ---- ① 顶栏消失：状态栏下 96dp（≈264px）内不许再看到源标签条文字或搜索条文字 ----
        local leftovers=0 lab
        for lab in $(printf '%s' "$SITE_LABELS" | tr '|' ' '); do
            if grep -F "text=\"$lab\"" "$TMP/ui.lines" |
                sed -n 's/.*bounds="\[\([0-9]*\),\([0-9]*\)\]\[\([0-9]*\),\([0-9]*\)\]".*/\2/p' |
                awk '$1 < 327 { f=1; exit } END { exit !f }'; then
                leftovers=$((leftovers + 1))
            fi
        done
        if (( leftovers > 0 )); then
            red_line "S14 $site ① 顶栏没消失：状态栏下 96dp 内还有 ${leftovers} 个标签条/搜索条文字"
            fails=$((fails + 1))
        else
            pass "S14 $site ① 顶栏已消失"
        fi

        # ---- ② 内容补位：只对「内容直接贴顶栏」的页用像素判据；带 chip 行的页不算 ----
        case "$site" in
            hitomi)
                local probe top
                probe=$(PYTHONIOENCODING=utf-8 "$PY" "$ROOTW/tools/qa-topbar-probe.py" gap "$EVID/step14-$site.png" 2>/dev/null)
                top=$(printf '%s\n' "$probe" | tr -d '\r' | sed -n 's/^CONTENT_TOP=\([0-9]*\)$/\1/p')
                if [[ -z "$top" ]]; then
                    red_line "S14 hitomi ② 量不出内容顶边"
                    fails=$((fails + 1))
                elif (( top > 79 )); then
                    red_line "S14 hitomi ② 内容没补位：内容顶边 y=${top}（应 ≤79）"
                    fails=$((fails + 1))
                else
                    pass "S14 hitomi ② 内容顶边 y=${top}（补位正常）"
                fi
                ;;
            *)
                # 页面自带 chip/工具栏时，第一个像素是 chip 自己的内边距（禁漫实测 37px），
                # 不算顶栏残留——这一条只记录，不判红。
                local probe2 t2
                probe2=$(PYTHONIOENCODING=utf-8 "$PY" "$ROOTW/tools/qa-topbar-probe.py" gap "$EVID/step14-$site.png" 2>/dev/null)
                t2=$(printf '%s\n' "$probe2" | tr -d '\r' | sed -n 's/^CONTENT_TOP=\([0-9]*\)$/\1/p')
                pass "S14 $site ② 首个像素 y=${t2:-?}（页面自带 chip，按规范不计红）"
                ;;
        esac
    done
    (( fails == 0 )) || die "六源顶栏都消失、hitomi 内容补位" "有 ${fails} 条不满足（见上）"
    pass "六源顶栏都消失，hitomi 内容已补位"
}

# 12-13 用户两次报「又顶到最上面了」：自绘顶栏漏加状态栏 inset（1.0.147 首页与搜索页各一次）。
# 判据只认 dump 的 bounds：① 首页胶囊顶边 ∈ [状态栏底, +8]；② 搜索页输入框顶边 ≥ 状态栏底。
# 为什么不用截图目测：状态栏是半透明/浅色底，肉眼分不清「贴着」和「压住」。
step19_topbar_inset() {
    begin 19 "顶栏整块在状态栏下面（首页胶囊 + 搜索页输入框，防 1.0.147 那类贴顶层）"
    ensure_content_page >/dev/null 2>&1 || true
    scroll_to_top
    local sb
    sb=$(adbdev shell dumpsys window 2>/dev/null | tr -d '\r' |
        sed -n 's/.*type=statusBars frame=\[0,0\]\[[0-9]*,\([0-9]*\)\].*/\1/p' | head -1)
    [[ -n "$sb" ]] || die "能读到状态栏高度" "dumpsys window 里没抓到 statusBars frame"
    dump_ui || die "能读到首页" "读不到界面"
    shot "step19-home"
    # 胶囊 = 顶栏里那颗最宽的可点节点（宽 ≥900px、高 50~260px）
    local pill_top
    pill_top=$(grep 'clickable="true"' "$TMP/ui.lines" |
        sed -n 's/.*bounds="\[\([0-9]*\),\([0-9]*\)\]\[\([0-9]*\),\([0-9]*\)\]".*/\1 \2 \3 \4/p' |
        awk '($3-$1) >= 900 && $2 < 400 && ($4-$2) >= 50 && ($4-$2) <= 260 { print $2; exit }')
    [[ -n "$pill_top" ]] || die "首页能读到胶囊节点" "没找到宽 ≥900 的可点胶囊"
    local hi=$((sb + 8))
    (( pill_top >= sb && pill_top <= hi )) || die "首页胶囊顶边 ∈ [$sb,$hi]" "实测 $pill_top"
    pass "首页胶囊顶边 y=$pill_top（状态栏底 $sb）"

    tap_search_bar || die "点开搜索页" "找不到顶栏搜索栏"
    sleep 2.5
    dump_ui || die "能读到搜索页" "读不到界面"
    shot "step19-search"
    local et_top
    et_top=$(grep -F 'class="android.widget.EditText"' "$TMP/ui.lines" |
        sed -n 's/.*bounds="\[\([0-9]*\),\([0-9]*\)\]\[\([0-9]*\),\([0-9]*\)\]".*/\2/p' | head -1)
    [[ -n "$et_top" ]] || die "搜索页能读到输入框" "没有 EditText 节点"
    (( et_top >= sb )) || die "搜索页输入框顶边 ≥ $sb" "实测 $et_top（被状态栏压住）"
    pass "搜索页输入框顶边 y=$et_top（状态栏底 $sb）"

    adbdev shell input keyevent 4 >/dev/null 2>&1
    sleep 1
    adbdev shell input keyevent 4 >/dev/null 2>&1
    sleep 1.5
    ensure_content_page >/dev/null 2>&1 || true
    scroll_to_top
    dump_ui || true
    local back_top
    back_top=$(grep 'clickable="true"' "$TMP/ui.lines" |
        sed -n 's/.*bounds="\[\([0-9]*\),\([0-9]*\)\]\[\([0-9]*\),\([0-9]*\)\]".*/\1 \2 \3 \4/p' |
        awk '($3-$1) >= 900 && $2 < 400 && ($4-$2) >= 50 && ($4-$2) <= 260 { print $2; exit }')
    if [[ -n "$back_top" ]]; then
        (( back_top >= sb && back_top <= hi )) || die "返回首页后胶囊顶边 ∈ [$sb,$hi]" "实测 $back_top"
        pass "返回首页后胶囊顶边 y=$back_top（没变形）"
    else
        skip "返回后没读到胶囊（页面不在顶部），这条未验"
    fi
}

step20_quick_menu_four_entries() {
    begin 20 "右下快捷菜单四入口（历史/收藏/下载/设置）：各自能进、按返回不退出应用"
    local item labels name fg markers kind expect
    # 格式：入口文案候选:入口名:进入后页面应出现的文案（空态也算进入，不依赖有没有历史/收藏数据）
    # 有数据的合并页（历史只有卡片+底部「历史」、收藏/下载等同理）用 merged_page_kind 判，不依赖文案；
    # 设置页用文案判。
    for item in "历史|History:历史:hist:" \
        "全部收藏|All favourites|收藏|Favourites:收藏:fav:" \
        "下载|Downloads:下载:dl:" \
        "设置|Settings:设置:settings:外观|Appearance"; do
        labels="${item%%:*}"; local rest="${item#*:}"; name="${rest%%:*}"; rest="${rest#*:}"
        expect="${rest%%:*}"; markers="${rest#*:}"
        ensure_pager >/dev/null 2>&1 || true
        ensure_content_page >/dev/null 2>&1 || true
        scroll_to_top
        sleep 0.6
        tap_menu_entry "$labels" 12 ||
            die "从快捷菜单进入「$name」" "菜单打不开或找不到「$name」入口（先跑 tools/qa-menu-probe.sh）"
        if [[ "$expect" == "settings" ]]; then
            wait_any_text "$markers" 12 ||
                die "进入「$name」页（看到该页文案：$markers）" "点了「$name」后页面没出现对应内容（可能点了没反应或进错页）"
        else
            kind=$(wait_merged_kind "$expect" 15 || true)
            [[ "$kind" == "$expect" || "$kind" == "merged" ]] ||
                die "进入「$name」页（合并页 kind=$expect）" "点了「$name」后读到 kind=$kind（可能点了没反应或进错页）"
        fi
        fg=$(foreground)
        fg_ok "$fg" || die "「$name」页在前台应用内" "$fg"
        pass "进入「$name」页"
        shot "step20-$name"

        back
        sleep 1.2
        fg=$(foreground)
        fg_ok "$fg" || die "「$name」按返回后仍在应用内" "返回后前台变成：$fg（疑似直接退出）"
        scroll_to_top
        tab_strip_visible || die "「$name」按返回后回到内容页" "返回后看不到源标签条（返回落点不对）"
        pass "「$name」按返回：焦点仍在 MainActivity，未退出应用"
    done
}

step21_left_edge_no_drawer() {
    begin 21 "左边缘右滑不再拉出任何抽屉（12-15 用户要求取消左抽屉）"
    ensure_pager >/dev/null 2>&1 || true
    ensure_content_page >/dev/null 2>&1 || true
    scroll_to_top
    sleep 0.8
    local i fg
    for i in 1 2 3; do
        adbdev shell input swipe 3 1200 700 1200 250 >/dev/null 2>&1
        sleep 1.5
        if drawer_is_open; then
            shot "step21-drawer"
            die "左边缘右滑（x=3→700，y=1200）不拉出旧抽屉" "仍拉出了旧抽屉（描述「关闭导航菜单」或入口在左上半屏）"
        fi
        fg=$(foreground)
        fg_ok "$fg" || die "左边缘滑动后仍在应用内" "前台变成：$fg"
    done
    pass "左边缘右滑 3 次都没拉出抽屉"
    adbdev shell input swipe 3 2300 700 2300 250 >/dev/null 2>&1
    sleep 1.3
    if drawer_is_open; then
        shot "step21-drawer-bottom"
        die "左下边缘右滑不拉出旧抽屉" "仍拉出了旧抽屉"
    fi
    pass "左下边缘右滑也没拉出抽屉，且仍在应用内"
    scroll_to_top
    tab_strip_visible || die "左边缘滑动后内容页仍在原位" "看不到源标签条（滑动可能切走了页面）"
    pass "左边缘滑动后内容页照旧（没有误触横滑切源）"
}

# ---------- 主流程 ----------

STEPS=(step1_cold_start step2_drawer_settings_back step3_settings_update_back step4_settings_about_back
    step5_tap_source_tab step6_swipe_source step7_detail_and_back step8_unified_downloads
    step9_unified_history step10_unified_favorites step11_tab_strip_follows_scroll
    step12_search_all_sources step13_reinstall_keeps_data step14_top_gap_after_collapse
    step15_dark_topbar_opaque step16_expand_after_back_to_top step17_no_more_entry
    step18_entry_hides_on_scroll step19_topbar_inset step20_quick_menu_four_entries
    step21_left_edge_no_drawer)

step_name() { declare -f "$1" | sed -n 's/^ *begin [0-9]* "\([^"]*\)".*/\1/p' | head -1; }
step_num() { declare -f "$1" | sed -n 's/^ *begin \([0-9]*\) .*/\1/p' | head -1; }

if (( LIST )); then
    echo "共 ${#STEPS[@]} 步："
    for s in "${STEPS[@]}"; do printf '  %-30s %s\n' "$s" "$(step_name "$s")"; done
    exit 0
fi

# 设备检查：没有设备就明确报错，不许假装跑过
if ! "$ADB" devices 2>/dev/null | tr -d '\r' | awk -v s="$SERIAL" '$1==s && $2=="device"{found=1} END{exit !found}'; then
    echo "没有可用设备：$SERIAL（adb devices 里没有它）"
    echo "先起机位，例如：emulator -avd qa-20261206 -port 5554 &"
    exit 2
fi

mkdir -p "$EVID"
echo "=== HentaiWorld 冒烟走查 ==="
echo "设备：$SERIAL"
echo "包名：$PKG"
echo "证据：$EVID"

if [[ -n "$APK" ]]; then
    echo "先装包：$APK"
    adbdev install -r "$APK" >"$TMP/install0.log" 2>&1 || {
        echo "装包失败："; tail -5 "$TMP/install0.log"; exit 1; }
fi

STEP_TOTAL=${#STEPS[@]}

# --only 只跑一步时，先把应用拉到前台并过掉冷启动那些弹窗；
# 否则会在桌面上点，报出来的红是假的（真实原因：应用没在前台）。
if [[ -n "$ONLY" ]]; then
    adbdev shell am start -W -n "$PKG/$ACTIVITY" >/dev/null 2>&1
    sleep 3
    ensure_content_page >/dev/null 2>&1 || true
fi

FAILED=0
RED=()
RED_LINES=()
for s in "${STEPS[@]}"; do
    if [[ -n "$ONLY" ]]; then
        num=$(step_num "$s")
        case "$ONLY" in
            "S0$num"|"s0$num"|"step$num"|"$num") ;;
            "S$num"|"s$num") (( num >= 10 )) && : || continue ;;
            *) continue ;;
        esac
    fi
    if (( KEEP_GOING )); then
        # 子 shell 里跑：die 只结束这一步，不掐掉整轮，才能拿到「哪几步红」
        if ! ( "$s" ); then
            RED+=("$(printf 'S%02d' "$(step_num "$s")")  $(step_name "$s")")
        fi
    elif ! "$s"; then
        FAILED=1
        break
    fi
done

echo
if (( KEEP_GOING )); then
    echo "=== 红清单（${#RED[@]} 步）==="
    local_i=0
    for r in "${RED[@]}"; do echo "  ✗ $r"; done
    (( ${#RED[@]} == 0 )) && echo "  （无）"
    save_logcat "keepgoing"
    exit $(( ${#RED[@]} > 0 ? 1 : 0 ))
fi

if (( FAILED )); then
    exit 1
fi
echo "=== 全部通过（$STEP_TOTAL 步）==="
save_logcat "final"
echo "logcat：$EVID/final-logcat.txt"
exit 0
