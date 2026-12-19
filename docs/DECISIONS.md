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
