#!/usr/bin/env bash
# 1.0.148 顶栏复核：六源 × 四步 + 搜索页 + 变密度
# 判据：胶囊顶边 ∈ [状态栏底, 状态栏底+8]；搜索页 EditText 顶边 ≥ 状态栏底
set -u
ADB=/d/dev/android-toolchain/sdk/platform-tools/adb.exe
DEV=emulator-5554
PKG=com.nmft.hentaiworld.app
ACT="$PKG/com.hippo.ehviewer.ui.MainActivity"
TOOLS=/d/dev/EhViewerPro-smoke/tools
OUT=/d/dev/EhViewerPro-smoke/out/qa148
OUTW="D:/dev/EhViewerPro-smoke/out/qa148"
PY=/c/Users/feng/.dsh/dsh-runtimes/dsh-primary-runtime/dependencies/python/python.exe
LOG="$OUT/report.txt"
mkdir -p "$OUT"
: > "$LOG"

A() { "$ADB" -s "$DEV" "$@" 2>/dev/null | tr -d '\r'; }
dump_ui() { MSYS_NO_PATHCONV=1 "$ADB" -s "$DEV" shell uiautomator dump "/sdcard/$1.xml" >/dev/null 2>&1; MSYS_NO_PATHCONV=1 "$ADB" -s "$DEV" pull "/sdcard/$1.xml" "$OUTW/$1.xml" >/dev/null 2>&1; }
shot() { MSYS_NO_PATHCONV=1 "$ADB" -s "$DEV" shell screencap -p "/sdcard/$1.png" >/dev/null 2>&1; MSYS_NO_PATHCONV=1 "$ADB" -s "$DEV" pull "/sdcard/$1.png" "$OUTW/$1.png" >/dev/null 2>&1; }
meas() { "$PY" "$TOOLS/qa148-measure.py" "$OUTW/$1.xml" "$2" 2>/dev/null; }
gap_of() { "$PY" "$TOOLS/qa-topbar-probe.py" gap "$OUTW/$1.png" --from "$2" --to 900 2>/dev/null | grep '^GAP=' | cut -d= -f2; }
sbar() { A shell dumpsys window | grep -m1 'type=statusBars frame=' | sed -E 's/.*\[0,0\]\[([0-9]+),([0-9]+)\].*/\2/'; }
tab_xy() { "$PY" "$TOOLS/qa148-findtab.py" "$OUTW/$1.xml" "$2" 2>/dev/null; }
log() { echo "$*" | tee -a "$LOG"; }

swipe_top() { local i; for i in 1 2 3; do A shell input swipe 540 700 540 2000 250 >/dev/null; sleep 0.35; done; }

ensure_home_top() {
  local i
  for i in 1 2 3; do
    dump_ui cur
    if grep -q 'EditText' "$OUT/cur.xml" 2>/dev/null; then A shell input keyevent 4 >/dev/null; sleep 1; fi
    swipe_top
    sleep 0.6
    dump_ui cur
    if meas cur home | grep -q 'PILL_TOP=[0-9]'; then return 0; fi
    A shell am start -n "$ACT" >/dev/null; sleep 3
  done
  return 1
}

# 只滚标签条（y≈300 横滑），不动内容页
tab_scroll() { A shell input swipe "$1" 300 "$2" 300 400 >/dev/null; sleep 0.8; }

# ---- 开始 ----
log "==== 1.0.148 顶栏复核 $(date '+%F %T') ===="
log "APK_SHA256=1847d01a26e0e262bfa1d3c5b5fbc150c5b9e077916443a1b5be16847a3a2ef0"
log "装机版本=$(A shell dumpsys package "$PKG" | grep -m1 versionName=)"
log "屏幕=$(A shell wm size | tail -1)  密度=$(A shell wm density | tail -1)"

A shell input keyevent KEYCODE_WAKEUP >/dev/null
A shell cmd statusbar collapse >/dev/null

# 先冷启动
A shell am force-stop "$PKG" >/dev/null
A shell am start -n "$ACT" >/dev/null
sleep 8

SB=$(sbar)
log "STATUSBAR_BOTTOM=$SB"

SRCS="E-Hentai nhentai hitomi 绅士漫画 哔咔 禁漫"
for src in $SRCS; do
  ensure_home_top
  # 找 tab（找不到就把标签条往右滚，露出左侧的源）
  XY="NONE"
  for _try in 1 2 3 4; do
    dump_ui tab
    XY=$(tab_xy tab "$src")
    [ "$XY" != "NONE" ] && break
    tab_scroll 200 1000
  done
  if [ "$XY" = "NONE" ]; then
    log "SRC=$src TAB=NOT_FOUND"
    continue
  fi
  A shell input tap $XY >/dev/null
  sleep 3.5
  swipe_top
  sleep 0.6

  SB=$(sbar)
  tag=$(echo "$src" | tr -c 'A-Za-z0-9' '_')
  # 步骤1 展开态胶囊顶边
  dump_ui "p1_$tag"
  shot "p1_$tag"
  P1=$(meas "p1_$tag" home | grep '^PILL_TOP=' | cut -d= -f2)
  # 步骤2 收起后内容顶边
  A shell input swipe 540 1700 540 500 300 >/dev/null
  sleep 1.5
  dump_ui "p2_$tag"
  shot "p2_$tag"
  P2PILL=$(meas "p2_$tag" home | grep '^PILL_TOP=' | cut -d= -f2)
  P2=$(gap_of "p2_$tag" "$SB")
  # 步骤3 回顶
  swipe_top
  sleep 0.8
  dump_ui "p3_$tag"
  shot "p3_$tag"
  P3=$(meas "p3_$tag" home | grep '^PILL_TOP=' | cut -d= -f2)
  # 步骤4 胶囊→搜索页→返回
  A shell input tap 540 136 >/dev/null
  sleep 3
  dump_ui "p4_$tag"
  shot "p4_$tag"
  P4=$(meas "p4_$tag" search | grep '^EDIT_TOP=' | cut -d= -f2)
  A shell input keyevent 4 >/dev/null
  sleep 1
  A shell input keyevent 4 >/dev/null
  sleep 2
  swipe_top
  sleep 0.6
  dump_ui "p5_$tag"
  P5=$(meas "p5_$tag" home | grep '^PILL_TOP=' | cut -d= -f2)

  lim_hi=$((SB + 8))
  verdict() { case "$1" in ''|NONE) echo "RED" ;; *) if [ "$1" -ge "$SB" ] 2>/dev/null && [ "$1" -le "$lim_hi" ]; then echo "OK"; else echo "RED"; fi ;; esac; }
  v4() { case "$1" in ''|NONE) echo "RED" ;; *) if [ "$1" -ge "$SB" ] 2>/dev/null; then echo "OK"; else echo "RED"; fi ;; esac; }
  log "SRC=$src SBAR=$SB P1=$P1($(verdict "$P1")) P2_GAP=$P2 P2_PILL=$P2PILL P3=$P3($(verdict "$P3")) P4_EDIT=$P4($(v4 "$P4")) P5=$P5($(verdict "$P5"))"
done

# ---- 冷启动直进搜索页 ----
log "---- 冷启动直进搜索页 ----"
A shell am force-stop "$PKG" >/dev/null
A shell am start -n "$ACT" >/dev/null
sleep 9
SB=$(sbar)
dump_ui cold0
P0=$(meas cold0 home | grep '^PILL_TOP=' | cut -d= -f2)
A shell input tap 540 136 >/dev/null
sleep 3
dump_ui cold_search
shot cold_search
CE=$(meas cold_search search | grep '^EDIT_TOP=' | cut -d= -f2)
log "COLD_HOME_PILL=$P0 SBAR=$SB COLD_SEARCH_EDIT=$CE"

# ---- 变密度 560 ----
log "---- 变密度 560 ----"
A shell wm density 560 >/dev/null
sleep 2
A shell am force-stop "$PKG" >/dev/null
A shell am start -n "$ACT" >/dev/null
sleep 9
SB2=$(sbar)
dump_ui d560_home
shot d560_home
D1=$(meas d560_home home | grep '^PILL_TOP=' | cut -d= -f2)
A shell input tap 540 $((SB2 + 40)) >/dev/null
sleep 3
dump_ui d560_search
shot d560_search
D2=$(meas d560_search search | grep '^EDIT_TOP=' | cut -d= -f2)
log "D560_SBAR=$SB2 D560_HOME_PILL=$D1 D560_SEARCH_EDIT=$D2"
A shell input keyevent 4 >/dev/null
sleep 1
A shell wm density reset >/dev/null
sleep 2
A shell am force-stop "$PKG" >/dev/null
A shell am start -n "$ACT" >/dev/null
sleep 8
SB3=$(sbar)
dump_ui after_reset
R1=$(meas after_reset home | grep '^PILL_TOP=' | cut -d= -f2)
log "AFTER_RESET_SBAR=$SB3 HOME_PILL=$R1"

log "==== 结束 $(date '+%F %T') ===="
