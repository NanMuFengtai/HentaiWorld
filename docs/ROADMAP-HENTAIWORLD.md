# HentaiWorld 任务总表（2026-12-10 立）

> 这份是唯一的总表。每晚开工先看这里，做完一项勾一项；数字与结论以本表 + `docs/ACCEPTANCE.md` 为准。

## 0. 现状基线（12-22 03:40 · 线上 **1.0.431** 已发新仓为 Latest 并通过发布后活验证；旧仓冻结在 1.0.236；用户指示「以后做好就发」）

| 项 | 值 |
|---|---|
| 线上版 | **1.0.431**（12-22 凌晨批：自动屏蔽（设置规则管理、标题包含/标签整条精确、六源发现列表、站内收藏旁路）+ 全屏蔽空页有界续取与显式继续入口 + 列表请求代次门与写入失败防护）：新仓 `NanMuFengtai/HentaiWorld` Latest `v1.0.431`（12-22 03:25 CST 发布，附件 `HentaiWorld-1.0.431-10431.apk` 13,901,464 字节，sha256 `7580fbdcdc56f739877db9854552107beb3b7d1bff0b06866fdaa98d250489ef`，`BUILD_TIME: 1797876100`、`COMMIT: d83e448`；digest/下载重算一致，notes `out/release-notes-1.0.431.md`，release id 491722936）。上一版 **1.0.424**（12-21 23:13 CST，`HentaiWorld-1.0.424-10424.apk` 13,845,124 字节，sha256 `ebc60621216effb687e94f62ec7df94fabdbf8ffdc314028f0ec64a94427bc4f`，`BUILD_TIME: 1797865071`、`COMMIT: 62b0c95`，release id 491403260）；再前 **1.0.397**（12-20 18:47 CST，13,773,736 字节，sha256 `10590eb8…d187`，`COMMIT: 00d2f93`）、1.0.390（13,757,348 字节，`COMMIT: 895ef1a`）、1.0.378（`a0d9462`）、1.0.370（`142ca2c`）、1.0.359（`58496ac`）、1.0.348（`b82d6b5`）、1.0.342（`6823fe2`）、1.0.324（`50965f7`）、1.0.316（`e6b05e6`）、1.0.310（`0ef317b`）、1.0.303（`73aa743`）、1.0.247（`1d5d00b`）；旧仓 `NanMuFengtai/ehviewer-pro-apk` 冻结在 `v1.0.236`。未发布候选：1.0.314、1.0.356、1.0.388、1.0.422（均已由正式版取代） |
| 代码 | `main` 发布提交 = `d83e448`（1.0.431，tag 指向；docs 后续提交不改变发布提交）；1.0.431 = 铁匠 `a9be718` + `44b7cfc`（merge `92b3ea7`）+ 码匠 `d48b348`（cherry-pick `28ee943`）+ `43b7f4a`（cherry-pick `37425be`）+ 皮匠规格 `424a792`（cherry-pick `d83e448`）；1.0.424 = `62b0c95`；1.0.397 = `00d2f93`；1.0.390 = `895ef1a`；1.0.378 = `a0d9462`；1.0.370 = `142ca2c`；1.0.359 = `58496ac`；1.0.348 = `b82d6b5`；1.0.342 = `6823fe2`；1.0.324 = `50965f7`；1.0.316 = `e6b05e6`；1.0.310 = `0ef317b`；1.0.303 = `73aa743`；1.0.247 = `1d5d00b`；1.0.236 = `8499b8f` |
| 测试 | app **160 suites / 1054 tests** 0 失败、core:common 33 suites / 337 tests 0 失败、core:data 23 suites / 250 tests 0 失败、`spotlessCheck` 通过、`tools/check-i18n.ps1` PASS（四语各 1138 key、占位符 3414 项 0 不一致）（1.0.431，12-22 02:02–02:06 集成，日志 `out/final-tests-1.0.431.log`）；1.0.424 时 app 152/1009、四语 1112 key；1.0.397 时 app 140/918、core:common 32/323、core:data 22/243；1.0.390 时 app 139/893、core:data 22/243；1.0.378 时 app 136/868、core:data 21/215 |
| 1.0.228 验收（质检 5554 + 书虫 5560） | 全覆盖：菜单 9 项（1080 单列 9；720 三列×3 行 9 项均点得到）、分类页六源真实数据、点标签进结果+返回保位（E/nh/禁漫/绅士/哔咔登录门）、原 8 项、随机/末页/跳页 25s 各 1 条无 OOM、左缘无抽屉、T1、S19、qa-subtabs T1–T7 绿；书虫弱网预加载 1.0.219 复验数据也已入 ACCEPTANCE |
| 12-16 18:00 任务 | 用户 10:11「分类页」需求：右下菜单第 9 项「分类」+独立分类页（默认当前源、顶部分源、FlowRow 换行、点标签进结果、返回保位、小屏不裁切）**已完成并发布 v1.0.228**；排行/推荐未接（源无可用页面，见 `docs/CATEGORY-SOURCES.md` §3） |
| 1.0.232（12-17 凌晨验、09:11 CST 已发布） | 用户 12-16 23:39 反馈「标签页不能左右滑动切换」→ `6552d66` 分类页内容区改 `HorizontalPager` 左右滑切相邻源（首页六源顺序），顶栏固定不跟屏滑、选中 tab 同步可见、各源保位不重请求、不改首页源/不压返回栈；质检 5554 先复现 1.0.228 失败对照（`out/qa228fail/`），再验 `out/HentaiWorld-1.0.232-10232.apk`（13,197,704 字节，sha256 `e8cf9ced…fa0e`，arm64 `b8e3abe5…292a`）B–F 全通过、质检结论可发：`out/qa232/SUMMARY-232.md`；app 单测 572 条 0 失败。**用户 09:07 指示「发布，以后做好就发」→ 09:11 已发为 GitHub Latest**（回读 digest/下载哈希一致，非草稿非预览） |
| 08:00 收口（12-17） | 全量单测 app 572 + core:common 303 + core:data 215 = **1090 条 0 失败**、`spotlessCheck` 绿；1.0.232 正式签名候选在 `out\`（通用包 13,197,704 字节 sha256 `e8cf9ced…fa0e`，arm64 `b8e3abe5…292a`），发布前未动；5554/5560 模拟器已关、Gradle/Kotlin daemon 已停；今晚分支 `feat/category-page`、`feat/category-data` 已合 main `8d564e1`；远端未合仅历史旧支 chore/doc-source-subtabs、docs/ios-gap-20261215、feat/hitomi-source、feat/reader-pager-check、feat/search-all-sources。**09:11 用户指示「发布，以后做好就发」后已发布为 v1.0.232 Latest**（见上）；**新约定：验证通过即发布，不再逐次等确认** |
| 作废 | `1.0.179`（1fe4c51f）作废：AppUpdater 找不到通用包命名；`1.0.181`（75fc8b83）作废：质检补验发现 E 站随机/末页 OOM 崩溃 |

### 12-22 凌晨 · 自动屏蔽 / 全屏蔽空页有界续取 / 请求代次门（1.0.431 已发布）

- **背景与决定**：所有者 12-21 确认自动屏蔽口径并先入待办；12-22 00:10 说「开工」后实施。设置内独立入口；关键字区分大小写；标题字面包含、标签整条精确（支持 `命名空间:标签`，裸标签匹配任意命名空间同名标签）；每条至少勾一项、都勾=任一命中；不做正则；只过滤六源发现类列表，历史/收藏/下载不动；不显示已隐藏计数；旧 EhFilter 独立；标签规则只对列表带标签的 E-Hentai/hitomi/哔咔生效，nhentai/绅士漫画/禁漫仅标题规则且不额外请求详情；规则存本机 DataStore（不参与同步/导出），界面 80 字符上限按 UTF-16 单元。
- **实现**：码匠 `d48b348`（设置入口/管理页/校验/四语 25 key、五源原生列表过滤与有界续载）+ `43b7f4a`（nhentai/哔咔收藏模式旁路、五源空态可下拉/顶栏续载、`ListRequestGate` 与 JM 参数快照、保存/删除失败捕获与第六个 key `auto_block_write_failed`、删除防重复）；铁匠 `a9be718`（规则存储/匹配器、E 站旧过滤后自动屏蔽与按需批量补标签、`GalleryListViewModel` 失效、统一搜索各源与 JM 过滤）+ `44b7cfc`（每批最多 4 页续取状态机、E Pending 异常与「更多」继续行、旧 EhFilter 空页恢复 `emptyResult`、统一搜索/禁漫游标与 pending 主区/继续行）；皮匠 `424a792`（`AUTO-BLOCK-1221.md`）。
- **复核与返修**：巡检首轮判需修后合并，列 6 项必须修（收藏模式误过滤、五源空态无恢复、统一搜索空页误报无结果、E Paging 无界追页与旧过滤空页语义、JM/列表请求竞态、设置写入异常崩溃）；`44b7cfc`/`43b7f4a` 修复后二轮均判可合并。低风险记录：TOPLIST 页码提示/末页按钮禁用可能滞后、E 极小 NoHits 空提示边界、全部源顶栏刷新对 pending 空源无操作、JM reload 旧 items 可能保留（既有）、统一搜索继续行硬编码中文、源搜索 nhentai 分页 429 为既有错误展示缺口。
- **集成验证**：合并 main `d83e448`（count 431 → 1.0.431/10431）；app 160 套/1054 条、core:common 33/337、core:data 23/250 全过；spotless 与 i18n（1138 key、3414 项）通过。
- **质检**：候选 `out/qa-1.0.431/REPORT.md` + `REPORT-2.md` 最终 **可发布**：升级保数据；设置/CRUD/校验/四语/深色 2.0 字体/横屏通过；hitomi/E 真实标题与标签语义通过；统一历史/收藏不受影响；E 全空批（283 规则）4 页请求后停 18 秒、只显示「更多」，点击续第 5–8 页（含 gid 4400688）再预取第 9–12 页停在「更多」（两批 4 页）；hitomi 空态 page 0–3 → 下拉 page 4–7；nhentai page 1–4 → 下拉 page 5–8；JM 搜索首批 4 条→下拉再 4 条；统一搜索全部源 `ai`/`的`、只看禁漫 pending/继续与不重复通过；OBS-431-01/03 关闭；logcat 2,590/冷启 438 行 FATAL 0/ANR 0；未验：非空 nhentai/哔咔站内收藏（无账号）、绅士/哔咔原生列表、hitomi 标签正向、顶栏刷新按钮独立点击、英文界面的继续加载中文等（见 `docs/KNOWN-ISSUES.md`）。
- **发布**：`v1.0.431` 12-22 03:25:45 CST 新仓 Latest（release id 491722936，非草稿非预发布），tag/target `d83e448`；附件 13,901,464 字节，digest 与下载重算 `7580fbd…489ef` 一致；正文 6,033 字符/37 行，末尾三行完整（`BUILD_TIME: 1797876100`、`COMMIT: d83e448`），旧仓仍 `v1.0.236`。
- **发布后活验证（PASS，`out/qa-1.0.431/REPORT-LIVE.md`）**：匿名 API 配额 0（403）；本地只读 CONNECT 代理仅对 `api.github.com` 附加本机 gh 凭据、响应原样透传，真实 API 返回 `v1.0.431`（release id 491722936、非草稿非预发布、target `d83e448`）、body 6,033 字符/37 行、附件 13,901,464B / digest `7580…489ef`；应用 `03:32:33 200 OK rem=4977`。设备基线 `last_update_time` 为未来值导致启动自动检查被跳过，本轮走 **设置→关于→检查更新** 手动路径进入更新页（**启动更新弹窗未验**）。更新页 8 屏扫描：`**`/反引号/`##`/`###`/`](`/行首 `>` 0 命中，粗体/行内代码/圆点列表/小节标题正常；首行 `## HentaiWorld 1.0.431（10431）` 按 `ReleaseNotesMarkdown.visibleBlocks` 设计隐藏由页面标题替代，其余 23 个非空行全文匹配；底部三行完整（SHA256 单节点）。真实下载经 GitHub→release-assets，`update.apk` 13,901,464B 且 sha256 一致；系统安装升级为 1.0.431/10431、firstInstallTime 保留、关于页 `1.0.431 (d83e448)`、数据与 prefs 不变；再次真实 API 200（rem 4974）显示「已是最新版本」「上次检查 03:36:54」；设置自动屏蔽入口/空态说明正常。logcat 3,383 行（冷启 377 行）FATAL 0/ANR 0（AndroidRuntime 50 行=10 次 uiautomator）；环境/数据/偏好恢复，最终设备 1.0.431 且 APK sha256 与候选一致。测试工具插曲（TLS 1.3 Python 代理传 194KB 响应 BAD_DECRYPT、固定 TLS 1.2 后正常；CA 命名空间/重挂），非应用缺陷。未验：启动更新弹窗；真实 API 使用 gh 凭据（非匿名）。

### 12-21 晚 · 默认关 / 错误态 / 收藏取消 / 限流倒计时 / WebDAV 失败原因（1.0.424 已发布）

- **背景与决定**：所有者 12-21 确认日志与崩溃诊断默认都关并解耦（已存值不覆盖）；统一收藏取消默认「仅移除本地」+ 本地隐藏标记，nhentai/禁漫/哔咔可选同时取消站内账号收藏，失败不动本地；限流可解析就精确倒计时，否则 30 秒兜底并写「约 30 秒后」，倒计时期间禁用重试、不自动重试；首页/全部源/隐私模式等改版暂不动；自动屏蔽仅入待办未开工，E 详情两处待所有者定。
- **修复**：
  - 铁匠 `fix/log-defaults-decouple-1221`（`2b6fd80`+`90ff28b`）：`log_enabled`/`save_crash_log` 默认 false；普通日志（Logcat/AppLog/内存/普通文件/SAF 普通镜像/RecentLog）与崩溃诊断（内部 `files/crash`、外部 crash、hprof；SAF 崩溃副本需两开）拆分互不连坐；崩溃仍调系统默认处理器；启动清理两类目录 7 天外普通文件与开关解耦（不建目录/不递归/不抛）；`internalSizeKb` 统计 logs+crash；四语文案更新；`LogGateTest`/`LogPolicyTest`/`AppLogPruneTest` 等。巡检复核通过（先发现清理门禁问题，`90ff28b` 修复）。
  - 码匠 `fix/error-actions-p1-1221`（`a528a4b`）：新增 `PageErrorActions.kt`，列表/详情/统一历史/收藏/下载/来源搜索按 `ErrorClassification` 生成动作并配 handler（按源登录路由、换源搜索、返回、查看已下载）；统一历史 `loadTrigger++`、收藏仅本地 `refreshEntries`、下载 `refreshToken++`；24 文件。
  - 铁匠 `fix/favorite-removal-data-1221`（`79c9595`+`1e4052b`）：`FavoriteRemoval` + `FavoriteHiddenStore`（独立 `files/favorites/hidden.tsv`，排序/原子写/损坏隔离）；仅 EH/NH/JM/PICACG 写隐藏；`SyncLocalLog` 采集/SET/DEL/remember 与 `EhDB.syncPutFavorite`/`syncFavoriteRows` 排除隐藏槽位，显式收藏清标记；`FavoriteHiddenSyncTest` 5、`SyncEngineTest` 两台设备场景。巡检复核通过。
  - 码匠 `fix/error-actions-p2-1221`（`d8401fe`+`bc0ab79`）：E 登录失败弹窗加「通过网页登录」；禁漫/哔咔登录失败用分类人话主文案并保留匹配原文（哔咔 1029 校准提示）；下载卡失败「重试」/暂停「继续下载」≥48dp；ProgressScreen 无效参数仅返回、网络/超时/未知重试+返回、AUTH 登录+重试+返回、限流倒计时+返回；`LocalizedError` 保留 `matched.titleText`。巡检复核发现下载重试/Progress 三动作/登录文案等并修复后通过。
  - 铁匠 `fix/rate-limit-wait-1221`（`95585c8`）：`RateLimit` 解析 Retry-After（整数秒/HTTP-date）、X-RateLimit-Reset、E ban 文本；`ErrorClassification.retryAfterSeconds` 沿 cause 链透传；hitomi/nhentai/htmanga/picacg/JM/EhFavorites/GitHub Updater/AppUpdater 接入；单测 16+。巡检复核通过并指出多数 VM 转 String 会丢秒数。
  - 码匠 `fix/unified-favorite-cancel-ui-1221`（`1340462`+`ce22b5d`）：统一收藏弹窗六源矩阵、实心「仅移除本地」48dp 默认焦点位于 Dialog confirmButton 组合内、站内取消警示色选项、操作中禁用/不可关、失败/部分失败分支；四语 11 key；`UnifiedFavoritesRemoveTest` 7。巡检先指出外层 FocusRequester 只等一帧问题，`ce22b5d` 修复后通过。
  - 铁匠 `fix/publish-release-safety-1221`（`e202a9e`+`d08203a`）：发布前本地校验（文件名/BuildConfig/aapt2/HEAD/归档与 universal SHA256/脏树）与只读远端校验（main=HEAD、tag/Release 不存在）；分页 Release 列表发现草稿（弃用 `/releases/tags`），先草稿→记录 id→固定 tag→回读→公开→最终回读；失败只清理本次草稿（按 id DELETE 后 GET 404）与 tag，公开后不删；409/422 幂等；旧仓 1.0.236 守卫。巡检两轮复核通过（指出 tag 端点对草稿不可靠后修复）。
  - 铁匠 `fix/webdav-sync-failure-reason-1221`（`e933d36`）：`SyncFailure` 20 码+可选 HTTP 状态，Worker outputData/持久化只含安全字段；`DavException.detail` 精确标注；配置/401/403/404/405/409/423/507/协议/损坏/大小/本地失败不再重试，网络/5xx/429 保持重试；设置页/自动通知/向导共用原因，旧 outputData 回退；`SyncFailureTest` 8、core 细节用例。巡检复核通过。
  - 码匠 `fix/rate-limit-countdown-ui-1221`（`d6e45d1`+`0db9d7e`）：`UiError(token)`、`RateLimitCountdown`（elapsedRealtime、饱和、>365 天长等待、30 秒兜底「约」、秒/分/时/天文案）；仅禁 RETRY/RETRY_LATER/RETRY_CURRENT_PAGE，保留返回/换源/登录/下一页；请求开始清旧错误，新错误唯一 token 让同秒数重新计时；覆盖六源列表/详情、E Paging 与详情、来源搜索、Progress、Update、Jm 收藏/评论/登录、哔咔账号、nhentai 标签/分页、阅读器加载器与页错误；E 列表下拉/SearchBar/随机刷新跳页末页、E 详情刷新、E 阅读器面板、更新页下载并安装/顶部检查更新纳入门禁；修复 nhentai `retryLoadMore`；四语 6 key。巡检先指出同秒数不重置、E Paging 刷新绕过、下载并安装未门禁 3 项，`0db9d7e` 修复后通过。`app` 150 套/992 条（分支），合并后 152/1007。
  - 铁匠 `fix/update-download-rate-limit-1221`（`28a77d1`）：`Updater.download` 403/429 复用 `gitHubRateLimitException` 读取响应头抛带秒数 `HttpRateLimitException`，非限流保持原 `IOException("下载失败：HTTP <code>")`；`UpdateRetryTest`/`ErrorMapperTest` 各加 1 条；巡检复核通过。
- **合并与集成**：`efca29a` → `d9a44de` → `0f34105` → `19ca176` → `c3fa41f` → `260aa90` → `37e24ba` → `0e5437e` → `d551745` → `62b0c95`，count=424 → 1.0.424/10424；`check-i18n` PASS（四语 1112 key、占位符 3336 项 0 mismatch）、spotless 通过；app 152 套/1009 条、core:common 33/337、core:data 23/250 全过。
- **质检**：1.0.422 候选 `out/qa-1.0.422/REPORT.md` + `REPORT-2.md` **可发布**；1.0.424 定向复验 `out/qa-1.0.424/REPORT.md` **可发布**。实测：1.0.397→1.0.422→1.0.424 升级数据一致、firstInstallTime 保留；日志/崩溃四组合与 7 天清理（SAF 未验）；收藏六源矩阵、nhentai 仅本地写 hidden.tsv、重启仍隐藏、未登录站内取消失败本地不动（默认焦点未确证，真实站内取消/重挂/remoteCanceled/双设备未验）；nhentai 401 去登录、hitomi 断网查看已下载、Progress 无效深链仅返回；更新页 429 精确倒计时/同秒数重计/无头约 30 秒/超大长等待，E 列表快捷菜单与刷新门禁，hitomi 列表 API 429 8 秒，nhentai 列表无头约 28 秒/有头 9 秒、JM 列表 429、nhentai 阅读器页 429、E 详情刷新守卫；1.0.424 更新下载 429 Retry-After 6/12/20 截到 3/9/18 秒、倒计时无请求、归零可重试、无头约 27 秒；WebDAV 401/404/507/500/损坏/大小不一致/恢复 normal；冒烟 E/hitomi/nhentai 正常，logcat FATAL/ANR 0（一次模拟器 GMS 启动风暴 ANR 已排除环境）。未验项见 `docs/KNOWN-ISSUES.md`。
- **发布**：`v1.0.424` 12-21 23:13 CST 新仓 Latest、非草稿非预览，release id 491403260，tag/ref 与 target 均 `62b0c95e5b948a3936e8ce6b2e787e1176b72edb`，附件 13,845,124 字节 / sha256 `ebc60621216effb687e94f62ec7df94fabdbf8ffdc314028f0ec64a94427bc4f`（digest 与下载重算一致），正文 6,843 字符/40 行、三行齐、无行首 `>`/Markdown 链接，旧仓仍 1.0.236。
- **发布后活验证（PASS，`out/qa-1.0.424/REPORT-LIVE.md`）**：1.0.424 降级 1.0.397（数据/prefs 不变、firstInstallTime 保留）→真实 API 200（匿名配额 0，经仅附加本机 gh 凭据的只读 CONNECT 代理直连真实 API，资源走 7897；首条 `v1.0.424` 非草稿非预发布）→设备日期 2027-01-25 12:00（首次自动检查因复用测试证书过期被拒，属测试工具；重签后走手动「检查更新」进入更新页，启动弹窗未复验）→更新页 9 屏渲染扫描干净（`**`/反引号/`###`/`](`/行首 `>` 0 命中，粗体/行内代码/圆点列表/小节标题正常，正文行与 API 0 缺失，底部 `SHA256: ebc60621…7bc4f` 完整单节点折 3 行无截断、`BUILD_TIME: 1797865071`、`COMMIT: 62b0c95` 完整，滚动无卡顿）→真实下载 `downloaded 13845124 bytes`、update.apk sha256 一致→系统安装升级 1.0.424/10424、firstInstallTime `2026-12-10 18:34:58` 保留、lastUpdateTime `2027-01-25 12:05:02`、关于页 `1.0.424 (62b0c95)`；数据一致（DB v27/ok、0/11/21/23/51、progress 1649B `b294972e…`、搜索库 `c0a3a150…`），prefs 无 `log_enabled`/`save_crash_log` 键，升级后旧 1.0.397 日志不再增长、无 crash；再次检查更新真实 API 200（rem 4977）显示「已是最新版本」；全量 logcat 7,650 行 FATAL 0/ANR 0（AndroidRuntime 105 行=21 次 uiautomator），恢复后冷启 475 行 0、2456ms；数据/偏好/代理/日期/appops/CA 恢复，最终 1.0.424/10424、APK 哈希一致，外部 crash 目录 7 个基线文件。未验：启动更新弹窗（本轮走手动检查更新→更新页）；真实 API 用 gh 凭据非匿名。


### 12-20 傍晚 · 复审 P1 第一批：搜索历史清空计数 + 收藏同步去重/分页 + 错误态规范（1.0.397 已发布）

- **背景**：1.0.390 发布后按外部复审剩余 P1 先修不改变使用习惯的低风险缺陷；需所有者定的（日志/崩溃诊断默认值、统一收藏取消弹窗、首页改版、隐私模式等）未动。
- **修复**：
  - 码匠 `fix/search-history-clear-1220`（`7c70f02`）：搜索页原只读最近 60 条去重历史，确认框按最多 60、DAO 却清整表 → 搜索页与隐私页统一 `loadSearchHistory()` 全量读取去重历史，列表/展开计数/确认框/清空范围同源；清空 SQL、DAO、文案未改；新增 3 条测试（60 边界、75 条、关键词后清空范围、70 可见词/73 行重复）。巡检可合并（数万条历史全量加载成本未实测）。
  - 铁匠 `fix/favorite-sync-1220`（`f3bcb16`）：E 站先 `syncEh()` 再经注册表 `EhSourceFavorites` 重复镜像/计数；nhentai 每页 25 却以 50 判结束只拉第一页；其它源 3 页/E 站 10 页硬截断；未登录算失败且全失败误报无收藏 → 注册表跳过 EH；E 站按 `next` 游标并检测重复游标，nhentai 用 `num_pages`、禁漫用 `total`（20 条/页）、哔咔用 `SourcePage.hasMore`，去掉 50 条与 3/10 页硬截断，单源 200 页上限标不完整；`SourceOutcome`（COMPLETE/SKIPPED/INCOMPLETE），未登录不计失败，失败/上限保留已导入并计 `failedSources`，跨页按源内 key 去重；统一收藏优先显示部分失败。新增 `FavoriteSyncTest` 22 条。巡检可合并（真实账号分页/大收藏耗时未实测）。
  - 皮匠 `docs/error-states-1220`（`11e90cc`）：`docs/design/ERROR-STATES-1220.md`，确认 10 条缺陷（P1 5 / P2 5）——18 个列表/详情错误点写死只重试覆盖 `ErrorMapper` 分类动作、统一历史/收藏/下载错误区未传 handler 零按钮、限流无等待秒数、登录失效无去登录、源段不支持/失败仅文字、登录表单失败弱、WebDAV 丢 Worker 真实原因、下载失败文字不可点、ProgressScreen 无效参数死循环；给出五类错误主次动作表与 7 条规则；待所有者定：限流无 `Retry-After` 时默认等 30 秒倒计时。
- **集成**：`37fe681` → `df4d920` → `00d2f93`，count=397 → 1.0.397/10397；`check-i18n` PASS、spotless 通过；app 140 套/918 条、core:common 32/323、core:data 22/243 全过。
- **质检**：1.0.397 候选（`out/qa-1.0.397/REPORT.md`）**可发布**：1.0.390→1.0.397 保数据升级（firstInstallTime 保留、DB v27/ok、0/11/21/23/51、progress 1649B `b294972e…`）、关于页 `1.0.397 (00d2f93)`、冷启动 2125ms；搜索历史真实 DB 注入 62 条→85 去重：折叠 9 条/展开「85 条」/确认「共 85 条」/清空归零/提示「已清空搜索历史」，输入 `qa-alpha` 仍共 85 条并清空到 0，隐私页同样 85 与归零、0 条边界正常、84→85 无卡顿/ANR；收藏同步无登录空态提示「没有可同步的收藏（未登录或站内为空）」无“失败”、logcat 未登录跳过、`FavoriteSyncTest` 22/22 通过；hitomi/nhentai 详情与 Downloads 胶囊冒烟通过；冒烟 logcat 28,597 行 FATAL 0/ANR 0、收尾冷启 432 行 FATAL/ANR 0；检查更新候选期间 GitHub API 限流 BLOCKED。未验：真实账号多页收藏、E 登录态去重、E/哔咔/绅士/禁漫详情逐项重测；观察 OBS-397-01：Downloads 本地筛选词写入全局搜索历史（既有行为，后续评估 LOCAL 作用域）。
- **发布**：`v1.0.397` 12-20 18:47 CST 新仓 Latest、非草稿非预览，tag 与 remote main 均 `00d2f93`，附件 13,773,736 字节 / sha256 `10590eb8…d187`（digest 与下载重算一致），正文 3,599 字符/42 行三行齐、无行首 `>`/Markdown 链接，旧仓仍 1.0.236。
- **发布后活验证（PASS）**：1.0.397 → 降级 1.0.390 → 日期 2027-01-25 12:00 冷启真实弹出「有新版本！/ 1.0.397」；弹窗逐屏与更新页扫描：首段普通段落/标题/列表/粗体/行内代码正常，`**`/反引号/`###`/`](`/行首 `>` 均 0 命中，三行机器字段完整；下载 `downloaded 13773736 bytes`、系统安装升级 1.0.397/10397、firstInstallTime 2026-12-10 18:34:58 保留，关于页 `1.0.397 (00d2f93)`；数据一致（DB v27/ok、0/11/21/23、progress 1649B `b294972e…`；测试侧误触多出 1 条 hitomi 收藏已定位并随快照恢复，非安装写入）；检查更新显示「已是最新版本」；logcat 11,125 行 FATAL 0/ANR 0（AndroidRuntime 215 行均 uiautomator/monkey 启停），恢复后冷启 501 行 FATAL/ANR 0；环境/数据恢复、设备 APK 哈希与候选一致。

### 12-20 上午–下午 · 数据可靠性专项：四个 P0 + 带路径前缀 WebDAV 修复（1.0.390 已发布）

- **背景**：用户 12-20 10:29 贴入外部对 v1.0.378 的 1355 行只读复审，列四个 P0（进度空快照覆盖、WebDAV 历史误删/远端覆盖、日志开关失效与搜索词泄漏）及若干 P1/UI 建议；负责人读代码确认四个 P0 属实，先修 P0，其余 P1/UI 留下一批逐条核实、需所有者定的单列。
- **修复**：
  - 码匠 `fix/progress-store-empty-1220`（`2660b25`+`2c4582f`）：`ProgressStore.flush()` 未加载/无改动返回 `NO_CHANGES` 不写盘；返回 `NO_CHANGES/WRITTEN/FAILED` 并等待其它线程在途写盘；写失败保留 dirty、损坏文件先隔离 `.corrupt-<ts>`、隔离失败拒写、`bind` 独立代次；`ReaderScreen`/`ReadingProgressResetter` 处理 FAILED；`ProgressStoreTest` 20 条；巡检发现并发 flush 等待漏洞后退回修复并复核可合并。
  - 铁匠 `fix/data-safety-1220`（`93b6998`+`9196bde`+`0238550`+`f8936b9`）：HISTORY 仅显式删除 journal 生成 DEL（两阶段 intent/committed、独立持久化单调 `nextToken`、旧 commit/consume 无效、损坏 fail-closed；`EhDB` 四入口接入）；同步前先读 pending 再拍快照、应用墓碑前复核最新本地行并按 `TIME < :before` 原子删除、`remember` 不吞并发新行、过期墓碑不误补 SET；`WebDavClient.stat` 仅 404 返回 null，stat/GET 异常或远端日志损坏即中止不 PUT/不 `remember()`；`AppLog` 全路径受开关控制、`LogPolicy` 脱敏、`LogcatLogger`/崩溃文件受 `log_enabled`+`save_crash_log` 总闸、请求 URL 只留 scheme+host、评论只记 digest、移除用户名/标题等。巡检四轮抓出并修掉 6 项（删除与快照交错、record 沿用旧 committed、同步中重加被 DEL 删、token ABA、过期墓碑误推 SET 等）后收口可合并。
  - 质检 1.0.388 候选实测发现 DEF-388-01（带前缀 WebDAV 下 href 未按 base 归一 → 本机被当第二台设备、`/dav/dav/...` 404）；铁匠 `fix/webdav-basepath-1220`（`7ac9f22`，巡检复核可合并）把 `list()`/`stat()` 的绝对前缀/完整 URL/相对 href 统一归一为 client 相对路径并补 `/dav`、Nextcloud 多级编码 base 的多设备测试。
- **集成**：合并 `b36e422`（P0-01）→ `ec15a75`（P0-02/03/04）→ `895ef1a`（WebDAV 修复），count=390 → 1.0.390/10390；`check-i18n.ps1` PASS（四语各 1095 key、占位符 3285 项）、spotless 通过；app 139 套/893 条、core:common 32/323、core:data 22/243，0 失败。
- **质检**：1.0.388 候选（`out/qa-1.0.388/REPORT.md`）**暂不可发布**（仅 DEF-388-01；P0-01/02/03/04 实测 PASS：进度只在真实变化写盘/损坏隔离、清空历史 journal→远端 DEL→重加 SET 保留、WebDAV 500/401/大小不一致/GET 失败/损坏日志均不覆盖并恢复补推、日志关闭全静默/开启仅摘要）；1.0.390 复验（`out/qa-1.0.390/REPORT.md`）**可发布**（`/dav` 与 Nextcloud 编码 base 单设备=1、单层前缀无重复编码；另一设备 ops 成功 GET 200 并合并 SET/DEL；P0 回归与 hitomi/nhentai 详情、Downloads 胶囊、关于页冒烟通过；logcat FATAL/ANR/AndroidRuntime 0）。
- **发布**：`v1.0.390` 12-20 13:55 CST 新仓 Latest、非草稿非预览，tag→`895ef1a`，附件 13,757,348 字节 / sha256 `16bcda08…2882`（digest 与下载重算一致），正文 4,476 字符三行齐、无行首 `>`/Markdown 链接，旧仓仍 1.0.236。
- **发布后活验证（PASS）**：1.0.390 → 降级 1.0.388 → 日期 2027-01-25 12:00 冷启真实弹出「有新版本！/ 1.0.390」；弹窗与更新页对 4,476 字符正文渲染干净（首段普通段落、标题/列表/粗体/行内代码正常，字面 `**`/反引号/`###`/`](`/行首 `>` 均 0 命中，三行机器字段完整）；更新页下载 13,757,348 字节、日志 `downloaded 13757348 bytes`、系统安装升级 1.0.390/10390、firstInstallTime 保留，数据与测前一致（DB v27/ok、0/11/21/23/51、progress 1649B `b294972e…`）；关于页 `1.0.390 (895ef1a)`、手动检查更新「已是最新版本」；logcat 10,556 行 FATAL 0/ANR 0（AndroidRuntime 190 行均为 uiautomator dump 启停）；环境/数据恢复、APK 哈希未变。观察：弹窗下载在授权未知来源后不自动续装需再点（既有）；弹窗路径不写 `Updater downloaded` 日志（更新页路径才写）。
- **未验/遗留**：真实 Nextcloud/群晖、双真机、E-Hentai 实时段（出口 IP 限流）、哔咔登录墙；候选期间 GitHub API 限流（发布后活验证已通过真实更新与「已是最新」）；时钟回拨/设备时钟偏差、删除失败 intent 不自动清理、JSON 历史清空非 HISTORY 墓碑、`SyncConflictAction.keepLocal` 边界、WebDAV 无 ETag/多版本、远端真实半行损坏 fail-closed、日志切换窄窗口/启动早期丢弃等；复审 P1/P2/UI 条目未处理，留下一批。

### 12-20 凌晨 · 用户录屏四项修复：标签比例/菜单锚点/搜索胶囊/标签跨源搜索（1.0.378 已发布）

- **背景**：用户 12-19 23:40 发 28 秒录屏反馈“问题还是一大堆”：详情页标签比例/行距差、右上角 ⋮ 菜单从中间弹出、点标签进去的列表页搜索条字体被裁、换源高亮变了列表不变（E-Hentai 正常、其它五源全坏）。项目负责人逐帧核对 `C:\Users\feng\.dsh\bot\workspace\user-video-1219\`，定位四处根因并派工；质检候选复验暴露之前验收没盖到这些真实路径，验收清单已补。
- **根因**：① 五源详情标签/作者各进自己的单源 `*ListScreen`，压栈页上的 `SourceTabStrip` 在 `LocalSourcePager` 为空时只 `switchContentSource` 改全局设置/高亮，不换当前结果；E-Hentai 走 `SourceResearchScreen`（`QueryMapping` + `switchTo`）所以正常；② `SearchBarScreen` 折叠态用 M3 SearchBar 却强制 `height(48dp)`（M3 最小约 56dp）→ placeholder `title` 上沿被裁，仅压栈页触发（首页走自定义胶囊、hosted 早退）；③ 五源详情 `DetailMoreMenu` 挂在正文 `DetailInfoHeader.titleMenu`，顶栏 ⋮ 只设 `menuExpanded=true` → 菜单在标题/封面区弹出；④ `DetailTagChip` 用 `minimumInteractiveComponentSize()` 把 28dp 胶囊撑成 48dp 布局高 + FlowRow 6dp → 行距约 44dp、labelMedium 偏小；E-Hentai `GalleryTag.kt` 是紧凑 labelLarge + 内 12/4 + 外 4dp。
- **修复**：码匠 `fix/detail-tag-video-1219`：`a28e942`（搜索胶囊折叠态统一自定义胶囊 + 展开 `FocusRequester`；`DetailTopBarMoreMenu` 把 IconButton 与菜单同 Box，五详情改用并删 `titleMenu`；`DetailTags` 对齐 E 站紧凑样式与间距，Picacg 纯文本改可点胶囊；`DetailTagSearchQuery` + 五源标签/作者改走 `SourceResearchScreenDestination`；`hostedSourceTabStrip()` 五列表+收藏压栈无死源条）→ `e63c41e`（nhentai category/language 不再削裸词；折叠胶囊优先显示搜索词 `collapsedSearchLabel`；空标签兜底/trim；Favorites 改用 helper）。铁匠 `fix/tag-query-mapping-1219`：`f6306b0`（`SearchTermParser.NAMESPACES` 加 `category`；`QueryMapping` 目标 nhentai 保留 `tag/artist/parody/character/group/category/language` 并清洗引号/`$`、不加引号、其它命名空间降级提示、`language:` 不再判不支持；`origin != null` 才启用纯数字画廊编号语义；`researchSourceOfSiteKey` 未知/JM 返回 null、`SourceResearchViewModel.origin` 可空、`SourceSearchApi` 单源入口保留 EH 兜底；core 32/323、QueryMappingTest 矩阵）。
- **巡检**：`a28e942` 需修 3 项（nhentai category/language 被削裸词与铁匠映射冲突、JM 来源回落 EH 的编号误判、折叠胶囊不显示已生效搜索词）；铁匠 `f6306b0` 可合并；码匠 `e63c41e` 修正后两笔复核均可合并（JM 路径：`source=JM→researchSourceOfSiteKey=null→origin=null→loadAll`，纯数字标签按关键词搜五源不报 `GALLERY_ID`）。低风险（标签触控约 28dp 同 E 站、折叠胶囊右内边距、E 段 `category:` 近似、多词 artist/group live 未逐个验等）记录不阻断。
- **集成**：合并 main `cf8a8e4`（铁匠）→ `a0d9462`（码匠），count=378 → 1.0.378/10378；`check-i18n.ps1` PASS（四语各 1095 key）；spotless 通过；app 136 套 868 条、core:common 32/323、core:data 21/215，全过。
- **复验**：质检 1.0.378（`out/qa-1.0.378/REPORT.md`）**可发布**（无新增必须修；Hitomi/nhentai/绅士漫画/禁漫四源实测：标签比例紧凑不裁字、⋮ 菜单位于右上角按钮下方 x≈745–1037 y≈268–825、封面长按标题同位置、Downloads 胶囊完整/展开聚焦/搜索词 love 完整/进程被杀恢复、Hitomi `female:nakadashi` → 全部源并切 hitomi/nhentai/绅士漫画/哔咔/禁漫 均真正换源、nhentai `language:english` 保留无“不支持”、`category:doujinshi` 降级提示、绅士漫画 催眠、禁漫 青年漫 47 条无 GALLERY_ID、收藏/禁漫压栈无源标签条、首页源条正常；升级 1.0.370→1.0.378 保数据、冷启动 2683ms、logcat 35,963 行 FATAL 0/ANR 0/AndroidRuntime 0；最终 PROGRESS 21/HISTORY 23/GALLERIES 51 含冒烟新读、progress.json 1649B md5 `b294972e…`）。**未验**：E-Hentai 出口 IP 被限流封禁（ban ~13h）→ E 实时列表/切源段 BLOCKED；哔咔详情登录墙 BLOCKED；纯数字禁漫标签实机样本；History/NhentaiHistory 无导航入口；Downloads 多选 leadingIcon（无下载项）；大字体/窄屏/深色/TalkBack；统一历史为展开输入框 × 收起即清词（OBS-378-01）；Gboard 回车需两次（OBS-378-02）；禁漫详情首次加载约 90s（OBS-378-03）。
- **发布**：`v1.0.378` 12-20 01:38 CST 新仓 Latest（13,740,964 字节，sha256 `ebe43152…e1246`，`BUILD_TIME: 1797698316`，`COMMIT: a0d9462`；tag→`a0d9462`、digest/下载重算一致、旧仓仍 1.0.236）。**发布事故与修正**：本机仓库 local config `http.https://github.com.proxy=127.0.0.1:7890` 在 01:40 后握手失效，`git push` 连续失败；`gh` 走 7897 先建了 Release，tag 一度指向旧 main `1e3972b`；改用 URL 级 `-c http.https://github.com.proxy=http://127.0.0.1:7897` 推 main 到 `a0d9462`，再用 GitHub API 把 tag `v1.0.378` 移到 `a0d9462` 并回读 main/tag/release 一致（已修正；后续 git push 用该 `-c` 覆盖或更新本机代理配置）。发布脚本 `publish-release.ps1` 的 `releases/latest` 回读本次首次走通（exit 0）。
- **发布后活验证（PASS）**：1.0.370 → 真实 v1.0.378 更新弹窗 + 更新页渲染干净（首段普通段落无 `>`、`](`/`**`/`###` 原文泄漏 0、三行机器字段完整）；直连 release-assets 下载一次 Connection reset（环境），切 `10.0.2.2:7897` 重试成功，update.apk 13,740,964B/sha256 一致；安装升级 1.0.378/10378、firstInstallTime 保留，数据与测前一致（0/11/21/23/51、progress 1649B `b294972e…`）；关于页 `1.0.378 (a0d9462)`、检查更新「已是最新版本」；logcat 18,802 行 FATAL 0/ANR 0/AndroidRuntime 0；环境恢复。

### 12-19 深夜 · 四项共享待办清零 + 八语种补译 + 说明兼容修正（1.0.370 已发布）

- **背景**：用户 21:33 问“还有四项待办”后 21:36 明确“都完成掉，不是直接删掉”；共享待办恢复 4 项（0P 核对、#18 真实说明渲染 + 403 治理 + 其它语种补译 + Markdown 链接、圆角卡片遮页数、CBZ 失败文案已修 + x=0 暂停 + 搜索清空后两次返回）。三路推进：码匠 `fix/todo-cleanup-1219`（`1990370` 去掉 8 处外层 clip + `e9f4b20` HtmangaListRequestGate + `bca723e` SearchPage 单次 navigate/popUpTo + 清空清焦点收键盘 + `ebb769c` ReleaseNotesMarkdown 链接 + `c66f052` 引用块/链接主机与括号边界/Nhentai 进度条圆角）；铁匠 `fix/todo-cleanup-core-1219`（`d5d4ab5` PausedProgress 0 页暂停、JmSearchCode 前导零、SourceGalleryMerge 去重、SourceResearch 专辑失败重试 + 测试；`ffaf265` ja/ko/de/es/fr/nb-rNO/th/tr 各补 304 key；`01e77d9` 修 7 处明显误译 + 低风险用词 + `00001234` 断言）；质检 `out/qa-update18-1219/REPORT.md`（真实 v1.0.359 说明渲染与 1.0.348→1.0.359 全链路）。
- **巡检**：逐笔复核均「可合并」；`ffaf265` 译文 7 处必须修（`detail_title`/`detail_share_work` 把作品译成工作、`detail_copy_id` 译成身份证、`detail_uploader`、ja 下载筛选空态、tr 重下/手势说明）由 `01e77d9` 修后复核通过；`c66f052` 复核通过；低风险（外层 ripple 直角、链接 authority 仍为启发式、空引用行切成两块）记录不阻断；发现 hitomi/哔咔 reload 同类竞态（非本次引入，留后续）。
- **集成**：合并 main `cb0e67e`（客户端）→ `142ca2c`（底层/补译），count=370 → 1.0.370/10370；`check-i18n.ps1` PASS（四语各 1095 key，占位符 3285 项）；spotless 通过；app 134 套 861 条、core:common 32/318、core:data 21/215，0 失败。
- **复验**：质检 1.0.370（`out/qa-1.0.370/REPORT.md`）候选**可发布**（无新增必须修；身份/升级 1.0.359→1.0.370 保数据、冷启动 2604ms；卡片圆角逐源与合集 N 话无 0P、nhentai 25/45 进度条圆角；Htmanga 快切分类均以最后为准；四条 route 单次导航、清空后 BACK 一次；x=0 暂停 `已暂停 · 0/22` 与筛选一致；`0001363528`→JM1363528；hitomi 38 新标题无重复；日语抽检；更新检查；冒烟；logcat 26,919 行 FATAL 0/ANR 0/AndroidRuntime 0）。
- **发布后活验证 / DEF-PUB-01**：`v1.0.370` 12-19 22:59 CST 新仓 Latest（13,740,964 字节，sha256 `03b5fcf0…f7849`，`BUILD_TIME: 1797689940`，`COMMIT: 142ca2c`，digest/下载重算一致，旧仓仍 1.0.236）。1.0.359 客户端旧解析器无法渲染 1.0.370 说明初稿的 `>` 与 `[文字](URL)`（原样显示，P2）；已将线上说明改为旧版兼容纯文本（首段普通段落、上一版行裸 URL，三行机器字段/附件不变）；1.0.359 降级复验 PASS（两处弹窗/更新页无原始标记、首查即发现 1.0.370、下载/安装 1.0.370 成功、数据一致、logcat 9,578 行 FATAL/ANR/AndroidRuntime 0）；1.0.370 新解析器仅单测覆盖（更新页不展示当前版本说明，活验证顺延到下一版）。**决定：公开 Release 说明正文在旧客户端淘汰前只用旧解析器支持的语法（标题/列表/粗体/行内代码/纯文本 URL），不在正文写 `>` 引用块或 `[文字](URL)` 链接。**
- **发布脚本**：`publish-release.ps1` 回读 Latest 改用 `gh api releases/latest --jq .tag_name` 并校验退出码/空输出/tag 一致（`5263168`，巡检复核可合并；已合并 `f8eb302`，下次发版验证完整写路径）。
- **未验/后续**：哔咔列表/收藏卡片因登录墙未实测；`00000`/显式前缀实点；专辑失败注入；绅士漫画触底加载更多/刷新；其余 7 语种未实机；`>`/链接新解析器真机渲染；TalkBack/大字体/深色/横屏；OBS-PUB-01 降级后首次手动检查曾显示「已是最新」约 1.5 分钟后重试恢复（推断新仓请求瞬时失败回退旧仓，复验首查即发现 1.0.370，未定位根因）；1.0.247 前 8 语种旧缺口 4016 条仍回退英文、新译未经母语审校；P1–P3 硬编码/a11y、E-Hentai 详情统一（待所有者定两处）等仍旧。

### 12-19 晚–深夜 · 四语资源 P0 + 共享返回键读屏名称 + 三处硬编码修复（1.0.356 需修 → 1.0.359 已发布）

- **背景**：1.0.348 发布后 18:00 三线并行：铁匠 `chore/i18n-p0`（#31/#32 P0 资源）、码匠 `fix/a11y-p0-back`（共享返回键读屏名）、皮匠只读盘点（`docs/design/I18N-A11Y-AUDIT-1219.md`：UI 硬编码 615 处/59 文件、错误 87 处、资源缺 key zh-CN 17/TW 194/HK 335、a11y 24 组，分 P0–P3）。巡检复核 `28db46b`/`fe83b23`/`9e0bcdf` 均「可合并，无必须修」。
- **四语资源 P0**（铁匠 `chore/i18n-p0`）：`28db46b` 四语补齐到 1057 key（zh-CN 补 17 含 12 来源原文 `translatable=false`、修 `jm_comments`/`jm_comment_empty`；zh-TW 补 193；zh-HK 补 334 并统一 29 条术语、修 2 条简体；base 6 处 Favorite、`logs_hint` 改 `hentaiworld-*.log`/`crash-*.log`、删重复 `nhentai_favorites`）+ `tools/check-i18n.ps1`；`fe83b23` 修 TW 升降序 4 条、閥值→閾值、下载通知 `下載成功：%s` 样式、三语 `app_link_not_verified_message` 旧名→HentaiWorld、校验正则支持 `%2$.2f` 并做负例。巡检独立核 key/占位符/调用点（删掉的重复 `nhentai_favorites` 是无调用方死条目、moko 原先生效的就是保留值）与译文抽样。
- **共享返回键 CD**（码匠 `fix/a11y-p0-back`）：`9e0bcdf` `NavigationIcon.kt`（36 页共用）与 `DetailChrome.kt`（五源详情）的返回图标补 `contentDescription = R.string.search_back`；未改 resources/视觉/点击；E 站旧详情共享入口顺带受益。
- **1.0.356 候选**（`35ae189`，count=356）：集成过、构建候选（13,611,564 字节，sha256 `47ae431a…7199b`）交质检；质检 `out/qa-1.0.356/REPORT.md` **需修**：身份/升级/返回键 uiautomator 13 页 `返回`/`Back`、四语大部分抽验通过，但 3 项 P2 硬编码必须修——DEF-356-01 禁漫评论区固定繁体（`JmDetailScreen`/`JmCommentsScreen`，未用 `jm_comments`/`jm_comment_empty`）、DEF-356-02 英文收藏空态与同步按钮简体（`UnifiedFavoritesScreen`）、DEF-356-03 HK 哔咔登录墙简体（`PicacgListScreen`）。候选未发布。
- **硬编码修复**（码匠 `fix/i18n-hardcoded-356`）：`8ff67b3` 三处必须修改四语资源 + 15 key（复用 `jm_comments`/`jm_comment_empty`/`detail_go_sign_in`；JM 评论标题/数量/空态/查看全部/查看评论/评论页标题/载入/没有更多/只读说明/匿名/图片评论，收藏页空态/同步/同步中/同步图标 CD，哔咔登录墙标题/说明/按钮）；`9802bf3` 清洁同屏剩余：`UnifiedFavoritesScreen` 全部剩余消息/对话框/Snackbar + `PicacgListScreen` 5 种标题组合/搜索提示/周期名/收藏空态/无结果 + `PicacgShared.picacgPeriodLabel` 改 `@Composable`（+23 key）。巡检复核两笔「可合并，无必须修」。合并 main `58496ac`（count=359）；四语各 1095 key、`check-i18n.ps1` PASS（3285 占位符）；集成 spotless + app 132/843 + core 32/318 + 21/215 全过。
- **复验/发布**：质检 `out/qa-1.0.359/REPORT.md` **可发布**（DEF-356-01 简中 `评论/共 2 条/查看全部 2 条评论`、整页 `评论（2）/没有更多评论了/只读说明`，English 对应英文；DEF-356-02 English 空态/按钮/同步结果全英文无中文、TW/HK 全繁中；DEF-356-03 HK `嗶咔需要登入/…/去登入`、English `PicACG requires sign-in/…/Sign in`；升级 1.0.356→1.0.359 保数据、冷启动 2133ms、语言切换 6 次正常、logcat 14,982 行 FATAL/ANR/AndroidRuntime=0、最终 DB 与升级前一致）；`v1.0.359` 12-19 21:09 CST 新仓 Latest（13,621,224 字节，sha256 `ea283666…3c40`，`BUILD_TIME: 1797684406`，`COMMIT: 58496ac`；tag→`58496ac`、digest/下载重算一致；旧仓仍 1.0.236）；notes `out/release-notes-1.0.359.md`。
- **未验/后续**：TalkBack 实读返回键/引导；1.0.356 未验项沿用（`Syncing…` 瞬态、取消收藏确认框、禁漫评论空态/匿名/图片评论、HK 评论区、哔咔未登录时标题/搜索提示不可见）；English 下 `PicacgAccountScreen` 仍硬编码简体（质检观察，P1）；HK `分辨率/元數據/默認/下載延時/歸檔檔案` 与 TW 排序标签全角括号等译文风格待母语审校；旧名 `EhViewer` 残留（`download_service_label`、`settings_about_declaration_summary`、`settings_about_declaration` 上游声明等）；P1/P2/P3 硬编码与 a11y 其余项按 `I18N-A11Y-AUDIT-1219.md` 分批；E-Hentai 详情统一仍待所有者定两处；OBS-348-01 确认是按设计的 52dp 全高「上一话」边缘提示（1.0.342 已存在），非缺陷。

### 12-19 傍晚–晚 · #20 阅读器首次手势引导 + 发布链路收尾 + #31/#32 前置盘点（1.0.348 已发布）

- **背景**：1.0.342 发布后 18:00 三线并行：码匠做 #20 首次手势引导（规范 `docs/design/UX-REVIEW-1218.md` §4）；铁匠清共享待办 d3f0f938（手动更新白名单、CI 发布正文、旧发布脚本）；皮匠只读盘点 #31 简繁/硬编码与 #32 无障碍。
- **手势引导**（码匠 `feat/reader-gesture-guide`）：`534eb0d` 新增 `ReaderGestureGuide.kt`（363 行）+ `ReaderGestureGuideTest` 6 条 + `ReaderScreen` 接入 + `ReaderSettingsScreen`「手势说明」入口 + 7 key×4 语；`7fe62a0` 按巡检意见签名改用存储的 `readingMode` 原始偏好（DEFAULT 下条漫/翻页书交替不重弹）、读屏补左侧/中间/右侧位置词（3 key×4 语，`onClickLabel` 复用 `done_close`）+ 1 条测试。实装：首帧 Ready 后等一帧展示；50% 压暗、三区按 `ViewerNavigation`+`TappingInvertMode` 真实绑定采样（默认 RTL 左「下一页」右「上一页」；条漫整条「菜单」）；点任意处关并吞点击、返回键关引导、6 秒淡出；签名存 `reader_gesture_guide_signature`；旧「新用户点按区域」叠加层首进不再用（偏好保留写 false），`showNavigationOverlayOnStart` 在引导期间让位；设置预览全屏 Dialog 随时重看。
- **发布链路收尾**（铁匠 `chore/release-hygiene`）：`7617b53`：`Updater.requireManualUpdateUrl` + `download()` 按 `Settings.updateRepo` 走 `requirePublicApk`（与检查更新同一 `reposForSetting`）；`ManualUpdateWhitelistTest` 3 条；`releases.yml` 的 `prepare` 取 `git show -s --format=%ct` 的 `build_time` → `publish` 用 `releases/generate-notes` 保留自动说明并追加 `SHA256`（manifest 内 universal APK）/`BUILD_TIME`/`COMMIT`（7 位），草稿→`--draft=false --latest` 同一份正文；`publish-release.ps1` 重写为 `vX.Y.Z`/通用命名/`--target main --latest`/三行正文，支持 `-DryRun`、非 DryRun 工作树干净检查、旧仓仅 1.0.236、发布后回读 digest/大小/`isLatest`；`ReleaseWorkflowTest` 更新 mock 与断言。
- **巡检**：`534eb0d`「可合并，无必须修」+ 1 处合并前修（签名口径，已修、`7fe62a0` 快扫可合并）；`7617b53`「可合并，无必须修」；低风险：`publish-release.ps1` 非原子（先建已发布 Release 再传附件）、三行取本地 HEAD 未与远端 main 比对、默认保包按修改时间/不验版本、`normalizeRepo` 未小写归一、`showNavigationOverlayNewUser` 只写不读、签名含当前用不到设置、`ReaderGestureGuideOverlay` 描述尾部与 onClick 文案略重等，已记 KNOWN-ISSUES。
- **验收/发布**：合并 main `ca0738c`（手势引导）→ `b82d6b5`（发布链路），count=348 → 1.0.348 / 10348；集成 spotless + app 132/843 + core:common 32/318 + core:data 21/215 全过；质检 `out/qa-1.0.348/REPORT.md` **可发布**（无必须修；引导 B1–B8 逐项通过：DEFAULT 交替不重弹、点击关闭截图 sha256 与未开引导一致、返回键只关引导、换章不重弹、亮度采样约 5.8s 可见、设置预览可重开/English、uiautomator 位置词/role；升级 1.0.342→1.0.348 保数据；冷启动 2587ms；logcat 36,781 行 FATAL/ANR/AndroidRuntime=0；观察 OBS-348-01 禁漫条漫切第 2 话左侧残留灰带/「上一话」至滑动才恢复，未对照是否旧有）；`v1.0.348` 12-19 19:18 CST 新仓 Latest（13,596,224 字节，sha256 `e4587cee…0dc68`，`BUILD_TIME: 1797676489`，`COMMIT: b82d6b5`；tag→`b82d6b5`、digest/下载重算一致；旧仓仍 1.0.236）；notes `out/release-notes-1.0.348.md`。发布后合并 `docs/i18n-a11y-audit-1219`（`498b261`）。
- **#31/#32 前置盘点**（皮匠 `docs/design/I18N-A11Y-AUDIT-1219.md`，`bafa915`）：app UI 可见中文硬编码 615 处/59 文件 + 错误提示 87 处；资源缺 key zh-CN 17（含 5 个 UI key）/zh-TW 194/zh-HK 335，脚本错字与术语互串、en `Favourite/Favorite`；a11y 缺口 24 组/33 处（最重 `NavigationIcon.kt` 返回键 CD=null 被 36 页共用、`DetailChrome.kt`、DownloadsScreen、QuickMenu FAB 等）；分 P0 纯资源+共享返回键 / P1 共享骨架 / P2 源内旧区块+错误 / P3 WebDAV·更新·阅读器·导入导出。
- **未验/后续**：TalkBack 实际朗读与动作标签、200ms 淡入淡出观感、升级后首进当次瞬时截图、双击缩放/长按快捷条回归、其它阅读模式引导、360dp/2.0 大字体/横屏/极暗页、旧「每次进入显示」组合、繁中/日文预览、`publish-release.ps1 -DryRun` 现场复跑、GitHub Actions 真实运行与自定义源更新下载；OBS-348-01 待对照 1.0.342 并查；32 条清单剩余（E 站详情待用户两处取舍；#16b、#17/#23、#22、#29、#31、#32、圆角、主题 Phase 1/2 等）。

### 12-19 下午–傍晚 · 详情统一第一批 + 设置重组 A 包 + 下载状态修复（1.0.342 已发布）

- **背景**：32 条清单中的 #16a/#18/#19 详情统一（E-Hentai 留待下一批）、设置页重组 A 包（UX-REVIEW-1218 §8）与 1.0.314/316 两条下载观察（普通失败误报「CBZ 归档失败」、暂停后显示「未启动」/分母取单话页数）并行推进；三条独立分支，巡检多轮复核。
- **详情统一第一批**（码匠 `feat/detail-unify-1`，9 提交）：`dec000a` 公共组件 `DetailInfoHeader`/`DetailActionBar`/`DetailMenu`/`DetailTags`/`DetailLinks` + `DetailMenuModelTest` 4 条 + 21 个 i18n key×4 语；`61eb680` 绅士漫画、`055526a` hitomi、`0e99ff8` nhentai（含 4 条下载 UI 测试）、`d312179` 禁漫（3 条测试）、`c5936d4` 哔咔（`abbreviateDetailId` + 1 条测试）；`1ddec6e`/`54c885d`/`a1702e5` 收尾（繁中/香港旧 key、下载·收藏按钮省略、`DetailIdRow` `Role.Button` + 点击/长按标签、作者前缀冒号跟应用内语言 + 4 条测试）。范围：五源顶栏「作品详情」+ ⋮、信息头、下载/收藏/阅读 1:1:2 操作行、编号短按/长按复制、更多菜单（复制标题/编号/链接、分享、用标题跨源搜索）、标签/作者按真实能力可点；禁漫/哔咔无链接项；E-Hentai 详情未动（待所有者定「已下载」按钮与收藏夹名两处，推荐 1A+2A）。
- **设置页 A 包**（铁匠 `feat/settings-restructure-a`，3 提交）：`d1e9efe` 首页 5 组 12 条 + 内容来源/阅读器/搜索与浏览/同步与备份四页 + 19 个 i18n key×4 语；`62a79a7` 入口迁移（Advanced 去 WebDAV、加 CI 快照开关；DownloadScreen 去导出历史；AboutScreen 只留版本/自动检查/检查更新直达更新页；删首页一级检查更新）；`8cc7b85` 去重复「阅读模式」标题、独立阅读器页裁剪白边只留一份、zh-rTW/rHK 补 key、五源静态行真不可点。不改 Settings key/DB/同步逻辑。
- **下载状态修复**（铁匠 `fix/download-state-labels`，2 提交）：`115aa8f` 归档失败标志改内存 `archiveStepFailed` + `downloadArchiveFailed(state, flag)`（`SourceDownloadRunner`/`SpiderQueen` 归档失败显式上报）、暂停收尾按 runner/页面计数回填 `finished`、新增 `DownloadProgress.kt` + 4 条测试；`c829b96` 暂停分母用 `SourceDownloaders.pageTotalOf` + `pausedPageTotal` 对齐整本并 `updateGalleryPageCount` 持久化、`SpiderQueen.finishedPages` 仅 `downloadMode` 时读 `mFinishedPages`、补 3 条断言。
- **巡检**：详情四轮复核、设置主审 + `8cc7b85`、下载 `115aa8f` + `c829b96` 均「可合并，无必须修」；低风险项（`onClickLabel`/`onLongClickLabel` 同文案、静态来源行无点击测试、`JmAuth.load()` 主线程、5 组 12 条未抽数据单测等）已记。
- **验收/发布**：合并 main `bf9cb80`→`1a26a47`→`6823fe2`；集成 spotless、app 130/833、core:common 32/318、core:data 21/215 全过；质检 `out/qa-1.0.342/REPORT.md` **可发布**（无必须修；四源详情实测 + 哔咔 BLOCKED、设置 A 包抽查、下载失败/暂停实测、E 站标签跨源回归、升级 1.0.324→1.0.342 数据一致、冷启动 2135ms、logcat 34,381 行 FATAL/ANR/AndroidRuntime=0）；`v1.0.342` 12-19 16:30 CST 新仓 Latest（13,577,800 字节，sha256 `abe9b793…c918`，`BUILD_TIME: 1797666266`，`COMMIT: 6823fe2`；tag→`6823fe2`、digest/下载重算一致；旧仓仍 1.0.236）；notes `out/release-notes-1.0.342.md`。
- **未验/后续**：哔咔详情与哔咔多话本暂停（需登录）、详情页按钮自身禁用/进度圈/失败态与收藏态点验、分享面板、剪贴板读回、编号长按、绅士漫画标签、禁漫作者、nhentai 链接真机打开、360dp/大字体、阅读器设置即时联动、搜索与浏览开关生效、CBZ 归档真实失败路径；观察（失败文字点一次不重试、x=0 暂停显示「未启动」、断网下载重试久、长按标签菜单原文语法、英文下源名「绅士漫画」保留中文、nhentai 时间行并入收藏数）记入 KNOWN-ISSUES。32 条清单其余项（E-Hentai 详情统一、#16b 区块顺序与旧文案、#17/#23、#20、#22、#29、#31、#32、圆角微调、主题 Phase 1/2 等）留待后续。

### 12-17 深夜–12-18 凌晨 · UI 展示层 #18–#21（1.0.247 已发布）

- **背景**：用户 12-17 晚让皮匠再审 UI；皮匠 5 条（#18 更新说明原样 Markdown / #19 全源结果页 chip 缺禁漫等 / #20 下载空态 / #21 搜索栏占位 / #22 设置分组），#22 标「需所有者确认」本轮不做；领航把 `D:\dev\HentaiWorld` 与 main worktree 对调（旧分支保存 `D:\dev\HentaiWorld-legacy`）。
- **实现**：码匠分支 `feat/hentaiworld-ui-polish`（`6228e72` + 巡检意见修正 `b2c04eb`，15 文件 +669/−51）——`ReleaseNotesMarkdown.kt` 共用渲染 + 11 条单测；全源结果页 7 枚全名 chip（禁漫可筛）、副标题「六个源一起搜，按源分段」、通用不支持提示、`RetryButton` 三处 ≥48dp 加载禁用；下载空态三段文案 +「去首页」（常规与离线起点返回栈都修）+ base/zh-rCN/zh-rTW/zh-rHK；SourcePager/SearchPage 共用 `search_placeholder`（搜索/链接/ID）。巡检初审需修改（离线起点返回栈等）→ 修正 → 增量复审可合并。
- **验收与发布**：合并 main `1d5d00b`（commit 数 247）；质检 `qa-1.0.247` 升级数据/三项 UI 真机判据/回归 PASS、可发；12-18 01:03 CST 发 `v1.0.247` 只到新仓（回读 Latest/tag→1d5d00b/digest/下载重算一致，旧仓仍 1.0.236）；`qa-markdown-1.0.247` 实测 1.0.242→1.0.247 更新下载安装全链路 PASS；1.0.247 渲染器用临时自定义仓辅助实测 PASS（标题/粗体/列表/行内代码，测后恢复）；#18 真实 1.0.247 说明渲染与关于页弹窗需下一版/无法触发 → NOT TESTED 顺延；链接语法 `[文字](URL)` 未支持（原文）。
- **证据/文档**：`docs/design/UX-AUDIT.md` §6、`docs/ACCEPTANCE.md` 1.0.247 节、`out/qa-1.0.247/`、`out/qa-markdown-1.0.247/`、`out/release-notes-1.0.247.md`、`out/verify-1.0.247/`。
- **遗留/待定**：更新检查 403（GitHub 匿名 60/h/IP）治理待所有者确认（建议新仓优先、失败回退旧仓、403 文案）；#22 设置分组/合并更新入口待所有者确认；其它语种补译；合集卡片 0P；既有 reload 竞态、SearchPage 双弹低风险、hitomi/picacg 列表去重风险等已记在 ACCEPTANCE 1.0.242 节。

### 12-19 凌晨 · #28 统一历史重做 + #24 下载状态条 + #9 卡片信息规则（1.0.310 已发布）

- 铁匠 `feat/unified-history-redo`：`86abb9a`（#28 时间分组/顶栏搜索去抖/来源单选不改全局源/行内来源·时间·进度·继续阅读/清空范围确认与防回填/空态三态/行组件 `UnifiedHistoryRow`）+ `3b3b10b`（已读完改「重读」与 `readerEntryPage` 一致、清空并发锁与按钮层级、共享 chips `allLabel` 本地化、`rememberSaveable` 保留筛选/搜索词/展开态）。
- 码匠 `fix/ops-batch6-downloads-cards`：`f346745`（#24 下载状态筛选条+计数口径+三态空态；#9 `CardMeta`/`CardBadges` 卡片信息规则，E 站列表/网格与 nhentai 文案/进度等，29 文件）+ `f898524`（巡检 M1：E 站列表封面改按 `collectListThumbSizeAsState()` 高度定宽 `matchHeightConstraintsFirst=true`，恢复约 120×180dp，文字列不再被挤成 0 宽）。
- 巡检：`86abb9a` 可合并（低风险 8）；`f346745` 需修 1 个必须修（M1）→ `3b3b10b`/`f898524` 复核可接受；两支合并仅 4 份 strings 末尾 key 冲突（双方保留）。
- 验收/发布：main `0ef317b`；app 123 suites / 800 tests、core:common 32/316、spotless 通过；质检 1.0.310（`out/qa-1.0.310/REPORT.md`）**可发布**（#28/#24/#9 优先项与回归实测通过；4 条 P3/P4 观察非阻断记入 KNOWN-ISSUES）；`v1.0.310` 12-19 03:18 CST 新仓 Latest（13,496,672 字节，sha256 `f0b1af7f…6abaf1`，`BUILD_TIME: 1797619702`，`COMMIT: 0ef317b`；digest/下载重算一致；旧仓仍 1.0.236）；notes `out/release-notes-1.0.310.md`。
- 未验/后续：E 搜索·收藏·历史列表、E 网格角标、JM、搜索结果卡、nhentai 进度条、统一收藏行单位、大字体；#28 已读完重读/多话本章节/清空禁用等；#24 等待中·失败多数据/页内返回保留/顶栏收起跟随；#9 其余源进度与角标、圆角遮页数微调留后续。

### 12-19 下午 · 录屏反馈：E-Hentai 标签跨源搜索 + E-Hentai 翻页 P1 + 搜索栏遮挡（1.0.324 已发布）

- 背景：用户 13:09 录屏 53s（抽帧 `out/user-feedback-1219/`）：E-Hentai 点标签只显示 E-Hentai、切来源只变高亮、搜索栏贴顶裁字；新搜索页 E-Hentai「下一页加载失败」，其它源疑似只出首屏。质检复现报告 `out/qa-search-issues-1219/REPORT.md`：A 标签点击走旧单源 `GalleryListScreen`；B `SourceTabStrip` 在该页回退 `switchContentSource` 只改全局源；C E-Hentai `next` 数字 token 被当 URL 成 `http://4320968` 被明文策略拦（1.0.303 已有）；nhentai 自动翻页到 13 页正常、hitomi 8s 超时重试可加载。
- 修复：铁匠 `fix/search-next-tagmap`：`f28c9b1`（`ehNextPageUrl` 覆盖/追加 `next=`、保留筛选参数；`EhSearchHandler` 不再把 token 当 URL）+ `01c7dd1`（`QueryMapping` 清洗 E-Hentai 标签语法跨源映射：nhentai/绅士漫画/哔咔→关键词+提示；hitomi 保留支持的命名空间并清洗值，不支持则降级；`SearchTermParser` 新增 cosplayer/location/mixed/other；`SourceSearchApiTest` 21、`QueryMappingTest` 25）。码匠 `fix/eh-tag-unified-search`：`55c27e8`（E-Hentai 详情标签点击/长按「搜索该标签」→ `SourceResearchScreenDestination(source=EH, query=精确标签查询, displayQuery=干净标签, only=false)` 全部源结果页；`displayQuery` 仅用于标题/空态；`GalleryListScreen` 删多源 `SourceTabStrip`；非 pager `SearchBarScreen` 浮层补状态栏 inset 并置 M3 内部 inset 为 0；`TagSearchQueryTest` 4）与 `fix/update-tls-error`：`e001de7`（`CONNECTION_INTERRUPTED` 分类、证书不误判、代理优先、UPDATE 文案、UNKNOWN 去重行、四语）。
- 巡检：三笔均「可合并，无必须修」；低风险：无命名空间标签边界（可能前导冒号）、编辑结果返回后标题露原始语法、hitomi 多词标签只在单命名空间词时成立、`EhSearchHandler` 无直接单测、`mapToHitomi` 混合命名空间时提示文案不够精确。
- 验收/发布：merge main `9d715c2`→`f41f068`→`50965f7`；集成 spotless、app 126/815、core:common 32/318 全过（KSP 偶发一次 `ExceptionInInitializerError`，重跑通过）；质检 1.0.324 `out/qa-1.0.324/REPORT.md` **可发布**（录屏四核心问题实测通过：全部源 E 段 25→50→75、切 nhentai/绅士漫画/哔咔关键词重搜+提示、hitomi 命名空间直搜、单源 E-Hentai 带语言筛选翻页 25→50→75、GalleryListScreen 搜索框 `[42,74][1038,200]` 不裁字且无来源条；升级 1.0.316→1.0.324 保数据；冷启动 1962ms；logcat 13,434 行 FATAL/ANR=0）；`v1.0.324` 12-19 14:52 CST 新仓 Latest（13,537,056 字节，sha256 `6a27843c…57557`，`BUILD_TIME: 1797660556`，`COMMIT: 50965f7`；digest/下载重算一致；旧仓 1.0.236）；notes `out/release-notes-1.0.324.md`。
- 未验/后续：真实 TLS 握手中断提示路径、更新页「已是最新/发现新版本」、全部源 E 段 75 条后「继续加载」控件（质检快速滑过未见，代码有该按钮，待复看）、禁漫 chip、360dp/大字体、编辑返回后标题、长按菜单动作执行；其它五源标签点击的跨源统一并入 #19 详情统一批次。

### 12-19 凌晨 · #27 多选底部工具栏 + #26 下载卡片更多菜单 + 下载 P3（1.0.316 已发布）

- 码匠 `fix/ops-batch7-downloads-actions`：`786c262`（#27 多选底栏 开始/暂停/导出/移动/删除、顶栏 ×/已选 N 本/全选·取消全选、删除范围弹窗（删本地文件默认勾选、清进度默认不勾选、预计释放按实际目录）、等下载清理后再删目录、NonCancellable 删除；#26 列表/网格卡片 ⋮ 按状态列动作、重新下载确认、点已完成续读/未完成进详情；OBS-310-01 搜索词归一、OBS-310-02 状态筛选重算、OBS-310-03 回车/箭头同路提交）+ `35d3704`（巡检 4 条低风险：删除不可取消且失败不误报成功、删除前等清理、多选底部 inset 不双算、取消删本地文件时隐藏预计释放行）。
- 巡检：`786c262` 可合并（8 条低风险，4 条并入 `35d3704`）→ `35d3704` 复核「可接受，无需再修」。
- 验收/发布：1.0.314 候选（`f4aba1c`，app 124/806）质检 **需修** BUG-314-01（取消勾选删本地文件后删除，列表与计数不刷新；`invalidateKey = !invalidateKey` 同帧抵消，2/2 复现）→ 码匠 `bd6bcb5` 改单调递增 `refreshVersion` + 1 条单测 → 巡检复核可合并 → main `e6b05e6`（spotless 通过、app 125/807、core 32/316）→ 质检 1.0.316 定向复测 **可发布**（原路径连续 6 次删除均即时刷新、刷新链路回归、升级 1.0.314→1.0.316 保数据一致、冷启动 1536ms、logcat 24,280 行 FATAL/ANR=0）→ `v1.0.316` 12-19 05:10 CST 新仓 Latest（13,519,636 字节，sha256 `538f582b…b8a6`，`BUILD_TIME: 1797627161`，`COMMIT: e6b05e6`；digest/下载重算一致；旧仓仍 1.0.236）；notes `out/release-notes-1.0.316.md`；质检报告 `out/qa-1.0.314/REPORT.md`（需修）、`out/qa-1.0.316/REPORT.md`（可发布）。
- 未验/后续：网格模式 ⋮、下载中/等待中 ⋮、导出 CBZ 实际执行、删除弹窗取消、删除确认后立即返回/旋屏、搜索 Enter 提交、等待中状态数据、360dp/大字体、跨站同 gid；非阻断观察（重新下载失败显示「CBZ 归档失败」；暂停后卡片「未启动」而计数「已暂停」；搜索状态返回需两次）与残余低风险记入 KNOWN-ISSUES；32 条清单其余项见 KNOWN-ISSUES「功能未做」。

### 12-18 晚–12-19 凌晨 · 32 条清单批次（1.0.303 已发布）

- **背景**：用户 12-18 上午整理 32 条问题清单「你们全力改」、12:25「现在放代办，晚上干」。18:00 开工；皮匠 3 份规范：`docs/design/UX-REVIEW-1218.md`、`docs/design/THEME-SKIN-1218.md`、`docs/SIX-SOURCE-CONSISTENCY.md`。
- **已合并批次**：
  - 批次一 `fix/ops-batch1`（`f3cca1c`/`6baa046`/`678a881`）：重读起页、六源详情/历史/收藏/下载跳对源、下载单本暂停与多选按 site+gid、下载空态区分、快捷菜单顺序对调、空态清搜索恢复 FAB、`ReaderEntryResolver`。
  - 六项数据修复 `fix/data-progress-sync`（`d4d5424` 等）：重置进度只清已完成下载并四层统一清理；进度原子串行写盘；WebDAV 与本地续读同源（`SyncProgressMirror`）；收藏/详情缓存按 site+gid 隔离；LocalMirror 按变动 key 增量 + 150ms 合窗；更新成功才记时间、失败 30 分钟退避、新仓优先、403/429 限流文案。
  - 绅士漫画合集页数 `fix/htmanga-collection-pages` + 卡片显示（`48d5ac1`/`00714d2`）：合集本显示「N 话 · XP」、未知不显 0P。
  - 批次二 `fix/ops-batch2-searchui`（`e371732`/`27fa2de`/`54136c5`）：搜索状态机每源独立、分页失败只重试该页、返回保位、来源折叠；搜索页目标布局、最近搜索 5 秒撤销/清空确认/单删/回填编辑；五源卡片网格自适应列数。
  - 错误提示 `fix/error-mapping` + `fix/ops-batch3-errors`（`1296f82`/`4bc529e` … `8d0ab7a`）：`ErrorMapping` 12 类 + 四语 36 key + `ErrorNotice`/`LocalizedErrorNotice` 接入六源列表/详情/搜索/阅读器/Unified；保留各源本地化原因；白名单补漏。
  - 搜索历史作用域 `fix/search-history-scope`（`a49ad9c`/`291b864`）：`SearchDatabase` v2→v3 新表 `local_suggestions`、NETWORK/LOCAL 作用域 API、按源清空/计数/搜索、防回填清空标记、E 站收藏同步保存 token、取消重抛。
  - `fix/qa-267`（`c9bbe8c`/`cb3f1dc`）：快捷菜单历史/收藏接 Unified 跨源页、BUG-267-01 下载删空不刷新修复（签名驱动刷新）、时间毫秒→秒、nhentai 收藏封面、E 站缺 token 提示。
  - 顶栏收放 `fix/ops-batch4-home`（`c015a8c`/`d3e5870`）：六源下滑两级收起（搜索条 72→48dp、再收源标签/二级栏目）、上滑 16dp 两级同回、刷新/随机/跳页/末页/筛选变更强制展开、点当前栏目回顶；44dp 点击行。
  - #6 菜单 `fix/ops-batch5-menu`（`37354f4`/`33a2011`）：分组底色、组间 8dp、首次 2 秒/长按标签、按压 0.94、48dp 点击区、随机/末页禁用、大字体 rail 不重叠。
  - 主题 Phase 0 `feat/theme-phase0` + `feat/theme-phase0-ui`（`edfb9d2`/`c07e9fe`/`c4395b5`/`a7a2f36`）：`HwColors`/`resolveHwTheme`/`EhTheme(state)`/`LocalHwThemeState`/`themeSkin`；默认浅深色板补全 + 极简纸风浅/深色板；外观页主题模式/两张皮肤卡/纯黑仅深色可用/动态与分类项仅默认显示；阅读器画布 chrome 按画布、状态栏与导航栏由阅读器接管并按所有者栈恢复。
  - 1.0.299 验收返修：`fix/reader-chrome-bars`（`cf796dd`，阅读器 chrome 全部进入画布主题、图标纯函数 `readerSystemBarsAppearance`）；`fix/unified-history-covers`（`06d673e`，统一历史封面：nhentai/禁漫转完整 URL、hitomi/绅士漫画写 THUMB + 旧行懒回源、hitomi 带 Referer/UA）。
- **验收**：1.0.267 候选（`8c626c7`）质检「需修」→ 修 BUG-267-01/统一入口；1.0.299 候选（`5165f10`）质检「需修」（DEF-299-01 阅读器状态栏图标白叠浅灰顶栏、DEF-299-02 统一历史缺封面）→ 修复；1.0.303 候选（`73aa743`）定向复验 **可发布**（`out/qa-1.0.303/REPORT.md`）；1.0.299 报告 `out/qa-1.0.299/REPORT.md`、1.0.267 报告 `out/qa-1.0.267/REPORT.md`。
- **发布**：`v1.0.303` 12-19 01:42 CST 新仓 Latest，非草稿非预览，唯一附件 `HentaiWorld-1.0.303-10303.apk`（13,457,028 字节，sha256 `22f553e9c04a8bf001dc8c6e8857bc67b91396d0616089199853517f87863571`，digest/下载重算一致；`BUILD_TIME: 1797614059`、`COMMIT: 73aa743`）；旧仓仍 1.0.236；notes `out/release-notes-1.0.303.md`。升级 1.0.299→1.0.303 DB/progress 完全一致，logcat FATAL/ANR=0。
- **遗留**：见 `docs/KNOWN-ISSUES.md`、`docs/ACCEPTANCE.md` 1.0.303 节与 `docs/SIX-SOURCE-CONSISTENCY.md`。未做的大项：#16 六源详情统一、#17/#23 多话章节、#18 编号复制/更多菜单、#19 标签可点、#20 手势引导、#22 阅读器长按快捷条、#24/#26/#27 下载/更多/多选、#28/#29 历史/收藏重做、设置页重组、#31 简繁清理、#32 无障碍、主题 Phase 1/2、本地/全站搜索历史 UI 开关。

### 12-17 晚 · 仓库迁移过渡与旧群遗留

- **1.0.236 迁移过渡版已双仓发布（18:51 CST，两仓 Latest）**：用户 15:39 指示目录改名、新建 `NanMuFengtai/HentaiWorld` 并迁移发布/更新检查；`8499b8f` 实现双源检查（默认/新仓/旧仓值→两源并发，版本高者胜、同版本优先新仓，单仓失败回退，全失败才报错；自定义源只查自定义；下载白名单仅限两仓）。巡检无阻断；质检强制重跑 588/588 单测 + spotless 通过；`qa-20261206` 升级 1.0.232→1.0.236 数据完全一致（`progress.json` MD5 不变、`eh.db` 逻辑 dump 一致）、冷启动/详情冒烟正常、logcat 无 FATAL/ANR、设置→检查更新回退旧仓显示「已是最新版本」，结论可发。`v1.0.236` 已同步发新仓与旧仓，回读 Latest/digest/下载重算一致（sha256 `8175d915…f3436d`）。旧仓冻结在 1.0.236，后续只发新仓。证据 `out/qa-upgrade-1.0.236/`、`out/verify-1.0.236/`、`docs/ACCEPTANCE.md` 1.0.236 节、`docs/DECISIONS.md`。
- **旧群遗留（t_45758837，用户 16:44 要求并入今晚）**：① 绅士漫画部分本子「没有解析到图片」（实抓根因：图片文件名正则过窄 + 合集本 gallery 仅占位图、真图在逐话 `photos-item-aid-<章节>.html`）；② 12-17 00:54:45 闪退（根因：`HtmangaListViewModel` 分页追加未按 id 去重，offset 分页期间新投稿导致重复 gid=414077 撞 LazyVerticalGrid key）；③ 禁漫编号搜索三连（编号在全源走关键词搜索、单源禁漫未走编号直达、搜索页提交后未出栈且再进不回填状态）。铁匠分支 `feat/hentaiworld-htmanga-legacy`（c7e1e98 + 0c930f0），码匠分支 `feat/hentaiworld-jm-search`（2727ca8）；巡检审查两分支均可合并（无阻断/高/中，低风险与既有 `HtmangaListViewModel.reload` 竞态另记）。待合入、出下一版候选包并质检真机/模拟器复验后发布（初版只发新仓，正好实测「新仓版本更高」路径）。
- **旧群遗留修复已上线 1.0.242（19:41 CST，只发新仓 Latest；旧仓保持 1.0.236 冻结）**：两分支合入 main `c885581`；合并后全量 app 604 + core:common 310 单测 0 失败；质检 `qa-1.0.242`（emulator-5554 x86_64/Android 14）升级保数据 + 三项修复真网 + 回归全 PASS、结论可发；发布回读新仓 Latest/tag→c885581/digest 与代理下载重算一致，旧仓确认无 v1.0.242。质检 `qa-update-path-1.0.236` 实测：降级装 1.0.236 → 设置→检查更新看到新仓 1.0.242（新仓版本更高优先命中）→ 下载缓存包 sha256 `046e21fa…b2b5` 一致 → 系统安装器 → 1.0.242 启动，数据不变、无 FATAL/ANR。已知观察与遗留见 `docs/ACCEPTANCE.md` 1.0.242 节（合集卡片显 0P、合集串行慢、既有 reload 竞态、SearchPage 双弹低风险、hitomi/picacg 列表同类去重风险等）。

### 12-16 晚 · 分类页（用户 10:11 新需求；1.0.228 已发布；1.0.232 横滑修复已发布）

- 实现：右下悬浮菜单追加第 9 项「分类」（原 8 项不改）；独立分类页 `CategoryPageScreen`（顶栏返回+标题、6 源 tab 默认当前源可点选可横滑、分组标题+标签 FlowRow 自动换行、每源缓存/滚动位置保留、加载骨架/空态/未登录横幅/错误重试）。
- 数据（渔夫 `feat/category-page@dfbb0dc`，`CategoryCatalog.kt`）：E 站=语言 14 + 9 组标签各随机 20（EhTagDatabase，未就绪仅语言+note）；nhentai=语言 3 + 热门标签 60；禁漫=5 组 42 项（成人 A 漫走 c=，其余走搜索词）；哔咔未登录=静态 40 分类 + requiresLogin 横幅（登录后真实 `/categories`；`PicacgListArgs.category`）；绅士=4 组（实测有效 id，Pica 韓漫 19/20/21 404 不接）；hitomi 无目录→空态+note。无需新表/DB 迁移（`docs/CATEGORY-DATA.md`：`SCHEMA_VERSION` 保持 27）。排行/推荐本次未接（表见 `docs/CATEGORY-SOURCES.md` §3）。
- 小屏菜单布局修订：质检 debug 壳实测 720×1280 两列 5+4 顶行进顶栏被压住（「历史」「刷新」点不到）；改为 SourcePager 让出 topBar 高度 + FabLayout 按顶栏以下可用高度自适应多列：小屏 9 项 **3 列 × 3 行**（列距 48dp、顶部对齐），8 项仍 2 列 × 4 行；1080×2400 单列 9 项。规范 `docs/design/CATEGORY-PAGE.md` 同步修订。
- 单测：app 572 + core:common 303 + core:data 215 = **1090 条 0 失败**；spotless 绿（含仓库 token 新路径 3 条 + `@Volatile`、渔夫 `CategoryCatalogTest` 11 条）。
- 候选包：`out/HentaiWorld-1.0.228-10228.apk`（13,197,708 字节，sha256 `d93ef41c…4fdb`，签名 `a35077ad…a7de`）；arm64 `f431e4bf…0d02`。**质检 5554 结论「可发」**（小屏 3 列×3 行 9 项、分类页六源、点标签进结果+返回保位、原 8 项/随机/末页/跳页无 OOM、T1/S19/左缘均绿；`out/qa228/` + `out/qa-subtabs/20261216-195841/`）；书虫 5560 验 nhentai 标签/语言、E 站标签、禁漫分类→结果→详情→返回逐层与原位保留，全绿。
- **已发布（12-16 23:21 CST）**：用户 23:19 指示「你来发布」；码匠建 GitHub Release `v1.0.228` 并设 Latest（唯一附件通用包 `HentaiWorld-1.0.228-10228.apk`，digest 与本地/下载回读一致；正文含 `SHA256`/`BUILD_TIME`/`COMMIT` 自更新校验行；notes 存 `out/release-notes-1.0.228.md`）。发布命令：`gh release create v1.0.228 out\HentaiWorld-1.0.228-10228.apk --repo NanMuFengtai/ehviewer-pro-apk --title 'HentaiWorld 1.0.228 · 分类页（右下菜单第 9 项）' --notes-file out\release-notes-1.0.228.md --target main --latest`（代理 `127.0.0.1:7890`）。
- 已知边界：`SourceResearchScreen` 从详情返回结果页会再请求一次（既有 `LaunchedEffect(Unit)` 行为，分类页自身/列表不重请求）；E 站冷门或改名标签可能 0 命中，页面显示 `Nothing here yet`+重试（如实空态）；哔咔未登录静态 40 分类，登录后真实分类及 E 站标签库首次未下载分支未验。
- **12-16 23:39 用户反馈「标签页不能左右滑动切换」→ 1.0.232（`6552d66`）**：`1.0.228` 内容区单页不响应横滑（质检 5554 失败对照：标签上/空白处左右滑均不切源，md5 不变、无新请求）；改为 `HorizontalPager`（E-Hentai→nhentai→hitomi→绅士漫画→哔咔→禁漫），顶栏固定、选中 tab 同步并滚到可见，每源独立 LazyColumn + VM 保位/不重请求，不改 `Settings.contentSource`、不压返回栈。质检 5554 复测 B–F 全绿：标签起手左滑 `(838,566)→(130,566)`→nhentai，空白右滑回 E 且 md5/ bounds 一致；2 轮各 5 左+5 右逐源 md5 一致，顶栏 bounds 恒 `(126,96)-(244,178)`；禁漫/哔咔选中 tab 在 tab 条可见；E 站/nhentai 滚到中段切走再回 md5/bounds 完全一致且无新请求；竖滑只滚动不切源；点 tab、E/nhentai 标签→结果→详情→返回分类原位；滑到禁漫返回后首页仍是 E-Hentai 主页，再返回退出；hitomi 空态页双向可滑。文档 `docs/ACCEPTANCE.md` 1.0.232 节；证据 `out/qa228fail/`、`out/qa232/`；规范 `docs/design/CATEGORY-PAGE.md` 已修订（原「内容区不横滑」作废）。
- **1.0.232 已发布（12-17 09:11 CST）**：用户 09:07 指示「发布，以后做好就发」；码匠核对候选包 sha256/内嵌 `BUILD_TIME: 1797436022`/`COMMIT: 6552d66` 后执行 `gh release create v1.0.232 out\HentaiWorld-1.0.232-10232.apk --repo NanMuFengtai/ehviewer-pro-apk --title 'HentaiWorld 1.0.232 · 分类页横滑切源' --notes-file out\release-notes-1.0.232.md --target main --latest`；回读 Latest、非草稿非预览、唯一附件 13,197,704 字节、digest 与下载回读 sha256 `e8cf9ced…fa0e` 一致、说明正文三条机器可读行齐。**以后凡是质检可发即发布**（不逐次等确认，仍须哈希核对、回读校验、更新文档）。
- 1.0.219 线上补充：书虫 12-16 晚用同一包在 5560 复验弱网预加载——弱网预热停 20 页、首图 2.62s，正常网铺满 90 页、首图 1.75s（1.50×），无 OOM；结果计入 `docs/ACCEPTANCE.md` 1.0.219 记录。

### 12-16 凌晨 OOM 拦截与修复

- 质检补验 1.0.181：点 E 站「随机」「末页」后列表持续加载 page 2→3→…→30（约每 0.5–4s 一页），15–20 秒后 `OutOfMemoryError`（堆上限 192MB，target footprint 201326592），两次独立复现（PID 18979 末页 00:33:30、PID 20277 随机 00:40:16）。上一轮误判为「E 站慢」，更正。
- 根因：E-Hentai 分页 `prev` 是「更新的一页」游标。随机（`range=`）/跳页（`seek=`）/末页（`prev=1`）走的是 Refresh，E-Hentai 返回的 `prev` 仍非空；列表停在顶部时 Paging 会不断自动 Prepend（page=2 `prev=801` → page=3 `prev=3324` …），几十页数据+缩略图撑爆堆。
- 修复（`4c1147f`）：`PagingUtils.prevKeyAfterLoad(params, resultPrev)` —— Refresh/Append 结果一律不暴露 prev，只有真正的 Prepend 才保留 prev 链；向下 next 不变。`GalleryListViewModel` 接入；新增 `PagingPrevKeyTest` 3 条。
- 顺带确认的 1.0.181 补验：详情返回原位 ✅（同标题仍在屏内，顶栏收起→展开整体下移 410px）；左缘 x=3→700 右滑 3 次 + 左下 y=2300 右滑 1 次无抽屉 ✅；横滑 hitomi→nhentai→回 E-Hentai ✅。
- **1.0.186 质检正式包复验通过（结论「可发」，未发布）**：哈希/覆盖 181 保数据；随机、末页各等 40 秒 `SUBTAB-REQ` 均仅 1 条 `page=1 first=true` 后停止，随机落地 2020-04-01 条目、末页落地 2007-05-11 条目，末页后上滑正常，刷新 8→9 回最新；无 FATAL/OOM；详情返回原位、左缘无抽屉、横滑切源、两处检查更新「已是最新版本」全部绿；证据 `out/screenshots-fab186/`（含 `186-oom.log`）。
- **1.0.186b 同包补测全部通过（01:16）**：`out/screenshots-fab186b/`（含 `186b.log`）——同包重拍深浅色/小屏两列截图；八项逐一点击全绿；**跳页选 2026-12-10 提交后等 40 秒全程仅 1 条请求、内容落在 2026-12-10**；继续向下滑追加 `page=2 first=false`（next）正常分页，回顶 5 次无任何 prev 请求、内容不变；**行为取舍：回顶不会自动加载较新页，回最新需点「刷新」**（同轮刷新实测回最新）；T1、S19 63/85/63 绿；crash=0。冻结包 `7039f954…0cc1` 未换，未发布。
| 注 | `1.0.179`（1fe4c51f）作废：核查发现关于页/自动检查的 AppUpdater 按 ABI/-universal 匹配附件，认不出自家单通用包命名 `HentaiWorld-<ver>-<code>.apk`，`e5dcdd0` 已修 |
| 测试 | 全量单测 **540 条 0 失败**；`spotlessCheck` 绿 |

### 12-15 深夜（用户实机反馈后）

- **右下菜单改回 172 样式**（`df7bd5a`）：用户嫌 176 的大面板遮屏，要求像 172 那样点击后向上弹出独立粉色小图标。`QuickMenu.kt` 不再用面板，改用 core 原有 `FabLayout`：主按钮 + 逐个弹出的小粉色圆按钮，无底板、无压暗，保留 300ms 位移/旋转动效。8 项自上而下：历史 / 收藏 / 下载 / 设置 / 随机 / 刷新 / 跳页 / 末页（本页四项顺序不变）。`FabLayout`/`FabBuilder` 加了可选的 label，图标带中文 `contentDescription`。
- **小屏自适应**（`d9e8129`）：`FabLayout` 用 `BoxWithConstraints` 取可用高度，单列放不下时均衡分列。1080×2400 仍是单列 8 项；720×1280@420dpi（约 274×487dp）为 2 列 × 4 项，8 个全部在屏内、点得到。
- **质检 5554 复验**（debug 包 `out/HentaiWorld-fabmenu2-debug-x86_64.apk`）：
  - 正常屏单列 8 项，位置与 172 一致（历史 [933,1056] → 末页 [2085,2148]，主按钮 (964,2284)）；
  - 小屏两列左列 x 426–489、右列 x 573–636，历史/末页点得中；
  - 八项逐一点击：历史/收藏/下载/设置能进能返、焦点 `MainActivity`；随机换批、刷新 `SUBTAB-REQ` +1、跳页弹日期选择器、末页到 2007 年旧条目；
  - 左边缘拉不出抽屉、横滑切源正常、滚动后主按钮仍在右下；连点主按钮无残留/叠影/崩溃；
  - 截图：`out/screenshots-fab178/`（浅色/深色收起+展开、小屏两列收起+展开）。
- **自更新加固**（`df7bd5a`）：
  - 同版提示根因：正式版 tag `v1.0.176` 解析不了旧格式 `build-<epoch>`，构建时间退回发布时间 1797346307，比包内 COMMIT_TIME 1797343134 晚 53 分钟 → `isNewer` 误判「有新版本」；
  - 发布说明缺独立 `SHA256:` 行 → `parseSha256()` 返回 null → 旧 `verify()` 缺摘要直接放行，实际只比大小；另一条 `AppUpdater` 路径下载后零校验直接 `installPackage()`；
  - 修：缺摘要/格式错/大小缺失/不符一律拒装；安装前核包名、versionCode 必须大于已装版本、签名证书摘要等于已装应用；`UpdateScreen` 与 `AboutScreen.showNewVersion()` 两条路径都接入；`isNewer` 优先按 `vX.Y.Z` 比版本号；构建时间支持发布说明 `BUILD_TIME:` 行；`v1.0.176` 发布说明补 `SHA256:` 与 `BUILD_TIME: 1797343134`（附件未换）；新增 `UpdaterSecurityTest` 9 条；
  - 复核材料：`docs/SECURITY-REVIEW-20261215.md`，**未上传任何第三方**。
  - 撤回无证据断言：不再认定 `a.gray.BulimiaTGen.h` 的家族含义，等用户同意后提交厂商复核。

### 待办

1. 用户/砖家确认后发布 **1.0.186**（发布说明草稿 `out/release-notes-1.0.186.md`；质检 12-16 00:58 正式包验收结论「可发」，截图 `out/screenshots-fab186/`）。1.0.179 与 1.0.181 未发布、已作废。
2. 评审合并：书虫 `feat/pull-refresh-indicator`、`feat/net-preload`、渔夫 `feat/source-audit @ fc6365e` 等分支。
3. 报毒厂商复核（需用户同意上传）。


## 0. 现状基线（12-15 22:00 收口 · 1.0.176 取消左抽屉，入口并入右下角菜单）

| 项 | 值 |
|---|---|
| 线上版 | **1.0.176**（10176），GitHub Latest，`HentaiWorld-1.0.176-10176.apk` sha256 `d458be3f…64bdf`；arm64 `06a70c02…5f8f9` |
| 代码 | `main` = `ba21600`（已推） |
| 测试 | 1.0.175 构建时 app **531 条 0 失败**、`spotlessCheck` 绿；1.0.176 只删 `MainActivity` 抽屉模糊残留块（编译 + R8 通过） |

### 12-15 晚完成

- **取消左抽屉**（`0657384`）：`MainActivity` 抽屉内容清空、手势禁用；删除左下角 44dp Menu 按钮、左边缘 28dp 手势通道、各页 `DrawerHandle`、搜索栏汉堡入口。新增 `ui/main/QuickMenu.kt` 右下角功能菜单：56dp 品牌粉主按钮（Menu↔Close 150ms）+ 锚定卡片面板，两组「前往」历史/收藏/下载/设置、「本页」随机/刷新/跳页/末页；E 站列表原 `FabLayout` 撤掉，两组建的 `QuickMenuItem` 经 `LocalQuickPageActions` 注册。点外部透明关闭、无压暗层；规范见 `docs/design/DRAWER-FINAL.md` §6 v3。
- **全屏模糊修复**（`ba21600`）：删抽屉后 `MainActivity` 残留 `minOffset(-MaximumDrawerWidth)` 与空抽屉 `currentOffset=0` 算出的 `calculateFraction` 恒为 1，`BlurEffect(10dp)` 一直挂在 `MutableSideSheet` 上导致整个界面永久模糊。整段移除 `minOffset` / `radius` / `renderEffect`（含 8 个失效 import），`MutableSideSheet` 只传 `Modifier`。
- **质检 5554 复验 1.0.176（`out/HentaiWorld-1.0.176-10176.apk`）**：
  - 哈希一致；覆盖安装 10175→10176，`progress.json`/`eh.db` MD5 不变。
  - 模糊消失：重启首帧、开/关右下菜单后、与系统设置页对比均清晰（`out/blur176-*.png`、`out/menu176b.png`）。
  - T1–T7 全绿（T5 脚本滚三屏跳过，手工复验回顶/滚走/回顶）；T7 `SUBTAB-REQ` 44→44。
  - S20 四入口进+返回焦点 `MainActivity`；S21 左边缘 4 次右滑拉不出抽屉；S17 菜单命中 历史/下载/设置/全部收藏；S19 顶栏 63/85/63；切源/横滑/详情返回/合并页 S08–S10 绿。
  - 本页组逐项：跳页弹日期选择器；刷新 `SUBTAB-REQ` 143→144；随机换一批（page=7/8）；末页到 2007 年旧条目（page=11/12），均无崩溃。
  - 质检脚本适配已推 `chore/qa-smoke @ 4d1776c`。
- **报毒只读核查**：1.0.172 sha256 `df683d70…58ab`、签名证书 SHA-256 `a35077ad…a7de` 与 1.0.165 一致；权限清单无 `QUERY_ALL_PACKAGES`/`READ_PHONE_STATE`/`READ_SMS`；自更新 `Updater.verify()` 大小+sha256 双校验、未授权未知来源先跳授权页。同版覆盖仍报 `a.gray.BulimiaTGen.h`，判为腾讯对成人/未上架渠道包的灰色家族标签，非木马；技术侧已收敛，官方复核材料待用户点头后再提交，不外传。

### 12-15 晚未验 / 挂账

- **下拉刷新指示器**：`isRefreshing=false` 写死，请求能触发但转圈不转；修时不能直接绑加载状态（会吃掉竖滑）。
- **弱网预加载**：`feat/net-preload @ a4c17fd` 未合并；严格对照弱网首图中位 0.99×（3.07s vs 3.09s）、正常网 1.14×（2.47s vs 2.17s），判据内。
- **arm64 真机**：无设备，全部验收在 x86_64 模拟器 5554。
- **哔咔**：无账号。
- **报毒官方复核**：待用户同意。

### 下一步（1.0.177）

1. 合 `feat/net-preload @ a4c17fd`（弱网预热分档），合后全量测试。
2. 修下拉刷新指示器（用户 12-12 约束：不绑加载状态、nestedScroll 不被下拉盒吃掉）。
3. 历史/收藏封面灰块（cover URL 列迁移）排期；报毒复核材料成稿。


## 0. 现状基线（12-15 08:00 收口 · 1.0.172 二级标签原地切换）

| 项 | 值 |
|---|---|
| 线上版 | **1.0.172**（10172），GitHub Latest，`HentaiWorld-1.0.172-10172.apk` sha256 `df683d70…58ab` |
| 代码 | `main` = `377707a`（已推） |
| 测试 | app **531 条 0 失败**、`spotlessCheck` 绿 |

### 12-14 晚完成

- **二级标签原地切换已合并**（铁匠 `57c66b4`）。根因：`SourceSubTabStrip.kt:68` 原来是 `navigator.navigate(entry.direction)`，那六个是六个真实 destination。现在改为受控标签条 + `SaveableStateProvider` + 按栏目 key 隔离 ViewModel + 文字页签视觉，切栏目不再发导航。
- **返回键软层级**（`377707a`）：非主页栏目按返回先回主页栏目，再按才退出；主页直接按返回仍退出；详情页返回走导航栈。
- **质检用已发布 1.0.172 通用包重跑全套**（T1–T7 / S19 / 抽屉 / 换源 / 详情返回），未复用 1.0.171 结果：
  - T1 新标准：切「订阅」→ 1 次返回回主页且仍在应用 → 再 1 次退出（改造前 5 次）✅
  - T2–T7 全绿；S19 绿（63/85/63）；抽屉/换源返回焦点在 `MainActivity` ✅
  - 下拉刷新请求确实触发（+1 `SUBTAB-REQ`），指示器不转（`isRefreshing=false` 写死，待修）
  - 游客点 E 站「收藏」栏目：空态「什么都没有找到」，不报错 ✅
- **书虫弱网预加载分档**（`feat/net-preload @ a4c17fd`，未合并）：严格对照弱网首图中位 3.07s vs 旧 3.09s（0.99×）、正常网 2.47s vs 2.17s（1.14×）；弱网预热收在 20 页（`budget=20`）；阈值 `<150KB/s→20`、`150–400→45`、`≥400→90`。
- **磁盘**：`D:\dev` 133.8GB、13 个副本 build 26.9GB 仍在（用户清了别的目录，D 盘剩余 147GB）。清理计划保留未执行。

### 12-15 未验 / 挂账

- **arm64 真机**：无设备，全部验收在 x86_64 模拟器。
- **哔咔**：无账号。
- **下拉刷新指示器**：`isRefreshing=false` 写死；修的时候注意用户定过的约束——不能直接绑加载状态，否则某源卡住会把所有竖滑手势吃掉。
- **弱网预加载**：本版未合，属 1.0.173 范围。

### 12-15 18:00 后的活

1. 合 `feat/net-preload @ a4c17fd`（弱网预热分档）
2. 修下拉刷新指示器
3. 出 1.0.173

## 0. 现状基线（12-14 07:40 收尾 · 二级标签原地切换进行中）

| 项 | 值 |
|---|---|
| 线上版 | 仍是 **1.0.165**（`1df03a4e…bf3c`），本轮**没有发布新包** |
| 代码 | `main` = `562cfea`（未合二级标签分支） |
| 进行中 | `feat/inline-sections @ d79f7db`（铁匠），**未合、未验、不放行** |

### 用户 12-13 深夜提的问题

「源标签下面的二级标签（订阅/热门/排行/收藏）点进去直接跳另一个页面，很割裂。」

**根因**：`SourceSubTabStrip.kt:68` 是 `navigator.navigate(entry.direction)`——那六个不是标签，是六个真实 destination。质检量化过：改造前连点 3 个栏目，要按 **5 次返回**才离开 MainActivity。

### 契约（码匠定）

- 栏目身份用稳定 key（`eh-subscription` / `nh-popular`…），不再用 `Direction`
- `SourceSubTabStrip` 受控：`tabs + selectedKey + onSelect`，内部**不许碰 navigator**
- 每源一份栏目状态 + 每栏目独立 `LazyGridState`
- 内容层按 `current` 渲染；切回已看栏目不重新请求

### 铁匠首轮 `d79f7db` 评审结论：骨架对，5 处必须改

1. **E 站五个栏目会串数据**（硬伤）：四个栏目都落到 `GalleryListViewModel`，`viewModel()` 默认 key 是类名。铁匠回称已用栏目 key 隔离，**实际切回效果待验**。
2. 宿主下所有栏目的下拉刷新失效：`SearchBarScreen.kt:258` 在 host padding 非空时直接 return，不包 `PullToRefreshBox`。
3. E 站收藏未登录会报鉴权错：`recentFavCat` 登出不清，停在云端分类就往 `getFavorites` 发请求。
4. 禁漫收藏切回会重载：`JmFavoriteScreen.kt:55-61` 的 `items` 是 composable 私有 `remember`。
5. 质检要的 `SUBTAB-REQ` 日志标记没加，T7「切回不重载」无法判。

视觉待按皮匠规范改：下行栏目用文字页签 + 2dp 下划线（不用色块胶囊，否则和源标签条读成同一排）；切换只做 8dp→0 / 140ms 缓出，**不许 fade**（用户骂过重影）。

### 配套交付（都已进分支/文档）

- 渔夫 `chore/doc-source-subtabs @ 687c09c`：六源「栏目 → 数据入口」对照表（`docs/SOURCE-SUBTABS-DATA.md`）+ 四个接宿主的坑（VM 串数据、下拉刷新、状态存法、禁漫收藏）。
- 仓库：六源「收藏」语义表——E 站本地收藏 / nhentai·禁漫·哔咔站内收藏 / hitomi·绅士漫画无收藏栏目；统一收藏页是本地镜像，与四源栏目不是同一份数据。
- 皮匠 `docs/design/SUBTAB-SWITCH.md`：两排视觉区分、切换动效、加载态（150ms 后才出骨架、不做 shimmer）、三种空态。
- 质检 `docs/SUB-TAB-REGRESSION.md` + `tools/qa-subtabs.sh @ 910fb36`：七条判据 T1–T7，改造前基线 T1 红（5 次返回）。
- 书虫：弱网预加载基线 edge 57.8KB/s，正在按网速分档改 `PREVIEW_WARMUP_LIMIT = 90`。

## 0. 现状基线（12-13 晚间 · 1.0.165）

| 项 | 值 |
|---|---|
| 代码 | `main` = `7fa7a3b`（已推），合入 `feat/tap-latency`、`feat/search-isolation`、`feat/history-favorites` |
| 包 | `1.0.165`（10165），release 签名；arm64 sha256 `e979c90f…a7be`、x86_64 `560cf095…9797` |
| 测试 | app **587 条全过**、`spotlessCheck` 绿 |

### 12-13 晚完成

- **点按翻页延迟 328ms → 60ms**（`c7de062`）：根因不是 `detectTapGestures` 的长按判定，而是**图片层 zoomable 的双击判定**——`PagerItem` 的 Ready 分支根本没挂 `detectTapGestures`（死代码），点按走的是 `Modifier.zoomable(onDoubleClick = …)`，单击要等 300ms 双击窗口。改为 `ui/reader/ReaderTapGestures.kt` 的 `detectReaderTap`（`awaitEachGesture` + `PointerEventPass.Initial`，抬手且位移 < touchSlop 立即回调），挂在图片层；单页/双页都改。
  - 设备端实测（5556，注入 32–37ms）：**首次 page 变化 60–64ms**，改前 336–342ms；应用内 `READER-TAP: tap handled in 1–18ms`。
  - **双击缩放取舍**：左右翻页模式不再把双击给 zoomable（`doubleTapToZoom` 在该模式失效），条漫保留；捏合缩放全模式可用。理由：翻页最高频，300ms 延迟换双击缩放不划算。「抬手立刻翻」与「等 300ms 看第二击」互斥。
- **历史页与本地收藏**（`168f565`）：hitomi/绅士漫画从来没写过 `HISTORY`（历史页读的是 `HISTORY JOIN GALLERIES` + 三家 JSON），补写 `EhDB.syncPutHistory` 并用统一进度表兜老记录；hitomi 收藏原本是 `onUnsupported` 空壳，换成 `LocalFavoriteToggle` 真开关，收藏页支持只删本地。
- **跨源搜索单源隔离**（`d62029d`，渔夫验证）：现状**已是并发**，`SourceSearchApi.kt:86` 单源超时 `8_000L`、`ehParallelism = 3`、`retryDelayMs = 700L`。真机实测 hitomi 超时 8s 时其他源早已出结果，页面只多一行「hitomi 超时，其它源结果照常显示」；新增 4 条隔离单测。

### 进度结论（质检 1.0.158 / 1.0.163 / 1.0.165 复验）

| 源 | 组 | 结果 |
|---|---|---|
| hitomi | 滑动 + 立刻杀 | 4 有效，**不丢** |
| hitomi | 首帧后立即杀 | 5/5 **不丢** |
| 禁漫（WEBTOON） | 滚动 + 立刻杀 | 4 有效，**不丢** |
| nhentai | 滑动 / 首帧 | 5/5、5/5 **不丢** |
| 绅士漫画 | 滑动 + 立刻杀 | 5/5 **不丢** |
| E 站 | 滑动 + 立刻杀 | 3/3 **不丢**（出口 IP 已解封） |

**「点按后 200ms 杀」那组 5/5 丢是假红**：点按翻页本身有 ~340ms 延迟（当时还没修），200ms 时页面没翻。修完后端到端 60–64ms，该判据改为「以翻页动作为起点」。

### 12-13 晚未验

- 真机 arm64（模拟器只能验包本身）。
- 哔咔（无账号）。
- hitomi 单页模式的点按延迟（质检那本以双页打开，一次滑 2 屏判据不成立）。
- 三源 B 组（等 1.5s 对照）。
- 捏合缩放（adb 注入不了多点触控）。
- 历史/收藏的封面是灰块（`GALLERIES.thumbKey` 只装得下 E 站图片 key，装不下 URL；要补得加 cover URL 列，12-13 拍板**先不做**，等收藏互转那期一起上迁移）。

## 0. 现状基线（12-13 15:40 收口 · 进度统一）

| 项 | 值 |
|---|---|
| 代码 | `main` = `7d84b60`（已推），合入 `feat/progress-unify`（`5b7f752`）与 `feat/progress-read`（`81cc1f5`）|
| 包 | `v1.0.156`（versionCode 10156），release 签名，**未发布**；`app-arm64-v8a-release.apk` sha256 `8fa03602…8c23` |
| 测试 | app 全量单测绿（`ProgressStoreTest` 9 条）、`spotlessCheck` 绿 |
| 真机 | 5556（en-US）：hitomi / nhentai / 绅士漫画 / 禁漫 四源书写与强退恢复全部实测通过 |

### 砖家 12-13 拍板「优先修进度」的落地

**写入侧（`5b7f752`）**

- 契约：`progressId` 从 `Long?` 改 `String?`——哔咔 24 位十六进制、hitomi 数字串，旧类型装不下，导致 nhentai/禁漫/哔咔 三源压根没写进统一表（质检查出来的）。
- `Entry` 增加 `chapter`：禁漫/哔咔多话本才知道续读回哪一话。
- 落盘：500ms 防抖改成「立即异步写 + dirty 合并」（翻页 ~190ms 磁盘即新值），外加 `ON_STOP`/`onDispose` 同步 `flush()`。
- E 站 `autoSaveProgress` 默认改 true，六源统一每屏写。

**读取侧（`81cc1f5`，书虫）**

- 六个详情页统一走 `ui/tools/ProgressUi.kt`（`rememberProgressEntry` + `resumeLabel`），读不到退回旧机制（EhDB / 各源 history），老数据不丢。
- 文案统一：`续读 x/y` / `重读` / `开始阅读`；绅士漫画「永远开始阅读」同时修掉。
- 首帧埋点：`READER-FIRST-FRAME`（`from` / `to` / `ms`），供 100ms 判据取数。

**webtoon 当前页修复（`d957cdc`）**

- 根因：webtoon 的当前页用「整张图塞进视口」判定（`offset <= 视口底 - 图高`），条漫单页图（禁漫 720×3008，屏幕上一张约 4500px 高）永远不满足 → `startPage` 恒为 0，进度永远写第 1 页。
- 改法：按**屏幕中心落在哪一项**判定（`lastOrNull { it.offset <= center }`）。
- 实测：禁漫滚动后 `jm:1493891` page 0 → 1 → 2，强退重进「Resume 3/83」。

### 12-13 下午实测（5556，debug 包）

| 源 | 写入 | 强退恢复 |
|---|---|---|
| hitomi | A 组 5 次（185/185/213/236/435ms）+ B 组 5 次（98/400/218/317/382ms） | **10/10 不丢**（续读 2→3→4→5→6→7、7→8→9→10→11→12）|
| 绅士漫画 | 翻页 page 0→1 | 「Resume 2/144」 ✅ |
| nhentai | 写入 `nhentai:705359` page=1 | 详情「Resume 2/21」 ✅ |
| 禁漫 | 修复后 0→1→2 | 「Resume 3/83」 ✅ |
| E 站 | 未验（出口 IP 封禁） | 未验 |
| 哔咔 | 未验（无账号） | 未验 |

**旧实现对照**（质检在 1.0.148 上跑）：hitomi A 组 **4/4 丢一页**、B 组 3/3 保住；绅士漫画 A 组 2/2 丢一页。500ms 窗口是实打实的。

### 12-13 下午新发现（未修，挂账）

- **阅读历史是空的**：hitomi 读了十几页，抽屉「历史」页仍显示「还没有阅读记录」。
- **hitomi 收藏点了不生效**：收藏页仍是「还没有收藏」。
- 详情页文案在 en-US 设备上显示英文（`Resume 2/144`），中文资源齐全，是模拟器语言导致，非 bug。

## 0. 现状基线（12-13 08:00 收口）

| 项 | 值 |
|---|---|
| 代码 | `main` = `a3e1ff2`（已推），合入 `feat/search-filter-verify`、`chore/qa-smoke`、进度统一 |
| 发布 | GitHub 正式版 **`v1.0.147`**；`out/HentaiWorld-1.0.147-10147.apk`，sha256 `f011026c…45bf0600` |
| 测试 | app **522 条全过**、`spotlessCheck` 绿 |
| 顶栏 | 首页搜索胶囊顶边六源实测 **y=63**（= 状态栏底），1.0.144 是 y=0（被状态栏压住） |

### 12-13 凌晨完成（用户 03:07 截图报的问题 + 砖家定的方向）

- **搜索页（照 PicaComic）**：顶栏搜索条改成入口，点进独立搜索页；页内「目标 7 chip → 该源排序/语言 → E 站高级选项（分类/星级/页数/已删除）→ 历史搜索 → 提交」。单源走结果页 only 模式；禁漫直接进它自己的列表页，关键词+排序一次生效。
- **搜索筛选真进请求**（渔夫验证）：E 站 `f_cats=1021`、`f_srdd=4`、`f_spf/f_spt`、`f_sto=on`，语言是 `f_search` 里的 `language:` 前缀；单源 only 只发一条请求。
- **禁漫占位广告位过滤**：列表里 `image` 与 `author` 全空、名字是短串的条目（点进去是 JM0 / 0 页）在数据层丢掉，6 条单测锁住。
- **统一阅读进度** `ProgressStore`（`files/progress.json`）：六源都写一份；hitomi / 绅士漫画接上续读，绅士漫画改成翻页即存；E 站/nhentai/禁漫/哔咔 老机制保留。
- **首页搜索胶囊被状态栏压掉一半**（1.0.141 引入）：`windowInsetsPadding(statusBars)` 写在 `.height(56dp)` 之后被当成内部 padding，挪到外层后顶边从 0 → 63。

### 12-13 未验 / 挂着

- E 站出口 IP 仍在封禁（约 14 小时），E 站列表/收藏互转的真机验证延后；顶栏本身已验证正常。
- 哔咔未登录，列表能出但搜索结果质量未验。
- 三条旧分支（`feat/hitomi-source`、`feat/search-all-sources`）内容已由后续分支覆盖，不再合；`feat/picacg-favourite-real` 已在 main。
- 按砖家排序，下一件是**预加载分级**（弱网不抢带宽），之后出冷启动/首图/翻页三项基线。

## 0. 现状基线（12-12 21:30 夜间收口）

| 项 | 值 |
|---|---|
| 代码 | `main` = `f86d910`（已推），合入 `feat/search-paging`、`feat/data-regression`、`chore/qa-smoke`、`feat/reader-pager-check` |
| 发布 | GitHub 正式版 **`v1.0.131`**（arm64，自家签名，Latest）；`out/HentaiWorld-1.0.131-10131.apk`，sha256 `c49d7fde…1daf84` |
| 测试 | app **498 条全过**、`spotlessCheck` 绿；`core:data:allTests` 绿 |
| 回归 | `tools/qa-smoke.sh` 18 步：**17 绿 1 红**，红的是 S14（E 站出口 IP 被封 + 哔咔未登录，环境问题） |

### 12-12 夜完成

- **顶栏两块修复**：状态栏区+搜索条+标签条整块不透明（原来 `Color.scrim()` 深色 0.5 alpha 透底）；收起时顶栏高度真收缩（`layout{}` 按无限高测量再报收缩后高度），列表 `contentPadding` 跟量——空白带 hitomi 803px→2px、E 站 353px→2px。
- **抽屉入口改版**：左下角 44dp 圆按钮（抽屉打开时消失、滚动时 150ms 淡出+下移 8dp、停 400ms 回顶回来）；左边缘横滑保留。
- **信息架构**：每个源的二级页搬到源标签条下面一行（行高恒 40dp、chip 视觉 32dp）；抽屉删掉「更多」，只剩 全部收藏/历史/下载。
- **跨源搜索**：同源去重（`site:id` 保序）、单源 8s 超时隔离、逐段分页（`AUTO_PAGE_LIMIT=75` + 「继续加载」按钮）。
- **同步向导**：示例全换 https，明文地址报「安全策略禁明文」而不是「网络不通」。
- **下载导出**：24 页那本导出 cbz 25 条目（24 页图 + ComicInfo）与记录一致。

### 12-12 未验 / 挂着

- E 站出口 IP 被封约 23 小时（`127.0.0.1:7890`），E 站列表/详情/收藏互转的真机验证全部延后。
- 哔咔需要登录态，列表/详情/搜索均未验。
- hitomi 阅读器「自动翻页 + 亮度」等 5554 干净机复测（书虫在跑）。
- P2 新需求：cbz 导回下载库（只有导出，没有导回入口）。

## 0. 现状基线（12-11 21:10 夜间收口）

| 项 | 值 |
|---|---|
| 代码 | `main` 本地到 `8d72588`（待推 2 个提交：i18n 标题、配置 exportedAt） |
| 发布 | GitHub 正式版 **`v1.0.74`**（universal，自家签名，Latest）；`v1.0.70` 是上一版 |
| 测试 | app / core:common / core:data 全绿，`lintRelease` + `spotlessCheck` 通过；仪器测 `LocalFavoriteMirrorTest` 3 条在 shubook 上过 |
| 冒烟 | `tools/qa-smoke.sh` 10 步在 5560 全绿（步 10 带 `--apk` 才跑覆盖安装） |
| 磁盘 | 删了 17 个已合并 worktree，`D:` 47G 余量 |

### 12-11 夜完成（第三段）

- **全部收藏页**：长按一行 → 确认 → 先删站内（`SourceFavorites.remove`）、成功后清本地镜像；站内失败保持原样并说明原因。
- **从各站同步收藏**：`FavoriteSync` —— E 站走网络收藏夹分页（最多 10 页），另外三源走 `SourceFavorites.list`（各 3 页），单源失败只跳过该源。
- **合并下载页**：行内细进度条（只有未完成且有总页数时显示）、回到前台自动重读、右上角跳「下载管理」（按当前筛选的源决定进哪一页）。
- **i18n**：合并历史/下载页标题走资源；base 的「The World is Big and the panda sit alone」换成 `Nothing here yet`。
- **冒烟判据去语言依赖**：`drawer_is_open` 之前只认中文「关闭导航菜单」，英文机上假红；步 9 的入口正则也改成「全部收藏|All favourites」（原来会匹配到各源自己的收藏页，假绿）。
- **配置导出**：真机上导出成 `hentaiworld-config-<时间戳>.json`，键名 + type 标签往返；`exportedAt` 修正为真实时间戳。

## 0b. 原基线（12-11 19:45）

| 项 | 值 |
|---|---|
| 代码 | `main` = `fbb19db`（已推），合入 `feat/unified-data-read`、`feat/source-favorites`、`chore/qa-smoke`、`chore/hitomi-qa` |
| 测试 | app / core:common / core:data 全绿；`spotlessCheck` + `lintRelease` 通过（含合并进来的 15+17 条新单测） |
| 新 IA | 抽屉＝源胶囊（折叠）+ 收藏/历史/下载三条全局合并入口 + 左下角齿轮设置；各源列表不再有下载/历史行 |
| 数据合并 | `UnifiedHistory` / `UnifiedDownloads` / `localFavoritesAll` 三套只读聚合；收藏双写已在四个详情页接线 |
| 配置导出 | 高级设置 → 导出配置到下载目录 / 导入配置（JSON，键名+类型原样往返） |
| 磁盘 | 清掉 17 个已合并的旧 worktree，`D:` 从 606M 回到 47G；**还挂着 8 个正在用的，别删** |

### 12-11 夜完成（第二段）

- **抽屉统一（规范 IA-UNIFIED）**：源胶囊折叠式、宽度 min(84%, 320dp)、顶部渐变收到 8%/30%、三条全局入口、左下角齿轮（content-desc=设置）。
- **合并历史 / 合并下载 / 合并收藏**三页：chip 按源筛，行内源标记（E/N/H/漫/禁/哔 + 色），点条目按站点回原源详情。
- **收藏双写**：E 站设网络槽位时补写本地、禁漫/哔咔/nhentai 收档成功后镜像本地；本地失败只记日志。
- **配置导出/导入**：`core` 加 Preferences 原样导出，app 层 JSON（Set/ByteArray 带 type 标签，避免 Int/Long/Float/Double 混淆）。
- **测试设施**：`docs/QA-SMOKE.md` + `tools/qa-smoke.sh`（9 步，失败留证 + 真实退出码），基线 948 条全绿。

## 0b. 原基线（12-11 10:10 热修）


| 项 | 值 |
|---|---|
| 代码 | `main` = `a8362a5`，unit 全过（app / core:common / core:data），`spotlessCheck` 绿 |
| 安装包 | `out/HentaiWorld-1.0.47-10047.apk`（12 MB universal，自家 release 签名）；GitHub 正式版最新 `v1.0.47`（`--latest`） |
| 仪器测 | `NavigationBackTest` 2 条在 shubook(AVD) 跑通：设置页 / 检查更新页按返回必须还在应用里 |

### 12-11 上午热修（用户真机报的三个致命问题）

1. **设置页返回键失效、检查更新页返回直接退应用**——根因是点抽屉「设置」时把设置也写进 `lastNavIndex`，而它参与 NavHost 的 `start` 计算，整张图以「设置」为起点重建，返回栈只剩一层。改为只记内容页（`isContentNav` / `rememberedNavIndex`），设置不进记忆。
2. **抽屉顶格、顶部按钮按不到**——`ModalDrawerSheet` 的 `windowInsets` 只给了 `Start`，没给 `Top`，站点胶囊压在状态栏下面，那一段点击被状态栏吃掉。补 `Top`。
3. **关于页元素清理**——删除 作者 / 声明 / 许可证 / 源码 / 最新版本链接；登录页那段「内容来自互联网…」声明一并删除。
4. 顺带：应用链接校验弹窗弹一次就记下（原来取消会重复弹、且取消也跳系统设置）；日志与导出包品牌改 HentaiWorld；硬编码繁体统一简体。
6. **应用内更新报「没有权限安装」且不跳转**——根因是 12-10 为压报毒删了 `REQUEST_INSTALL_PACKAGES`：没声明它，系统连「安装未知应用」的开关都不给这个应用建出来，设置里找不到、点安装只弹一句拒绝。已补回权限并接上授权跳转（`Updater.canInstallPackages` / `openInstallPermission`），下载前先查、装前再查一次。代价：权限面多一条，报毒分可能回升，取舍是「自更新必须能用」。真机验证整条链路：跳授权页 → 打勾 → 下载 → 系统安装器 → App installed。
5. **「检查更新」永远显示已是最新**——`Updater.checkLatest` 走 GitHub 的 `/releases/latest`，该接口排除所有 pre-release，而 CI 每晚发的就是 `-preview`，于是永远看不见新包。改为拉 `/releases?per_page=30`，跳过草稿与无 APK 的条目，按构建时间取最新，APK 优先 universal；补 `UpdaterPickTest` 5 条。发版侧同时补了一个**正式版** `v1.0.45`（`gh release create --latest`），旧版 App 也能看见。

回归网：`NavStartIndexTest`（5 条，钉 `lastNavIndex` 准入规则）+ `NavigationBackTest`（2 条，仪器测真按返回）。两条都必须进每日 08:00 收工的必跑项。

## 0b. 原基线（12-11 08:00 收工）

| 项 | 值 |
|---|---|
| 代码 | `main` = `857fbaf`，测试全过（app / core:common / core:data），`spotlessCheck` + `lintRelease` 绿 |
| 安装包 | `out/HentaiWorld-1.0.41-10041.apk`（12 MB universal，自家 release 签名） |
| 品牌 | HentaiWorld / `com.nmft.hentaiworld.app`，图标按 logo 重做（自适应 + 单色） |
| 作息 | 09:00–18:00 静默；18:00 详细规划；07:00 收尾；08:00 出包 + 300 字日报 |

### 12-11 夜完成（按线）

**内容源**
- 哔咔「内测假数据」整体下线：账号页三个假数据开关、标题/站点标签/列表/详情里的「内测」「(beta)」全清；`Settings.picacgFake`、`PicacgRepository.fakeMode()`、`PicacgDownloadGlue.kt`、`PicacgFakeImages.kt` 一起删。判据是**解 dex 后 grep**：`内测`=0、`(beta)`=0，阳性对照「去登录」=1。
- `PicacgFake` 保留为测试夹具（iOS 冒烟路由还引用），生产零引用。

**界面 / UX（按皮匠 UX-AUDIT 17 条，落地前三条）**
1. 设置首页删掉旧「EH」入口（10→9）；「浏览站点」从登录态里放出来；E 站站内设置改从「账号 → E-Hentai → 站内设置与标签」进。
2. 切站点保留位置：每源记 `lastNavIndex`。**坑**：换源会让 NavHost 带新 `start` 重建，只在 onSwitch 里 navigate 会被重建冲掉，记忆值必须参与 `start` 计算。
3. 抽屉顶部原版熊猫大图删除，不滚动即可看全导航项。

**数据层**
- 新包名整库导入真机验通（旧包名导出 → HentaiWorld 导入，四表条数一致、schema v27、`foreign_key_check=0`），补 `foreignCheck` 入口。

### 没验成 / 待补

- **报毒等级**：模拟器没有腾讯引擎，只能真机或 VirusTotal（需要 API key）。已做静态治理，不保证清零。
- **账号页重做（UX #4-6）**：账号页 4 行无分组无直达按钮、E 站「想导 Cookie 得先点退出登录」、哔咔退出无确认——排下一轮。
- **PicacgFake 彻底挪进 commonTest**：等 iOS 冒烟代码处理（果匠停工中）。

### 真账号状态（12-10 白天实测，`tools/source-login-check.py` 可复跑）

| 站 | 结果 |
|---|---|
| 哔咔 picacg | ✅ 登录 OK（token 491），资料 OK 等级 3，列表 20 本/共 145904 本 |
| 禁漫 jm | ✅ 登录 OK，`nanmufengtai`，等级「蘊含的太陽」，收藏 32/4000，AVS 有 |
| E 站 | ✅ Cookie 有效，exhentai 里站可进，收藏 50 条/页、10 个分类 |
| 哔咔收藏 | ❌ `users/favorites` 五个写法全部 404（网关无此路由），待查真实路径 |

---

## 1. 12-10 夜的计划（已执行完，结果见 §0）

按顺序做，前一项不绿不做下一项。

1. **合分支压基线**：`dce78ba`（果匠，文档）、`ebb9f57`（书虫，存储占用）；跑全量测试对齐 919。
2. **换品牌**：applicationId / namespace → `com.nmft.hentaiworld.app`；显示名 HentaiWorld；图标切两版（猫头前景 + 粉底背景做自适应图标，带字那版留关于页）。
3. **出正式签名**：生成 release keystore，密码与文件备份两处（仓库外 + 交接文档写位置不写密码）。
4. **出第一个 HentaiWorld 正式包**：release 签名、可安装、版本号重置为 1.0.0 / 10000。
5. **三站真链路**：哔咔（登录→列表→详情→按话下载）、禁漫（登录→列表→详情→去乱序阅读→收藏 32 本）、E 站（网络收藏 → 收藏互转）。
6. **哔咔收藏 404**：换路径/换分流/查 PicaComic 最新实现，找出真实接口。
7. **皮匠 UI 方案**：下发原话与边界，收《设计规范》+《界面重构方案》，开始落账号页拆分。

## 2. 短线（本周 12-11 ~ 12-17）

| # | 事 | 判据 |
|---|---|---|
| S1 | 账号体系拆分：设置里「账号」独立一页，一行一个站（状态/切换/退出/失效重登）；换源、站点筛选、默认站点回页面 | 真机上能一处管全部账号，设置页不再混入页面功能 |
| S2 | 按皮匠稿子落地 UI 重构（分批：导航 → 设置 → 列表/详情 → 阅读器 → 下载） | 每批一个包，动效无白闪/波及残留 |
| S3 | 数据迁移：旧库导出 → HentaiWorld 整库导入 | 换包名后能搬收藏/历史/下载记录 |
| S4 | 计数口径设备验（全部 / 默认 / 各标签三桶之和 = 全部） | 上百本 + 多标签下三数一致 |
| S5 | 收藏互转设备实录（E 站 ↔ 本地，含 10 个夹） | 双设备各录一次 |
| S6 | 日志压实数据量复检 + 双机并发 S03/S04/S05/S09 | CI 上从 SKIP 转 PASS 或本地双机跑通 |
| S7 | 存储占用页验收（书虫 `ebb9f57`） | 真机总占用与 `du` 差 < 1% |
| S8 | 自动同步周期任务查询入口（质检缺 instrument 读取） | 能读到 periodic RUNNING/CANCELLED |
| S9 | WebDAV 真实服务端兼容（Nextcloud / 群晖 / 坚果云） | 三家里至少一家完整跑通 |
| S10 | CI 守住：lintRelease 常绿、e2e job 级连续 success 累计到 8~10 次后再改成阻断 | 连续 8 次 job success |
| S11 | 本地 `:app:assembleDebugAndroidTest` corrosion 失败修复 | 本地能编出 test APK |
| S12 | 旧品牌残留清扫：字符串、图标、about、仓库名、CI 产物名 | 全局搜不到旧包名/旧名 |
| S13 | 安装报毒治理：正式签名、权限收敛（去 `REQUEST_INSTALL_PACKAGES` / `WRITE_EXTERNAL_STORAGE`）、`allowBackup=false`、域名变形 | 用小米/腾讯引擎复测，从「高风险」降到「未知/低风险」 |
| S14 | 安全加固清单逐条落地（见 3.1） | 每项都有验证结论，写进 `docs/SECURITY.md` |

## 3. 长线（本月及以后）

1. ~~**iOS 全量对齐**~~：**12-10 起停工**，用户决定先只把安卓做好，iOS 以后再说。代码留在分支上，不动、不占机位、不出包。

### 3.1 安装报毒与安全加固（12-10 新增，用户点名）

现象：升级安装被拦，提示「【高风险】包含病毒：a.gray.BulimiaTGen.h」（腾讯引擎的「灰色软件」家族，主要打未上架渠道包 + 成人内容/规避审查类应用）。

**降低误判（按收益排序）**
1. ✅ 换正式 release 签名（debug 证书权重极高）。
2. ✅ 去掉 `REQUEST_INSTALL_PACKAGES`（应用内更新改成把 APK 交给系统安装器）。
3. ⏸ 保留 `WRITE_EXTERNAL_STORAGE`：它带 `maxSdkVersion="28"`，只在 Android 9 及以下用于存图，不属于杀软关注点；去掉会让老机型保存图片失败。**结论：不改**。
4. ✅ `allowBackup` 改 `false`（顺带防 adb backup 把账号 cookie 拉走）。
5. ⏳ 域名常量拆分/变形，减少静态字符串命中成人内容特征。
6. ✅ release `debuggable=false`，不打包测试代码。
7. ⏳ 提交腾讯哈勃自查拿具体行为标签；误报走官方申诉（成人内容大概率驳回）。
8. 预期：能压到「未知/低风险」，**不可能保证清零**——渠道包 + 内容底色改不掉。

**正式签名（12-10 落地）**
- keystore：`D:\dev\credentials\hentaiworld-release.jks`（RSA 4096 / 30 年 / PKCS12，alias `hentaiworld`）
- 密码：`D:\dev\credentials\hentaiworld-keystore.txt` 与仓库内 `.private-signing/signing.properties`（已 gitignore），两处分开备
- 指纹：`SHA256 A3:50:77:AD:51:BF:DE:91:84:DC:E2:A3:AF:57:22:F3:D2:54:D3:13:CF:CA:51:5A:9E:E7:A9:CF:96:75:A7:DE`
- 丢失即意味着以后所有版本都不能覆盖升级，备份必须长期保管

**安全加固清单**
- 签名：keystore 与密码分两处备份，不进 Git；构建从环境变量读。
- 依赖：定期跑依赖漏洞检查（OkHttp / Coil / Room / 序列化）。
- 网络：`network_security_config` 显式禁明文；确认没有 `usesCleartextTraffic=true`。
- 组件：现有 1 个 `exported=true`，核对是否必须，其余一律关。
- WebView：已开 JS 但没加 `addJavascriptInterface`（保持）；补 `allowFileAccess=false`。
- 日志脱敏：账号、密码、Cookie、token 一律不进 AppLog 与同步日志。
- 数据库：确认账号会话（cookie / token）落盘是否加密，不能明文躺 `eh.db`。
- 同步：WebDAV 上传的 ops 日志是否带标题等敏感内容，必要时脱敏。
2. **体验打磨**：全 App 动效丝滑（转场短、跟手、无白闪）、冷启动耗时、大列表滚动帧率、图片加载与预览替换。
3. **内容源扩展**：在五站基础上按需接入新站，一律先实地看站点分类结构再动手。
4. **发版体系**：正式签名 + 版本号 + 应用内检查更新（指向新仓库）+ 更新说明；是否上架/走自建分发由用户定。
5. **文档与交接**：每晚日报、每周交接记录，保证换人换天能接上。

## 4. 卡住 / 等用户

- WebDAV 真实服务端（地址 + 账号），没有就只能用本地 python 测试服务。
- iPad 真机（iOS 深水区验证）。
- 是否要上架分发（影响签名、包名、素材、隐私声明）。
- 哔咔收藏接口若确认已下线，是否接受用「本地收藏」替代网络收藏。

## 5. 已知未验（明细在 `docs/ACCEPTANCE.md`）

6 条「代码有、缺证据」：计数口径、收藏互转实录、日志压实数据量、双机并发、多选态两条。
1 条「受账号限制」：picacg 早期真实登录（今晚已补上，待更新）。


---

## 12-12 夜（1.0.79）· 用户点的三条 UX 重排

**用户原话**：抽屉里下拉换源不顺滑；搜索栏要合并、要人性化丝滑；账号不要挂在搜索栏里，搜索栏要极简但功能全面，参考 PicaComic。

**做了什么**（`main` = `650ac98`，包 `out/HentaiWorld-1.0.79-10079.apk`）
1. 源切换从抽屉折叠胶囊改成**内容页顶部常驻源标签条**（`ui/main/SourceTabStrip.kt`）：六源横排可左右滑、当前源底色+色点、140ms 底色渐变、无涟漪无交叉淡化；只写 `Settings.contentSource`，靠 NavHost 重建落页，不再多调一次 navigate。
2. 搜索条收极简：折叠态只剩汉堡+提示词；账号头像从 EH 列表、合并收藏页、nhentai 列表、禁漫列表全部摘掉，挪到**抽屉左下角**（齿轮旁，进「账号」页）。刷新/日期/域名这些页面功能保留；书签（快速搜索）挪到展开态（新增 `expandedTrailing` 插槽）。
3. 「换源重搜」升级成**全源搜索**：结果页默认五源并发各取一页、按源分段（段头写条数/搜索中/失败可重试），点源 chip 收窄单源。`SourceResearchViewModel` 改成每源一个 job，避免并发互相取消。

**验证**
- 冒烟 10 步在 **release 包**全过：`out/qa-smoke/20261212-004338`（S05 判据按新 IA 重写，`tools/qa-smoke.sh` 增加 `tap_source_tab` 左右交替滑）
- 真机（5560）手点：标签条切禁漫/回 E、横滑找源、抽屉头像进账号页、全源搜索「love」五段并列、哔咔未登录给登录提示
- 单测 473 条 0 失败；`spotlessCheck`、`lintRelease` 通过；`650ac98` CI success，Release workflow success

**还差 / 未做**
- 合并搜索无「全源结果统一排序」，只有分段；分页只有单源视图有（聚合视图每源一页）
- 标签条没有长按/双击手势（比如长按切默认源）
- 合并历史/收藏仍无搜索与批量清除（老条目）


---

## 12-12 白天（用户加急"现在就开工"）· 连页滑切 + 搜索合并 + 抽屉定版

**用户原话**：点标签不该是"新开一面"，要连在一起、滑过去；在 E 站往下滑标签还钉在原地（bug）；搜索栏右上角不要留按钮；搜索照 PicaComic，点搜索直接搜全部源，不用先挑站；抽屉切站后逻辑混乱。

**做了什么**（`main` = 见当日最后一次提交）
1. **六站连页滑切**（`ui/main/SourcePager.kt` + `SourcePagerScreen`）：HorizontalPager 把六个源的列表页装成一页，点标签 `animateScrollToPage` 滑过去、手指左右滑也换站；各页数据挂在该导航项的 ViewModel 上，页面回收不丢；只组合当前页（六个整页同时组合会 ANR）。MainActivity 图起点固定成这一页，切源不再重建 NavHost。
2. **搜索合并**：六个列表页的 onApplySearch 统一走 `openUnifiedSearch()`，输完直接进「全部源」结果页；五源并发各取一页、按源分段、点 chip 收窄单源；禁漫因为 `ResearchSource` 在 core（牵动 iOS 穷尽 when）没进枚举，改为 app 侧 `JmSearchState` 单独取一段，同样并入结果页。E 站设了分类/语言/高级过滤时仍在站内搜，不废高级搜索。
3. **搜索栏一个按钮不留**：折叠态只有汉堡 + 提示词；刷新/日期/域名/换源/书签全部移到展开态（`expandedTrailing`）或抽屉。展开态补了一个「去搜」箭头（部分输入法不回车交回）。
4. **抽屉定版**：固定为 全部收藏 / 历史 / 下载 / 更多 + 左下角账号与齿轮；各站二级页（订阅、热门、榜单、标签、站内收藏）收进「更多」清单，不随源变。
5. **顶栏跟随滚动**：六个源统一，离开列表顶部就收起（搜索条+标签条一整块滑出，带不透明底色），滚回顶部才露出。方向判据在快速甩动时会被回弹带偏，故意不用。

**验证**
- 冒烟 13 步（质检的脚本）：见当日最后一次运行结果；判据 S11 按"离开顶部收起、回顶部出现"对齐。
- 真机手点（5554）：点标签 E→禁漫→哔咔、左右滑 nhentai→hitomi、禁漫页搜 love 进全源结果页（E 25 条 + 后续分段）、抽屉「更多」按站分组、E 站下滑收起/回顶部露出。
- 单测 480 条 0 失败（含仓库 LocalMirror、渔夫 SourceSearchApi 的 7 条）。

**修掉的真 bug（别人报的）**
- `db.query(sql,args)` 在 KMP Room 驱动上必抛，合并历史页 E 站那段一直是空的（异常被源级 try/catch 吞了）。仓库定位，已合。
- 下拉刷新 `isRefreshing` 绑 `vm.loading` 时，某源卡在加载中会让 PullToRefreshBox 吞掉所有竖向手势（连上滑都不响应）。改成"用户真拉过才转"。

**还差 / 未做**
- 禁漫没进 `ResearchSource` 枚举（iOS 停工，不动 core 共享面）；它在聚合页是单独一段。
- 聚合结果每源只有第一页，翻页要进单源视图。
- 行左滑快捷条改成 400ms 长按（皮匠规范）；列表页本来就没左滑，暂未涉及。
- **P2（新需求，不是回归）**：把已导出的归档（cbz）**导回下载库**——读 zip → 写回 `DOWNLOAD_DIRNAME` + 页图 + `pages.json`，页数以 zip 里的页文件为准。现在只有「导出成归档」，全仓没有任何导回入口（`CbzArchive` 只用于导出暂存）。
