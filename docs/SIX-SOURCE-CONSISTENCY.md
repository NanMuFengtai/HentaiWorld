# HentaiWorld 六源一致性自检对照表

> 2026-12-18，皮匠。基线：`main` = `bb92524`（1.0.247 之后，尚未合并 `fix/ops-batch1` 与 `fix/data-progress-sync` 等分支）。范围：E-Hentai（含 ExHentai）、nhentai、hitomi、绅士漫画、哔咔、禁漫 六源的**能力与交互一致性**。
> 方法：只列 12-18 当天在 `D:\dev\HentaiWorld` 当前 main 代码核过的项；未核对一律写「未核对」，不把「未实现」直接当「源限制」。行内细节可回看 `docs/design/UX-REVIEW-1218.md`（设计批次 B2/B3/B4）与 `docs/design/THEME-SKIN-1218.md`（皮肤不在此表）。
> 状态图例：
> - ✅ **已统一**（当前 main 行为一致或同一组件/同一语义）
> - 🟡 **可统一待修**（带批次/任务号；同一行可统一但尚未进 main）
> - 🟠 **源限制不统一**（源本身没有对应能力）
> - ⚪ **不适用**（该源无此结构）
> - ❔ **未核对**（没有证据，不下结论）
> 说明：`批次一` = `fix/ops-batch1`（`f3cca1c` + `6baa046`，待验收）；`铁匠数据` = `fix/data-progress-sync` 五提交（待巡检复审/验收）；`铁匠 0P` = t_c21b0bb4（进行中）。这些分支尚未合并进 main，矩阵按「已提待验收」标 🟡，不冒充已统一。

---

## 0. 给所有者的结论摘要（≤8 行）

1. **已统一 18 格 / 108 格**：六源搜索入口与全源目标、E 站列表上滑回显、E/nhentai/hitomi/禁漫 标签可点、E/nhentai/禁漫 作者可点、E 站/哔咔 本地+站内双轴收藏、E 站/nhentai 详情预览区。
2. **可统一待修 77 格**，主要落在四包：**B2** 搜索筛选/全源结果/结果保位与改词/列表卡片（#5、#7、#8a、#9、#10、#13、#14、#15）；**B3** 详情统一模板/标签作者/章节位置/历史/阅读器引导与错误（#16–#19、#28、#20、#21、#31）；**B4** 收藏页两轴与来源筛选/章节导航/阅读器快捷条（#22、#23、#29）。
3. **本轮已提、待验收**：批次一 `f3cca1c`+`6baa046`（阅读起页/重读、历史收藏跳源、下载暂停+多选 site+gid、筛选空态、已完成卡片、两处按站删除、右下菜单顺序）；铁匠数据六项（进度重置范围/原子写盘/同步口径/收藏隔离/镜像增量/更新重试+403）；铁匠 0P（绅士漫画合集页数，进行中）。
4. **源限制/不适用 6 格**：hitomi、绅士漫画无账号体系，只能本地收藏（🟠2）；E/nhentai/hitomi/绅士漫画无章节结构（⚪4）；其它「单本、无换源、无账号」按行内注明，不强行造功能。
5. **未核对 7 格**：哔咔作者字段（详情未显示）；绅士漫画/禁漫相关推荐；hitomi/绅士漫画/哔咔/禁漫详情预览图（用户已明示无预览图的源不强求）。
6. **需要领航/所有者处理的 3 个非小修缺口**：① nhentai/禁漫目前只有站内收藏操作、没有「本地收藏」（`UX-REVIEW-1218` §29 假设六源都有本地收藏，需按本文修正或决定补本地收藏）；② nhentai 下载是独立 JSON 清单、禁漫只有缓存预热（无下载队列/清单），均不进现下载页，需决定是否做正式下载及统一页接入；③ `UnifiedHistoryScreen`/`UnifiedFavoritesScreen`/`UnifiedDownloadsScreen` 与 `UnifiedHistory` 聚合已写但 **主菜单未接**，B3 #28、B4 #29 应先接它们，别重复造页面。

---

## 1. 六源能力矩阵

| # | 能力维度 | E-Hentai / ExHentai | nhentai | hitomi | 绅士漫画 | 哔咔 | 禁漫 |
|---|---|---|---|---|---|---|---|
| 1 | 搜索入口与全源目标 | ✅ 六源目标可搜 | ✅ | ✅ | ✅ | ✅ | ✅ |
| 2 | 搜索筛选 / 排序（搜索页；列表自带筛选另注） | 🟡 B2 #10（语言、分类、星级、页数、浏览已删；无排序项） | 🟡 B2 #10（排序+语言） | 🟡 B2 #10（仅语言） | 🟡 B2 #10（无排序/语言；列表分类） | 🟡 B2 #10（排序） | 🟡 B2 #10（排序） |
| 3 | 全源结果展示（有效优先/分页错误/改关键词/返回保位） | 🟡 第二批 #5/#13/#14/#15（七枚全名 chip 已上 #19） | 🟡 同左 | 🟡 同左 | 🟡 同左 | 🟡 同左 | 🟡 同左 |
| 4 | 列表卡片：列数密度 + 信息规则（0P/评分/角标/页数单位） | 🟡 B2 #8a/#9（详细卡已 Adaptive；封面网格按 `thumbColumns` 设置保留；信息规则待统一） | 🟡 B2 #8a/#9（Fixed(3)→Adaptive） | 🟡 B2 #8a/#9 | 🟡 B2 #8a/#9 + 0P 在途（铁匠 t_c21b0bb4） | 🟡 B2 #8a/#9 | 🟡 B2 #8a/#9 |
| 5 | 列表上滑回显搜索栏与来源标签 | ✅ 连续跟手，上滑即显 | 🟡 B2 #7 + 六源上滑回显待办 | 🟡 同左 | 🟡 同左 | 🟡 同左 | 🟡 同左 |
| 6 | 标签可点（点搜当前来源标签） | ✅ | ✅ | ✅ | 🟡 B3 #19（画成胶囊但不可点） | 🟡 B3 #19（纯文字拼接） | ✅ |
| 7 | 作者 / 上传者可点 | ✅（上传者→搜索） | ✅（画师逐个可点） | 🟡 B3 #19（主色文字但不可点） | 🟡 B3 #19（上传者纯文字） | ❔ 未核对（详情未显示作者字段） | ✅（作者逐个可点） |
| 8 | 详情页统一模板（顶栏/操作行/编号复制/更多菜单） | 🟡 B3 #16/#18（大卡+图标按钮组，非三按钮行） | 🟡 B3 #16/#18（FilledTonal×2+Button） | 🟡 B3 #16/#18（Outlined×2+Button） | 🟡 B3 #16/#18（Outlined×2+Button） | 🟡 B3 #16/#18（Outlined 下载+Button 阅读；收藏在顶栏弹窗） | 🟡 B3 #16/#18（FilledTonal×2+Button；章节在评论后） |
| 9 | 章节 / 多话 | ⚪ 不适用（无章节） | ⚪ 不适用（无章节） | ⚪ 不适用（无章节） | ⚪ 不适用（无章节；合集按整本页流） | 🟡 B4 #23（已有章节列表/逐话进度；缺章节导航条与目录状态） | 🟡 B3 #17 + B4 #23（章节在评论后；缺倒序/跳转/导航条） |
| 10 | 阅读入口与续读（开始/续读/重读、长按阅读） | 🟡 批次一 f3cca1c（已提待验收） | 🟡 批次一详情页已提；`navToReader` NH 参数缺口在修（t_a0f52739） | 🟡 批次一 f3cca1c（已提待验收） | 🟡 批次一 f3cca1c（已提待验收） | 🟡 批次一详情已提；`navToReader` 续读 chapter 缺口在修（t_a0f52739） | 🟡 批次一详情已提；`navToReader` 参数缺口在修（t_a0f52739） |
| 11 | 阅读器（首次引导/失败恢复/长按快捷条） | 🟡 B3 #20/#21；快捷条 B4 #22 | 🟡 同左 | 🟡 同左 | 🟡 同左 | 🟡 同左 | 🟡 同左（另「换源」⚪：禁漫不进换源映射） |
| 12 | 收藏能力（本地 / 站内） | ✅ 本地 + 站内双轴 | 🟡 B4 #29（现仅站内，需登录；无本地收藏操作） | 🟠 仅本地（无账号，站内收藏不适用） | 🟠 仅本地（无账号） | ✅ 本地 + 站内双轴 | 🟡 B4 #29（现仅站内，需登录；本地只有角标镜像） |
| 13 | 收藏页组织（统一入口/两轴/来源筛选不改全局源） | 🟡 B4 #29 | 🟡 同左 | 🟡 同左 | 🟡 同左 | 🟡 同左 | 🟡 同左 |
| 14 | 历史（统一入口/来源筛选/清空范围） | 🟡 B3 #28（Room；现只读当前源、清空全库） | 🟡 B3 #28（JSON 历史；现主菜单页读不到，统一页已写未接） | 🟡 B3 #28（Room，当前源） | 🟡 B3 #28（Room，当前源） | 🟡 B3 #28（JSON 历史，同 nhentai） | 🟡 B3 #28（JSON 历史，同 nhentai） |
| 15 | 下载（列表/暂停/多选 site+gid/已完成卡片） | 🟡 批次一 f3cca1c（已提待验收；旧 SpiderQueen 路径在用） | 🟡 未排期/待接（独立 `NhentaiDownloads` JSON；现下载页不列；`UnifiedDownloads` 已写未接） | 🟡 批次一 f3cca1c | 🟡 批次一 f3cca1c | 🟡 批次一 f3cca1c（多话下载） | 🟡 未排期（仅 `JmDownloader` 缓存预热，无队列/清单；`UnifiedDownloads` 无条目，需拍板是否做正式下载） |
| 16 | 阅读进度与 WebDAV 同步 | 🟡 铁匠数据 ②③（本地统一进度已写；同步镜像待复审/验收） | 🟡 铁匠数据 ②③ + 已知边界：仅读过、未收藏/未下载时 GALLERIES 无行，进度不进快照 | 🟡 铁匠数据 ③（Room/ProgressStore 口径对齐待验） | 🟡 铁匠数据 ③（同 hitomi） | 🟡 铁匠数据 ③ + 已知边界（同 nhentai） | 🟡 铁匠数据 ③ + 已知边界（同 nhentai） |
| 17 | 相关推荐 | 🟡 B3 #16（已有） | 🟡 B3 #16（已有） | 🟡 B3 #16（已有） | ❔ 未核对（main 无区块；源是否提供未核） | 🟡 B3 #16（已有） | ❔ 未核对（main 无区块；源是否提供未核） |
| 18 | 预览图 | ✅ 详情预览区（样式随 #16） | ✅ 详情预览区（样式随 #16） | ❔ 未核对（main 无预览区） | ❔ 未核对（main 无预览区） | ❔ 未核对（main 无预览区） | ❔ 未核对（main 无预览区） |

**统计：** ✅18 · 🟡77 · 🟠2 · ⚪4 · ❔7（共 108 格）。

---

## 2. 逐行核对依据（当前 main）

1. **搜索入口**：`SearchPageScreen.kt:535-544` `SearchTarget` 含全部源+六源；`SearchPageScreen.kt:223-224` 按源取排序/语言；`SearchResearch` 六段含禁漫（`SourceResearchScreen.kt:389-486`）。
2. **筛选/排序**：`SearchFilter.kt:45-70`：排序仅 NHENTAI/JM/PICACG，语言仅 EH/NH/HITOMI，E 站高级项专属（`SearchPageScreen.kt:272-316`）。各源列表自行筛选：nhentai 日期（`NhentaiListScreen.kt:156-166`）、hitomi 标签 chip（`HitomiListScreen.kt:161`）、绅士分类（`HtmangaListScreen.kt:152-156`）、哔咔分类（`PicacgListScreen.kt:157-175`）、禁漫分类/排序（`JmListScreen.kt:94-97,147-149`）；样式/位置不统一。
3. **全源结果**：`SourceResearchScreen.kt` 当前六段按固定源序铺开、分页错误与首屏错误未拆、结果页改词需返回；批次一 #5 保位与 B2 #13/#14/#15 未进 main；#19 的 7 枚全名 chip 已在 main。
4. **列表卡片**：`GalleryList.kt:122-181`（E 站 detail 自适应列 + 封面网格）；`SourceResearchScreen.kt`、`HitomiListScreen.kt:192`、`NhentaiListScreen.kt:314`、`HtmangaListScreen.kt:184`、`PicacgListScreen.kt:215`、`JmListScreen.kt:217` 仍是 `GridCells.Fixed(3)`；`HtmangaListScreen` 页数/合集问题由铁匠 0P 任务（t_c21b0bb4）处理中。
5. **列表回显**：E 站 `GalleryListScreen.kt:545-552` `onPostScroll` 连续收起/回显；另外五源 `HitomiListScreen.kt:90-98` 等为 `headerHidden = firstVisibleItemIndex>0 || firstVisibleItemScrollOffset>300`（`searchBarOffsetY = if (headerHidden) -600 else 0`），只在回顶附近才显示；已登记六源上滑回显待办 + B2 #7。
6. **标签可点**：E `GalleryDetailContent.kt` `GalleryTags`；nhentai `NhentaiDetailScreen.kt:179,294-295` `onTagClick`；hitomi `HitomiDetailScreen.kt:323-327` `TagPill(onClick=onTag)`；禁漫 `JmDetailScreen.kt:461-464` `AssistChip(onClick=onSearch)`；绅士漫画 `HtmangaDetailScreen.kt:226-239` 仅 `Text` 胶囊无点击；哔咔 `PicacgDetailScreen.kt:347` 仅 `joinToString` 纯文字。
7. **作者可点**：E `GalleryDetailContent.kt:220-227` `onUploaderChipClick`；nhentai `NhentaiDetailScreen.kt:411-442` 画师逐个 `clickable`；禁漫 `JmDetailScreen.kt:295-330` 作者逐个 `clickable`；hitomi `HitomiDetailScreen.kt:215-222` 主色 `作者：…` 无点击；绅士漫画 `HtmangaDetailScreen.kt:193-200` 纯 `上傳者：…`；哔咔详情无作者字段展示（`PicacgDetailScreen.kt:324-352` 只有标题/副标题/页数/标签）。
8. **详情模板**：六源操作行分别为 `GalleryDetailContent.kt:304-374`（E 多按钮/图标组）、`NhentaiDetailScreen.kt:248-279`（FilledTonal×2+Button）、`HitomiDetailScreen.kt:275-289`、`HtmangaDetailScreen.kt:205-223`（Outlined×2+Button）、`PicacgDetailScreen.kt:376-391`（Outlined+Button；收藏在顶栏 `TextButton` `/`:136`）、`JmDetailScreen.kt:383-418`（FilledTonal×2+Button）；编号复制/更多菜单未统一（#18 未做）。
9. **章节/多话**：`gallery/PageLoader.kt:451-463` `chapters/currentChapterIndex/switchChapter`；只有 `JmPageLoader.kt:88-96`、`PicacgPageLoader.kt:82-90` 覆盖 chapters；`HtmangaPageLoader` 不设章节（合集按整本页流）；E/NH/hitomi 单本无章节。
10. **阅读入口**：批次一 `f3cca1c` 修「重读→第一页/续读上次页/开始第一页」并在详情按钮接线（巡检已审通过）；`CommonOperations.kt:413-432` 的 `navToReader` 对 NH/JM/哔咔还有参数/续读缺口，领航已派追加修（t_a0f52739）；长按续读菜单未做，留后续。
11. **阅读器**：六源共用 `ReaderScreen.kt`；`PageLoader.chapters` 只 JM/哔咔有；阅读器首次引导 #20、整本/单页错误页 #21、（快捷条能力 #22）未进 main；禁漫在换源映射之外（`QueryMapping.kt:12-25` 无 JM；`ReaderScreen.kt:499` 注释同）。
12. **收藏能力**：`SourceFavoritesRegistry` 实现只有 `EhSourceFavorites`、`NhentaiSourceFavorites`、`JmSourceFavorites`、`PicacgSourceFavorites`；hitomi/绅士漫画走 `LocalFavoriteToggle`（`HitomiDetailScreen.kt:139`、`HtmangaDetailScreen.kt:127`，无账号）；E 站 `GalleryDetailContent.kt:521-534` 本地+网络两轴；哔咔 `PicacgDetailScreen.kt:217-246` 本地收藏 + 网络收藏；nhentai `NhentaiDetailViewModel.kt:66-89` 只调 `NhentaiApi.setFavorite`（站内）；禁漫 `JmDetailScreen.kt:157-178` 只调 `JmApi.toggleFavorite`（站内，未登录跳登录；FavoriteMirror 只见角标镜像，无本地收藏）。
13. **收藏页**：`SourcePager.kt:290-291` 仍进旧 `FavouritesScreen`；顶部 `FavoritesScreen.kt:214` `SourceTabStrip()` 改全局 `contentSource`，`FavoritesViewModel.kt:40` 构造期缓存 `site`；`UnifiedFavoritesScreen.kt` 已存在但只在 `MainActivity.kt:175` 有未使用 import，无入口。
14. **历史**：`SourcePager.kt:287-288` 仍进旧 `HistoryScreen`；`HistoryScreen.kt:85-90` 只按 `Settings.contentSource` 查 Room、`:117` `EhDB.clearHistoryInfo()` 全库清空；E/hitomi/绅士漫画写 Room（`HitomiPageLoader.kt:81`、`HtmangaPageLoader.kt:61`）；nhentai/禁漫/哔咔写各自 JSON（`UnifiedHistory.kt:271-275`），`UnifiedHistoryScreen.kt` 六源聚合已写但入口未接（`MainActivity.kt:176` import 未使用；`UnifiedHistoryScreenDestination` 无 navigate 调用）。
15. **下载**：`SourcePager.kt:293-294` 进旧 `DownloadsScreen`，只读 `DownloadManager.downloadInfoList`（`:282,369,393`）；`SourceDownloaders` 只注册 Hitomi（`HitomiDownload.kt:36`）、绅士漫画（`HtmangaDownload.kt:39`）、哔咔（`PicacgDownloader.kt:165`）；E 站走旧 SpiderQueen（`SourceDownloaders.kt:34` 注释）；nhentai 走 `NhentaiDownloads` JSON（`UnifiedDownloads.kt:148-172`）；禁漫 `JmDownloader.kt:12-17` 仅缓存预热，`UnifiedDownloads.kt:58,182` 明说它对聚合贡献空列表。`UnifiedDownloadsScreen` 只有未使用 import（`MainActivity.kt:174`）。
16. **进度与同步**：六源 PageLoader 都设 `progressSite/progressId` 并写 `ProgressStore`（`gallery/PageLoader.kt:378-385`；`JmPageLoader.kt:74-76`、`PicacgPageLoader.kt:78-80`、`HitomiPageLoader.kt:47-48`、`HtmangaPageLoader.kt:44-45`、`NhentaiPageLoader.kt:118-119`；E 由基类 `progressSite` 取 `info`）；main 的 WebDAV PROGRESS 只读写 Room（`EhSyncStore.kt:31-35,69-78`），进度镜像/同步对齐在铁匠分支 `471c3c6`（巡检复审中）；`GALLERIES` 外键边界见铁匠回报（nhentai/哔咔/禁漫仅读未收藏未下载时不进快照）。
17. **相关推荐**：E `GalleryDetailContent.kt:268-272`（`EhRelatedLoader`）；nhentai `NhentaiDetailScreen.kt:174-175,` + `NhentaiRelatedRow`；hitomi `HitomiDetailScreen.kt:332-343` `relatedIds`；哔咔 `PicacgDetailScreen.kt:428-438`；绅士漫画/禁漫详情无该区块（源接口未核对）。
18. **预览图**：E `GalleryDetailContent.kt:267,836-886` `collectPreviewItems`；nhentai `NhentaiDetailScreen.kt:299-307,540` `PreviewItem`；hitomi/绅士漫画/哔咔/禁漫详情无预览区块（源是否提供未核对）。

---

## 3. 本轮已修（已提分支，含待真机验收；尚未进 main `bb92524`）

| 工作 | 分支 / 提交 | 内容 | 证据状态 |
|---|---|---|---|
| 批次一（码匠） | `fix/ops-batch1`：`f3cca1c` + `6baa046` | 重读/续读起页语义（六源详情+PageLoader）；历史/收藏/结果等入口改 `navToDetail`（NH/JM 补路由）；单本暂停改 `stopDownload(site,gid)`、多选/列表 key 全改 `site:gid`；下载空态区分（无下载/搜索无结果/筛选无结果/加载中）；已完成卡片不再触发下载而进阅读；`CommonOperations` 两处删除改带站重载；右下菜单顺序（站点项+分类在上、固定入口沉底）+ 纯函数单测 | 巡检结论**可合并**，附低风险（清空搜索绕过 `onExpandedChange` 使 FAB 隐藏）与中风险既有缺口（`navToReader` 对 NH/JM/哔咔）→ 领航已派追加修（t_a0f52739）。`f3cca1c` 629 单测、`6baa046` 631 单测 + spotless 过；**未真机验收**，追加提交未见 |
| 铁匠六项数据 | `fix/data-progress-sync`：`d4d5424`（①重置范围+②写盘原子串行）、`471c3c6`（③同步口径）、`b46982a`（④收藏 site+gid）、`390d17e`（⑤镜像增量节流）、`40a8b7a`（⑥更新重试+403/双源短路） | 重置只清已下载站点+gid 并统一清 Room/ProgressStore/三源 history；写盘串行+原子替换；WebDAV PROGRESS 镜像 ProgressStore/history；收藏状态/详情缓存按 site+gid；LocalMirror 按 key 增量+150ms 节流；更新成功才记时间、失败 30 分钟退避（下次启动）、403 文案、双源新仓优先 | 铁匠报 app **634/634** + core:common 310/310 + spotlessCheck 通过；**巡检复审中**（本轮未由质检真机验）；已知边界：③仅同步 GALLERIES 中已有的 `(site,gid)`，nhentai/哔咔/禁漫仅读未收藏未下载的进度不进快照；⑥自动重试仅下次启动触发 |
| 绅士漫画合集 0P | 铁匠侧 `t_c21b0bb4`（进行中，未交付） | 查列表/搜索合集 `pageCount` 来源、真实总页数与详情一致；拿不到不显示 0P/假数；待回报方案与分支 | 未完成，无 commit |
| 设计规范 | `docs/ux-review-1218`：`UX-REVIEW-1218`（ac15d30）、`THEME-SKIN-1218`（112f14c） | B2/B3/B4 设计与验收判据、设置重组、纸风皮肤 token | 文档已提，不影响功能矩阵 |

**违反/备注**：上表均为分支状态，未合并；「可统一待修」中批次一/铁匠数据/0P 相关项已在途，不再重复派工。`UX-REVIEW-1218` §29 句子「本地收藏（离线可用、六源都有本地收藏）」与 main 事实不符（NH/JM 缺本地收藏操作），需随 #29 实施修正。

---

## 4. 已知差异与后续批次对照

| 差异/缺口 | 现状（事实） | 去处 |
|---|---|---|
| 搜索筛选/排序布局 | 六源支持字段不同（见矩阵 #2）；当前 `SearchPageScreen` 把可用项全平铺，全部源也显示筛选 | B2 #10（按源显隐+全部源收起筛选+高级折叠计数） |
| 全源结果先有效、错误拆分、改词、保位 | main 平铺六段；首屏失败/分页失败共用；改词要退回；结果/切源位置未完整保 | 第二批 #5 + B2 #13/#14/#15（同一状态机，需一起做） |
| 列表列数/卡片信息 | 五源（含结果页/禁漫收藏）仍 `Fixed(3)`、6dp 间距；0P/0 星/空作者/单位混用；E 卡片与其余两套 | B2 #8a/#9；绅士漫画 0P 由铁匠 0P 任务先给真页数，卡片端隐藏/显示规则由 #9 接 |
| 列表上滑回显 | 仅 E 连续跟手；其余五源是「离顶即藏，回顶才露」 | B2 #7 + 已登记「六源上滑回显」待办（同一项，合并排） |
| 标签/作者可点 | 绅士漫画标签胶囊不可点、上传者纯文字；哔咔标签纯文字；hitomi 作者主色不可点；哔咔作者未展示（未核对） | B3 #19（可搜的接当前源搜；无能力改普通文字，不造假） |
| 详情六源统一 | 三按钮样式/顺序/宽度不一致；哔咔收藏在顶栏；E 主操作是图标组；编号行/复制/更多菜单缺失；章节在禁漫评论后；区块顺序不齐 | B3 #16 + #18 + #17；#16 是前置（先抽公共 DetailHeader/DetailActionBar） |
| 收藏能力缺口 | NH/JM 只有站内收藏（需登录），无本地收藏操作；hitomi/绅士漫画无账号只能本地；E/哔咔双轴可用 | 领航/所有者拍板：B4 #29 是否给 NH/JM 补本地收藏；hitomi/绅士漫画视为源限制。收藏页两轴统一仍走 B4 #29 |
| 收藏页入口/来源筛选 | `UnifiedFavoritesScreen` 已写未接；旧 `FavouritesScreen` 顶部 `SourceTabStrip` 改全局源、ViewModel 构造期捕获 site | B4 #29：接统一页（或改造旧页）改用页内来源筛选，不改 `Settings.contentSource` |
| 历史 | 旧 `HistoryScreen` 只读当前源 Room、清空清全库；NH/哔咔/禁漫历史在 JSON 看不到；`UnifiedHistoryScreen` 已写未接 | B3 #28：接 `UnifiedHistory` 统一页/补来源筛选与清空范围、来源分组、继续阅读；按站清历史接口若缺由铁匠补 |
| 下载模型差异 | E 旧 SpiderQueen；hitomi/绅士漫画/哔咔走 SourceDownloader；nhentai 独立 JSON 不在现下载页；禁漫仅缓存预热无清单；`UnifiedDownloadsScreen` 未接 | 批次一覆盖 E/hitomi/绅士漫画/哔咔的暂停/多选/已完成卡/空态；Nhentai/JM 清单是否做、是否接入统一页 → 所有者/领航拍板（未排期） |
| 章节/多话 | 仅禁漫/哔咔有章节结构；`PageLoader` 已抽象 chapters；禁漫章节区在评论后、两者无统一章节导航条/目录定位/倒序 | 禁漫 B3 #17；哔咔+禁漫 B4 #23；E/NH/hitomi/绅士漫画不适用 |
| 阅读器 | 共用 `ReaderScreen`，但缺首次手势引导、整本/单页错误恢复、快捷条按源能力接全（非 E 站 `GalleryInfo` 缺失导致收藏/下载禁用）；禁漫无换源 | B3 #20/#21、B4 #22；#23 仅多话源；禁漫换源源限制⚪ |
| 预览图/相关推荐 | 预览区仅 E/nhentai 有；其它四源 main 无（源能力未核，用户已说不强求）；相关推荐 E/NH/hitomi/哔咔有，绅士漫画/禁漫无（未核） | 预览不强求，未核对项待巡检/源码核查；相关推荐不新增假数据；若后续确认接口再补 |
| 本地/站内收藏、进度同步 | 见 §3；铁匠 ③ 的 GALLERIES 外键边界与 ⑥ 30 分钟退避只在下次启动 | 巡检复审 + 质检真机后再进矩阵「已统一」；边界是否继续补需领航定 |

---

## 5. 给巡检/质检的复核点（本表未验证）

- 本表全部为 **main `bb92524` 静态核对**，未上真机；「已统一」18 格中 E 上滑回显依据用户 12-18 早反馈 + 代码连续滚动，仍需多源真机复验。
- 批次一/铁匠分支/铁匠 0P 的测试与验收结果**未在本表重复背书**，以领航收到的巡检/质检回报为准；其中 13 行「已提待验收」在合并前不要对外说已统一。
- 未核对 7 格（哔咔作者、绅士漫画/禁漫相关推荐、四源预览图）需查源接口或真机再定，不要把「未实现」写成「源没有」。
- `Unified*Screen` 目前没有任何 `navigate` 调用（只出现在 `MainActivity` 未使用 import），若领航已另有分支接入，合并前请再核我的「未接菜单」结论。
