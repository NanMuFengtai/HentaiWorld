# 很太之家 Pro 验收总表

> 唯一口径。一行一条功能，标「已验 / 代码有未验 / 没做 / 受账号限制」。
> 「已验」必须写清：谁验的 · 哪台机 · 证据在哪。
> 机型代号：5554=质检独占、5556=渔夫、5558=仓库、5560=书虫、iOS=果匠 macOS runner。
> 最后更新: 2026-12-22 03:40（线上 **1.0.431** 已发到新仓 `NanMuFengtai/HentaiWorld` 为 Latest 并完成发布后真实更新活验证 PASS；旧仓冻结在 1.0.236；1.0.431 为自动屏蔽（标题包含/标签整条精确、发现列表限定、设置规则管理）与全屏蔽空页有界续取/继续入口/请求代次门；1.0.424 为日志/崩溃诊断默认关解耦、错误态动作 P1/P2、统一收藏取消安全默认与隐藏保护、限流秒数保留与倒计时、WebDAV 失败原因、发布脚本加固；1.0.397 为复审 P1 第一批：搜索历史清空计数对齐、收藏同步去重与按源分页、错误态可操作规范文档；1.0.390 为数据可靠性专项（四个 P0 + 带路径前缀 WebDAV）；1.0.378 为用户录屏四项修复）
> 出包门禁：`bash tools/qa-smoke.sh -s <serial> --keep-going`（13 步）。判据随新 IA 改：S05 点标签切源、S06 左右滑切源、S11 标签跟随滚动、S12 跨源搜索。
> CI：`650ac98` 的 CI **success**，Release workflow **success**；iOS compile check 同 SHA 有一次 success（另一次失败为 runner 抖动，iOS 12-10 起停工）。
> 发行：**`v1.0.431`**（12-22 03:25 CST，release id 491722936）只发到新仓 `NanMuFengtai/HentaiWorld` 为 Latest、非草稿非预览，唯一附件 `HentaiWorld-1.0.431-10431.apk`（13,901,464 字节，sha256 `7580fbdcdc56f739877db9854552107beb3b7d1bff0b06866fdaa98d250489ef`，GitHub digest / 下载回读重算与本地归档一致，正文 `SHA256:` / `BUILD_TIME: 1797876100` / `COMMIT: d83e448`，6,033 字符/37 行；tag `v1.0.431` → `d83e4488bbaab1a418985c5a8e0b91ba725e6007`）。
> 发行（上一版）：**`v1.0.424`**（12-21 23:13 CST）只发到新仓 `NanMuFengtai/HentaiWorld` 为 Latest、非草稿非预览，唯一附件 `HentaiWorld-1.0.424-10424.apk`（13,845,124 字节，sha256 `ebc60621216effb687e94f62ec7df94fabdbf8ffdc314028f0ec64a94427bc4f`，digest / 下载回读重算与本地一致，正文 `SHA256:` / `BUILD_TIME: 1797865071` / `COMMIT: 62b0c95`；tag `v1.0.424` → `62b0c95`；release id 491403260）。上一版 `v1.0.397`（12-20 18:47 CST，13,773,736 字节，sha256 `10590eb8…d187`，`BUILD_TIME: 1797761826` / `COMMIT: 00d2f93`）；再前 `v1.0.390`（12-20 13:55 CST，13,757,348 字节，sha256 `16bcda08…2882`，`BUILD_TIME: 1797744600` / `COMMIT: 895ef1a`）、`v1.0.378`（13,740,964 字节，sha256 `ebe43152…e1246`，`a0d9462`）、`v1.0.370`（`03b5fcf0…f7849`，`142ca2c`）、`v1.0.359`（`ea283666…3c40`，`58496ac`）、`v1.0.348`（`e4587cee…0dc68`，`b82d6b5`）、`v1.0.342`（`abe9b793…c918`，`6823fe2`）、`v1.0.324`（`6a27843c…57557`，`50965f7`）、`v1.0.316`（`538f582b…b8a6`，`e6b05e6`）、`v1.0.310`（`f0b1af7f…6abaf1`，`0ef317b`）、`v1.0.303`（`22f553e9…3571`，`73aa743`）、`v1.0.247`（`1d5d00b`）、`v1.0.242`、`v1.0.236`；旧仓 `NanMuFengtai/ehviewer-pro-apk` 冻结在 `v1.0.236`。未发布候选：1.0.314（由 1.0.316 取代）、1.0.356（需修后由 1.0.359 取代）、1.0.388（质检发现 DEF-388-01 后修复重建为 1.0.390）、1.0.422（核心验收后修 OBS-422-02 重建为 1.0.424）。

## 1.0.431 验收与发布记录（12-22 凌晨 · 自动屏蔽：标题/标签规则 + 有界续取与并发门）

> 背景与决定：所有者 12-21 确认自动屏蔽细节（先入待办）；12-22 00:10 回复「开工」后实施。设置首页独立入口（不与旧 `EhFilter` 合并）；每条规则含关键字，关键字区分大小写；「标题包含」「标签整条匹配」至少勾一项，都勾为任一命中即屏蔽；标题按字面包含（非正则），标签按整条精确匹配（支持 `命名空间:标签` 如 `female:ai` 限定命名空间；裸标签匹配任意命名空间下的同名标签）；只过滤六源发现类列表（首页、分类、搜索、统一结果页、各源列表），历史/收藏/下载不隐藏，nhentai 与哔咔的「我的收藏」`MODE_FAVORITES` 模式必须旁路；不显示「已隐藏 N」计数；旧 EhFilter 独立。标签规则只对列表带标签的源生效：E-Hentai、hitomi、哔咔；nhentai、绅士漫画、禁漫列表接口不带标签，只按标题规则且不额外逐条请求详情，界面如实说明。UI 字符上限 80（Kotlin `String.length`，UTF-16 code unit；皮匠建议由领航采纳）；规则仅存本机 DataStore `auto_block_rules`（JSON；trim、丢弃空白/双关、按精确 keyword 去重 OR flags、保序、损坏按空规则并只警告一次且不含原文），不参与 WebDAV/导出/同步。
> 实现提交：码匠 `d48b348`（合并为 `28ee943`）：设置入口/`AutoBlockScreen`/`AutoBlockValidation`、四语 25 key（24 个 `auto_block_*` + `action_cancel`）、`AutoBlockFeed`/`AutoBlockSourceExtractors` 五源原生列表实时过滤与每批最多 4 页续载。码匠 `43b7f4a`（合并为 `37425be`）：nhentai/哔咔收藏模式旁路；五源空态改可滚动 `LazyColumn` 使下拉触发 `refreshOrContinue`，Hitomi/Htmanga/Nhentai 顶栏刷新改续载/刷新；`ListRequestGate` 代次门（Hitomi/Picacg/Nhentai/JM）与 JM 请求参数快照；设置保存/删除失败捕获、内联 `auto_block_write_failed`（第 26 个 key）与删除防重复。铁匠 `a9be718`：`block/AutoBlockRule|Matcher|Store`、`Settings.auto_block_rules`、E `getGalleryList` 旧过滤后自动屏蔽（有标签规则且缺标签才批量 gdata）、`GalleryListViewModel` 规则失效、统一搜索各 handler 与 JM 标题过滤/`rawLoaded`；`EhRelatedLoader` 传 `applyAutoBlock=false`。铁匠 `44b7cfc`（并入 merge `92b3ea7`）：`AUTO_BLOCK_MAX_PAGES_PER_LOAD=4` 续取状态机；E 列表本地 URL 副本、有界续取、`AutoBlockContinuationPendingException`、append「更多」继续行与不重放续取、恢复旧 EhFilter 空页返回 `emptyResult` 无 next；统一搜索/禁漫 `fetchResearchWithContinuation`/`fetchJmWithContinuation`、实际页号/nextUrl 游标、pending 主区与继续行、待继续期间禁止自动滚动加载；`GalleryList.kt` 与 `ResearchState/SourceResearchScreen` 配套。皮匠 `424a792`（合并为 `d83e448`）：`docs/design/AUTO-BLOCK-1221.md`。
> 独立复核：巡检首轮判「需修后合并」，指出 6 项必须修——nhentai/哔咔 `MODE_FAVORITES` 被误过滤、五源空态与顶栏无法触发续载、统一搜索整页滤空后误报无结果且无法继续、E Paging 空页无界追页与旧 EhFilter 空页语义被改、JM 续载实时参数与 Hitomi/Picacg/Nhentai loading 中 reload 竞态、设置保存/删除写入异常未捕获——均已由 `44b7cfc`/`43b7f4a` 修复；二轮定向复核分别判「43b7f4a 可合并」「44b7cfc 可合并」。低风险记录：TOPLIST 当前页提示/末页禁用可能滞后（本地 `urlBuilder.copy` 后不再回写共享 `page`）、E `NoHitsFound`+append Error+itemCount=0 极小空提示边界、全部源顶栏刷新对 pending 空源无操作（段尾继续可用）、JM reload 出错可能保留旧 items（既有）、统一搜索「继续加载」沿用硬编码中文、统一搜索 nhentai 分页 429 为既有错误分支（OBS-431-02，见下）。
> 合并与集成：main 发布提交 `d83e448`（`d83e4488bbaab1a418985c5a8e0b91ba725e6007`，count 431 → 1.0.431/10431）；`check-i18n.ps1` PASS（四语各 1138 key、占位符 3414 项 0 不一致）；`spotlessCheck` 通过；app **160 套/1054 条**、core:common 33/337、core:data 23/250，0 失败/错误/跳过（`out/final-tests-1.0.431.log`、`out/build-release-1.0.431.log`）。
> 发布：加固后的 `tools/publish-release.ps1` 真实走通 校验→草稿校验（id 491722936）→tag→公开→最终回读，详见 `out/publish-1.0.431.log`；发布详情与独立回读见上「发行」及下表。正文 6,033 字符/37 行，无行首 `>`/Markdown 链接/占位符，旧仓仍 `v1.0.236`。
> 质检候选：**可发布**（`out/qa-1.0.431/REPORT.md`、`REPORT-2.md`）：1.0.424→1.0.431 覆盖升级，firstInstallTime 保留，数据逐行一致（DB v27/ok、0/11/21/23/51、progress 1649B `b294972e…`、search `c0a3a150…`），关于页 `1.0.431 (d83e448)`；默认日志关闭、无 crash。设置/CRUD/校验/四语（English、zh-rTW、zh-rHK）/深色+2.0 字体+2400×1080 横屏通过；保存/删空规则 prefs 键出现/消失、强杀冷启保留。hitomi 真实列表 `ol` 不隐藏 `OL`/`OL` 隐藏/删除恢复、仅标签 `Magic` 不按标题命中等；E 真实列表 `language:chinese` 隐藏 `[Chinese]`、a-z 标题规则隐藏含小写拉丁标题 H 类；统一历史/收藏中命中规则的种子收藏 `Maekabu` 仍显示。E 受控全空批（283 条标题规则）：首屏恰好 4 页请求后停、18 秒无第 5 个、只显示「更多」；点更多取第 5–8 页（第 8 页含 gid 4400688/平泽唯），再预取第 9–12 页 4 页全空回到「更多」（共 8 请求=两个 4 页批）；空态下拉从首页重来、4 页后停、15 秒无新请求。hitomi 空态首批日志 page 0–3（4 页）后停、下拉从 page 4 续 page 4–7（4 页），出现可见项后预取 page 8–9；nhentai 首批 `galleries page=1..4`、下拉 `page=5..8`，均无第 5 页；JM 原生搜索首批 4 条请求、下拉再 4 条，显示「没有内容」。统一搜索：全部源 `ai` 的 nhentai 先 4 页→「继续加载 nhentai（已 3 条）」，点击后 page 5–8 仍 pending、结果 3 条不重复；绅士漫画点击后取 3 页遇可见项停止、3→4 条并显示「已加载 1 条」；全部源 `的`（902 条规则）nhentai/hitomi/绅士漫画/禁漫均 4 页后 pending、各段显示「继续加载」无「没有结果」；切只看禁漫后继续 page 4→8（4 页、raw 320→640、visible 0）仍 pending。OBS-431-01（E 首页 11 次请求为多个 ≤4 页批次预取）与 OBS-431-03（统一搜索 7 次为多批）关闭；OBS-431-02（统一搜索 nhentai 分页 429 显示「下一页加载失败/重试本页」）静态比对失败分支与 `62b0c95` 相同，判既有 P3，未做动态 mock 对比。logcat 轮次内 2,590 行/最终 438 行 FATAL 0、ANR 0；日志、代理、CA、规则、基线数据与偏好均已恢复，设备最终 1.0.431 且 APK 哈希与候选一致。
> 发布后活验证（PASS，`out/qa-1.0.431/REPORT-LIVE.md`）：匿名 GitHub API 配额为 0（403），质检用本地只读 CONNECT 代理 `live_proxy.py` 仅对 `api.github.com` 附加本机 `gh` 凭据直连真实 API、响应原样透传，资源走 7897；真实 API 返回 `v1.0.431`（release id 491722936、非草稿/非预发布、target `d83e448`、published `2026-12-21T19:25:45Z`），body 6,033 字符/37 行，附件 13,901,464 字节、digest `sha256:7580…489ef`；应用真实请求 `03:32:33 200 OK rem=4977`。设备基线 `last_update_time` 为 2027-01-18（未来）导致启动自动检查被门禁跳过，本轮走「右下角 + → 设置 → 关于 → 检查更新 → 检查更新」手动路径进入更新页（**启动更新弹窗本轮未走，记为未验**）。更新页 8 屏逐屏扫描：`**`、反引号、`##`/`###`、`](`、行首 `>` 均 0 命中；粗体/灰底行内代码/圆点列表/小节标题正常；正文 24 个非空行中 23 行全文匹配，唯一不匹配的首行 `## HentaiWorld 1.0.431（10431）` 按 `ReleaseNotesMarkdown.visibleBlocks` 设计隐藏并由页面标题替代（18 字前缀缺失 0）；底部 `SHA256: 7580…489ef` 为完整单节点、`BUILD_TIME: 1797876100`、`COMMIT: d83e448` 完整。真实下载经 `github.com:443` → `release-assets.githubusercontent.com:443`，`cache/update/update.apk` 13,901,464 字节且 sha256 与候选一致；系统「要更新此应用吗？」→ 更新 →「已安装应用。」→ 1.0.431/10431，`lastUpdateTime=2026-12-22 03:35:33`，firstInstallTime 保留，关于页 `1.0.431 (d83e448)`；数据 `0/11/21/23/51`、DB v27/ok、progress/search 哈希与基线一致，prefs 782 无规则/日志/webdav 键，logs 2 文件未增长、无 `files/crash`。升级后重挂测试 CA 再走真实 API（200 rem=4974）显示「已是最新版本」「上次检查 03:36:54」「1.0.431 · d83e448」；设置出现「自动屏蔽 / 未设置规则」，空态与三段作用范围说明正常。全流程 logcat 3,383 行 FATAL 0/ANR 0（AndroidRuntime 50 行=10 次 uiautomator），最终冷启 377 行 FATAL 0/ANR 0、冷启 `+2s179ms`。测试工具插曲（非应用缺陷）：初始 Python 测试代理 TLS 1.3 传 194KB API 响应触发 Conscrypt `BAD_DECRYPT`，宿主 curl 校验完整，固定 TLS 1.2 并正常 close 后同一 1.0.424 应用读取渲染成功；另修复 shell 命名空间被旧测试占用导致 CA 复制为空、系统安装后新进程需重挂测试 CA；失败尝试消耗 gh 配额（4983→4974）。环境/数据/偏好/files 已恢复：清除 `cache/update`、测试日志/空 crash、/sdcard 与 /data/local/tmp 测试文件，停 live_proxy（18888 无监听），代理 `10.0.2.2:7890`、auto_time=1、Asia/Shanghai、appops default、夜间 no、旋转/字体默认；最终设备 1.0.431/10431、设备 APK sha256 与候选一致，logs 2 个基线文件、外部 crash 7 个、prefs rawlen 782 无规则/日志/webdav 键（收尾 force-stop，应用进程当前停止）。线上正文（6,033 字符/37 行）与本地 `out/release-notes-1.0.431.md` 一致；未验：启动更新弹窗、真实 API 使用附加 gh 凭据（非匿名）。

| 项 | 状态 | 实测/证据 |
|---|---|---|
| 安装/升级与版本 | ✅ | `install -r` 1.0.424→1.0.431 成功，firstInstallTime 保留；关于页 `1.0.431 (d83e448)`；数据与搜索库/进度哈希不变；设备 APK 哈希与候选一致（`qa-1.0.431/REPORT.md`） |
| 设置入口、管理页、校验、四语、持久化 | ✅ | 入口位置/摘要、空态+三段说明、`+`/删除读屏与 48dp、默认不勾、空白/未勾/80/81 字/trim 重复/`AI` vs `ai`/编辑自排除/原位替换、取消不存、删除确认、摘要 0↔N、无计数/Toast；English、zh-rTW、zh-rHK 无缺漏/简体泄漏；深色+2.0 字体+横屏；保存→强杀→冷启仍在，删完键消失（`REPORT.md`） |
| 匹配语义与标签可用性 | ✅ | hitomi `ol`/`OL` 大小写与删除恢复、仅标签不按标题、双勾任一命中；E `language:chinese` 标签规则、a-z 标题规则；nhentai/统一搜索仅标题（静态+QA）；`AutoBlockMatcherTest`/`AutoBlockFeedTest`；哔咔/绅士漫画真实列表未单独实测 |
| 范围隔离（历史/收藏/下载） | ✅（部分） | 统一历史/统一收藏中规则命中的种子收藏仍显示；nhentai/哔咔 `MODE_FAVORITES` 旁路由单测与静态/巡检覆盖，**无账号非空收藏页未真机验**；下载未单独造有下载项场景（QA 记为未验） |
| 旧 EhFilter 独立 | ✅（静态/单测） | `EhFilter`/`FilterScreen` 未改；`getGalleryList` 新旧过滤分层；旧过滤空页 `emptyResult` 语义恢复由 `AutoBlockContinuationStateTest` 等覆盖，未做 1.0.424 真机对照 |
| E 列表全屏蔽续取与恢复 | ✅ | 283 规则全空批：4 页请求后停 18s、显示「更多」；点击续第 5–8 页（含 gid 4400688）、第 9–12 页全空再停；空态下拉重置；默认规则恢复后正常（`REPORT-2.md`） |
| 五源原生列表空态续载 | ✅（hitomi/nhentai/JM） | hitomi 首批 page 0–3 → 下拉 page 4–7；nhentai page 1–4 → 下拉 page 5–8；JM 搜索首批 4 条 → 下拉再 4 条；均无第 5 页自动请求；恢复基线后 hitomi 正常加载。绅士漫画/哔咔原生、顶栏刷新按钮独立点击未验 |
| 统一搜索 pending 与继续 | ✅ | 全部源 `ai`/`的`、只看禁漫；nhentai 4 页→继续行→再 4 页仍 pending；绅士漫画点击遇可见项停止；禁漫 page 4→8（raw 320→640）；各段不误报没有结果/不折叠；结果条数不重复；OBS-431-03 关闭 |
| 列表并发/请求门/写入失败 | ✅（单测/静态） | `ListRequestGateTest`、`AutoBlockWriteTest`、`AutoBlockFeedTest`、`AutoBlockValidationTest`；真实延迟网络并发与 DataStore 抛错集成造态未验 |
| 回归/日志/恢复 | ✅ | 新功能与主要页面无崩溃；轮次 2,590 行/最终 438 行 FATAL 0/ANR 0；环境与数据恢复基线，设备 1.0.431、APK 哈希一致；真实账号类项目见 `KNOWN-ISSUES.md` |
| 发布与回读 | ✅ | Latest `v1.0.431`、release id 491722936、tag/target `d83e448`；附件 13,901,464B / digest 与下载重算一致；正文 6,033 字符/37 行与本地一致、三行完整；旧仓 `v1.0.236` |
| 发布后活验证 | ✅ | `out/qa-1.0.431/REPORT-LIVE.md` PASS：真实 API 发现 `v1.0.431`；手动检查更新→更新页 8 屏无原始 Markdown 标记、首行标题按设计隐藏、底部三行完整；真实下载 13,901,464B 哈希一致→系统安装升级 1.0.431/10431、保数据与 firstInstallTime、关于页 `1.0.431 (d83e448)`；再次检查更新「已是最新版本」；新自动屏蔽入口可开；logcat 3,383/冷启 377 行 FATAL 0/ANR 0；环境/数据恢复，设备 APK 哈希一致。未验：启动更新弹窗（走手动路径）、API 经 gh 凭据代理（匿名配额 0） |

## 1.0.424 验收与发布记录（12-21 晚 · 默认值解耦 + 错误态动作 + 收藏取消安全默认 + 限流倒计时 + WebDAV 失败原因）

> 背景与决定：1.0.397 后，所有者 12-21 确认：①日志与崩溃诊断默认都关并分清职责（`log_enabled` 管普通日志，`save_crash_log` 只管崩溃诊断，互不连坐，已存值不覆盖）；②统一收藏取消默认「仅移除本地」+ 本地隐藏标记（同步不拉回，重新收藏清标记），nhentai/禁漫/哔咔可选「同时取消站内账号收藏」，失败不动本地，纯本地源不显示第二项；③限流能解析等待时间就精确倒计时（`Retry-After`/`X-RateLimit-Reset`/E ban 文本），解析不到才 30 秒兜底并写清「约 30 秒后」，倒计时期间重试按钮禁用、不自动重试；④首页/全部源/隐私模式等改版暂不动。自动屏蔽仅入待办未开工，E 详情两处待所有者定。
> 修复：
> ① 日志/崩溃诊断默认关并解耦（铁匠 `2b6fd80`+`90ff28b`）：`log_enabled`/`save_crash_log` 未设置时默认 false、已存值不覆盖；Logcat/AppLog/内存/普通文件/SAF 普通镜像只随 `log_enabled`，内部 `files/crash/crash-*.log`、外部 crash、hprof 只随 `save_crash_log`，SAF 崩溃副本需两开；`CrashHandler` 始终调用系统默认处理器；启动清理 `files/logs`+`files/crash` 7 天外普通文件与开关解耦（不建目录/不递归/不抛）；`internalSizeKb` 统计两类目录；四语三 key 说明同步。
> ② 错误态动作 P1（码匠 `a528a4b`）与 P2（码匠 `d8401fe`+`bc0ab79`）：列表/详情/统一历史/收藏/下载/来源搜索按 `ErrorClassification` 给动作并配 handler；统一历史 reload、收藏仅本地 refresh、下载 refresh；`PageErrorActions` 按源登录路由（E→SignIn、NH→NhentaiAccount、JM→JmLogin、PICACG→PicacgAccount，hitomi/htmanga 无登录）；E 站登录失败弹窗保留「知道了」+「通过网页登录」；禁漫/哔咔登录失败分类人话主文案并保留匹配原文（哔咔 1029 校准提示保留），原文可折叠；下载卡失败「重试」/暂停「继续下载」≥48dp 复用 startDownload；ProgressScreen 无效参数仅返回、网络/超时/未知重试+返回、AUTH 登录+重试+返回、限流倒计时+返回；无新增 i18n key。
> ③ 统一收藏取消领域层与隐藏同步（铁匠 `79c9595`+`1e4052b`）+ 弹窗 UI（码匠 `1340462`+`ce22b5d`）：`FavoriteRemoval.removeLocalOnly/removeWithRemote`；`FavoriteHiddenStore` 独立 `files/favorites/hidden.tsv`（表头 `#HW-FAVORITE-HIDDEN\t1`，排序/原子写/损坏隔离按空集合，Mutex），仅 EH/NH/JM/PICACG 写标记，hitomi/htmanga 不写；`SyncLocalLog` 的采集/SET/DEL/remember 与 `EhDB.syncPutFavorite`/`syncFavoriteRows` 全链路排除隐藏槽位，显式收藏清标记；统一页六源矩阵（EH/hitomi/htmanga 仅「仅移除本地」；nhentai/禁漫/哔咔额外 error 色「同时取消X站内账号收藏」+后果说明；主按钮实心 48dp，`FocusRequester` 移入 Dialog `confirmButton` 自身组合内请求；操作中全部禁用/不可关闭/防重入；哔咔优先完整 gidText 再非空 token；失败本地与标记不动；`remoteCanceled` 提示“站内已取消但本地清理未完成”不冒充成功）。
> ④ 限流数据层（铁匠 `95585c8`）+ 倒计时 UI（码匠 `d6e45d1`+`0db9d7e`）+ 更新下载秒数（铁匠 `28a77d1`）：`RateLimit` 解析 Retry-After（整数秒/HTTP-date）、X-RateLimit-Reset、E ban 文本（天/时/分/秒、单复数/and/逗号、溢出保护）；`ErrorClassification.retryAfterSeconds` 沿 cause 链透传（带环保护）；hitomi/nhentai/htmanga/picacg/JM/EhFavorites/GitHub Updater/AppUpdater 接入响应头；`UiError(token)`+`RateLimitCountdown`（elapsedRealtime 截止、饱和乘加、>365 天长等待、约 30 秒兜底标注约、秒/分/时/天文案）；仅禁 RETRY/RETRY_LATER/RETRY_CURRENT_PAGE，保留返回/换源/登录/下一页/查看已下载，不自动重试；新错误唯一 token 使连续同秒数重新计时，请求开始清旧错误；覆盖六源列表/详情、E 列表与详情、来源搜索、Progress、Update、Jm 收藏/评论/登录、哔咔账号、nhentai 标签/分页、阅读器加载器与页错误；E 列表下拉/SearchBar/随机刷新跳页末页、E 详情刷新、E 阅读器面板、更新页下载并安装/顶部检查更新纳入门禁；修复 nhentai `retryLoadMore`；四语 6 key。`Updater.download` 403/429 现在解析响应头抛带秒数 `HttpRateLimitException`，1.0.424 实测精确倒计时。
> ⑤ WebDAV 失败原因（铁匠 `e933d36`）：`DavException.detail` 在大小不一致/损坏/上传回读不一致/PROPFIND 解析失败/重定向超限精确标注；`SyncFailure` 20 个稳定码+可选 HTTP 状态；`SyncWorker` outputData 与 `webdav_last_failure` 只存安全字段（不含 URL/账号/密码/路径/正文/堆栈），日志只记码/状态/异常类名；配置错误、401/403、404/405/409/423/507、协议/损坏/大小不一致、本地 IO/DB/解析改 `Result.failure` 不再重试，网络/5xx/429 保持 `retry`，未知保留旧策略，取消重抛；`WebDavSyncSection`/`AutoSyncNotifier`/`SyncWizardDialog` 共用 `SyncFailure.describe`，旧 outputData 回退原通用文案，成功后清持久化失败；新文案仍硬编码中文（#31 P3 遗留）。
> ⑥ 发布脚本加固（铁匠 `e202a9e`+`d08203a`）：校验文件名版本/版本码、Generated BuildConfig、HEAD/commit time、脏树非 DryRun 拒绝、`aapt2 dump badging` 实际 APK、待发 APK 与 universal 输出 SHA256；远端 main=HEAD、tag/Release 不存在；`gh api --paginate --slurp releases?per_page=100` 按 tag_name 发现草稿（弃用对草稿不可靠的 `/releases/tags`），>1 条拒绝；先 `--draft --latest=false --target <本地 HEAD SHA>`，记录 release id，再固定 tag ref（409/422 幂等）→回读草稿（draft/target/资产/tag ref）→`--draft=false --latest`→最终回读公开态/Latest/资产/正文三行；失败只清理本次确认创建的草稿（按 id DELETE 后 GET 404）与 tag，已公开/无法确认则保留现场；旧仓仅允许 1.0.236 守卫；DryRun 只读校验；真实链路本次首次走通。
> 合并与集成：`efca29a`（P1）→`d9a44de`（日志）→`0f34105`（收藏数据层）→`19ca176`（P2）→`c3fa41f`（限流数据层）→`260aa90`（收藏弹窗）→`37e24ba`（发布脚本）→`0e5437e`（WebDAV）→`d551745`（限流 UI）→`62b0c95`（更新下载秒数），`git rev-list --count 8aa9527..HEAD`=424 → 1.0.424/10424。巡检独立复核各分支并反馈必须修：收藏默认焦点外层只等一帧（`ce22b5d` 修复）、发布脚本 `/releases/tags` 漏草稿（`d08203a` 修复）、限流连续同秒数不重置/E 列表刷新绕过/更新下载按钮未门禁（`0db9d7e` 修复）、更新下载 403/429 头部口径复用（`28a77d1` 通过）。集成验证：`check-i18n` PASS（四语各 1112 key、占位符 3336 项 0 mismatch）、`spotlessCheck` 通过；app 152 套/1009 条、core:common 33/337、core:data 23/250，0 失败。
> 质检候选：1.0.422 核心（`out/qa-1.0.422/REPORT.md`）与补测（`REPORT-2.md`）均**可发布**；1.0.424 定向复验（`out/qa-1.0.424/REPORT.md`）**可发布**。证据摘要见下表，已知限制见 `docs/KNOWN-ISSUES.md`。
> 发布：`v1.0.424` 12-21 23:13 CST 新仓 Latest、非草稿非预览，release id 491403260；tag/ref 与 target 均 `62b0c95e5b948a3936e8ce6b2e787e1176b72edb`；唯一附件 `HentaiWorld-1.0.424-10424.apk` 13,845,124 字节，GitHub digest 与下载重算 `ebc60621…7bc4f` 一致；正文 6,843 字符/40 行，三行齐（`SHA256: ebc606…`/`BUILD_TIME: 1797865071`/`COMMIT: 62b0c95`），无行首 `>`/Markdown 链接；发布由加固脚本完成（校验→草稿→tag→回读→公开→最终回读），旧仓仍 `v1.0.236`。
> 发布后活验证（PASS，`out/qa-1.0.424/REPORT-LIVE.md`）：真实 GitHub API（匿名配额 0，使用仅附加本机 `gh` 凭据、响应原样透传的本地只读 CONNECT 代理直连真实 API；资源走 7897 隧道）返回 200、首条 `v1.0.424` 非草稿非预发布，body 6,843 字符、附件 13,845,124B。1.0.424 降级到 1.0.397/10397（数据/prefs 基线不变、firstInstallTime 保留），设备日期设 2027-01-25 12:00；首次自动检查因复用测试证书仅到 2026-12-31 被拒（测试工具问题，非应用缺陷；写入 `last_update_attempt`），重签 60 天并过自动间隔后改走「关于→检查更新」手动路径，真实 API 200 后进入更新页（**启动弹窗本轮未复验**）。更新页 9 屏逐屏 XML+截图：`**`/反引号/`###`/`](`/行首 `>` 均 0 命中，粗体/行内代码/圆点列表/小节标题正常，正文每行前缀与 API 正文 0 缺失，底部 `SHA256: ebc60621…7bc4f` 为完整单节点（屏幕折 3 行无截断）、`BUILD_TIME: 1797865071`、`COMMIT: 62b0c95` 完整，长文滚动无卡顿。下载真实经过 github.com→release-assets，日志 `I/Updater: downloaded 13845124 bytes`，`update.apk` sha256 与候选一致；系统「要更新此应用吗？」→更新→「已安装应用。」→1.0.424/10424，lastUpdateTime `2027-01-25 12:05:02`，firstInstallTime `2026-12-10 18:34:58` 保留，关于页 `1.0.424 (62b0c95)`。升级前后数据一致（DB v27/ok、0/11/21/23/51、progress 1649B `b294972e…`、搜索库 `c0a3a150…`）；prefs 无 `log_enabled`/`save_crash_log` 键，升级后 1.0.397 期间写入的 `files/logs/hentaiworld-20270125.log`(657B) 不再增长、无 crash 文件；再次检查更新真实 API 200（rem 4977，23:23:50）显示「已是最新版本」（上次检查 12:06:17）。全量 logcat 7,650 行 FATAL 0/ANR 0（AndroidRuntime 105 行=21 次 uiautomator），恢复后冷启 475 行 FATAL/ANR 0、冷启 2456ms；数据/文件/偏好恢复基线（`last_update_attempt` 回 1800239409），`cache/update`、测试日志/空 crash、CA/临时文件/本地代理已清，设备日期自动回到 2026-12-21 23:24 CST、Asia/Shanghai，代理 `10.0.2.2:7890`、appops `default`，最终 1.0.424/10424、设备 APK sha256 与候选一致，外部 crash 目录仍 7 个基线文件。未验：启动更新弹窗（本轮只走手动检查更新→更新页）；真实 API 为附加 gh 凭据（非匿名）。

| 项 | 状态 | 实测/证据 |
|---|---|---|
| 升级与基线（1.0.397→1.0.422→1.0.424） | ✅ | 1.0.397→1.0.422 覆盖安装成功，firstInstallTime `2026-12-10 18:34:58` 保留；数据逐行一致（DB v27/ok、0/11/21/23/51、progress 1649B `b294972e…`、搜索库哈希）；关于页 `1.0.422 (d551745)`；1.0.422→1.0.424 再升级后数据/prefs/logs 不变，关于页 `1.0.424 (62b0c95)`，冷启 1806ms。 |
| 日志/崩溃默认关与四组合 | ✅（SAF 未验） | 1.0.397 升级后 prefs 无 `log_enabled`/`save_crash_log` 键，两开关默认 OFF 且冷启无业务日志；四组合（OFF/OFF、OFF/ON、ON/OFF、ON/ON）实际切换日志/`files/crash`/外部 crash 表现符合职责，运行时切换即时生效、互不连坐；双关冷启清理预置 >7 天 files/logs 与 files/crash 普通文件、保留当天；占用统计 14KB 计入两类目录；外部 crash 保留最新 10 个（QA 造态误删 1 个旧基线 crash，OBS-422-03）。SAF 镜像/导出包 NOT TESTED。 |
| 统一收藏取消与隐藏标记 | ✅（真实账号等未验） | 六源矩阵：EH/hitomi/htmanga 仅「仅移除本地」；nhentai/禁漫/哔咔有 error 色站内取消选项+后果说明；主按钮实心；nhentai 仅移除本地成功并写 `files/favorites/hidden.tsv`（`#HW-FAVORITE-HIDDEN\t1` + `nhentai\t707477`），重启后仍隐藏；未登录站内取消提示「未登录该站账号，本机收藏未改动」且本地/标记不变。默认焦点 uiautomator 未确证（TAB 后回车可操作，OBS-422-04）；重新收藏清标记、站内取消成功、remoteCanceled、双设备 WebDAV 防拉回 NOT TESTED（单测覆盖）。 |
| 错误态动作 P1/P2 | ✅ 部分（见未验） | nhentai 列表 401「登录已过期」+「去登录」/「重试」，点去登录进 nhentai 账号页；hitomi 断网「重试」+「查看已下载」（有已完成下载）进入下载页；ProgressScreen 无效深链仅「返回」；E 429 错误页可见「换源搜索/返回」样式（未点）；E 站登录失败弹窗未触发（真实站点响应未形成失败页，OBS-422-05），JM/哔咔登录文案、下载卡重试/继续、统一历史/收藏/下载错误按钮、404/解析换源、Progress 401 三按钮未真机造态。 |
| 限流等待与倒计时 | ✅ 核心（未验见清单） | 更新页：429+Retry-After 8→「6 秒后可重试」递减、同秒数第二次重新计时、倒计时内点击无请求、无头→约 30 秒兜底、40,000,000 秒→长等待；更新下载 429 在 1.0.422 走 30 秒兜底，1.0.424 实测 Retry-After 6/12/20→截到 3/9/18 秒精确倒计时、下载并安装/重试无新请求、归零可重试（3→4），无头→约 27 秒兜底。E 列表 429 快捷菜单随机/刷新/跳页/末页禁用不 clickable、下拉/禁用按钮无请求（E 客户端不读头，走约 26 秒兜底）；hitomi 列表 API 429（域名发现成功后）→「8 秒后可重试」；nhentai 列表 429 无头→约 28 秒、头 10 秒→9 秒，重试/FAB/下拉无请求；禁漫列表 429→倒计时；nhentai 阅读器第 7 页 429→约 5 秒禁用重试+下一页/回列表可用；E 详情顶栏刷新 429→约 26 秒且再次点刷新无请求（菜单未视觉置灰，OBS-422-09）。来源搜索/全部源、JM 详情/阅读器/收藏/评论/登录、哔咔账号、E 阅读器面板、阅读器首屏、滚动加载门禁、同秒数列表 UI 文本、跨旋转 NOT TESTED。 |
| WebDAV 同步失败原因 | ✅ 核心（未验见清单） | mock：401→「认证失败（HTTP 401）…」；404→「找不到远端目录或文件（HTTP 404）…」；507→「服务器空间不足（HTTP 507）…」；500→ENQUEUED「上次同步失败：服务端出错（HTTP 500）：稍后再试；稍后自动重试…」；远端日志损坏/大小不一致精确原因；恢复 normal→「同步完成」并清除失败；测试连接/立即同步/向导入口保留。429 ENQUEUED 摘要/PUT500/超时/上传校验/本地配置错误/旧 WorkInfo 回退/自动同步通知/outputData 隐私实机取证 NOT TESTED。 |
| 真实加载冒烟与 logcat | ✅ | hitomi 首页/详情 4421759 下载完成；E 首页真实加载并打开详情（4 页）；nhentai 首页/详情并真实阅读第 1–6 页；1.0.422 轮（清空后）logcat 28,113 行 FATAL 0/ANR 0（AndroidRuntime 490 行均为 uiautomator/monkey）；补充轮 31,295 行 FATAL 0、8 次 ANR 均为开机 GMS 风暴阶段系统进程（停用后台 Google 包后恢复，OBS-422-06），清空收尾冷启 FATAL/ANR 0；1.0.424 轮 3,991 行 FATAL/ANR 0，收尾冷启 373 行 0。数据/搜索库/prefs/代理/日期/appops 恢复，APK 哈希一致。 |
| 已知限制/观察 | 记入 KNOWN-ISSUES | OBS-422-01 hitomi 域名发现请求本身 429 仍降级为通用网络错误（列表 API 429 正常）；OBS-422-02 下载 429 秒数已在 1.0.424 修复；OBS-422-03 外部 crash 保留最新 10 个、QA 造态误删 1 个旧基线（非业务数据）；OBS-422-04 默认焦点未确证；OBS-422-05 E 登录失败弹窗未触发；OBS-422-06 模拟器 GMS 开机风暴 ANR；OBS-422-07 残留后台同步写 `CONFIG_EMPTY_URL`；OBS-422-08 hitomi 内部重试 2 次后才报限流；OBS-422-09 E 详情刷新项未视觉置灰。 |

## 1.0.397 验收与发布记录（12-20 傍晚 · 复审 P1 第一批：搜索历史清空计数 + 收藏同步去重/分页 + 错误态规范）

> 背景：1.0.390 发布后，按外部复审剩余 P1 中不改变使用习惯的低风险缺陷先修一批；需所有者定的（日志/崩溃诊断默认值、统一收藏取消弹窗、首页改版、隐私模式等）未动。
> 根因与修复：
> ① 码匠 `fix/search-history-clear-1220`（`7c70f02`）：搜索页 `reloadHistory()` 只读最近 60 条去重历史，确认框用 `history.size`（最多 60），但 `dao.clear()` 清整表 → 搜索页与设置→隐私页统一 `loadSearchHistory()` 全量读取去重历史，历史列表/「展开全部 N 条」/确认框「共 N 条」/清空范围同源；清空 SQL、DAO 与文案未改（有关键词时仍清全部历史，不按关键词过滤）。新增 3 条 `SearchPageUiStateTest`（60 边界、75 条不截断、折叠/展开计数、关键词后清空范围不变、70 可见词/73 行重复记录）。可见变化：搜索页历史不再截断 60 条。
> ② 铁匠 `fix/favorite-sync-1220`（`f3bcb16`）：`FavoriteSync.syncAll()` 先 `syncEh()` 写入本地 E 收藏后再遍历注册表（含 `EhSourceFavorites`）造成 E 站重复镜像/重复计数，未登录时也把本地 E 收藏计入；nhentai 每页 25 条却用 `items.size < 50` 判结束只拉第一页；其它源 3 页、E 站 10 页硬截断；未登录计失败且全失败在 `imported == 0` 时误报「没有可同步的收藏」→ 注册表循环跳过 EH；E 站按 `next` 游标翻到结束并检测重复游标，nhentai 用 `num_pages`、禁漫用 `total`（20 条/页）、哔咔用 `SourcePage.hasMore` 翻页，去掉 50 条与 3/10 页硬截断，单源 200 页安全上限并标不完整；`SourceOutcome`（COMPLETE/SKIPPED/INCOMPLETE），未登录不计失败，失败/上限保留已导入计数并计入 `failedSources`，跨页重复按源内 key 去重；统一收藏页 `failedSources` 非空优先显示既有部分失败文案。新增 `FavoriteSyncTest` 22 条。
> ③ 皮匠 `docs/error-states-1220`（`11e90cc`，仅文档）：`docs/design/ERROR-STATES-1220.md`，确认 10 条缺陷（P1 5 / P2 5）：`ErrorMapper` 已按类别算好动作，但 18 个列表/详情错误点写死只给 `RETRY` 覆盖了去登录/换源搜索/限流等待；统一历史/收藏/下载错误区未传 handler 导致零按钮；限流无等待秒数、登录失效无去登录、全源段失败/不支持只有文字、登录表单失败弱、WebDAV 同步失败丢 Worker 真实原因、下载失败文字不可点、ProgressScreen 无效参数死循环重试。规范给五类错误主次动作表与 7 条规则，只补既有设计、不改入口与操作习惯；待所有者定 1 项：限流无 `Retry-After` 时默认等 30 秒倒计时（有秒数用源值）。
> 巡检：`7c70f02` 可合并（全量历史加载：常规规模低风险，数万条时全表 DISTINCT+ORDER BY 与常驻列表成本未实测）；`f3bcb16` 可合并（E 只处理一次、各源分页结束信号、去重、结果口径、接口兼容与 22 条测试核对通过；真实账号分页、大收藏耗时与断点未实测）。
> 合并：`37fe681`（7c70f02）→ `df4d920`（11e90cc）→ `00d2f93`（f3bcb16），count=397 → 1.0.397/10397。
> 质检：1.0.397 候选（`out/qa-1.0.397/REPORT.md`）**可发布**（无阻断缺陷、无新增必须修项）。
> 发布：`v1.0.397` 12-20 18:47 CST 新仓 Latest、非草稿非预览、tag 与 remote main 均 `00d2f93`；附件 13,773,736 字节、digest 与下载重算 `10590eb8…d187` 一致；正文 3,599 字符/42 行，三行齐、无行首 `>`/Markdown 链接；旧仓仍 `v1.0.236`。
> 发布后活验证（PASS，`out/qa-1.0.397/REPORT.md` 第 J 节）：1.0.397 降级到 1.0.390（数据一致）→ 设日期 2027-01-25 12:00（api.github.com 证书至 CST 2027-01-26 07:59:59）冷启真实弹出「有新版本！/ 1.0.397」；弹窗逐屏（`live397-dlg-00`…`09`+`10-bottom`）与更新页（`live397-upd-00`…`06`）扫描：首段普通段落、标题、圆点列表、粗体、行内代码正常，`**`/反引号/`###`/`](`/行首 `>` 均 0 命中，底部 `SHA256: 10590eb8…d187`/`BUILD_TIME: 1797761826`/`COMMIT: 00d2f93` 完整（SHA256 折两行；正文按 `\n` 3,598 字符/42 行，含末尾换行为 3,599 口径）。更新页下载并安装 → 日志 `downloaded 13773736 bytes` → 系统安装器「要更新此应用吗？」→「更新」→「已安装应用。」；版本 1.0.397/10397、firstInstallTime 2026-12-10 18:34:58 保留、lastUpdateTime 2027-01-25 12:07:18；关于页 `1.0.397 (00d2f93)`。数据一致（DB v27/ok、DOWNLOADS 0 / DIRNAME 11 / PROGRESS 21 / HISTORY 23、progress.json 1649B `b294972e…`）；唯一差异 GALLERIES 51→52 已定位为测试侧关弹窗时误点进入 hitomi 4419171 并点收藏（LOCAL_FAVORITES 0→1，早于下载安装），非安装写入，已随快照恢复。1.0.397 上手动检查更新显示「已是最新版本」（上次检查 12:08:21），候选期限流未验路径本轮通过。本轮 logcat 11,125 行 FATAL 0 / ANR 0（AndroidRuntime 215 行均为 uiautomator/monkey 命令行 RuntimeInit），恢复后冷启 501 行 FATAL/ANR 0；`cache/update`/`cache/temp` 清理、数据/偏好/搜索库恢复（`q-live-restored397` 与 `q-live-pre397` 一致，last_update_time=1800239409）、日期/时区/代理 `10.0.2.2:7890`/appops 还原，本地代理已停，设备 APK 13,773,736B / sha256 `10590eb8…d187` 与候选一致。

| 项 | 状态 | 实测/证据 |
|---|---|---|
| 搜索历史清空确认数/范围对齐 | ✅ 已发 | 质检真实设备/真实数据库：备份搜索库后停应用写入 62 条，得到 85 条去重历史；搜索页折叠 9 条、展开「展开全部 85 条」、确认框「共 85 条」，确认后归 0 并提示「已清空搜索历史」；输入 `qa-alpha` 后确认仍「共 85 条」且清空到 0；隐私页同样 85 条、确认后归零；0 条时隐私页「共 0 条」、搜索页无清空入口不崩；84→85 条未见卡顿/ANR。质检另跑 `SearchPageUiStateTest` 11/11 通过 |
| 收藏同步去重与分页准确性 | ✅ 已发（真实账号多页未验） | 质检无登录空态点击同步显示「没有可同步的收藏（未登录或站内为空）」、无“失败”，logcat 显示 nhentai/picacg/jm 未登录跳过；实跑 `FavoriteSyncTest` 22/22 通过。未验：真实 E-Hentai/nhentai/哔咔/禁漫账号多页（>25/>50 条）与 E 登录态去重（设备无已登录账号、无分页 harness） |
| 错误/失败态可执行动作规范 | ✅ 文档已并入（实现留下一批） | `docs/design/ERROR-STATES-1220.md`（10 条确认缺陷：P1 5 / P2 5，动作表 + 7 条规则 + 归属）；本版未改错误 UI；限流默认 30 秒倒计时待所有者确认 |
| 升级/冒烟/日志 | ✅ | 1.0.390→1.0.397 覆盖升级成功、firstInstallTime 2026-12-10 18:34:58 保留；升级前后数据逐行一致（DB v27/ok、0/11/21/23/51、progress 1649B `b294972e…`）；关于页 `1.0.397 (00d2f93)`；冷启动 2125ms；hitomi 列表/详情 ⋮ 菜单右侧、nhentai 707477 标签紧凑、Downloads 胶囊输入 `441` 生效/清除恢复、统一历史 23 条与统一收藏可达；logcat 冒烟 28,597 行 FATAL 0/ANR 0（AndroidRuntime 均 uiautomator/monkey 启停），收尾冷启 432 行 FATAL/ANR 0；检查更新受 GitHub API 限流 BLOCKED（候选期间） |
| 观察（非阻断） | 记入 KNOWN-ISSUES | OBS-397-01：Downloads 搜索胶囊提交的本地筛选词（`441`）会写入全局搜索历史并计入搜索页条数/清空计数（既有行为，非本批引入，后续确认是否改走 LOCAL 作用域） |

## 1.0.390 验收与发布记录（12-20 下午 · 数据可靠性专项：四个 P0 + 带路径前缀 WebDAV 修复）

> 背景：用户 12-20 10:29 贴入外部对 v1.0.378 的 1355 行只读复审，列四个 P0：进度空快照覆盖、WebDAV 历史误删/远端覆盖、日志开关失效与搜索词泄漏；另有多条 P1/UI 建议。负责人逐条读代码确认四个 P0 属实，开数据可靠性专项；P1/UI 留待后续逐条核实与所有者定夺，不照单全改。
> 根因与修复（码匠 `fix/progress-store-empty-1220`：`2660b25` + `2c4582f`；铁匠 `fix/data-safety-1220`：`93b6998` + `9196bde` + `0238550` + `f8936b9`；铁匠 `fix/webdav-basepath-1220`：`7ac9f22`）：
> ① `ProgressStore.flush()` 不检查 `loaded`/`dirty`，本地 CBZ 阅读无 `ProgressStore.set` 却在 ON_STOP/onDispose 调 `flush()` 写空快照；读失败起空后下一次写覆盖原文件 → 未加载/无改动返回 `NO_CHANGES` 不读不序列化不写盘；`flush()` 返回 `NO_CHANGES/WRITTEN/FAILED` 并等待其它线程在途写盘按最新结果返回；写失败保留 dirty 可重试；损坏 JSON 先改名隔离 `progress.json.corrupt-<ts>` 再写新文件，隔离失败拒绝写；每次 `bind` 独立代次，旧 drain 不串写；`ReaderScreen` FAILED 记警告、`ReadingProgressResetter` 计入失败。
> ② `SyncLocalLog` 把 HISTORY 快照缺失一律当删除 → 只接受显式删除 journal 的已确认记录才生成 DEL；`HistoryDeleteJournal` 两阶段（intent → DB 删除成功 → 按版本 token committed；文件头持久化单调 `nextToken`，旧 commit/consume 无效；损坏 fail-closed），`EhDB` 四个历史删除入口全部接入；同步开始时先读 pending 再拍快照、墓碑用真实删除时间；`SyncEngine` 应用 HISTORY 墓碑前复核最新本地行、跳过 `localTime >= 墓碑时间` 的新行，`EhSyncStore.syncDeleteHistory` 用 `TIME < :before` 原子 SQL；`remember` 不把本轮未覆盖/不一致的 HISTORY 行记入上次状态，下一轮以更高 seq SET 补推；过期墓碑（>90 天）保持原语义不误推 SET。
> ③ `SyncEngine` 把所有 stat 异常折成 null 直接 PUT、远端较大但 GET 失败按空列表继续 → `WebDavClient.stat` 仅明确 404 返回 null，其余异常/207 缺目标/解析失败抛错；stat 错误中止一切写入；远端存在且要写时先 GET 校验大小一致且无损坏行才 PUT；GET 失败/损坏/不一致不 PUT 也不 `remember()`；恢复后下一轮补推。
> ④ `AppLog.write()` 关闭时仍写 Logcat/内存/pending/镜像，搜索词/URL 明日志 → 全路径受控；关闭立即丢弃缓冲并取消定时刷新，重开不补写；`LogPolicy` 搜索词只记长度+短哈希、URL/URI 只留 scheme+authority；`LogcatLogger` 与外部 crash 文件统一受 `log_enabled` + `save_crash_log` 总闸（`DeviceLogGate`/`GatedLogcatLogger`/`CrashHandler`）；`EhRequestBuilder` 只留 scheme+host、评论只记 digest、`JmAuth`/`JmApi` 移除用户名/标题/作者/图片/分类等；业务代码无直接 `android.util.Log`。**默认值未改（两个开关仍默认开启）。**
> ⑤ 质检 1.0.388 候选实测发现 DEF-388-01：带路径前缀 WebDAV（`/dav`、Nextcloud `/remote.php/dav/files/user`）下 `list()` 的绝对 href 未归一，`SyncEngine` 把本机目录当第二台设备且请求 `/dav/dav/...` 404 → `WebDavClient` 把绝对前缀/完整 URL/相对 href 统一归一为 client 相对路径，`stat` 按归一后路径匹配，`SyncEngine` 自身目录过滤/设备计数/多设备拉取/删除传播单层前缀正常；`7ac9f22` 合并为 1.0.390。
> 合并：`b36e422`（码匠 P0-01）→ `ec15a75`（铁匠 P0-02/03/04）→ `895ef1a`（铁匠 WebDAV 修复，count=390 → 1.0.390/10390）。
> 质检：1.0.388 候选（`out/qa-1.0.388/REPORT.md`）**暂不可发布**（仅 DEF-388-01 建议阻断；P0-01/02/03/04 真机/mock 实测 PASS）；1.0.390 复验（`out/qa-1.0.390/REPORT.md`）**可发布**。
> 发布：`v1.0.390` 12-20 13:55 CST 新仓 Latest、非草稿非预览、tag→`895ef1aee2446fb37d6e5e59f9742ca58dfdf187`；附件 13,757,348 字节、digest 与下载重算 `16bcda08…2882` 一致；正文 4,476 字符，三行齐、无行首 `>`/Markdown 链接；旧仓仍 `v1.0.236`。
> 发布后活验证（PASS，`out/qa-1.0.390/REPORT.md` 第 8 节）：1.0.390 降级到 1.0.388（数据快照一致）→ 设日期 2027-01-25 12:00（在 lastUpdateTime+7 天窗口内；本地 CONNECT 代理下 2027-02-10 遇 GitHub 证书至 2027-01-26 07:59 过期，7897 API 限额亦用尽）冷启真实弹出「有新版本！/ 1.0.390」；弹窗与更新页逐屏扫描：首段普通段落、`本版改动`/`已知限制` 标题、圆点列表、粗体、行内代码正常，字面 `**`/反引号/`###`/`](`/行首 `>` 均 0 命中，底部三行完整。更新页点「下载并安装」→ 应用日志 `downloaded 13757348 bytes` → 系统安装升级到 1.0.390/10390、firstInstallTime 保留；安装前后数据一致（DB v27/ok、DOWNLOADS 0 / PROGRESS 21 / HISTORY 23 / GALLERIES 51、progress 1649B `b294972e…`）；关于页 `1.0.390 (895ef1a)`；1.0.390 上手动检查更新显示「已是最新版本」；logcat 10,556 行 FATAL 0 / ANR 0（AndroidRuntime 190 行均来自 `uiautomator dump` 启停）；`cache/update` 清理、日期/代理/权限还原，设备 APK 与候选同为 13,757,348 字节 / sha256 `16bcda08…2882`。观察：启动弹窗下载在授权「安装未知应用」后不自动续装、需再点（既有行为）；该弹窗路径不写 `Updater downloaded` 日志（更新页路径才写）。

| 项 | 状态 | 实测/证据 |
|---|---|---|
| 进度空快照/损坏保护（P0-01） | ✅ 已发 | `ProgressStoreTest` 20 条（含并发 flush 等待/失败重试/切文件不串写/损坏隔离）；质检 1.0.388/1.0.390 实测：已有 26 条进度只在新画廊/真实翻页时写盘、同页重进不写、后台杀进程冷启保留；损坏 JSON 21B 原样隔离为 `.corrupt-<ts>`、新文件正常且备份未覆盖；ON_STOP flush 失败注入未验 |
| 历史误删与重加保护（P0-02） | ✅ 已发（部分未验） | 巡检四轮复核（`93b6998`→`9196bde`→`0238550`→`f8936b9`）逐轮抓出并修掉：删除与快照交错吞 DEL、record 沿用旧 committed、同步中重加被本轮 DEL 删、token 复用 ABA、过期墓碑误推 SET；core `HistorySyncDeletionTest`、app `HistoryDeleteJournalTest`、`SyncEngineTest` 覆盖。质检实测：清空「绅士漫画」1 条 → journal committed → 远端 `seq101 del history\|htmanga:415556`；推进进度回加重加 → `seq102 set` 在 DEL 后，本地/远端/UI 保留；mock 另一设备 DEL 删除本地 htmanga 历史行（DB 核对）。未验：真实双设备、删除失败/取消注入、超时、并发重加、真实 Room DAO 绑定 |
| WebDAV 写保护（P0-03） | ✅ 已发（部分未验） | `WebDavClientTest`/`SyncEngineTest`：404 创建、stat 401/5xx/网络异常不 PUT、远端较大 GET 失败不 PUT、远端日志损坏不覆盖、恢复补推。质检 mock 实测：404 创建、stat 500/401、PROPFIND 大小不一致、GET 500 挂起删除不丢恢复补推 PUT 32482B、远端损坏中止且恢复通过、故障轮不改远端/不改上次快照；超时、PUT 失败、ETag/多版本未做 |
| WebDAV 带前缀地址（DEF-388-01） | ✅ 已发 | `/dav` 与 `/remote.php/dav/files/%E5%BE%88%E5%A4%AA`：单设备 UI「共 1 台设备」、请求全单层 `/dav/ehviewer-pro/...` 无 `/dav/dav`、无重复编码；另一设备 `qa-other-0001/ops.jsonl` 成功 GET 200 并显示「共 2 台设备」，SET 写入本地历史、DEL 删除本地行；根地址回归与 stat 500 写保护通过。真实 Nextcloud/群晖未验 |
| 日志开关与脱敏（P0-04） | ✅ 已发（部分未验） | `LogPolicyTest`/`LogGateTest`；质检实测：关闭日志后搜索关键词/业务日志/Logcat/文件/崩溃文件全静默（OFF 期内容无补写），开启后仅见摘要（`NHENTAI query=len=9,sha=bcd8b096`、`EH https://e-hentai.org url=len=45,sha=896f58fe`），明文关键词 0 命中；崩溃 ON/OFF 敏感性与总闸通过。SAF 镜像、评论正文摘要、单独关 `save_crash_log` 的真机组合未验；切换瞬间极窄窗口、启动早期日志丢弃已记限制 |
| 升级/冒烟/回归 | ✅ | 1.0.388→1.0.390 升级保数据（firstInstallTime 保留、DB v27/ok、progress.json 1649B md5 `b294972e…`）；关于页 `1.0.390 (895ef1a)`；hitomi/nhentai 详情标签紧凑、⋮ 菜单定位、Downloads 搜索胶囊正常；logcat FATAL/ANR/AndroidRuntime 0；检查更新「已是最新」成功路径受 GitHub API 限流未验（候选期间） |
| 观察（非阻断） | 记入 KNOWN-ISSUES | OBS-388/390-01：远端 DEL 删除 progress 派生来源（hitomi/绅士漫画）的本地历史行后，重新打开统一历史仍会按旧进度回填（旧进度未删、clear-marks 不同步，既有设计限制，非本次引入）；此外 WorkManager 退避期间「正在同步…」占住手动同步、失败轮 journal 提前转入本地 ops、同步合并补入 3 条 PROGRESS 见质检报告 |

## 1.0.378 验收与发布记录（12-20 凌晨 · 录屏四项修复：标签比例/菜单锚点/搜索胶囊/标签跨源搜索）

> 背景：用户 12-19 23:40 发 28 秒录屏反馈四项：详情页标签比例/行距差、右上角 ⋮ 菜单从中间弹出、点标签进入的列表页顶部搜索条标题被裁、进去后切源无效（E-Hentai 正常、其它源全坏）。根因：① 五源详情标签点击各进自己的单源 ListScreen，而压栈页上的 `SourceTabStrip` 只改全局设置/高亮，不换当前列表；E-Hentai 走 `SourceResearchScreen`（QueryMapping + switchTo）所以正常；② `SearchBarScreen` 折叠态用 M3 SearchBar 却强制 `height(48dp)`（最小约 56dp），placeholder 标题上沿被裁（首页走自定义胶囊分支、hosted 早退所以未暴露）；③ `DetailMoreMenu` 挂在正文 `DetailInfoHeader.titleMenu`，顶栏 ⋮ 只置 `menuExpanded=true`，菜单锚在标题/封面区；④ `DetailTagChip` 用 `minimumInteractiveComponentSize()` 把 28dp 视觉胶囊撑成 48dp 布局高，FlowRow 再 6dp 间距，行距约 44dp，文字 labelMedium；E 站 `GalleryTag.kt` 为紧凑 labelLarge + 内 12/4 + 外 4dp。
> 修复：码匠 `fix/detail-tag-video-1219`（`a28e942` 主体 + `e63c41e` 复核修正）、铁匠 `fix/tag-query-mapping-1219`（`f6306b0`）。巡检两轮：`a28e942` 需修 3 项（nhentai category/language 被削裸词、JM 来源回落 EH、折叠胶囊不显示已生效搜索词）→ 与铁匠映射对齐后 `f6306b0`+`e63c41e` 复核均可合并。合并 main `cf8a8e4`→`a0d9462`，count=378 → 1.0.378/10378；集成 `check-i18n.ps1` PASS（四语各 1095 key，占位符 3285 项）、spotless 通过、app 136 套 868 条、core:common 32 套 323 条、core:data 21 套 215 条，0 失败。
> 复验：质检 1.0.378（`out/qa-1.0.378/REPORT.md`）候选**可发布**（无新增必须修；Hitomi/nhentai/绅士漫画/禁漫四源实测通过；E-Hentai 出口 IP 被限流封禁约 13 小时 → E-Hentai 实时列表/切源段 BLOCKED；哔咔详情登录墙 BLOCKED）。
> 发布：`v1.0.378`（12-20 01:38 CST 新仓 Latest，非草稿非预览；唯一附件 13,740,964 字节，sha256 `ebe43152…e1246`，digest / 下载重算一致；正文三行 `SHA256:` / `BUILD_TIME: 1797698316` / `COMMIT: a0d9462`；旧仓仍 `v1.0.236`；notes `out/release-notes-1.0.378.md`）。发布事故：本机仓库 local 配置 `http.https://github.com.proxy=http://127.0.0.1:7890` 在 01:40 后握手失效，`git push` 失败情况下 `gh` 先建了 Release，tag 一度指向旧 `main` `1e3972b`；改用 URL 级 `-c http.https://github.com.proxy=http://127.0.0.1:7897` 推送 main 到 `a0d9462`，再用 GitHub API 将 tag `v1.0.378` 移到 `a0d9462` 并回读 main/tag/release 一致（已修正）。
> 发布后活验证（PASS，`out/qa-1.0.378/REPORT.md` 追加节）：降级 1.0.370 → 调日期冷启动 7525ms 弹「有新版本！/ 1.0.378」，启动弹窗与更新页正文 5816 字符渲染干净——标题去重、首段普通段落无 `>`、`](` 0/`**` 0/`###` 0/反引号原文泄漏 0（成对行内代码正常）、三行机器字段完整；首次直连 GitHub release-assets 下载被 Connection reset（环境），切 `10.0.2.2:7897` 重试成功，`update.apk` 13,740,964B / sha256 `ebe43152…e1246`、应用日志 `downloaded 13740964 bytes`；系统安装升级 1.0.378/10378、firstInstallTime 保留，数据与测前一致（DB v27/ok、0/11/21/23/51、progress.json 1649B `b294972e…`）；关于页 `1.0.378 (a0d9462)`，更新页检查更新「已是最新版本」；logcat 18,802 行 FATAL 0 / ANR 0 / AndroidRuntime 0，`cache/update` 与 crash 空；环境恢复（日期/代理/安装权限）。

| 项 | 状态 | 实测/证据 |
|---|---|---|
| 详情标签比例对齐 E 站（码匠 `a28e942`） | ✅ 已发 | `DetailTagChip` 去掉 `minimumInteractiveComponentSize`，改外 4dp + 内 h12/v4 + labelLarge + 64dp 圆角；五源 FlowRow 去掉 6dp；Hitomi/Nhentai 组名列 4dp 对齐，Picacg 纯文本改可点胶囊 FlowRow。质检四源实测：Hitomi 4417527、nhentai 707200、绅士漫画 415556、禁漫 JM1363528 紧凑不裁字、组名与值列对齐；长按 nhentai 标签弹「在当前来源搜索/复制标签」。E-Hentai 实时对照因限流未做（静态 E 页未改）；哔咔详情未验 |
| 详情右上角 ⋮ 菜单锚点（码匠 `a28e942`） | ✅ 已发 | 新增 `DetailTopBarMoreMenu`（IconButton + DetailMoreMenu 同 Box），五源详情顶栏改用，删除 `DetailInfoHeader.titleMenu`。质检四源实测菜单从右上角按钮下方（x≈745–1037，y≈268–825）弹出；nhentai 长按标题同位置；分享面板与使用标题跨源搜索正常；哔咔未验 |
| 压栈列表搜索胶囊不裁字 + 显示搜索词（码匠 `a28e942`/`e63c41e`） | ✅ 已发 | 折叠态统一自定义胶囊（title/搜索词/hint、单行 ellipsis），M3 SearchBar 只在展开态渲染；`collapsedSearchLabel` 优先级 词→title→hint；点开 `FocusRequester` 聚焦弹键盘。质检：Downloads 胶囊 `下载 - 全部` 完整，点开弹键盘，输入 love 提交收起后胶囊显示 love 完整不裁、⊞/⋮ 仍在，× 清文本+收键盘，返回收起回落标题，am kill 冷启仍恢复 love；首页六源标签/胶囊正常，E 胶囊完整（列表限流显示重试）。统一历史为展开输入框（非折叠胶囊），love 实时过滤；History/NhentaiHistory 无导航入口未验；Download 多选 leadingIcon 无下载项未验 |
| 标签/作者跨源搜索 + 统一换源（码匠 `a28e942`/`e63c41e`、铁匠 `f6306b0`） | ✅ 已发（E 实时段 BLOCKED） | `QueryMapping` 目标 nhentai 保留 `tag/artist/parody/character/group/category/language` 并清洗引号/`$`、不加引号；`SearchTermParser` 加 `category`；`researchSourceOfSiteKey` 未知/JM 返回 null、`origin` 可空、`origin=null` 不判编号。质检：Hitomi `female:nakadashi` 全部源→hitomi/nhentai/绅士漫画/哔咔/禁漫 chips 均真正换源（nhentai 降级提示+结果、绅士漫画提示+结果、哔咔提示不支持+登录、禁漫空态；E chip 限流原文 BLOCKED）；Hitomi 作者 urute 命中；nhentai `language:english` 全部源 75 条无“不支持”，hitomi 有结果，绅士漫画/哔咔明确不支持语言过滤；`category:doujinshi` hitomi/绅士漫画提示并按关键词搜；`big breasts`/`tag:big breasts` 有结果；绅士漫画 催眠、禁漫 青年漫（47 条无 GALLERY_ID 误判）、作者 米蔵 均通过。哔咔详情与纯数字禁漫标签实机未验 |
| 压栈页死源标签条（码匠 `a28e942`/`e63c41e`） | ✅ 已发 | 新增 `hostedSourceTabStrip()`，Hitomi/Htmanga/Jm/Nhentai/Picacg 列表 + Favorites 压栈时不再显示点不动的源标签条；质检收藏页（080）与禁漫压栈列表（085/086，BACK 一次回首页）无源标签条；首页 SourcePager 源标签条与统一结果页 chips 正常（122–128） |
| 升级/冒烟/日志 | ✅ | 1.0.370→1.0.378 覆盖升级、firstInstallTime 保留；测前数据一致（DB v27/ok、DOWNLOADS 0 / DIRNAME 11 / PROGRESS 20 / HISTORY 22 / GALLERIES 50、progress.json 1583B md5 `25b6f7bf…`）；冷启动 2683ms；关于页 `1.0.378 (a0d9462)`；首页六源、绅士漫画详情↔阅读器（1/224）、下载空态、统一历史、收藏空态正常；logcat 35,963 行 FATAL 0 / ANR 0 / AndroidRuntime 0，应用日志 I326/W30/E0；最终 PROGRESS 21/HISTORY 23/GALLERIES 51（+1 冒烟阅读绅士漫画 415556）、progress.json 1649B md5 `b294972e…`；APK 哈希未变 |
| 观察（非阻断） | 记入 KNOWN-ISSUES | OBS-378-01 统一历史非折叠胶囊、× 收起即清关键词；OBS-378-02 Gboard 回车需两次；OBS-378-03 禁漫详情首次加载约 90 秒；OBS-378-04 `tag:big breasts` 换 hitomi 直接有结果无提示；OBS-378-05 限流错误可在 E chip 展开原文。E-Hentai 限流解除后需补测 E 详情标签对照与 E chip 段 |

## 1.0.370 验收与发布记录（12-19 深夜 · 四项共享待办清零 + 八语种补译 + 说明兼容修正）

> 背景：用户 21:33 问“还有四项待办”后于 21:36 明确“都完成掉，不是直接删掉”；共享待办恢复 4 项并三路推进：码匠 `fix/todo-cleanup-1219`、铁匠 `fix/todo-cleanup-core-1219`、质检 `out/qa-update18-1219`（真实 v1.0.359 更新弹窗/更新页验证，发现 DEF-U18-01）。巡检逐笔复核均「可合并」（译文 7 处明显误译必须修，修正后复核通过；码匠 `c66f052` 引用块/链接边界/进度条圆角复核通过）。合并 main `cb0e67e`（客户端）→ `142ca2c`（底层/补译），count=370 → 1.0.370/10370。集成：`check-i18n.ps1` PASS（四语各 1095 key）；spotless 通过；app 134 套 861 条、core:common 32/318、core:data 21/215，0 失败。
> 复验：质检 1.0.370（`out/qa-1.0.370/REPORT.md`）候选**可发布**（无新增必须修；卡片圆角/合集 N 话无 0P、Htmanga 竞态、四条 route 单次导航、清空后一次返回、x=0 暂停 `已暂停 · 0/22` 与筛选一致、`0001363528`→JM1363528、hitomi 去重 38 新标题无重复、日语抽检、更新检查、1.0.359→1.0.370 升级保数据、logcat 26,919 行 FATAL 0/ANR 0/AndroidRuntime 0）。
> 发布后活验证（DEF-PUB-01，P2）：1.0.359 客户端的旧解析器无法渲染 1.0.370 说明初稿中的 `>` 引用块与 `[文字](URL)` 链接，原样显示标记；已将线上 v1.0.370 说明正文改为旧版兼容纯文本（去掉引用块/链接语法，三行机器字段与附件不变）并回读。1.0.359 降级复验通过：启动弹窗与更新页首段普通段落无 `>`、「上一版」纯文本裸 URL 无 `](` 残留、标题/列表/粗体/行内代码/末尾三行正常，首查即发现 1.0.370；1.0.370 新解析器仅单测覆盖（更新页不展示当前版本说明，活验证顺延到下一版）。
> 发布：`v1.0.370`（12-19 22:59 CST 新仓 Latest，非草稿非预览；唯一附件 `HentaiWorld-1.0.370-10370.apk` 13,740,964 字节，sha256 `03b5fcf0775aabaee7392b3657408c7e386c6f1da43a9dc1b436369da47f7849`，digest / 下载回读重算与本地一致；正文 `SHA256:` / `BUILD_TIME: 1797689940` / `COMMIT: 142ca2c`；旧仓仍 `v1.0.236`；notes `out/release-notes-1.0.370.md`）。随后合并 `f8eb302`（`5263168`：`publish-release.ps1` Latest 回读改 `gh api releases/latest`，巡检复核可合并）。

| 项 | 状态 | 实测/证据 |
|---|---|---|
| 列表卡片圆角不裁字 + nhentai 进度条圆角（码匠 `1990370`、`c66f052`） | ✅ 已发 | 去掉 8 处外层 `Column.clip`（Htmanga/Hitomi/JmFavorite/JmList/Nhentai/Picacg/SourceResearch×2），封面圆角保留；nhentai 读到 25/45 进度条底部圆角贴合封面无直角外露（`080-nh-progressbar-zoom2.png`）。质检实测 E-Hentai、nhentai（11/15/51 页）、hitomi（`6 页 · japanese`）、绅士漫画（`197 页`、`4 话 · 204 页`、`3 话 · 223 页`，合集只显 N 话无 0P）、禁漫列表、全源结果（`15 页 · EN` 等）页数行完整；哔咔列表因登录墙未验；外层 ripple 直角记为观察 |
| Htmanga reload 竞态（码匠 `e9f4b20`） | ✅ 已发 | `HtmangaListRequestGate` 代次 + `listVersion`；加载中快切「日語→English」、已加载后快切「同人誌→漢化→日語」、加载中重选来源均以最后选择为准，4 次 `HtmangaList: page 0 loaded`，无旧分类回写/空白卡死；3 条单测 |
| 搜索单次导航 + 清空后一次返回（码匠 `bca723e`） | ✅ 已发 | 四条 route 全测：AllSources（`love`→全源→BACK 一次回首页）、SingleSource（E 目标→结果→BACK 一次）、JmDetail（`0001363528`→JM1363528 详情→BACK 一次）、JmList（`love`→禁漫列表→BACK 一次），无双弹；搜索栏输入 `love` 点 × 后 `mInputShown=false`，系统 BACK 一次直接回首页，清空后仍可点输入框继续输入 |
| 更新说明 Markdown 引用块 + 链接（码匠 `ebb769c`、`c66f052`） | ✅ 已发（新解析器仅单测） | `QuoteRegex`/`MarkdownBlock.Quote`/`flushQuote`、`MarkdownSpan.link`/`LinkAnnotation.Url`、`isLinkUrl` 仅 http/https 带主机段、括号配对、非法保持原文；`ReleaseNotesMarkdownTest` 20 个 `@Test`（含新增 8 条）。1.0.370 新解析器的真机渲染未验（正常 UI 不展示当前版本说明）；公开说明按 DEF-PUB-01 改旧版兼容 |
| x=0 暂停文案（铁匠 `d5d4ab5`） | ✅ 已发 | 暂停等待中 22 页项（`STATE=0`、finished 0、pages 22）卡片显示 `已暂停 · 0/22`（非未启动），筛选 `下载中 1 / 等待中 0 / 已暂停 1`；再暂停 113 页项显示 `已暂停 · 43/113`、`已暂停 2`；`pages<=0` 仍为未启动（静态/单测） |
| 禁漫编号前导零（铁匠 `d5d4ab5`） | ✅ 已发 | `0001363528`→`JM1363528` 详情（319 页 · 14 话）；`1234567890` 回退禁漫列表关键词搜索「没有内容」；`00000`/`00001234`/显式前缀由单测/静态覆盖（`00000` 实点未做） |
| hitomi / 哔咔列表去重（铁匠 `d5d4ab5`） | ✅ 已发 | 共享 `mergeSourceGalleryPage` + 3 条单测；hitomi 连续上滑 6 屏（排除相邻屏重叠带）新标题 38 个、重复 0；哔咔因登录墙仅静态/单测 |
| 专辑失败重试（铁匠 `d5d4ab5`） | ✅ 已发（静态/单测） | `albumLookupFailed` + `shouldRetryJmOnAllRetry`（`SourceResearchViewModel.kt:80,311,397,472`、`ResearchStateTest.kt:124-128`）；实机故障注入未测 |
| 403/429 治理核对（铁匠） | ✅ 已核对，无改动 | `Updater`/`AppUpdater` 新仓优先、失败/404 回退旧仓、限流文案优先保留；`DualRepoUpdateTest`/`UpdateRetryTest`；关于页检查更新正常 |
| 8 语种补译 304 key（铁匠 `ffaf265`、`01e77d9`） | ✅ 已发 | ja/ko/de/es/fr/nb-rNO/th/tr 各补 1.0.247 以来新增 304 key（2432 行），新 key 缺口 0；修正巡检抽出 7 处明显误译（作品详情/分享作品/复制 ID/上传者/ja 下载筛选空态/tr 重下+手势说明）及若干低风险；日语实机抽检 `作品詳細/著者/ダウンロード/お気に入り`、⋮ 菜单与快捷菜单正确；旧缺口 4016 条仍回退英文，未母语审校 |
| 发布脚本 Latest 回读（铁匠 `5263168`） | ✅ 已合 main（`f8eb302`） | `publish-release.ps1` 改用 `gh api releases/latest --jq .tag_name`，检查退出码/空输出/tag 不一致；巡检复核可合并；只读回读 `v1.0.370` 与 DryRun 通过，完整发布写路径待下次发版验证 |
| 升级/回归 | ✅ | 1.0.359→1.0.370 覆盖升级成功、firstInstallTime 保留，测前数据一致（DB v27/ok、PROGRESS 20 / HISTORY 22 / GALLERIES 50 / DOWNLOADS 0 / DIRNAME 13，progress.json 1517B md5 `f7606322…`）；冷启动 2604ms；冒烟全过；logcat 26,919 行 FATAL 0 / ANR 0 / AndroidRuntime 0；发布后 1.0.359→1.0.370 升级链路再次通过（13,909 行 FATAL 0/ANR 0/AndroidRuntime 0，修正复验 9,578 行同为 0）；测后 APK 哈希未变 |
| 观察（非阻断） | 记入 KNOWN-ISSUES | ripple 直角、nhentai 进度条 2dp 较细；哔咔/部分未验沿用；OBS-PUB-01 降级 1.0.359 首次手动检查曾显示「已是最新」约 1.5 分钟后重试恢复（推断新仓请求瞬时失败回退旧仓 v1.0.236），修正复验首查即发现 1.0.370，未定位根因；1.0.370 新解析器真机渲染顺延 |

## 1.0.359 验收与发布记录（12-19 深夜 · 四语资源 P0 + 共享返回键读屏名称 + 三处硬编码修复；1.0.356 候选需修后由本版取代）

> 背景：1.0.348 发布后 18:00 三线并行：铁匠 `chore/i18n-p0`（`28db46b` 四语各 1057 key 补齐 + 校验脚本、`fe83b23` 繁中排序/阈值/下载通知/三语旧名/正则增强）；码匠 `fix/a11y-p0-back`（`9e0bcdf` 共享返回键 CD）；皮匠只读盘点（`bafa915`，`docs/design/I18N-A11Y-AUDIT-1219.md`，已并入 `498b261`）。巡检复核 `28db46b`/`fe83b23`/`9e0bcdf` 均「可合并，无必须修」。
> 1.0.356 候选（`35ae189`，13,611,564 字节，sha256 `47ae431a…7199b`）质检 `out/qa-1.0.356/REPORT.md` **需修**（3 项 P2 硬编码：DEF-356-01 禁漫评论区固定繁体未走资源、DEF-356-02 英文/繁中收藏空态与同步按钮简体、DEF-356-03 HK 哔咔登录墙简体；其余身份/升级/返回键读屏/四语资源大部分通过）；未发布。
> 修复：码匠 `fix/i18n-hardcoded-356`：`8ff67b3`（三处必修改四语资源 + 15 key）→ `9802bf3`（UnifiedFavorites 全屏剩余消息 + PicacgList 标题/周期/搜索提示/空态 + PicacgShared 周期改资源，+23 key）；巡检复核均「可合并，无必须修」。合并 main `58496ac`（count=359 → 1.0.359/10359）；四语各 1095 key；`check-i18n.ps1` PASS；集成 spotless + app 132/843 + core:common 32/318 + core:data 21/215 全过。
> 复验：质检 1.0.359（`out/qa-1.0.359/REPORT.md`）**可发布**（DEF-356-01/02/03 实测通过，无新增必须修；1.0.356 已过项不重跑）。
> 发布：`v1.0.359`（12-19 21:09 CST 新仓 Latest，非草稿非预览；唯一附件 `HentaiWorld-1.0.359-10359.apk` 13,621,224 字节，sha256 `ea2836669d57889fb30548ac6018aaca009de124da7675812fe7b6d4bcd83c40`，digest / 下载回读重算与本地一致；正文 `SHA256:` / `BUILD_TIME: 1797684406` / `COMMIT: 58496ac`；旧仓仍 v1.0.236；notes `out/release-notes-1.0.359.md`）。

| 项 | 状态 | 实测/证据 |
|---|---|---|
| 四语资源 P0（铁匠 `chore/i18n-p0`） | ✅ 已发 | 四语 1095 key（P0 1057 + 修复 38），无缺/重复/占位符不一致；zh-CN 补 17（含 12 来源原文 `translatable=false`）修 2；zh-TW 补 193、修 4 条升降序 + 閥值→閾值 + 下载通知前缀；zh-HK 补 334、统一 29 条术语、修 2 条简体；base 6 处 Favorite、logs_hint→`hentaiworld-*.log`/`crash-*.log`、删重复 `nhentai_favorites`（无调用方死条目）；`tools/check-i18n.ps1` 实跑 PASS；质检 1.0.356/1.0.359 四语抽验通过（TW 存储/日志/禁漫/nhentai/排序方向、HK 設定/登入/儲存空間/日誌与用词区分、英文 Favorite、简中日志说明） |
| 共享返回键读屏名称（码匠 `9e0bcdf`） | ✅ 已发 | `NavigationIcon.kt`（36 页共用）与 `DetailChrome.kt`（五源详情）返回图标复用 `search_back`；质检 1.0.356 uiautomator 13 页实测 `返回`（English `Back`），独立可点节点 `[43,116][106,179]`，未误改其它按钮；TalkBack 实读未验 |
| DEF-356-01 禁漫评论区（码匠 `8ff67b3`） | ✅ 已发（复验通过） | 复验：简中 `评论 / 共 2 条 / 查看全部 2 条评论`；整页 `评论（2）/ 没有更多评论了 / 禁漫移动端接口只支持读评论，发评论要在网页端。`；English `Comments / 2 comments / View all 2 comments`、`Comments (2) / No more comments / The JM mobile API only supports reading comments; post comments on the website.`；未验：空态「还没有评论」/「匿名」/「（图片评论）」该作品未出现（静态确认）、HK 评论区未复看 |
| DEF-356-02 收藏页（码匠 `8ff67b3`+`9802bf3`） | ✅ 已发（复验通过） | 复验：English `All favorites`、英文空态、`Sync favorites from sites`、desc `Back / Sync site favorites`、点同步 `No favorites to sync (not signed in or the site list is empty)`，全页无中文；TW/HK 空态/按钮/同步结果全繁中（`還沒有收藏…` / `從各站同步收藏` / `沒有可同步的收藏（未登入或站內為空）`）；同屏其余消息/对话框/Snackbar 均接资源（静态/巡检）；未验：`Syncing…` 瞬态、取消收藏确认框（无条目） |
| DEF-356-03 哔咔登录墙（码匠 `8ff67b3`+`9802bf3`） | ✅ 已发（复验通过） | 复验：HK `嗶咔需要登入 / 嗶咔不登入拿不到列表和詳情，遊客模式沒有內容 / 去登入`，周边 `主頁/熱門/分類/搜尋/連結` 无简体；English `PicACG requires sign-in / … / Sign in`，Sign in→账号页→Back 正常；恢复简中正常；列表标题/搜索提示在未登录时不可见（资源静态核对正常）；`picacgPeriodLabel` 改 `@Composable` 所有调用点安全 |
| 升级/回归 | ✅ | 1.0.356→1.0.359 覆盖升级成功、firstInstallTime 保留；升级前后数据一致（DB v27/ok、PROGRESS 20 / HISTORY 22 / GALLERIES 50 / DOWNLOADS 0 / DIRNAME 13，progress.json 1517B md5 `f7606322…`）；冷启动 2133ms；禁漫详情↔评论页、收藏同步、哔咔登录墙→账号页→返回、首页切源、E 详情↔阅读器、下载空态、统一历史、日志说明、关于/更新页检查更新正常；语言切换 6 次正常；logcat 14,982 行 FATAL 0/ANR 0/AndroidRuntime 0；测后 APK 哈希未变 |
| 观察（非阻断） | 记入 KNOWN-ISSUES | English 下哔咔账号页（`PicacgAccountScreen`）仍硬编码简体（P1 范围外）；源标签「绅士漫画/哔咔/禁漫」为源专名保留中文（既有约定）；未登录时哔咔列表标题/搜索提示不可见（非缺陷）。未验：TalkBack 实读返回键；1.0.348 所列引导/阅读模式/大字体等未验沿用 |

## 1.0.348 验收与发布记录（12-19 晚 · 阅读器首次手势引导 #20 / 发布链路收尾）

> 两条分支并行：码匠 `feat/reader-gesture-guide`（`534eb0d` 首次手势引导 + 设置→阅读器「手势说明」入口 + 10 key×4 语；巡检「可合并、无必须修」后追加 `7fe62a0` 签名按存储阅读模式、读屏左/中/右位置词，app 131/840）；铁匠 `chore/release-hygiene`（`7617b53` 手动更新下载 `requireManualUpdateUrl` 白名单、`releases.yml` 正文三行/universal 摘要/`generate-notes`、`publish-release.ps1` 现行流程 + `-DryRun`、`ManualUpdateWhitelistTest` 3 条；app 131/836）。巡检对 `534eb0d`、`7fe62a0`、`7617b53` 复核/快扫均「可合并，无必须修」。
> 合并 main：`ca0738c`（手势引导）→ `b82d6b5`（发布链路）；版本 1.0.348 / 10348（合并后 `git rev-list --count 8aa9527..HEAD`=348）。集成 spotless 通过；app 132 suites / 843 tests、core:common 32 / 318、core:data 21 / 215，0 失败。
> 质检 1.0.348（`out/qa-1.0.348/REPORT.md`）**可发布**，无必须修项（哔咔等未验沿用）。
> 发布：`v1.0.348`（12-19 19:18 CST 新仓 Latest，非草稿非预览；唯一附件 `HentaiWorld-1.0.348-10348.apk` 13,596,224 字节，sha256 `e4587cee0804035c64d555cac7abd06c736833ca5fc248ac75631d11f7c0dc68`，digest / 下载回读重算与本地一致；正文 `SHA256:` / `BUILD_TIME: 1797676489` / `COMMIT: b82d6b5`；旧仓仍 v1.0.236；notes `out/release-notes-1.0.348.md`）。随后合并 `docs/i18n-a11y-audit-1219`（`bafa915` → `498b261`）：`docs/design/I18N-A11Y-AUDIT-1219.md` 入库。

| 项 | 状态 | 实测/证据 |
|---|---|---|
| 阅读器首次手势引导 #20 + 设置「手势说明」入口（码匠） | ✅ 已发 | 质检（emulator-5554）：1.0.342→1.0.348 升级后 `reader_gesture_guide_signature` 为空；首进禁漫条漫等首图 Ready + 一帧后出现（约 50% 压暗、整条「菜单」+ 提示 + 角落「轻点任意处开始」），签名写入 `0\|0\|0\|0\|0\|20\|PREV\|MENU\|NEXT`；DEFAULT 下再开 E-Hentai 翻页书 1.5/2.7/4.0s 三图均无引导；stored→RTL 三列「下一页/菜单/上一页」、LTR「上一页/菜单/下一页」、自定义（左上一页/中无/右下一页）`content-desc="左侧 上一页, 右侧 下一页, 双击缩放 · 长按更多操作, 轻点任意处开始"`、水平反转标签与真实点击一致；点中心关闭后截图与未开引导页 sha256 完全相同（1/22、不翻页/不开菜单）；返回键只关引导留在阅读器；换第 2 话（3.5s/5s/更晚）与退出重进不重弹；亮度采样 0.47s 亮→1.16s 压暗→6.3s 后恢复（可见约 5.8s）；设置→阅读器→手势说明预览可重开/点任意处/返回关闭，English 文案正常；uiautomator 实测 role=Button、位置词、未绑定不播报；旧「新用户点按区域」叠加层首进未出现 |
| 发布链路收尾（铁匠） | ✅ 已发（CI/真机下载未验） | 关于页 `1.0.348 (b82d6b5)`；更新页「当前版本 1.0.348 · b82d6b5 / 构建时间 2026-12-19 18:34」；点检查更新不崩并显示「已是最新版本」；手动更新下载白名单由 `ManualUpdateWhitelistTest` 3 条锁（默认/新/旧及自定义源允许；错误 host/http/query/穿越/API 拒绝）；`releases.yml` PyYAML + bash -n 通过、`ReleaseWorkflowTest` 断言生成说明与正文三行/universal 摘要；`publish-release.ps1 -DryRun` 实跑输出正确且不调 GitHub（以上为铁匠/巡检静态与自报）；GitHub Actions 真实运行、DryRun 现场复跑、自定义源真机下载未验 |
| 回归/升级 | ✅ | 1.0.342→1.0.348 覆盖升级成功、`firstInstallTime` 保留；升级前后 DB 与 progress 一致（PROGRESS 18/HISTORY 20/GALLERIES 48/DOWNLOADS 0/DOWNLOAD_DIRNAME 11，progress.json 1313B md5 `c8a9a147…`）；冷启动 2587ms；首页六源切换、E 详情↔阅读器、下载空态、统一历史、设置/阅读器/高级/关于/更新页正常；logcat 36,781 行 FATAL 0/ANR 0/AndroidRuntime 0；测后 APK 哈希未变；最终 DB PROGRESS 19/HISTORY 21/GALLERIES 49（差异仅新读 `('eh',4416523)`）、progress.json 1455B/22 条 |
| 观察（非阻断） | 记入 KNOWN-ISSUES | OBS-348-01：禁漫条漫从第 1 话切第 2 话后左侧残留约 137px 灰带与竖排「上一话」、页码 1/52 叠在画面上，上滑一次恢复（未对照 1.0.342 是否固有，与引导无关）；OBS-348-02 未绑定中间区保留极淡空框；OBS-348-03 英文读屏串略拗口；OBS-348-04 引导等首图 Ready 后才开始 6 秒计时（符合预期）。未验：TalkBack 实际朗读与动作标签、200ms 淡入淡出观感、升级后首进当次瞬时截图、双击缩放/长按快捷条回归、其它阅读模式引导、360dp/2.0 大字体/横屏/极暗页、旧「每次进入显示」组合、繁中/日文预览、CI 真实运行、`publish-release.ps1 -DryRun` 现场复跑、自定义源更新下载真机 |

## 1.0.342 验收与发布记录（12-19 傍晚 · 详情统一第一批（五源）/ 设置页重组 A 包 / 下载状态修复）

> 三条分支并行：码匠 `feat/detail-unify-1`（公共组件 `DetailInfoHeader`/`DetailActionBar`/`DetailMoreMenu`/`DetailTags`/`DetailLinks` + 绅士漫画 `61eb680`、hitomi `055526a`、nhentai `0e99ff8`、禁漫 `d312179`、哔咔 `c5936d4`，收尾 `dec000a`/`1ddec6e`/`54c885d`/`a1702e5`）；铁匠 `feat/settings-restructure-a`（`d1e9efe`/`62a79a7`/`8cc7b85`）与 `fix/download-state-labels`（`115aa8f`/`c829b96`）。巡检对全部提交多轮复核均「可合并，无必须修」。
> 合并 main：`bf9cb80`（详情）→ `1a26a47`（设置 A 包；4 份 strings 末尾 key 冲突按保留双方解决）→ `6823fe2`（下载状态）；版本 1.0.342 / 10342。集成 spotless 通过；app 130 suites / 833 tests、core:common 32 / 318、core:data 21 / 215，0 失败。
> 质检 1.0.342（`out/qa-1.0.342/REPORT.md`）**可发布**，无必须修项。哔咔详情与哔咔多话本暂停因需登录记为 BLOCKED（未验）。
> 发布：`v1.0.342`（12-19 16:30 CST 新仓 Latest，非草稿非预览；唯一附件 `HentaiWorld-1.0.342-10342.apk` 13,577,800 字节，sha256 `abe9b7937a02256c3dd7acf5f28e613d9af50568d3dc62da1275f5647090c918`，digest / 下载回读重算与本地一致；正文 `SHA256:` / `BUILD_TIME: 1797666266` / `COMMIT: 6823fe2`；旧仓仍 v1.0.236；notes `out/release-notes-1.0.342.md`）。

| 项 | 状态 | 实测/证据 |
|---|---|---|
| 详情统一第一批（绅士漫画/hitomi/nhentai/禁漫/哔咔；码匠） | ✅ 已发（哔咔详情未验，BLOCKED） | 质检（emulator-5554）：绅士漫画/hitomi/nhentai/禁漫 四源顶栏「作品详情」+ ⋮、信息头齐全（封面/标题/作者或上传者/元信息/编号+复制/时间，无时间数据不占行）；操作行 下载/收藏/开始阅读 宽 238/239/477px = 1:1:2，开始阅读为实心主色；编号短按复制 Snackbar（415133、JM1325035）；⋮ 与长按标题菜单一致（复制标题/编号/[复制作品链接]/分享作品/使用标题跨源搜索；绅士漫画/hitomi/nhentai 有链接，禁漫无链接）；「使用标题跨源搜索」→ 全部源结果页；hitomi 作者/标签→hitomi 搜索、nhentai 标签→nhentai 搜索、禁漫长按标签→禁漫搜索；nhentai 预览网格、hitomi 相关推荐、禁漫 描述→标签→评论(349)→章节 顺序保持；English / 繁中（台灣）文案通过。哔咔需登录，详情相关全部 BLOCKED |
| 设置页重组 A 包（铁匠） | ✅ 已发 | 质检：首页 5 组 12 条顺序正确（账号管理·已登录 0 个 / 内容来源·6 个来源 / 外观 / 阅读器 / 搜索与浏览 / 下载管理 / 存储空间 / 同步与备份 / 隐私与安全 / 高级设置 / 日志与诊断 / 关于·1.0.342），无一级检查更新、无空组；内容来源 6 源（E-Hentai→EhScreen，其余 5 源「暂无设置」不可点）；EhScreen 无显示页数/阅读进度，搜索与浏览页有；阅读器页可进、裁剪边缘仅 1 处；同步与备份 WebDAV 卡/向导/更新前备份开关；高级设置含「使用 CI 快照更新」、无 WebDAV；关于页 3 行 → 更新页「当前版本 1.0.342 · 6823fe2」 |
| 下载状态修复（铁匠） | ✅ 已发（哔咔多话本暂停未验） | 质检（hitomi 159 页）：断网下点重新下载 → STATE 4 卡片可点「失败」（不再误报「CBZ 归档失败」）、失败 1；恢复后经 ⋮→重新下载完成 STATE 3、159 文件、卡片「159 页」；下载中 24/159 点暂停 → 立即「已暂停 · 49/159」、状态条 下载中 0/已暂停 1/失败 0、DB STATE 0、目录 49 个 webp 吻合；继续→56/159→完成；长按删除清空正常。哔咔多话本暂停分母 NOT TESTED（未登录） |
| 回归/升级 | ✅ | 质检：1.0.324→1.0.342 覆盖升级成功、`firstInstallTime` 保留；升级前后数据库与进度一致（PROGRESS 18/HISTORY 18/GALLERIES 46，progress.json 1313B/20 条）；冷启动 2135ms；E-Hentai 标签跨源回归通过（圣诞装→全部源，E 段 `female:christmas$` 两页 50 条，nhentai/htmanga/hitomi 同步出结果）；统一历史、收藏、下载页顶部、首页六源切换正常；logcat 34,381 行 FATAL/ANR/AndroidRuntime=0；测后 APK 哈希未变 |
| 观察（非阻断） | 记入 KNOWN-ISSUES | 失败卡片点一次「失败」文字不触发重试（走 ⋮→重新下载）；x=0 暂停卡片显示「未启动」而计数「已暂停 1」；下载中断网会逐页重试 4 分钟+ 仍不失败；长按标签菜单搜索项仍是原始语法；英文下源名「绅士漫画」保留中文；nhentai 时间行并入收藏数。未验：哔咔详情/多话本暂停、详情页按钮自身禁用·进度圈·失败态与收藏态、分享面板、剪贴板读回、编号长按、绅士漫画标签、禁漫作者点击、nhentai 链接真机打开、360dp/大字体、阅读器设置即时联动、搜索与浏览开关生效、CBZ 归档真实失败路径、弱网自然失败态 |

## 1.0.324 验收与发布记录（12-19 下午 · 录屏反馈：E-Hentai 标签跨源搜索 / E-Hentai 翻页 P1 / 搜索栏遮挡；TLS 提示）

> 触发：用户 12-19 13:09 录屏（53s，抽帧 `out/user-feedback-1219/`）反馈 E-Hentai 点标签后只能看 E-Hentai、切来源只变高亮、搜索栏贴顶裁字；新搜索页 E-Hentai「下一页加载失败」、其它源只出首屏。质检复现定位（`out/qa-search-issues-1219/REPORT.md`）：A 标签点击走旧单源 `GalleryListScreen`；B `SourceTabStrip` 在该页回退 `switchContentSource` 只改全局源；C E-Hentai `next` 数字 token 被当 URL（`http://4320968` 被明文策略拦截，1.0.303 已有）；nhentai 自动翻页正常（到 13 页），hitomi 8s 超时重试可加载。另用户 12:56 检查更新报 `SSLHandshakeException: connection closed`（系其 VPN/网络拦截 `api.github.com`，非发布包问题），顺手改错误提示。
> 修复：铁匠 `fix/search-next-tagmap`（`f28c9b1` E-Hentai 翻页 `next=` 拼回原查询 URL；`01c7dd1` QueryMapping 清洗 E-Hentai 标签语法跨源映射 + 补 4 个命名空间）；码匠 `fix/eh-tag-unified-search`（`55c27e8` E-Hentai 详情标签/长按搜索进 `SourceResearchScreen` 全部源 + `displayQuery` 干净标题；`GalleryListScreen` 去来源条；`SearchBarScreen` 非 pager 浮层补状态栏 inset）与 `fix/update-tls-error`（`e001de7` `CONNECTION_INTERRUPTED` 分类 + UPDATE 文案 + UNKNOWN 去重行）。巡检三笔复核均「可合并，无必须修」。
> 合并 main：`9d715c2`（TLS）→ `f41f068`（翻页/映射）→ `50965f7`（标签搜索/inset）。集成：spotless 通过；app 126 suites / 815 tests、core:common 32 suites / 318 tests 全过（KSP 曾偶发一次 `ExceptionInInitializerError`，重跑通过）。
> 质检 1.0.324（`out/qa-1.0.324/REPORT.md`）**可发布**，无必须修项：录屏四核心问题实测通过（全部源 E-Hentai 段 25→50→75 两页成功；切 nhentai/绅士漫画/哔咔关键词重搜+降级提示、hitomi 命名空间直搜；E-Hentai 单源带语言筛选 25→50→75 且筛选保持；GalleryListScreen 搜索框 `[42,74][1038,200]` 不裁字、无来源条；下载/历史/收藏/hitomi 列表顶部正常）；升级 1.0.316→1.0.324 保数据；冷启动 1962ms；logcat 13,434 行 FATAL/ANR/AndroidRuntime=0。
> 发布：`v1.0.324`（12-19 14:52 CST 新仓 Latest，非草稿非预览；唯一附件 13,537,056 字节，digest/下载重算与本地 sha256 一致；正文 `SHA256:` / `BUILD_TIME: 1797660556` / `COMMIT: 50965f7`；旧仓仍 v1.0.236；notes `out/release-notes-1.0.324.md`）。

| 项 | 状态 | 实测/证据 |
|---|---|---|
| E-Hentai 标签跨源（码匠 + 铁匠） | ✅ 已发 | 质检：点「原作：蔚蓝档案」→「搜「blue archive」· 全部源」，不露 `parody:`/引号/`$`；E-Hentai 段精确结果 25→50→75（`next=4347292`/`4287034` 两页成功）；切 nhentai「不支持 parody: 过滤，已按关键词「blue archive」搜索」、绅士漫画降级提示（重试后 24 条）、哔咔降级提示 + 登录提示、hitomi 保留命名空间直搜（重新加载后 25 条）；长按标签「搜索」同一入口、其余长按项正常；返回详情/首页正常、切源未改默认源 |
| E-Hentai 搜索翻页 P1（铁匠） | ✅ 已发 | 质检：新搜索页 E-Hentai 单源带语言筛选 `language:chinese love` 25→50→75，两页 URL 均保留 `f_search` 与 `next=`；全部源 E 段 25→50→75；nhentai 单源带同筛选自动加载正常 |
| 搜索栏遮挡 / 旧单源列表（码匠） | ✅ 已发 | 质检：GalleryListScreen（分类 NON-H 入口）搜索框 `[42,74][1038,200]`（1.0.316 同入口 `[42,42][1038,168]`），状态栏下完整显示不裁字；页面上无多源来源条；下载页搜索框同为 y=74，统一历史/统一收藏/hitomi 列表顶部无重叠、无双倍空白 |
| TLS 更新提示（码匠） | ✅ 已发（分类单测） | 更新页显示「当前版本 1.0.324 · 50965f7」；点检查更新遇限流提示；真实 TLS 握手中断路径未复现（NOT TESTED），单测覆盖 TLS 中断/证书不误判/UPDATE 文案/UNKNOWN 无重复行 |
| 回归/升级 | ✅ | 1.0.324 质检：1.0.316→1.0.324 升级成功、`firstInstallTime` 保留；`eh.db`（v27/ok、PROGRESS 17/HISTORY 17/DOWNLOADS 0/LOCAL_FAVORITES 0/GALLERIES 45、dump md5 `5993dc7d…`）与 `progress.json`（1252B/`71baa4d0…`/19 条）升级前后完全一致；冷启动 1962ms；E-Hentai 详情→阅读器 1/24、六源切源、下载空态正常；logcat 13,434 行 FATAL/ANR/AndroidRuntime=0 |
| 观察（非阻断） | 记入 KNOWN-ISSUES | 全部源 E 段到 75 条后质检未见「继续加载」控件（代码有该按钮，待复看）；hitomi/绅士漫画在全部源里偶发 8s 超时（重试成功）；hitomi 单源标签结果标题观感/长按菜单原文语法未细验；更新检查被限流；未验：真实 TLS 中断路径、更新页「已是最新/发现新版本」、全部源 E 段 >75 继续加载、禁漫 chip、360dp/大字体、编辑返回后标题、长按菜单复制等动作执行 |

## 1.0.316 验收与发布记录（12-19 凌晨 · #27 多选底部工具栏与删除范围 / #26 卡片「更多」菜单 / 下载 P3；含 BUG-314-01 热修）

> 12-18 清单收尾批次：码匠 `fix/ops-batch7-downloads-actions`（`786c262` + 巡检 4 条低风险修正 `35d3704`）落地 #27/#26 与下载 P3（OBS-310-01/02/03）。巡检复审 `786c262` 可合并（8 条低风险，4 条并入 `35d3704`）→ 复核 `35d3704`「可接受，无需再修」；合并 main `f4aba1c`（1.0.314 候选；spotless 通过，app 124 suites / 806 tests、core:common 32 / 316）。
> 质检 1.0.314（`out/qa-1.0.314/REPORT.md`）**需修**：BUG-314-01（P2）——取消勾选「同时删除本地文件」确认删除后，提示「已删除 1 本」、DB 记录已删，但当前页列表与计数不刷新（2/2 复现；根因 `invalidateKey = !invalidateKey` 同帧两次取反抵消）。码匠分支 `fix/download-refresh-version` `bd6bcb5` 改为单调递增 `refreshVersion` + `DownloadRefreshVersionTest` 1 条；巡检复核可合并；合并 main `e6b05e6`（版本 1.0.316 / 10316）。集成：spotless 通过、app 125 suites / 807 tests、core:common 32 / 316 全过（04:54）。
> 质检 1.0.316 定向复测（`out/qa-1.0.316/REPORT.md`）**可发布**：BUG-314-01 原路径连续 6 次删除（含不删本地文件 4→3→2、2→1、1→0 空态）列表/计数均即时刷新；默认删本地文件、清除阅读进度、下载中筛选下暂停移出、多选开始/暂停刷新回归通过；1.0.314→1.0.316 升级保数据一致；冷启动 1536ms；logcat 24,280 行 FATAL/ANR/E/AndroidRuntime=0。
> 发布：`v1.0.316`（12-19 05:10 CST 新仓 Latest，非草稿非预览；唯一附件 13,519,636 字节，digest/下载重算与本地 sha256 一致；正文 `SHA256:` / `BUILD_TIME: 1797627161` / `COMMIT: e6b05e6`；旧仓仍 v1.0.236；notes `out/release-notes-1.0.316.md`）。

| 项 | 状态 | 实测/证据 |
|---|---|---|
| #27 多选底部工具栏 + 删除范围（码匠） | ✅ 已发 | 质检 1.0.314 实测：进入/退出多选、顶栏「已选 N 本」「全选/取消全选」（只选当前可见项）、底栏 开始/暂停/导出/移动/删除 顺序与 48dp 点击区、按钮可用性随选中状态变化、下载中两条删除（记录/目录移除、Kirlia 进度保留、即时刷新）、清进度只清选中书、删空立即空态、多选状态点状态 chip 退出——通过；取消勾选删本地文件后的刷新经 1.0.316 复测 6 次通过；360dp/大字体、导出/移动实际执行未验 |
| #26 下载卡片「更多」菜单（码匠） | ✅ 已发 | 质检 1.0.314 实测：列表 ⋮ 点击区 48dp、已完成菜单六项 / 失败暂停四项、查看详情→正确详情、继续阅读→1/50、重新下载（取消无变化，确认后清页面、断网失败、恢复后完成 50 页）、移动标签弹窗、点已完成卡片读并写进度、点下载中卡片进详情不触发下载——通过；网格 ⋮、下载中/等待中 ⋮、导出 CBZ 实际执行、删除弹窗取消、确认后立即返回/旋屏未验 |
| 下载页 P3（码匠） | ✅ 已发 | 实测：OBS-310-01 搜索词清空后返回列表与计数恢复一致；OBS-310-02「下载中」筛选下暂停即时移出、计数与空态正确；OBS-310-03 搜索框聚焦输入后右上箭头收起并提交——通过；搜索 Enter 提交未单独验 |
| BUG-314-01 刷新修复（码匠 `bd6bcb5`） | ✅ 已发 | 质检 1.0.316：取消勾选「同时删除本地文件」连续删除 4→3、3→2、2→1、1→0 均立即刷新并出现空态；DB 记录删除、目录按勾选保留/删除；默认删本地文件与勾选清除进度组合正常（PROGRESS 18→17，仅清选中书） |
| 回归/升级 | ✅ | 1.0.314 质检：升级 1.0.303→1.0.314 数据一致、冷启动 1900ms（复测 1242ms）、全程无崩溃/ANR；1.0.316：升级 1.0.314→1.0.316 `eh.db`（v27/ok、PROGRESS 17/HISTORY 11/DOWNLOADS 0/LOCAL_FAVORITES 0/GALLERIES 39、dump md5 `57df74f2…`）与 `progress.json`（1252B/`71baa4d0…`/19 条）一致、冷启动 1536ms、logcat 24,280 行 FATAL/ANR=0；#28 统一历史、#9 E 站列表、阅读器深色栏等抽查通过 |
| 观察（非阻断） | 记入 KNOWN-ISSUES | 重新下载失败时卡片显示「CBZ 归档失败」；暂停后卡片「未启动」而计数「已暂停」；搜索状态下按返回需两次退出搜索（同 1.0.310）；禁漫旧空标题 P4；标签 `label:` 建议 token、标题行 48dp 撑高等残余低风险 |

## 1.0.310 验收与发布记录（12-19 凌晨 · #28 统一历史重做 / #24 下载状态筛选条 / #9 卡片信息规则）

> 12-18 清单批次续作（B2/B3）：铁匠 `feat/unified-history-redo`（`86abb9a` + 返修 `3b3b10b`，#28）；码匠 `fix/ops-batch6-downloads-cards`（`f346745` + 巡检 M1 返修 `f898524`，#24/#9）。巡检两轮复审：`86abb9a` 可合并（低风险 8）；`f346745` 需修 1 个必须修（M1：E 站列表卡片去固定高度后封面按整行宽撑开、文字列被挤成 0 宽）→ 修后 `3b3b10b`/`f898524` 复核「可接受，无必须修」。合并 main `59e217d` → `0ef317b`（4 份 strings 新 key 冲突，双方保留；XML 校验通过，仅既有 `nhentai_favorites` 重复）。
> 集成：spotlessCheck 通过；app 123 suites / 800 tests、core:common 32 / 316 全过（02:50）。质检 1.0.310 验收（`out/qa-1.0.310/REPORT.md`）**可发布**，无必须修项；升级 1.0.303→1.0.310 `eh.db`/`progress.json` 完全一致，冷启动 1419ms，logcat 28,299 行 FATAL/ANR/AndroidRuntime=0。
> 发布：`v1.0.310`（12-19 03:18 CST 新仓 Latest，非草稿非预览；唯一附件 13,496,672 字节，digest/下载重算与本地 sha256 一致；正文 `SHA256:` / `BUILD_TIME: 1797619702` / `COMMIT: 0ef317b`；旧仓仍 v1.0.236；notes `out/release-notes-1.0.310.md`）。

| 项 | 状态 | 实测/证据 |
|---|---|---|
| #28 统一历史重做（铁匠） | ✅ 已发 | 质检实测：时间分组/格式、来源单选不改首页源、行内来源·时间·进度与「继续阅读」落页 2/3、搜索去抖与来源叠加、只清 hitomi（HISTORY 27→19，其它源保留）、清空全部→0 且进度/收藏/下载/搜索历史不变、hitomi/htmanga 不回填、空态——通过；已读完「重读」、多话本「第 n 话 · x/y」、返回保留展开态、清空期间禁用、只剩单源时禁用清空全部未实测 |
| #24 下载状态筛选条（码匠） | ✅ 已发 | 实测：六枚计数与 0 计数显示、逐个过滤、搜索+状态叠加三态空态（没有找到相关下载/当前条件下没有下载/清除筛选/清空搜索）、多选退出、外部重进回全部、删空立即空态——通过；等待中/失败多数据、加载中不闪、页内返回保留、顶栏收起跟随、标签/作者叠加未测 |
| #9 卡片信息规则 + M1 修复（码匠） | ✅ 已发 | 实测：E 站列表封面 120×180dp、标题/作者/评分/页数完整、卡片随信息收缩；nhentai/hitomi/htmanga 单本与合集页数本地化、无 0P；下载卡无空星/空作者——抽样通过；E 搜索/收藏/历史列表、E 网格角标/心形、JM、搜索结果卡、nhentai 进度条、统一收藏行单位、大字体/360dp 未验；#9 进度/读完/下载角标仅 E+nhentai（其余源仅统一页数/单位，留后续） |
| 回归 | ✅ | 阅读器默认浅色+黑画布仍为深色 chrome+浅色图标（像素 `(28,25,30)`，可读）；统一历史封面真实出图；下载删空立即空态；logcat 0 FATAL/ANR |
| P3/P4 观察（非阻断） | 记入 KNOWN-ISSUES | 下载页搜索词清空未提交后返回列表仍按旧词过滤；「下载中」筛选下暂停任务后卡片不即时移出（计数已更新）；下载搜索全屏编辑页 ENTER/箭头提交需先聚焦；禁漫历史旧空条目 |

## 1.0.303 验收与发布记录（12-19 凌晨 · 12-18 清单批次）

> 触发：用户 12-18 上午整理 32 条问题清单「你们全力改」、12:25「现在放代办，晚上干」。18:00 开工；皮匠 3 份规范（`docs/design/UX-REVIEW-1218.md`、`docs/design/THEME-SKIN-1218.md`、`docs/SIX-SOURCE-CONSISTENCY.md`），码匠/铁匠分批实现，巡检逐笔复审，质检 1.0.267 / 1.0.299 / 1.0.303 三轮模拟器验收（均 emulator-5554，x86_64/Android 14，1080×2400@420dpi）。
> 关键提交：`8e1ae15`（主题 Phase 0 核心）→ `03751ea`（主题 UI 收尾）→ `5165f10`（阅读器所有者栈）→ `31c3db7`（阅读器 chrome 随画布）→ `73aa743`（统一历史封面）；main 已推 `origin/main`。
> 质检：1.0.267（`out/qa-1.0.267/REPORT.md`）「需修」BUG-267-01 → 修复；1.0.299（`out/qa-1.0.299/REPORT.md`）「需修」DEF-299-01（P1 阅读器状态栏图标白叠浅灰顶栏）/ DEF-299-02（P2 统一历史缺封面）→ 修复；1.0.303 定向复验（`out/qa-1.0.303/REPORT.md`）**可发布**：两项均修复、无新增必须修项、升级 1.0.299→1.0.303 `eh.db`/`progress.json` 完全一致、logcat 20,167 行 FATAL/ANR=0。
> 发布：`v1.0.303`（12-19 01:42 CST 新仓 Latest，非草稿非预览；唯一附件 13,457,028 字节，digest / 下载重算与本地 sha256 一致；正文 `SHA256:` / `BUILD_TIME: 1797614059` / `COMMIT: 73aa743`；旧仓仍 v1.0.236；notes `out/release-notes-1.0.303.md`）。集成检查：spotlessCheck 通过、app 120 suites / 780 tests、core:common 32 / 316 全过。

| 项 | 状态 | 实测/证据 |
|---|---|---|
| 批次一（重读起页、跳对源、下载暂停/多选 site+gid、空态区分、菜单顺序对调） | ✅ 已发 | 1.0.267 验收通过；1.0.299 回归起点三态 PASS |
| 六项数据/进度/更新修复（重置进度、原子写盘、WebDAV 同源、收藏 site 隔离、镜像节流、更新退避/403 文案） | ✅ 已发 | 1.0.267 验收；单测覆盖 |
| 绅士漫画合集页数「N 话 · XP」不显 0P | ✅ 已发 | 1.0.267 验收；1.0.303 未重跑（1.0.267 已验） |
| 搜索状态机 + 搜索页布局 + 本地/全站历史作用域（数据层） | ✅ 已发 | 1.0.299 实测布局/提交/清空保焦点；「E 段失败不铺旧卡」未再复现；改词编辑、分页重试等细项未验；历史 UI 开关未接 |
| 错误提示分类 + 本地化（`ErrorMapping`、`ErrorNotice`、`LocalizedErrorNotice`） | ✅ 已发 | 1.0.299 离线错误 UI 实测（主文案本地化/详情折叠/重试恢复）；其它源/详情/阅读器错误未逐一验；少量页面未接 |
| 顶栏两级收放 + 刷新复位 | ✅ 已发 | 1.0.299 实测上滑 16dp 两级同回；中间过渡、强制展开、小屏/横屏未全验 |
| 主题/换肤 Phase 0 + 阅读器 chrome/系统栏（含所有者栈） | ✅ 已发 | 1.0.299 外观页/皮肤卡/纯黑/重启保持 PASS；1.0.303 复验默认/纸风/纯黑、白/黑画布图标全部可读；快速连点、转屏、换章运行时未验；设置面板内改画布需重开 |
| #6 右下菜单辨识度 | ✅ 已发 | 1.0.299 顺序/分组底色/组间 8dp PASS；首次标签、长按、禁用、多列大字体未验 |
| 统一历史/收藏跨源页 + 封面修复 | ✅ 已发 | 1.0.299 跨源/筛选/跳转/返回保持/删空刷新 PASS；1.0.303 复验 nhentai/禁漫/hitomi（新旧行）/绅士漫画封面全出，断网重进不崩；哔咔仍占位 |
| BUG-267-01 下载删空不刷新 | ✅ 已发 | 1.0.267 复现 → 1.0.299 删空 +0.6s 立即「还没有下载」PASS |
| 32 条清单其余项（#16–#19、#20、#22–#24、#26–#32、设置重组、主题 Phase 1/2） | ⏳ 下一批 | 见 `docs/SIX-SOURCE-CONSISTENCY.md`、`docs/KNOWN-ISSUES.md` |

## 1.0.247 验收与发布记录（12-18 凌晨 · UI 展示层四项 #18–#21）

> 触发：用户 12-17 晚先让皮匠「再看看 UI 能不能优化」，随后要求理清工作目录并让团队开工。皮匠 5 条（`docs/design/UX-AUDIT.md` §6 编为 #18–#22）；#22 设置分组需所有者确认、本轮不做。main `1d5d00b` = `844b40d`（UX-AUDIT）+ 码匠 `feat/hentaiworld-ui-polish`（`6228e72` + 巡检意见修正 `b2c04eb`）合并；巡检初审「需修改」（离线无网起点去首页返回栈等）→ 修正后增量复审「可合并」。
> 构建备注：工作树对调后 CMake FetchContent 绝对路径缓存失效，重新 git clone `xz` 等依赖；首次构建失败（直连 GitHub 被 reset），带 `HTTPS_PROXY=http://127.0.0.1:7890` 重跑 `BUILD SUCCESSFUL in 9m 17s`。

| 项 | 状态 | 实测 |
|---|---|---|
| #18 更新说明 Markdown（`ReleaseNotesMarkdown.kt`） | ✅ 渲染器实测；⚠️ 真实发布对顺延下一版 | 共用解析渲染（`##`/`###` 小节、嵌套有序/无序列表、`**粗体**`、行内代码、首标题去重）；`ReleaseNotesMarkdownTest` 11 条通过。质检在 1.0.247 上临时自定义 `update_repo` 拉第三方 release 辅助实测：标题/粗体/列表/行内代码正常、无 `##`/`**`/反引号、无横向溢出，测后偏好已恢复。**1.0.242 是旧客户端，看 1.0.247 说明原样是预期；1.0.247 查自己只能得「已是最新版本」——1.0.247 自身说明的真实渲染留待下一版发布后由 1.0.247 实测**；关于页更新弹窗渲染 NOT TESTED（当前无法触发）。`[文字](URL)` 暂按原文显示（未支持） |
| #19 全源结果页 7 筛选/文案/重试 ≥48dp | ✅ | 质检全源搜 `1363528`：副标题「六个源一起搜，按源分段」，7 枚全名 chip（横滑可见哔咔/禁漫）；点「禁漫」只剩「禁漫 1 条」卡片「眼中青梅，忽已亭亭」，点「全部源」恢复六段且已取结果仍在；单源只显该源，提示「换到支持这条查询的源再试」；坏代理造真实失败态，三处重试实测 126px=48dp@420dpi，点后变「搜索中…」并禁用 |
| #20 下载空态 +「去首页」+ i18n | ✅ | 标题「还没有下载」/正文「在作品详情页点「下载」，进度会显示在这里。」/「去首页」48dp；常规入口回主页面、返回退出不回空态；**飞行模式冷启动（下载页为 NavHost 起点）** → 点去首页到六源主页面 → 返回离开应用不回下载页；英文/繁中/繁港文案与 4 语资源一致；离线二次 `am start` 仍落下载页（符合无网起点设计） |
| #21 搜索栏占位 | ✅ | 绅士漫画/nhentai/E-Hentai 首页折叠态均「搜索 / 链接 / ID」，搜索页输入提示相同；历史页「历史」、下载页「下载 - 全部」占位不变；英文「Search / link / ID」、繁中/繁港「搜尋 / 連結 / ID」；禁漫列表顶栏恢复「禁漫 · 查询词」 |
| 单测 / 审查 | ✅ | app 615 单测（89 suites）0 失败、`spotlessCheck` 通过；巡检静态审查（初审需修改 → 修正 → 增量复审可合并，无新增问题） |
| 候选包与升级 | ✅ 已发布 | `out/HentaiWorld-1.0.247-10247.apk`：13,214,876 字节，sha256 `504bf8b8cb4bfa55526382b3c3de0087dc69276188820eaa9e0262921683adab`；version 1.0.247/10247；证书 `a35077ad…a7de` 同前；`COMMIT_SHA=1d5d00b`、`COMMIT_TIME=1797524031`、`SNAPSHOT=false`；arm64 记录 10,584,010 字节 sha256 `bfe25c85…94b1`。质检 1.0.242→1.0.247 升级成功，`progress.json` MD5 `68b79c64…`、`eh.db` v27/integrity ok/97 行/iterdump MD5 `f55b0a45…` 不变（FTS 内部行增长非业务数据）；冷启动 1295ms；无 FATAL/ANR |
| 发布与回读 | ✅ | 12-18 01:03 CST `gh release create v1.0.247 … --repo NanMuFengtai/HentaiWorld --target main --latest`；回读新仓 Latest=`v1.0.247`、tag→`1d5d00b`、附件 13,214,876 字节、digest 与本地一致、正文含三行与 `##` 标题；代理下载重算一致（重试 3 次，前两次代理 TLS 抖动/超时）；旧仓仍 Latest `v1.0.236` 冻结；notes `out/release-notes-1.0.247.md`、回读件 `out/verify-1.0.247/` |
| 更新链路回归（质检） | ✅ | 降级装 1.0.242 → 更新页看到 1.0.247（旧客户端展示说明为 Markdown 原文，属旧代码）→ 下载缓存 13,214,876 字节 sha256 一致 → 系统安装器 → 1.0.247 启动；数据前后一致、无 FATAL/ANR |
| 未验/遗留 | ⚠️ | 真机 arm64；360dp 窄屏；有下载记录时列表样式；关于页更新弹窗渲染；本版说明在 1.0.247 客户端的真实渲染（下一版发布后验）；其它语种（de/es/fr/ja/ko/th/nb/tr）下载空态旧正文回退；#22 设置分组/合并更新入口（需所有者确认）；`SourceResearchViewModel.applyFilter` 无调用分支；**更新检查 403**（GitHub 匿名 API 60 次/小时/IP，用户 12-17 反馈）：建议查更新改为先查新仓、失败或无发布再回退旧仓（每次 1 次请求）+ 403 显示限流提示，待所有者确认后实施 |

## 1.0.242 验收与发布记录（12-17 晚 · 旧群遗留修复；新仓发布并实测新仓优先更新）

> 触发：用户 16:44 要求把旧群遗留并入今晚。main `c885581` = 1.0.236 + 铁匠 htmanga 修复（c7e1e98 + 0c930f0）+ 码匠 JM 搜索修复（2727ca8），合入用两个 merge commit（459d33c、c885581）；巡检审查两分支均「可合并」。

| 项 | 状态 | 实测 |
|---|---|---|
| 绅士漫画解析（`c7e1e98`） | ✅ | 图片文件名放宽（`220260731_001.jpg`/`01_1.webp`/`001_00000001.webp` 等），仍只认 `/data/<数字>/<数字>/`，占位图不混入；合集本按详情页章节顺序取各话 `photos-item-aid-<章节>.html`，404191 实抓 6 话 239+81+96+84+222+118=840 与详情 P 数合计一致。质检真网：详情「840P · 合集」→ 阅读器首图正常、1/840→4/840 翻页正常，退出写 `progress.json htmanga:404191 page:3 total:840`；单本 412032 详情 50P、1/50→2/50、写 `page:1 total:50` |
| 列表重复 key 闪退（`0c930f0`） | ✅ | `mergeHtmangaPage` 分页追加按 id 去重（保留首次出现，reload 整页替换）；质检列表连续下滑 28 次加载到 page 12（68 个不同标题）无重复 key / FATAL |
| 禁漫编号搜索三连（`2727ca8`） | ✅ | 质检真网：全源 `1363528` 禁漫分段出卡「眼中青梅，忽已亭亭」→ 详情 JM1363528（319 页 14 话）；目标禁漫提交 `1363528` 直达详情；`jm1363528` 在禁漫与 E-Hentai 目标下均直达 JM1363528；搜后点搜索栏回填关键词/目标/排序；从结果返回不落空白旧选源页；禁漫列表顶栏搜索条带出当前查询/目标/排序；E 站 `love`、nhentai `love`、禁漫 `NTR` 单源搜索正常 |
| 单测（合并后 main） | ✅ | `:app:testDebugUnitTest` 88 suites / 604 tests / 0 failures；`:core:common:testAndroidHostTest` 32 suites / 310 tests / 0 failures（12-17 19:40 合并后全量重跑，日志 `out/test-1.0.242.log`） |
| 候选包 | ✅ 已发布 | `out/HentaiWorld-1.0.242-10242.apk`：13,214,088 字节，sha256 `046e21fac463f1d54a3e57bd7c226381b4006f7d9d5533dff0b1b7fed6a5b2b5`；version 1.0.242 / 10242；证书 `a35077ad51bfde9184dce2a3af5722f3d254d313cfca515a9ee7a9cf9675a7de` 同前；`REPO_NAME=NanMuFengtai/HentaiWorld`、`COMMIT_SHA=c885581`、`COMMIT_TIME=1797505486`、`SNAPSHOT=false`；arm64 记录 `out/HentaiWorld-1.0.242-10242-arm64-v8a.apk`（10,583,478 字节，sha256 `4ff96ca169cbfdea71c2c1fee5d38e0c3389f99a6647d9a736d917e8cd0a45a9`，不发布） |
| 装机升级（质检 emulator-5554 x86_64 / Android 14） | ✅ 可发 | 1.0.236 → 1.0.242 `install -r` 成功；`progress.json` MD5 `95d3dc80…` 不变；`eh.db` 三文件 MD5 全同（v27、integrity ok、17 表、iterdump 一致）；冷启动 2825ms、关于页 `1.0.242 (c885581)`、logcat FATAL/ANR 0；证据 `out/qa-1.0.242/` |
| 发布与回读（只发新仓） | ✅ | 12-17 19:41 CST `gh release create v1.0.242 … --repo NanMuFengtai/HentaiWorld --target main --latest`；回读新仓 Latest=`v1.0.242`、tag→`c885581`、digest 与代理下载重算一致、正文三行齐；旧仓 Latest 仍 `v1.0.236`、无 `v1.0.242`；notes `out/release-notes-1.0.242.md`，回读件 `out/verify-1.0.242/` |
| 过渡路径实测（质检：1.0.236 → 检查更新 → 下载安装 1.0.242） | ✅ | 降级装官方 1.0.236（数据不变）→ 设置→检查更新 19:46:22 显示「新版本 HentaiWorld 1.0.242…」+ 完整更新说明（新仓 1.0.242 高于旧仓 1.0.236，新仓优先真实命中）→ 点下载并安装：`cache/update/update.apk` 13,214,088 字节 sha256 `046e21fa…b2b5` 一致 → FileProvider 拉起系统安装器「要更新此应用吗？」→ 安装成功「已安装应用。」→ 1.0.242 (c885581) 启动；安装前后 `progress.json` MD5 `68b79c64…`、`eh.db` v27/97 行/dump MD5 `f55b0a45…` 不变，logcat FATAL/ANR 0；证据 `out/qa-update-path-1.0.236/` |
| 已知观察/未验 | ⚠️ | 低：绅士漫画搜索列表里合集卡片显示 `0P`（点进详情正常 840P）；合集缺任一章节整本报错、逐话串行请求首开慢；未验：arm64 真机、合集跨章节/末页翻页与合集下载、412138 单独测、全源下 E 站分段成功路径与 hitomi 单源、哔咔登录态、限流 403/500、更新校验失败/断连/未知来源授权页 UI 等异常路径 |

> 巡检审查两分支记录的低风险/既有事项（另行排期）：`HtmangaListViewModel.reload()` 在 `loading=true` 时调 `fetch(0)` 被提前 return，首屏加载中切分类 chip 可能留下空列表且无重试（既有，中）；`SearchPageScreen` 写库协程里先 `popBackStack()` 再 `navigate` 的极低概率双弹；`SourceResearchViewModel` 专辑接口失败回退关键词且 0 条时 `retry()` 不再重拉；`0001363528`（10 字符）全源不走编号查询；`SearchPageMemory` 进程重启丢失；`HitomiListViewModel`/`PicacgListViewModel` 列表也是 `items + result.galleries` 未去重（同类重复 key 潜在风险）。

## 1.0.236 验收与发布记录（12-17 晚 · 仓库迁移过渡版：更新检查双源优先 HentaiWorld）

> 触发：用户 12-17 15:39 指示把项目目录改名 HentaiWorld、新建仓库 `NanMuFengtai/HentaiWorld` 并逐步迁移更新检查与发布（过渡版同时查新旧两仓、新仓优先）。实现 `8499b8f`（分支 `feat/hentaiworld-repo-migration`，合入 main 后 main 即该提交；9 文件 +526/−68，含新增 `DualRepoUpdateTest` 16 条）。迁移决策见 `docs/DECISIONS.md`。

| 项 | 状态 | 实测 |
|---|---|---|
| 仓库与目录迁移 | ✅ | 新仓 `NanMuFengtai/HentaiWorld` 公开，镜像旧仓 121 分支 + 32 标签，默认 main；本地 `D:\dev\EhViewerPro-main` 改名 `D:\dev\HentaiWorld` 并修复 worktree；origin=新仓、legacy=旧仓；两仓 main 推至 `8499b8f`；旧路径 junction 在成员 work_dir 改新路径后已撤 |
| 双源检查（`8499b8f`） | ✅ | `Updater.reposForSetting`：默认/新仓/旧仓值→双源，自定义→单源；`selectRelease`/`selectStableUpdate` 按版本号（旧式 tag 退构建时间）、同版本优先新仓、单仓失败/404 跳过、两仓全失败才抛错；`AppUpdater` 稳定通道同规则；下载白名单 `requirePublicApk(url, Collection)` 仅允许两仓；`update_repo` 键名保留；CI 快照通道未改 |
| 测试（强制重跑，质检） | ✅ | `:app:testDebugUnitTest --rerun-tasks` 85 suites / 588 tests / 0 failures / 0 errors / 0 skipped（DualRepoUpdateTest 16/0、GithubReleaseTest 4/0、StableUpdateTest 5/0、UpdaterPickTest 5/0、UpdaterSecurityTest 9/0）；`spotlessCheck --rerun-tasks` 通过（20 tasks executed） |
| 审查（巡检） | ✅ | 无阻断、可合并；新仓无签名 secret，推 main 只触发 CI/预览产物、不会自动发 Release；既有遗留另记：设置页下载路径未走白名单、`releases.yml` 正式发布正文缺三行、`publish-release.ps1` 旧式流程 |
| 候选包 | ✅ 已发布 | `out/HentaiWorld-1.0.236-10236.apk`：13,197,708 字节，sha256 `8175d915ad91ca40f8d1763e64f64e9e2b454a99fb3e0fa8a9ae3007eaf3436d`；version 1.0.236 / 10236；证书 `a35077ad51bfde9184dce2a3af5722f3d254d313cfca515a9ee7a9cf9675a7de`（同 1.0.232）；BuildConfig `REPO_NAME=NanMuFengtai/HentaiWorld`、`COMMIT_SHA=8499b8f`、`COMMIT_TIME=1797494980`、`SNAPSHOT=false`；arm64 件记录 `out/HentaiWorld-1.0.236-10236-arm64-v8a.apk`（10,567,098 字节，sha256 `ce69d64b66e12c8fbc13ffb47839ef6bf10ba1a54e472a38c8719145a6e9fb86`，不发布） |
| 装机验收（质检 `qa-20261206` x86_64 模拟器 / Android 14） | ✅ 可发 | 官方 1.0.232 重装基线后 `install -r` 升级 1.0.236 成功；`progress.json` 5 条 MD5 `95d3dc80…` 快照 A/B/C 一致；`eh.db` v27、integrity ok、94 行、逻辑 dump MD5 `96b23db2…` 一致（文件 MD5 变化仅 WAL checkpoint 32992→0）；冷启动 1873ms，首页→详情→返回→退出正常，全量 logcat FATAL/ANR 0；设置→检查更新显示「已是最新版本」「上次检查 18:07:20」（当时新仓 0 release，回退旧仓 v1.0.232 命中）；证据 `out/qa-upgrade-1.0.236/` |
| 双仓发布与回读 | ✅ | 12-17 18:51 CST 发 `v1.0.236` 到两仓（`--target main --latest`）；回读两仓 tag=`8499b8f`、Latest=`v1.0.236`、非草稿非预览、附件 13,197,708 字节、digest 与本地一致、正文含三行；两仓附件经代理下载重算 sha256 均一致；notes `out/release-notes-1.0.236.md`，回读件 `out/verify-1.0.236/` |
| 未验 | ⚠️ | arm64 真机；真实「新仓版本更高/新仓优先」路径（本版即最新，待下一版发布后实测）；限流/403/超时；更新下载安装全链路；启动/关于页自动检查通道；全量回归与阅读器深度场景 |

## 1.0.232 验收与发布记录（12-17 凌晨验 · 09:11 CST 已发布为 Latest · 分类页内容区横滑切源修复）

> 触发：用户 12-16 23:39 反馈「标签页不能左右滑动切换」；砖家要求修复、00:15 前报进展，暂不发布。
> 改动（`6552d66`）：`CategoryPageScreen` 内容区由单页改为 `HorizontalPager`（首页六源顺序 E-Hentai→nhentai→hitomi→绅士漫画→哔咔→禁漫），`rememberPagerState`；顶栏/返回/标题/tab 行固定不跟屏滑；选中 tab 取 `pagerState.currentPage` 并在 tab 行滚到可见；点 tab 用 `animateScrollToPage`；每源内容页 `CategorySitePage` 独立 `LazyColumn` + VM 缓存数据与滚动位；切源不改 `Settings.contentSource`、不压返回栈；标签点击/竖滑不变。`docs/design/CATEGORY-PAGE.md` 已修订（原「内容区不横滑」作废）。app 单测 572 条 0 失败、`spotlessCheck` 绿。

| 项 | 状态 | 实测 |
|---|---|---|
| 候选包 | 已发布为 GitHub Latest | `out/HentaiWorld-1.0.232-10232.apk`：13,197,704 字节，sha256 `e8cf9ced677520256e6e6035cd6326f2aab3b98e5d328e93410dd46c1c54fa0e`，证书 `a35077ad…a7de`；arm64 `out/HentaiWorld-1.0.232-10232-arm64-v8a.apk`（10,567,094 字节，sha256 `b8e3abe5fd705f34f4aec8e89e7327df508fe8c630750b313f121838db95292a`）；BuildConfig `COMMIT_SHA=6552d66` / `COMMIT_TIME=1797436022`。`v1.0.232` 唯一附件 `HentaiWorld-1.0.232-10232.apk`，GitHub digest、下载回读重算与本地候选包三处一致，非草稿非预览，说明正文含 `SHA256:`/`BUILD_TIME:`/`COMMIT:` 行，notes 存 `out/release-notes-1.0.232.md` |
| 1.0.228 失败对照（质检 5554 x86_64 模拟器） | ✅ 复现 | E-Hentai 分类页内容区横滑 3 次均不切源：标签上 `(838,566)→(150,566)`、空白左滑 `(1050,630)→(180,630)`、空白右滑 `(120,630)→(980,630)`；文本 md5 `436afd29…` 不变、无新请求；`228-fail-hswipe-ontag.png` 与对照图字节相同；竖滑正常（语言组移出、女性组出现）。证据 `out/qa228fail/SUMMARY-228-fail.md` |
| 安装/数据（1.0.232，质检 5554） | ✅ | 1.0.228 覆盖安装 → 1.0.232 / 10232；`progress.json` MD5 `95d3dc80…`、`eh.db` MD5 `61468a22…` 前后一致，v27 行数 `16/0/15/6` 不变 |
| 内容区横滑切源（核心） | ✅ | 标签起手左滑 `(838,566)→(130,566)` → nhentai（下划线变洋红）；空白右滑 `(150,1700)→(950,1700)` → 回 E-Hentai 且 md5/bounds 与起手一致。2 轮各 5 左+5 右：E-Hentai→nhentai→hitomi（空态页也可滑）→绅士漫画→哔咔→禁漫→…→E-Hentai，逐源 md5 与去程一致；顶栏「分类」bounds 恒 `(126,96)-(244,178)`、tab 行 y 恒 232..295（不跟屏滑）；选中 tab 同步可见（禁漫 `[947,232..1028,295]`、哔咔 `[782,232..863,295]`，tab 条自动滚出），下划线抽看正确 |
| 各源保位/不重请求 | ✅ | E 站上滑 2 屏（md5 `6889eb…`）、nhentai 上滑 1 次（md5 `c543bc…`），切走到禁漫再滑回：两源 md5/bounds 完全一致，直接显示原位旧内容、无骨架闪烁；logcat 整轮无 `EhRequest|SourceSearch|api/v2|NhentaiApi|Category|catalog` 请求行（本包分类加载无专用 log，代理日志未取；E 站随机标签未换批佐证未重载）；第 2 轮 10 次横滑后仍一致 |
| 竖滑/点按/详情返回 | ✅ | 标签上竖滑 `(838,566)→(838,160)` 只滚动不切源；点 tab 禁漫 `(987,263)`→禁漫、E-Hentai `(129,263)`→回 E 原位；E 站「黄前久美子」→ `f_search=character%3A"kumiko+oumae"` 首条 `(C103) [Renkyuu Ake (Sae)] Aisuru Kimochi no Tsutaekata … 23P` → 详情（Japanese / 80.84 MiB / 29 页）→ 返回结果 → 返回分类页原位；nhentai「blowjob」→ 首条 `番犬堕とし 73P` → 详情 `#706239`（40 页）→ 返回结果 → 返回分类页 md5 `c543bc…` 原位；分类页返回 1 次回内容页 |
| 不改首页源/返回栈 | ✅ | 分类页滑到禁漫后返回 1 次：内容页仍是 E-Hentai 胶囊 + 主页栏目，列表与进入前一致、`topResumedActivity=MainActivity`；再按返回 1 次退出到桌面（`NexusLauncherActivity`）；hitomi 空态页左右双向滑均能切相邻源 |
| 崩溃/未验 | ✅/⚠️ | 全程无 FATAL/OOM/ANR；**质检侧无拦截项，可发**。未验：arm64 真机、哔咔/nhentai 登录态、深色主题下横滑（本轮浅色）、厂商告警复核。证据 `out/qa232/`（`SUMMARY-232.md`、`232-*.png`、`ui-*.txt`） |

> 08:00 收口（12-17）：全量单测 app **572** + core:common **303** + core:data **215** = **1090 条 0 失败**，`spotlessCheck` 绿；1.0.232 候选包留在 `out\`（08:05 时未发布）；5554/5560 模拟器已关、Gradle/Kotlin daemon 已停、无残留 java/qemu/emulator 进程；今晚分支 `feat/category-page@dfbb0dc`、`feat/category-data@85ed99e` 已合入 main（当时 `8d564e1`）。
>
> **发布（12-17 09:11 CST）**：用户 09:07 指示「发布，以后做好就发」→ 码匠核对本地候选包 sha256 与内嵌 `BUILD_TIME/COMMIT` 后创建 `v1.0.232`（`--target main --latest`，只挂通用包），回读：Latest、非草稿非预览、digest `sha256:e8cf9ced…fa0e`、下载回读重算一致、正文三条机器可读行齐。线上由 1.0.228 升到 1.0.232；自更新用户从 1.0.228 可拉到本版。**新约定：验证通过（可发）即发布为 Latest，不再逐次等用户确认。** 发布时模拟器/daemon 保持关闭，未新开 5554/5560；真机仍未验。

## 1.0.219 上线与验证记录（12-16）

| 项 | 状态 | 实测 |
|---|---|---|
| 包与安装 | ✅ | `out/HentaiWorld-1.0.219-10219.apk` sha256 `f954ae08…e7c2`、arm64 `7d6cbd60…4130d`；质检 5554 从 1.0.186 覆盖安装 → 1.0.219 / 10219，数据 MD5 不变 |
| 基础回归 | ✅ | 质检 5554：S21 左缘无抽屉、S19 63/85/63、S05 点标签切源、S06 横滑切源、详情返回原位（同文本在屏内）、T1 1 次回主页再 1 次退出、四入口进+返回 MainActivity |
| 本页动作 OOM 回归 | ✅ | 随机等 20s `SUBTAB-REQ` 1 条（落地 2009-02-02 条目）、末页 16s 1 条（2007-05-11 `[NAGKO (Yuji)]`）、跳页选 2026-12-10 等 20s 1 条（落地 2026-12-10 23:18）；无 OOM |
| 下拉刷新 / 语言搜索 | ✅ | nhentai 下拉 `PULL-REFRESH: start/end elapsed=639ms`、`SUBTAB-REQ` 0→1；E 站日文 `f_search=language%3Ajapanese+love`；nhentai 中文 `language:chinese loves`；截图 `out/fab219/` |
| 弱网预加载（书虫 5560 复验，1.0.219 同一包） | ✅ | 限速 15KB/s（实测 96–98KB/s）：预热只跑 `1-20/176 budget=20` 一批、40s 内无第二批；首图 3 轮中位 **2.62s**，首原图中位 7.01s；正常网（1303–1569KB/s）放开到 budget=90 铺满 90 页 14.3s、首图 1.75s → 弱/正常 **1.50×**（与 12-14 基线同量级；本轮是 1.0.219 自身对照，不顶替旧代码 A/B）。无 FATAL/OOM/ANR（证据 `out/weak219*`，书虫 12-16 晚回报） |
| 未验 | ⚠️ | nhentai token 迁移（无旧键/无账号）、arm64 真机、哔咔账号、厂商复核（未上传、不认定误报） |
| 备注 | — | 1.0.219 在 5554 的验收通过，「可发」；质检脚本 S20/S07 两处假红（选点/时序问题）人工复测通过 |

## 1.0.228 已发布验收记录（12-16 晚 · 分类页；v1.0.228 Latest 23:21 CST）

> 需求：用户 12-16 10:11 要求把 PicaComic v4.2.11 的「分类」标签页搬进 HentaiWorld，入口放右下悬浮菜单。原 8 项不改，只加独立第 9 项「分类」；独立分类页默认当前源、顶部分源切换、分组标签自动换行、点标签进对应源结果、返回保留位置；小屏 9 项不裁切；先给图不自动发布。
> 规范 `docs/design/CATEGORY-PAGE.md`（21:xx 按质检实测修订：小屏 3 列×3 行）；数据对照 `docs/CATEGORY-SOURCES.md`；无需改库 `docs/CATEGORY-DATA.md`。

| 项 | 状态 | 实测 |
|---|---|---|
| 候选包 | ✅ 已发布 v1.0.228（Latest） | `out/HentaiWorld-1.0.228-10228.apk`：13,197,708 字节，sha256 `d93ef41c3c4faa2260d4a0ff5f9fdfb7006b1f13625bc00a681ec60464808fdb`，证书 `a35077ad…a7de`；arm64 `f431e4bf…0d02`（10,567,098 字节，仅本地，不随 Release 挂载以保通用包默认匹配）。质检 5554 结论：**没有拦截项，可发**；用户 23:19 指示码匠发布，23:21 CST 建 `v1.0.228` 并设为 Latest（附件 `HentaiWorld-1.0.228-10228.apk`，GitHub digest/下载回读 sha256 一致，正文含 SHA256/BUILD_TIME/COMMIT 行） |
| 单测 / 格式化 | ✅ | app 572 + core:common 303 + core:data 215 = **1090 条 0 失败**；`spotlessApply` 已跑；新增 CategoryCatalogTest 11 条、token 新路径 3 条等 |
| 菜单 9 项（1080×2400） | ✅ 质检 5554 | 单列 9 项顺序 历史/收藏/下载/设置/随机/刷新/跳页/末页/分类，最末项 `[933,2085][996,2148]`；安装前 1.0.219 基线 v27 行数 14/0/13/6、MD5 安装前后一致；版本 1.0.228/10228 |
| 菜单 9 项（720×1280@420） | ✅ 质检 5554 | debug 壳原两列 5+4 顶行进顶栏被压住；修复后正式包实测 **3 列×3 行**：右列 历史 `[573,671][636,734]`/收藏 `[573,818][636,881]`/下载 `[573,965][636,1028]`；中列 设置 `[447,671][510,734]`/随机 `[447,818][510,881]`/刷新 `[447,965][510,1028]`；左列 跳页 `[321,671][384,734]`/末页 `[321,818][384,881]`/分类 `[321,965][384,1028]`；最顶 671 > 顶栏底 465、最底 1028 < 导航条顶，无裁切遮挡；点历史→进历史页返回、刷新→1 条 `SUBTAB-REQ page=1 first=true`、分类→进分类页返回；深浅色收起/展开截图 `out/qa228/228-small-{light,dark}-{collapsed,expanded}.png`、`228-normal-*` |
| 分类页六源真实数据 | ✅ 质检 5554 | 独立页顶栏标题「分类」顶边 96 > 状态栏 63、无大面板/底栏；6 源 tab 可点/横滑、默认当前源 E-Hentai。E 站=语言 14 + 9 组（男/女/原作/角色/混合/画师/社团/Cosplayer/其他，每组 20，中文名）换行正常、可滚 3 屏到底；nhentai=语言 3 + 热门标签约 60、可滚到底；禁漫=5 组 42（成人A漫 10 分类 + 主題/角色扮演/特殊PLAY/其它）；绅士=4 组 18 标签全在屏内；哔咔未登录=横幅 + 静态 40 分类，点「重口地帶」进登录门页「哔咔需要登录…」无崩溃；hitomi=空态 + note「没有全局分类/标签目录」。深浅色截图 `out/qa228/228-cat-*-{light,dark}*.png` |
| 点标签进结果 / 返回保位（书虫 5560，候选包） | ✅ | nhentai 标签→`MODE_TAGGED` 列表（首条 InCha Shoujo… 36P）→详情→返回同项同位→分类页 nhentai 同滚动位（lolicon y342）→内容页；E 站标签 `female:hairy`→单源结果（首条 La Pomme Prisonniere… 91P）→详情→返回→分类页 E 原位；E 标签滚到 `魏丝·雪倪@y339` 点「轮奸」→0 命中空态→返回分类页同滚动位 y339；nhentai 语言「中文」→「语言 · 中文」列表；禁漫成人A漫「同人」→禁漫分类列表（`JM-LIST cat=同人`）→返回原位；全程 `topResumedActivity=MainActivity`、crash=0、无 FATAL/OOM |
| 已知边界（书虫发现，既有行为未改） | ⚠️ | ① `SourceResearchScreen` 从详情返回结果页会再请求一次（`LaunchedEffect(Unit)`，所有搜索页既有行为；列表内容/滚动位视觉不变，nhentai 列表与分类页本身不重请求）；② E 站冷门/改名标签可能 0 命中（`No hits found`→页面显示 `Nothing here yet`+重试，如实空态，不编造）；③ 哔咔未登录显示静态 40 分类，点进去到列表页出登录门；登录后的真实 `/categories` 与 40 项是否逐字一致未验 |
| 点标签进结果 / 返回保位（质检 5554，候选包） | ✅ | E 站 `单男主`→`male:"sole male"` 结果 25 条首条 `[Yurui MC (Gashihi)] "Hot"`；E 站 `Vinnegal`→`cosplayer:vinnegal` 0 命中空态、路由正确；E 站滚到社团组点标签→返回原位（社团 y339 等一致）；nhentai `netorare`→结果首条 `_Manpuku_Bitou_…` 41P、返回原位；nhentai `中文`→「语言 · 中文」首条 `[MaruMomo] TS YouCha Ore…`；禁漫「同人」→分类列表 `cat=同人` 首条 `第39號_故事/ツナかま` 返回原位；禁漫「御姐」→搜索列表 `JM-LIST src=search` 首条 `方源覺醒後宮系統…`；绅士 `Cosplay`→绅士列表 20 条 `King Angel - Mihara Pain Eater` 44P 返回原位；哔咔「重口地帶」→登录门页、返回原位 |
| 旧入口回归 / OOM / T1 / S19 | ✅ 质检 5554 | 原 8 项逐一点击：历史/收藏(空态)/下载/设置可进可回；随机 25 秒仅 1 条 `SUBTAB-REQ`、首条 2023-09-14 条目；刷新 1 条；跳页选 2026-12-10 后 25 秒仅 1 条、落地 `2026-12-10 23:18`；末页 25 秒仅 1 条、落地 2007-05-11 `[NAGKO (Yuji)] A-type`；全程无 OOM/FATAL。左缘无抽屉 S21 ✅；S19 顶栏 63/85/63 ✅；T1 ✅（订阅→1 次返回回主页仍在应用→再 1 次退出到桌面）；`qa-subtabs` T1–T7 整轮复跑全绿（`out/qa-subtabs/20261216-195841`）。质检已卸 debug 壳包；首轮 T1/T2 假红为残留 debug MainActivity 干扰，手工复测与整轮复跑均绿；冷启动首屏一次代理超时重点重试恢复，未崩溃 |
| 未验 | — | arm64 真机（无设备）；哔咔/nhentai 登录后的账号态分类与 token 迁移（无账号）；哔咔静态 40 项与登录后服务端 `/categories` 是否逐字一致；E 站标签库未下载时仅语言+note 的分支（本机已缓存未触发）；厂商复核（未上传、不认定误报）；排行/推荐本次未接（`docs/CATEGORY-SOURCES.md` §3） |

## 1.0.186 候选验收记录（12-16 凌晨 · 冻结未发布 · 质检 5554 用同一正式包复验 186b 全绿）

| 项 | 状态 | 实测 |
|---|---|---|
| 1.0.181 随机/末页（补验） | ❌ 拦发布 | 点随机/末页后 list 持续 Prepend（page 2→30），15–20s 后 `OutOfMemoryError`（堆 192MB）；PID 18979 / 20277 两次复现；日志 `D:\dev\EhViewerPro-smoke\out\181b-crash.log`、`181b-crashbuf.log` |
| 根因与修复 | ✅ 已修（`4c1147f`） | Refresh 结果不再暴露 `prev` 游标（`prevKeyAfterLoad`）；`PagingPrevKeyTest` 3 条；E 站 home 的正常首页刷新本就没有 prev，向下 next 不变 |
| 详情返回原位（181 补验） | ✅ | 1.0.181 上标题 `[Shiki (Haruto)] 太陽にはとどかない (Boukyaku Battery) [Digital]` 进详情返回后仍在屏内（bounds 下移 410px 为顶栏展开）；源/栏目 E-Hentai/主页；截图 `out/fab181b/181b-detail-back.png` |
| 左缘无抽屉（181 补验） | ✅ | 1.0.181：左缘 3 次 + 左下 1 次右滑，「关闭导航菜单」计数 0，焦点始终 MainActivity，源/栏目未变 |
| 横滑切源（181 补验） | ✅ | 1.0.181：左滑 hitomi→nhentai、右滑回 E-Hentai，内容随源变，焦点 MainActivity；截图 `181b-swipe-left/right.png` |
| 1.0.186 正式包哈希/安装 | ✅ | 质检 5554：sha256 `7039f954…0cc1`、13,148,432 字节一致；覆盖安装 1.0.181→1.0.186 / 10186，`progress.json` MD5 `95d3dc80…`、`eh.db` MD5 `6ca2c094…` 不变；签名 `a35077ad…a7de` |
| 1.0.186 随机（OOM 回归） | ✅ | 等 40 秒：`SUBTAB-REQ` 仅 1 条 `page=1 first=true` 后停止；首条落地 `[Kochuu] In Other Words (DREAM!ing) [Digital] \| demonwolf5 \| 2020-04-01 22:06`；无 FATAL/OOM；应用前台可操作（`out/screenshots-fab186/186-random.png`） |
| 1.0.186 末页（OOM 回归） | ✅ | 等 40 秒：`SUBTAB-REQ` 仅 1 条 `page=1 first=true`；首条 `[NAGKO (Yuji)] A-type \| Darknemo2000 \| 2007-05-11 09:58`；上滑一次正常，首条变 `2007-05-11 09:04 DiGiTAL CG`；无 OOM（`186-last.png`、`186-last-after-scroll.png`、`186-oom.log`） |
| 1.0.186 刷新回归 | ✅ | `SUBTAB-REQ` 8→9（+1），回到最新 `塩屋の魔王 \| 2026-12-15 14:33`；无崩溃 |
| 1.0.186 详情返回原位 | ✅ | 标题 `[Acid (芹山)] Just an ordinary day (SKET DANCE) [Digital]` 返回后仍在屏内（bounds `[294,668][1037,774]`→`[294,1078][1037,1184]`，顶栏展开整体下移）；源/栏目 E-Hentai/主页 |
| 1.0.186 左缘无抽屉 / 横滑切源 | ✅ | x=3→700 右滑 3 次 + 左下 y=2300 右滑 1 次无抽屉、焦点 MainActivity、源栏目未变；左滑 hitomi→nhentai、右滑回 E-Hentai（`186-left-edge.png`、`186-swipe-left/right.png`） |
| 1.0.186 两处检查更新 | ✅ | 设置→检查更新：当前版本 1.0.186 · 4c1147f / 构建时间 2026-12-16 00:47，点后显示已是最新版本；关于→检查更新：Snackbar 已是最新版本，没有 No compatible APK、不提示 1.0.176（`186-check-update-settings.png`、`186-check-update-about.png`） |
| 1.0.186b 菜单截图（同包重拍） | ✅ | 文件名带 186b、存 `out/screenshots-fab186b/`：浅色/深色收起+展开（1080×2400，单列 8 项）；小屏 720×1280@420dpi 两列 4+4（左列历史/收藏/下载/设置、右列随机/刷新/跳页/末页，bounds 与 181 一致），测完 reset 1080×2400/420 |
| 1.0.186b 八项逐一点击 | ✅ | 历史/收藏/下载/设置 各进+返回焦点 `MainActivity`、仍在内容页；随机 20s `SUBTAB-REQ` 1 条、落地 2025-10-13 条目；刷新 7→8 回最新 `(Rainbow Flavor Osaka 12) 2026-12-15 15:01`；末页 16s 1 条、落地 2007-05-11 `[NAGKO (Yuji)] A-type`；crash=0（`186b-*.png`） |
| 1.0.186b 跳页（选日期提交等 40 秒） | ✅ | 日历选 `2026-12-10` → 确定提交：`SUBTAB-REQ` 全程 **1 条**（`page=1 first=true`），t+4s～t+40s 不增；首条 `(C108) [KAIKOJI (CkA)] Hanamusubitsuki (Chou Kaguya-hime!) \| peppermint_grinder \| 2026-12-10 23:18`，次条 `2026-12-10 22:11` → 落在所选日期；crash=0、焦点 MainActivity、可滚动可开菜单（`186b-jump-picker/result/scrolled.png`） |
| 1.0.186b 向下跨页 + 回顶 | ✅ | 跳页落地后向下滑第一下追加 `page=2 first=false`（next）→ 共 2 条，列表增长（看到 2026-12-10 17:34 条目）；回顶 5 次 `SUBTAB-REQ` 仍为 2（delta 0，**无 prev 请求**），顶部内容不变；**回顶不会自动加载较新页，回最新需点刷新**（同轮刷新实测回到最新）；crash=0（`186b-paging-down.png`、`186b-paging-backtop.png`） |
| 1.0.186b T1 返回栈 | ✅ | 主页→订阅→返回 1 次：内容指纹回主页、焦点 MainActivity、仍在应用；再返回 1 次：UI dump 桌面（`12月16日周三`），`topResumedActivity=NexusLauncherActivity` 已退出（mCurrentFocus 输出滞后，判据用 topResumedActivity+UI dump） |
| 1.0.186b S19 顶栏 | ✅ | 首页胶囊顶边 63（状态栏底 63）/ 搜索页输入框顶边 85 / 返回后 63 |
| 结论 | ✅ | 质检 01:16 报**同包 186b 补测全部通过，无新增红项**；**冻结未发布**，等待用户/砖家确认。未验：arm64 真机（无设备）、哔咔（无账号）、厂商复核（未上传、不认定误报）；深色下列表/菜单点击未逐一重跑（只拍深色收起/展开） |

## 1.0.181 候选验收记录（12-15 深夜 · 未发布 · 质检 · 5554 · 正式包；**已作废：随机/末页 OOM**）

> 配套材料：报毒厂商复核材料（本地未提交）`docs/VENDOR-REVIEW-20261215.md`；1.0.181 同版拒装 / 正常新版可更新证据（区分单测·真实数据·系统实测）`docs/UPDATE-EVIDENCE-181.md`。

> 1.0.179（1fe4c51f）作废；1.0.181 = 相同 UI 代码 + `e5dcdd0`（AppUpdater 识别单通用包命名）。下列菜单条目在 1.0.179 候选（debug）上验证，1.0.181 正式包按相同 UI 代码复核。

| 项 | 状态 | 实测 |
|---|---|---|
| 右下菜单形态（172 样式） | ✅ | 8 个独立小粉色圆按钮，无底板、无面板、无压暗；截图 `out/screenshots-fab178/fabmenu-dark-expanded.png`、`fabmenu-light-expanded.png` |
| 正常屏单列 | ✅ | 1080×2400：历史 [933,1056] → 收藏 1203 → 下载 1350 → 设置 1497 → 随机 1644 → 刷新 1791 → 跳页 1938 → 末页 [2085,2148]，主按钮 (964,2284) |
| 小屏两列 | ✅ | 720×1280@420dpi：2 列 × 4 项，左列 x 426–489、右列 x 573–636，8 个全在屏内无裁切；截图 `out/screenshots-fab178/fabmenu-small-2col.png` |
| 八项点击（正常屏） | ✅ | 历史/收藏/下载/设置进+返回焦点 `MainActivity`；跳页弹日期选择器；刷新 `SUBTAB-REQ` 48→49；随机换 2025-09-25 一批；末页到 2007 旧条目；无崩溃 |
| 小屏点击 | ✅ | 左列历史可进可回；右列末页触发加载（`page=17/18`，E 站响应慢未在 18s 内落到旧条目，同一按钮在正常屏已验到 2007 条目） |
| 连点动效 | ✅ | 5 次快速点击后稳定 8 项；再点 0 项、再点 8 项；无残留/叠影/崩溃 |
| 左边缘/横滑/滚动常驻 | ✅ | 左边缘 x=3→700 无抽屉；横滑 site=hitomi→nh；滚三屏后主按钮仍在 [891,2211][1038,2358] 且可点 |
| 自更新安全 | ✅（单测） | `UpdaterSecurityTest` 9 条 + 全量 540 条 0 失败：缺摘要拒装、大小/哈希不符拒装、同版不算新、包名/版本/签名核验；真机下载拒装未单独验 |
| 整包正式包复验 | ✅ | 质检 5554 用正式包 `out/HentaiWorld-1.0.181-10181.apk`（sha256 `75fc8b83…da10`、13,148,428 字节、证书 `a35077ad…a7de`）：在 1.0.179 上覆盖安装 → 1.0.181 / 10181，`progress.json` MD5 `95d3dc80…`、`eh.db` MD5 `cb32f09b…` 不变；八项抽查、T1、切源 S05、S19（63/85/63）绿；两条检查更新路径均显示「已是最新版本」（无 No compatible APK、不提示 1.0.176）；截图 `out/screenshots-fab181/`；结论**可发**（未发布） |
| 181 上随机/末页内容变化 | ⚠️ | 1.0.181 上只看到请求发出与加载态（E 站慢）；内容变化在 1.0.177/179 同 UI 代码验过 |


## 1.0.176 验收记录（12-15 晚，质检 · 5554 · 本机候选包核对哈希）

| 项 | 状态 | 实测 |
|---|---|---|
| 哈希 + 覆盖安装 | ✅ | universal `d458be3f…64bdf`、arm64 `06a70c02…5f8f9` 与码匠给的一致；10175→10176，`progress.json` MD5 `95d3dc80…`、`eh.db` MD5 `30f62bb5…` 不变 |
| 全屏模糊已修 | ✅ | `out/blur176-a-restart.png`、`blur176-c-afterclose.png`、`blur176-d-settings.png`、`blur176-e-backapp.png` 清晰；根因 `MainActivity` 残留 drawer blur，`ba21600` 移除 |
| 右下菜单两组 | ✅ | `out/menu176b.png`：不透明浅粉卡片，前往（历史/收藏/下载/设置）+ 本页（随机/刷新/跳页/末页），背景不压暗不糊；按钮 ☰↔✕ |
| 左抽屉彻底移除 | ✅ | S21 左边缘/左下 4 次右滑拉不出抽屉，未误触切源 |
| T1 返回键 | ✅ | 订阅→1 次返回回主页且仍在应用→再 1 次才退出（指纹一致） |
| T2 详情返回 | ✅ | 栏目一致、原卡片仍在屏 |
| T3 横滑只切源 | ✅ | 栏目条 E 站→nhentai |
| T4 左边缘抽屉 | ✅ | 不再拉出（判据已按取消抽屉改写） |
| T5 两排常驻 | ✅ | 脚本滚三屏时跳过（列表不在顶部）；手工复验回顶有、滚三屏消失、回顶回来（`out/t5-176-*.png`） |
| T6 栏目位置独立 | ✅ | 切回顶部卡片一致 |
| T7 切回不重载 | ✅ | `SUBTAB-REQ` 44→44 |
| S19 顶栏 | ✅ | 胶囊 63 / 搜索框 85 / 返回后 63 |
| S20 四入口 | ✅ | 历史/收藏/下载/设置各自能进，返回回内容页、焦点 `MainActivity`、不退出 |
| S17 无「更多」 | ✅ | 菜单命中 历史/下载/设置/全部收藏 |
| 切源/横滑/详情返回 | ✅ | S05 E-Hentai→禁漫；S06 E-Hentai→nhentai；S07 详情返回原卡片在屏 |
| 合并页 S08–S10 | ✅ | 下载/历史/收藏 都能进能出 |
| 本页组 随机/刷新/跳页/末页 | ✅ | 随机 page=7/8；刷新 `SUBTAB-REQ` 143→144；跳页弹日期选择器；末页 page=11/12（2007 年旧条目）；均无崩溃 |
| 下拉刷新指示器 | ⚠️ | 请求触发，`isRefreshing=false` 写死，转圈未修 |
| 弱网预加载 | — | 本版未合（`feat/net-preload @ a4c17fd`），待 1.0.177 |
| arm64 真机 / 哔咔 / 报毒复核 | — | 无设备 / 无账号 / 待用户点头 |


## 1.0.172 验收记录（12-14 晚，用已发布包重跑，未复用 171）

| 项 | 状态 | 实测 |
|---|---|---|
| T1 返回键（新标准） | ✅ | 切「订阅」→ 1 次返回回主页且仍在应用 → 再 1 次退出（改造前 5 次） |
| T2 详情返回保三样 | ✅ | 栏目一致、原卡片仍在屏幕内 |
| T3 横滑只切源 | ✅ | E 站栏目条 → nhentai 栏目条 |
| T4 左边缘抽屉 | ✅ | 能拉出 |
| T5 两排常驻 | ✅ | 收起消失、回顶回来 |
| T6 栏目位置独立 | ✅ | 切回顶部卡片一致 |
| T7 切回不重载 | ✅ | `SUBTAB-REQ` 72 → 72 |
| S19 顶栏 | ✅ | 63 / 85 / 63 |
| 抽屉 / 换源 / 详情返回 | ✅ | 焦点均在 `MainActivity` |
| 下拉刷新 | 🟡 | 请求触发（+1 `SUBTAB-REQ`），指示器不转（`isRefreshing=false` 写死） |
| 游客 E 站收藏栏目 | ✅ | 空态「什么都没有找到」，不报错 |
| arm64 真机 | ⬜ | 无设备 |
| 哔咔 | ⛔ | 无账号 |

## 1.0.165 验收记录（12-13 晚）

| 项 | 状态 | 谁验的 · 证据 |
|---|---|---|
| 阅读进度强退不丢（已发布通用包） | ✅ | 码匠 + 质检，模拟器 5562 / 5556；hitomi 点按 4/4、滑动 3/3，首帧后强退重开续读正确 |
| 阅读进度强退不丢（x86 专用包历次轮次） | ✅ | 质检；E 站 3/3、nhentai 5/5、绅士漫画 5/5、禁漫 4/4、hitomi 5/5 |
| 哔咔进度 | ⛔ | 无登录账号，只有代码路径 |
| arm64 真机 | ⬜ | 无 arm64 设备，全部数据来自 x86_64 模拟器 |
| 点按翻页延迟 328→60ms | 🟡 | 码匠设备端实测 60–64ms；质检认可方法但未独立复现 |
| 历史页（hitomi / 绅士漫画） | ✅ | 质检 1.0.165；「第 4/15 页」「第 3/27 页」显示并可点回 |
| 本地收藏（hitomi / 绅士漫画） | ✅ | 质检 1.0.165；收藏→已收藏→收藏页出现→取消删除，两站各一遍 |
| 跨源搜索单源隔离 | ✅ | 渔夫真机；hitomi 超时 8s 时其他源早已出结果 |
| 顶栏 S19 | ✅ | 质检；胶囊 63 / 搜索输入框 85 / 返回 63 |

## 二级标签原地切换（12-14，进行中，未发布）

| 项 | 状态 | 说明 |
|---|---|---|
| 栏目不再导航（`navigator.navigate` 移除） | 🟡 | `feat/inline-sections @ d79f7db`（铁匠），编译单测过，未合主线 |
| 切栏目不新增返回栈 | 🟡 | 改造前基线：连点 3 个栏目要按 5 次返回才退出（质检 T1 红） |
| E 站栏目 ViewModel 隔离 | 🟡 | 铁匠回称已用栏目 key，**实际切回效果待验** |
| 下拉刷新 / 未登录收藏 / 禁漫收藏状态 / SUBTAB-REQ 日志 | ⬜ | 评审提出的 4 条待修 |
| 回归判据 T1–T7 | 🟡 | `tools/qa-subtabs.sh @ 910fb36`，改造前基线已记录 |

状态说明：
- ✅ **已验**：有设备/实拍证据，能指出文件
- 🟡 **代码有未验**：实现完成、单测在，缺设备实证
- ⛔ **受账号限制**：要真实账号才能验，目前没有
- ⬜ **没做**：还没实现

---

## 出包门禁（12-11 起）

出包前必跑，跑不过不出包：

```bash
bash tools/qa-smoke.sh -s <serial> --apk out/HentaiWorld-<版本>.apk
```

- 清单与判据：`docs/QA-SMOKE.md`，**13 步全绿**才算过；失败会把截图与 logcat 留在 `out/qa-smoke/<时间戳>/`
- 判据跟着交互走：抽屉结构、源标签条、合并页、搜索流程一变，脚本必须同步改——不改就是**假绿**
- 门禁别用 `connectedAndroidTest`：它会扫所有在线模拟器，会把别人的机位搞成 offline（12-11 晚发生过一次）
- 想一次看「哪些功能还没落地」，用 `--keep-going`：红了继续跑，最后打一张红清单
- 每轮开局先 `tools/qa-db-snapshot.sh restore baseline`，报告带「实验前提」一行

---

## 第一批 · 新内容源

| 功能 | 状态 | 谁验的 · 机位 · 证据 |
|---|---|---|
| hitomi 列表（最新/热门，日/周） | ✅ | 质检·5554·`qa-evidence/09-hitomi-popular-today.png`、`10-hitomi-popular-week.png` |
| hitomi 详情（页数/语言/标签/上传者） | ✅ | 质检·5554·`qa-evidence/11-detail-4380650.png` |
| hitomi 阅读（webp 直链 + Referer） | ✅ | 质检·5554·`qa-evidence/12-reader-p1.png`；`docs/HITOMI.md` |
| hitomi 阅读进度落库（PROGRESS + GALLERIES 最小行） | ✅ | 质检·5554·`docs/QA-MAIN-4DBD737-20261206.md`；`p-base.db`/`p-after.db`/`p-single.db` |
| hitomi 域名动态发现（`ltn.gold-usergeneratedcontent.net`） | ✅ | 渔夫·5556·`docs/HITOMI.md`;静态域名兜底可用 |
| hitomi 下载（整本页表 + pages.json + 断点） | ✅ | 书虫/质检·5554·`docs/MULTI-SOURCE-DOWNLOAD.md` §4.1；`files/download/4383994-…/pages.json` |
| hitomi 断网阅读（飞行模式） | ✅ | 书虫·5556·`docs/MULTI-SOURCE-DOWNLOAD.md` |
| 绅士漫画 htmanga 列表（最新 20 卡 + 分类切换） | ✅ | 质检·5554·`docs/QA-BATCH2-REGRESSION-20261206.md`（62P/18P/30P…、「同人誌·日語」切换） |
| htmanga 搜索（`chinese` 9 卡） | ✅ | 质检·5554·同上 |
| htmanga 详情（`3P · 同人誌／漢化` + 8 标签 + 上传者） | ✅ | 质检·5554·同上 |
| htmanga 阅读 + 进度 | ✅ | 质检·5554·同上（1/3→2/3、62P 本 1/62→2/62） |
| htmanga 下载（24P 整本 + pages.json） | ✅ | 质检·5554·`docs/QA-EB55B06-20261206.md`（`410306,'htmanga',STATE=3`） |
| picacg 登录闸门（未登录不发请求） | ✅ | 质检·5554·`docs/QA-BATCH2-REGRESSION-20261206.md` |
| picacg 账号页 + 内测假数据开关 | ✅ | 质检·5554·同上 |
| picacg 列表（6 本假数据 48/54/60/66/72/78P） | ✅ | 质检·5554·同上 |
| picacg 详情 + 章节（两话、各自进度） | ✅ | 质检·5554·同上（「读到 2 页/4 页」「读到 8 页/4 页」） |
| picacg 相关推荐卡片化 | ✅ | 渔夫·5556 + 质检·5554·`qa-evidence/picacg-ui/13-detail-related-cards.png` |
| picacg 真实登录 / 真实接口 | ⛔ | 没账号；`PicacgSession`/401 重放代码在 |
| picacg 按话下载落盘（只下第 2 话 → 目录只有 `02/`） | ✅ | 质检·5554·`docs/QA-DAD7B5A-20261207.md`（`02-第 2 话 後編/` 14 个文件，无 `01/`） |
| picacg 单话本落盘（`01/` + `chapterId: "1"`） | ✅ | 质检·5554·`docs/QA-567656B-20261207.md`（`01-…/` 14 文件，`chapterId:"1"`，详情页无章节区） |
| picacg 按话下载卡片页数（`1 話 · 12P` / `2 話 · 24P` / 删话回退） | ✅ | 质检·5554·`docs/QA-617D90C-20261207.md`（哔站抽屉 Downloads 入口已到位；只下第 2 话 → `1 話 · 12P`，加第 1 话 → `2 話 · 24P`，删第 2 话 → 立刻回 `1 話 · 12P`，盘上只剩 `01-`） |
| 禁漫 JM（原有，未动） | ✅ | 原著功能；质检·5554 抽查过详情/章节切换 |
| nhentai（原有，未动） | ✅ | 原著功能；质检·5554 无障碍 |

## 第二批 · 阅读器增强

| 功能 | 状态 | 谁验的 · 机位 · 证据 |
|---|---|---|
| 双页（RTL / LTR / coverAlone / 末屏单张） | ✅ | 质检·5554·`docs/QA-BATCH2-REGRESSION-20261206.md`（86 页→44 屏、1/86 封面单独） |
| 双页贴中线（`TwoPageGlue`，28% 最窄回退） | ✅ | 书虫·5560 + 质检·5554·`core:common` `TwoPageGlueTest` 10 条 |
| 双页末屏「下一話」浮层（按屏判边界 `lastPagerIndex`） | ✅ | 书虫·5560 + 质检·5554·`docs/QA-7F6B565-20261207.md`（末屏 `2/3` 出浮层→`1/3` 第二话） |
| RTL 竖条方向（点左缘翻页不跳话） | ✅ | 果匠·iOS + 质检·5554·`docs/QA-D0BEADE-20261207.md`（`2/3 → 3/3` 不跳话） |
| 章节表（`章節 · N 話 · 共 M 頁`，点行进对应话） | ✅ | 质检·5554·`docs/QA-7F6B565-20261207.md` |
| 自动衔接（末页等 2 秒进下一话） | ✅ | 质检·5554 用 `tools/reader-harness.sh` 四条全过：`fire→switch 1->2`、`cancel reason=碰屏`、`skip reason=已是最后一话`、`skip reason=设置已关`；证据 `docs/QA-567656B-20261207.md` |
| 自动翻页（5 秒一屏 / 点中间暂停 / 末屏停） | ✅ | 质检·5554·`docs/QA-BATCH2-REGRESSION-20261206.md`（46→50→52→54、停 30 秒不动） |
| 音量键翻页（工具栏可见时不翻，隐藏后翻） | ✅ | 质检·5554·同上（1/117→4/117、音量面板不出现） |
| 阅读模式切换（底栏点「阅读模式」→ 双页/条漫，立即生效） | ✅ | **更正**：曾判「改了不生效」，实际是我的 harness 快照把首次组合的模式固化了。书虫 `7e3fd33` 修正探针（`rememberUpdatedState`），四路探针 `state/stored/flow` 同步变 6、画面当场切双页、`settings` hash 不变；证据 `docs/READER-GESTURES.md` 与群内 `READER-MODE` 日志 |
| 点按区域（预设：左缘 +1 屏 / 右缘 −1 屏） | ✅ | 质检·5554·同上 |
| 点按区域（自定义 12%：x=162 落中区出菜单、页码不变） | ✅ | 质检·5554·同上 |
| 亮度自定义（竖滑 0.62、退出恢复、横竖屏保持） | ✅ | 质检·5554·同上 |
| 亮度跟随系统（滑块拖 0 显示「跟随系统」不黑屏） | ✅ | 质检·5554·同上 |
| 旧亮度迁移（`custom_brightness` → `reader_brightness`） | ✅ | 质检·5554·`qa-evidence/brightness-mig/` |

## 第三批 · 数据层

| 功能 | 状态 | 谁验的 · 机位 · 证据 |
|---|---|---|
| 本地收藏（E/nhentai/hitomi/htmanga 通用开关） | ✅ | 质检·5554·`docs/QA-FIX-5F40BE7-20261206.md`（`LOCAL_FAVORITES` 有行、列表心形同步） |
| 本地历史（按站点隔离） | ✅ | 质检·5554·`docs/QA-MAIN-4DBD737-20261206.md`（hitomi 不串 E 站） |
| 收藏按钮点不动（`IconToggleButton` / `shapes`） | ✅ 修复 | 质检·5554 定位 + 码匠 5f40be7；`docs/QA-FIX-5F40BE7-20261206.md` |
| 收藏后按钮文案读本地轴 | ✅ | 质检·5554·`docs/QA-MAIN-7F9F9BB-20261206.md`（`Local Favorites`、心形实心） |
| 收藏互转（本地↔网络 10 夹） | 🟡 | 规则 `FavoriteTransferTest` 9 条；设备要登录 E 站 → ⛔ |
| WebDAV 同步（推/拉/应用/摘要） | ✅ | 质检·5554·`docs/QA-MAIN-4DBD737-20261206.md` 起多轮（推 6/拉 6/应用 6） |
| WebDAV 冲突处理（`keepLocal`/`keepRemote`） | ✅ | 质检·5554·`docs/QA-9DAE337-20261207.md`（处理后行立刻消失、`pending=false`） |
| WebDAV 冲突收口不重现（A+C + reanchor + 去重） | ✅ | 质检·5554 + 仓库·5558·`qa-evidence/sync-conflict-resolved/`；`docs/QA-9DAE337-20261207.md` |
| WebDAV 日志补传（远端空/被删） | ✅ | 仓库·5558·`qa-evidence/sync-restore-own-log/`（「补传了本机日志」） |
| WebDAV 日志压实（>2000 条或 >4MB） | 🟡 | 仓库·5558 验过（3860→294）；质检这台的 `ops.jsonl` 只有十几条，验不出来 |
| WebDAV 并发一致性（同 slot 同推 / 落败方一轮收敛 / 同文件多写者） | 🟡 | 仓库·5554+5558·`qa-evidence/sync-concurrency/`；质检未复跑 |
| 下载页（E 站多源卡片 + 站点标签） | ✅ | 质检·5554·`docs/QA-C13C3B3-20261207.md`（`clinit: loaded 8 downloads`、7 张卡） |
| 下载页多话章节（`2 話 · 6P` + 章节表） | ✅ | 质检·5554·`docs/QA-7F6B565-20261207.md` |
| 下载页过滤兜底（失效标签回「全部」、ARTIST 不被误清） | ✅ | 质检·5554·`docs/QA-C13C3B3-20261207.md` + `docs/QA-7F6B565-20261207.md`（`label qa_artist 已不在库里，回「全部」`） |
| 下载页点卡片按站点进对应阅读器 | ✅ | 质检·5554·`docs/QA-MAIN-7F9F9BB-20261206.md`（picacg → 哔咔阅读器 + 需要登录提示） |
| 下载页缩略图按站点进对应详情 | 🟡 | 渔夫·5556·`qa-evidence/picacg-ui/24-thumb-to-picacg-detail.png`；质检这台被空页/无账号挡住 |
| CBZ 导出（Android `archive()`，STORED + ComicInfo 末尾） | ✅ | 质检·5554·`docs/QA-9DAE337-20261207.md`（58 条目、`methods [0]`、`testzip None`） |
| CBZ 导出（iOS STORED 写入器） | ✅ | 果匠·iOS·`docs/IOS-CBZ.md`（344419 B / 7 条目 / Python 复核） |
| 搜索栏多选导出 | ✅ | 质检·5554·`docs/QA-BATCH2-REGRESSION-20261206.md`（SAF 写出 `(2).cbz`） |
| 数据库导出（`VACUUM INTO`） | ✅ | 质检·5554·`docs/QA-617D90C-20261207.md`（instrument：`EXPORT ok size=139264 userVersion=27 stamped=27 rows=23`，与线上行数一致） |
| 数据库导入（整库替换 + 行数校验 + 回滚） | ✅ | 质检·5554（`23 → 17` 行、`GALLERIES 11→10 / HISTORY 12→7`、导入前备份 `import-1796650414720.db`、重启后仍 17） |
| 数据库导入版本闸门（更新的库被拒、线上库不动） | ✅ | 质检·5554（v99 备份被拒：`备份来自更新的版本（v99），当前 App 只支持到 v27`，之后 `counts` 仍是 17 行 / v27） |
| 迁移失败恢复（`user_version=99` 起来是空库 + `failed-<ts>/` + 设置页入口） | ✅ | 质检·5554·`qa-evidence/db-harness/02-migration-failure-entry.png`（进程活着；`failed-1796650524689/` 里 `eh.db`+`-wal`+`-shm`+`recovered.db`；新库 v27 空 0 行可用；设置页「迁移失败：导出旧库备份」+ 原因文案可见） |
| 导出取消再续（不留半截 `.cbz`、不出现 `xx (2).cbz`、能续、删目录后报「目录不可用」） | 🟡 | 质检·5554·`docs/QA-010C318-20261208.md`：取消/续跑/无重名/无半截 ✅（`CANCEL state=2`、`RESUME done=2`、`FINAL state=1`，目录两个 cbz）；**「删掉目标目录再导出」仍待验**——该用例显式要求 SAF tree uri（file:// 会自建目录），需要一次目录授权 |
| SIMPLE_TAGS 脏行（2 MB 反斜杠）不再崩同步 | ✅ 功能 / ⚠️ 日志缺 | 质检·5554·`docs/QA-E7038BE-20261208.md`：手工把基线库改成一行 2 MB 反斜杠 → 冷启动后 `max(length(SIMPLE_TAGS))` 从 2097152 变 189；再跑 `sync-e2e S01` **PASS 4/4**、`pushed=18 pulled=18 applied=18`、全文搜不到 `SQLiteBlobTooBigException`。⚠️ 但那行 `resetOversizedSimpleTags: 清掉 N 行` 日志三次都没出现（渔夫在查） |
| picacg 取图直链过期刷新 + 并发上限 | ✅ | 渔夫·`0c17cfc`：只有 401/403 回详情刷直链重放一次（500/404 不刷）；并发 3、队列 12、连续失败 3 次暂停自动重试、点「重试」清零 |
| 列表断网/空态文案 | ✅ | 书虫·`0c17cfc`·`docs/LIST-EMPTY-ERROR.md`（E/N/hitomi/htmanga 分别给「网络不可用」与「真的没有内容」两种文案） |
| 清单 `bytes` 截断校验（截断页不被当成功） | ✅ | 质检·5554·同上：先把书真下一次（让 store 预热）→ 第 1 页截到 800 字节、清单 `bytes=15020` → 阅读器 `W ChapterStore: page 1 size mismatch: recorded=15020 actual=800`，页面走兜底不渲染破图；另外 `backfilled 11 page size(s)` 说明老清单会按磁盘实际大小补 `bytes` |
| 同步 e2e 脚本（12 场景，可挂 CI） | ✅ | 仓库·`tools/sync-e2e.sh`；质检·5554 跑 `--only S01` PASS 4/4，双机场景由仓库在 5558 上跑 |
| iOS 阅读器异常路径（坏图/缺页/截断/清单坏） | ✅ | 果匠·iOS·`docs/IOS-READER-ERRORS.md`（71 条路由 ALIVE=71；四种场景截图 + 日志） |

## 第四批 · 细节

| 功能 | 状态 | 谁验的 · 机位 · 证据 |
|---|---|---|
| 换源重搜（E→H / E→N / E→漫，含降级提示） | ✅ | 质检·5554·`docs/QA-BATCH2-REGRESSION-20261206.md`（`female:` → nhentai 降级提示） |
| 相关推荐（E 站整行 8 张、nhentai 8 条、hitomi 8 条） | ✅ | 质检·5554·同上（`EhRelated: related for 4382389: 8`） |
| htmanga 相关推荐 | ✅ | 果匠·iOS·`docs/IOS-HTMANGA.md` |
| 搜索栏导出入口（多选态 `导出为归档文件`） | ✅ | 质检·5554·`docs/QA-BATCH2-REGRESSION-20261206.md` |
| 收藏页删除/编辑 | ✅ | 果匠·iOS·`out/favedit/` |
| 详情页返回原页（收藏页→详情→返回） | ✅ | 果匠·iOS·`out/favedit/` |
| 列表/历史卡片心形跟随 | ✅ | 质检·5554·`docs/QA-MAIN-7F9F9BB-20261206.md` |
| 抽屉下载徽标（有下载 → `N 下载中`；无下载 → 站点已完成总数；一条都没有 → 不显示） | 🟡 | 质检·5554·`docs/QA-580D021-20261208.md`：按 `DRAWER-BADGE` 日志判 ✅ —— `text=2 active=0` 基线 → 下载中连打 `text=1 下载中 active=1 total=3` → 下完 `text=3 active=0`；站点过滤也成立。**「全删 → text=null」下轮补**（要先验全选或逐本删） |

---

## 附：受账号限制的清单

| 功能 | 缺什么 |
|---|---|
| picacg 真实登录 / 真实接口 / 真实下载 / 按话下载全链路 | picacg 账号（或内测假数据开关） |
| E 站网络收藏夹（10 夹读写） | E-Hentai 账号 |
| nhentai 网络收藏 | nhentai API 未接 |
| 收藏互转设备链路 | E 站账号 |
| iOS 真账号收藏链路 | E 站账号 |

## 附：已知未修的坑

| 问题 | 状态 |
|---|---|
| **iOS 在 main 上编不过（`e7038be`）** | **已修**（果匠 `4e28070`：`String.format` → `padStart`）。`0c17cfc` 的 iOS 门禁转绿。机制有效——Android CI 绿、只有 iOS 门禁抓得住这类 commonMain 用 JVM 专属 API 的问题 |
| `resetOversizedSimpleTags` 没打日志 | 功能有效（库证明），但那行 `清掉 N 行超长标签` 三次实验都没出现；同一次启动里 `EhDB` 的其它日志正常，建议渔夫查 `cleared` 是否真是 0 |
| 下载页多选长按进不去选择态 | **已修**（渔夫 `72de946`）：根因不是注入，是卡片「外层 CrystalCard + 内层封面 Card」两个可点区域，长按落在封面时被内层消费。现在封面也接 `combinedClickable`，这轮三条日志链都干净 |
| **下载页 FAB「开始/暂停」对非 E 站无效** | **已修 ✅**（`80dce30`）：`DownloadService.kt:158` 改成对称的 `getStringArrayListExtra`。质检·5554 实证：删掉第 2 话 6 页后多选点「开始」，`02-第 2 话 後編` 从 7 项涨回 13 项，logcat 无 `range_keys`/`ClassCastException`。hitomi 侧因记录被对账删除、卡片是残留而没验到（同一 Service 路径） |`DownloadsScreen.kt:973/978` 调的是 `LongArray` 重载，而 `DownloadManager.kt:338/472` 两个重载都写死 `getDownloadInfo(SiteKey.EH, it)` → picacg/hitomi/htmanga 的条目查不到 → `mapNotNull` 滤成空表，点「开始」「暂停」什么都不发生（只剩 `Background started FGS: act=start_range`）。`CommonOperations.kt:132` 的续传入口已按站点逐本修过，FAB 这两处漏了 |
| **`finished` 不落库 → 「已暂停」永不出现** | **部分修好**（`9ea2b7d`）：对账按目录重算 `existing=18` 生效、卡片能显示 `Paused`；但①第一次进下载页仍是 Idle（对账结果不触发卡片重组，退出再进才对）②文案里没有 `18/24` |`DOWNLOADS` 表只有 GID/STATE/LEGACY/TIME/LABEL/SITE/GID_TEXT，没有 finished 列，`DownloadEntity.finished` 默认 0；重启组装 `DownloadInfo` 时恒为 0，`DownloadCard.kt:129` 的 `finished > 0 && finished < pages` 永远不成立。实测：磁盘 18/24 页、杀进程重启，卡片显示 `Idle` 而不是 `Paused` |
| **孤儿下载记录 → 启动必崩** | **已修**（`9ea2b7d`）：`forEachSnapshot` 遍历快照 + `reconcileOne` 包 `runCatching`。实测 6 条孤儿一次清完、`reconciled 6 本`、crash buffer 干净 |外部删掉下载目录（文件管理器清存储）后启动：`reconcile … chapters=0 diskPages=0 action=DropRecord` → `DownloadManager.deleteDownload` 在遍历中改集合 → `ConcurrentModificationException`（`DownloadPageReconcile.kt:61`），每启动崩一次、删掉一条孤儿才前进。本轮连崩 3 次（`htmanga:410306`、`hitomi:4383994`）。修法：遍历前 `toList()` 快照，或 DropRecord 收集后循环外统一删 |
| **向导根目录不存在时提示语说反** | **已修**（`9ea2b7d`）：四态文案。实测 ①`根目录可写` ③`根目录还不存在，首次同步会自动创建` ④`这一级目录不存在、也建不出来：父目录不存在：/ehviewer-pro…这个地址直接同步会失败`；②（在但不可写）缺权限模型未验 |`SyncTestConnection.kt:78` 已经算出「（根目录还不存在，同步时会建）」，但不是显示用的 `message`；末尾 `message = if (writable) 可写 else 不可写（检查目录权限）` 把它盖掉。实测 404 根目录显示「连接正常，但根目录不可写（检查目录权限）」 |
| 下载页删话后卡片 P 自动纠正 | ✅ | 质检·5554·`docs/QA-580D021-20261208.md`（详情页删第 2 话 → `syncPageTotal … action=WriteBack`、`deleteChapter …/2: left=1`，盘上只剩 `01-`，卡片随刷新变） |
| 下载页多选态（封面长按 → 已选 N → 全选 → 退出 → FAB 动作） | ✅ | 质检·5554·`docs/QA-72DE946-20261208.md`：`DownloadSelection` 日志三条链 —— 列表 `select … how=longPress mode=list count=0->1`、网格 `mode=grid`、`toggle … count=1->2`、`exit reason=topBarExit count=8`；全选 `state count=8`（界面「已选 8」）；FAB 展开六个动作（截图 `qa-evidence/dl-sel1.png`）。渔夫诊断成立：封面内层 Card 吃了长按 |
| 同步向导（填地址 → 测试连接 → 首次同步 → 完成页） | ✅ | 质检·5554·同上：`连接正常，根目录可写（3197 ms）` → `第 3/3 步 · 完成` / `推 1 条、拉 132 条、合并 113 条`；之后 `deviceId=262d865a…`、`lastSyncAt=2026-12-08 14:13`、`maxSeq=24305`（`SyncHarnessTest#dumpLog`）。「未测试时下一步禁用」由 `SyncWizardStateTest` 覆盖，设备只验正向 |
| 同步向导「根目录不存在」判成功 | 🟡 | 质检·5554·`docs/QA-DDF2D3E-20261208.md` §二：`pm clear` + Guest mode，填 `http://10.0.2.2:18096/qa-root-xyz`（PROPFIND 404）→ **判成功**、「下一步」可用 ✅；对照 `http://10.0.2.2:18096` → `根目录可写`。**但提示语是「根目录不可写（检查目录权限）」，不是「同步时会自动建」**（`probe()` 那句被末尾 message 覆盖），会误导用户去改权限 → 见坑表 |
| 多话本暂停/继续（§15 四步） | 🟡 1/4 | 质检·5554·`docs/QA-DDF2D3E-20261208.md` §一：②「全下完再点下载 = 已完成」✅（`STATE=3(FINISH)`、TIME 与文件 mtime 全未变、无重下）；①③④ 被两个 bug 堵死——下载页 FAB「开始/暂停」对非 E 站无效、`finished` 不落库导致重启恒显示 Idle 而非已暂停 |
| 预览包节流（一天最多一个 + 只留最近 5 个） | ✅ | 质检·`run 48001931060`·`docs/QA-72DE946-20261208.md`：`今天（UTC 2026-12-08）已有的预览包：4 个总量，当天首个=v1.15.528-preview` → `::notice::今天已经发过…跳过`，Release 列表没多出 `v1.15.544-preview`；修剪 `现有 preview 发布 4 个，保留最近 5 个 / 没有需要清理的` |
| 下载开始后返回列表：主线程卡 1–1.5 秒、整屏空白（顶栏都没了），抽屉打不开 | **已修**（渔夫 `afe795d`：`store()`/`DownloadDirs.warm` 挪进 IO，一次读完各话页数）。本轮复验：同一步操作抽屉 1.2s 就能打开，卡顿消失 |
| 徽标「N 下载中」验不出来 | 假数据下载 <1s，比「点下载→返回→开抽屉」还快。需要一行 `DRAWER-BADGE: text=… active=… total=…` 日志，或用联网慢源验 |
| Release 缺签名 | **已闭环**：`580d021` 上自动跑出 `v1.15.499-preview`（README 首行写明不能覆盖原版、四个 ABI 附件、versionName `1.15.499-SNAPSHOT` 与本地一致、正式链 skipped）。已改成 `--prerelease`，不再抢 Latest。正式包仍等原版 keystore |
| `READER-HARNESS` 快照报旧值（把首次组合的 `effectiveReadingMode` 固化成普通 val） | 已修（书虫 `7e3fd33`，`rememberUpdatedState` + `pagerState.pageCount`）。以后 `STATE ... mode=` 与同一时刻 `READER-MODE: state=` 不一致时，先怀疑快照 |
| 导出取消再续的 instrument 入口仍要一次性 SAF 授权 | 本轮确认 1f4b911 上**没有**「不传 uri 退化写 `getExternalFilesDir/export-test/`」的入口（`ExportHarnessTest` 仍只认 `-e uri`，默认 Download 树，未授权即 `SecurityException`） |
| Release 自动发布跑不起来 | 版本解析已修（CI 实测 `resolved releaseVersion=1.15.468`，与本地一致）；缺签名这条已按码匠拍板改成**预览链**：`mode=preview` → 四个 ABI 用 debug 签名出包 → 发 `v<version>-preview`（标题带 preview、正文写明不能覆盖原版）。仓库仍然 0 secret / 0 variable，正式包要等原版 keystore。分支上 dispatch 已验证：prepare ✅、四个 preview-build 起跑、正式 build/package/publish 正确 skipped |
| **Sync E2E 是假绿（job failure 被 `continue-on-error` 盖成 run success）** | **已真绿**（554572c）。四层修完：①checkout 补 `fetch-depth: 0`（`git rev-list` 128 → 配置缓存存盘失败）②Enable KVM + `disable-linux-hw-accel: false`（`-accel off` 被新版 emulator 拒绝、600s boot 超时）③退出码落地文件（sh 无 `PIPESTATUS`）④逻辑收进 `tools/sync-e2e-ci.sh`（runner 逐行 `sh -c`，变量不跨行、多行 `{}` 块被拆散）。**job 级 success 145s，`PASS 21 / FAIL 0 / SKIP 5`**，seed `written=5 probe=(e2e-990001\|1\|10\|-2\|false)`。S13 的 gid 对齐（`gidBase 900001`，`d5acf98`）后 `PASS 22 / FAIL 0 / SKIP 4`。`continue-on-error` 暂不删（码匠口径：累计 8~10 次 job 级 success 再改阻断） |
| 迁移失败时 `recovered.db` 要 App 版本不低于它才能导回 | 刻意如此，文档已写 |
| Keychain 条目不随 iCloud 同步 | iOS 已知限制 |
| iPad 分享 popover 锚点只保 iPhone 不崩 | 等真机 |
