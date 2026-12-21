# HentaiWorld 重要决策记录

> 记录影响产品定位、仓库/发布链路、数据格式、技术方向等的决定；没验证到的如实写「未验」。

## 2026-12-17 · 仓库与发布迁移（旧仓 ehviewer-pro-apk → 新仓 HentaiWorld）

**背景**：所有者 12-17 15:39 指示：项目目录改名 `HentaiWorld`（不再叫 `EhViewerPro-main`）；仓库新建 `NanMuFengtai/HentaiWorld` 作为以后发布仓库；过渡期检查更新同时查两个仓库，HentaiWorld 有更新优先，逐步抛弃旧仓。

**决定**

1. 新建公开仓 `NanMuFengtai/HentaiWorld`（默认分支 main），镜像旧仓 `NanMuFengtai/ehviewer-pro-apk` 全部 121 分支 + 32 标签；不 rename / transfer 旧仓，旧仓保留可查。
2. 本地主仓（common dir `D:\dev\EhViewerPro`）远端 origin 指向新仓，旧仓保留为 remote `legacy`；目录 `D:\dev\EhViewerPro-main` 改名 `D:\dev\HentaiWorld`（linked worktree，用 `git worktree repair` 修复）；旧路径临时 junction 在所有现役成员 work_dir 改到新目录后撤掉。
3. 更新检查双源过渡（实现 `8499b8f`）：
   - `Updater.reposForSetting`：默认值 / 新仓值 / 旧仓值 → 同时查两仓；自定义 `owner/repo` → 只查自定义源。
   - 两仓并发；tag 可解析 `vX.Y.Z` 则比版本号，旧式 `build-<ts>` 退比构建时间；同版本优先 HentaiWorld；单仓失败 / 404 / 无 release 跳过；两仓全失败才抛错；取消异常原样上抛。
   - 稳定通道（`AppUpdater`，启动检查/关于页）同套规则且跳过 draft / prerelease；`Updater` / 设置页「检查更新」保留原有预览版可识别语义；CI 快照通道不改。
   - 下载 URL 白名单只允许这两个仓的官方 release 附件（`requirePublicApk(url, Collection)`；协议 / 域名 / 路径 / query / fragment / normalize 校验不放宽）。
   - `Settings.updateRepo` 键名保留（`update_repo`），默认值改为 `NanMuFengtai/HentaiWorld`。
4. 发布：沿用本地正式签名包 + `gh release create vX.Y.Z --notes-file --target main --latest`，附件 `HentaiWorld-<ver>-<code>.apk`，正文必须含 `SHA256:` / `BUILD_TIME:` / `COMMIT:` 三行；质检可发即发 Latest（用户 12-17 09:07 约定）。不启用 CI 自动发布（新仓无 `ANDROID_KEYSTORE_BASE64` secret；`releases.yml` 自动发布正文缺三行的既有问题另治）。
5. 过渡：1.0.236 同时发新仓与旧仓（均 Latest）；之后只发 HentaiWorld，旧仓冻结在 1.0.236。
6. 不变项：包名 `com.nmft.hentaiworld.app`、正式签名（证书 `a35077ad51bfde9184dce2a3af5722f3d254d313cfca515a9ee7a9cf9675a7de`）、版本方案（`8aa9527..HEAD` 提交数 → `1.0.<n>` / `10000+n`）、数据格式不改。

**验证**

- 迁移-03（质检独立强制重跑）：`:app:testDebugUnitTest --rerun-tasks` 588/588 通过、`spotlessCheck` 通过；巡检审查无阻断、可合并。
- `qa-20261206`（质检，x86_64 / Android 14）：官方 1.0.232 重装后覆盖升级 1.0.236 成功；`progress.json` MD5 前后一致，`eh.db` v27 / integrity ok / 94 行 / 逻辑 dump 一致（文件 MD5 变化仅 WAL checkpoint）；冷启动/首页→详情→返回→退出正常，logcat 无 FATAL/ANR；设置→检查更新显示「已是最新版本」（当时新仓 0 release，真实网络回退旧仓 v1.0.232 命中）。
- 发布回读：两仓 `v1.0.236` 均 Latest、tag 指向 `8499b8f`、非草稿非预览、附件 13,197,708 字节、digest 与本地一致、正文三行齐；两仓附件下载重算 sha256 均为 `8175d915…f3436d`。
- 后续实测（12-17 19:46–19:47，质检 `qa-update-path-1.0.236`）：降级装 1.0.236 → 设置→检查更新从新仓取到 1.0.242（旧仓只有 1.0.236，新仓版本更高真实命中）→ 下载 `cache/update/update.apk` 13,214,088 字节 sha256 `046e21fa…b2b5` 一致 → 系统安装器升级为 1.0.242 → `progress.json`/`eh.db` 逻辑数据不变、logcat 无 FATAL/ANR。新仓优先与更新下载安装链路 PASS。
- 仍未验证：arm64 真机；GitHub 限流 403/500/超时；校验失败/断连/未知来源授权页 UI 等异常路径；启动/关于页自动检查通道；全量回归与阅读器深度场景。

**遗留（另行排期）**

- 设置页下载路径未走 `requirePublicApk`（既有，中）。
- `.github/workflows/releases.yml` 正式发布正文不含 `SHA256/BUILD_TIME/COMMIT` 三行（启用 CI 发布前必须补；中）。
- `tools/publish-release.ps1` 仍为旧式 `build-<ts>` / `default.apk` 流程（中）。
- 单仓失败 + 另一仓 404 静默成「无更新」、混合 tag 比较无测试、repo 大小写敏感、docs 小不一致（低）。

## 2026-12-19 · 12-18 清单批次交付（1.0.303）与主题/系统栏口径

**背景**：用户 12-18 上午 32 条清单，18:00 开工，三轮质检（1.0.267 / 1.0.299 / 1.0.303）后于 12-19 01:42 CST 发布新仓 Latest `v1.0.303`（`73aa743`，sha256 `22f553e9…3571`）。

**决定**

1. 主题口径按 `docs/design/THEME-SKIN-1218.md` 落地 Phase 0：`resolveHwTheme` 为唯一解析点（跟随系统/浅色/深色 × 默认/纸风皮肤；纯黑仅深色生效；动态取色/分类适配仅默认皮肤生效，纸风隐藏但保留存储值）；旧 `theme_2`/`black_dark_theme`/`dynamic_color`/`harmonize_category_color` 键与值保持不动，新增 `theme_skin`。
2. 阅读器 chrome（顶栏/底栏/快捷条/页码/提示/底部面板）随画布 `canvas != White` 取深/浅；状态栏与导航栏图标在阅读器内由阅读器接管：顶栏/底栏可见时跟 chrome、隐藏时跟画布；重叠阅读器按所有者栈（首次进入保存原值，最后退出才恢复）恢复并由根 `SideEffect` 按全局主题收尾。
3. 统一历史封面口径：E 站沿用 THUMB 相对 key；nhentai/禁漫在转换层补全完整 URL；hitomi/绅士漫画新写入 `GALLERIES.THUMB` 封面 URL（`keyToUrl` 已兼容 `https:`），旧行在统一历史可见时懒回源（hitomi 带 Referer/UA 请求头）；不改 DB schema/版本；哔咔历史无封面字段，保持占位。
4. 错误提示分层：数据层只给原始错误，app 层 `ErrorMapper`/`LocalizedError` 分类；本地化人话命中时保留原句为主文案并抑制矛盾的通用原因，技术原文只进折叠「错误详情」。
5. 搜索历史与业务历史分离：`SearchDatabase` v3 新表 `local_suggestions`，`NETWORK`/`LOCAL` 作用域 API 就绪；UI 开关留待后续批次。
6. 发布沿用既有约定：质检 `1.0.303` 复验「可发布」即发 Latest（非草稿非预览），回读 Latest/tag/digest/下载重算三行齐；旧仓保持 `v1.0.236` 冻结。

**验证**

- 集成：`spotlessCheck` 通过；app 120 suites / 780 tests、core:common 32 suites / 316 tests 全 0 失败（12-19 01:16）。
- 质检 1.0.299 报告 `out/qa-1.0.299/REPORT.md`（需修 1 P1 + 1 P2）；1.0.303 定向复验 `out/qa-1.0.303/REPORT.md`（可发布：DEF-299-01/02 均修复；升级保数据一致；logcat 20,167 行 FATAL/ANR=0）。
- 发布回读：新仓 Latest=`v1.0.303`、非草稿非预览、tag→`73aa743`、asset digest 与本地/下载重算 sha256 `22f553e9…3571` 一致、正文三行齐；旧仓 latest 仍 `v1.0.236`。
- 仍未验证：真机（arm64）；1.0.299/1.0.303 未验清单（错误提示其它源与页面、顶栏强制展开、菜单长按/首次标签/多列大字体、阅读器快速连点/转屏/换章运行时、批量起停、下载暂停、合集卡片、跨源同 gid 隔离、四语新 key 等）。

## 2026-12-19 · 1.0.310（#28 统一历史 / #24 下载状态条 / #9 卡片规则）

**背景**：1.0.303 发布后继续 B2/B3；铁匠、码匠各一分支，巡检两轮复审，质检 1.0.310 验收可发布。

**决定**

1. 统一历史（#28）采用「时间分组（今天/昨天/最近七天/更早，本地 00:00 边界）+ 顶栏搜索（200ms 去抖、与来源叠加）+ 单选来源 chips（仅本页会话、不写 `Settings.contentSource`）+ 行内续读/重读按钮（起页复用 `readerEntryPage`）+ 范围确认清空（只清当前源/清空全部来源/清空期间禁用）」。已读完条目显示「重读」并与 `readerEntryPage` 返回 0 对齐；多话本「继续阅读」的章节仍以 ProgressStore 为准（与行内章节号不一致时的已知限制）；筛选/搜索词/展开态用 `rememberSaveable` 返回后保留。
2. 下载页（#24）状态筛选条固定为 全部/下载中/等待中/已暂停/失败/已完成；计数在「搜索词+标签/作者/自定义筛选之后、状态筛选之前」统计；默认全部、外部重进回全部、页内返回保留；多选时切状态退出多选；状态条随顶栏两级收起。
3. 卡片规则（#9）本轮落地：`CardMeta`/`CardBadges` 纯函数（隐藏 0P/0 星/空作者、单位本地化、角标≤2 下载优先、读过/读完/进度）；覆盖 E 站列表/网格与 nhentai 文案/进度，其余源仅统一页数/单位。E 站网格无信息行：收藏心形留封面、既有分类/页数角标与状态角标叠放为接受的例外；`containDownloadInfo` 既有口径（有记录即↓）不改；圆角遮页数微调留待真机后处理。
4. E 站列表卡片尺寸：外层不再固定高度；封面自身用 `collectListThumbSizeAsState()` 高度 + `aspectRatio(DEFAULT_RATIO, matchHeightConstraintsFirst=true)` 定宽（约 120×180dp），Row 高度取 max(封面, 文字列)。
5. 发布：质检可发布即发 Latest；1.0.310 按既有流程发布并回读。

**验证**：app 123 suites / 800 tests、core:common 32 / 316、spotlessCheck 通过；质检 1.0.310 `out/qa-1.0.310/REPORT.md`（可发布；升级数据一致；logcat 28,299 行 FATAL/ANR=0）；发布回读 Latest=`v1.0.310`、tag→`0ef317b`、digest/下载重算 sha256 `f0b1af7f…6abaf1` 一致、正文三行齐、旧仓 latest 仍 v1.0.236。

**未验/遗留**：#28/#24/#9 的未验子项见 ACCEPTANCE 1.0.310 节与 KNOWN-ISSUES；P3 观察（下载搜索清空未提交仍按旧词、下载中筛选下暂停不移出）待后续修；#9 其余源角标/进度、圆角遮挡、#16–#19/#20/#22/#23/#26/#27/#29/设置重组 A 包/#31/#32/主题 Phase 1–2 仍未做。

## 2026-12-19 · 1.0.314/1.0.316（#27 多选与删除范围、#26 卡片更多菜单、下载 P3、BUG-314-01 热修）

**背景**：12-18 清单收尾批次；1.0.314 候选被质检判定需修 1 个 P2（不删本地文件时删除后列表/计数不刷新），修复后 1.0.316 定向复测可发布并发布新仓 Latest。

**决定**

1. #27：多选入口沿用长按/卡片选择；多选时隐藏右下 FAB 与网格/更多按钮；底部固定工具栏「开始/暂停/导出/移动/删除」，动作只作用于当前具备能力的项，无对象时禁用并 40% 淡化；全选只选当前可见项；删除范围弹窗多选/单本共用（同时删除本地文件默认勾选、同时清除阅读进度默认不勾选、预计释放按实际目录大小、取消勾选删文件时隐藏预计释放行）；确认后破坏性操作在 `NonCancellable + IO` 内完成，先清进度（失败即按删除失败）、停任务、等 `awaitDownloadCleanup` 再删文件/记录；仅成功报「已删除 N 本」，失败提示「删除失败」。
2. #26：卡片 ⋮（列表标题行右侧 / 网格封面右上角，48dp 点击区）只列当前可用动作、无灰项（查看详情恒有、继续阅读仅 FINISH、章节列表多话本异步、重新下载 FINISH/NONE/FAILED 并先确认、导出 CBZ 仅 FINISH、移动标签、删除）；点卡片统一：已完成写历史并续读，未完成/失败进详情不触发下载；长按仍进多选。
3. 下载筛选：搜索框收起时按输入框当前内容同步关键词；状态筛选以 `remember(baseList, status, refreshVersion)` 重建；搜索展开页回车与右上箭头同路提交。
4. 刷新失效键口径：列表/计数/标签桶/关键词匹配等派生值统一依赖单调递增的 `refreshVersion: Int`（`rememberSaveable` + `mutableIntStateOf`），不再用布尔取反（同帧两次刷新会抵消、Compose 不重组）；`refreshDownloads()` 先记签名再递增版本。
5. 删除/重新下载等破坏性确认的最终范围以弹窗确认时为准，之后列表/选中变化不影响本次执行；失败不假报成功。

**验证**：1.0.314 候选 `f4aba1c`（app 124/806）质检 `out/qa-1.0.314/REPORT.md` 需修 BUG-314-01；`bd6bcb5` 修后合并 `e6b05e6`，集成 spotless + app 125/807 + core 32/316 全过；巡检两轮复核（`786c262` 可合并、`bd6bcb5` 可合并）；质检 `out/qa-1.0.316/REPORT.md` 可发布（BUG-314-01 原路径连续 6 次删除均即时刷新、升级 1.0.314→1.0.316 数据一致、冷启动 1536ms、logcat 24,280 行 FATAL/ANR=0）；发布回读 Latest=`v1.0.316`、tag→`e6b05e6`、附件 13,519,636 字节/digest 与下载重算 sha256 `538f582b…b8a6` 一致、正文三行齐、旧仓 latest 仍 v1.0.236。

**未验/遗留**：#26/#27 未验子项（网格 ⋮、下载中/等待中 ⋮、导出 CBZ 实际执行、删除弹窗取消、确认后立即返回/旋屏、搜索 Enter、360dp/大字体、等待中数据、跨站同 gid）见 ACCEPTANCE 1.0.316 节；残余低风险（`label:` token、标题行 48dp 撑高、多话本重新下载 N 页、`tempDownloadDir` 按 gid、selection retain by size、`DownloadChaptersDialog` 硬编码中文、resetReadingProgress 中途失败、进程被杀半删）与观察（重新下载失败文案「CBZ 归档失败」、暂停后「未启动」vs 计数「已暂停」、搜索返回两次）记入 KNOWN-ISSUES；32 条清单其余项（#16–#19、#20、#22、#23、#29、设置重组 A 包、#31、#32、主题 Phase 1–2 等）留待后续。

## 2026-12-19 · 1.0.324（录屏反馈：标签跨源、E-Hentai 翻页、搜索栏遮挡、TLS 提示）

**背景**：用户 12-19 13:09 录屏反馈 E-Hentai 点标签后的单源/切源无效/搜索栏裁字与新搜索页翻页失败；另 12:56 检查更新报 `SSLHandshakeException: connection closed`（用户确认系其网络/VPN 拦截 `api.github.com`，非发布包问题）。

**决定**

1. E-Hentai 详情标签点击/长按「搜索该标签」从旧单源 `GalleryListScreen` 改为统一结果页 `SourceResearchScreen(source=EH, query=精确标签查询, displayQuery=干净标签, only=false)`；E-Hentai 段保留精确标签语法，其它源由 `QueryMapping` 清洗命名空间/引号/结尾 `$` 后按各源能力搜索（nhentai/绅士漫画/哔咔关键词+提示；hitomi 保留其支持的命名空间或降级关键词）；其它五源的标签点击跨源统一并入 #19。
2. E-Hentai 搜索翻页：`ehNextPageUrl(baseUrl, nextToken)` 保留原查询与筛选参数并覆盖/追加 `next=`；`EhSearchHandler` 后续页用完整 URL、收到裸 token 兜底拼回；不再把数字 token 当 URL。
3. 单源 `GalleryListScreen` 去掉多源 `SourceTabStrip`（该页无换源重搜能力）；非 pager `SearchBarScreen` 浮层统一应用状态栏 inset 并把 M3 `SearchBar` 内部 inset 置 0，避免双垫。
4. 错误分类新增 `CONNECTION_INTERRUPTED`（cause 链含 SSLException 且消息为 connection closed/reset/broken pipe/EOF 等；证书类失败不误判、代理标记优先）；UPDATE 场景给出 GitHub/VPN/代理提示；UNKNOWN 不再叠加重复的「请稍后重试」。
5. 发布沿用既有约定：质检可发布即发 Latest 并回读校验（digest/下载重算/正文三行/旧仓冻结）。

**验证**：合并 main `9d715c2`→`f41f068`→`50965f7`；集成 spotless、app 126 suites/815 tests、core:common 32/318 全过；巡检对 `e001de7`、`f28c9b1`+`01c7dd1`、`55c27e8` 三笔复核均「可合并，无必须修」；质检 `out/qa-1.0.324/REPORT.md` **可发布**（录屏四核心问题实测通过、升级 1.0.316→1.0.324 保数据、冷启动 1962ms、logcat 13,434 行 FATAL/ANR=0）；发布回读 Latest=`v1.0.324`、tag→`50965f7`、附件 13,537,056 字节、digest 与下载重算 sha256 `6a27843c…57557` 一致、正文三行齐、旧仓 latest 仍 v1.0.236。

**未验/遗留**：真实 TLS 握手中断提示路径、更新页「已是最新/发现新版本」、全部源 E-Hentai 段到 75 条后「继续加载」控件（质检未见，代码有该按钮，待复看）、禁漫 chip、360dp/大字体、编辑结果返回后标题露语法、长按菜单动作执行；无命名空间标签边界、hitomi 多词标签映射边界、`mapToHitomi` 混合命名空间提示文案；其它五源标签跨源、#16–#19 详情统一、#20/#22/#23/#29、设置 A 包、#31/#32、主题 Phase 1–2 等 32 条清单剩余项留待后续。详情统一第一/二阶段与设置 A 包已在独立分支推进（见后续记录）。

## 2026-12-19 · 1.0.342（详情统一第一批五源、设置页重组 A 包、下载状态修复）

**背景**：32 条清单的 #16a/#18/#19 详情统一（E-Hentai 除外）、设置页重组 A 包与 1.0.314/316 两条下载观察并行推进；三条独立分支经巡检多轮复核后合并，质检 `out/qa-1.0.342/REPORT.md` **可发布**（无必须修；哔咔详情因需登录 BLOCKED），12-19 16:30 CST 发新仓 Latest `v1.0.342`（`6823fe2`，sha256 `abe9b793…c918`，`BUILD_TIME: 1797666266`）。

**决定**

1. 详情统一（绅士漫画/hitomi/nhentai/禁漫/哔咔）采用公共模板 `DetailInfoHeader`/`DetailActionBar`/`DetailMenu`/`DetailTags`/`DetailLinks`：顶栏固定「作品详情」+ ⋮；信息头 116dp 封面 + 标题 + 作者/上传者（按能力可点/普通文字）+ 元信息 + 编号（短按与长按复制；哔咔 24 位行内 `前6…后4`、复制完整值）+ 时间（无数据整行隐藏）；操作行固定 下载/收藏/阅读 1:1:2，五态由 `detailDownloadUi` 统一（INVALID/NONE 可点、WAIT/DOWNLOAD 转圈禁用、FINISH 禁用、FAILED 重试、archiving 换文案）；更多菜单顺序 复制标题→复制编号→复制链接→分享→跨源搜→EXTRA，「使用标题跨源搜索」直接 `SourceResearchScreenDestination(source=SiteKey.X, query=title)` 不走 `jm<数字>` 特判；标签/作者按各源真实能力：nhentai 标签精确/artist 或 group、hitomi TAGS、绅士漫画关键词（非精确，已注明）、禁漫既有搜索、哔咔普通文字；无可靠链接的源（禁漫/哔咔）隐藏链接项、分享只带标题。
2. 各源未动区块保持原样：禁漫/哔咔 章节、评论、相关推荐；nhentai 预览网格与共享元素；hitomi 相关推荐与视频提示。E-Hentai 详情统一留待下一批，须所有者先定两处取舍（「已下载」按钮是否统一禁用+移除下载改到下载页做；收藏按钮是否只显示「已收藏」不再带收藏夹名；推荐均选 A）。
3. 设置页 A 包：首页 5 组 12 条（账号与来源/浏览与阅读/下载与存储/数据与隐私/其他），摘要只显示真实值；新增内容来源（E-Hentai→EhScreen，其余五源静态不可点行「暂无设置」）、阅读器（复用现有设置组件，同时展示翻页/条漫、裁剪白边只留一份）、搜索与浏览（显示页数/阅读进度迁入）、同步与备份（WebDAV + 更新前备份 + 导出记录）；关于页只留版本/自动检查频率/检查更新（直达更新页）；CI 快照开关迁到高级设置（同 key 同默认）；不加手势说明入口（等 #20）；不改 Settings key、DB 与同步逻辑。
4. 下载状态：归档失败改由内存 `archiveStepFailed` 显式上报（不落库、重启后旧失败显示通用「失败」）；普通失败显示「失败」不再误报「CBZ 归档失败」；暂停收尾回填完成页数，哔咔多话本分母用 `pageTotalOf` + `pausedPageTotal` 对齐整本并 `updateGalleryPageCount` 持久化；`SpiderQueen.finishedPages` 仅 `downloadMode` 时读 `mFinishedPages` 避免复用读到上一轮计数。
5. 发布沿用既有约定：质检可发布即发 Latest，回读 Latest/非草稿非预览/tag→`6823fe2`/附件 13,577,800 字节/digest 与下载重算 sha256 `abe9b793…c918`/正文三行齐/旧仓仍 `v1.0.236`；notes `out/release-notes-1.0.342.md`。

**验证**

- 集成：合并 main `bf9cb80`→`1a26a47`→`6823fe2`；spotless 通过；app 130 suites / 833 tests、core:common 32 / 318、core:data 21 / 215，0 失败。
- 巡检：详情（`dec000a`、`61eb680`/`055526a`、`0e99ff8`、`d312179`/`c5936d4`、`1ddec6e`、`54c885d`、`a1702e5`）、设置（`d1e9efe`/`62a79a7`、`8cc7b85`）、下载（`115aa8f`、`c829b96`）均「可合并，无必须修」。
- 质检 1.0.342：`out/qa-1.0.342/REPORT.md` 可发布——四源详情实测（哔咔 BLOCKED）、设置 A 包抽查、下载失败/暂停（hitomi 159 页）实测、E-Hentai 标签跨源回归、1.0.324→1.0.342 升级保数据（PROGRESS 18/HISTORY 18/GALLERIES 46，progress.json 1313B/20 条）、冷启动 2135ms、logcat 34,381 行 FATAL/ANR/AndroidRuntime=0。
- 发布回读：新仓 Latest=`v1.0.342`、非草稿非预览、tag→`6823fe2`、附件 13,577,800 字节、digest 与下载重算 sha256 `abe9b793…c918` 一致、正文 `SHA256:`/`BUILD_TIME: 1797666266`/`COMMIT: 6823fe2` 三行齐；旧仓 latest 仍 `v1.0.236`。
- 仍未验证：哔咔详情全部子项与哔咔多话本暂停（需登录）；详情页按钮自身禁用/进度圈/失败态与收藏态点验；分享面板；剪贴板读回与编号长按；绅士漫画标签、禁漫作者点击；nhentai 链接真机打开；360dp/大字体；阅读器设置即时联动与搜索浏览开关生效；CBZ 归档真实失败路径；弱网自然进入失败态。

**未验/遗留**

- 1.0.342 观察（非阻断）：失败卡片点一次「失败」文字不触发重试（走 ⋮→重新下载）；x=0 暂停卡片显示「未启动」而状态条计数「已暂停 1」；断网中下载逐页重试 4 分钟+ 不很快失败；长按标签菜单搜索项仍是原始语法；英文下源名「绅士漫画」保留中文；nhentai 时间行并入收藏数。
- 32 条清单剩余：E-Hentai 详情统一（待所有者定两处，推荐 1A+2A）、#16b 区块顺序与旧硬编码文案清理、#17/#23 多话章节、#20 首次手势引导（+设置手势说明入口）、#22 阅读器长按快捷条、#29 收藏两轴、#31 简繁清理、#32 无障碍收尾、#9 余源、圆角微调、本地/全站搜索历史 UI 开关、主题 Phase 1/2、错误提示少量页面、合集 reload 竞态等。1.0.324 及之前的已知限制继续沿用（见 KNOWN-ISSUES）。

## 2026-12-19 · 1.0.348（#20 阅读器首次手势引导、发布链路收尾、#31/#32 前置盘点）

**背景**：1.0.342 发布后 18:00 三线并行：码匠 `feat/reader-gesture-guide`（#20）、铁匠 `chore/release-hygiene`（共享待办 d3f0f938）、皮匠只读盘点 #31/#32。1.0.348 于 12-19 19:18 CST 发新仓 Latest（`b82d6b5`，sha256 `e4587cee…0dc68`）。

**决定**

1. 手势引导（#20）采用「首帧可见后一层 50% 压暗、点任意处关闭且吞掉该次点击、返回键先关引导、6 秒自动淡出、只出现一次」；分区按 `ViewerNavigation` + `TappingInvertMode` 的实际绑定采样：默认 RTL 翻页左「下一页」/中「菜单」/右「上一页」，LTR/双页反向/自定义点按区（含边宽、未绑定）/水平与纵向反转按真实绑定；条漫/连续竖向只画整条「菜单」+ 提示（按规范简化，真实默认 `webtoonNav=0` 下点左右/上下是滚动、中间开菜单，已记为口径后验）。
2. 已看标记保存在 `reader_gesture_guide_signature`，内容为**存储的** `readingMode` 原始偏好 + 翻页/条漫导航预设与反转 + 点按区边宽与左中右动作；`DEFAULT` 按书解析出的有效模式只用于分区显示、不参与签名（否则条漫书与翻页书交替会每本重弹）；同一次阅读内换章不重弹；设置→阅读器新增「手势说明」入口（全屏 Dialog 预览，不受已看标记限制，点任意处/6 秒/返回关闭）。旧 `showNavigationOverlayNewUser` 不再用于首进（偏好保留并写 false）；`showNavigationOverlayOnStart` 在引导显示期间抑制。读屏合并读三区位置+动作+提示（左/中/右位置词，未绑定不播报；`onClickLabel` 用「关闭」）。
3. 手动检查更新的下载：`Updater.download()` 在请求前用 `requireManualUpdateUrl(url, Settings.updateRepo.value)` → `requirePublicApk(url, reposForSetting(...))`，默认/新仓/旧仓值允许两官方仓，自定义 `owner/repo` 只允许该源；不放开 `requirePublicApk` 规则；自动更新 `AppUpdater` 路径不变。
4. 发布链路：`releases.yml` 正式发布用 `releases/generate-notes` 生成说明 + 追加 `SHA256`（`release-manifest.json` 中 `-universal.apk` 的 sha256）/`BUILD_TIME`（源提交 epoch）/`COMMIT`（源提交前 7 位），草稿与最终发布共用同一正文；`tools/publish-release.ps1` 重写为 `vX.Y.Z` / `HentaiWorld-<ver>-<code>.apk` / `--target main --latest` / 正文三行，支持 `-DryRun`（不调 GitHub）、非 DryRun 工作树干净、旧仓仅 1.0.236、发布后回读 digest/大小/`isLatest`。
5. 发布沿用既有约定：质检可发布即发 Latest，回读 Latest/非草稿非预览/tag→`b82d6b5`/附件 13,596,224 字节/digest 与下载重算 sha256 `e4587cee…0dc68`/正文三行齐/旧仓仍 `v1.0.236`；notes `out/release-notes-1.0.348.md`。
6. #31/#32 前置盘点（`docs/design/I18N-A11Y-AUDIT-1219.md`）作为后续分批依据：P0 纯资源补 key + 共享返回键 CD；P1 共享骨架/主路径；P2 源内旧区块 + 错误消息（含 `LocalizedError` 中文匹配串耦合）；P3 WebDAV/更新/阅读器/导入导出重灾区。

**验证**

- 集成：合并 main `ca0738c`→`b82d6b5`；spotless 通过；app 132 suites / 843 tests、core:common 32 / 318、core:data 21 / 215，0 失败。
- 巡检：`534eb0d` 可合并（1 处合并前签名口径，已由 `7fe62a0` 修并由快扫确认可合并）；`7617b53` 可合并、无必须修；合并前低风险已记（`publish-release.ps1` 非原子、三行取本地 HEAD 未比远端 main、默认选包按修改时间不解析版本码、`normalizeRepo` 未小写归一、`showNavigationOverlayNewUser` 只写不读、签名含当前不用的设置、TalkBack 描述尾部与动作标签略重、英文读屏串略拗口等）。
- 质检 1.0.348：`out/qa-1.0.348/REPORT.md` 可发布——身份/升级一致（1.0.342→1.0.348，PROGRESS 18/HISTORY 20/GALLERIES 48/DOWNLOADS 0/DOWNLOAD_DIRNAME 11，progress.json 1313B md5 `c8a9a147…`，冷启动 2587ms）；手势引导 B1–B8 通过（升级后签名空；禁漫条漫首进整条菜单、签名 `0|0|0|0|0|20|PREV|MENU|NEXT`；DEFAULT 下 E-Hentai 翻页书不重弹；RTL/LTR/自定义/水平反转三列与读屏位置词正确；点中心关闭后与未开引导截图 sha256 相同；返回键只关引导；换章/重进不重弹；亮度采样约 5.8s 可见；设置预览可重开/English；uiautomator role=Button；旧新用户叠加层首进未出现）；关于页/更新页版本与检查更新无崩；logcat 36,781 行 FATAL/ANR/AndroidRuntime=0；最终 DB PROGRESS 19/HISTORY 21/GALLERIES 49（差异仅新读 `('eh',4416523)`）、progress.json 1455B/22 条。
- 发布回读：新仓 Latest=`v1.0.348`、非草稿非预览、tag→`b82d6b5`、附件 13,596,224 字节、digest 与下载重算 sha256 `e4587cee…0dc68` 一致、正文 `SHA256:`/`BUILD_TIME: 1797676489`/`COMMIT: b82d6b5` 三行齐；旧仓 latest 仍 `v1.0.236`。
- 发布后合并审计文档分支 `docs/i18n-a11y-audit-1219`（`bafa915` → `498b261`）。

**未验/遗留**

- 1.0.348 未验：TalkBack 实际朗读与动作标签朗读；200ms 淡入淡出观感；升级后首进当次瞬时截图；双击缩放/长按快捷条回归；其它阅读模式引导画面；360dp/2.0 大字体/横屏/极暗页面；旧「每次进入显示点按区域」组合；繁中/日文预览；`publish-release.ps1 -DryRun` 现场复跑、GitHub Actions 真实运行、自定义源更新下载真机。
- 观察（非阻断）：OBS-348-01 禁漫条漫从第 1 话切第 2 话后左侧残留约 137px 灰带与竖排「上一话」、页码 1/52 叠在画面上，上滑一次恢复（未对照 1.0.342 是否固有，与引导无关，下批先查）；OBS-348-02 未绑定中间区保留极淡空框；OBS-348-03 英文读屏串略拗口；OBS-348-04 引导等首图 Ready 后才开始 6 秒计时（符合预期）。
- 32 条清单剩余：E-Hentai 详情统一（待所有者定两处，推荐 1A+2A）、#16b 区块顺序与旧硬编码文案清理、#17/#23 多话章节、#22 阅读器长按快捷条、#29 收藏两轴、#31 简繁清理与 #32 无障碍（已有 `I18N-A11Y-AUDIT-1219.md`，从 P0 起分批）、#9 余源、圆角微调、本地/全站搜索历史 UI 开关、主题 Phase 1/2、错误提示少量页面、合集 reload 竞态等。

## 2026-12-19 · 1.0.359（四语资源 P0、共享返回键读屏名称、三处硬编码修复；1.0.356 候选需修后取代）

**背景**：1.0.348 发布后 18:00 三线并行：铁匠 `chore/i18n-p0`、码匠 `fix/a11y-p0-back`、皮匠盘点 `docs/design/I18N-A11Y-AUDIT-1219.md`（UI 硬编码 615 处/59 文件、错误 87 处；资源缺 key zh-CN 17/zh-TW 194/zh-HK 335；a11y 缺口 24 组/33 处；分 P0–P3）。1.0.356 候选被质检判**需修**（3 项硬编码），修复后 1.0.359 复验「可发布」，12-19 21:09 CST 发新仓 Latest（`58496ac`，sha256 `ea283666…3c40`）。

**决定**

1. 四语资源 P0（`28db46b`、`fe83b23`）：补齐缺 key 到四语同集（1057 → 后加修复共 1095）；zh-rCN 补 17（其中 12 个来源分类/站名原文按 base 原样 + `translatable="false"`，不设豁免）、修 `jm_comments`/`jm_comment_empty`；zh-rTW 补 193 并修 4 条升降序（`title_asc/desc`、`page_count_asc/desc`）、`閥值→閾值`、下载通知 `下載成功：%s`/`下載失敗：%s`；zh-rHK 补 334、统一 29 条术语（登入/設定/連結/檔案/資訊/載入/帳號/網絡）；base 6 处 Favourite→Favorite、`logs_hint`→`hentaiworld-*.log`/`crash-*.log`；删除 base/zh-rCN 重复 `nhentai_favorites` 的 `%1$d favorites` 死条目（无调用方，moko 原先生效的是保留的标题值）；`app_link_not_verified_message` 三语旧名 EhViewer→HentaiWorld。新增 `tools/check-i18n.ps1`（XML/重复/key 集/占位符多重集含 `%2$.2f`/12 项来源字面量，失败 exit 1）。
2. 共享返回键读屏名称（`9e0bcdf`）：`NavigationIcon.kt`（36 页共用）与 `DetailChrome.kt`（五源详情）返回图标复用 `search_back`（Back/返回）作 `contentDescription`，不改资源、布局与点击；E 站旧详情经共享入口顺带受益。
3. 1.0.356 三个必须修项（`8ff67b3`）：DEF-356-01 禁漫评论区（`JmDetailScreen`/`JmCommentsScreen` 全部接入资源，复用 `jm_comments`/`jm_comment_empty`）；DEF-356-02 收藏页空态与同步按钮（`UnifiedFavoritesScreen`）；DEF-356-03 哔咔登录墙（`PicacgListScreen`）。共 15 个新 key。为免复验同屏再遇简体，追加 `9802bf3`：`UnifiedFavoritesScreen` 其余消息/对话框/Snackbar 全接资源，`PicacgListScreen` 五种标题组合/搜索提示/周期名/收藏空态/无结果接资源，`PicacgShared.picacgPeriodLabel` 改 `@Composable`（+23 key）。两笔均只动目标文件 + 四语资源，其它硬编码（`PicacgAccountScreen`、`JmLoginScreen`、`JmFavoriteScreen`、`CategoryPageScreen` 等）留 P1。
4. 发布沿用既有约定：1.0.356 候选未发布；1.0.359 质检复验可发布后回读 Latest/非草稿非预览/tag→`58496ac`/附件 13,621,224 字节/digest 与下载重算 `ea283666…3c40` 一致/正文三行齐/旧仓仍 `v1.0.236`；notes `out/release-notes-1.0.359.md`。

**验证**

- 集成：main `7a138e6`（返回键 CD）→ `35ae189`（四语 P0，count 356）→ `58496ac`（硬编码修复，count 359）；spotless 通过；app 132 suites / 843 tests、core:common 32 / 318、core:data 21 / 215，0 失败；`check-i18n.ps1` PASS（四语各 1095 key，占位符 3285 项 0 不一致）。
- 巡检：`28db46b`、`fe83b23`、`9e0bcdf`、`8ff67b3`、`9802bf3` 均「可合并，无必须修」（含独立核对 `nhentai_favorites` 调用点、占位符、`picacgPeriodLabel` 调用点、译文抽样）。
- 质检：1.0.356（`out/qa-1.0.356/REPORT.md`）需修 3 项，其余通过（身份/升级、13 页返回键 uiautomator `返回`/`Back`、四语资源大部分抽验、日志/关于/更新页）；1.0.359 复验（`out/qa-1.0.359/REPORT.md`）**可发布**——DEF-356-01 简中/英文实测、DEF-356-02 English/TW/HK 空态与同步结果实测、DEF-356-03 HK/English 登录墙实测通过；1.0.356→1.0.359 升级保数据（DB v27/ok、PROGRESS 20/HISTORY 22/GALLERIES 50/DOWNLOADS 0/DIRNAME 13，progress.json 1517B md5 `f7606322…`）、冷启动 2133ms、语言切换 6 次正常、logcat 14,982 行 FATAL/ANR/AndroidRuntime=0。
- 发布回读：新仓 Latest=`v1.0.359`、非草稿非预览、tag→`58496ac`、附件 13,621,224 字节、digest 与下载重算 sha256 `ea283666…3c40` 一致、正文 `SHA256:`/`BUILD_TIME: 1797684406`/`COMMIT: 58496ac` 三行齐；旧仓 latest 仍 `v1.0.236`。

**未验/遗留**

- 1.0.359 未验：TalkBack 实读返回键/引导；1.0.356 未验项沿用（`Syncing…` 瞬态、取消收藏确认框、禁漫评论空态/匿名/图片评论、HK 评论区、哔咔未登录时列表标题/搜索提示不可见）。
- 译文风格待母语审校：zh-rHK `分辨率/元數據/默認/下載延時/歸檔檔案` 等与 HK 其它处不一致；zh-rTW 新排序标签全角括号 vs 相邻时间项半角；HK `unified_favorites_remove_local_failed` 用「本地記錄」而同批空态用「本機」；英文 `%1$s comments`/`Synced %1$d items` 无单复数。
- 旧名 `EhViewer` 残留：`download_service_label`、`settings_about_declaration_summary`、`settings_about_declaration`（`translatable="false"`，疑上游声明，待所有者定是否保留）、ja `app_link_not_verified_message`。
- 仍硬编码中文留 P1/P2：#31/#32 审计 P1 共享骨架/主路径、P2 源内旧区块（`PicacgAccountScreen`、`JmLoginScreen`、`JmFavoriteScreen`、`CategoryPageScreen` 等）与错误消息、P3 WebDAV/更新/阅读器/导入导出。
- OBS-348-01 复核结论：禁漫条漫切话后左侧约 137px 灰带与「上一话」是按设计的 52dp 全高 28% 黑底边缘提示（`ReaderScreen.kt`，1.0.342 已存在；上滑后 `canScrollBackward=true` 自然隐藏），不是缺陷；是否收窄/首屏自动消失属 UX 取舍，可交皮匠评估。
- 32 条清单剩余：E-Hentai 详情统一（待所有者定两处，推荐 1A+2A）、#16b、#17/#23、#22、#29、#31 P1+、#32 P1+、#9 余源、圆角微调、本地/全站搜索历史开关、主题 Phase 1/2、错误提示少量页面、合集 reload 竞态等。

## 2026-12-19 · 1.0.370（四项共享待办清零、八语种 304 键补译、公开说明兼容修正）

**背景**：用户 21:33 问“还有四项待办是什么”，我误把 21:36“都清掉呗”执行成清空待办；用户纠正“我的意思是都完成掉。。。。。不是直接删掉。。”后，恢复 4 项共享待办并逐项修完。三路：码匠 `fix/todo-cleanup-1219`、铁匠 `fix/todo-cleanup-core-1219`、质检真实更新说明验证（发现 DEF-U18-01，`>` 引用块原样显示）；巡检逐笔复核（译文 7 处必须修，修正后通过）。合并 main `cb0e67e`→`142ca2c`（count=370 → 1.0.370/10370），12-19 22:59 CST 发布新仓 Latest（sha256 `03b5fcf0…f7849`）。发布后活验证发现 DEF-PUB-01：旧客户端 1.0.359 无法渲染新语法，公开说明改为旧版兼容写法并复验通过。

**决定**

1. 共享待办“清掉”= 真做完再勾，不是删除列表。四项待办保留到 1.0.370 质检复验通过后才勾选，完成证据见 `docs/ACCEPTANCE.md` 1.0.370 节。
2. 列表卡片圆角：去掉 8 处列表/结果/收藏卡片外层 `Column` 的 `MaterialTheme.shapes.medium` clip，封面自身圆角和角标保留，底部页数/话数行不再被裁；nhentai 读到一半的进度条补 `matchParentSize().clip(shapes.medium)`。卡片外层 ripple 直角记为可接受观察。绅士漫画合集搜索卡片 0P 核对为既有 `pageCount<=0 && chapterCount>0` 只显 N 话规则覆盖，不改代码。
3. 竞态/导航：`HtmangaListViewModel` 以 `HtmangaListRequestGate` 代次 + `listVersion` 隔离旧请求/旧补页；`SearchPageScreen` 四条 route 统一单次 `navigate(...) { popUpTo(SearchPageScreenDestination) { inclusive = true } }`；两个搜索框清空后 `clearFocus()` + 收起键盘，系统返回一次退出搜索。
4. `ReleaseNotesMarkdown` 新增 `>` 引用块与 `[文字](http/https URL)` 链接解析（主机段校验、括号配对、非法/畸形保持原文），新增 9 条测试。该能力供 1.0.370+ 客户端渲染后续说明；本版公开说明不用新语法（见第 6 条）。
5. 底层：`PausedProgress` 在 `STATE_NONE && pages>0` 时即使 `finished==0` 也返回「已暂停 · 0/y」，与下载筛选一致；`JmSearchCode.albumIdForUnifiedSearch` 先去前导零再校验 5–9 位有效数字（`0001363528`→`1363528`，`00000`/`00001234`/10 位拒绝）；新增 `SourceGalleryMerge.mergeSourceGalleryPage` 供 hitomi/哔咔分页去重；`SourceResearchViewModel.albumLookupFailed` + `shouldRetryJmOnAllRetry` 使专辑查询异常后 `retry()` 重拉禁漫。403/429 治理静态核对 `Updater`/`AppUpdater` 已实现新仓优先、失败/404 回退旧仓、限流文案优先保留，无代码改动。
6. **公开 Release 说明兼容策略（DEF-PUB-01）**：`v1.0.370` 说明初稿用了 `>` 与 `[文字](URL)`，1.0.359 客户端（旧解析器）在启动更新弹窗与更新页原样显示标记。运行中版本不会立刻升级到 1.0.370 的新解析器，因此公开 Release 正文在旧客户端淘汰前只使用旧解析器支持的语法（标题 `#`、列表、粗体、行内代码、纯文本 URL），不在正文写 `>` 引用块或 Markdown 链接；新解析器能力保留，等客户端基线升级后再在公开正文启用。已修改线上 `v1.0.370` 正文为旧版兼容纯文本（首段普通段落、上一版行裸 URL），三行机器字段与附件不变，1.0.359 降级复验通过；1.0.370 新解析器仅单测覆盖（更新页不展示当前版本说明，活验证顺延到下一版）。
7. 8 语种补译：ja/ko/de/es/fr/nb-rNO/th/tr 各补 1.0.247 以来新增 304 key（2432 行），7 处明显误译与若干低风险用词已修；1.0.247 前旧缺口 4016 条仍回退英文，新译未经母语审校。
8. 发布脚本 `tools/publish-release.ps1` 的 Latest 回读从 `gh release view --json isLatest`（旧 gh 不支持）改为 `gh api releases/latest --jq .tag_name` 并检查退出码/空输出/tag 一致；`5263168` 巡检复核可合并，合并 main `f8eb302`，下次发版验证完整写路径。
9. 发布沿用既有流程：质检复验可发布 → 推送 main → 发布并回读（Latest/非草稿非预览/tag→`142ca2c`/附件 13,740,964 字节/digest 与下载重算 `03b5fcf0…f7849` 一致/正文三行齐/旧仓仍 `v1.0.236`）；notes `out/release-notes-1.0.370.md`。

**验证**

- 集成：`check-i18n.ps1` PASS（四语各 1095 key、占位符 3285 项 0 不一致）；`spotlessCheck` 通过；app 134 套 861 条、core:common 32 套 318 条、core:data 21 套 215 条，0 失败/0 错误/0 跳过。
- 巡检：`1990370`/`e9f4b20`/`bca723e`/`ebb769c`/`c66f052`「可合并，无必须修」；`d5d4ab5`「代码可合并」；`ffaf265` 译文 7 处必须修，`01e77d9` 修正后「可合并，无必须修」；`5263168`「可合并，无必须修」；低风险（ripple 直角、`findClosingParen` 未配对/嵌套标签回退原文、isLinkUrl 仍启发式、空引用行切成两块、hitomi/哔咔 reload 同类竞态）已记 KNOWN-ISSUES。
- 质检 1.0.370 候选（`out/qa-1.0.370/REPORT.md`）**可发布**：身份/升级（1.0.359→1.0.370 保数据，冷启动 2604ms，APK 哈希测后不变）；卡片圆角逐源 + 合集只显 N 话无 0P + nhentai 25/45 进度条圆角；Htmanga 快切分类 4 次 page 0 loaded 无回写/卡死；四条 route 单次导航与清空后 BACK 一次退出；x=0 暂停 `已暂停 · 0/22`、筛选一致；`0001363528`→JM1363528、`1234567890` 回退关键词；hitomi 上滑 6 屏 38 新标题 0 重复；日语抽检；关于/更新页/冒烟；logcat 26,919 行 FATAL 0/ANR 0/AndroidRuntime 0。
- 发布后活验证：1.0.359→1.0.370 弹窗/更新页在说明修正后复验 PASS（无字面 `>`、无 `](`、首查即发现 1.0.370）；下载 13,740,964B / sha256 一致、系统安装升级成功、数据与测前一致；logcat 13,909 行 + 修正复验 9,578 行均 FATAL 0/ANR 0/AndroidRuntime 0。
- 发布回读：新仓 Latest=`v1.0.370`、非草稿非预览、tag→`142ca2c`、附件 13,740,964 字节、digest 与下载重算 sha256 `03b5fcf0…f7849` 一致、正文 `SHA256:`/`BUILD_TIME: 1797689940`/`COMMIT: 142ca2c` 三行齐；旧仓 latest 仍 `v1.0.236`。

**未验/遗留**

- 1.0.370 未验：哔咔列表/收藏卡片（登录墙）；`00000`/显式前缀实点；专辑查询失败实机注入；绅士漫画触底加载更多/刷新；其余 7 语种实机（仅静态/自报）；`>` 引用块/链接新解析器真机渲染（新客户端更新页不展示当前说明，顺延到下一版）；TalkBack、大字体、深色、横屏；发版脚本完整写路径待下次发版验证。
- OBS-PUB-01：降级 1.0.359 后首次手动检查更新曾显示「已是最新」，约 1.5 分钟后重试即发现 1.0.370（推断新仓请求瞬时失败后回退旧仓 v1.0.236），修正复验时首查即发现 1.0.370；未再复现，也未定位根因，后续发版留意。
- 1.0.247 前 8 语种旧缺口 4016 条（ja 219 / ko 511 / de 487 / es 496 / fr 481 / nb-rNO 603 / th 502 / tr 717）仍回退英文；新补 304 条未经母语审校。
- 巡检新发现 hitomi/哔咔列表加载中切分类的同类 reload 竞态（非本次引入，未改，留后续统一）。
- 32 条清单剩余：E-Hentai 详情统一（待所有者定两处，推荐 1A+2A）、#16b、#17/#23、#22、#29、#31 P1+、#32 P1+、#9 余源、本地/全站搜索历史开关、主题 Phase 1/2、错误提示少量页面等。

## 2026-12-20 · 1.0.378（用户录屏四项修复：标签比例/菜单锚点/搜索胶囊/标签跨源搜索）

**背景**：用户 12-19 23:40 发 28 秒录屏，指出详情页标签比例差、右上角 ⋮ 菜单从屏幕中间弹出、点标签进入的列表页搜索条字体被裁、切换源标签只有高亮变化而列表不变（“在 E 站都好好的，一切源全都烂”）。项目负责人逐帧核对录屏（`user-video-1219`），确认四处根因并派工：码匠 `fix/detail-tag-video-1219`（`a28e942` + `e63c41e`）、铁匠 `fix/tag-query-mapping-1219`（`f6306b0`）；巡检两轮审查（首轮 3 项必须修，修正后均可合并）；合并 main `cf8a8e4`→`a0d9462`（count 378 → 1.0.378/10378），12-20 01:38 CST 发布 Latest（sha256 `ebe43152…e1246`）。

**决定**

1. **详情标签/作者点击统一走跨源结果页**：五源（Hitomi、nhentai、绅士漫画、禁漫、哔咔）详情标签/作者不再各进单源 `*ListScreen`，统一改为 `SourceResearchScreenDestination(source = 当前源, query = 原生/清理后的查询, displayQuery = 标签名)`，与 E-Hentai 标签点击一致；结果页顶部源 chips 通过 `SourceResearchViewModel.switchTo` + `QueryMapping` 真正按目标源重搜。新增 `detailTagSearchQuery` 纯函数统一 trim/空名兜底/nhentai 原生命名空间。
2. **nhentai 原生查询映射（铁匠 `f6306b0`）**：实测 nhentai `/api/v2/search` 原生支持 `tag:/artist:/parody:/character:/group:/category:/language:`；`QueryMapping` 目标 nhentai 时保留这些命名空间并清洗 E 站引号/`$`，多词值**不加引号**（实测加引号 `character:"hakurei reimu"` 返回 0，不加引号 2215）；`SearchTermParser.NAMESPACES` 加 `category`；其它命名空间（如 `female:`）仍降级裸词+提示；`-排除` 仍判不支持；`language:` 不再判不支持。
3. **未知来源（禁漫）不按画廊编号处理**：`researchSourceOfSiteKey(JM/未知)` 返回 `null`、`SourceResearchViewModel.origin` 可空；`QueryMapping.map` 仅在 `origin != null` 时启用纯数字画廊编号语义；禁漫标签/作者（包括纯数字文本）进统一结果页按关键词搜五个源，不报 `GALLERY_ID`；禁漫段自身仍由 `JmSearchCode.albumIdForUnifiedSearch` 处理编号。`SourceSearchApi` 单源入口保留 EH 兜底（仅测试调用）。
4. **压栈列表页不再显示点不动的源标签条**：新增 `hostedSourceTabStrip()`，仅当 `LocalSourcePager.current != null`（首页 pager 托管）时返回 `SourceTabStrip`；五个源 ListScreen 与 Favorites 压栈页置 `topStrip = hostedSourceTabStrip()`；首页 SourcePager 的源标签条仍由 pager 真正换页。未改 Favorites 的“按源筛选收藏”语义（本来没有，仅去掉死控件）。
5. **详情右上角菜单锚定顶栏按钮**：新增 `DetailTopBarMoreMenu`，把 ⋮ `IconButton` 与 `DetailMoreMenu` 放进同一 `Box` 作锚点；五源详情顶栏全部改用，删除 `DetailInfoHeader.titleMenu` 槽与参数透传；标题长按仍打开同一菜单（锚在右上角）。菜单项、顺序、分享/跨源搜索等回调不变。
6. **标签视觉对齐 E-Hentai**：`DetailTagChip` 去掉 `minimumInteractiveComponentSize()`，与 E 站 `GalleryTag.BaseRoundText` 同样为外 4dp、内 h12/v4、`labelLarge`、64dp 圆角；五源 FlowRow 去掉额外 6dp 间距；Hitomi/Nhentai 保留左侧组名 + 右侧值列并给组名 4dp 外距；Htmanga/JM 紧凑 FlowRow；Picacg 纯文本标签改为可点/长按复制的 `DetailTagChip` FlowRow。触控热区约 28dp 高（同 E 站），保留 `Role.Button`/`onClickLabel`/`onLongClickLabel`/长按复制菜单。
7. **折叠搜索胶囊统一并显示搜索词**：`SearchBarScreen` 折叠态不再在 48dp 高度里塞 M3 SearchBar（最小约 56dp，placeholder 上沿被裁），统一为首页同款自定义胶囊；`collapsedSearchLabel` 优先显示 `searchFieldState.text`（非空）→ `title` → 搜索提示，单行省略；有 `onOpenSearchPage` 的页面点胶囊仍跳独立搜索页，否则 `onExpandedChange(true)` 展开 M3 SearchBar 并用 `FocusRequester` 在展开后一帧聚焦；保留 `collapsedLeadingIcon`/`trailingIcon`（下载多选、历史清除等）。
8. **公开 Release 正文继续只用旧客户端兼容语法**（承接 1.0.370 DEF-PUB-01）：1.0.378 发布说明不使用 `>` 行首引用块或 `[文字](URL)` Markdown 链接，只保留标题/列表/粗体/行内代码/纯文本；发布后回读确认 `notes_quote_line=false`、`notes_md_link=false`。
9. **发布流程事故与修正**：本机仓库 local config 中 `http.https://github.com.proxy = http://127.0.0.1:7890` 在 01:40 后 TLS 握手失效（URL 专用配置覆盖环境变量与普通 `http.proxy`）；`gh` 走可用 `7897` 先创建了 Release，导致 tag `v1.0.378` 一度指向旧 remote main `1e3972b`。随后改用 `git -c http.https://github.com.proxy=http://127.0.0.1:7897 push origin main` 把 main 推到 `a0d9462`，再用 GitHub API `PATCH git/refs/tags/v1.0.378` 把 tag 移到 `a0d9462` 并回读 main/tag/release/资产一致。后续 `git push` 应带该 URL 级 `-c` 或更新本机代理配置；发布前先确认远端 main 已到目标提交再创建 Release（脚本可考虑后续改进为“先校验远端 main == 本地 HEAD”）。

**验证**

- 集成：`check-i18n.ps1` PASS（四语各 1095 key、占位符 3285 项 0 不一致）；`spotlessCheck` 通过；app 136 套 868 条、core:common 32 套 323 条、core:data 21 套 215 条，0 失败/0 错误/0 跳过。
- 巡检：`a28e942` 需修 3 项（nhentai category/language 裸词、JM 来源回落 EH、折叠胶囊不显示已生效搜索词）；铁匠 `f6306b0` 可合并；`e63c41e` 修正后与 `f6306b0` 一起复核可合并（nhentai 七类命名空间保留、JM origin=null 不判编号、折叠胶囊词→title→hint、Favorites 死源条）。
- 质检候选（`out/qa-1.0.378/REPORT.md`）**可发布**：身份/升级（1.0.370→1.0.378 保数据、冷启动 2683ms、APK 哈希不变）；四源标签比例/长按菜单、四源 ⋮ 菜单锚点与长按标题、分享面板、使用标题跨源搜索；Downloads 折叠胶囊/展开聚焦/关键词显示/清除回落/am kill 恢复；Hitomi `female:nakadashi` 统一结果页并切 hitomi/nhentai/绅士漫画/哔咔/禁漫 均真实换源（E 段因限流报原文）；nhentai `language:english` 保留无“不支持”、`category:doujinshi` 降级提示、`big breasts` 多词 50 条、`tag:big breasts` 换 hitomi 有结果；绅士漫画 `催眠`、禁漫 `青年漫` 47 条无 GALLERY_ID、作者 `米蔵` 均通过；收藏/禁漫压栈无源标签条、首页源条正常；logcat 35,963 行 FATAL 0/ANR 0/AndroidRuntime 0；最终 PROGRESS 21/HISTORY 23/GALLERIES 51（+1 冒烟阅读）、progress.json 1649B md5 `b294972e…`。
- 发布回读：新仓 Latest=`v1.0.378`、非草稿非预览、main 与 tag 均 `a0d9462`；附件 13,740,964 字节、digest 与下载重算 `ebe43152…e1246` 一致；正文三行 `SHA256`/`BUILD_TIME: 1797698316`/`COMMIT: a0d9462` 齐、无行首 `>`/Markdown 链接；旧仓 latest 仍 `v1.0.236`。
- 发布后活验证（PASS，`out/qa-1.0.378/REPORT.md` 追加节）：1.0.370→真实 v1.0.378 启动更新弹窗与更新页对 5816 字符正文渲染干净（首段普通段落无 `>`、`](`/`**`/`###` 原文泄漏 0、行内代码/列表/粗体/三行机器字段正常）；直连下载一次 Connection reset（环境），切 7897 重试成功，update.apk 13,740,964B / sha256 与线上一致，系统安装升级 1.0.378，数据与测前一致（DB v27/ok、0/11/21/23/51、progress 1649B `b294972e…`）；关于/更新页显示正常，logcat 18,802 行 FATAL 0/ANR 0/AndroidRuntime 0。

**未验/遗留**

- E-Hentai 出口 IP 当时被限流封禁（ban 约 13 小时）：E-Hentai 实时列表、E 详情标签对照、E chip 段未实测（静态/单测覆盖）；解除后需补测并在 KNOWN-ISSUES 记录。
- 哔咔详情受登录墙阻塞：哔咔详情标签比例、⋮ 菜单锚点、标签点击/换源未实机；纯数字禁漫标签/作者实机样本未构造；HistoryScreen/NhentaiHistory 仓内无导航入口未验；Downloads 多选 leadingIcon（无下载项）未验；大字体/窄屏/深色/TalkBack 未验。
- 观察：统一历史是展开输入框且 × 收起即清关键词；Gboard 回车需两次（条内箭头一次）；禁漫详情首次加载约 90 秒；`tag:big breasts` 换 hitomi 无提示直接有结果；限流错误可在 E chip 展开原文；折叠胶囊显示 `searchFieldState.text`（含未提交草稿）；标签触控约 28dp（同 E 站）；`docs/CATEGORY-SOURCES.md:50` 已更新，`CategoryCatalog.kt` 注释仍旧口径；release 脚本仍缺“远端 main 是否等于本地 HEAD”校验。
- 原有遗留：E-Hentai 详情统一待所有者定两处（1A+2A 推荐，t_8880f94c/t_c15f6e52）、#16b/#17/#23/#22/#29/#31 P1+/#32 P1+、1.0.247 前 8 语种旧缺口 4016 条未母语审校、OBS-PUB-01 首次手动检查瞬时「已是最新」等。

## 2026-12-20 · 1.0.388/1.0.390 数据可靠性专项（四个 P0 + WebDAV 带前缀地址修复）

**背景**：用户 12-20 10:29 贴入外部对 v1.0.378 的只读复审（1355 行）。负责人逐项读代码确认四个 P0 属实（非误报），按用户优先级「数据安全与完整性 ＞ 稳定性 ＞ 使用体验 ＞ 性能 ＞ 视觉 ＞ 新功能」先修 P0；其余 P1/P2/UI 建议未照单全改，留待逐条核实并把需所有者定的单列。

**决定**

1. **P0-01 进度快照**：`ProgressStore.flush()` 未加载/无改动不写；写盘返回 `NO_CHANGES/WRITTEN/FAILED`；并发 `flush()` 必须等待已 prepare 的在途写完成并按最新结果返回（巡检发现的并发等待漏洞由码匠 `2c4582f` 补上）；读/解析失败先把原文件改名隔离 `.corrupt-<ts>` 再写新文件，隔离失败拒绝写；写失败保留 dirty 可重试；每次 `bind` 独立代次防止旧 drain 串写。调用方 `ReaderScreen` FAILED 记警告、`ReadingProgressResetter` 计入失败；`EhSyncStore` 的 flush 返回值仍未处理（低风险后续）。
2. **P0-02 历史同步**：`SyncLocalLog` 不再从 HISTORY 快照缺失推断删除；只有显式删除 journal 的已确认记录才生成 DEL。`HistoryDeleteJournal` 两阶段持久化（intent → DB 删除成功后按 token committed）、文件头独立持久化单调 `nextToken`、损坏 fail-closed；`EhDB` 四个历史删除入口全部接入。同步先读 pending 再拍快照，墓碑用真实删除时间；应用墓碑前复核最新本地行、`localTime >= 墓碑时间` 跳过，并用 `TIME < :before` 原子 SQL；`remember` 对本轮未覆盖/不一致的 HISTORY 行不写上次状态以在下一轮补 SET；过期墓碑（>90 天）保持原语义不误推 SET。已知残留：时钟回拨/设备时钟偏差、删除失败未确认 intent 不自动清理、JSON 来源历史清空与 `SyncConflictAction.keepLocal` 既有边界不在本轮范围。
3. **P0-03 WebDAV 写保护**：`WebDavClient.stat` 仅明确 404 返回 null，其余异常/207 缺目标/解析失败抛错；`SyncEngine` 在 stat/GET 出错、远端大小不一致、远端日志损坏时一律中止且不 `remember()`；远端存在且要写时先 GET 校验，确认本地日志可覆盖/吸收后才 PUT；恢复后下一轮补推。本轮不做 ETag 条件写/多版本快照；远端真实半行损坏会 fail-closed 中止（旧版可覆盖修复，需人工清理）。
4. **P0-04 日志开关与隐私**：`AppLog` 全路径受开关控制，关闭时丢弃未写外部缓冲并取消定时刷新、重开不补写；`LogcatLogger`/外部 crash 文件纳入 `log_enabled`+`save_crash_log` 总闸；搜索词记长度+短哈希、URL/URI 只留 scheme+authority、请求 URL 只留 scheme+host、评论只记 digest，移除用户名/标题/作者/图片/分类等。**默认值不改（`log_enabled`、`save_crash_log` 仍默认 true）**；是否默认关闭日志/崩溃诊断留所有者决定。残留：切换瞬间极窄窗口、启动早期日志丢弃、`save_crash_log=false` 时 `AppLog` 内部崩溃仍只看 `log_enabled`。
5. **DEF-388-01 WebDAV 带前缀地址**：质检在 1.0.388 候选上用 mock 实测带 `/dav` 前缀时本机被当第二台设备、请求 `/dav/dav/...` 404；结论 **暂不可发布**。修复：`WebDavClient` 将 `list()`/`stat()` 的资源路径统一归一为 client 相对路径（兼容绝对前缀/完整 URL/相对 href、URL 编码与尾斜杠），`SyncEngine` 自身目录过滤/设备计数/多设备拉取/删除传播按单层 base 工作。`7ac9f22` 合入后版本 1.0.390；真实 Nextcloud/群晖与双真机未验，反向代理改写为另一绝对前缀/相对 href 以 basePath 开头的边界不保证。
6. **发布与验收**：1.0.388 候选保留不发布；1.0.390 经质检复验可发布（`out/qa-1.0.390/REPORT.md`）。本轮 `git push` 使用 `-c http.https://github.com.proxy=http://127.0.0.1:7897`，`publish-release.ps1` 一次成功（exit 0）；发布后回读 main/tag/latest/asset/下载哈希/正文三行与无行首 `>`、`](` 均通过。发布说明只用旧客户端兼容语法（承接 DEF-PUB-01）。
7. **未处理项**：复审其余 P1（统一收藏取消语义、FavoriteSync 重复/分页、SearchPage 历史清空计数、UnifiedHistory 300/500 限制、SourceResearch 自动翻页判定、E 站错误重试/限流、错误页可操作按钮）与 P2/UI 建议（下载/同步性能、发布脚本校验与先草稿后发布、两套更新逻辑、首页顶部收敛、全部源预览、隐私模式、阅读中心等）留下一批；需所有者定的（日志默认值、跨站取消收藏选项、首页改版、隐私模式等）单列征求意见。

**验证**

- 集成：`check-i18n` PASS、spotless 通过；app 139 套/893 条、core:common 32/323、core:data 22/243 全过（0 失败/0 错误/0 跳过）。
- 巡检：码匠 `2660b25` 需修 1 项并发 flush 等待 → `2c4582f` 复核可合并；铁匠 `93b6998` 需修删除与快照交错 + 全局 Logcat/Crash 直写 → `9196bde` 仍漏 record 沿用旧 committed、同步中重加被本轮 DEL 删 → `0238550` token 复用 ABA、过期墓碑误补 SET → `f8936b9` 复核可合并；`7ac9f22` 复核可合并；每轮均未复跑测试（计数为成员自报，最终集成由负责人全量重跑）。
- 质检 1.0.388（`out/qa-1.0.388/REPORT.md`）：暂不可发布（仅 DEF-388-01）；P0-01/02/03/04 实测 PASS（进度只在真实变化写盘/损坏隔离、清空历史 journal→远端 DEL→重加 SET 保留、WebDAV 500/401/大小不一致/GET 失败/损坏日志均不覆盖并恢复补推、日志关闭全静默/开启仅摘要）；未验超时、PUT 失败、真实双设备、并发重加、删除失败注入、SAF 镜像、评论摘要等。
- 质检 1.0.390（`out/qa-1.0.390/REPORT.md`）：可发布；DEF-388-01 修复在 `/dav`、Nextcloud 编码 base 实测通过（设备数=1、单层前缀、无 `/dav/dav`、无重复编码）；mock 放另一设备 ops 后成功 GET 200 并显示 2 台，SET 写入本地历史、DEL 删除本地 htmanga 行；根地址与 stat 500 写保护、P0 关键回归、hitomi/nhentai 详情与 Downloads 胶囊冒烟通过；logcat FATAL/ANR/AndroidRuntime 0。
- 发布后活验证（PASS，`out/qa-1.0.390/REPORT.md` 第 8 节）：1.0.390 降级到 1.0.388 → 设 2027-01-25 12:00 冷启真实弹出「有新版本！/ 1.0.390」；弹窗与更新页渲染 4,476 字符说明干净（首段普通段落、标题/圆点列表/粗体/行内代码正常，字面 `**`/反引号/`###`/`](`/行首 `>` 均 0 命中，三行机器字段完整）；更新页下载 `downloaded 13757348 bytes`、系统安装升级 1.0.390/10390、firstInstallTime 与数据一致（DB v27/ok、0/11/21/23/51、progress 1649B `b294972e…`）；关于页 `1.0.390 (895ef1a)`，检查更新「已是最新版本」；logcat 10,556 行 FATAL 0/ANR 0（AndroidRuntime 190 行均来自 `uiautomator dump`）；环境恢复、APK 哈希未变。观察：弹窗下载授权后不自动续装需再点；弹窗路径不写 `Updater downloaded` 日志。
- 观察：OBS-388/390-01 progress 派生来源（hitomi/绅士漫画）被远端 DEL 删本地历史行后，重新打开统一历史会按旧进度回填（既有设计限制，旧进度未删、clear-marks 不同步）；WorkManager 退避期间「正在同步…」占住手动同步、失败轮 journal 提前转入本地 ops、同步合并补入 3 条 PROGRESS（见质检报告）。

**未验/遗留**（详见 `docs/KNOWN-ISSUES.md`）

- 真实 Nextcloud/群晖、双真机跨设备、WebDAV 超时/PUT 失败、远端真实半行损坏恢复、Room DAO 绑定真机测试；E-Hentai 实时段受出口 IP 限流，哔咔受登录墙；应用内「已是最新」已在发布后 1.0.390 上实测通过（候选期曾因 GitHub API 限流未验）。
- 时钟回拨/设备时钟偏差、删除失败 intent 不自动清理、JSON 历史清空非 HISTORY 墓碑、`SyncConflictAction.keepLocal` 边界、WebDAV 无 ETag/多版本、日志切换窄窗口/启动早期日志丢弃、默认开关值仍开启待所有者定。
- 复审其余 P1/P2/UI 条目未处理。

## 2026-12-20 · 1.0.397（复审 P1 第一批：搜索历史清空计数、收藏同步去重/分页、错误态规范）

**背景**：外部复审剩余 P1；先做不改变使用习惯的低风险缺陷；需所有者定的三项（日志/崩溃诊断默认值、统一收藏取消弹窗、首页/全部源/隐私模式改版）未动。限流默认 30 秒倒计时由皮匠规范提出，加入待所有者清单。

**决定**

1. **搜索历史清空计数与范围对齐**（码匠 `7c70f02`）：搜索页与设置→隐私页统一全量读取去重历史，历史列表/「展开全部 N 条」/确认框「共 N 条」/清空范围同源；仍清空全部历史（不按关键词过滤）；不新增单条删除/时间范围/暂停记录功能。代价：进入搜索页全量读取去重历史，数万条规模性能未实测。
2. **收藏同步去重与按源分页**（铁匠 `f3bcb16`）：注册表循环跳过 EH（E 站只处理一次）；各源用真实结束信号翻页（nhentai `num_pages`、禁漫 `total`/20 条每页、哔咔 `SourcePage.hasMore`、E `next` 游标并检测重复游标）；去掉 50 条阈值与 3/10 页硬截断，单源 200 页安全上限并标不完整；未登录不计失败，失败/上限保留已导入并计入 `failedSources`，统一收藏页优先显示部分失败；跨页按源内 key 去重；接口新增 `fetchPage`/`pageInfo` 带默认实现保持兼容。
3. **错误态可操作规范**（皮匠 `11e90cc`）：`docs/design/ERROR-STATES-1220.md` 确认 10 条缺陷（P1 5 / P2 5），主因 `ErrorMapper` 的动作被 18 处列表/详情写死 `RETRY` 覆盖、三处统一列表错误区未传 handler；下一批按规范补回既有分类动作，不改入口/操作习惯；本轮只并入文档、不改错误 UI。
4. **待所有者决定（新增/维持，均未擅自实施）**：① 日志与崩溃诊断默认值（建议默认关闭，要排查时手动开）；② 统一收藏取消弹窗（建议默认「仅移除本地」，可选「同时取消站内账号」）；③ 首页顶部收敛、全部源每源预览 + 查看更多、隐私模式等改版（等缺陷批次完成后出具体方案）；④ 限流无 `Retry-After` 秒数时默认等 30 秒并显示倒计时（建议是，有秒数用源值）。

**验证**

- 集成：`check-i18n` PASS、spotless 通过；app 140 套/918 条、core:common 32/323、core:data 22/243，全过。
- 巡检：`7c70f02` 可合并（60 截断改为全量、确认/展开/清空同源、75 条与重复词测试通过；极大历史量首次加载/内存未实测）；`f3bcb16` 可合并（E 只处理一次、各源结束信号/去重/结果口径/接口兼容/22 条测试核对通过；真实账号分页、大收藏耗时未实测）。
- 质检 1.0.397（`out/qa-1.0.397/REPORT.md`）**可发布**：1.0.390→1.0.397 升级保数据（firstInstallTime 2026-12-10 18:34:58 保留、DB v27/ok、0/11/21/23/51、progress 1649B `b294972e…`）、关于页 `1.0.397 (00d2f93)`、冷启动 2125ms；真实 DB 注入 62 条得 85 条去重历史：搜索页折叠 9/展开「85 条」/确认「共 85 条」/清空归 0 并提示「已清空搜索历史」，输入 `qa-alpha` 仍共 85 条并清空到 0，隐私页同样 85 与归零、0 条边界正常、84→85 无卡顿/ANR；收藏同步无登录空态提示「没有可同步的收藏（未登录或站内为空）」无“失败”、logcat 未登录跳过、`FavoriteSyncTest` 22/22 与 `SearchPageUiStateTest` 11/11 通过；hitomi/nhentai 详情与 Downloads 胶囊冒烟通过；冒烟 logcat 28,597 行 FATAL 0/ANR 0、收尾冷启 432 行 FATAL/ANR 0；检查更新候选期间受 GitHub API 限流 BLOCKED。
- 发布回读：新仓 Latest=`v1.0.397`、非草稿非预览、tag 与 remote main 均 `00d2f93`、附件 13,773,736 字节、digest 与下载重算 `10590eb8…d187` 一致、正文 3,599 字符/42 行三行齐且无行首 `>`/Markdown 链接；旧仓 latest 仍 `v1.0.236`。
- 发布后活验证（PASS，`out/qa-1.0.397/REPORT.md` 第 J 节）：1.0.390 降级后日期 2027-01-25 12:00 冷启真实弹出「有新版本！/ 1.0.397」；弹窗与更新页对线上 3,598 字符/42 行正文渲染干净（`**`/反引号/`###`/`](`/行首 `>` 0 命中，三行机器字段完整）；下载 `downloaded 13773736 bytes`、系统安装升级 1.0.397/10397、firstInstallTime 保留、数据一致（GALLERIES 51→52 已定位为测试侧误触收藏并已恢复，非安装写入）；关于页 `1.0.397 (00d2f93)`；检查更新「已是最新版本」；logcat 全量 11,125 行 FATAL 0/ANR 0（AndroidRuntime 215 行均 uiautomator/monkey RuntimeInit），恢复后冷启 501 行 FATAL/ANR 0；环境/数据恢复、设备 APK 哈希与候选一致。

**未验/遗留**

- 真实 E-Hentai/nhentai/哔咔/禁漫账号多页收藏（>25/>50 条）与 E 登录态去重；大收藏同步耗时/断点；搜索历史数万条时首次加载/内存。
- OBS-397-01：Downloads 搜索胶囊提交的本地筛选词会写入全局搜索历史并计入搜索页条数/清空计数（既有行为，非本批引入，后续确认是否改走 LOCAL 作用域）。
- 错误态动作实现、统一历史 300/500 截断与先限数后筛选、SourceResearch 自动翻页判定、E 站错误重试/限流秒数透传、其余 P1/P2/UI 审计条目未处理。
- 1.0.390 已知限制沿用（时钟回拨下的历史重加判断、未确认删除 intent 不自动清理、JSON 来源历史清空非 HISTORY 同步墓碑、WebDAV 无 ETag/多版本、远端真实半行损坏 fail-closed、日志切换窄窗口等）。

## 2026-12-21 · 默认值/错误态/收藏取消/限流四项确认（1.0.424）

**背景**：1.0.397 后，所有者 12-21 就日志与崩溃诊断默认值、统一收藏取消语义、限流等待与未验 UI 改版逐项确认；按确认口径分拆数据层与 UI 两批实现，独立复核与质检后发布 1.0.424。

**决定**

1. 日志与崩溃诊断默认都关并分清职责：`log_enabled` 管普通日志（Logcat/AppLog/内部日志文件/SAF 普通镜像/RecentLog），`save_crash_log` 只管崩溃诊断（内部 `files/crash`、外部 crash、hprof）；已存用户值不覆盖；SAF 崩溃副本需两开；内部 logs/crash 7 天清理与开关解耦；外部 crash 维持保留最新 10 个。四语文案同步。
2. 统一收藏取消默认「仅移除本地」：同步源（E/nhentai/禁漫/哔咔）写本地隐藏标记 `files/favorites/hidden.tsv`（不参与导出/导入/WebDAV），同步快照/SET/DEL/remember 全链路排除隐藏槽位，重新收藏清标记；nhentai/禁漫/哔咔额外提供警示色「同时取消{来源}站内账号收藏」，失败或未登录本地与标记不动，站内成功但本地清理失败不冒充成功；纯本地源 hitomi/绅士漫画不显示第二项；默认主按钮实心 48dp 且默认焦点在弹窗自身按钮组合内请求；操作中禁用且不可关闭。
3. 限流能解析就精确：解析 `Retry-After`（秒/HTTP-date）、`X-RateLimit-Reset`、E ban 文本；解析不到才 30 秒兜底并显示「约 30 秒后」；倒计时基于单调时钟、饱和防溢出、>365 天显示长等待并继续禁用；只禁重试类动作（RETRY/RETRY_LATER/RETRY_CURRENT_PAGE），保留返回/换源/去登录/下一页/查看已下载，不自动重试；新错误唯一 token 使连续同秒数重新计时；覆盖列表/详情/阅读器/更新页及既有错误态页面；首次实现后发现更新页下载 429 丢秒数，`28a77d1` 修复并重建 1.0.424。
4. 错误态动作按 `docs/design/ERROR-STATES-1220.md` 的 10 条确认缺陷全部实现，不新增入口、不改操作习惯；E 登录失败弹窗加「通过网页登录」，禁漫/哔咔登录失败保留原文主文案并分类提示；下载卡失败/暂停可点重试/继续；ProgressScreen 无效参数只给返回。
5. 首页顶部收敛、全部源每源预览+查看更多、隐私模式、阅读中心等改版暂不动，等缺陷批次完成且所有者提供场景后再出方案。
6. 自动屏蔽功能仅记录待办、未开工（细节见待办 `08d3656a`）；E-Hentai 详情统一两处（已下载按钮、收藏夹名）待所有者决定。
7. 发布脚本按安全流程加固并首次真实走通：先校验产物/HEAD/远端 main/tag/Release，分页 Release 列表发现草稿，先草稿→记录 id→固定 tag→回读→公开→最终回读，失败只清理本次确认创建的草稿/tag，公开后不删。质检可发布即发并回读证据。

**验证**

- 集成：check-i18n PASS（四语 1112 key、占位符 3336 项 0 mismatch）、spotless 通过；app 152 套/1009 条、core:common 33/337、core:data 23/250。
- 巡检：各分支独立复核通过，关键返修包括收藏焦点（ce22b5d）、发布脚本草稿发现（d08203a）、限流同秒数重置/E Paging/下载并安装门禁（0db9d7e）、更新下载 403/429 头部（28a77d1）。
- 质检：1.0.422 候选 `out/qa-1.0.422/REPORT.md` + `REPORT-2.md` 可发布；1.0.424 定向复验 `out/qa-1.0.424/REPORT.md` 可发布（更新下载 429 `Retry-After` 6/12/20 截到 3/9/18 秒精确倒计时、无头约 27 秒、倒计时无请求归零可重试；1.0.422→1.0.424 升级保数据、logcat FATAL/ANR 0）。
- 发布：`v1.0.424` 2026-12-21 23:13 CST 新仓 Latest、非草稿非预览，release id 491403260，tag/ref 与 target 均 `62b0c95e5b948a3936e8ce6b2e787e1176b72edb`，附件 13,845,124 字节 / sha256 `ebc60621216effb687e94f62ec7df94fabdbf8ffdc314028f0ec64a94427bc4f`（digest 与下载重算一致），正文 6,843 字符/40 行、三行齐、无行首 `>`/Markdown 链接；旧仓仍 v1.0.236。真实 GitHub 草稿→发布→回读首次通过加固脚本走通。
- 发布后活验证（PASS，`out/qa-1.0.424/REPORT-LIVE.md`）：降级 1.0.397→真实 API（匿名配额 0，经仅附加 gh 凭据的只读 CONNECT 代理直连真实 API）→更新页 9 屏扫描干净（无原始 `**`/反引号/`###`/`](`/行首 `>`，底部三行完整、SHA256 单节点折 3 行）、真实下载 13,845,124B 且 sha256 一致→系统安装升级 1.0.424/10424、保数据、firstInstallTime 保留、关于页 `1.0.424 (62b0c95)`；再次检查更新显示「已是最新版本」；logcat FATAL 0/ANR 0；数据/偏好/环境恢复，设备最终 1.0.424。未验启动更新弹窗（本轮走手动检查更新→更新页）；真实 API 非匿名。
- 未验/限制见 `docs/KNOWN-ISSUES.md` 1.0.424 节（包含 hitomi 域名发现 429 边界、SAF 镜像、真实账号站内取消、部分页面 429/错误态未真机造态、WebDAV 部分失败模式与通知未验等）。

## 2026-12-22 · 自动屏蔽（关键字规则 + 有界续取 + 收藏旁路）与 1.0.431 发布

**背景**：所有者 12-21 确认自动屏蔽口径并要求先记入待办；12-22 00:10 回复「开工」后分三路实施（铁匠负责规则存储/匹配器、E 站与统一搜索过滤，码匠负责设置入口/管理页/四语与五源原生列表，皮匠负责 UX 与文案规格），经巡检两轮复核、返修和质检两轮候选验收后发布 1.0.431。

**决定**

1. 设置首页「浏览与阅读」组末尾新增独立「自动屏蔽」入口，不改旧 E-Hentai「屏蔽列表」入口、数据与 `EhFilter`。独立管理页有右上角 `+`、空态与常驻三段说明；规则行左侧整块点编辑、右侧 48dp 删除并确认；不显示「已隐藏 N」计数、不弹 Toast。添加/编辑弹窗含关键字输入与「标题包含」「标签整条匹配」两个勾选（至少选一，默认全不选，都勾=任一命中）；保存按钮始终可点仅保存中禁用，校验顺序为空白→至少一项→trim 后超过 80 字符→trim 后完全重复（区分大小写、编辑排除自身），错误内联、改动清错、不关窗；关键字只 trim 首尾、内部空格保留，新规则追加、编辑原位替换。四语新增 24 个 `auto_block_*` + `action_cancel` + `auto_block_write_failed`，共 26 key；英文/TW/HK 实机核对无缺漏/简体泄漏。
2. 关键字区分大小写；标题按字面包含子串（不做正则）；标签按整条精确匹配（区分大小写），规则写成 `命名空间:标签`（首个冒号前非空）时要求命名空间与标签名都精确相等，裸标签匹配任意命名空间下同名标签。UI 长度上限 80 按 Kotlin `String.length`（UTF-16 code unit）计，属领航采纳的皮匠建议，仅 UI 校验；数据层负责 trim、空/双关丢弃、按精确 keyword 去重并 OR flags、保序。
3. 规则存本机 DataStore 键 `auto_block_rules`（JSON；空规则清键；损坏 JSON 按空规则并只记一次不含关键字的警告，不记录用户规则原文）。规则不参与 WebDAV 同步、数据库导入导出或换机迁移（本次未要求跨设备同步，后续如需另行设计）。
4. 只过滤六源发现类列表：E-Hentai 首页/搜索/榜单等 Paging 列表、hitomi/绅士漫画/nhentai/禁漫/哔咔原生列表、统一结果页各源与只看禁漫、分类结果列表；E 详情相关推荐 `EhRelatedLoader` 传 `applyAutoBlock=false`，E 收藏走原 `fillInfo(filter=false)`。历史、收藏、下载不隐藏；nhentai 与哔咔 `MODE_FAVORITES`「我的收藏」模式完整旁路（`AutoBlockFeed(enabled=false)`，含规则收集重筛/可见计数/续载判定）；统一历史/统一收藏/统一下载不改。E 列表与五源原生列表规则变化实时重筛已加载项、不发请求、删除规则恢复；统一搜索已加载结果不实时重筛，按原口径重进/重载生效。
5. 标签规则只对列表带标签的来源生效：E-Hentai、hitomi、哔咔；nhentai、绅士漫画、禁漫列表接口不带标签，仅按标题规则过滤，绝不为了标签规则逐条请求详情；界面说明如实写明。E 站在存在标签规则且缺标签时沿用现有批量 gdata 补标签（无标签规则不增加请求）；哔咔标签由核心层映射为合成 `tag:`/`category:` 命名空间，使用者应按实际命名空间或裸标签名书写（已知限制）。
6. 全屏蔽空页有界续取：单次加载最多读取 4 页（含触发页）连续被滤空的页（E 列表 Paging、五源原生列表、统一搜索各源与禁漫各自实现同口径）；取到可见项或末页立即停。整批仍 0 可见且有下一页时停在显式入口：E 列表用 `AutoBlockContinuationPendingException` 停在 append Error 并显示本地化「更多」继续行，点击从保存的 next 继续、不重放已滤空页；五源原生列表空态改可滚动容器使下拉与顶栏刷新可触发续载/重载，保留 `hasMore` 与原始项；统一搜索/全部源/只看禁漫归属主结果区不报无结果/不折叠，显示「继续加载 …」行（沿用该页硬编码中文，后续 i18n 统一项），待继续时禁止滚动自动加载。E 列表中只有旧 EhFilter 过滤后仍有内容、仅自动屏蔽清空整页时才保留翻页 token；旧 EhFilter 单独滤空仍返回无 next 的 `emptyResult`，规则为空或 `applyAutoBlock=false` 走旧行为。TOPLIST 使用页码游标同样有界续取。
7. 加载并发：新增共用 `ListRequestGate`，Hitomi/Picacg/Nhentai/JM 在加载中切换时期/分类/排序/搜索/刷新时取消旧任务并立即开新代次，旧任务不得写状态、错误、页码或清掉新 loading；JM 续载循环进入时快照分类/排序/查询参数；Nhentai 保留日期筛选空页续跳/自动补页/失败重试。设置保存/删除写入失败（普通异常）捕获并内联 `auto_block_write_failed`、保留弹窗与输入/可重试；删除进行中禁用按钮防重复；取消异常原样重抛。
8. 低风险复核记录不阻断本次：TOPLIST 本地 `urlBuilder.copy` 后不再回写共享 `page`，跳页提示/末页禁用可能滞后（功能与 URL 正确）；E `NoHitsFound`+append Error+itemCount=0 极小边界可能无提示；全部源顶栏刷新对 pending 空源无操作（段尾继续可用）；JM reload 失败可能保留旧 items（既有）；统一搜索 nhentai 分页 429 显示通用错误文案（失败分支与 1.0.424 相同，既有 P3）。自动屏蔽不做按来源开关、正则、多关键字一条规则、排序/撤销/导入导出或已隐藏计数；后续如需再议。

**验证**

- 合并：main `d83e448`（count 431 → 1.0.431/10431；铁匠 `a9be718`+`44b7cfc` 经 merge `92b3ea7`，码匠 `d48b348`/`43b7f4a` cherry-pick 为 `28ee943`/`37425be`，皮匠 `424a792` → `d83e448`）；app 160 套/1054 条、core:common 33/337、core:data 23/250 全过；spotless、i18n（四语各 1138 key、3414 项占位符一致）通过；日志 `out/final-tests-1.0.431.log`、`out/build-release-1.0.431.log`。
- 巡检：首轮判需修后合并（列出收藏模式误过滤、五源空态无恢复、统一搜索空页无继续/误报无结果、E Paging 无界追页与旧 EhFilter 空页语义、JM/Hitomi/Picacg/Nhentai 竞态、设置写入异常未捕获共 6 项必须修）；`44b7cfc`/`43b7f4a` 返修后定向复核均判「可合并」。
- 质检候选：`out/qa-1.0.431/REPORT.md` 初判缺证据（无确认缺陷），第二轮 `REPORT-2.md` 补测后最终 **可发布**：升级保数据/关于页 `1.0.431 (d83e448)`；设置 CRUD/校验/四语/深色+2.0 字体+横屏；hitomi/E 真实标题与标签语义；统一历史/收藏中命中规则的种子收藏仍显示；E 受控全空批 4 页后只显示「更多」，点击续第 5–8 页再预取第 9–12 页回到「更多」（8 请求=两批 4 页），空态下拉重置；hitomi 空态下拉 page 4–7、nhentai 下拉 page 5–8，JM 原生搜索下拉再 4 条；统一搜索全部源/只看禁漫 pending 与继续、不重复；OBS-431-01/03 关闭（多批≤4 页，非门禁失效）；OBS-431-02 判既有 P3；logcat FATAL/ANR 0；环境与数据恢复基线。未验项见 `docs/KNOWN-ISSUES.md`。
- 发布：加固脚本 `tools/publish-release.ps1` 校验→草稿（id 491722936）→回读→tag→公开→最终回读全部通过；`v1.0.431` 12-22 03:25:45 CST 新仓 Latest、非草稿非预发布；tag/target 指向 `d83e4488bbaab1a418985c5a8e0b91ba725e6007`；附件 13,901,464 字节，sha256 `7580fbdcdc56f739877db9854552107beb3b7d1bff0b06866fdaa98d250489ef`，GitHub digest 与下载重算一致；正文 6,033 字符/37 行与本地一致、三行完整、无行首 `>`/Markdown 链接/占位符；旧仓仍 `v1.0.236`。
- 发布后活验证（PASS，`out/qa-1.0.431/REPORT-LIVE.md`）：匿名 GitHub API 配额 0（403），质检用只读本地 CONNECT 代理仅对 `api.github.com` 附加本机 gh 凭据、响应原样透传，真实 API 返回 `v1.0.431`（release id 491722936、非草稿非预发布、target `d83e448`、body 6,033 字符/37 行、附件 13,901,464B、digest `sha256:7580…489ef`），应用请求 `03:32:33 200 OK rem=4977`。设备 `last_update_time` 为 2027-01-18 导致启动自动检查被门禁跳过，本轮走「设置→关于→检查更新」手动路径进入更新页（**启动更新弹窗未验**）。更新页 8 屏逐屏扫描：`**`/反引号/`##`/`###`/`](`/行首 `>` 0 命中，粗体/行内代码/圆点列表/小节标题正常；首行 `## HentaiWorld 1.0.431（10431）` 按 `ReleaseNotesMarkdown.visibleBlocks` 设计隐藏并由页面标题替代，其余 23 个非空行全文匹配；底部 `SHA256: 7580…489ef` 单节点完整、`BUILD_TIME: 1797876100`、`COMMIT: d83e448` 完整。真实下载经 `github.com`→`release-assets.githubusercontent.com`，`cache/update/update.apk` 13,901,464B 且 sha256 与候选一致；系统安装器升级为 1.0.431/10431，`lastUpdateTime=2026-12-22 03:35:33`、firstInstallTime 保留、关于页 `1.0.431 (d83e448)`、数据 DB v27/ok/`0/11/21/23/51`/progress+search 哈希一致、prefs 782 无规则/日志/webdav 键、logs 2 个未增长、无 crash；再次真实 API 200（rem 4974）显示「已是最新版本」「上次检查 03:36:54」；设置自动屏蔽入口/空态/说明正常。logcat 3,383 行/冷启 377 行 FATAL 0/ANR 0（AndroidRuntime 50 行=10 次 uiautomator），冷启 +2s179ms；环境/数据/files 恢复，停代理、清测试 CA/临时文件/cache/update，最终设备 1.0.431/10431 且 APK 哈希一致，logs 2 个、外部 crash 7 个、prefs 无新键。测试工具插曲（初始 TLS 1.3 Python 代理传 194KB API 响应触发 Conscrypt BAD_DECRYPT，宿主 curl 完整；固定 TLS 1.2 并正常 close 后同一应用成功；CA 命名空间占用与安装后新进程需重挂 CA）非应用缺陷，失败尝试消耗 gh 配额（4983→4974）。未验：启动更新弹窗（走手动路径）；真实 API 使用 gh 凭据代理（非匿名）。
