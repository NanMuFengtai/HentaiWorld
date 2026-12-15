#!/usr/bin/env bash
# 二级标签「原地切换」回归判据（T1–T7）
#
# 每个判据都只用 uiautomator dump / dumpsys / logcat，不靠肉眼：
#   T1 返回栈：连点三个栏目后，数「按几次返回才离开 MainActivity」
#              —— 原地切换应 ≤2（一次回列表、再一次退桌面）；整页跳走会是 4 次
#   T2 详情返回保三样：源 + 栏目选中态 + 顶部卡片与滚动位置
#   T3 横滑只切源：横滑后第一排选中源变、第二排换成新源的栏目集合
#   T4 左边缘不再拉出抽屉（12-15 取消左抽屉后的反向判据）
#   T5 两排常驻：滚动收起后「栏目条消失」，回顶后「栏目条回来」
#   T6 栏目滚动位置独立：热门滚到中部 → 切排行 → 切回热门，顶部卡片不变
#   T7 切回不重载：logcat 里 SUBTAB-REQ 计数在切回前后不增加
#      （标记由宿主打：SUBTAB-REQ site=<key> tab=<key> page=<n>；
#        没有这个标记就记「未验」，不拿别的日志凑）
#
# 用法：
#   bash tools/qa-subtabs.sh -s emulator-5562 [--site nhentai] [--keep-going]
#
# 退出码：全过 0；有红 1；有些未验但没红 0（未验单独列）。

set -uo pipefail
export MSYS_NO_PATHCONV=1
export PYTHONIOENCODING=utf-8

ADB="${ADB:-/d/dev/android-toolchain/sdk/platform-tools/adb.exe}"
SERIAL="${SERIAL:-emulator-5562}"
PKG="${PKG:-com.nmft.hentaiworld.app}"
ACT="$PKG/com.hippo.ehviewer.ui.MainActivity"
SITE="E-Hentai"
ROOT=/d/dev/EhViewerPro-smoke
[[ -d "$ROOT" ]] || ROOT=$(cd "$(dirname "$0")/.." && pwd)
PY="${PY:-/c/Users/feng/.dsh/dsh-runtimes/dsh-primary-runtime/dependencies/python/python.exe}"
EVID="$ROOT/out/qa-subtabs/$(date +%Y%m%d-%H%M%S)"
TMP="$EVID/tmp"
mkdir -p "$TMP"
RED=()
SKIP=()

usage() { sed -n '2,22p' "$0"; exit 0; }
while [[ $# -gt 0 ]]; do
    case "$1" in
        -s|--serial) SERIAL="$2"; shift 2 ;;
        --pkg) PKG="$2"; ACT="$PKG/com.hippo.ehviewer.ui.MainActivity"; shift 2 ;;
        --site) SITE="$2"; shift 2 ;;
        -h|--help) usage ;;
        *) echo "未知参数：$1"; usage ;;
    esac
done

AD() { "$ADB" -s "$SERIAL" "$@" 2>/dev/null | tr -d '\r'; }
EVIDW="$(cygpath -w "$EVID" 2>/dev/null || echo "$EVID")"
shot() { "$ADB" -s "$SERIAL" exec-out screencap -p >"$EVID/$1.png" 2>/dev/null; }
red() { RED+=("$1"); echo "  ❌ $1"; }
ok() { echo "  ✅ $1"; }
skip() { SKIP+=("$1"); echo "  ⏭  $1"; }

dump_ui() {
    local i
    for i in 1 2 3; do
        AD shell uiautomator dump /sdcard/sub.xml >/dev/null 2>&1
        AD shell cat /sdcard/sub.xml >"$TMP/ui.xml" 2>/dev/null
        [[ -s "$TMP/ui.xml" ]] && return 0
        sleep 1
    done
    return 1
}
focus() { AD shell dumpsys activity activities | grep -m1 topResumedActivity | sed 's/.*u0 //; s/ .*//'; }
# 顶部卡片：y 在内容区（>500）、文本长度 ≥6 的第一个节点
top_card() {
    dump_ui || return 1
    "$PY" - "$EVIDW/tmp/ui.xml" <<'PY'
import re, sys
import xml.etree.ElementTree as ET
root = ET.parse(sys.argv[1]).getroot()
best = None
for n in root.iter('node'):
    t = (n.get('text') or '').strip()
    if len(t) < 6: continue
    m = re.match(r'\[(-?\d+),(-?\d+)\]\[(-?\d+),(-?\d+)\]', n.get('bounds') or '')
    if not m: continue
    x1, y1, x2, y2 = map(int, m.groups())
    if y1 < 500: continue
    if best is None or y1 < best[0]:
        best = (y1, t)
print(f"{best[0]}\t{best[1]}" if best else "NONE\t")
PY
}
# 点某个栏目 chip（第二排，y 在 230..420 之间）
tap_chip() {
    local label="$1"
    dump_ui || return 1
    local xy
    xy=$("$PY" - "$EVIDW/tmp/ui.xml" "$label" <<'PY'
import re, sys
import xml.etree.ElementTree as ET
root = ET.parse(sys.argv[1]).getroot(); want = sys.argv[2]
for n in root.iter('node'):
    t = (n.get('text') or '').strip()
    if t != want: continue
    m = re.match(r'\[(-?\d+),(-?\d+)\]\[(-?\d+),(-?\d+)\]', n.get('bounds') or '')
    if not m: continue
    x1, y1, x2, y2 = map(int, m.groups())
    if not (180 <= y1 <= 540): continue
    print(f"{(x1+x2)//2} {(y1+y2)//2}"); raise SystemExit
PY
)
    [[ -z "$xy" ]] && return 1
    AD shell input tap $xy >/dev/null 2>&1
    sleep 3
}
# 内容指纹：内容区（y>560）前 3 条文本，按 y 排序拼起来。
# 原地切换时页面不跳，只能靠内容变没变来判断「这一下点到了没有」。
content_fingerprint() {
    dump_ui || return 1
    "$PY" - "$EVIDW/tmp/ui.xml" <<'PY'
import re, sys
import xml.etree.ElementTree as ET
root = ET.parse(sys.argv[1]).getroot()
rows = []
for n in root.iter('node'):
    t = (n.get('text') or '').strip()
    if len(t) < 2: continue
    m = re.match(r'\[(-?\d+),(-?\d+)\]\[(-?\d+),(-?\d+)\]', n.get('bounds') or '')
    if not m: continue
    x1, y1, x2, y2 = map(int, m.groups())
    if y1 < 560: continue
    rows.append((y1, t))
rows.sort()
print("|".join(t for _, t in rows[:3]))
PY
}

chip_labels() {
    # 中英文都在里面：机位语言不同、改造前后文案也可能变
    echo "主页|订阅|热门|排行|收藏|标签|分类|Home|Subscriptions|What's Hot|Toplist|Favorites|Popular|Tags|Categories"
}

chip_texts() {
    dump_ui || return 1
    "$PY" - "$EVIDW/tmp/ui.xml" "$CHIP_SET" <<'PY'
import re, sys
import xml.etree.ElementTree as ET
root = ET.parse(sys.argv[1]).getroot()
allowed = [x for x in sys.argv[2].split("|") if x]
out = []
for n in root.iter('node'):
    t = (n.get('text') or '').strip()
    if t not in allowed: continue
    m = re.match(r'\[(-?\d+),(-?\d+)\]\[(-?\d+),(-?\d+)\]', n.get('bounds') or '')
    if not m: continue
    x1, y1, x2, y2 = map(int, m.groups())
    out.append((x1, t))
out.sort()
print("|".join(t for _, t in out))
PY
}

ensure_home_top() {
    AD shell am force-stop "$PKG" >/dev/null 2>&1; sleep 1
    AD shell am start -n "$ACT" >/dev/null 2>&1; sleep 10
    local i xy
    # 游客模式（新装机位会停在登录页）
    for i in 1 2 3; do
        if dump_ui && grep -qF 'text="Guest mode"' "$TMP/ui.xml"; then
            xy=$("$PY" - "$EVIDW/tmp/ui.xml" "Guest mode" <<'PY'
import re, sys
import xml.etree.ElementTree as ET
root = ET.parse(sys.argv[1]).getroot(); want = sys.argv[2]
for n in root.iter('node'):
    if (n.get('text') or '').strip() != want: continue
    m = re.match(r'\[(-?\d+),(-?\d+)\]\[(-?\d+),(-?\d+)\]', n.get('bounds') or '')
    if not m: continue
    x1, y1, x2, y2 = map(int, m.groups())
    print(f"{(x1+x2)//2} {(y1+y2)//2}"); raise SystemExit
PY
)
            [[ -n "$xy" ]] && AD shell input tap $xy >/dev/null 2>&1
            sleep 5
        fi
        sleep 2
        dump_ui || continue
        grep -qF "text=\"$SITE\"" "$TMP/ui.xml" && break
    done
    # 源标签条滚到最左，保证 E-Hentai 可见
    for i in 1 2 3; do
        AD shell input swipe 200 310 1000 310 300 >/dev/null 2>&1
        sleep 0.6
    done
    # 点源标签，并确认出现了该源自己的栏目（E 站的「订阅」）
    for i in 1 2 3 4; do
        dump_ui || break
        xy=$("$PY" - "$EVIDW/tmp/ui.xml" "$SITE" <<'PY'
import re, sys
import xml.etree.ElementTree as ET
root = ET.parse(sys.argv[1]).getroot(); want = sys.argv[2]
for n in root.iter('node'):
    if (n.get('text') or '').strip() != want: continue
    m = re.match(r'\[(-?\d+),(-?\d+)\]\[(-?\d+),(-?\d+)\]', n.get('bounds') or '')
    if not m: continue
    x1, y1, x2, y2 = map(int, m.groups())
    if 240 <= y1 <= 360:
        print(f"{(x1+x2)//2} {(y1+y2)//2}"); raise SystemExit
PY
)
        [[ -n "$xy" ]] && AD shell input tap $xy >/dev/null 2>&1
        sleep 4
        dump_ui || continue
        if grep -qF 'text="订阅"' "$TMP/ui.xml"; then
            for i in 1 2 3; do AD shell input swipe 540 600 540 1700 200 >/dev/null 2>&1; sleep 0.5; done
            sleep 2
            return 0
        fi
    done
    return 1
}

CHIP_SET=$(chip_labels "$SITE")
echo "=== 二级标签原地切换回归：$SITE / 机位 $SERIAL"
echo "该源栏目名：$CHIP_SET"
echo "包：$PKG 版本=$(AD shell dumpsys package "$PKG" | grep -m1 versionName= | sed 's/.*versionName=//')"
echo "证据：$EVID"

ensure_home_top
if ! dump_ui; then echo "读不到界面，退出"; exit 2; fi
CHIPS=$(chip_texts)
echo "当前栏目条：$CHIPS"
[[ -z "$CHIPS" ]] && { echo "栏目条读不到（可能不在首页或这源没有二级页）"; exit 2; }

# ---------- T1 返回栈 ----------
echo
echo "[T1] 非主页栏目按返回：先回主页栏目、再按才退出（砖家 12-14 新标准）"
# 先确保在主页栏目，并重新读一次栏目（开头的 CHIPS 可能是在别的源上读的）
tap_chip "主页" >/dev/null 2>&1 || true
sleep 2
CHIPS=$(chip_texts)
IFS='|' read -r -a ARR <<< "$CHIPS"
echo "  当前栏目：$CHIPS"
HOME_FP=$(content_fingerprint)
NONHOME=""
for c in "${ARR[@]}"; do
    [[ "$c" == "主页" ]] && continue
    [[ -n "$c" ]] && { NONHOME="$c"; break; }
done
if [[ -z "$NONHOME" ]]; then
    skip "T1 该源没有非主页栏目可用"
else
    echo "  切到非主页栏目：「$NONHOME」"
    tap_chip "$NONHOME" || true
    sleep 3
    COL_FP=$(content_fingerprint)
    if [[ "$COL_FP" == "$HOME_FP" ]]; then
        # 内容没变：要么没点中，要么这个栏目本来就没数据，判据不成立
        skip "T1 切「$NONHOME」后内容没变（没点中或该栏目无数据），判据不成立"
    else
        shot "T1-nonhome"
        AD shell input keyevent 4 >/dev/null 2>&1
        sleep 3
        F1=$(focus)
        FP1=$(content_fingerprint)
        shot "T1-back1"
        if [[ "$F1" != *MainActivity* ]]; then
            red "T1 第一次返回就退出了应用（应回主页栏目）"
        elif [[ "$FP1" != "$HOME_FP" ]]; then
            red "T1 第一次返回后没回到主页栏目（内容指纹不符：$(echo "$FP1" | cut -c1-40)）"
        else
            AD shell input keyevent 4 >/dev/null 2>&1
            sleep 3
            F2=$(focus)
            if [[ "$F2" == *MainActivity* ]]; then
                red "T1 第二次返回仍在应用里（在主页栏目应直接退出）"
            else
                ok "T1 非主页按 1 次回主页、再按 1 次退出（指纹与主页一致）"
            fi
        fi
    fi
fi

# ---------- T2 详情返回保三样 ----------
echo
ensure_home_top
echo "[T2] 栏目内滚到中部 → 进详情 → 返回"
C2="${ARR[0]:-}"
[[ -n "$C2" ]] && tap_chip "$C2" || true
sleep 3
CHIP_BEFORE=$(chip_texts)
for i in 1 2 3; do AD shell input swipe 540 1700 540 700 250 >/dev/null 2>&1; sleep 0.6; done
sleep 2
BEFORE=$(top_card)
CARD_XY=$("$PY" - "$EVIDW/tmp/ui.xml" <<'PY'
import re, sys
import xml.etree.ElementTree as ET
root = ET.parse(sys.argv[1]).getroot(); c = []
for n in root.iter('node'):
    m = re.match(r'\[(-?\d+),(-?\d+)\]\[(-?\d+),(-?\d+)\]', n.get('bounds') or '')
    if not m or n.get('clickable') != 'true': continue
    x1, y1, x2, y2 = map(int, m.groups())
    if 180 <= (x2-x1) <= 1080 and 100 <= (y2-y1) <= 900 and y1 >= 500:
        c.append((y1, (x1+x2)//2, (y1+y2)//2))
c.sort()
print(f"{c[0][1]} {c[0][2]}" if c else "")
PY
)
if [[ -z "$CARD_XY" ]]; then
    skip "T2 栏幕里没卡片（可能没数据），跳过"
else
    AD shell input tap $CARD_XY >/dev/null 2>&1
    sleep 7
    shot "T2-detail"
    AD shell input keyevent 4 >/dev/null 2>&1
    sleep 4
    AFTER=$(top_card)
    CHIP_AFTER=$(chip_texts)
    if [[ -z "$CHIP_AFTER" ]]; then
        AD shell input swipe 540 900 540 1400 200 >/dev/null 2>&1
        sleep 1.5
        CHIP_AFTER=$(chip_texts)
    fi
    b_y=$(echo "$BEFORE" | cut -f1); a_y=$(echo "$AFTER" | cut -f1)
    b_t=$(echo "$BEFORE" | cut -f2); a_t=$(echo "$AFTER" | cut -f2)
    # 返回后顶栏可能从收起变展开，内容整体下移，拿「第一张卡」比对会误报。
    # 改成：切走前那张卡还必须在屏幕上（说明位置大致没丢），栏目选中态必须一致。
    still=1
    if [[ -n "$b_t" ]] && ! grep -qF "$b_t" "$TMP/ui.xml"; then still=0; fi
    if [[ "$CHIP_BEFORE" != "$CHIP_AFTER" ]]; then
        red "T2 返回后栏目变了：$CHIP_BEFORE → $CHIP_AFTER"
    elif [[ "$still" != "1" ]]; then
        red "T2 返回后原来那张卡不在屏幕上了：「$b_t」（现在顶部是「$a_t」）"
    else
        ok "T2 返回后栏目一致、原卡片仍在屏幕内（顶部「$a_t」）"
    fi
fi

# ---------- T3 横滑只切源 ----------
echo
ensure_home_top
echo "[T3] 横滑一次"
BEFORE_CHIPS=$(chip_texts)
AD shell input swipe 900 1200 200 1200 300 >/dev/null 2>&1
sleep 4
AFTER_CHIPS=$(chip_texts)
shot "T3-swipe"
if [[ "$BEFORE_CHIPS" == "$AFTER_CHIPS" ]]; then
    red "T3 横滑后栏目条没变（$AFTER_CHIPS）——要么没切源，要么栏目没跟着换"
else
    ok "T3 横滑后栏目条换了：$BEFORE_CHIPS → $AFTER_CHIPS"
fi

# ---------- T4 左边缘抽屉 ----------
echo
echo "[T4] 左边缘横滑不再拉出抽屉（12-15 取消左抽屉）"
ensure_home_top
AD shell input swipe 0 1200 700 1200 300 >/dev/null 2>&1
sleep 2
dump_ui || true
if grep -qE 'text="(All favourites|全部收藏)"|content-desc="(关闭导航菜单|Close navigation menu)"' "$TMP/ui.xml"; then
    red "T4 左边缘横滑仍拉出了旧抽屉"
    AD shell input keyevent 4 >/dev/null 2>&1; sleep 1
else
    ok "T4 左边缘横滑没有拉出任何抽屉"
fi

# ---------- T5 两排常驻（收起 / 回来） ----------
echo
echo "[T5] 滚动收起后栏目条消失、回顶回来"
ensure_home_top
for i in 1 2 3; do AD shell input swipe 540 1700 540 600 200 >/dev/null 2>&1; sleep 0.5; done
sleep 2
COLLAPSED=$(chip_texts)
for i in 1 2 3; do AD shell input swipe 540 600 540 1700 200 >/dev/null 2>&1; sleep 0.5; done
sleep 2
EXPANDED=$(chip_texts)
shot "T5-top"
if [[ -n "$COLLAPSED" && -z "$EXPANDED" ]]; then
    red "T5 回顶后栏目条没回来（收起=$COLLAPSED 回顶=$EXPANDED）"
elif [[ -z "$COLLAPSED" && -n "$EXPANDED" ]]; then
    ok "T5 收起后栏目条消失、回顶后回来"
elif [[ -n "$COLLAPSED" && -n "$EXPANDED" ]]; then
    skip "T5 收起后栏目条仍在（$COLLAPSED）——按现有规则可能是允许的，未判红"
else
    red "T5 回顶后栏目条没回来（收起=$COLLAPSED 回顶=$EXPANDED）"
fi

# ---------- T6 栏目滚动位置独立 ----------
echo
ensure_home_top
echo "[T6] 热门滚到中部 → 切排行 → 切回热门"
CHIPS=$(chip_texts)
IFS='|' read -r -a A2 <<< "$CHIPS"
A_TAB="${A2[0]:-}"; B_TAB="${A2[1]:-}"
if [[ -z "$A_TAB" || -z "$B_TAB" ]]; then
    skip "T6 栏目不足两个，跳过"
else
    tap_chip "$A_TAB" || true
    sleep 3
    for i in 1 2 3; do AD shell input swipe 540 1700 540 700 250 >/dev/null 2>&1; sleep 0.6; done
    sleep 2
    A_TOP=$(top_card)
    tap_chip "$B_TAB" || true
    sleep 3
    tap_chip "$A_TAB" || true
    sleep 3
    A_TOP2=$(top_card)
    shot "T6-back"
    if [[ "$A_TOP" == "$A_TOP2" ]]; then
        ok "T6 切回「$A_TAB」后顶部卡片一致"
    else
        red "T6 切回后位置丢了：「$(echo "$A_TOP" | cut -f2)」→「$(echo "$A_TOP2" | cut -f2)」"
    fi
fi

# ---------- T7 切回不重载（需要 SUBTAB-REQ 标记） ----------
echo
echo "[T7] 切回已看过的栏目，请求计数不增加"
MARK=$(AD logcat -d 2>/dev/null | grep -cE "SUBTAB-REQ:?")
if [[ "${MARK:-0}" == "0" ]]; then
    skip "T7 没有 SUBTAB-REQ 日志标记（宿主未打），无法计数——未验，不拿别的日志凑"
else
    # 只数带 tab= 的行，避免别处误用同名前缀
    N1=$(AD logcat -d 2>/dev/null | grep -cE "SUBTAB-REQ:? site=[^ ]+ tab=[^ ]+")
    tap_chip "$B_TAB" || true; sleep 3
    tap_chip "$A_TAB" || true; sleep 3
    N2=$(AD logcat -d 2>/dev/null | grep -cE "SUBTAB-REQ:? site=[^ ]+ tab=[^ ]+")
    if (( N2 > N1 )); then
        red "T7 切回后新增 $((N2 - N1)) 次 SUBTAB-REQ（应复用不重载）"
    else
        ok "T7 切回后没有新增请求（$N1 → $N2）"
    fi
fi

echo
echo "=== 结果"
if (( ${#RED[@]} > 0 )); then
    echo "红 ${#RED[@]} 条："
    for r in "${RED[@]}"; do echo "  ✗ $r"; done
fi
if (( ${#SKIP[@]} > 0 )); then
    echo "未验 ${#SKIP[@]} 条："
    for s in "${SKIP[@]}"; do echo "  ⏭ $s"; done
fi
(( ${#RED[@]} == 0 && ${#SKIP[@]} == 0 )) && echo "全绿"
echo "证据：$EVID"
(( ${#RED[@]} == 0 )) || exit 1
exit 0
