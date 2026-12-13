# 点按翻页延迟：根因与修复（12-13 晚）

分支 `feat/tap-latency`，从 `main @ 708278f` 拉出。
机位 emulator-5554（userdebug，可 adb root）。探针脚本 `probe.sh`：记录 `input tap` 注入前的时间戳，
之后每 2~4ms 读一次 `files/progress.json`，第一次与注入前不同就输出毫秒数。

## 一、根因：不是 detectTapGestures 的长按判定，是图片层 zoomable 的双击判定

码匠给的方向是「`PagerViewer.kt:245` 的 `detectTapGestures(onLongPress=…)` 让 onTap 等长按超时」。
实测和读码都不支持这个结论：

1. `PagerItem` 的 **Ready 分支根本没挂 `modifier`**（`PagerItem.kt` Ready 里只有
   `Image(modifier = …then(contentModifier)…)`）。也就是说图片加载完之后，外层那层
   `detectTapGestures` 压根不在命中路径上，是死代码。
2. 真正处理点按的是 `contentModifier = Modifier.zoomable(onClick = …, onDoubleClick = DoubleTapZoom)`。
   telephoto 的 zoomable 只要配了 `onDoubleClick`，单击就要等一个双击窗口（300ms）才能确定
   「第二击不会来了」。
3. 实测 329/327/328ms（见下），和执行一次双击判定的 300ms 对得上。
4. 旁证：`TwoPageViewer` 里**没有** `detectTapGestures`，只有 zoomable；如果按「长按判定」的解释，
   双页模式的点按应该零延迟，但改前双页同样是慢的（同一个 zoomable）。

## 二、改法

新增 `ui/reader/ReaderTapGestures.kt`：`detectReaderTap`，用 `awaitEachGesture` 自己判三种手势。

- **单击**：抬手且位移 < `touchSlop` → 立刻回调（走 `PointerEventPass.Initial`，父节点先看，
  抬手事件在 zoomable 之前被消费，不会两边各翻一次）；
- **长按**：按住超过 `longPressTimeoutMillis` 才回调，之后吃掉事件到抬手；
- **滑动/多指**：位移超 `touchSlop` 或第二根手指落下 → **立刻退出且不消费**，交给 pager 横滑与 zoomable 缩放。

挂载位置也换了：

| 文件 | 改动 |
|---|---|
| `PagerViewer.kt` | 手势挂到 `contentModifier`（图片层，Ready 分支真正生效的位置），并保留一份给加载/错误占位页；`zoomable` 的 `onClick/onLongClick/onDoubleClick` 全部置空，只留拖动与捏合 |
| `TwoPageViewer.kt` | 同样挂 `pointerInput`（在 zoomable 之前，外层），zoomable 三个回调置空 |
| `ReaderTapGestures.kt` | 新文件；`READER-TAP: tap handled in Nms` 一行日志给质检 |

回调通过 `rememberUpdatedState` 取最新值，手势检测用 `pointerInput(Unit)`，不会因为重组被重启。

## 三、实测（同一台 5554，同一本书 nhentai #705382）

**改前**（release 1.0.158 x86_64，sha256 `1a591525…3812`，与质检用的是同一个包）：

```
inject=20ms changed=329ms
inject=20ms changed=327ms
inject=21ms changed=328ms
```

**改后**（debug 包，`feat/tap-latency`）：

```
inject=44ms changed=56ms
inject=31ms changed=44ms
inject=34ms changed=45ms
inject=29ms changed=42ms
inject=31ms changed=44ms
inject=32ms changed=44ms
```

中位数 **44ms**（改前 328ms），判据「注入 → 首次 page 变化 < 100ms」通过。

**双页模式**（同一本，切到「双页」后再点）：

```
inject=29ms changed=41ms
inject=30ms changed=43ms
```

## 四、回归（同一台机）

| 项 | 结果 | 证据 |
|---|---|---|
| 长按 | 仍弹「本页操作」+ 快捷操作条，页码不跳 | `after-longpress.png` |
| 点中间区域 | 仍呼出阅读器菜单（滑块/模式/自动翻页等） | `after-center-menu.png` |
| 横滑翻页 | 正常，`progress.json` 页码跟着变（4→3） | 见下「日志摘录」 |
| 双页模式 | 正常，一屏两页，点按 +2 页 | `after-dual-page.png` |
| 缩放 | 捏合缩放代码路径未动（zoomable 只置空三个点按回调，拖动/缩放/惯性照旧）；**adb 注入不了多点触控，本轮未真机验** | — |

日志摘录（横滑后）：

```
nhentai:705382 page=4 → 滑动 → page=3
```

## 五、代价与待拍板

**双击缩放没了（限左右翻页模式）。** 「抬手立刻翻页」和「等 300ms 看有没有第二击」是互斥的，
两者不能同时成立。本轮选择前者：`PagerViewer` / `TwoPageViewer` 不再把双击交给 zoomable，
`Settings.doubleTapToZoom` 在这两个模式里不再生效（条漫 `WebtoonViewer` 还保留双击缩放）。

要恢复双击缩放，只有三条路，请码匠定：
1. 保持现状：点按 44ms，双击缩放只在条漫模式有；
2. 双指捏合缩放作为唯一缩放入口，把 `doubleTapToZoom` 这个设置项从设置页去掉；
3. 恢复双击缩放 = 恢复 300ms 等待（回到今天的状态），这个不建议。

默认值没动、没改任何设置项、没动数据层。
