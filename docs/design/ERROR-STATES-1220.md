# 错误 / 失败态的可执行动作规范（2026-12-20）

- 基线：main `dcc100f`（1.0.390 后）。只读静态核对，**未真机、未造态、未改业务代码**；本文是给下一批派工用的精简规范，不是验收结论。
- 对应外部复审（12-20，KNOWN-ISSUES `:8`）：「E 站错误重试面过宽、限流不识别等待、登录/网络/限流错误页缺可执行按钮」。
- 范围：只补已有错误组件里的动作与文案，不改页面布局、不新增弹窗/教程、不改变入口位置；沿用 `ErrorNotice` / `ErrorMapper` / `ErrorAction` 现有体系（`ErrorMapping.kt`、`ErrorNotice.kt`、`LocalizedError.kt`）。
- 标 **确认缺陷** = 代码现状可直接读出；标 **规范建议** = 体验取舍。需要所有者确认的只有 1 件（§4 ⚑）。

## 0. 一句话结论

`ErrorMapper` 已按类别算好动作（`ErrorMapping.kt:331-348`：登录失效→去登录、限流→稍后再试、404→换源/返回……），但**全站 18 个列表/详情错误点都写死了 `actions = listOf(ErrorAction.RETRY)`**，把分类动作整份覆盖掉（清单见 §2 #1）。这是「错误页缺可执行按钮」的主根因，不是缺新组件。另外限流没有等待秒数、统一样式页有三处没传 `actionHandlers` 导致零按钮。共核实 **10 条确认缺陷（P1 5 条、P2 5 条）**。

## 1. 统一表达原则（下一批照此做）

| 错误类别（`ErrorKind`） | 主按钮（实心） | 次要动作（文字按钮，最多 2） | 不该出现 |
|---|---|---|---|
| 网络/超时/代理/连接中断（OFFLINE、PROXY_FAILURE、TIMEOUT、CONNECTION_INTERRUPTED） | 重试 | 查看已下载（仅当离线且有已完成下载）、返回 | 去登录、换源 |
| 登录失效/未授权（AUTH_EXPIRED） | 去登录（按源跳现有账号页） | 重试、返回 | hitomi/绅士漫画显示去登录（无账号体系） |
| 限流/等待（RATE_LIMITED，429/403-cap） | 「N 秒后可重试」（倒计时内禁用；到 0 可点）⚑ | 返回、换源搜索（有标题/查询词时） | 可立刻点的「稍后再试」、自动循环请求 |
| 源拒绝/解析失败/不存在（SOURCE_FORBIDDEN、PARSE_FAILED、NOT_FOUND） | 换源搜索（NOT_FOUND/PARSE 优先）或 重试（403） | 换源搜索、返回 | 404 也一遍遍重试 |
| 源不支持查询（Unsupported） | 无 | 编辑关键词、换来源、返回 | 显示成「加载失败」、给无意义重试 |
| 空结果（loaded && empty，无错误） | 无 | 编辑关键词、换来源、清空筛选 | 错误样式 / 重试按钮 |

规则：

1. **不再写死动作列表**：页面先取 `classification.actions`，再用已有 handler 过滤（`ErrorNotice.kt:83` 的 `errorNoticeActions`、`ReaderScreen.kt:422-442` 是正范例）；handler 缺失的动作会被自动过滤，所以动作与 handler 必须成对补齐。
2. **一个主按钮 + 至多两个文字次按钮**；沿用 `ErrorNotice` 现有 48dp 按钮 / FlowRow 折行 / 折叠「错误详情」；不新增大弹窗、不改错误区位置。
3. **主按钮文案就是动作**：重试 / 去登录 / 换源搜索 / 换来源 / N 秒后可重试；不出现点了没反应的「稍后再试」。
4. **按条件显示**：无账号源不造登录；无标题/查询词不显示「换源搜索」；有已完成下载才显示「查看已下载」。
5. **错误 ≠ 空结果**：`loaded && empty` 走空态文案与编辑关键词；`Unsupported` 用专属文案与换源；两者都不是「加载失败」。
6. **归属**：错误分类 / `retryAfterSeconds` 透传在铁匠（`ErrorMapper`、`SourceException`）；页面动作与渲染在码匠（沿用既有 `error_*`、`error_action_*` key，不新造第二套文案）。

## 2. 最值得先修的 10 个场景（按用户影响排序）

| # | 场景 | 当前界面 / 代码（确认缺陷） | 应给的动作 | 级别 | 归属 |
|---|---|---|---|---|---|
| 1 | **列表首屏/翻页加载失败**（E 站 + 五源列表 + 全源首屏） | 全部写死只重试：E 首屏 `GalleryList.kt:206-215`、E 翻页追加 `LoadStateIndicator.kt:24-31`、`HitomiListScreen.kt:193-204`、`HtmangaListScreen.kt:188-199`、`JmListScreen.kt:215-225`、`NhentaiListScreen.kt:303-312 & 367-372`、`PicacgListScreen.kt:234-243`、`SourceResearchScreen.kt:333-342 & 1013-1028`。于是 401/403/404/429/解析失败一律只有「重试」；E 站连「作品不存在」也只给重试（外部复审「E 站重试面过宽」） | 网络类：重试（主）；登录失效：去登录（主，按源账号页：E→SignInScreen、NH→NhentaiAccountScreen、JM→JmLoginScreen、哔咔→PicacgAccountScreen；hitomi/绅士漫画不显示）；404/解析失败/403：换源搜索 + 返回；限流：见 #4；离线且有已完成下载加「查看已下载」 | P1 | 码匠（页面接 handler）+ 铁匠（如需按源提供登录路由/分类） |
| 2 | **详情整页加载失败**（五源 + E 站） | `HitomiDetailScreen.kt:172-178`、`HtmangaDetailScreen.kt:154-158`、`JmDetailScreen.kt:299-305`、`NhentaiDetailScreen.kt:199-203`、`PicacgDetailScreen.kt:203-207`；E 站 `GalleryDetailErrorTip`（`GalleryDetail.kt:147-155`，被 `GalleryDetailScreen.kt:330`、`GalleryDetailContent.kt:327 & 407` 调用），全部强制只重试。登录失效无「去登录」，404/解析失败无「换源搜索/返回」 | 同 #1；详情页有标题，可复用阅读器的「换源搜索」入口（`ReaderScreen.kt:430-436`：`SearchPageScreenDestination(initialQuery = title, initialTarget = "")` 或统一结果页）；主按钮按分类，次按钮「返回」 | P1 | 码匠 |
| 3 | **统一历史 / 统一收藏（及未接入的统一下载）读取失败没有按钮** | 三处 `LocalizedErrorNotice(raw = error)` 都没传 `actionHandlers`（`UnifiedHistoryScreen.kt:311-314`、`UnifiedFavoritesScreen.kt:290-293`、`UnifiedDownloadsScreen.kt:113-116`），可用动作被过滤为空 → 错误区零按钮；统一历史顶栏只有搜索/清空（`:227-250`），**没有刷新或下拉刷新**，只能离开重进或切来源芯片。统一收藏顶栏有刷新（`:255`），但它走 `syncNow`，会顺带站内同步；统一下载页目前未接主菜单（`SourcePager.kt:303` 仍进 `DownloadsScreen`） | 三页错误区加「重试」主按钮：历史 `loadTrigger += 1`；收藏只调本地 `refreshEntries()`（不触发 syncNow）；下载重新读清单。均为本地读取错误，不需要登录/换源；可带「返回」 | P1 | 码匠 |
| 4 | **限流（429 / 源 ban / 更新 403）不认识等待** | `ErrorKind.RATE_LIMITED` 只有 `RETRY_LATER`（`ErrorMapping.kt:345`），`ErrorClassification`（`:108-114`）没有等待秒数字段；`SourceException.RateLimited(retryAfterSeconds)` 已有秒数（`SourceException.kt:24-25`）、hitomi 已解析 Retry-After（`HitomiApi.kt:187`）、哔咔 429 未带（`PicacgErrors.kt:46`），`ErrorMapper` 未透传。后果：列表/详情把它覆盖成「重试」→ 立刻再打一次；阅读器 `ReaderScreen.kt:425` 的「稍后再试」也是立即 `initRetryToken += 1`；更新页限流时 `actionHandlers = emptyMap()`（`UpdateScreen.kt:230-242`）→ 过滤后无按钮，只剩一句「更新请求过于频繁」 | `ErrorClassification` 增可选 `retryAfterSeconds: Long?`（铁匠从 `SourceException.RateLimited` 透传；无秒数给默认退避 ⚑）；限流主按钮显示「N 秒后可重试」并禁用至倒计时结束，不自动循环；更新页同样给倒计时按钮；次按钮「返回」 | P1 | 铁匠（秒数/分类）+ 码匠（按钮倒计时） |
| 5 | **登录失效没有「去登录」** | 分类本来给了 `AUTH_EXPIRED → LOGIN`（`ErrorMapping.kt:341`），但列表/详情调用点（#1/#2）覆盖成只重试，实际看不到去登录。做得对的参照：`ReaderScreen.kt:415-429`（按源映射登录路由）、`JmFavoriteScreen.kt:147-150`、`PicacgListScreen.kt:267-278` 的登录墙。哔咔 401 自动重登失败后回到列表同样只看到重试 | 按源登录路由同 #1；「去登录」为主按钮，「重试」次之；hitomi/绅士漫画无账号体系不显示登录（只重试/换源）；登录返回后是否自动重载页面需实现时确认（未验） | P1 | 码匠 |
| 6 | **全源结果页：源段失败 / 不支持查询只有文字或小图标** | 不支持查询的提示只有两行文字，无按钮（`SourceResearchScreen.kt:314-331`）；整页失败只「重新加载」；失败源被折叠进「其他来源」，行尾只有小重试图标 `SourceStatusRow`（`:900-924`，`onRetry` 仅首屏失败时给，`:610-630`、`:830-840`），已单独显示的源段首屏失败亦然。用户看不到登录/等待动作，失败原因只在小字里（`failureTitleOf`） | 不支持查询：「编辑关键词」（沿用 `search_edit_keyword`）+「换个来源」；源段失败：按 classification 给主动作（去登录 / N 秒后可重试 / 重试），保留 48dp 可读文字按钮；保留「其他来源」折叠习惯、不改自动加载上限 | P2 | 码匠 |
| 7 | **登录表单失败呈现弱** | E 站密码登录失败弹窗只有「知道了」（`SignInScreen.kt:126-139`），文案推荐「通过网页登录」却没有直达按钮；禁漫登录失败只显示一行文本（`JmLoginScreen.kt:109-110 & 129`，原文如「登录失败」）；哔咔账号页同样只有一行错误文本（`PicacgAccountScreen.kt:144-150`），都没走 `ErrorNotice` 的分类标题/建议/详情。表单底部「登录」按钮仍可再次提交 | E 弹窗加次按钮「通过网页登录」（关弹窗→现有 WebView 登录入口，复用 `sign_in_via_webview`）；禁漫/哔咔登录失败至少把一行原文换成按 ErrorMapper 分类的人话标题，保留原「登录」重试，不新增大弹窗 | P2 | 码匠 |
| 8 | **WebDAV 手动同步失败只有一句通用状态** | `WebDavSyncSection.kt:126-141` 只监听 `WorkInfo.State.FAILED`，写死「同步失败：检查地址、账号和目录权限」，Worker 的真实失败原因（401/404/网络/远端日志损坏/大小不一致等，1.0.390 已 fail-closed）被丢掉。页面仍有「测试连接」（`:206-226`）、「立即同步」（`:228-237`）和向导入口，但用户不知道哪一步错；自动同步通知（`AutoSyncNotifier`）反而有原因文案 | 让 Worker 的 `outputData` 带出结构化失败原因（码+参数），页面在原 status 处多一行「原因」；保留现有两按钮（测试连接=首选诊断），可选折叠详情；不新增页面；复用自动同步那套原因来源 | P2 | 铁匠（Worker 输出）+ 码匠（一行展示） |
| 9 | **下载卡失败：点「失败」文字不重试** | 失败/未启动都映射到右侧无文字 ▶ 图标（`DownloadCard.kt:79-84 & 267-291`，该按钮 `contentDescription = null`），卡片上的「失败」状态文字（`:173-176`）不可点，也不显示原因；KNOWN-ISSUES「1.0.342 观察①」明确：点失败文字不触发重试，须走 ⋮→重新下载。⋮ 菜单里有重新下载 | 失败态在卡片内给带文字的「重试」（≥48dp；同时补 a11y 名称）；暂停/未启动态给「继续」；保留 ⋮→重新下载；原因（归档失败/普通失败）沿用现有文案 | P2 | 码匠 |
| 10 | **跳页中间页失败只有重试，无效参数会死循环重试** | `ProgressScreen.kt:44-62 & 69-74`：只有 `[RETRY]`（`error = ""` 会重跑，逻辑本身没错），没有「返回」；当 `gid == -1 / token == "invalid" / page == -1`（旧深链、失效 token）时用「被玩坏了」走 `classifyMessage → UNKNOWN`，点重试仍会得到同一错误，永远出不去 | 无效参数/404/解析失败时不显示重试，给「返回」；网络类保留「重试」+「返回」；用 `ErrorMapper` 分类而非只认 RETRY | P2 | 码匠 |

**已达标参照（实现时可照抄）**：阅读器首屏失败已按分类给动作并配齐 handler（`ReaderScreen.kt:409-445`：重试、去登录、换源搜索、返回、查看已下载、重设目录；仅限流即时重试的问题归 #4）；阅读器逐页图片失败（`PagerItem.kt:191-217`：重试当前页/下一页/返回）；更新页 TLS/校验失败有专门人话与重试（`ErrorMapping.kt:317-321`、`UpdateScreen.kt:226-245`，限流无按钮问题归 #4）。

## 3. 只读核对边界

- 以上全部为 **main `dcc100f` 的静态代码结论**；未真机造态（未断网/未触发 429/未点登录过期/未制造 WebDAV 失败）。「确认缺陷」指代码行为可直接读出（动作列表被覆盖、handler 未传等），实际界面呈现仍需质检真机复核。
- 未逐源联网确认 429 是否真的走到 `SourceException.RateLimited`（目前只见 `HitomiApi.kt:187`、`PicacgErrors.kt:46` 两处抛出点；E 站出口被限流/封禁时走哪一类错误需铁匠核）；`SourceException.RateLimited.retryAfterSeconds` 在 hitomi 之外的真实填充情况未验。
- 未纳入本轮：登录成功回跳自动重载、乐观刷新等行为改动；列表错误时「保留旧数据只提示」策略；#31 硬编码清理（登录/WebDAV/错误消息中文另行批次）；#30 的 `ErrorNotice` 视觉改版。
- 本文不改业务代码；不 push / 不 merge。

## 4. 需要所有者确认（仅 1 项）

- **⚑ 限流无 `Retry-After` 秒数时怎么办**：推荐**默认等 30 秒**并在按钮上显示倒计时禁用，期间不发请求；到 0 自动变可点，用户也可以返回/换源。替代是只显示「稍后再试」不可点（更保守但用户不知道等多久）。有秒数时一律用源的秒数。其余动作均为补回 `ErrorMapper` 现有设计，不改入口和习惯，无需确认。

## 5. 实现状态（2026-12-21 · 1.0.424 候选）

- 本文件 10 条确认缺陷均已在 1.0.424 候选实现（合并提交 `62b0c95`，测试 app 152 套 / 1009 条、core:common 33/337、core:data 23/250，0 失败）；真机造态证据见 `docs/ACCEPTANCE.md` 1.0.424 节与 `out/qa-1.0.422/REPORT.md`、`REPORT-2.md`、`out/qa-1.0.424/REPORT.md`（候选验证）。
- 主要落点：
  - 动作与 handler：`ui/common/PageErrorActions.kt`、各列表/详情错误区、统一历史/收藏/下载重试接线；`ErrorNotice`/`PageErrorNotice`/`LocalizedErrorNotice` 增加可选限流类别、秒数与 `rateLimitKey`。
  - 限流：#4 的数据层解析（`RateLimit.kt`、`ErrorClassification.retryAfterSeconds`）+ UI 共享倒计时（`RateLimitCountdown.kt`、`UiError`）；重试类动作（RETRY/RETRY_LATER/RETRY_CURRENT_PAGE）倒计时期间禁用，返回/换源搜索/去登录/下一页/查看已下载仍可用，不自动重试；连续同秒数错误用唯一 token 重新计时；E-Hentai Paging 的下拉刷新/SearchBar/随机/跳页/末页、E 详情刷新、E 阅读器操作面板、更新页「下载并安装」均纳入门禁；更新页限流有倒计时重试并保留返回。
  - #7 登录表单：E 站密码登录失败弹窗保留「知道了」并加「通过网页登录」；禁漫/哔咔登录失败按分类显示人话主文案并保留匹配到的原文（账号/密码错误、哔咔 1029 设备时间提示），原文收进可展开详情。
  - #8 WebDAV：`SyncFailure.kt` 20 个稳定原因码 + 可选 HTTP 状态，`SyncWorker` 通过 `outputData` 输出并持久化安全字段；`WebDavSyncSection`、`AutoSyncNotifier`、`SyncWizardDialog` 共用同一原因文案，测试连接/立即同步/向导入口保留；401/403/404/405/409/423/507、协议/损坏/大小不一致/本地失败不再无限重试，网络/5xx/429 保持重试。
  - #9 下载卡：失败态「重试」、暂停/未启动「继续下载」，≥48dp，复用 `DownloadService.startDownload`；保留 ⋮ 重新下载。
  - #10 ProgressScreen：无效参数只返回；网络/超时/未知重试+返回；登录失效登录+重试+返回；限流倒计时重试+返回。
- 剩余边界（不阻断本批，已记入 `docs/KNOWN-ISSUES.md`）：>365 天长等待继续禁用；部分 `remember` 错误状态在界面/进程重建时丢失倒计时（可立即重试，不会变长）；E 站 SpiderQueen 内部自动重试未改、E 页加载器仅靠 ban 文本推断秒数；哔咔仓库自动恢复过期错误不保留秒数；更新页、禁漫登录、禁漫评论等部分错误状态未持久化；#8 新原因文案沿用 WebDAV 页既有的硬编码中文（#31 P3），未做四语资源；真实账号站内取消成功、`remoteCanceled` 故障注入、真实 WebDAV 周期通知/系统通知显示等以质检报告未验项为准。
