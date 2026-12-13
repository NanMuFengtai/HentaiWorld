# 六源续读统一（读取侧）+ 翻页首帧埋点

分支 `feat/progress-read`，基于 `feat/progress-unify` @ `5b7f752`（写入侧）。
**没有发版**，等码匠合并后统一出包。

## 1. 六源详情页改成读什么

统一入口（`app/src/main/kotlin/com/hippo/ehviewer/ui/tools/ProgressUi.kt`）：

```kotlin
// 读统一进度表；表里没有返回 null，调用方退回旧机制
rememberProgressEntry(site, id)  // = ProgressStore.entryOf(site, id)
// 统一文案：page+1 < total → 续读 x/y；page+1 >= total → 重读；无记录 → 开始阅读
resumeLabel(page, total)
```

`ProgressStore` 加了 `version: StateFlow<Long>`（每次 `set` +1），详情页据此重组——
统一表本身是同步内存表，没有 Room 的 Flow，加个版本号就够了。

| 详情页 | 统一表 key | 读不到时退回 |
|---|---|---|
| E 站 `GalleryDetailContent.kt` | `SiteKey.EH`, gid | `EhDB.getReadProgressFlow`（Room） |
| nhentai `NhentaiDetailScreen.kt` | `SiteKey.NHENTAI`, `args.id` | `NhentaiHistory` 的 lastPage |
| hitomi `HitomiDetailScreen.kt` | `SiteKey.HITOMI`, `args.id` | `EhDB.getReadProgressFlow` |
| 绅士漫画 `HtmangaDetailScreen.kt` | `SiteKey.HTMANGA`, `args.id` | 原来没有（永远「开始阅读」），现在有进度就显示 |
| 禁漫 `JmDetailScreen.kt` | `SiteKey.JM`, albumId | `JmHistory` 的 chapterId/lastPage |
| 哔咔 `PicacgDetailScreen.kt` | `SiteKey.PICACG`, gallery.id | `PicacgHistory` 的 continuePoint |

多话本（禁漫、哔咔）：先按 `entry.chapter` 找那一话，找不到才用旧逻辑；点进去时
`chapterId + page` 一起带，不会落回第 1 话第 1 页。

## 2. 文案对照

| 状态 | 旧 | 新（六源一致） |
|---|---|---|
| 没读过 | E：阅读 / nhentai：Start reading / hitomi：阅读 / 绅士：开始阅读 / 禁漫：Start reading / 哔咔：开始阅读 | **开始阅读** |
| 读到一半 | 从第 N 页阅读 / 续读 N / 续读 第x话·第y页 | **续读 x/y** |
| 读到最后 | 从第 N 页阅读 | **重读** |

实测（5554，debug 包）：66 页本子读到第 5 页 → 详情按钮「续读 5/66」；
读到第 16 页 → 「续读 16/66」。未读过的本子仍是「开始阅读」。

## 3. 首帧埋点

`app/src/main/kotlin/com/hippo/ehviewer/ui/reader/ReaderFrameProbe.kt`

- 翻页入口（点按区域 / 音量键 / 键盘）在 `PagerState.moveToNext/moveToPrevious` 里 `mark(from, forward)`；
- 新页第一帧真正画出来后（`PagerItem` 里 `withFrameNanos` 之后）回调 `onFrame(pageIndex)`，
  方向对不上的（预取/相邻页提前组合）直接丢弃；
- 打一行日志，tag `READER-FIRST-FRAME`：

```
READER-FIRST-FRAME: src=<站点或->/<标题> from=16 to=18 ms=357
```

质检用法：`adb logcat -s READER-FIRST-FRAME`，每行一次翻页，`ms=` 就是耗时。

### 实测样本（5554，nhentai，网络页）

```
from=16 to=18 ms=357
from=17 to=20 ms=705
from=18 to=21 ms=1024
from=19 to=22 ms=797
from=20 to=23 ms=854
from=21 to=24 ms=654
```

### 后退翻已加载页（同一本，往回翻）

```
from=22 to=20 ms=249
from=21 to=18 ms=167
from=20 to=17 ms=294
from=19 to=16 ms=281
from=18 to=15 ms=262
from=17 to=14 ms=239
```

注意：这批页面虽然翻过，但图可能已从解码缓存淘汰、需要重新解码，所以 167–294ms
还不等于「纯缓存命中」。要拿砖家那条 100ms 指标，等合并出新包后由质检专门跑
「同一页来回翻 10 次」的稳定样本。

## 4. 构建与测试

- `:app:compileDebugKotlin` 通过
- `:app:testDebugUnitTest` 通过（含 ProgressStoreTest 的 9 条）
- `spotlessCheck` 通过
- debug 包实测：`app-x86_64-debug.apk`

## 5. 未做/限制

- 只改了读取侧，写入侧仍是 `5b7f752`。
- 哔咔要登录态才能真机验证，我这边没有账号，只做了代码路径。
- 禁漫多话本的「换话续读」只按 `entry.chapter` 找话，没做话内页数校验。
