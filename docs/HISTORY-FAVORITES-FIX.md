# 历史页空 / hitomi 收藏不生效：根因与修复（12-13）

基分支 `feat/history-favorites`，从 `main @ 128f39d`（含 `7d84b60` 进度合并）拉出。
真机验证机位：emulator-5562（userdebug，debug 包 `com.nmft.hentaiworld.app.debug`）。

## 一、抽屉「历史」页空

### 根因

不是读取的问题，是**写的问题**。

- 历史页读的是 `UnifiedHistory`：E 站走 `HISTORY JOIN GALLERIES`（`EH_HISTORY_SQL`），nhentai / 禁漫 / 哔咔走各自的 `history.json`。
- **hitomi 阅读器只写 `PROGRESS`，从不写 `HISTORY`**（`HitomiPageLoader.saveReadProgress` 里只有 `putReadProgress`）。
- **绅士漫画连 `HISTORY` 和 `PROGRESS` 都不写**（`HtmangaPageLoader` 没有覆写 `saveReadProgress`，只靠基类写统一进度表 JSON）。
- 这两站也没有自己的 `history.json`，`UnifiedHistory.defaultSources()` 里也没有它们。

所以这两站读多少页，历史页都必然空。nhentai / 禁漫的 `history.json` 其实是写了的（5554 的 debug 数据里 nhentai 有 6 条、禁漫 1 条）。

另外确认过读链路本身没问题：在 1.0.156 上往 `files/nhentai/history.json` 塞一条，历史页立刻显示「第 2/21 页 · 刚刚」。

### 改法

1. `HitomiPageLoader.saveReadProgress` 在写完 `PROGRESS` 后补一行 `HISTORY`
   （`EhDB.syncPutHistory`，时间取当前时刻）；幂等，翻页顺带更新。
2. `HtmangaPageLoader` 新增 `saveReadProgress`：先补 `GALLERIES` 最小元数据（外键要求），
   再写 `PROGRESS` 和 `HISTORY`，与 hitomi 一致。
3. **老记录兜底**：`UnifiedHistory.backfillProgressHistory()` 在历史页加载前跑一次，
   把统一进度表（`ProgressStore.snapshot()`）里 hitomi / 绅士漫画的条目按**原来的 `updatedAt`**
   补成 `HISTORY` 行。时间用进度表里的时间，重复调用不会把老记录顶到最前；
   库里没有这本的元数据就跳过（`HISTORY` 与 `GALLERIES` 是 JOIN 关系）。
4. `ProgressStore` 新增只读 `snapshot()`，不改任何状态。

没动表结构、没加 Room 迁移、没碰源解析。

## 二、hitomi 收藏点了不生效

### 根因

`HitomiDetailScreen` 的收藏按钮是**空壳**：

```kotlin
OutlinedButton(onClick = { onUnsupported("hitomi 没有账号体系，暂时不能收藏") }) { Text("收藏") }
```

点了只弹一句提示，不写任何库。绅士漫画详情页**根本没有收藏按钮**（只有「下载」和续读）。
合并收藏页长按删除对这两站还会直接抛「这个源不支持取消收藏」。

其他源不是同一个毛病：E 站走 `CommonOperations.modifyFavorites`（含未登录时只切本地），
nhentai / 哔咔 / 禁漫在各自 ViewModel 里 `FavoriteMirror.onFavorited` 双写；
这三家点收藏**需要登录**，没登录会提示去登录，不是静默失败。

注意 hitomi / 绅士漫画没有账号体系，不可能有「站内收藏」，所以这里的收藏就是本地那份
（`LOCAL_FAVORITES` + `GALLERIES`），合并收藏页读的也是本地镜像，闭环成立。

### 改法

1. 新增 `favorites/LocalFavoriteToggle.kt`：`isFavorited` / `toggle` / `removeLocal`。
   `toggle` 先补 `GALLERIES` 元数据（已有就不覆盖），再写 `LOCAL_FAVORITES`；
   取消则走 `unmirrorLocalFavorite`。失败返回原因，按钮状态跟着库走。
2. hitomi 详情页：收藏按钮接真开关，文案在「收藏 / 已收藏」之间切。
3. 绅士漫画详情页：加第三个按钮「收藏 / 已收藏」（下载 / 收藏 / 续读）。
4. 合并收藏页：没有站内收藏的源（`SourceFavoritesRegistry.of()` 返回 null）取消收藏时只删本地；
   顺手把重复的「重读列表」收成一个 `refreshEntries()`。

## 三、真机验证（emulator-5562，debug 包）

| # | 操作 | 结果 | 证据 |
|---|---|---|---|
| 1 | hitomi 详情点「收藏」 | 按钮变「已收藏」，提示「已收藏（hitomi 没有账号，只存本地）」 | `01-hitomi-favorite-on.png` |
| 2 | 打开阅读器翻到第 4 页 | 首帧日志正常，`progress.json` = `hitomi:4401287 page=3` | `02-reader.png` `03-reader-page4.png` |
| 3 | 返回详情 | 显示「Resume 4/7」，按钮仍是「已收藏」 | `04-detail-resume.png` |
| 4 | 抽屉 → History | 出现 hitomi 条目「第 4/7 页 · 刚刚」+ H 角标 | `05-history-hitomi.png` |
| 5 | 点历史条目 | 回 hitomi 详情，Resume 4/7 | `06-history-back-to-detail.png` |
| 6 | 抽屉 → All favourites | 出现 hitomi 条目（H 角标，7P） | `07-favorites-hitomi.png` |
| 7 | 长按 → 取消收藏 | 弹确认框 | `08-remove-dialog.png` |
| 8 | 确认 | 列表空，提示「已取消收藏：…」，DB `LOCAL_FAVORITES` 清空 | `09-favorites-removed.png` |
| 9 | 绅士漫画详情点「收藏」 | 按钮变「已收藏」，提示「已收藏（绅士漫画没有账号，只存本地）」 | `10-htmanga-favorite-on.png` |
| 10 | 绅士漫画阅读器 → 返回 | 「Resume 2/26」，DB 出现 `HISTORY htmanga/413056` | DB 见下 |
| 11 | 手工删掉两条 `HISTORY` 行后重开历史页 | 两站条目都从进度表补回来（漫 3/26、H 4/7） | `11-history-both-sources-backfill.png` |
| 12 | 详情 → 阅读器 → 返回两次 | 回到列表，`MainActivity` 全程 resumed，没有另起 Activity | `13-backstack-list.png` |

DB 快照（验证结束时）：

```
HISTORY   [('hitomi',4401334), ('htmanga',413056), ('hitomi',4401287)]
LOCALFAV  [('htmanga',413056)]
PROGRESS  [('hitomi',4401287,3), ('htmanga',413056,2), ('hitomi',4401334,0)]
progress.json: htmanga:413056 page=2/26, hitomi:4401287 page=3/7, hitomi:4401334 page=0/29
```

构建：`:app:testDebugUnitTest` 583 条全过，`spotlessCheck` 绿，`:app:assembleDebug` 产出 x86_64 debug 包。

## 四、未验 / 限制

1. **E 站**：出口 IP 仍在 E-Hentai 封禁期，列表和详情都进不去。E 站历史走 `HISTORY` 表，
   和 hitomi 同一个读取口径，但本轮没做真机点击验证。
2. **哔咔**：无账号，历史走自己的 `history.json`，本轮未验。
3. **nhentai / 哔咔 / 禁漫的收藏**：都需要登录态，本轮没有账号，只做了代码路径核对
   （三家都是先发站内请求、成功后 `FavoriteMirror` 双写），没在真机上点过。
4. **封面空**：hitomi / 绅士漫画的收藏与历史条目封面是灰块。`GALLERIES.thumbKey` 存的是 E 站
   的图片 key（`keyToUrl` 拼 URL），装不下这两站的封面 URL。要补得加列或加一列 cover URL，
   属于表结构改动，留给码匠 / 仓库定。
5. **排序**：补回来的老记录用进度表里的 `updatedAt` 排序，和真实「最后一次打开」有几分钟差异
   （详情页打开不更新进度时间）。
