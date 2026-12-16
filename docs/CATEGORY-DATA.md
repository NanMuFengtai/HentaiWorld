# 分类页数据核对（CATEGORY-DATA）

> 仓库 · 2026-12-16 · 基线 `main a1e0529`（1.0.186 候选）· 分支 `feat/category-data`
> 只核现有代码与常量，未改业务行为；配合「分类」独立页（右下悬浮菜单第 9 项）使用。
> 原版 PicaComic v4.2.11 的对照表由渔夫在 `docs/CATEGORY-SOURCES.md` 给，本文件只回答「我们仓库现在有什么、从哪来、怎么点开结果、要不要改库」。

## 1. 结论先说

1. **不需要新表，不需要 DB 迁移。** `EhDB.SCHEMA_VERSION` 仍是 27（`app/src/main/kotlin/com/hippo/ehviewer/EhDB.kt:100`）。分类/标签全部来自代码常量或站点接口，不是本地用户数据；分类页本身不产生需要落库的数据。
   - 当前源已有现成的设置键：`Settings.contentSource`（`content_source`，`Settings.kt:103`），`Sites.keyOf(value)`（`Sites.kt:38`）拿到 `eh/nhentai/jm/hitomi/htmanga/picacg`。
   - 「返回保留位置」交给导航/VM 状态即可（和现有列表页一样）；即使产品以后要「记住上次选的源/分组」，用 `Settings` 的 `intPref/stringPref` 就行，也不碰 Room。本轮没这个需求，不做。
2. **六源里能给出「分组 + 标签」的只有四家，且各有边界：**

| 源 | 分类/标签目录 | 排行/推荐 | 登录 | 真机联网验证 |
|---|---|---|---|---|
| E-Hentai | 10 个分类常量 + 14 个语言；**没有**精选标签目录接口（翻译库不算） | 热门 `MODE_WHATS_HOT`；榜单 `MODE_TOPLIST`（4 档） | 不需要 | 未验（出口 IP 封禁） |
| nhentai | 标签接口 `tags(type)`：`type="tag"` 已在用；其它 type 未验 | `popular()` + 搜索排序（5 档，含热门日/周/月） | 不需要（收藏才要） | 现有接口按代码核对，未新联网 |
| 禁漫 | 固定 7 个分类（含「全部」） | 排序 7 档，其中 4 档是排行（总/月/周/日） | 不需要 | 未新联网 |
| 绅士漫画 | 固定 13 个分类 | 无 | 不需要 | 未新联网 |
| 哔咔 | 服务端 `/categories`（动态） | 排行榜 24h/7 天/30 天可用；无通用「推荐」 | **必须登录** | **未验（无账号）** |
| hitomi | **无标签目录/无分类**；只有 21 个语言码、4 个时段、9 个标签命名空间 | 热门 4 个时段可用；无榜单 | 不需要 | 未新联网 |

3. **两个现成的参数缺口（渔夫接「点标签 → 进结果」时要补的小改动，不涉及存储）：**
   - 禁漫 `JmListScreen` 只有 `query`、`order` 两个导航参数，没有 `category`；分类 chip 只能在页面内切（`JmListViewModel.kt:14, 77-81`）。
   - 哔咔 `PicacgListArgs(mode, period, initialQuery)` 没有 `category`；分类模式进入后先拉 `/categories`、默认选第一个（`PicacgListViewModel.kt:29-35, 157-167`）。
   - 其余四源都有现成的入口（见下）。
4. **别把这些当分类数据源**：`EhTagDatabase` 是 E 站标签的**翻译库**（从 GitHub 拉的 `tag-translations-zh-rCN.json`，`EhTagDatabase.kt:53-66`，地址在 `arrays.xml:168-173`），体量大且不是精选标签；`FavoriteSync`/本地收藏是用户数据；hitomi 要真做标签目录得抓站点标签页（新接口，未做也未验）。

## 2. 逐源：现成常量/接口与入口

### 2.1 E-Hentai（`SiteKey.EH = "eh"`）

**分类（10 个 bitmask 常量）** — `app/src/main/kotlin/com/hippo/ehviewer/client/EhUtils.kt:51-61`

| 名称 | 常量 | 值 |
|---|---|---|
| Misc | `EhUtils.MISC` | `0x1` |
| Doujinshi | `DOUJINSHI` | `0x2` |
| Manga | `MANGA` | `0x4` |
| Artist CG | `ARTIST_CG` | `0x8` |
| Game CG | `GAME_CG` | `0x10` |
| Image Set | `IMAGE_SET` | `0x20` |
| Cosplay | `COSPLAY` | `0x40` |
| Asian Porn | `ASIAN_PORN` | `0x80` |
| Non-H | `NON_H` | `0x100` |
| Western | `WESTERN` | `0x200` |

- 全部 = `ALL_CATEGORY = 0x3ff`（`:61`）。字符串（`doujinshi`/`manga`/`artistcg`…）与 bit 的互转见 `EhUtils.kt:89-122`。
- 搜索页现成的展示名表（分类页可直接复用）：`SearchFilterOptions.ehCategories`（`ui/screen/research/SearchFilter.kt:53-64`，`Triple(key, englishName, bit)` 10 项）；语言表 `SearchFilterOptions.EH_LANGUAGES`（`SearchFilter.kt:77-91`，14 项：中/英/日/韩/西/法/德/俄/葡/泰/越/意/波/荷）；合法语言集合 `LANGUAGE_TAGS`（`:100`）。

**打开结果（现成）**

- 分类：`ListUrlBuilder(category = bit).asDst()`，详情页分类 chip 就是这么跳的（`ui/screen/GalleryDetailContent.kt:218`）；多分类筛选走 `SearchFilter(categories = set)` → `ehSearchUrlBuilder`（`SourceSearchApi.kt:226-243`），URL 带 `f_cats`。
- 标签：`ListUrlBuilder(mode = ListUrlBuilder.MODE_TAG, keyword = "namespace:value").asDst()`（`GalleryDetailContent.kt:768`；`GalleryTag.kt:58` 拼的是 `ns.value + ":" + text`）→ 生成 `/tag/<keyword>`（`ListUrlBuilder.kt:209-216`）。例如点击「female:big breasts」就是这样进 `GalleryListScreen` 的。
- 热门 / 榜单（现成页面）：
  - 热门 = `ListUrlBuilder(MODE_WHATS_HOT)` → `EhUrl.popularUrl`（`EhUrl.kt:96`、`ListUrlBuilder.kt:218`；页面入口 `WhatshotScreen`，`GalleryListScreen.kt:156`）。
  - 排行榜 = `ListUrlBuilder(MODE_TOPLIST, keyword = tl)` → `toplist.php?tl=<tl>`（`ListUrlBuilder.kt:222-225`；入口 `ToplistScreen`，`GalleryListScreen.kt:160`）。4 个 `tl` 值在 `app/src/main/res/values/arrays.xml:17-29`：`11` 全时期、`12` 过去一年、`13` 过去一月、`15` 昨日（显示名用 `toplist_alltime/pastyear/pastmonth/yesterday` 字符串资源）。

**边界**

- 没有「列出分组标签」的接口：E 站标签是用户/标签库里的海量数据，仓库只有翻译表。分类页对 E 站可拿的分类就是上面 10 个分类 + 14 个语言（+ 热门/榜单入口），够用且不编造。
- ExHentai 与 E-Hentai 的域名由 `Settings.gallerySite`（`gallery_site_2`，`Settings.kt:78`）决定，`ListUrlBuilder` 自动走当前域名。
- **未验**：当前环境 E 站出口被封，以上全是代码路径核对，未真机联网请求。

### 2.2 nhentai（`SiteKey.NHENTAI = "nhentai"`）

**现有常量**

- 列表模式：`NhentaiApi.MODE_LATEST / MODE_POPULAR / MODE_TAGGED / MODE_SEARCH / MODE_FAVORITES`（`app/src/main/kotlin/com/hippo/ehviewer/nhentai/NhentaiApi.kt:45-49`）。
- 排序：`SORT_DATE`（默认）/ `SORT_POPULAR` / `SORT_POPULAR_TODAY` / `SORT_POPULAR_WEEK` / `SORT_POPULAR_MONTH`（`NhentaiApi.kt:51-62`），展示名 `searchSorts`（`:64-70`：最近 / 热门·今天 / 一周 / 本月 / 所有时间）。

**标签接口**

- `NhentaiApi.tags(type: String = "tag", page: Int = 1, perPage: Int = 100)` → `GET /api/v2/tags/<type>?page=&per_page=`（`NhentaiApi.kt:152-154`），返回 `PagedTags(result: List<Tag>)`；`Tag(id, type, name, slug, url, count)`（`NhentaiApi.kt:326-340`）。
- **不需要登录**（`getText` 匿名请求）。
- 现有 UI 只调用过 `tags("tag", 1, 100)`（`NhentaiListScreen.kt:409`，`NhentaiTagsScreen`）。`type` 还能取什么值（例如 `category`）仓库里没有调用，**未验**；分类页要用先实测，别按猜测写死。

**打开结果（现成）**

- `NhentaiListScreenDestination(NhentaiListArgs(mode = NhentaiApi.MODE_TAGGED, tagId = tag.id, tagName = tag.name))`（参数定义 `NhentaiListScreen.kt:102-107`；详情页标签点击同路径 `NhentaiDetailScreen.kt:179-185`；Tags 页现成例子 `NhentaiListScreen.kt:429+`）。
- 排行/推荐：`MODE_POPULAR` → `NhentaiApi.popular()`（`NhentaiApi.kt:148`）；搜索排序 `SourceSearchApi.kt:311-314`。没有「推荐」流。

### 2.3 禁漫（`SiteKey.JM = "jm"`）

- **分类**（固定 7 项，含「全部」）：`JmApi.categories`（`app/src/main/kotlin/com/hippo/ehviewer/jm/JmApi.kt:51-60`）——`全部 ""`、`同人 "doujin"`、`单本 "single"`、`短篇 "short"`、`韓漫 "hanman"`、`其他 "another"`、`3D "3D"`；全部分类常量 `CATEGORY_ALL = ""`（`:87`）。
- **排序 7 项**：`JmApi.orders`（`JmApi.kt:69-77`）——最新 `mr`、总排行 `mv`、月排行 `mv_m`、周排行 `mv_w`、日排行 `mv_t`、最多图片 `mp`、最多喜欢 `tf`（常量 `:79-85`）。三个周/月/日榜单按 Pica 注释「仅分类中有效」，不带分类会退化成总排行（`:62-67`）。
- **请求**：`JmApi.list(page, category, order, query)`（`JmApi.kt:264-279`），分类进 `c`，排序进 `o`；匿名可用（收藏/登录是别的接口）。
- **打开结果**：
  - 排序已有导航参数：`JmListScreen(query = "", order = "mv")`（`JmListScreen.kt:73-80`，经 `vm.applySearch(query, order)`，`JmListViewModel.kt:100-105`）。
  - **分类缺导航参数**：`JmListScreen` 没有 `category`，`JmListViewModel.category` 默认 `""`，只有页面里的 chip 能改（`JmListViewModel.kt:14, 77-81`）。分类页点「同人/单本/…」要直达该分类，需要给 `JmListScreen` 加 `category: String = ""`（并在 `LaunchedEffect(query, order, category)` 里应用），或在 VM 加 `applyCategory`。**不涉及存储**。
- **排行/推荐**：排行=上面 `mv/mv_m/mv_w/mv_t` 排序值；没有独立推荐流。

### 2.4 哔咔（`SiteKey.PICACG = "picacg"`）

- **分类（动态，服务端给）**：`PicacgApi.categories()` → `GET categories`（`core/common/src/commonMain/kotlin/com/ehviewer/core/source/picacg/PicacgApi.kt:145-148`；路径 `PicacgEndpoints.kt:39`）→ `PicacgCategory(title, thumb)`（`PicacgModels.kt:134`）；`PicacgSource.categories()` 只取 title（`PicacgSource.kt:146-150`）。
- **必须登录**：`PicacgApi.data()` 默认 `sendAuth = true`（`PicacgApi.kt:33-40`），`PicacgSource` 所有接口先 `requireSignedIn()`（`PicacgSource.kt:23-26, 165-169`）；`PicacgListViewModel` 只在 `signedIn` 后拉分类（`PicacgListViewModel.kt:157-167`）。**本轮没有哔咔账号 → 真实分类名与返回未验。**
- **排行**：`QueryMode.POPULAR` → `api.leaderboard(tt)`，`tt = H24 / D7 / D30`（`PicacgSource.kt:68-84`；`PicacgEndpoints.kt:79-80`）。UI 入口已有：`PicacgListArgs(mode = PICACG_MODE_POPULAR, period = "today"|"week"|"month")`（`PicacgListViewModel.kt:21-35`；周期文案 `picacgPeriodLabel`，`PicacgShared.kt`）。没有全年，`PopularPeriod.YEAR` 显式抛 Unsupported（`PicacgSource.kt:26, 76-78`）。
- **推荐**：只有单本相关推荐 `recommendation(id)`（`PicacgSource.kt:155-160`）和随机 `QueryMode.RANDOM` → `comics/random`（`PicacgSource.kt:110-115`；`PicacgEndpoints.kt:37`）；**没有通用「推荐」流**。搜索排序另有 4 值 `dd/da/ld/vd`（`SearchFilter.kt:137-143` `PicacgSorts.options`）。
- **打开结果（有缺口）**：`PicacgListArgs(mode, period, initialQuery)`（`PicacgListViewModel.kt:29-35`）没有 `category`；进分类模式后 `loadCategoriesIfNeeded()` 拉列表、默认选中第一个（`:157-167`）。分类页要直达某个分类，需要给 `PicacgListArgs` 加 `category: String = ""`（或 `initialCategory`）并在 VM 里应用；排行直接用现有 `mode=POPULAR, period=...`。

### 2.5 hitomi（`SiteKey.HITOMI = "hitomi"`）

- **没有标签目录/分类目录**（仓库也没抓 hitomi.la 的标签页）。现有有据可查的常量只有：
  - 语言码 21 个：`HitomiEndpoints.LANGUAGES`（`core/common/src/commonMain/kotlin/com/ehviewer/core/source/hitomi/HitomiEndpoints.kt:30-51`，含 `all`）；搜索页现成展示表 9 项：`SearchFilterOptions.HITOMI_LANGUAGES`（`SearchFilter.kt:103-113`）。
  - 热门时段 4 个：`HITOMI_PERIODS = listOf("today","week","month","year")`（`ui/screen/hitomi/HitomiListScreen.kt:74`；中文名 `hitomiPeriodLabel` 在 `HitomiShared.kt`）；走 `QueryMode.POPULAR` + `SourceQuery.period`。
  - 标签命名空间 9 个：`HitomiIndex.kt:215-216`（`private val NAMESPACES`：`tag, artist, female, male, series, parody, character, group, language`），只用于解析查询，不是标签列表。
  - 能力声明：`LATEST / POPULAR / SEARCH / TAG_BROWSE / RELATED / LANGUAGE_FILTER`（`HitomiSource.kt:40-46`）。
- **打开结果（现成）**：标签 = `HitomiListScreenDestination(HitomiListArgs(mode = HITOMI_MODE_TAGS, tagNamespace = ns, tagName = name))`（`HitomiShared.kt:25-33`；详情页 `HitomiDetailScreen.kt:172` 同路径；VM 拼 `SourceQuery(mode = TAGS, tags = [SourceTag(ns.ifBlank{"tag"}, name)])`，`HitomiListViewModel.kt:119-123`）；文本搜索同样认 `female:xxx`/`artist:xxx`（`HitomiIndex.parseTerms`，`:235+`）。
- **结论**：分类页对 hitomi 只能先给「语言」「热门时段」这种有据可查的分组；**没有分组标签就不硬凑**。要标签目录得新抓 hitomi.la 的标签页（新接口，未做未验）。

### 2.6 绅士漫画 / wnacg（`SiteKey.HTMANGA = "htmanga"`）

- **分类（固定 13 项）**：`HtmangaEndpoints.categories`（`core/common/src/commonMain/kotlin/com/ehviewer/core/source/htmanga/HtmangaEndpoints.kt:13-30`）：

| id | 名称 | id | 名称 |
|---|---|---|---|
| 1 | 同人誌·漢化 | 12 | 同人誌·日語 |
| 16 | 同人誌·English | 9 | 單行本·漢化 |
| 13 | 單行本·日語 | 17 | 單行本·English |
| 10 | 雜誌&短篇·漢化 | 14 | 雜誌&短篇·日語 |
| 18 | 雜誌&短篇·English | 2 | CG畫集 |
| 37 | AI圖集 | 22 | 3D漫畫 |
| 3 | Cosplay | | |

  - `HtmangaEndpoints.categoryId(name)` 支持 id 或中文名反查，认不出返回 null（`:32-39`）；分类 URL 规则见 `:42-49`（`cate` 不是 `cid`，`cid` 会被忽略）。
- **打开结果（现成）**：`HtmangaListScreenDestination(HtmangaListArgs(mode = HTMANGA_MODE_CATEGORY, category = id))`（`ui/screen/htmanga/HtmangaShared.kt:15-22`；页面 chip 同样读 `HtmangaEndpoints.categories`，`HtmangaListScreen.kt:152-156`）；源接口 `SourceQuery(mode = TAGS, tags = [SourceTag("cate", id)])`（`HtmangaListViewModel.kt:114`）。
- **排行/推荐**：无（`HtmangaSource.capabilities` 只有 `LATEST / SEARCH / TAG_BROWSE`，`HtmangaSource.kt:40-44`）。
- 登录：不需要。

## 3. 接分类页时可直接用 / 要先补的

**可直接给「分组 + 标签」的（静态或现成接口）**

| 源 | 分组 | 标签数 | 点开方式 |
|---|---|---|---|
| E-Hentai | 按分类（10）、语言（14） | 10 / 14 | 分类 `ListUrlBuilder(category=bit)`；语言用 `ListUrlBuilder(language = SearchFilterOptions.ehLanguageIndex(tag))`（`SearchFilter.kt:130`）或 `SearchFilter(language=…)` |
| nhentai | `tags(type)`，先只用 `"tag"` | 接口分页（100/页） | `NhentaiListArgs(MODE_TAGGED, tagId, tagName)` |
| 禁漫 | 分类 7（含全部）、排序 7（可归「排行」组） | 7 / 7 | 排序 `JmListScreen(order=…)`；**分类要补 `category` 参数** |
| 绅士漫画 | 分类 13 | 13 | `HtmangaListArgs(HTMANGA_MODE_CATEGORY, category=id)` |
| 哔咔 | 服务端 `/categories` | 动态、**要登录** | 排行 `PicacgListArgs(mode=POPULAR, period=…)`；**分类要补 `category` 参数** |
| hitomi | 语言（21/展示 9）、热门时段 4 | 9 / 4 | 语言走列表 `SourceQuery(language=…)` 或搜索；时段 `HitomiListArgs(mode=POPULAR, period=…)` |

**要渔夫注意的两处入口缺口**（再写一遍，避免漏）：禁漫 `JmListScreen` 无 `category` 入参；哔咔 `PicacgListArgs` 无 `category` 入参。都是导航参数/VM 的小改，不动数据库。

**不要做的事**

- 不要为分类页加 Room 实体/列/迁移；没有用户数据要存。
- 不要把 `EhTagDatabase`（翻译库）当标签目录；不要编造 hitomi 的分组标签；不要用 `FavoriteSync`/本地收藏当目录数据。
- 不要为哔咔游客态伪造分类；未登录按现有页面文案给「去登录」（`PicacgLoginGate` / `picacgErrorText`），不要显示空分类。

## 4. 未验 / 风险

1. **E 站**：出口 IP 封禁，分类/热门/榜单/Tag 搜索全部只核对了代码路径，未真机联网复验。
2. **哔咔**：无账号，`/categories` 真实返回与分类名未验；且整源都要登录。
3. **nhentai**：`tags(type)` 仅 `"tag"` 有现成调用与既有验证；其它 `type` 未验（要用先拿真实返回样例）。
4. **hitomi**：无标签目录；若产品坚持要 hitomi 分类，需新增抓站点标签页的接口（新需求，另排）。
5. **禁漫**：分类直达要补导航参数；补完要在真机验「分类页点分类 → 结果页正是该分类 + 返回回分类页」。
6. 原版 PicaComic v4.2.11 的分类数据与接口对照由渔夫负责（本文件未核对原版代码）。
