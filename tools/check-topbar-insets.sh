#!/usr/bin/env bash
# 顶栏必须吃状态栏 inset：自绘 topBar（Column/Row/Box）漏了就会顶到屏幕最上面被时钟压住。
# 用户 12-13 连续踩了两次（首页搜索胶囊、搜索页搜索框），这条检查就是给同类问题兜底。
#
# 判据：`topBar = {` 之后 12 行内必须出现下面任一 ——
#   windowInsetsPadding / windowInsetsTopHeight / statusBarsPadding / TopAppBar / DetailTopBar / MediumTopAppBar
# 用 TopAppBar 系的组件自己会处理 inset，不算违规。
set -uo pipefail
cd "$(dirname "$0")/.." || exit 2

bad=0
while IFS= read -r f; do
    # 取每个 topBar 块往后 12 行做窗口，任意一个窗口内有 inset 处理就算过
    if ! awk '/topBar[[:space:]]*=[[:space:]]*\{/{found=1; n=0} found{print; n++; if(n>12) found=0}' "$f" \
        | grep -Eq 'windowInsetsPadding|windowInsetsTopHeight|statusBarsPadding|TopAppBar|DetailTopBar|CenterAlignedTopAppBar'; then
        echo "MISSING-INSET  $f"
        bad=$((bad + 1))
    fi
done < <(grep -rl 'topBar[[:space:]]*=[[:space:]]*{' app/src/main/kotlin --include='*.kt')

if [ "$bad" -gt 0 ]; then
    echo "FAIL: $bad 个文件的 topBar 没处理状态栏 inset"
    exit 1
fi
echo "PASS: 所有 topBar 都处理了状态栏 inset"
