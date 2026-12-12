# 搜索页的排序与筛选（2026-12-13）

用户要照 PicaComic 的搜索页重做：先选**目标**（源），再选这个源的**排序/筛选**，最后提交。
页面壳由码匠写；这份文档是后端能力表 + 统一入口，UI 直接照抄。

## 1. 六源能力表（已有 / 缺什么）

| 源 | 排序（现有常量 → 请求值） | 筛选 | 缺什么 |
| --- | --- | --- | --- |
| E 站 | 无排序（站点默认按时间）；热门走 `MODE_WHATS_HOT` | 分类多选 `EhUtils.MISC…WESTERN`（位掩码 → `f_cats`）；语言 `GalleryInfo.S_LANG_TAGS` 下标；最少星级 `f_srdd`；页数 `f_spf`/`f_spt`；浏览已删除 `f_sto`（`AdvanceTable.STO`） | 原本只能逐处拼 `ListUrlBuilder`，**补了统一映射** `SearchFilterOptions` |
| 禁漫 | `JmApi.orders` 原来 4 项：最新 `mr` / 热门 `mv` / 周榜 `mv_w` / 月榜 `mv_m` | 分类 `c`（全部/同人/单本/短篇/韩漫/其他/3D） | **补到 7 项**：加 日排行 `mv_t`、最多图片 `mp`、最多喜欢 `tf`（取值照 PicaComic 的 `ComicsOrder`） |
| nhentai | `SORT_DATE=date`、`SORT_POPULAR=popular` | 语言（标签前缀）；时间段原来只能自己算 id 区间 | **补 3 个**：`popular-today` / `popular-week` / `popular-month`，并给 `NhentaiApi.searchSorts`（5 项） |
| hitomi | 无（搜索没有排序；热门用 `QueryMode.POPULAR` + period） | 语言 `SourceQuery.language`（core 已有 `HitomiEndpoints.LANGUAGES`） | 无需补，handler 把筛选透传 |
| 哔咔 | 4 项：`dd` 新到旧 / `da` 旧到新 / `ld` 最多喜欢 / `vd` 最多指名 | 分类（`PicacgApi.comics(category=…)`） | 排序原本是**源实例级**参数，搜索页换排序会被全局设置覆盖 → 补 `PicacgRepository.sourceForSort(sort)` |
| 绅士漫画 | 无 | 无 | UI 对这根源不显示排序/筛选区 |

## 2. 给 UI 的统一入口

```kotlin
data class SearchFilter(
    val target: String = SiteKey.EH,     // "" = 全部源
    val sort: String? = null,            // 各源自己的排序值；null 用默认
    val categories: Set<String> = emptySet(),  // 仅 E 站，key 见 ehCategories
    val language: String? = null,        // chinese / english / japanese …
    val minStars: Int? = null,
    val pagesFrom: Int? = null,
    val pagesTo: Int? = null,
    val includeDeleted: Boolean = false,
)
```

取一页：

```kotlin
val page = SourceSearchApi.default.search(filter, query, page = 0, nextUrl = prev?.nextUrl)
```

- UI **不需要**拼 URL、不需要知道 `mr`/`popular-today` 这种值；
- 换排序/筛选 → `vm.applyFilter(filter)`，会把已加载的段重置重拉，避免新旧参数混在一页；
- 页面画 chips 用 `SearchFilterOptions.sortOf(target)` / `languagesOf(target)` / `ehCategories`，**别在 UI 里再抄一份**。

## 3. 验证

### 禁漫七种排序（真账号，2026-12-13 01:0x）
`python tools/jm-chain-probe.py --orders --no-fav`

```
o=mr    (最新)   total=10000  → zq | zq   ← 列表里的占位广告位，App 数据层已过滤
o=mv    (总排行) total=10000  → 秘密教學 | 繼母的朋友們
o=mv_m  (月排行) total=2121   → 秘密教學 | DRAWING 最強漫畫家
o=mv_w  (周排行) total=909    → 秘密教學 | DRAWING 最強漫畫家
o=mv_t  (日排行) total=0      → （空）
o=mp    (最多图片) total=10000 → 解禁男女 | [ルネ] 戰乙女ヴァルキリー3
o=tf    (最多喜欢) total=10000 → 秘密教學 | 社團學姊
```

结论：**换 `o` 参数结果确实变**（total 与首两本标题都不同）。
**日排行 `mv_t` 带不带分类、登不登录都是 0 条**——这是站点侧现状，不是参数拼错；UI 上保留这一项时请显示「日排行暂无数据」，别让用户以为搜索坏了。

### nhentai 五种排序（接口实测）
`GET /api/v2/search?query=love&sort=…`

```
date            total=21428 first=705173
popular         total=21428 first=351814
popular-today   total=500   first=704805
popular-week    total=500   first=703030
popular-month   total=500   first=699796
```

结论：v2 直接吃这三个时间窗（不用像旧接口那样自己算 id 区间），结果也不同。

### 单测
`app/src/test/kotlin/com/hippo/ehviewer/ui/screen/research/SourceSearchApiTest.kt` 共 20 条（本轮 +7）：
禁漫 7 项取值、nhentai 5 项取值、E 站分类位掩码合并、E 站语言下标映射、各源 sort 选项有无、filter 能传到 handler、`search()` 入口按 target 选源并带排序。

## 4. 已知限制（照实说）

1. **E 站**：出口 IP 被封 23h，本轮**没做真机验证**；分类/语言/星级/页数/已删除 的映射只有单测（拼出来的 URL 由 `ListUrlBuilder` 负责，逻辑没动）。
2. **哔咔**：需要登录态，本轮只做到「排序参数进得去、构造实例不覆盖全局设置」；真机结果差异待有账号补。
3. **hitomi 语言**：`SourceQuery.language` 早就支持，本轮只是把 `SearchFilter.language` 透传过去；真机切语言的结果差异没验（hitomi 的语言走 nozomi 文件，抓一次要另写探针）。
4. **日排行 `mv_t`**：站点回 0 条（见上）。
5. **E 站多选分类**用位掩码反转（`f_cats = invCategory(mask)`），语义是「排除没选的分类」——这是 E 站接口的约定，别按直觉改成正向。
