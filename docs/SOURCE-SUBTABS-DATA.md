# 六源二级栏目 → 数据入口对照（给原地切换用）2026-12-13

代码基线：`main @ 562cfea`（1.0.165）。

栏目定义在 `ui/MainActivity.kt` 的 `ehNavItems` / `nhentaiNavItems` / `hitomiNavItems` / `htmangaNavItems` / `jmNavItems` / `picacgNavItems`，标签条现在在 `ui/main/SourceSubTabs.kt:68` 直接 `navigator.navigate(entry.direction)`（就是要改的那处）。`drop(1)` 去掉了站点主页，因为主页就是内容页本身。

## 总表

| 源 | 栏目 | 建议 key | 现有入口（destination / 参数） | 数据入口（VM / 函数 / 请求） | 未登录/缺数据 | 换栏目要不要重请求 |
|---|---|---|---|---|---|---|
| E站 | 主页 | `eh-home` | `HomePageScreen` | `GalleryListViewModel(ListUrlBuilder(), …)` → `EhEngine.getGalleryList(url)`（Paging3，`cachedIn`） | 否 | 首次进要；VM 留着切回不用 |
| E站 | 订阅 | `eh-subscription` | `SubscriptionScreen` | 同上，`ListUrlBuilder(MODE_SUBSCRIPTION)` → `https://e-hentai.org/watched` | **不报错**：匿名返回「You do not have any watched tags… No hits found」→ 空列表 | 首次要 |
| E站 | 热门 | `eh-popular` | `WhatshotScreen` | `ListUrlBuilder(MODE_WHATS_HOT)` → `EhUrl.popularUrl`（`/popular`） | 匿名可用（实测返回 192KB 列表） | 首次要 |
| E站 | 排行 | `eh-toplist` | `ToplistScreen` | `ListUrlBuilder(MODE_TOPLIST, keyword = Settings.recentToplist)`；分页走 **page 参数分支**（`GalleryListViewModel.kt:37-53`，不是 prev/next） | 匿名可用 | 首次要；换榜单周期要重拉（`GalleryListScreen.kt:227-229` 现在重建 builder） |
| E站 | 收藏 | `eh-favorites` | `FavouritesScreen` | `FavoritesViewModel` + `FavListUrlBuilder(favCat = Settings.recentFavCat)`；本地 → `EhDB.localFavLazyList(site)` / `searchLocalFav`；云端 → `EhEngine.getFavorites(url)` | **云端未登录会报错**（`favorites.php` 匿名返回登录页，1307B）；侧栏未登录只列「本地收藏」 | 首次要；本地/云端切换要换 Pager 源 |
| nhentai | 主页 | `nh-latest` | `NhentaiListScreen(NhentaiListArgs(MODE_LATEST))` | `NhentaiListViewModel` → `NhentaiApi.list(page)` | 否 | 首次要 |
| nhentai | 热门 | `nh-popular` | `NhentaiListArgs(MODE_POPULAR)` | `NhentaiApi.popular()` | 否 | 首次要；**单页不分页**（`NhentaiListViewModel.kt:111-114`，hasMore 恒 false） |
| nhentai | 标签 | `nh-tags` | `NhentaiTagsScreen` | `NhentaiApi.tags("tag", 1, 100)`；点某个标签再进 `MODE_TAGGED` + `tagId`/`tagName` → `NhentaiApi.tagged(tagId, page)` | 否 | 这是**索引页不是列表**；原地化要自己记选中标签，否则点标签会再 push 一层 |
| nhentai | 收藏 | `nh-favorites` | `NhentaiListArgs(MODE_FAVORITES)` | `NhentaiApi.favorites(page)`（`authedText`，要 access_token） | **要登录**：屏幕自己判 `NhentaiSession.isSignedIn`，出登录按钮（`NhentaiListScreen.kt:248-258`） | 首次要；登录态变了要重拉 |
| hitomi | 主页 | `hi-latest` | `HitomiListScreen(HitomiListArgs(HITOMI_MODE_LATEST))` | `HitomiListViewModel` → `HitomiRepository.source().list(SourceQuery(LATEST))` | 否 | 首次要 |
| hitomi | 热门 | `hi-popular` | `HitomiListArgs(HITOMI_MODE_POPULAR)` | `SourceQuery(POPULAR, period = PopularPeriod)`；周期由页内 `choosePeriod` 切（today/week/month/year） | 否 | 首次要；换周期要重拉 |
| 绅士漫画 | — | — | 无二级页 | `navItemsOf` 返回 1 项，`drop(1)` 为空 | — | 整行不显示（老行为保留） |
| 哔咔 | 最新 | `pi-latest` | `PicacgListScreen(PicacgListArgs(PICACG_MODE_LATEST))` | `PicacgListViewModel` → `PicacgRepository.source().list(SourceQuery(LATEST))` | **全部栏目都要登录**：未登录整页「去登录」门（`PicacgListScreen.kt:147-151`），一个请求都不发 | 首次要 |
| 哔咔 | 热门 | `pi-popular` | `PICACG_MODE_POPULAR` | `list(SourceQuery(POPULAR, period))` | 同上 | 首次要；换周期重拉 |
| 哔咔 | 分类 | `pi-category` | `PICACG_MODE_CATEGORY` | 分类列表 `PicacgRepository.source().categories()`（懒加载）→ `list(SourceQuery(TAGS, SourceTag("category", 选中分类)))` | 同上 | 首次要；换分类重拉 |
| 哔咔 | 收藏 | `pi-favorites` | `PICACG_MODE_FAVORITES` | `PicacgRepository.source().favorites(page)` | 要登录；游客同样出登录门 | **返回时必重拉**（`picacgShouldReloadOnResume`：可能在详情里取消收藏） |
| 禁漫 | 主页 | `jm-home` | `JmListScreen` | `JmListViewModel` → `JmApi.list(page, category, order, query)`；分类/排序是**页内 chip**（`JmApi.CATEGORY_*` / `JmApi.orders`），不是子标签 | 否 | 首次要；换分类/排序重拉 |
| 禁漫 | 收藏 | `jm-favorites` | `JmFavoriteScreen` | `JmApi.favorites(page)` | 要登录：`JmAuth.loggedIn` 为假时出「登录后才能看收藏」+按钮 | 首次要。**注意：这一页的状态全是 `remember`，没有 ViewModel**（`JmFavoriteScreen.kt:55-61`），原地切换必须提成 VM，否则切走再回会丢数据+重拉 |

## 铁匠接宿主时最容易踩的四条

1. **`viewModel { }` 默认 key 是类名，同源多栏目会串数据。**
   现在 `NhentaiListScreen` / `HitomiListScreen` / `PicacgListScreen` / `GalleryListScreen` 都是
   `viewModel { XxxViewModel(args) }`，没有传 key。这些页面现在各自是独立 destination 所以不冲突；
   一旦放进同一个宿主页，`nhentai 主页` 和 `nhentai 热门` 会拿到**同一个** `NhentaiListViewModel`，
   后进来的参数会被前一个覆盖（表现为切栏目后数据张冠李戴）。E站五个栏目全是 `GalleryListViewModel`，同理。
   要么每个栏目 `viewModel(key = "nh-latest")`，要么宿主自己维护一张 `Map<tabKey, ListViewModel>`。

2. **宿主模式下各列表页的「下拉刷新」不会生效。**
   `SearchBarScreen.kt:258-262`：一旦 `LocalSourcePagerHostPadding` 非空，直接 `content(hostedPadding); return`，
   连 `PullToRefreshBox` 都不包。所以原地切换后每栏目要下拉刷新，得在宿主层包一层，或者把 `onRefresh` 透传出来。

3. **滚动位置要按栏目分开存。**
   各列表页用的是 `rememberLazyGridState()`（E站还按设置分 `rememberLazyGridState` / `rememberLazyStaggeredGridState` 两套）。
   它们本身是 saveable，但同一宿主里多个栏目共用会互相覆盖——用 `rememberSaveable(tabKey) { … }` 或把 state 放进上面那张 map。

4. **禁漫收藏先提 VM，再进宿主。** 否则「切到收藏→切回主页→再切回收藏」会重新请求一次并回到顶部。

## 原地切换前先确认的三件事（数据层面）

- **E站订阅未登录是空列表，不是错误**：站点给的是 "No hits found"，别按 error 渲染成红字。
- **E站收藏云端未登录会抛错**（`favorites.php` 匿名 302/登录页）：宿主最好先判 `Settings.hasSignedIn`，
  未登录直接把栏目落在「本地收藏」，或显示「登录后可看云端收藏」。本地收藏任何登录态都在。
- **nhentai 热门只有一页**：滚到底不要再触发 loadMore，否则永远空转。

## 相关文件

- 标签条与跳转：`ui/main/SourceSubTabs.kt:46-88`（`navItemsOf(site, PicacgRepository.signedIn()).drop(1)` + `navigate`）
- 宿主：`ui/main/SourcePager.kt:164-169`（`topStrip` 里画两排）、`:176-196`（一页一个源列表）
- 栏目定义：`ui/MainActivity.kt:248-332`
- E站列表：`ui/screen/GalleryListScreen.kt:140-161`、`GalleryListViewModel.kt:24-74`
- E站收藏：`ui/screen/FavoritesScreen.kt:95-97`、`FavoritesViewModel.kt:32-87`
- nhentai：`nhentai/NhentaiListScreen.kt:101-114`、`:399-449`（标签索引）、`NhentaiListViewModel.kt:28,108-121`
- hitomi：`hitomi/HitomiListScreen.kt:75`、`HitomiListViewModel.kt:27,112-136`
- 哔咔：`picacg/PicacgListScreen.kt:71`、`PicacgListViewModel.kt:57,169-212`
- 禁漫：`jm/JmListScreen.kt:70`、`JmListViewModel.kt:12,46-57`、`jm/JmFavoriteScreen.kt:52-82`
