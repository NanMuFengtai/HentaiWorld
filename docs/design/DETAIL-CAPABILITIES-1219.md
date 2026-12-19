# 六源详情页能力盘点：编号 / 链接 / 标签 / 作者 / 跨源搜索

> 基线：`main` `247f866`（1.0.316 后文档提交）。  
> 范围：`docs/design/UX-REVIEW-1218.md` §3 的 **#16a 信息头/编号行**、**#18 复制与更多菜单**、**#19 标签/作者可点规范**。  
> 方法：只读核对当前 main 的详情模型、详情页与搜索/路由代码，未改业务代码、未联网实测。  
> 标记：**可接** = 现有源接口/路由可直接实现；**需接线** = 源侧已有能力，但详情页尚未接；**普通文字** = 当前没有可证实的按该字段搜索能力，按 #19 退为无底色文本；**未验证** = 仓库内无证据，不当作已支持。

## 0. 结论速览

| 来源 | 标题 | 编号：displayId / copyId | canonical 作品链接 | 标签可点 | 作者 / 上传者可点 | 本轮 #19 落点 |
|---|---|---|---|---|---|---|
| E-Hentai / ExHentai | `GalleryInfo.title`（另有 `titleJpn`） | `gid` / `gid` | **可接（已有）** `EhUrl.getGalleryDetailUrl(gid, token)`；`https://e-hentai.org/g/<gid>/<token>/`（Ex 域同理） | **可接（已有）** 命名空间标签；`ListUrlBuilder(MODE_TAG, "ns:tag")` | **可接（已有）** `uploader` 走 `MODE_UPLOADER`；artist 标签在标签组内 | 保留现有标签/上传者/artist 标签行为；`(Disowned)` 上传者不显示链接 |
| nhentai | `Detail.displayTitle` | `id` / `id` | **需新增纯函数**（标准格式 `https://nhentai.net/g/<id>/`；仓库无现成常量） | **可接（已有）** 按 `tag.id` 进 `MODE_TAGGED` | **可接（已有）** `type=artist`（无则 `group`）逐个点，走同一个 `MODE_TAGGED` | 保留；长按菜单补「复制标签」即可 |
| hitomi | `gallery.title` | `gallery.id` / `gallery.id` | **可接（已有格式）** `https://hitomi.la/galleries/<id>.html`（iOS 导出器已用） | **可接（已有）** 按 `namespace:name` 进 `HitomiListScreen(mode=TAGS)` | **可接（需接线）** `detail.artists` 仍是主色普通文字；已有 `artist:<name>` 的 TAGS 路由 | 接线作者：每个 `artist` 单独进 `TAGS(artist, name)`；标签保持可点 |
| 绅士漫画（htmanga） | `gallery.title` | `gallery.id`（aid）/ `gallery.id` | **可接（已有格式）** `https://www.wnacg.com/photos-index-aid-<id>.html`（iOS 导出器已用） | **可接，但只有关键词搜索**：`/search/?q=<tag>`；无精确标签过滤 | **普通文字**：无 artist 字段；只有 `uploader`，且无证据支持按上传者搜索 | 标签可接为「当前源关键词搜索」（非精确标签）；上传者普通文字 |
| 哔咔（picacg） | `gallery.title` | 完整 24 位十六进制 `gallery.id` / 同值 | **不构造**：仓库内无作品网页 URL 模板；只有 API 域名 | **普通文字（严格口径）**：普通 tag 无精确搜索接口；仅关键词搜索，未验证命中字段。`category` 分类可用现有分类页 | **普通文字**：`comic.author` 有值可显示，但没有按作者搜索的接口/字段 | 普通 tag 与作者退普通文字；若 UI 拆出 `category`，可点进现有哔咔分类页 |
| 禁漫（JM） | `album.name` | `JM<albumId>` / `JM<albumId>`（沿用现有长按复制） | **需新增纯函数**（站点标准格式 `https://18comic.vip/album/<albumId>/`；网页站有 Cloudflare 挑战，未在仓库内验证） | **可接（已有）** `album.tags` → `JmListScreen(query=tag)`，`/search?search_query=` | **可接（已有）** `album.author` 每个名字独立点，同一个 `JmListScreen(query=name)` | 保留现有标签/作者可点；短按编号改走 #18 统一复制 |

**一句话结论：**

- 可保留/接入可点标签：**E-Hentai、nhentai、hitomi、禁漫**；**绅士漫画**可接但只等价于源内关键词搜索（标题/作者/标签混搜，不是精确 tag 过滤）；**哔咔**普通 tag 建议普通文字（分类是另一条精确能力）。
- 可接可点作者：**E-Hentai（uploader / artist 标签）、nhentai（artist/group）、hitomi（artist）、禁漫（author）**；**绅士漫画**无作者字段且上传者不可证实可搜；**哔咔**有 author 字段但没有按作者搜索接口。
- 编号行六源都有可显示/复制的 id；链接方面 **E / hitomi / 绅士漫画**有仓库内现成格式，**nhentai / 禁漫**可补纯函数，**哔咔**目前无可靠 canonical 网页链接。

---

## 1. E-Hentai / ExHentai

**数据与标题**

- `GalleryInfo`（`core/common/src/commonMain/kotlin/com/ehviewer/core/model/GalleryInfo.kt:33-45`）：`gid: Long`、`token: String`、`title`、`titleJpn`、`uploader`、`simpleTags` 等；详情 `GalleryDetail` 在此基础上增加 `tagGroups: List<GalleryTagGroup>`（`core/common/.../model/GalleryDetail.kt:21-36`）。
- 标题用 `galleryInfo.title`（详情页当前 header 也显示标题；`ui/main/GalleryDetail.kt:86-143` 是现有封面/分类/上传者卡片）。

**编号与链接**

- `displayId = gid.toString()`；`copyId = gid.toString()`。E 站 URL 需要 `token`，编号本身只复制 gid，不带 token。
- 现有构造：`EhUrl.getGalleryDetailUrl(gid, token, index = 0)`（`app/.../client/EhUrl.kt:110-113`）拼 `https://<EhUrl.domain>/g/<gid>/<token>/`；`EhUrl.domain` 由设置里的 e/ex 站点决定（`EhUrl.kt:55-60`）。token 为空时不应提供链接复制/分享链接。
- 标签与上传者搜索已是现成路由：
  - 标签：`GalleryDetailContent.kt:772` `ListUrlBuilder(mode = MODE_TAG, keyword = tag)`；`GalleryTags`（`ui/main/GalleryTag.kt:58-66`）传入 `namespace.value + ":" + tag.text`，URLBuilder 拼 `/tag/<keyword>`（`ListUrlBuilder.kt:209-216`）。
  - 上传者：`GalleryDetailContent.kt:224-230` 用 `ListUrlBuilder(mode = MODE_UPLOADER, keyword = uploader)`，拼 `/uploader/<uploader>`；`(Disowned)` 或空值直接 return。当前 header 的上传者 chip 仍可点但点击无动作（`ui/main/GalleryDetail.kt:129-141`），新统一头应按 #19 改为可搜链接或普通文字。
  - 上传者旁的小图标是「过滤上传者」入口（`GalleryDetailContent.kt:248-260`），#19 要求保留在次级菜单，不要塞进标签胶囊。

**标签结构**

- `GalleryTagGroup(namespace: TagNamespace, tags: List<GalleryTag>)`（`model/GalleryTagGroup.kt:21-24`）；`GalleryTag(text, power, vote)`（`model/GalleryTag.kt:18-22`）。展示时按命名空间分组；点击传完整 `ns:value`（如 `female:big breasts`、`artist:xxx`、`cosplayer:xxx`），是 E 站原生精确标签搜索。
- 长按已有搜索/复制/复制翻译/查定义/加过滤/投票（`GalleryDetailContent.kt:776-810`）。保留即可；统一 `TagFlow` 至少要保留「在当前来源搜索 / 复制标签」，E 特有项可继续走详情自己的次级入口。

---

## 2. nhentai

**数据与标题**

- `NhentaiApi.Detail`（`app/.../nhentai/NhentaiApi.kt:282-298`）：`id: Long`、`title: Title`、`tags: List<Tag>`、`num_pages`、`pages` 等；`displayTitle` 依次取 `title.pretty` / `english` / `japanese`。
- 标题直接用 `detail.displayTitle`；编号 `id` 是数字。
- `NhentaiApi.Tag`（`NhentaiApi.kt:325-333`）：`id`、`type`、`name`、`slug`、`url`、`count`。

**编号与链接**

- `displayId = copyId = detail.id.toString()`。
- 仓库内没有 nhentai 网页作品 URL 的常量/构造函数；标准站点路径为 `https://nhentai.net/g/<id>/`。实现 #18 时建议新增一个纯函数并单测，不要散落拼字符串；这是仓库外格式，上线前点一次确认。

**标签与作者（现有已接）**

- 详情页把 `tags` 按 `type` 排序分组（`NhentaiDetailScreen.kt:499-518`），所有标签都 `clickable { onTagClick(tag) }`；点击进 `NhentaiListScreenDestination(NhentaiListArgs(mode = NhentaiApi.MODE_TAGGED, tagId = tag.id, tagName = tag.name))`（`NhentaiDetailScreen.kt:186-196`）。
- `NhentaiListViewModel.rawPage` 在无关键词时命中 `args.mode == MODE_TAGGED` → `NhentaiApi.tagged(args.tagId, page)`（`NhentaiListViewModel.kt:118-123`）；接口为 `GET /api/v2/galleries/tagged?tag_id=<id>&page=<page>&sort=...`（`NhentaiApi.kt:139-145`）。这是**精确 tag_id 浏览**，不是把标签名丢进关键词搜索。
- 作者：先取 `type == "artist"` 的 tag，若为空回退 `type == "group"`（`NhentaiDetailScreen.kt:418-421`）；当前是 FlowRow 中每个名字可点，走同一个 `onTagClick`（`NhentaiDetailScreen.kt:433-451`）。多个画师逐个可点；无 artist/group 时整行不显示。
- 结论：标签与作者均可保持可点，不需要改源侧 API；`NhentaiApi.Tag.id > 0` 是走 `MODE_TAGGED` 的前提（若个别响应缺失 id，应退回按名字关键词或不显示链接，避免 tag_id=0 的假结果）。

---

## 3. hitomi

**数据与标题**

- `SourceGalleryDetail`（`core/common/.../source/SourceModels.kt:112-129`）由 `HitomiSource.detail`（`core/.../hitomi/HitomiSource.kt:104-128`）构造：`gallery.title`、`pageCount`、`language`、`kind`、`gallery.tags: List<SourceTag>`，另有 `artists`、`groups`、`parodies`、`characters`、`relatedIds`。
- `HitomiJson` 把标签 URL 拆成 `SourceTag(namespace, name)`（`core/.../hitomi/HitomiJson.kt:107-124, 131-150`）；artist/group/parody/character 来自 JSON 的独立字段（`HitomiJson.kt:15-29, 118-121`）。
- 标题用 `gallery.title`（空时源侧回退 `#<id>`）；编号 `gallery.id` 是数字字符串。

**编号与链接**

- `displayId = copyId = gallery.id`。
- 链接已有格式：`https://hitomi.la/galleries/<id>.html`（`shared/.../ios/download/CbzExporter.kt:56-58`）；Android 详情尚无统一复制菜单，可直接复用该格式。

**标签（现有已接）**

- 详情页按 `namespace` 分组，标签 `TagPill(onClick = { onTag(tag) })`（`HitomiDetailScreen.kt:294-326`），`navigateTag` 进 `HitomiListScreenDestination(HitomiListArgs(mode = HITOMI_MODE_TAGS, tagNamespace = tag.namespace, tagName = tag.name))`（`HitomiDetailScreen.kt:164-174`；`HitomiShared.kt:25-32`）。
- `HitomiListViewModel` 对 TAGS 构造 `SourceQuery(mode = TAGS, tags = listOf(SourceTag(ns, name)))`（`HitomiListViewModel.kt:113-123`）；`HitomiSource.tagIds` 拼成 `ns:name`，调 `index.idsForTerm`（`HitomiSource.kt:245-264`）；`HitomiIndex.namespacedIds` 对 `artist/series/character/group` 走 `areaNozomi`，`female/male` 走 tag nozomi，`parody` 映射为 `series`（`HitomiIndex.kt:69-93`）。因此标签与 artist 都有源侧检索能力，不需要新增 API。

**作者（需接线）**

- 当前 `detail.artists` 在 header 里只有一行 `Text("作者：...")`，主色但**没有 clickable**（`HitomiDetailScreen.kt:211-219`）。要满足 #19 需把每个 `artist` 拆成独立可点项，点击直接走已有 `HitomiListArgs(mode = TAGS, tagNamespace = "artist", tagName = artist)`；该路径经 `HitomiSource.tagIds` → `idsForTerm("artist:<name>")` 可工作（见 `HitomiIndex.kt:69-93`）。`groups`/`parodies`/`characters` 当前详情页未展示；若以后展示，同样可用 `group`/`series`（parody 映射）/`character` 的 TAGS 路由。
- **2026-12-19 修复口径（QueryMapping）**：从 E-Hentai 标签跨源到 hitomi 时，hitomi 支持的命名空间保留并去掉引号/结尾 `$`（`parody:"blue archive$"` → `parody:blue archive`，走 hitomi SEARCH）；hitomi 不支持的命名空间降级为关键词并提示（见 `QueryMapping.mapToHitomi`）。

---

## 4. 绅士漫画（htmanga / wnacg）

**数据与标题**

- `HtmangaDetail`（`core/common/.../htmanga/HtmangaModels.kt:26-41`）：`id`、`title`、`coverUrl`、`category`、`pageCount`、`tags: List<String>`、`uploader: String?`、`description`、`chapterCount` 等。
- `HtmangaSource.detail` 把 `meta.tags` 映射为 `SourceTag("tag", it)`，`uploader` 放进 `SourceGalleryDetail.uploader`，`artists` 为空（`core/.../htmanga/HtmangaSource.kt:87-102`）。详情页显示 `上傳者：$uploader`（`HtmangaDetailScreen.kt:189-195`），无 artist 字段。

**编号与链接**

- `displayId = copyId = gallery.id`（页面 `-aid-<id>.html` 解析出的数字字符串）。
- 链接已有格式：`https://www.wnacg.com/photos-index-aid-<id>.html`（`shared/.../ios/download/CbzExporter.kt:56-58`）；注意源允许用户覆盖域名（`HtmangaRepository.configuredBaseUrl`），canonical 分享链接仍建议用默认 `www.wnacg.com`，除非产品明确要带用户镜像。

**标签：现有搜索只有关键词，没有精确标签过滤**

- 详情页现在把 `gallery.tags` 渲染成带圆角底色但**没有 clickable** 的 Text（`HtmangaDetailScreen.kt:222-239`）。按 #19，要么接搜索，要么去掉胶囊底色变普通文字。
- 源侧 `HtmangaSource.capabilities` 含 `SEARCH` 与 `TAG_BROWSE`（`HtmangaSource.kt:40-44`），但两者的实际含义是：
  - `QueryMode.SEARCH` → `HtmangaEndpoints.search(baseUrl, query.text, page)` → `/search/?q=<URL编码关键词>&f=_all&s=create_time_DESC&syn=yes`（`HtmangaSource.kt:50-53`；`HtmangaEndpoints.kt:56-65`）。`QueryMapping` 的注释明确说「没有 `female:` 这种语法……搜索框按标题/作者/标签一起匹配」（`core/.../search/QueryMapping.kt:149-152`）。所以 tag 名作为关键词可以搜到内容，但结果不是「只匹配该标签」，还会命中标题/作者。
  - `QueryMode.TAGS` 并不是按标签名浏览，而是把 `tags.first().name` 当**分类 id/分类名**（`HtmangaEndpoints.categoryId`），查 `/albums-index-cate-<id>.html`；未知 tag 名直接返回空页（`HtmangaSource.kt:54-59`；`HtmangaEndpoints.kt:36-42, 46-54`）。
- 现有入口状态：`HtmangaDetailScreen` 没有搜索回调；`HtmangaListScreen` 的搜索提交走 `openUnifiedSearch(SiteKey.HTMANGA, text)`（`HtmangaListScreen.kt:123-131`），不是单源结果页；`HtmangaListViewModel` 有 `search(text)`（`HtmangaListViewModel.kt:85-88`）但 `args.initialQuery` 当前没有在 VM 里生效（`HtmangaShared.kt:18-23`；VM 全文只有 `search` 写入 `appliedQuery`）。要做「当前来源按标签搜索」，有两条低成本路径：① 跳到现有单源结果页 `SourceResearchScreenDestination(source = SiteKey.HTMANGA, query = tag, only = true)`（`SourceResearchScreen.kt:125-158`，`only=true` → `loadOnly`；`QueryMapping` 已支持 HTMANGA 关键词）；② 给 `HtmangaListArgs` 增加 query 并在 `HtmangaListViewModel` 初始化时 `search(query)`（类似禁漫 `JmListScreen` 的 `query` 参数），复用 `/search` 关键词入口。
- 结论：**标签可接，但只能接成源内关键词搜索（标题/作者/标签混搜）**；没有精确标签过滤，也没有可补的现有 API。如果 #19 的验收要求「点标签只出该标签的精确结果」，则这源应退为普通文字；如果接受「用当前源搜索该标签」的源内搜索语义，则可接，且实现时应在实现记录中注明不是精确筛选。

**上传者 / 作者**

- 上传者 `detail.uploader` 目前是纯文字；源侧没有按上传者搜索的参数，`QueryMapping` 也没有把 uploader 列入可搜字段；没有 artist 字段。结论：**上传者/作者保持普通文字**（不显示链接）。

---

## 5. 哔咔（picacg）

**数据与标题**

- `PicacgComic`（`core/common/.../picacg/PicacgModels.kt:67-84`）：`id`（24 位十六进制字符串）、`title`、`author: String`、`chineseTeam`、`tags: List<String>`、`categories: List<String>`、`creator`。
- `PicacgMapper.detail`（`core/.../picacg/PicacgMapper.kt:74-89`）映射到 `SourceGalleryDetail`：`artists = [author]`、`groups = [chineseTeam]`、`uploader = creator.name`、`gallery.tags` 先放 `SourceTag("tag", tag)` 再放 `SourceTag("category", category)`（`PicacgMapper.kt:36-48`）。
- 详情页目前把 `gallery.tags` 全部 `joinToString("  ")` 成一行纯文字（`PicacgDetailScreen.kt:342-348`），把 `gallery.subtitle`（即 author）直接放在标题下方但未标作者、也不可点（`PicacgDetailScreen.kt:320-326`）。

**编号与链接**

- `displayId = copyId = gallery.id`（完整 24 位十六进制；列表可省略显示，但复制必须完整）。`gallery.subtitle` / `detail.artists` 是作者，不是登录用户名。
- 仓库内没有哔咔作品网页 URL 的模板或常量；`PicacgEndpoints.BASE` 是 `https://picaapi.picacomic.com`（API 域名，不是可分享作品页），`PicacgEndpoints` 只有 `comics/<id>` 等 API 路径（`PicacgEndpoints.kt:42-80`）。**在确认官方网页作品页格式前，不构造「复制作品链接」；分享只带标题**（满足 #18「没有可复制链接」的降级）。

**标签与作者（严格口径：普通文字）**

- 源侧能力：
  - `QueryMode.SEARCH` → `POST /comics/advanced-search?page=<n>`，body `{keyword, sort}`（`PicacgSource.kt:82-89`；`PicacgApi.kt:82-89`；`PicacgEndpoints.kt:42-43`）。只有关键词，没有按 tag id/name 的过滤参数。
  - `QueryMode.TAGS` → `GET /comics?page=<n>&c=<category>&s=<sort>`（`PicacgSource.kt:90-100`；`PicacgEndpoints.kt:45-55`）；这里的 `c` 是**分类**，不是标签。
  - `docs/PICACG.md:173-177` 也写明「没有标签浏览独立入口，只有按分类和按关键词；`TAG_BROWSE` 可以先不声明，标签点击走搜索」。但“关键词是否覆盖 tag/author 字段”没有接口文档或实测证据。
- 所以：
  - `namespace == "category"` 的条目（来自 `comic.categories`）可以在 UI 中单独识别，点进现有 `PicacgListScreenDestination(PicacgListArgs(mode = PICACG_MODE_CATEGORY, category = name))`（`PicacgListViewModel.kt:29-35, 205-221`）；这是精确分类浏览。若统一头只展示「标签」而不区分分类，则不要把它混成普通 tag 胶囊。
  - `namespace == "tag"` 的普通标签：没有精确搜索接口；只能退化为 `advancedSearch(keyword=tag)`。在未确认关键词是否命中标签、且需登录的前提下，**本轮按 #19 严格口径显示普通文字**。如果产品接受关键词近似，可复用 `SourceResearchScreen(source = SiteKey.PICACG, query = tag, only = true)`，但应标注为关键词搜索。
- 作者：`comic.author` 有真实值（`gallery.subtitle` / `detail.artists`），但源接口只有关键词搜索，没有 author 过滤字段，且未验证关键词覆盖作者；按 #19 **本轮显示普通文字**（建议在新信息头里补「作者」标签行，而不是继续裸 subtitle）。`creator.name` 可作上传者显示，但同样没有按上传者搜索的接口，不接链接。

---

## 6. 禁漫（JM）

**数据与标题**

- `JmApi.Album`（`app/.../jm/JmApi.kt:118-139`）：`id`、`name`、`author: List<String>`、`tags: List<String>`、`series`、`total_photos` 等。
- 标题 `album.name`；`album.authorText` 只是展示用拼接；`author` 保留逐个名字。

**编号与链接**

- 现有详情把编号显示为 `JM${album.albumId}`，长按复制同一字符串（`JmDetailScreen.kt:344-355`）。统一编号行建议：`displayId = "JM${album.albumId}"`、`copyId = "JM${album.albumId}"`（沿用现有长按语义，短按走同一个复制）；原始 `album.albumId` 作为 URL 的参数。
- 网页站 `18comic.vip` 被 Cloudflare 托管挑战挡住（`docs/JM.md:5-8`），仓库内没有作品页 URL 构造；站点标准格式为 `https://18comic.vip/album/<albumId>/`。可补纯函数用于复制/分享，但要在实现/验收记录中标注「网页站访问受限、链接未在仓库内验证」；如果不确定，按 #18 隐藏链接复制，分享只带标题。

**标签与作者（现有已接）**

- 详情页 `album.tags.forEach { AssistChip(onClick = { onSearch(tag) }) }`（`JmDetailScreen.kt:454-466`）；作者按 `album.author` 每个名字 `Text(clickable { onSearch(name) })`（`JmDetailScreen.kt:291-323`）。`onSearch` 统一 `JmListScreenDestination(query = keyword)`（`JmDetailScreen.kt:159-161`）。
- `JmListScreen` 的 `LaunchedEffect(query, order, category)` 调 `vm.applySearch`（`JmListScreen.kt:107-110`）；`JmApi.list` 有 query 时走 `/search`，参数 `search_query=<query>`，单字自动包 `*x*`（`JmApi.kt:263-276`）。这是**关键词搜索**，不是 tag id 过滤；现有详情页标签/作者就是这样接的，保持即可。站点搜索对空格/中文关键词的表现以现有实现为准；不额外清洗（保留原始 tag/author 字符串，仅依赖接口做 URL 编码）。

---

## 7. 标题跨源搜索（#18 第 5 项）

**现有入口与参数**

- `DestinationsNavigator.openUnifiedSearch(origin: String, query: String)`（`app/.../ui/screen/research/UnifiedSearchEntry.kt:16-28`）：
  - 先 `query.trim()`，空串直接返回；
  - 如果 `JmSearchCode.parse(text)?.explicit == true`（形如 `jm123456` 的编号），直达禁漫详情（`UnifiedSearchEntry.kt:19-25`）；
  - 否则 `navigate(SourceResearchScreenDestination(source = origin, query = text))`。
- `SourceResearchScreen` 的参数（`SourceResearchScreen.kt:123-158`）：`source`（站点 key）、`query`、`only`（默认 `false`）、`jmOnly`、排序/筛选等。`SourceResearchViewModel.ensureStarted()`（`SourceResearchViewModel.kt:203-214`）：`only == false` 时走 `loadAll()`（`SourceResearchViewModel.kt:267-275`）→ `showAll = true`，并发加载 `ResearchSource` 五源 + 独立禁漫段；`only == true` 才只搜 `origin`。
- 因此「使用标题跨源搜索」最省事的复用是：
  - **直接进全源结果页**：`navigator.openUnifiedSearch(SiteKey, title)`，或直接 `navigate(SourceResearchScreenDestination(source = SiteKey, query = title))`（不带 `only`，即全部源；页面标题会显示「全部源 · 六个源一起搜，按源分段」）。
  - 若希望先到搜索表单再提交：`SearchPageScreenDestination(initialQuery = title, initialTarget = "")`（空 target = 全部源；`resolveSearchSubmit(query, null)` → `SearchSubmitRoute.AllSources`，`ui/screen/SearchRoute.kt:30-41`），但多一步提交，不符合 #18 验收的「进入全源结果页」直跳语义，建议不走表单。

**标题清洗与边界**

- 只需 `trim()` 和空白拦截（`openUnifiedSearch` 已做）；**不需要**去掉括号、作者名、页码等标题内容，各源搜索会按原词查。`QueryMapping` 会按源处理 E 的引号/命名空间、nhentai/绅士/哔咔的命名空间降级与不支持项（`core/.../search/QueryMapping.kt:116-123` 及各 mapTo 函数）；标题里的 `:`、`-` 不需要在 UI 层特殊清洗。
- 一个边界：`openUnifiedSearch` 会把恰好形如 `jm<1~9位数字>` 的标题当成禁漫编号直达详情（`JmSearchCode.kt:22` 的正则）。作品标题极少是这个形式；若要求绝对进入全源结果页，直接构造 `SourceResearchScreenDestination(source = siteKey, query = title)`，绕过 `openUnifiedSearch` 的禁漫编号分支。
- `origin` 只影响结果页默认高亮的源 / `QueryMapping` 的 origin，不限制搜索范围；禁漫不在 `ResearchSource` 枚举里，`researchSourceOfSiteKey(SiteKey.JM)` 会回退到 `ResearchSource.EH`（`ui/screen/research/ResearchSources.kt:31`），但全源模式仍会加载禁漫独立段（`SourceResearchViewModel.kt:347-373` 的 `JmApi.list`），所以从禁漫详情发起跨源搜索仍能看到六个源。

---

## 8. 实现建议与未验证项

**建议码匠按源接：**

1. **E-Hentai**：标签胶囊保持 `ns:value` 点击；上传者 chip 只在非空/非 `(Disowned)` 时给链接，点击 `MODE_UPLOADER`；`(Disowned)` 不显示为可点；artist 标签本来就在标签组内，保持可点。长按过滤上传者保留在原次级入口。
2. **nhentai**：所有 tag（含 artist/group）继续走 `MODE_TAGGED(tagId, tagName)`；作者行只显示 artist（无则 group）且逐名可点；`tag.id <= 0` 不生成可点链接（退回文字）。
3. **hitomi**：标签保持现有 TAGS 路由；新增作者链接，每个 `detail.artists` 单独点 `TAGS(tagNamespace="artist", tagName=name)`；`groups`/`parodies`/`characters` 当前未展示，若统一模板要展示，可按对应 namespace 接（`parody` 在索引里映射 `series`）。
4. **绅士漫画**：标签若要可点，只接「单源关键词搜索」并注明非精确：推荐复用 `SourceResearchScreenDestination(source=SiteKey.HTMANGA, query=tag, only=true)`，或给 `HtmangaListArgs` 补 query 并让 VM 初始化调用 `search()`；不要用 `TAGS` 模式（它只认分类）。不接则改为无底色普通文字；上传者保持普通文字。
5. **哔咔**：普通 `tag` 和作者都先按普通文字；`category` 若要展示为可点，走 `PicacgListScreen(PICACG_MODE_CATEGORY, category=name)`，不要拿 `tag` 冒充分类。普通标签如产品明确接受关键词近似再另开小单验证并接入。
6. **禁漫**：标签/作者保持现有 `JmListScreen(query=...)` 逐名可点；统一编号行用 `JM<albumId>` 作为 displayId/copyId，短按复制后 Snackbar 提示；不要丢掉现有的长按复制行为（统一到同一个复制动作即可）。

**需要实现时注意 / 未验证：**

- 所有 `onTagClick` / 作者点击不得改 `Settings.contentSource`，只进当前源结果页；不得改收藏/下载状态。
- 新统一编号行/更多菜单中，E 的链接需要非空 `token`；`nhentai` / 禁漫的标准网页链接、哔咔没有网页链接，都是本次只读盘点的边界项，建议做纯函数单测并在真机点一次确认。
- 绅士漫画「标签关键词语义」、哔咔「keyword 是否命中 tag/author」均无仓库内实测证据；前者有 `QueryMapping` 注释与 `/search` 代码支持，后者按严格口径先不接。若领航决定绅士漫画标签可点，验收时应把它当「关键词搜索」而不是精确标签结果。
- nhentai 的 `tag.id`、hitomi 的 `artist` 名称含空格/特殊字符时，现有路由均按各自接口编码/参数传递；本次未新联网验证边界名称。
- 标题跨源搜索的 `jm<数字>` 标题特判、以及 `SourceResearchViewModel` 从详情返回时 `LaunchedEffect(Unit)` 重新进入的既有行为，不是本次改动；记录供实现时留意。
