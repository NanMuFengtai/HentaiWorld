# 下拉刷新指示器（1.0.172「能刷但没圈」）

分支 `feat/pull-refresh-indicator`，基于 `main @ ba21600`（1.0.175 + 残留模糊修复）。

## 一、根因

1. **`SearchBarScreen.kt` hosted 分支写了 `isRefreshing = false`**
   首页六源（E 站 + 五源）全部走 hosted 分支（`LocalSourcePagerHostPadding != null`），
   六源的 `isRefreshing` 参数根本没被用，下拉能触发 `onRefresh`、请求也发了
   （`SUBTAB-REQ` 有），但指示器状态永远是 false。`JmFavoriteScreen` 也同样写死。
2. **就算把 `isRefreshing` 传进去，hosted 的指示器也被顶栏盖住**
   hosted 下 `PullToRefreshBox` 是 `fillMaxSize()`，从屏幕 y=0 开始；默认的
   `Indicator` 画在最顶部（约 y=105~210px），而 SourcePager 的搜索条 + 两排标签带
   不透明背景、由外层 `Scaffold` 画在上面，正好盖住它。
   页面内容靠 `hostedPadding` 往下垫才露出来；E 站之所以能看到，是因为 `GalleryList`
   的内层指示器手写了 `padding(top = contentPadding.calculateTopPadding())`。
3. **指示器不应绑加载状态**
   旧实现（五源的 `LaunchedEffect(vm.loading)`、E 站内层的 `snapshotFlow.first`）都等
   `loading` 翻回 false 才收圈，没有上限：
   - 禁漫 `reload()` 有 `if (loading) return` 闸门，loading 卡住时永不清；
   - 哔咔 `reload()` 未登录直接 `syncLogin(); return`，loading 从不置 true，圈永不清；
   - 源卡在 loading 期间 `PullToRefreshBox` 处于刷新态，会吃掉竖向手势。

## 二、改动

- 新增 `ui/tools/PullRefreshUiState.kt`：`rememberPullRefresh(isLoading) { onRefresh }`
  - 指示器只跟「用户下拉过」这个事件走，**不直接等于 loading**；
  - 下拉后最多等 600ms 看加载是否真的开始（未登录直接返回这类空操作立刻收）；
  - 开始后再等它结束，但最多 8 秒；超时照样收，列表自己的加载/错误提示不受影响；
  - 打 `PULL-REFRESH start` / `PULL-REFRESH end started=… finished=… elapsed=…ms` 日志（AppLog，logcat 可查）。
- `SearchBarScreen.kt`：hosted 与非 hosted 两个分支都改用传入的 `isRefreshing`；
  显式 `rememberPullToRefreshState()` + `PullToRefreshDefaults.LoadingIndicator`，
  按顶栏高度 `padding(top = hostedPadding/padding.calculateTopPadding())` 垫到标签条下方；
  样式与 E 站 `GalleryList` 内层指示器一致。
- 接入六源列表：hitomi / htmanga / jm / nhentai / picacg 五个列表页、E 站
  `GalleryListScreen` / `FavoritesScreen`、`JmFavoriteScreen`（原写死 false）。
- `GalleryCommentsScreen` 刷新加 8 秒上限；`GalleryList` 内层 `pullToRefresh` 的
  `snapshotFlow` 等待加 8 秒上限。
- 删除没人引用的 `ui/tools/RefreshableContent.kt`（被 `PullRefreshUiState` 取代）。

## 三、验证（模拟器 5562 · favsplit AVD · x86_64 debug 包）

### 1) 正常网：下拉有转圈、请求发了、结束后收起

- 操作：禁漫列表顶部下拉（`input swipe 540 800 540 2200 400`）。
- logcat：
  ```
  I SUBTAB-REQ: site=jm tab=jm-home page=1 first=true
  I PULL-REFRESH: start
  I PULL-REFRESH: end started=true finished=true elapsed=362ms   （不同轮 362~872ms）
  ```
- 截图：下拉后 ~0.5s 抓屏，标签条下方出现粉色 LoadingIndicator（见 `docs/pull-refresh-evidence/during.png`），
  刷新结束后同一位置消失（`docs/pull-refresh-evidence/idle.png`）。
- 旧的 E 站内层指示器逻辑不变（`GalleryList` 自带 LoadingIndicator），继续可见。

### 2) 卡住的源：8 秒超时自动收圈，之后手势正常

- 用宿主限速代理把禁漫请求拖慢到 8 秒内完不成：
  `slowproxy.py 8899 2`（每连接 2KB/s）+ `settings put global http_proxy 10.0.2.2:8899`。
- logcat：
  ```
  I PULL-REFRESH: start
  I PULL-REFRESH: end started=true finished=false elapsed=8025ms
  ```
- 9 秒后抓屏，指示器已消失（`docs/pull-refresh-evidence/after-timeout.png`），此时请求仍在飞。
- 紧接着上滑列表：首项从「老師的親密指導…」变成「僕っこ幼なじみのまひろ…」，**列表照常滚动**。

### 3) 构建与单测

- `:app:assembleDebug -PreleaseAbi=x86_64`：BUILD SUCCESSFUL
- `:app:testDebugUnitTest`：531 条，0 失败
- `spotlessCheck`：绿

## 四、给质检的判据（logcat）

```
adb logcat -s AppLog:* | grep PULL-REFRESH
```
- 出现 `start` 后，8 秒内必出 `end started=true finished=true elapsed=<ms>`（正常）或
  `finished=false elapsed≈80xxms`（源卡住，超时收圈）；
- 刷新期间抓屏/录屏能在标签条下方看到 LoadingIndicator；结束后消失；
- 不需要读代码状态，日志即口径。
