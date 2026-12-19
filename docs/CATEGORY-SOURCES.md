# 分类页数据源对照（2026-12-16）

要做的页面：PicaComic v4.2.11 的「分类」页（用户 12-16 截图）。独立页，顶部切六个源，下面是分组标签，点标签进对应源的结果。

- 对照基准：PicaComic **v4.2.11**（tag `f87272a`，本地 `D:\dev\PicaComic` 拉的 tag；`lib/comic_source/app_build_in_category.dart`、`pages/category_page.dart`、`lib/comic_source/category.dart` 与本地 HEAD `a9c896d` 无差异）。
- 我方基线：`main @ a1e0529`；分支 `feat/category-page`。
- 探针：`tools/category-probe.py`（禁漫账号沿用 `D:/dev/credentials/hentaiworld-accounts.txt`，脚本不打印密码）。
  下面所有「实测」都是 2026-12-16 18:17–18:31 跑出来的，不是照抄 PicaComic。

## 一、六源总表

| 源 | 能提供「分组 + 标签」？ | 分组来源 | 分组/标签内容 | 点击后的入口 | 登录 | 限制 |
|---|---|---|---|---|---|---|
| E-Hentai | ✅ 语言 + 标签库 | 本地常量（语言）+ `EhTagDatabase`（EhTagTranslation，启动时后台下载） | 语言 14；标签 9 组（男性/女性/原作/角色/混合/画师/社团/Cosplayer/其他），每组随机 20 个，显示中文名、搜索用原标签 | `Search(EH, 查询)` → 搜索结果页（`SourceResearchScreen` only=true，走 `EhSearchHandler` → `ListUrlBuilder.keyword`） | 不需要 | 标签库没下载好时只显示语言组 + 提示；没选语言/分类等高级筛选（那些在搜索页） |
| nhentai | ✅ 语言 + 热门标签 | 本地常量（语言）+ 线上 `GET /api/v2/tags/tag` | 语言 3（中文/日本語/English）；热门标签取 `type=tag` 按作品数前 60 | 语言 → `NhentaiListScreen(MODE_SEARCH, initialQuery="language:<tag>")`（列表页自己的搜索）；标签 → `NhentaiListScreen(MODE_TAGGED, tagId, tagName)` 连续翻页 | 不需要 | 标签不是原版那种随机 50（原版是本地 `nhentaiTags` 表），我们用接口实时前 60；语言不走换源搜索页（见下） |
| 禁漫 | ✅ 5 组 | 本地常量（同 PicaComic `jmCategory`） | 成人A漫 10 个（分类参数 c=：0/doujin/single/short/another/hanman/meiman/another_cosplay/3D/禁漫漢化組）；主題A漫/角色扮演/特殊PLAY/其它 共 42 个搜索词（去重后） | `JmListScreen(query, category, order)` → `JmApi.list(page, category, order, query)`：成人A漫走 `c=`，其余走 `search_query=` | 不需要（收藏才要） | 只列实测有效的；`mv_t` 日排行站点回 0（已知） |
| 哔咔 | ✅ 分类（需登录） | 线上 `GET /categories`；未登录给 Pica 同款 40 个静态分类名 | 不分小组，一组「分类」40 项 | `PicacgListScreen(mode=CATEGORY, category=名称)` → `SourceQuery(TAGS, SourceTag("category", 名称))` → `GET /comics?page=&c=<名称>&s=` | **必须登录**（分类/列表都带 token；游客只有登录门） | 没账号，静态 40 个名字与当前服务端是否逐字一致**未实测**；登录后以 `/categories` 为准 |
| 绅士漫画 | ✅ 4 组 | 站点分类实抓（`HtmangaEndpoints.categories`） | 同人誌（5/1/12/16/2/22/3）、單行本（6/9/13/17）、雜誌&短篇（7/10/14/18）、其他（AI圖集 37） | `HtmangaListScreen(mode=CATEGORY, category=id)` → `HtmangaEndpoints.category(baseUrl, id, page)` | 不需要 | Pica 的韩漫 19/20/21 已 404，不列；父类 5/6/7 原先不在我们分类表里，这次补上 |
| hitomi | ❌ 空 | —（PicaComic 没有 hitomi 源，无对照） | 无全局标签目录：hitomi 只给每本的标签，没有 `/tags` 总表 | — | — | 空组 + 说明「hitomi 没有全局分类/标签目录，标签只能从详情页里点」；不硬凑静态标签 |

## 二、逐源实测

### E-Hentai

- 标签库：`https://raw.githubusercontent.com/EhTagTranslation/DatabaseReleases/master/db.text.json`（4,294,587 B），namespace 条数：
  female 613、male 575、parody 3030、character 10327、artist 15910、group 14405、cosplayer 180、mixed 23、other 62。
  我们 `EhTagDatabase` 本来就是下载这份存本地；只是以前只暴露了搜索建议，这次加了 `snapshotByNamespace()` 给分类页读。
- 标签 → 搜索查询：带空格的标签加引号，`female:"big breasts"`（与 PicaComic `category_page.dart:97-99` 一致）。
- 实测（e-hentai.org 匿名搜索）：`f_search=female:"big breasts"` 第一页 25 条（首条 `[DeluVision] Mature Women Animated`）；`language:chinese` 第一页 25 条（首条 `[Mimimisan Team] Satsuki-kun Asobo ♡`）；`language:japanese love` 25 条。
- 数据层给的分组：`语言` + `男性/女性/原作/角色/混合/画师/社团/Cosplayer/其他`。每组随机 20 个（`kotlin.random.Random`），每个 namespace 各自 shuffle 取前 20。

### nhentai

- 标签目录实测：`GET https://nhentai.net/api/v2/tags/tag?page=1&per_page=100` → HTTP 200，返回 120 条、`num_pages=41`，按 `count` 降序：

```
id=2937  name='big breasts'  count=246050
id=35762 name='sole female'  count=214195
id=35763 name='sole male'    count=192233
id=13720 name='nakadashi'    count=129909
id=8010  name='group'        count=128101
id=14283 name='anal'         count=126954
```

- 搜索实测（`/api/v2/search`）：
  - `language:chinese` total 168211（首条 706197）
  - `"big breasts"` total 246219（首条 706195）
  - `big breasts`（不加引号）total 247127 —— 不精确，所以标签不走去搜索，走 `MODE_TAGGED` 的 `tag_id` 列表
  - `"big breasts" language:chinese` total 61507
- 语言分组：换源搜索的 `QueryMapping`（core）在 2026-12-20（1.0.378）起已原生支持 nhentai 的 `tag:/artist:/parody:/character:/group:/category:/language:`（保留命名空间、清洗 E 站引号/`$`、多词值不加引号，`SearchTermParser.NAMESPACES` 含 `category`），不再把 `language:` 判成「不支持」。12-12 时的旧实现曾判不支持，所以语言标签走了 `NhentaiListScreen(MODE_SEARCH, initialQuery="language:<tag>")`——给 `NhentaiListArgs` 加了 `initialQuery`，VM 的 `activeQuery` 取它，`rawPage` 命中 `query.isNotBlank() → NhentaiApi.search(query, page)`，能连续翻页；标题栏把纯 `language:xxx` 显示成「语言 · 中文」。该路线保留（`CategoryCatalog.kt` 注释里的旧理由已过时，行为未改）。
- 标签分组走 `NhentaiListScreen(MODE_TAGGED, tagId, tagName)`（已有页，`/api/v2/galleries/tagged?tag_id=&page=&sort=date`）。

### 禁漫（18:17 实测，账号 uid=6675925）

分类参数 `c=`（`/categories/filter?page=1&order=&o=mr`）：

| 标签 | c | total | 首两条标题 |
|---|---|---|---|
| 最新A漫 | `0` | 10000 | 第39號_故事/ツナかま \| [NS(名原しょうこ)]傲嬌王子 |
| 同人 | `doujin` | 10000 | [禁漫漢化組](C108)[どう… \| (C108)[毎日エンゼル]魔王… |
| 單本 | `single` | 10000 | 這不是妳養出來的魔王嗎!? … |
| 短篇 | `short` | 10000 | [みぞね] 異邦ノ乙女フルカラー… |
| 其他類 | `another` | 10000 | 星能第二章 \| [Uschi3]天堂與地獄… |
| 韓漫 | `hanman` | 2320 | 戀愛會讓人變傻 \| 勇者物語 |
| 美漫 | `meiman` | 10000 | Cindy halloween \| [Rybiok]Bad Mana |
| Cosplay | `another_cosplay` | 9478 | 【兩個人是獠牙漢化組】機界戰隊… |
| 3D | `3D` | 10000 | 星能第二章 \| [Uschi3]天堂與地獄… |
| 禁漫漢化組 | `禁漫漢化組` | 2574 | [禁漫漢化組](C108)[どう… |

搜索词（`/search?search_query=`）：Pica 的 4 组 search 类标签共 42 个词（去重）**全部 total > 0**，最小的几个：
`其他制服` 5、`站長推薦` 62、`ryona` 68、`血腥暴力` 79、`野外露出` 332、`皮物` 921、`護士` 1233、`獸交` 1388、`亞人` 1435。
另有示例：`巨乳` 10000、`純愛` 10000、`NTR` 10000、`女僕` 4533、`足交` 4119、`禁漫漢化組` 2574。

### 哔咔

- 原版数据：`app_build_in_category.dart:6-55` 的 40 个静态分类名，点了走 `PicacgNetwork().getCategoryComics(category, page, sort, 'c')` → `GET /comics?page=&c=<分类名>&s=<sort>`。
- 我们：`PicacgSource.categories()` → `GET /categories`（`PicacgCategory.title`）；`SourceQuery(TAGS, SourceTag("category", 名称))` → `PicacgApi.comics(page, sort, category)`（同一个 `c=` 参数）。
- **未登录拿不到**：分类接口和列表都带登录 token，游客态整页「去登录」；所以未登录时分类页给 40 个静态名 + `requiresLogin=true`，点进去由 `PicacgListScreen` 出登录门。
- 限制：本轮没有哔咔账号，**没有实测**登录态 `/categories` 返回的名字与 Pica 静态 40 个是否一致（按代码以服务端为准）。排序（dd/da/ld/vd）用页面里已有 chip，不在这 40 个标签里。

### 绅士漫画（18:20 实测）

`GET https://www.wnacg.com/albums-index-cate-<id>.html`（每条 HTTP 200，页面 40 个 `aid-` 链接）：

| 分组 | id → 页面标题 |
|---|---|
| 同人誌 | 5 同人誌；1 漢化；12 日語；16 English；2 CG畫集；22 3D漫畫；3 寫真&Cosplay |
| 單行本 | 6 單行本；9 漢化；13 日語；17 English |
| 雜誌&短篇 | 7 雜誌&短篇；10 漢化；14 日語；18 English |
| 其他 | 37 AI圖集 |
| ❌ 不接 | PicaComic 的韓漫 19 / 20（韓漫-漢化）/ 21（韓漫-其它）→ **HTTP 404** |

- 父类 5/6/7 原先不在 `HtmangaEndpoints.categories`（只有 13 个叶子/合并类），`HtmangaSource.categoryId()` 按这张表校验，所以这次补了 3 项（分类列表页的 chips 也会多这 3 个）。
- 标签点击：`HtmangaListScreen(HtmangaListArgs(mode=HTMANGA_MODE_CATEGORY, category=id))`；第 2 页起 URL 是 `albums-index-page-<p>-cate-<id>.html`（既有实现）。

### hitomi

- PicaComic v4.2.11 没有 hitomi 源，分类页也没有它。
- 我们的 `HitomiSource` 支持 `QueryMode.TAGS`（详情页点标签进出），但没有「列出全部标签」的接口；不编静态表，返回空组 + note。

## 三、排行榜 / 推荐（原版有没有、我们有没有可用接口、这次接没接）

| 源 | Pica 排行 | 我们的可用接口 | 这次 | Pica 推荐 | 我们 |
|---|---|---|---|---|---|
| E-Hentai | 有：昨天 15 / 本月 13 / 今年 12 / 全部 11（`/toplist.php?tl=`） | 有：`ToplistScreen` + `ListUrlBuilder(MODE_TOPLIST, keyword=tl)` + `EhEngine.getGalleryList`（分页走 page 分支） | 未做动作按钮（入口页已有） | 无 | — |
| nhentai | 无（`enableRankingPage: false`） | — | — | 有：「推荐」按钮 → `ComicPage(sourceKey:"nhentai", id:"")`（nhentai 推荐/随机页） | 未实现 |
| 禁漫 | 有：总/月/周/日排行（`c=0&o=mv/mv_m/mv_w/mv_t`） | 有：`JmApi.orders` 7 种（mv/mv_m/mv_w/mv_t/mp/tf/mr），`JmListScreen(order=…)` 可直接开 | 未做动作按钮（`mv_t` 站点回 0） | 有：「每周推荐」→ `GET /week` + `GET /week/filter?id=&type=hanman\|manga\|another` | **没有**这两个接口，未接 |
| 哔咔 | 有：24小时 `H24` / 7天 `D7` / 30天 `D30` → `GET /comics/leaderboard?tt=<>&ct=VC` | core 有 `PicacgApi.leaderboard(tt)`，**没有页面** | 未做 | 有：`GET /comics/collections`（CollectionsPage 取 collections[0].comics） | **没有** collections 接口，未接 |
| 绅士漫画 | 无 | — | — | 无 | — |
| hitomi | Pica 无 | 有热门（today/week/month/year）：`HitomiListScreen(HITOMI_MODE_POPULAR)` | 已有热门页（不在分类页） | Pica 无 | — |

结论：分类页的标签可以六源统一给；「排行榜」「推荐」两个按钮目前只有 **E 站排行、禁漫排行、hitomi 热门** 能用现成页面接，nhentai 推荐、禁漫每周推荐、哔咔排行/推荐都缺接口或页面，这次没硬做。

## 四、数据层实现（分支 `feat/category-page`）

新文件 `app/src/main/kotlin/com/hippo/ehviewer/ui/screen/category/CategoryCatalog.kt`：

```kotlin
data class CategoryTag(val label: String, val target: CategoryTarget)
sealed interface CategoryTarget {
    data class Search(val source: String, val query: String) : CategoryTarget            // E 站标签 / nhentai 语言
    data class JmList(val query: String = "", val category: String = "", val order: String = "") : CategoryTarget
    data class NhentaiTag(val tagId: Long, val tagName: String) : CategoryTarget
    data class NhentaiQuery(val query: String) : CategoryTarget                        // nhentai 语言（列表页搜索）
    data class PicacgCategory(val category: String) : CategoryTarget
    data class HtmangaCategory(val categoryId: Int) : CategoryTarget
}
data class CategoryGroup(val title: String, val tags: List<CategoryTag>)
data class CategoryCatalog(val source: String, val groups: List<CategoryGroup>,
                           val requiresLogin: Boolean = false, val note: String? = null)

object CategoryCatalogLoader { suspend fun load(source: String): CategoryCatalog }  // source = SiteKey（含 JM）
fun DestinationsNavigator.openCategoryTag(tag: CategoryTag)                        // 统一路由
```

点击 → 页面映射：

| CategoryTarget | 打到的页面 |
|---|---|
| `Search(source, query)` | `SourceResearchScreenDestination(source, query, only = true)` → 该源搜索结果页（只有这一家） |
| `JmList(query, category, order)` | `JmListScreenDestination(query, order, category)` |
| `NhentaiTag(tagId, tagName)` | `NhentaiListScreenDestination(NhentaiListArgs(mode = MODE_TAGGED, tagId, tagName))` |
| `NhentaiQuery(query)` | `NhentaiListScreenDestination(NhentaiListArgs(mode = MODE_SEARCH, initialQuery = query))` |
| `PicacgCategory(name)` | `PicacgListScreenDestination(PicacgListArgs(mode = PICACG_MODE_CATEGORY, category = name))` |
| `HtmangaCategory(id)` | `HtmangaListScreenDestination(HtmangaListArgs(mode = HTMANGA_MODE_CATEGORY, category = id))` |

为这些入口改的存量文件（都只加参数/数据，不改原行为）：

| 文件 | 改动 |
|---|---|
| `ui/screen/jm/JmListScreen.kt` | 加 `category: String = ""` 参数；`LaunchedEffect(query, order, category)` 一起交给 VM |
| `ui/screen/jm/JmListViewModel.kt` | `applySearch(text, orderValue, categoryValue = "")`，一次设置再 reload（不拆两次，避免 loading 闸门吃掉） |
| `ui/screen/picacg/PicacgListViewModel.kt` | `PicacgListArgs` 加 `category: String = ""`；VM `category` 初值取它（页面照旧加载分类 chips，不覆盖预设） |
| `ui/screen/nhentai/NhentaiListScreen.kt` | `NhentaiListArgs` 加 `initialQuery: String = ""`；标题栏把 `language:xxx` 显示成「语言 · 中文/日文/英文」 |
| `ui/screen/nhentai/NhentaiListViewModel.kt` | `activeQuery` 初值取 `args.initialQuery`（非空时 `rawPage` 走搜索） |
| `core/common/.../htmanga/HtmangaEndpoints.kt` | `categories` 补父类 `5 同人誌 / 6 單行本 / 7 雜誌&短篇`，重排成站点分组顺序（纯数据列表，无 when 分支） |
| `client/EhTagDatabase.kt` | 新增 `snapshotByNamespace()`：前缀表翻回 namespace 名（female/male/…），未就绪返回 null；不改下载逻辑 |

`HtmangaEndpoints.categories` 在 iOS 共用 core 里，但只是 listOf 数据、无枚举/密封类改动，iOS 编译门禁不受影响（未跑 iOS CI，按规矩单列）。

## 五、单测 & 验证

- `app/src/test/.../ui/screen/category/CategoryCatalogTest.kt` 10 条，全绿：
  - E 站语言组查询为 `language:<tag>`；带空格标签加引号 `female:"big breasts"`；中文名显示 + 原标签进查询、无名回退原标签；每组随机 20 上限且忽略不在 9 组里的 namespace/空组；
  - nhentai 按 count 降序取前 N、非 tag 类型/空名/id=0 去掉、空结果仍给语言组；
  - 禁漫 5 组分名；`doujin/meiman/another_cosplay/禁漫漢化組` 目标是 `JmList(category=…)`；搜索类目标是 `JmList(query=…)`；`主題A漫` 里重复的 `純愛` 去重；
  - 哔咔静态 40 个不重复；`picacgGroups` 去空格/去重/去空；
  - 绅士漫画所有 id 都在 `HtmangaEndpoints.categories` 里（含补进去的 5/6/7），不含已失效的 19/20/21；
  - 统一入口：hitomi 空组+note、htmanga 4 组、JM 5 组、未知源空+note。
- `spotlessCheck` 绿；`:app:testDebugUnitTest` 全量 **N 条全绿**（见交付消息）。
- 真机/模拟器：**未装包**（UI 页面还没做，本轮交的是数据层 + 入口；码匠接页后可装包实测）。

## 六、未做 / 限制（别当坑）

1. **没有写分类页 UI**（码匠/皮匠的活）：`CategoryCatalogLoader.load` + `openCategoryTag` 就够接。
2. **哔咔无账号**：线上 `/categories` 与静态 40 个名字的一致性未实测，登录后以服务端返回为准；未登录 `requiresLogin=true`。
3. **E 站标签库**：没下载好时 `load(EH)` 只回语言组 + note，并催一次 `EhTagDatabase.launchUpdate()`；UI 重进/刷新即可。E 站每组是「随机 20」，不是「热门 20」（EhTagTranslation 没有按热度排序，PicaComic 也一样随机）。
4. **排行榜/推荐按钮**：只做了可用性核对，未接；缺口是 nhentai 推荐、禁漫每周推荐、哔咔 collections/leaderboard 页面。
5. **hitomi**：无全局标签目录，空态；如果产品要给它补标签，只能从详情页或另抓，不建议硬编码。
6. **绅士漫画**：没有放「最新」标签（进分类页前默认列表就是最新）；韩漫分类站点已 404。
