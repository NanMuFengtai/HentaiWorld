# 六源详情页统一（#16a / #18 / #19）实施说明

- 依据：`docs/design/UX-REVIEW-1218.md` §3 #16–#19（#16 已获批，拆 16a 头+操作行、16b 区块顺序与文案清理）。
- 核对基线：main `247f866`（2026-12-19 只读静态核对，未跑真机）。
- 能力结论以铁匠已落盘的 `docs/design/DETAIL-CAPABILITIES-1219.md` 收口（标签/作者/编号/链接/跨源搜索）；该表未联网实测的边界项（nhentai、禁漫的作品链接）本文按它的建议标 **⚑**。其余为代码可确认。
- 本批范围：顶栏 + 信息头（含编号行）+ 操作行 + 更多菜单（#18）+ 标签/作者显示规则（#19）。**不做** #16b 的段落重排、#17 章节前置/倒序/定位、不改 ViewModel/数据模型/搜索接口/下载与收藏体系。

## 0. main 上已经做了的（别重做）

commit `1f78b2f` 已加入 `ui/screen/detail/DetailChrome.kt`：

- `DetailTopBar(title, onBack, actions)`：hitomi、绅士漫画、nhentai、禁漫、哔咔五页已用上，状态栏 inset 已由 M3 默认处理。
- `DetailStyle`：左右 16、上 8、封面 116dp、封面间距 14、块间距 10、底 24；`DetailContentPadding` / `detailContentPadding()`。
- **与 #16 的一处偏差**：#16 写封面 100–110dp，main 已统一为 116dp（`DetailChrome.kt:60-63`，注释说明 116 是 E 站原值）。建议沿用 116，不再动六处；其余按 #16。
- E 站详情仍是 `MediumFlexibleTopAppBar` 大标题（`GalleryDetailScreen.kt:176-188`），未迁 `DetailTopBar`。

## 1. 六源现状（逐源，带位置）

| 源 | 页面 | 顶栏现状 | 信息头现状 | 操作行现状 | 编号/复制 | 备注 |
|---|---|---|---|---|---|---|
| E-Hentai | `ui/screen/GalleryDetailScreen.kt` + `GalleryDetailContent.kt` + `ui/main/GalleryDetail.kt` | `MediumFlexibleTopAppBar`，标题=作品名（可折叠）；actions=AppBarRow 分享/添加标签/刷新/清图片缓存/其它应用打开/导出 CBZ，常用 2 个 + 溢出 ⋮（`:176-289`） | `ElevatedCard`：封面卡 + 信息卡（语言/大小/收藏数/页数/发布时间，点开 `GalleryInfoBottomSheet`）+ 分类 AssistChip + 上传者 AssistChip（`GalleryDetail.kt:50-144`）。**标题不在头里，只在顶栏** | 下载(FilledTonal) + 阅读(Button)，1:1（`GalleryDetailContent.kt:307-322`）；横屏另一套（`:373-394`）。**收藏在下方图标排**（收藏/相似/压缩包/种子，`:520-569`） | 头部无编号行；`gid` 可从信息卡/URL 得；无复制入口（仅标签长按复制） | 标签可搜（`:755-813`）；上传者可搜（`:224-231`）；预览网格、相关推荐、评论、次级图标排在头后 |
| nhentai | `ui/screen/nhentai/NhentaiDetailScreen.kt` | `DetailTopBar` 标题=作品名（`:142-148`） | `DetailHeader`：封面 116（共享元素）、`displayTitle`、日文副标题、作者行（artist 无则 group，逐个可点，primary，内边距仅 2dp→触控不足）、右列 ♥收藏/页数/#id/上传日期（`:376-488`） | FilledTonal 下载(有完成/进度文案+图标) + FilledTonal 收藏(心形图标) + Button 阅读，1:1:1（`:251-297`）；未登录点收藏跳账号页（`:174-176`） | 头内显示 `#id`，不可复制 | 标签分组可点（`:499-518`）；预览网格（`:305-321`）；相关推荐 |
| hitomi | `ui/screen/hitomi/HitomiDetailScreen.kt` | `DetailTopBar` 标题=作品名或 `hitomi`（`:104-105`） | 封面 116、标题、`作者：a / b`（primary 色但**不可点**）、右列 页数/#id/语言/类型（`:195-254`） | Outlined 下载 + Outlined 收藏 + Button 阅读，1:1:1（`:266-292`）；无下载状态 | 头内 `#id`，不可复制 | 标签按命名空间分组可点（`:294-326`）；相关推荐（`:328-363`）；**无作者搜索入口但现有 tag 路由可接** ⚑ |
| 绅士漫画 | `ui/screen/htmanga/HtmangaDetailScreen.kt` | `DetailTopBar` 标题=作品名或 `绅士漫画`（`:89-90`） | 封面 116、标题、`NP · kind`、`上傳者：xxx`（`:153-198`）；`SourceGalleryDetail` 里 `artists` 为空、`uploader` 有值（`HtmangaSource.kt:87-102`） | Outlined 下载 + Outlined 收藏 + Button 阅读，1:1:2（`:200-220`）；无下载状态 | 无编号行；`gallery.id` 是数字字符串 | 标签是**不可点的胶囊**（`:222-239`）；详情无日期（`HtmangaSource.kt:88-98` 未填 `publishedAt`）；`relatedIds` 已解析但页面未展示 |
| 哔咔 | `ui/screen/picacg/PicacgDetailScreen.kt` | `DetailTopBar` 标题固定 `哔咔` + 右侧 TextButton 收藏/已收藏（开收藏弹窗，`:138-148`、`:214-264`） | 封面 116、标题、`subtitle`（=作者，`PicacgMapper.kt` 的 `subtitle = comic.author`）、页数+话数、标签整行纯文字（`:308-351`）；`artists`（comic.author）有值但页面没用 | Outlined「下载本子」 + Button 阅读/续读，1:1（`:353-398`）；收藏不在操作行 | 无编号行；`id` 为 24 位 hex，不能 `toLong()`（`SourceGalleryEntity.kt:18`） | 章节行有三态（`:480-537`）；相关推荐（空时显示「暂无相关推荐」，`:420-448`）；收藏弹窗含本地/网络两轴 |
| 禁漫 | `ui/screen/jm/JmDetailScreen.kt` | `DetailTopBar` 标题=作品名或 `禁漫`（`:136-142`） | 封面 116、标题、作者行（逐个可点→关键词搜索，内边距 2dp）、右列 ♥喜欢/观看/`JM<id>`/页数·话数（`:268-365`） | FilledTonal 下载(会话内进度/已下载) + FilledTonal 收藏 + Button 阅读，1:1:1.2（`:367-438`）；未登录点收藏跳登录页（`:164-166`） | `JM<id>` 仅长按复制（Toast）、短按空操作（`:343-356`） | 简介 → 标签(AssistChip 可点) → 评论 → 章节（`:440-572`；章节后置归 #17）；标签标题是 primary 色（`:458-461`） |

**跨源共性问题**

1. 顶栏不统一：标题有作品名/源名两种，四个源的作品名在顶栏和头里重复，E 站头里根本没有标题；只有 E 有 ⋮（还是溢出按钮），其它源无更多菜单。
2. 操作行：按钮组合（E/哔咔只有 2 个，收藏在别处）、样式（Outlined/FilledTonal/Button 混搭）、权重（1:1、1:1:1、1:1:2、1:1:1.2）、下载状态（只有 E/nhentai/禁漫有，且口径不同）都不一致。
3. 信息头字段不齐：编号行只有 hitomi/nhentai/禁漫显示；日期只有 E/nhentai；作者可点性不一。
4. 五源大量硬编码中文/简繁混用：`下载`、`收藏`、`已收藏`、`标签`、`評論`、`章節`、`上傳者`、`相關推薦`、`描述`、`暂无相关推荐`、`已複製` 等。
5. 五源文案/标题里的作品名都在顶栏，改「作品详情」后务必把标题接进信息头，别丢。

## 2. 统一组件（新增在 `ui/screen/detail/`，只抽展示，不碰 ViewModel/数据模型）

建议拆成 `DetailChrome.kt`（已有：顶栏+尺寸）、`DetailInfoHeader.kt`、`DetailActionBar.kt`、`DetailMenu.kt`、`DetailTags.kt` 五个文件；文案全走字符串资源。

### 2.1 顶栏

- 六源统一 `DetailTopBar(title = stringResource(R.string.detail_title), onBack, actions = { DetailMoreButton(...) })`；`DetailTopBar` 已有 `actions` 槽，不用改签名。
- **E 站改用 `DetailTopBar`**（移除 `MediumFlexibleTopAppBar` + `AppBarRow`），标题进信息头；`MoreVert` 图标统一在 `IconButton` 里，`contentDescription = stringResource(R.string.more)`。
- 长按标题与点 ⋮ 打开同一份菜单：给 `DetailInfoHeader` 的标题加 `combinedClickable(onClick = {}, onLongClick = { 展开菜单 })`（E 站 `onClick` 留给「打开信息面板」）。

### 2.2 `DetailInfoHeader`

```kotlin
@Composable
fun DetailInfoHeader(
    cover: @Composable () -> Unit,          // 各源原封面组件放进来（E 的 EhThumbCard、NH 的 SharedElementBox 不动）
    title: String,
    onTitleLongClick: (() -> Unit)? = null,
    onHeaderClick: (() -> Unit)? = null,    // 仅 E：点信息头打开 GalleryInfoBottomSheet
    subtitle: String? = null,               // nhentai 日文副标题
    author: (@Composable () -> Unit)? = null, // 可搜=DetailAuthorLink；不可搜=普通 Text
    meta: String? = null,                   // 「来源 · 语言 · 页数/话数」，有才拼
    displayId: String? = null,
    copyId: String? = null,                 // 与 displayId 同有同无
    onCopyId: (() -> Unit)? = null,
    infoLine: String? = null,               // 「时间 · 大小 · 收藏数」类，有才拼
    extra: (@Composable () -> Unit)? = null, // 源特有，如 E 的分类 chip
)
```

布局：`Row`(cover 116dp、0.72 纵横比、圆角 12dp；间距 14dp) + `Column(weight 1)`：标题 `titleMedium` 最多 3 行省略 → `subtitle` `bodySmall onSurfaceVariant` → `author` → `meta` `labelMedium onSurfaceVariant` → 编号行 → `infoLine` `labelMedium onSurfaceVariant`；`extra` 放 `Row` 下方（全宽）。
- 编号行：`Text(stringResource(R.string.detail_label_id, displayId), labelMedium, onSurfaceVariant)` + `IconButton`（24dp `ContentCopy`，48dp 触控区，`contentDescription = stringResource(R.string.detail_copy_id)`），两者都调 `onCopyId`；行内无分隔线。
- 不出现空占位：无 author/meta/infoLine 对应参数传 `null` 整行不渲染；无 id 不传编号行（当前六源都有数字/短 id）。
- 复制反馈：`addTextToClipboard(copyId)` 后用页面 `LocalSnackBarHostState` 显示 `detail_copied_id`（`%1$s` = displayId）。Android 13+ 系统提示与 Snackbar 会同时出现（已接受，见 #18 不做）。

**各源信息头填法**

| 源 | title（复制用完整值） | subtitle | author 槽 | meta | 编号 display / copy | infoLine | extra |
|---|---|---|---|---|---|---|---|
| E-Hentai | `galleryInfo.title` | — | 上传者非空且非 `(Disowned)`：`DetailAuthorLink` 调现有 `onUploaderChipClick`（`GalleryDetailContent.kt:224-231`），左侧屏蔽上传者小图标保留；空/`(Disowned)` 为普通文本或整行不显示 | `E-Hentai · <language> · <N> 页`（有才拼） | gid / gid | `<posted> · <size> · <N> 收藏`（有才拼） | 分类 chip（现有 `AssistChip`，保留可点） |
| nhentai | `detail.displayTitle` | `title.japanese`（≠english 时） | artist（无则 group）逐个 `DetailAuthorLink` → 现有 TAGGED 路由 | `nhentai · <num_pages> 页` | id / id | `<yyyy-MM-dd> · <N> 收藏` | — |
| hitomi | `gallery.title` | — | `detail.artists` 逐个 `DetailAuthorLink` → 现有 `HitomiListScreen(mode=TAGS, tagNamespace="artist", tagName)`（铁匠已确认路由可工作） | `hitomi · <language> · <N> 页`（kind 有则并入末尾） | `gallery.id` / 同 | `publishedAt` 有则显示日期（现在有数据没展示） | — |
| 绅士漫画 | `gallery.title` | — | `detail.uploader` 非空：普通文本（无作者字段，上传者无搜索参数，铁匠已确认） | `绅士漫画 · <N> 页 · <kind>`（kind 现有） | `gallery.id` / 同 | —（详情无日期字段） | — |
| 哔咔 | `gallery.title` | —（`subtitle` 是作者，不重复显示） | `detail.artists`（=comic.author）：普通文本（无按作者搜索接口；铁匠已确认）。前缀用 `detail_author`，不再裸放 subtitle | `哔咔 · <N> 页[ · <N> 话]` | `id` 省略中间（如前 6 + … + 后 4）/ **完整 id** | — | 现有标签行纯文字暂放 `extra`；`category` 命名空间见 §2.5 / §6 |
| 禁漫 | `album.name` | — | `album.author` 逐个 `DetailAuthorLink` → 现有 `onSearch`（JmList 关键词） | `禁漫 · <N> 页[ · <N> 话]` | `JM<albumId>` / 同 | `<N> 喜欢 · <N> 观看` | — |

- 来源名一律用现有本地化资源（`search_source_*` / `jm_site`），不写中文常量。
- E 的 `onGalleryInfoCardClick` 保留：信息头整体可点（`onHeaderClick`），标题长按开菜单；底部 `FlowRow` 里只把**收藏**移走，相似/压缩包/种子保留原位。

### 2.3 `DetailActionBar`

```kotlin
data class DetailDownloadUi(@StringRes val labelRes: Int, val enabled: Boolean, val loading: Boolean = false)
@Composable
fun DetailActionBar(
    download: DetailDownloadUi,
    favorite: Boolean?,                 // null=该源无收藏（当前六源都有，不会传 null）；true=已收藏
    readLabel: String,
    readEnabled: Boolean = true,
    onDownload: () -> Unit,
    onFavorite: () -> Unit,
    onRead: () -> Unit,
)
```

- 一行三按钮，`Arrangement.spacedBy(8.dp)`，高度 `heightIn(min = 48.dp)`，内边距 `PaddingValues(horizontal = 8.dp, vertical = 10.dp)`；权重 **下载 1 : 收藏 1 : 阅读 2**；阅读 `Button`（primary 实心），下载/收藏 `OutlinedButton`。`favorite == null` 时收藏不渲染、下载仍 1、阅读仍 2。
- 收藏：`Icon(if (favorite) Icons.Default.Favorite else Icons.Default.FavoriteBorder, 18.dp)` + 4dp + `Text(if (favorite) detail_favorited else favourite)`；收藏中/未登录**不禁用按钮**，点击后由各自逻辑决定弹窗或 Snackbar。
- 下载图标：`loading` 时在文字前放 16dp `CircularProgressIndicator`（2dp 线宽）；`enabled=false` 时按钮禁用。文字单行；按钮文字过长时允许省略（优先保证数字不截断；360dp/英文/大字体实测补）。
- 文案：未下载 `download`；进行中 `download_state_downloading`（中文「下载中」，配进度圈，不加省略号，复用现有 12 语种翻译）；完成 `download_state_downloaded`；失败 `action_retry`；暂停 `download_state_paused`（可点继续）。

**下载状态映射（纯函数，放 `DetailActionBar.kt`，单测锁）**

```kotlin
fun detailDownloadUi(state: Int, archiving: Boolean = false): DetailDownloadUi = when (state) {
    DownloadInfo.STATE_INVALID -> DetailDownloadUi(download, enabled = true)
    DownloadInfo.STATE_NONE -> DetailDownloadUi(paused, enabled = true)          // 已暂停 → 点击继续
    DownloadInfo.STATE_WAIT, DownloadInfo.STATE_DOWNLOAD ->
        DetailDownloadUi(if (archiving) archiving else downloading, enabled = false, loading = true)
    DownloadInfo.STATE_FINISH -> DetailDownloadUi(downloaded, enabled = false)
    DownloadInfo.STATE_FAILED -> DetailDownloadUi(retry, enabled = true)
    else -> DetailDownloadUi(download, enabled = true)
}
```

点击规则：`INVALID`/`NONE`/`FAILED` → 调各源现有 `startDownload(false, …)`（E 用 `galleryDetail.galleryInfo`）；其余状态按钮禁用不响应。**行为变化（按 #16）**：E 站原来「点已下载/下载中 → 确认移除下载」不再保留，删除在下载页做；下载页现有多选删除覆盖此需求。

| 源 | 能接的状态 | 接法 |
|---|---|---|
| E | 全五态 | `DownloadManager.collectDownloadState(site, gid)`（`GalleryDetailContent.kt:200`）+ `archiving`；横屏分支 `:373-394` 也换成本组件 |
| hitomi / 绅士漫画 | 全五态 | 同上，用 `DownloadManager.collectDownloadState(SiteKey.*, gid)`（gid 均数字）；现无状态是缺口，本批补上 |
| nhentai | 三态 | `download.completed` → 已下载禁用；`NhentaiDownloads.isDownloading(id)` → 下载中禁用+进度圈；有未完成记录但不在下载 → 重试可点；无记录 → 下载 |
| 禁漫 | 会话三态 | `downloading` → 下载中禁用+进度圈；`downloadTotal>0 && done>=total` → 已下载禁用；其余下载可点。**已知局限**：`JmDownloader` 只下当前/第一话且无清单，重启后不记得已下载（见 SIX-SOURCE §0），本轮不扩下载模型 |
| 哔咔 | 整本无状态 | 主按钮固定「下载」可点（沿用 `onDownload`，文案由「下载本子」统一为「下载」）；章节行三态不动。可选：所有话 `chapterDownloads` 都完成时显示已下载禁用（不在本批硬要求） |

**收藏接法**

| 源 | 选中判据 | 点击行为 |
|---|---|---|
| E | `favSlot != NOT_FAVORITED` 或 `localFavorited`（`GalleryDetailContent.kt:528-535`） | 原 `modifyFavorites(galleryDetail)`（默认夹一键收藏；未设默认夹弹 10 夹/本地/互转弹窗），成功 Snackbar 不变 |
| nhentai | `vm.favorited == true` | 已登录 → 原 `vm.toggleFavorite`；未登录 → Snackbar `detail_login_to_favorite`（nhentai）+ 动作 `detail_go_sign_in` → 原 `NhentaiAccountScreen`（不再点了直接跳页） |
| hitomi / 绅士漫画 | `LocalFavoriteToggle.isFavorited` | 原 `LocalFavoriteToggle.toggle`，Snackbar 文案保留 |
| 哔咔 | `vm.localFavorited`（本地轴选中即算已收藏） | 原 `favMenuOpen = true` 弹窗（本地/网络两轴不变） |
| 禁漫 | `JmFavorites.contains(id)` 或 `album.is_favorite` | 已登录 → 原 `JmApi.toggleFavorite`；未登录 → Snackbar `detail_login_to_favorite`（禁漫）+ 动作「去登录」→ 原 `JmLoginScreen` |

### 2.4 `DetailMenu`（#18）

```kotlin
enum class DetailMenuKey { COPY_TITLE, COPY_ID, COPY_LINK, SHARE, SEARCH_TITLE, EXTRA }
data class DetailExtraItem(val key: String, val label: String, val onClick: () -> Unit)

/** 纯函数，只算顺序与可见性，好写单测。 */
fun buildDetailMenuKeys(hasCopyId: Boolean, hasLink: Boolean, hasTitle: Boolean): List<DetailMenuKey>
// → [COPY_TITLE] + (COPY_ID) + (COPY_LINK) + [SHARE] + (SEARCH_TITLE)，不可用项整项不出现；EXTRA 由调用方追加在最后
```

- 组件：`DetailMoreMenu(expanded, onDismiss, items: List<DetailMenuItem>)` → `DropdownMenu`（锚在顶栏 ⋮ 或标题下方均可，长按标题时锚在标题）；菜单项文案、点击回调由页面按 key 映射。E 的 5 个源特有项作 `DetailExtraItem` 追加在最后（顺序保持现状：添加标签 → 刷新 → 清除图片缓存 → 在其它应用打开 → 导出 CBZ）。分隔线可选。
- 菜单项语义：
  1. **复制标题**：复制信息头完整标题（不复制省略后的显示文本）→ Snackbar `detail_copied_title`。
  2. **复制编号**：仅 `copyId != null`；同编号行复制 → Snackbar `detail_copied_id`。
  3. **复制作品链接**：仅能构造 canonical 链接时出现 → Snackbar `detail_copied_link`；构造失败不出现该行（`detail_no_link` 仅兜底）。链接来源见 §3。
  4. **分享作品**：`AppHelper.share(activity, if (link != null) "$title\n$link" else title)`；无链接只分享标题。E 原分享附带 `Settings.clipboardTextHashCode = url.hashCode()` 的副作用迁到这一步。
  5. **使用标题跨源搜索**：`title.isNotBlank()` 才出现。**直接** `navigator.navigate(SourceResearchScreenDestination(source = <当前源 SiteKey>, query = title.trim()))`（`SourceResearchScreen.kt:125-159`；`only` 默认 false → `ensureStarted()` 走 `loadAll()`，进页即全源分段）。不要走 `openUnifiedSearch`：它会把形如 `JM123456` 的标题当编号直达详情（`UnifiedSearchEntry.kt:21-27`），且 `origin` 只为高亮；禁漫传 `SiteKey.JM` 时 `researchSourceOfSiteKey` 回落 EH，不影响全源结果。
  - 源特有项：E 站追加五项（见上）；其他五源无追加。所有六源标准菜单至少含「复制标题」「分享作品」。

### 2.5 `DetailTags`（#19）

- `DetailTagChip(text, onClick, onCopy)`（实现签名；长按菜单在组件内弹「在当前来源搜索 / 复制标签」）：视觉统一胶囊（`tertiaryContainer`、圆角 999、`labelMedium`、`padding(h=12,v=4)`，视觉高约 28–32dp；绅士漫画原 `secondaryContainer` 一并统一到 `tertiaryContainer`）；外层 `Modifier.minimumInteractiveComponentSize().combinedClickable` 保证触控 ≥48dp，`FlowRow` 行距用 4–6dp 防相邻误触。
- `DetailPlainTag(text)`：`Text(labelMedium, onSurfaceVariant)`，无底色、无圆角、无点击——**不可搜的标签一律这条**（#19：看起来像按钮就必须能点）。
- `DetailAuthorLink(text, onClick)`：`primary` 色 `labelLarge`，`padding(h=4,v=8)` 或 `minimumInteractiveComponentSize()` 达到 ≥48dp 触控；不可搜的作者用 `Text(labelLarge, onSurfaceVariant)`、`DetailUploaderText` 同。
- 长按可搜标签弹小菜单两项：`detail_search_tag`（执行同一搜索）/ `detail_copy_tag`（`addTextToClipboard(tag)` + `copied_to_clipboard`）。a11y：可搜标签 `contentDescription` 用 `detail_search_tag` + 标签名（或 `onClickLabel`）。
- 点击只改搜索条件，不改收藏/下载、不切 `Settings.contentSource`；搜索跳转用各源现有路由。

**标签/作者落位（按当前代码）**

| 源 | 标签 | 作者/上传者 |
|---|---|---|
| E | 现有 `GalleryTags` + 长按菜单保留（已是可点胶囊+48dp 级触控），**不换**成 `DetailTagChip`，只确认触摸区 | uploader → `DetailAuthorLink` 调现有 `MODE_UPLOADER`；artist 等命名空间标签沿用标签点击 |
| nhentai | 现有 `TagGroups` 可点，每个 `<TagPill>` 的 `.clickable` 外层加 `minimumInteractiveComponentSize`（现在 4dp padding，约 36dp 高）；长按补「复制标签」；`tag.id <= 0` 的项退回普通文字（避免 `tag_id=0` 假结果） | artist（无则 group）→ `DetailAuthorLink` 调现有 `onTagClick`；触控同补 ≥48dp |
| hitomi | 现有命名空间胶囊 + `TagPill(onClick)` 可点，补 `minimumInteractiveComponentSize` | `artists` → `DetailAuthorLink` 调 `HitomiListScreenDestination(HitomiListArgs(mode = HITOMI_MODE_TAGS, tagNamespace = "artist", tagName = name))`；`HitomiSource.tagIds` 拼 `artist:<name>` 查索引（铁匠已确认 `HitomiIndex.namespacedIds` 支持 artist/group/character/series） |
| 绅士漫画 | 铁匠口径：可接但**只有关键词搜索**（`/search/?q=` 标题/作者/标签混搜，不是精确 tag 过滤；`QueryMode.TAGS` 只认分类，别用）。按 #19 接成可点 `DetailTagChip`：点击 `SourceResearchScreenDestination(source = SiteKey.HTMANGA, query = tag, only = true)`（单源关键词结果）；长按菜单同一套；实现记录与验收注明「非精确标签」。若领航要求只在精确标签时显示胶囊，则退 `DetailPlainTag` | `uploader` 普通文本（无 author 字段、无上传者搜索参数，铁匠已确认）；`上傳者：` 改 i18n |
| 哔咔 | `namespace=="tag"` 的自由标签：**普通文字**（`extra` 槽，严格口径，铁匠已确认无精确标签接口、关键词命中字段未验证）；`namespace=="category"` 是另一条精确能力（`PicacgListScreen(PICACG_MODE_CATEGORY, category=name)`），若从标签区拆出才做成胶囊，别拿 tag 冒充分类 → 16b 或顺手项见 §6 | `artists`（comic.author）**普通文本**（有值但无按作者搜索接口，铁匠已确认）；`creator.name` 可作上传者普通文本，本轮可不展示 |
| 禁漫 | `AssistChip` → `DetailTagChip`（点击→现有 `onSearch(tag)` 关键词），`标签` 标题改 `titleSmall` 默认色（去掉现在的 primary） | author → `DetailAuthorLink` 调现有 `onSearch(name)`；触控补 ≥48dp |

## 3. 编号、链接、标题数据来源

| 源 | displayId | copyId | canonical 链接 | 状态 |
|---|---|---|---|---|
| E-Hentai | `gid.toString()` | 同 | `EhUrl.getGalleryDetailUrl(gid, token)`（token 为空时不提供链接复制，分享只带标题） | 代码现成（`EhUrl.kt:110-113`） |
| nhentai | `id.toString()` | 同 | `https://nhentai.net/g/<id>/` | ⚑ 仓库无现成常量：新增纯函数 + 单测（铁匠建议），上线前真机点一次确认 |
| hitomi | `gallery.id` | 同 | `https://hitomi.la/galleries/<id>.html` | 已有格式（iOS 导出器 `CbzExporter.kt:56-58` 在用） |
| 绅士漫画 | `gallery.id` | 同 | `https://www.wnacg.com/photos-index-aid-<id>.html` | 已有格式（iOS 导出器在用）；用户自定镜像域名时不改 canonical，固定默认域名 |
| 哔咔 | `id`（>12 位时前 6 + `…` + 后 4 展示） | 完整 `id` | —（只有 API 域名，无作品网页模板） | 不构造 → 菜单不出现「复制作品链接」，分享只有标题 |
| 禁漫 | `JM<albumId>` | 同（保持现在长按复制的值） | `https://18comic.vip/album/<albumId>/` | ⚑ 新增纯函数；网页站有 Cloudflare 挑战、仓库内未验证，真机确认或按铁匠建议本轮隐藏该项、分享只带标题 |

- 标题复制用信息头完整标题：E `galleryInfo.title`（不用 `getSuitableTitle` 的省略）；绅士漫画 `gallery.title` 为空时兜底 `wnacg #<id>` 也算有效标题；其余同上表。

## 4. 替换顺序（每源一个 commit，先抽组件再换页）

1. **抽组件 + 单测**（不改观感）：`DetailInfoHeader` / `DetailActionBar` / `DetailMoreMenu` + `buildDetailMenuKeys` / `detailDownloadUi`；单测 `DetailMenuModelTest` 断言：有 id/链接时项次序、缺链接不出现、空标题不出现、EXTRA 永远在最后；`detailDownloadUi` 五态。跑 `:app:testDebugUnitTest` + `spotlessCheck`。
2. **绅士漫画**（最简，先验组件）：`HtmangaDetailScreen.kt` 换头/操作行/顶栏；标签换成可点 `DetailTagChip` → 单源关键词搜索 `SourceResearchScreenDestination(source = SiteKey.HTMANGA, query = tag, only = true)`（注明非精确）；`uploader` 普通文本 + i18n；下载状态接 `DownloadManager`；收藏 `LocalFavoriteToggle`。
3. **hitomi**：换头（加作者链接、日期、编号+复制、⋮ 菜单）；操作行加状态。
4. **nhentai**：`DetailHeader` → `DetailInfoHeader`（保留封面共享元素/日文副标题），下载按钮三态，收藏未登录改 Snackbar，标签触控，保留预览网格/相关推荐与 `LazyVerticalGrid` 结构。
5. **禁漫**：换头（编号复制、作者触控、⋮）、操作行（状态文案统一）、`AssistChip`→`DetailTagChip`；简介/评论/章节顺序本批不动。
6. **哔咔**：顶栏去收藏按钮、收藏进操作行（原弹窗不变）、下载文案统一、信息头换新（作者、编号、标签暂留 extra）、阅读权重 2；章节/相关推荐不动。
7. **E-Hentai（最后，改动最大）**：`GalleryDetailScreen.kt` 顶栏换 `DetailTopBar`+⋮（原 6 个工具进 EXTRA）；`GalleryDetailHeaderCard` 改 `DetailInfoHeader`（标题进头、编号行、上传者链接、分类 chip 走 extra、infoLine、`onHeaderClick` 保留 BottomSheet）；`BelowHeader` 收藏移出 FlowRow；两处操作行（竖屏 `:307-322`、横屏 `:373-394`）都换 `DetailActionBar`；保留预览/相关推荐/评论。

> 横屏/宽屏只对 E 有单独分支（`GalleryDetailContent.kt:352-431`），改时别漏。

## 5. 文案 / i18n

新增 key 写 `core/i18n/src/commonMain/moko-resources/{base,zh-rCN,zh-rTW,zh-rHK}/strings.xml` 四份；其他语种缺 key 回退英文（现状）。**复用**：`more`、`favourite`、`download`、`download_state_downloading`、`download_state_downloaded`、`download_state_paused`、`action_retry`、`share`、`copied_to_clipboard`、`progress_start/resume/reread`、`gallery_related`、`nhentai_preview`、`search_source_*`、`jm_site`。

| key | base | zh-rCN | zh-rTW | zh-rHK | 用途 |
|---|---|---|---|---|---|
| `detail_title` | Work details | 作品详情 | 作品詳情 | 作品詳情 | 顶栏标题 |
| `detail_label_id` | ID %1$s | 编号 %1$s | 編號 %1$s | 編號 %1$s | 编号行 |
| `detail_copy_title` | Copy title | 复制标题 | 複製標題 | 複製標題 | 菜单/复制图标 a11y |
| `detail_copy_id` | Copy ID | 复制编号 | 複製編號 | 複製編號 | 菜单/复制图标 a11y |
| `detail_copy_link` | Copy link | 复制作品链接 | 複製作品連結 | 複製作品連結 | 菜单 |
| `detail_share_work` | Share work | 分享作品 | 分享作品 | 分享作品 | 菜单 |
| `detail_search_by_title` | Search title in all sources | 使用标题跨源搜索 | 使用標題跨源搜尋 | 使用標題跨源搜尋 | 菜单 |
| `detail_copied_title` | Title copied | 已复制标题 | 已複製標題 | 已複製標題 | Snackbar |
| `detail_copied_id` | Copied ID %1$s | 已复制编号 %1$s | 已複製編號 %1$s | 已複製編號 %1$s | Snackbar |
| `detail_copied_link` | Link copied | 已复制链接 | 已複製連結 | 已複製連結 | Snackbar |
| `detail_no_link` | No link to copy | 没有可复制的链接 | 沒有可複製的連結 | 沒有可複製的連結 | 兜底 |
| `detail_favorited` | Favorited | 已收藏 | 已收藏 | 已收藏 | 已选中按钮 |
| `detail_search_tag` | Search this tag here | 在当前来源搜索 | 在目前來源搜尋 | 在目前來源搜尋 | 标签长按/ a11y |
| `detail_copy_tag` | Copy tag | 复制标签 | 複製標籤 | 複製標籤 | 标签长按 |
| `detail_author` | Author | 作者 | 作者 | 作者 | 作者前缀 |
| `detail_uploader` | Uploader | 上传者 | 上傳者 | 上傳者 | 绅士漫画/ E 上传者 |
| `detail_stats_favorites` | %1$s favourites | %1$s 收藏 | %1$s 收藏 | %1$s 收藏 | infoLine |
| `detail_stats_likes` | %1$s likes | %1$s 喜欢 | %1$s 喜歡 | %1$s 喜歡 | 禁漫 |
| `detail_stats_views` | %1$s views | %1$s 观看 | %1$s 觀看 | %1$s 觀看 | 禁漫 |
| `detail_login_to_favorite` | Sign in to %1$s to add to favourites | 登录 %1$s 后可收藏 | 登入 %1$s 後可收藏 | 登入 %1$s 後可收藏 | nhentai/禁漫未登录 |
| `detail_go_sign_in` | Sign in | 去登录 | 去登入 | 去登入 | Snackbar 动作 |

- 六源页面里本批动到的硬编码中文（`下载`、`收藏`、`已收藏`、`标签`、`相關推薦`、`評論`、`章節`、`上傳者`、`上傳於`、`作者：`、`描述`、`暂无相关推荐`、`已複製`、`本批不支持…` 等）若落在被改的组件/头部/菜单/标签里，一并换资源化；未动到的区块（如禁漫评论、哔咔章节提示）留给 16b/后续。
- 新 key 不删除旧 key；`nhentai_*` / `jm_*` 旧键保留到 16b 清理。

## 6. 可顺手做（不阻塞 16a，码匠看工期取舍）

- 哔咔标签独立成「标签」区（操作行后）：`category` 命名空间用 `DetailTagChip` 走 `PicacgListScreen(PICACG_MODE_CATEGORY, category = name)`；`tag` 命名空间用 `DetailPlainTag`；去掉信息头那行文字。
- 哔咔相关推荐空列表不再渲染「暂无相关推荐」标题（#16 「无数据的段整段不渲染」）。
- 哔咔主按钮整本状态：全部章节 `chapterDownloads` 完成 → 「已下载」禁用。

## 7. 验收（需真机，质检）

**截图清单（共约 30 张）**
1. 六源详情首屏（简中）：返回 +「作品详情」+ ⋮、信息头、三按钮一行；每源 1 张。
2. 六源 ⋮ 菜单展开：核对项次序与隐藏项（哔咔无「复制作品链接」，其余按 §3；禁漫若 ⚑ 未确认链接同样无）；E 菜单尾部有 5 个源特有项。
3. 长按标题打开同一菜单 1 张（任选源）+ 长按编号/点编号后的 Snackbar 1 张。
4. 状态：E/禁漫/绅士漫画各「下载中（进度圈、禁用）」「已下载（禁用）」；至少一源「失败→重试」；六源各「已收藏」；nhentai/禁漫未登录点收藏的 Snackbar（带「去登录」）；哔咔点收藏弹窗仍出两轴。
5. 标签/作者：六源各 1 张标签区+作者行；可搜的（E/NH/hitomi/JM 标签；绅士漫画标签进单源关键词结果；E/NH/hitomi/JM 作者）点按进入对应来源搜索结果 1 张；长按可搜标签出两项菜单 1 张；哔咔自由标签与作者、绅士漫画上传者为无底色普通文字；哔咔 `category` 若拆出为可点分类胶囊。
6. i18n：英文 + 繁中各六源首屏、菜单、Snackbar（可只截 2 源菜单 + 全部首屏），无中文混入。
7. 深色：六源首屏各 1 张（菜单/标签沿用主题即可）。
8. 大字体（系统字号 1.3×）与横屏：E 站横屏详情、另选 1 个普通源；三按钮不溢出、阅读按钮省略只影响长文案，数字不截断；标签正常换行。
9. 回归：nhentai 预览网格+相关推荐；E 预览网格+相关推荐+信息 BottomSheet；hitomi 相关推荐；哔咔章节行三态；禁漫简介/评论/章节；点阅读/续读进对源、对页。

**判据**
- 顶栏：六源左上返回、居中「作品详情」、右上唯一 ⋮；状态栏下无文字压挖孔；连点返回只退一层。E 站不再有「2 个常驻图标 + 溢出」和滚动大标题。
- 信息头：标题最多 3 行省略；不出现 0P/未知占位；缺项不占空行；六源有编号行且点编号/图标/菜单复制的都是同一 `copyId`；禁漫短按编号有反应；长按标题与点 ⋮ 弹同一菜单。
- 操作行：顺序恒为 下载/收藏/阅读，阅读最宽且实心；间距 8、高度 ≥48；禁用态不可点；E 站竖屏/横屏一致。E 站点「已下载」不再弹移除确认。
- 菜单：无链接的源不出现「复制作品链接」；分享面板含标题（+链接）；「使用标题跨源搜索」进全源结果页、各源分段、关键词=完整标题、原来源高亮（禁漫高亮 EH 不失聪）；不误跳详情。
- 标签/作者：可点的都有胶囊底色（标签）或 primary 色（作者）+ 按压态，触控 ≥48dp；不可点的没有胶囊底色、没有点击反馈；复制标签内容正确；点后不改收藏/下载/全局源。
- i18n：四语 key 齐全、占位符 `%1$s` 对齐；`base/zh-rCN/zh-rTW/zh-rHK` 之外不新增翻译、回退英文。
- 回归：本批改动之外的入口（收藏弹窗、章节行、预览、相关推荐、下载页、阅读器起页）行为不变。
- 单测：`DetailMenuModelTest`、`detailDownloadUi` 五态用例全过；`:app:testDebugUnitTest` 与 `spotlessCheck` 真实计数（不写死在文档里，回报实测）。

## 8. 不做 / 后置

- 不重写六个 ViewModel、不改数据模型、不加源侧接口；不新增下载/收藏体系；不新增分享后端。
- 不动 #16b 的段落顺序与 `titleSmall` 全量清理、不动 #17 章节前置/倒序/跳转；禁漫章节仍在评论后（已知，#17 处理）。
- 不删 E 站次级工具（相似/压缩包/种子）与预览/相关推荐/BottomSheet；不删哔咔收藏弹窗两轴；不删 nhentai 预览网格与 shared element。
- 不为了统一给无能力源造假（作者/标签/链接没有就不显示）。
- E 站「收藏夹名」不再显示在按钮上（统一「已收藏」），夹名在点击后的弹窗与 Snackbar 中仍可见；如需在按钮上保留夹名，是唯一需要所有者拍板的回退点 ⚑。

## 9. 待确认（交给领航/铁匠收口）

1. **能力表已收口（铁匠 `DETAIL-CAPABILITIES-1219.md`）**：hitomi 作者、绅士漫画标签（仅关键词）、哔咔标签/作者（普通文字）均按铁匠结论写入本文；只剩两个未联网验证项 **⚑**：nhentai 与禁漫的作品链接格式（新增纯函数，上线前真机点一次；禁漫网页有 Cloudflare 挑战，不确定就隐藏该项、分享只带标题）。不阻塞其它项。
2. **顶栏标题**：按已获批 #16 统一为「作品详情」（E 站从作品名大标题改为固定标题、作品名进信息头）。这是 E 站老习惯上最明显的一处变化，验收时请所有者确认观感。
3. E 站下载按钮禁用规则替换了原来「点已下载移除下载」；确认所有者接受（下载页删除）还是保留长按菜单移除（⚑ 本轮不做，若需要另开小条）。
4. 绅士漫画标签按 #19 接成「当前源关键词搜索」胶囊（非精确标签，铁匠建议注明）；若所有者要求精确才上胶囊，则改为无底色普通文字。
