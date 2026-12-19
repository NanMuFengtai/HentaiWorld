# #31 简繁/硬编码与 #32 无障碍 前置盘点（2026-12-19）

- 基线：main `314a682`（1.0.342 发布后）。只读静态核对，**未真机、未改业务代码**；本文是给下一批分片用的审计，不是验收结论。
- 规范依据：`docs/design/UX-REVIEW-1218.md` §7 #31（:449–461）、#32（:463–480）；残留项以 `docs/KNOWN-ISSUES.md`（截至 1.0.342）为准，已修项不重复列。1.0.342 已完成的清理（五源详情资源化、编号行语义、设置 A 包等）按现状盘点，仍扣在存量里。
- 扫描范围：`app/src/main/kotlin/**/*.kt` 的字符串字面量（单行、含插值）；`core/i18n/src/commonMain/moko-resources/{base,zh-rCN,zh-rTW,zh-rHK}/strings.xml` 用 XML 解析。**未扫** `core/common`、`core/ui`、`shared`、`app/src/main/res`、测试（除非特别注明）；这些模块可能还有中文，文末列出未覆盖项。
- 复现：PowerShell 读每个 `.kt` 的每一行，跳过 `//`、`*`、`/*`、`package`、`import`，用正则 `"((?:[^"\\]|\\.)*)"` 抓含 `[\u4e00-\u9fff]` 的字面量；命中 `AppLog/Log./logcat/TAG` 的行记为日志类。分类按「文件 + 行号」人工归类（混合文件按行段拆）。

## 0. 结论数字（真实扫描计数）

| 维度 | 数字 |
|---|---|
| `app/src/main/kotlin` 含中文字符串字面量 | **971 处**（含 55 处日志行；日志行剔除后 916 处） |
| **A 直接界面文案（UI）** | **615 处 / 59 文件**（扫描字面量个数；分布与明细见 §1） |
| **B 错误/提示消息（失败时可见）** | **87 处 / 30 文件**（Snackbar、错误页、失败原因、异常提示；明细见 §2） |
| C 非界面（日志、错误匹配串、来源分类数据、诊断、注解等） | 214 处 / 15 文件（见 §3，不计为 UI 缺口） |
| 其中最低成本、无改调用可先修的 UI 文案 | 共享来源显示名与短徽标 17 处（6 文件）；`ListErrorText.kt` 10 处；`SearchFilter.kt` 27 处 |
| core/i18n keys | base **1048**、zh-rCN **1031**、zh-rTW **854**、zh-rHK **713** |
| 缺 key | zh-rCN **17**、zh-rTW **194**、zh-rHK **335**（缺 key 构建时回退 base 英文；真机兜底行为以 moko 默认回退为准） |
| 脚本错字 | zh-rCN 繁体字 **2 个 key**；zh-rHK 简体字 **2 个 key**；zh-rTW 0 |
| 术语混用 | zh-rHK 严重（7 组术语互串）；en base `Favourite/Favorite` 6 vs 36 |
| #32 无障碍 | 核实缺口 **24 组 / 33 个源码位置 + 1 个共享返回键被 36 个页面调用**；另有 5 处 `contentDescription` 硬编码中文 |

> 口径说明：615/87/214 是「字面量处数」，同一句被拆分拼接会各算一处；不代表 615 个独立的用户文案。按文件看，前 5 个重灾区是 `WebDavSyncSection.kt`（72 UI）、`AdvancedScreen.kt`（33 UI）、`PicacgDetailScreen.kt`（27 UI）、`SearchFilter.kt`（27 UI）、`SyncWizardDialog.kt`（27 UI）。§1/§2 的文件表已列出**全部** UI 处的行号，长文件节选部分文案、其余给行号，够按行取用。

## 1. A 类：直接界面文案（615 处 / 59 文件，按模块）

每节表的「行号『当前文案』」即 `文件:行` + 当前字面量；`…（共 N 处，其余行号 …）` 中省略的是同文件其余行号（可 grep 该行号取原文）。**影响**统一为：非简体界面（英文/繁中/香港）露出简体中文；英文/繁中页还可能出现简繁混字（已在单条注明）。**建议**统一为：抽 `R.string.*` key（新增或复用 `core/i18n` 既有 key），base/zh-rCN/zh-rTW/zh-rHK 四语补齐，动态段用占位符（`%1$s`/`%1$d`），不拼中文再插入。单条建议不再逐行重复。

### WebDAV/同步（151 处 / 9 文件）

| 文件 | 数 | 行号「当前文案」（节选；其它行号见括注） |
|---|---|---|
| sync\AutoSync.kt | 9 | :11「关闭」 :12「每天」 :13「每 12 小时」 :14「每次启动」 :76「关闭 · 只在点「立即同步」时同步」 :77「任意网络」 :77「仅 Wi-Fi」 :78「上次 ${formatTimestamp(lastAutoSyncAt)}」 :78「还没跑过」 |
| sync\AutoSyncNotifier.kt | 6 | :38「WebDAV 同步」 :39「自动同步的结果与需要处理的冲突」 :87「同步有 $count 处冲突待处理」 :88「两台设备改同一条，合并时保留了其中一边。去 设置 → 高级 → WebDAV 同步 选保留哪个版本」 :103「自动同步连续失败 $streak 次」 :104「检查服务器地址与网络；点开可手动同步一次看具体原因」 |
| sync\DavAddress.kt | 11 | :20「正式版只接受 https（安全策略禁止明文流量）。局域网只能走 http 的，请在服务端启用 https 后再填地址。」 :31「https://example.com/remote.php/dav/files/用户名」 :32「群晖 WebDAV Server」 :33「坚果云」 :34「本地 / 其他 WebDAV」 :79「这个地址看起来是网页入口（含「$hit」）。WebDAV 要填端点地址，」 :80「比如 Nextcloud 是 /remote.php/dav/files/用户名，群晖是带端口的那条。」 :85「这个地址指向一个网页文件。WebDAV 要填目录端点，不是某个页面。」 :93「请先填写服务器地址」 :95「只支持 http:// 或 https:// 地址」 …（共 11 处，其余行号 97） |
| sync\SyncClientFactory.kt | 2 | :29「请先填写 WebDAV 服务器地址」 :32「密码没有保存成功，请重新填写」 |
| sync\SyncConflictAction.kt | 1 | :51「还没有本机设备 ID，先同步一次」 |
| sync\SyncRunner.kt | 5 | :22「推 ${report.pushedOps} 条、拉 ${report.pulledOps} 条，应用 ${report.appliedRecords} 条」 :25「；补传了本机日志」 :26「 个冲突待处理」 :27「 条」 :27「；已处理 」 |
| sync\SyncTestConnection.kt | 18 | :41「请先填写服务器地址」 :45「密码没有保存成功，请重新填写」 :94「连接正常，根目录可写」 :95「连接正常，根目录还不存在，首次同步会自动创建」 :97「}。检查目录权限」 :97「连接正常，但根目录不可写：${writeFailure ?: 」 :100「连接正常，但地址里这一级目录不存在、也建不出来：${writeFailure ?: 」 :101「先在服务端把它建好，或者换一个已存在的路径——这个地址直接同步会失败」 :116「这个地址是 http，正式版只允许 https（安全策略禁止明文流量）。」 :117「请在服务端启用 https，或把地址换成 https://…」 …（共 18 处，其余行号 119,145,146,147,149,154,164,166） |
| settings\SyncWizardDialog.kt | 27 | :78「连接失败：${result.exceptionOrNull()?.message}」 :92「同步完成：推 ${report.pushedOps} 条、拉 ${report.pulledOps} 条、」 :93「合并 ${report.appliedRecords} 条（共 ${report.devices} 台设备）」 :96「同步失败：${result.exceptionOrNull()?.message}」 :103「设置同步」 :106「第 ${stepNumber(state.step)}/3 步 · ${stepLabel(state.step)}」 :121「关闭」 :124「上一步」 :131「下一步」 :135「下一步」 …（共 27 处，其余行号 152,153,154,155,166,174,198,206,221,223,225,240,252,252,268,271,276） |
| settings\WebDavSyncSection.kt | 72 | :131「等待网络…」 :132「正在同步…」 :134「同步完成」 :137「同步失败：检查地址、账号和目录权限」 :138「等待前一个任务…」 :146「WebDAV 同步」 :147「手动同步：收藏、画廊、阅读进度、历史（最近 ${Settings.webDavHistoryLimit.value} 条）」 :152「设置同步向导」 :153「三步走完就能用：填地址 → 测试连接 → 首次同步」 :168「服务器地址（如 https://dav.example.com/remote.php/dav/files/用户）」 …（共 72 处，其余行号 175,182,182,189,190,202,207,207,208,229,229,230,234,236,252,254,259,264,265,286,290,296,303,305,307,314,316,318,336,339,339,367,369,371,374,375,376,379,379,380,393,400,400,401,405,406,416,419,420,421,432,435,439,442,450,451,452,453,457,472,474,476） |

### 错误提示（10 处 / 1 文件）

| 文件 | 数 | 行号「当前文案」（节选；其它行号见括注） |
|---|---|---|
| main\ListErrorText.kt | 10 | :15「加载失败，请稍后重试」 :22「网络不可用，请检查连接后重试」 :28「连接被中断，换个网络或稍后重试」 :29「安全连接失败，可能是代理或网络拦截」 :31「连接超时，请重试」 :32「登录已过期，请重新登录」 :33「没有权限访问这个页面」 :34「服务器暂时不可用，请稍后重试」 :36「加载失败：$text」 :36「加载失败：${text.take(80)}…」 |

### 更新/关于（30 处 / 2 文件）

| 文件 | 数 | 行号「当前文案」（节选；其它行号见括注） |
|---|---|---|
| UpdateScreen.kt | 25 | :96「暂未找到可用的发布版本」 :101「已是最新版本」 :121「已跳到系统的授权页：给 HentaiWorld 打开「安装未知应用」，回来再点一次下载」 :154「下载的文件校验失败（缺少摘要或内容不符），已丢弃，请重试」 :155「安装包签名与当前应用不一致，已拒绝安装」 :156「下载的文件不是本应用的安装包，已拒绝安装」 :157「安装包版本不比当前版本新，已拒绝安装」 :176「检查更新」 :189「当前版本」 :195「构建时间：」 …（共 25 处，其余行号 203,203,208,219,219,251,261,261,279,279,289,291,299,300,309） |
| settings\AboutScreen.kt | 5 | :126「更新包校验失败（缺少摘要或内容不符），已丢弃下载，请重试」 :133「签名与当前应用不一致」 :134「不是本应用的安装包」 :135「版本不比当前版本新」 :138「更新包校验失败（$reason），已拒绝安装」 |

### 公共操作/导入导出/配置（24 处 / 3 文件）

| 文件 | 数 | 行号「当前文案」（节选；其它行号见括注） |
|---|---|---|
| database\DbTransferUi.kt | 8 | :46「换一个由本 App 导出的 .db 文件」 :47「先把 App 更新到 v${info.schemaVersion} 或更高版本，再导入」 :48「换一个备份文件」 :52「这个备份不能用」 :58「来自 v${info.schemaVersion} 的备份」 :60「共 」 :62「 条记录」 :64「；这是一份空库，导入后当前数据会全部消失」 |
| export\ExportFailureGuide.kt | 9 | :13「清理存储空间后重试」 :15「高级 → 导出到其他位置…」 :16「换一个可写的目录重试」 :17「源图已丢失，重新下载这本书」 :18「这本书没有下载目录记录，先重新下载」 :19「源文件读不出来，重试一次；还不行就重新下载」 :20「目标里已有同名文件，换成「覆盖」策略再试」 :21「重新开始导出」 :22「重试一次；还不行就重启 App 再看」 |
| CommonOperations.kt | 7 | :212「网络收藏夹需要登录，当前只切换本地收藏」 :243「转到网络收藏夹…」 :247「网络收藏夹 → 本地」 :314「网络收藏夹需要登录」 :315「这一边没有可转的收藏」 :316「已经在目标收藏夹里了」 :317「转不了」 |

### 列表/分类/历史时间（100 处 / 18 文件）

| 文件 | 数 | 行号「当前文案」（节选；其它行号见括注） |
|---|---|---|
| history\UnifiedHistoryPresentation.kt | 1 | :79「昨天」 |
| common\SourceBadge.kt | 7 | :53「漫」 :54「禁」 :55「哔」 :64「绅士漫画」 :65「禁漫」 :66「哔咔」 :67「未知」 |
| common\SourceFilterChips.kt | 1 | :40「全部」 |
| DownloadDrawerBadge.kt | 1 | :16「$downloading 下载中」 |
| main\SiteSwitcher.kt | 3 | :55「禁」 :56「漫」 :58「哔」 |
| main\SourceCapsule.kt | 3 | :60「绅士漫画」 :61「禁漫」 :62「哔咔」 |
| main\SourceTabStrip.kt | 3 | :164「绅士漫画」 :165「禁漫」 :166「哔咔」 |
| category\CategoryCatalog.kt | 20 | :94「hitomi 没有全局分类/标签目录，标签只能从详情页里点」 :96「这个源没有分类页」 :143「男性」 :144「女性」 :145「原作」 :146「角色」 :147「混合」 :148「画师」 :149「社团」 :151「其他」 …（共 20 处，其余行号 159,205,213,214,219,234,247,349,360,368） |
| category\CategoryPageScreen.kt | 9 | :186「分类加载失败」 :187「检查网络后重试」 :188「重试」 :193「这个源还没有分类」 :193「登录后才能看这个源的分类」 :194「看看其他源，或去搜索找内容」 :195「去登录」 :383「未登录：先显示常见分类，登录后以账号里的分类为准」 :390「去登录」 |
| category\CategoryViewModel.kt | 1 | :40「网络错误」 |
| hitomi\HitomiListScreen.kt | 11 | :141「热门 · ${hitomiPeriodLabel(vm.period)}」 :143「最新」 :145「搜标签，如 female:big breasts」 :160「刷新」 :163「hitomi 域名」 :206「没有结果」 :284「hitomi 域名」 :288「留空自动发现。发现失败时填静态资源域名，例如 gold-usergeneratedcontent.net。」 :297「域名」 :310「保存」 …（共 11 处，其余行号 314） |
| hitomi\HitomiShared.kt | 4 | :74「本周」 :75「本月」 :76「全年」 :77「今日」 |
| htmanga\HtmangaListScreen.kt | 10 | :137「分类」 :138「最新」 :140「搜标题关键词，如 汉化」 :155「刷新」 :158「wnacg 域名」 :201「没有结果」 :274「wnacg 域名」 :278「留空用默认 www.wnacg.com；访问不了时填备用镜像，例如 https://www.wnacg.ru。」 :300「保存」 :304「取消」 |
| jm\JmListScreen.kt | 1 | :176「最新」 |
| nhentai\NhentaiListScreen.kt | 5 | :130「中文」 :131「日文」 :132「英文」 :135「语言 · $label」 :242「刷新」 |
| picacg\PicacgListScreen.kt | 13 | :142「${vm.appliedQuery} · 哔咔」 :143「热门 · ${picacgPeriodLabel(vm.period)} · 哔咔」 :144「 }} · 哔咔」 :144「分类 · ${vm.category.ifBlank { 」 :145「收藏 · 哔咔」 :146「最新 · 哔咔」 :148「搜标题或标签」 :222「还没有网络收藏」 :225「在详情页点「收藏 → 加入网络收藏」，这里就会列出来」 :231「没有结果」 …（共 13 处，其余行号 267,272,278） |
| picacg\PicacgShared.kt | 3 | :39「本周」 :40「本月」 :41「今日」 |
| unified\UnifiedRow.kt | 4 | :215「刚刚」 :216「${diff / 60} 分钟前」 :217「${diff / 3600} 小时前」 :218「${diff / 86400} 天前」 |

### 其它：导入提示 / 禁漫章节标题 / nhentai 排序（10 处 / 3 文件）

| 文件 | 数 | 行号「当前文案」（节选；其它行号见括注） |
|---|---|---|
| EhDB.kt | 3 | :982「备份文件不可导入」 :984「备份文件里没有任何数据」 :995「导入后数据不完整：${missing.joinToString()}，已回滚到导入前」 |
| jm\JmPageLoader.kt | 2 | :66「${album.name} - 第 $chapterSort 话」 :91「第 ${it.sort} 话」 |
| nhentai\NhentaiApi.kt | 5 | :65「最近」 :66「热门 \| 今天」 :67「热门 \| 一周」 :68「热门 \| 本月」 :69「热门 \| 所有时间」 |

### 设置/账号/高级（102 处 / 9 文件）

| 文件 | 数 | 行号「当前文案」（节选；其它行号见括注） |
|---|---|---|
| login\SignInScreen.kt | 4 | :193「缺少 ipb_member_id 或 ipb_pass_hash，请复制完整 Cookie」 :419「在浏览器登录 e-hentai.org 后，F12 → Application → Cookies，」 :420「把 ipb_member_id、ipb_pass_hash 复制过来（有 igneous 也一起复制）。」 :421「整段 Cookie 直接粘贴也行。」 |
| jm\JmLoginScreen.kt | 14 | :49「禁漫登录」 :49「禁漫账号」 :63「已登录」 :64「账号：${currentUser.label}」 :66「等級：${currentUser.level.ifBlank { 」 :70「收藏：${currentUser.favorites}/${currentUser.favoritesMax}」 :81「退出登录」 :96「账号 / 郵箱」 :103「密码」 :116「请填账号和密码」 …（共 14 处，其余行号 129,136,136,139） |
| picacg\PicacgAccountScreen.kt | 23 | :70「哔咔账号」 :91「已登录」 :96「密码已加密存在本机，登录失效时会自动重登一次；重登失败需要重新登录。」 :105「退出登录」 :109「哔咔（picacg）需要登录才能浏览，游客拿不到列表和详情。」 :118「邮箱」 :126「密码」 :142「登录」 :163「哔咔设置」 :167「分流」 …（共 23 处，其余行号 168,168,168,176,177,177,177,177,185,186,186,186,186） |
| settings\AccountsScreen.kt | 12 | :58「账号」 :76「会员 $it」 :77「已登录」 :79「未登录」 :85「未登录」 :85「已登录」 :92「检查登录态…」 :93「已登录」 :94「未登录」 :100「禁漫天堂」 …（共 12 处，其余行号 101,101） |
| settings\AdvancedScreen.kt | 33 | :279「导出数据库到下载目录」 :280「已导出 v${it.version}：${it.path}（${it.sizeLabel}）」 :281「直接写进下载目录，不需要选位置」 :289「已导出 v${info.version}：${info.path}（${info.sizeLabel}）」 :297「打开下载目录」 :301「打不开文件管理器：${it.message}」 :308「导出配置到下载目录」 :309「只带设置：主题、站点、阅读器、下载、筛选，不含收藏与历史」 :317「已导出：$path」 :318「已导出配置：$path」 …（共 33 处，其余行号 321,325,326,333,336,339,345,346,372,400,401,411,416,416,423,424,425,431,432,439,442,443,446） |
| settings\DownloadScreen.kt | 2 | :386「打包后删除源图」 :387「只在 CBZ 生成并校验成功之后才删；导出失败或取消都不删。默认关。」 |
| settings\EhAccountScreen.kt | 3 | :119「未登录。登录后可看订阅、收藏与里站（ExHentai）。」 :130「站内设置与标签」 :131「浏览站点、站内设置、标签订阅」 |
| settings\ExportHistorySection.kt | 10 | :44「最近的批量导出，点一条可以取消或重试」 :44「导出记录」 :56「进行中」 :57「已取消」 :58「已完成」 :65「 · 跳过 $skipped」 :67「 · 失败 $failed」 :82「点一下取消」 :83「全部完成」 :84「点一下重试未完成的」 |
| settings\LogScreen.kt | 1 | :272「HentaiWorld日志-${ReadableTime.getFilenamableTime()}.zip」 |

### 搜索/全源结果（50 处 / 3 文件）

| 文件 | 数 | 行号「当前文案」（节选；其它行号见括注） |
|---|---|---|
| research\SearchFilter.kt | 27 | :83「中文」 :84「英文」 :85「日文」 :86「韩文」 :87「西班牙文」 :88「法文」 :89「德文」 :90「俄文」 :91「葡萄牙文」 :92「泰文」 …（共 27 处，其余行号 93,94,95,96,109,110,111,112,113,114,115,116,117,144,145,146,147） |
| research\SourceResearchScreen.kt | 18 | :213「全部源」 :214「禁漫」 :218「搜「$shownQuery」· $currentName」 :225「六个源一起搜，按源分段」 :226「只看禁漫，结果不混排」 :227「换源重搜，结果不混排」 :407「全部源」 :419「禁漫」 :469「禁漫」 :493「禁漫」 …（共 18 处，其余行号 511,622,764,774,796,831,1104,1114） |
| research\SourceResearchViewModel.kt | 5 | :251「禁漫」 :252「$it 超时，其它源结果照常显示」 :348「禁漫超时（8s），其它源照常」 :361「禁漫搜索失败」 :522「${source.displayName} 超时（8s），其它源照常」 |

### 统一历史/收藏页（24 处 / 2 文件）

| 文件 | 数 | 行号「当前文案」（节选；其它行号见括注） |
|---|---|---|
| unified\UnifiedFavoritesScreen.kt | 21 | :91「读取收藏失败」 :105「没有可同步的收藏（未登录或站内为空）」 :107「)} 失败）」 :107「已同步 ${r.imported} 本」 :112「同步失败：${e.message}」 :133「已取消收藏：${entity.title ?: 」 :135「取消收藏失败：本地记录没删掉」 :143「站点没有把收藏取消掉」 :148「已取消收藏：${entity.title ?: 」 :151「取消收藏失败：${it.message}」 …（共 21 处，其余行号 171,179,185,188,203,242,248,248,262,263,280） |
| unified\UnifiedHistoryScreen.kt | 3 | :156「读取历史失败」 :189「清空历史失败」 :204「缺少访问令牌，请重新同步或进站内收藏」 |

### 下载页/下载卡（18 处 / 3 文件）

| 文件 | 数 | 行号「当前文案」（节选；其它行号见括注） |
|---|---|---|
| main\DownloadCard.kt | 6 | :317「知道了」 :320「章节 · ${summary.chapterCount} 话 · 共 ${summary.totalPages} 页」 :327「${index + 1}. ${chapter.title} — ${chapter.pages} 页」 :350「哔咔」 :352「绅士漫画」 :354「禁漫」 |
| DownloadsScreen.kt | 2 | :273「已排队导出 ${items.size} 本，可在「下载设置 → 导出记录」看进度与失败清单」 :1009「已选中」 |
| unified\UnifiedDownloadsScreen.kt | 10 | :82「读取下载清单失败」 :95「下载管理」 :117「还没有下载任何东西」 :135「缺少访问令牌，请重新同步或进站内收藏」 :160「已下载」 :161「下载中」 :162「等待中」 :163「失败」 :164「未开始」 :164「已下载」 |

### 详情/评论/源内收藏（60 处 / 7 文件）

| 文件 | 数 | 行号「当前文案」（节选；其它行号见括注） |
|---|---|---|
| hitomi\HitomiDetailScreen.kt | 5 | :207「视频画廊，本批不支持播放」 :217「已收藏（hitomi 没有账号，只存本地）」 :221「已取消收藏」 :230「这本的 id 不是数字，暂时不能下载」 :334「视频画廊：本批只展示信息，不支持播放。」 |
| htmanga\HtmangaDetailScreen.kt | 3 | :185「这本的 id 不是数字，暂时不能下载」 :195「已收藏（绅士漫画没有账号，只存本地）」 :199「已取消收藏」 |
| jm\JmCommentsScreen.kt | 9 | :106「载入失败」 :131「評論」 :131「評論（$total）」 :149「还没有評論」 :181「下拉载入更多」 :187「没有更多評論了」 :193「禁漫移動端接口只支持读評論，发評論要在网页端。」 :224「匿名」 :239「（图片評論）」 |
| jm\JmDetailScreen.kt | 8 | :451「描述」 :489「評論」 :492「共 ${album.comment_total.ifBlank { commentsTotal.toString() }} 條」 :507「还没有評論」 :523「查看全部 ${album.comment_total.ifBlank { commentsTotal.toString() }} 條評論」 :525「查看評論」 :541「共 ${chapters.size} 话」 :557「第 ${chapter.sort.takeIf { it > 0 } ?: (index + 1)} 话」 |
| jm\JmFavoriteScreen.kt | 6 | :88「载入失败」 :133「我的收藏」 :133「我的收藏（$total）」 :147「登录后才能看收藏」 :150「去登录」 :165「还没有收藏」 |
| picacg\PicacgDetailScreen.kt | 27 | :245「这本暂时不能下载」 :260「这本暂时不能下载」 :272「收藏」 :276「本地收藏」 :276「本地收藏 ✓」 :287「网络收藏（需登录）」 :288「移出网络收藏 ✓」 :289「加入网络收藏」 :308「哔咔网络收藏需要登录，当前只切换本地收藏」 :316「关闭」 …（共 27 处，其余行号 322,325,326,333,333,336,338,383,470,491,500,565,568,577,578,579,597） |
| picacg\PicacgDetailViewModel.kt | 2 | :104「本地收藏失败」 :114「哔咔网络收藏需要登录」 |

### 禁漫/哔咔排序与章节标题（15 处 / 3 文件）

| 文件 | 数 | 行号「当前文案」（节选；其它行号见括注） |
|---|---|---|
| jm\JmApi.kt | 13 | :53「全部」 :54「同人」 :55「单本」 :56「短篇」 :57「韓漫」 :58「其他」 :70「最新」 :71「总排行」 :72「月排行」 :73「周排行」 …（共 13 处，其余行号 74,75,76） |
| jm\JmHistory.kt | 1 | :50「第 $chapterSort 话」 |
| picacg\PicacgPageLoader.kt | 1 | :73「哔咔 #${detail.gallery.id}」 |

### 阅读器（21 处 / 2 文件）

| 文件 | 数 | 行号「当前文案」（节选；其它行号见括注） |
|---|---|---|
| eu/kanade/…/BottomReaderBar.kt | 2 | :91「章节」 :97「自动翻页」 |
| reader\ReaderScreen.kt | 19 | :564「条漫不支持双页模式，已按单页显示」 :779「自动翻页已开始」 :806「已到最后一页」 :833「音量键：上一页」 :833「音量键：下一页」 :859「已切到后台，自动翻页暂停」 :875「自动翻页已暂停」 :880「自动翻页已暂停」 :963「自动翻页已暂停」 :1013「自动翻页已暂停」 …（共 19 处，其余行号 1060,1102,1102,1144,1256,1265,1277,1527,1598） |

### 1.x 清理时注意的四点

1. **来源显示名一律集中**：`SourceBadge.kt:53-67`（徽标字 漫/禁/哔 + 绅士漫画/禁漫/哔咔/未知）、`SourceCapsule.kt:60-62`、`SourceTabStrip.kt:164-166`、`SiteSwitcher.kt:55-58`、`CommonOperations.kt`、`DownloadCard.kt:350-354` 与 `SourceResearch*` 的「禁漫」都是硬编码。`core/i18n` 已有 `search_source_eh/nhentai/hitomi/htmanga/picacg/jm` 六源本地化名（`base` 里是 E-Hentai/nhentai/hitomi/wnacg/PicACG/JM，`zh-rCN` 里是 E-Hentai/nhentai/hitomi/绅士漫画/哔咔/禁漫）。统一复用这组 key，短徽标另设 `source_short_*`（3 个）；**英文界面「绅士漫画」保留中文**是 1.0.342 已知观察（⑤），根子就在这里。
2. **拼接句**：`SourceResearchScreen.kt:218/225-227/511/764/796`、`SourceResearchViewModel.kt:252/522`、`SyncRunner.kt:22-27`、`SyncWizardDialog.kt:92-96`、`SourceSearchApi.kt:190` 都是「中文前缀 + 变量 + 中文后缀」；必须换为整句带占位符资源，不能留前后缀拼接。
3. **繁简混排**：`JmCommentsScreen.kt`（評論/移動端）、`JmDetailScreen.kt`（評論/條）、`JmLoginScreen.kt`（郵箱/等級/手機/不會）、`PicacgDetailScreen.kt` 的繁体字与简体同屏，一并换成资源后自然消失。
4. **保留原文不算缺口**：`CategoryCatalog.kt` 里 114 处站点分类/标签数据（禁漫 `JM_CATEGORY_TAGS`/`JM_SEARCH_GROUPS`、哔咔 `PICACG_FALLBACK_CATEGORIES` 与 `:302-331`、绅士漫画 `HTMANGA_CATEGORY_GROUPS:382-404`）按 #31 来源元数据暂保留原文；其中**分组标题/提示/语言组** 20 处已计入 A 类（`:94,96,143-151,159,205,213,214,219,234,247,349,360,368`），要抽资源。

## 2. B 类：错误/提示消息（87 处 / 30 文件）

这些文案经 Snackbar、错误页、导出/同步失败原因、通知、商店式提示露出；多数是**中文原文**。关键耦合：`ui/common/LocalizedError.kt`（40 处，见 §3）按**中文原文前缀匹配**来识别源侧人话并映射到资源。只要把 Repository/Loader 的中文改掉而不同步改匹配，`matchLocalizedError` 会全部落空走通用兜底（或更糟：非中文界面直接露中文异常）。因此建议：**错误消息与 `LocalizedError` 绑定改造**（抛出带 `ErrorKind`/资源 key 的结构化错误，或先在 app 层把展示文案全部资源化、匹配层暂留中文内部串并在同批替换），由铁匠与码匠同批做。

### 公共操作/导入导出/配置（3 处 / 1 文件）

| 文件 | 数 | 行号「当前文案」（节选；其它行号见括注） |
|---|---|---|
| config\ConfigExport.kt | 3 | :79「这不是 HentaiWorld 的配置文件」 :80「配置文件来自更新的版本（format $format）」 :81「配置文件里没有设置项」 |

### 收藏/同步/更新/文件错误（30 处 / 10 文件）

| 文件 | 数 | 行号「当前文案」（节选；其它行号见括注） |
|---|---|---|
| export\SafDirectory.kt | 8 | :46「file:// 目标缺路径：$uri」 :82「目标目录不存在：$treeDocumentId」 :100「目标目录不存在：$treeDocumentId」 :116「目标目录不可写：$name」 :151「目标目录不存在：${root.path}」 :160「目标目录不可写：${root.path}」 :165「目标目录不可写：$name」 :168「目标目录不可写：$name」 |
| favorites\JmSourceFavorites.kt | 2 | :52「禁漫还没登录」 :62「禁漫收藏请求失败：${e.message ?: e.javaClass.simpleName}」 |
| favorites\LocalFavoriteToggle.kt | 2 | :52「这本的 id 不是数字，暂时不能收藏」 :73「收藏失败」 |
| favorites\NhentaiSourceFavorites.kt | 2 | :47「nhentai 还没登录」 :57「nhentai 收藏请求失败：${e.message ?: e.javaClass.simpleName}」 |
| favorites\PicacgSourceFavorites.kt | 3 | :71「哔咔收藏需要完整 id：extra 没带，库里也查不到 gid=$galleryId 的 GID_TEXT」 :76「哔咔还没登录」 :88「哔咔收藏请求失败：${e.message ?: e.javaClass.simpleName}」 |
| favorites\SourceFavorites.kt | 1 | :65「 }}还没登录」 |
| sync\SyncDevices.kt | 2 | :67「设备 id 为空」 :68「不能删除本机设备」 |
| research\SourceSearchApi.kt | 4 | :100「$source 没有注册搜索实现」 :190「${source.displayName} 超时（${timeoutMs / 1000}s），其它源照常」 :210「E-Hentai 搜索失败」 :211「nhentai 搜索失败」 |
| update\Updater.kt | 4 | :28「GitHub 接口限流，请稍后再试」 :148「更新源格式应为 owner/repo」 :164「这个发布里没有 APK」 :325「下载失败：HTTP ${response.code}」 |
| util\FileUtils.kt | 2 | :159「下载速度过低，主动放弃这条连接」 :166「网络 ${stallTimeoutMs}ms 没有收到新数据」 |

### 源仓库/取图下载/历史错误（54 处 / 19 文件）

| 文件 | 数 | 行号「当前文案」（节选；其它行号见括注） |
|---|---|---|
| download\source\PageRetryPolicy.kt | 1 | :12「HTTP $status（取页 $url）」 |
| hitomi\HitomiDownload.kt | 1 | :25「hitomi id 应该是数字：$galleryId」 |
| hitomi\HitomiImages.kt | 1 | :75「hitomi 图片地址为空」 |
| hitomi\HitomiPageLoader.kt | 1 | :165「hitomi 这本没有可读的页」 |
| hitomi\HitomiRepository.kt | 9 | :50「网络连接失败，hitomi 需要代理或 VPN」 :52「被 Cloudflare 拦了（HTTP ${error.status}），检查代理/VPN」 :53「内容不存在或已删除」 :54「服务器返回 HTTP ${error.status}」 :56「内容不存在或已删除」 :57「请求太频繁，稍后重试」 :58「解析失败，hitomi 可能改版了」 :61「hitomi 不支持这个操作」 :63「需要登录（hitomi 没有账号体系）」 |
| htmanga\HtmangaDownload.kt | 1 | :25「wnacg aid 应该是数字：$galleryId」 |
| htmanga\HtmangaImages.kt | 1 | :67「wnacg 图片地址为空」 |
| htmanga\HtmangaPageLoader.kt | 1 | :157「wnacg 这本没有可读的页」 |
| htmanga\HtmangaRepository.kt | 9 | :92「网络连接失败，wnacg 可能需要代理」 :94「被站点拦了（HTTP ${error.status}），试试换镜像域名或开代理」 :95「内容不存在或已删除」 :96「服务器返回 HTTP ${error.status}」 :98「内容不存在或已删除」 :99「请求太频繁，稍后重试」 :100「解析失败，wnacg 可能改版了」 :101「绅士漫画不支持这个操作」 :102「需要登录」 |
| jm\JmApi.kt | 6 | :196「禁漫接口不可用」 :218「禁漫接口返回空数据」 :225「禁漫接口不可用」 :373「账号或密码错误」 :378「账号或密码错误」 :402「登录失败」 |
| jm\JmHistory.kt | 1 | :174「清空禁漫历史失败」 |
| jm\JmImages.kt | 1 | :61「图片解码失败」 |
| nhentai\NhentaiHistory.kt | 1 | :165「清空 nhentai 历史失败」 |
| nhentai\NhentaiImages.kt | 1 | :158「没有可用图床」 |
| picacg\PicacgDownloader.kt | 6 | :103「哔咔没有第 $requested 话（可下的是 ${full.chapters.joinToString { it.id }}）」 :204「第 $order 话」 :216「这一话没有取到页（可能是审核中）」 :232「哔咔这本书一页都没取到：${firstSkipped.reason}」 :234「哔咔这本书没有可下载的页」 :266「未命名」 |
| picacg\PicacgHistory.kt | 1 | :117「清空哔咔历史失败」 |
| picacg\PicacgImagePolicy.kt | 1 | :43「HTTP $status（图片直链 $url）」 |
| picacg\PicacgPageLoader.kt | 3 | :33「连续 ${PicacgImagePolicy.MAX_CONSECUTIVE_FAILURES} 次取图失败，已暂停自动重试」 :36「自动重试已暂停，点「重试」再试一次」 :268「哔咔这一话没有可读的页」 |
| picacg\PicacgRepository.kt | 8 | :135「连不上哔咔，检查网络或代理」 :136「哔咔登录已失效，请重新登录」 :137「请求太频繁，等一会儿再试」 :138「哔咔数据解析失败，可能改版了」 :140「设备时间与哔咔服务器差太多，先校准系统时间」 :141「被哔咔拒绝了（403），可能需要代理」 :142「哔咔服务器出错了（HTTP ${error.status}）」 :143「哔咔请求失败（HTTP ${error.status}）」 |

## 3. C 类：非界面中文（214 处 / 15 文件，不计入 UI 缺口）

| 文件 | 数 | 性质 | 备注 |
|---|---|---|---|
| `ui/screen/category/CategoryCatalog.kt` | 114 | 来源分类/标签数据（按 #31 保留原文） | 禁漫/哔咔/绅士漫画站点分类名与中文标签词；语言分组里 `中文/日本語` 已在 A 类计；翻译这些词要改「源内实际可搜的词」而不是仅翻译显示，禁止 |
| `ui/common/LocalizedError.kt` | 40 | 错误匹配串（非直接展示） | 按中文原文 `==`/`startsWith` 匹配（:33-77）；改 §2 文案会连带失效，见 §2 说明；也包含正则 `.*超时（\d+s）…` |
| `util/NetStats.kt` | 27 | 日志/诊断报告 | 只在 `LogScreen.kt:253/330`、`CrashHandler.kt:60` 生成日志/诊断包；产品语言跟随与否可选，建议改英文或保持 |
| `EhDB.kt` | 6 | 内部异常/日志 | `:378-382` 抛 `IllegalStateException`（日志/崩溃报告）、`:822-823` 日志；`:982/984/995` 的 3 处在 A 类（导入提示） |
| `nhentai/NhentaiImages.kt` | 5 | 日志 | `:209-237` `AppLog.w`；`:158`「没有可用图床」在 B 类 |
| `download/source/SourceDownloadRunner.kt` | 5 | 流量诊断分类名 | `:366-370` `kindOf`，只在 NetStats/日志中出现 |
| `gallery/PageLoader.kt` | 4 | 内部异常/日志 | `:171` 是 `require` 的解码失败消息（异常兜底时才可能露出，归 B 类一并看）；`:680`、`:718-719` 为 `AppLog`/reader tick 日志 |
| `sync/AutoSyncScheduler.kt` | 3 | 日志 | |
| `jm/JmPageLoader.kt` | 2 | 「韓漫/韩漫」判定词 | `:85`，非展示 |
| `Settings.kt` | 2 | `@Deprecated` 注解 | 编译期，不影响用户 |
| `htmanga/HtmangaCollectionPages.kt` | 2 | 默认参数兜底 | `:220-221` `pagesUnit = "页"`/`chaptersUnit = "话"`；唯一调用方 `HtmangaListScreen.kt:253` 已传本地化单位，后续可改无默认值避免误用 |
| `util/AppLog.kt` | 1 | 导出日志文件头 | `:277` |
| `download/DownloadService.kt` | 1 | 日志 | `:173` |
| `history/HistoryClearMarks.kt` | 1 | 日志 | `:34` |
| `sync/LogCompactor.kt` | 1 | 日志 | `:58` |

> `app/src/main/res` 里没有 `values/strings.xml`（应用字符串统一在 `core/i18n`），未发现其它 XML 中文硬编码；`app/src/debug/res/values/strings.xml` 未扫。

## 4. core/i18n 资源：缺 key、错字、术语（可直接修，无需改调用）

### 4.1 缺 key（按 base 1048 个 key 比对）

| 资源 | 缺 key | 重点与样例 |
|---|---|---|
| zh-rCN | 17 | 全量：`app_name`、`site_e`、`site_ex`、`doujinshi`、`manga`、`artist_cg`、`game_cg`、`western`、`non_h`、`image_set`、`cosplay`、`asian_porn`、`misc`、`search_sp_suffix`、`rating_none`、`settings_about_declaration`、`settings_about_author_summary`。其中 12 项（`site_e`…`misc`）为来源分类/站名原文，按 #31 可保留；其余 **5 项**（`app_name`、`search_sp_suffix`、`rating_none`、`settings_about_declaration`、`settings_about_author_summary`）在简中界面会回退英文，需补。 |
| zh-rTW | 194 | 按前缀：`nhentai` 49、`storage` 29、`logs` 26、`jm` 17、`settings` 15、`export` 7、`pref` 6、`quick` 5、`picacg` 4、`source` 3…；样例：`all_favourites`、`download_state_archive_failed`、`stat_download_done_line_archive_failed`、`settings_eh_show_vote_status`、`settings_storage`、`storage_total_summary`、`storage_saf_note`、`settings_block_extraneous_ads`。 |
| zh-rHK | 335 | 缺得比 zh-rTW 更多（不在上表之外的 nhentai/storage/logs 新 key 等）。 |

> zh-rTW/zh-rHK 缺 key 的界面观察不到之外，1.0.342 以补丁式追加了 4 个 key（54c885d）；建议一次性按最终 key 集补齐，并用脚本校验「base 的 key 必须四语齐全（来源分类原文字段可标豁免）」。

### 4.2 脚本错字（错字所在语言）

| 资源 | key | 当前 | 建议 |
|---|---|---|---|
| zh-rCN | `jm_comments` | 評論 | 评论（或复用既有通用 key） |
| zh-rCN | `jm_comment_empty` | 還沒有評論 | 还没有评论 |
| zh-rHK | `download_reset_reading_progress` | 重置阅读进度 | 重置閱讀進度（与 zh-rTW 对齐；HK 用「下載」亦同） |
| zh-rHK | `reset_reading_progress_message` | 重置所有已下载画廊的阅读进度？ | 重置所有已下載畫廊的閱讀進度？ |

### 4.3 术语混用（同一语言文件内互串）

- **zh-rHK**（最严重，像是简体/大陆词与繁体词混写）：`登入` 7 vs `登錄` 8（`sign_in=登錄`、`sign_in_first=請先登錄`、`sign_in_failed=登錄失敗`、`sign_in_via_webview=通過網頁登錄` 等）；`設定` 5 vs `設置` 8（`settings=設置`、`u_config=EHentai 設置`、`apply_tip=…保存設置`、`gallery_info=畫廊信息`、`gallery_list_empty_hit_subscription=請至 設置->EH…` 等）；`連結` 4 vs `鏈接` 4（`clipboard_gallery_url_snack_message=剪切板裏有畫廊鏈接`、`key_url=鏈接` 等）；`檔案` 4 vs `文件` 4；`資訊` 2 vs `信息` 2；`載入` 9 vs `加載` 1（`click_more_comments=點擊加載更多評論`）；`帳號` 2 vs `賬號` 1（`settings_eh_identity_cookies_signed=…該賬號`）。HK 既有用詞「網絡」5 处、zh-rTW「網路」8 处本身各自一致（不要两边互相改）。
  - 建议 HK 统一为：登入 / 設定 / 連結 / 檔案 / 資訊 / 載入 / 帳號 / 網絡（保留 `網絡`）——先按文件里多数派，若有产品偏好再调整；不要动 `gallery_info` 这类纯词条名以外的来源原文。
- **zh-rTW**：未见术语互串（網路 8、登入 14、設定 16、檔案 15、載入 14、連結 11、資訊 3、螢幕 8、帳號 4；`文件/鏈接/設置/信息/登錄` 均为 0）。
- **en base**：`Favourite` 6 处 vs `Favorite` 36 处混用（英式 `Favourite`）：`all_favourites`、`favourite`、`add_to_favourites`、`remove_from_favourites`、`detail_stats_favorites`、`detail_login_to_favorite` → 建议统一成美式 `Favorite`（`detail_stats_favorites`/`detail_login_to_favorite` 已用美式，改前 4 个或改这 2 个，推荐统一美式，同时确认调用方 key 不变、只改 base 文案）。
- **base 中仍残留中文 2 处**：`logs_hint` 写「很太之家-*.log」（旧名；应用现在导出名见 `LogScreen.kt:272`「HentaiWorld日志-…zip」/`AppLog.kt:277`，应改 `HentaiWorld-*.log`，如 crash 文件命名不同则写清楚两者）；`settings_about_author_summary` 含日文作者名「飛鳥澪」（人名，保留）。

### 4.4 资源与页面 key 对应关系（不影响本次，但要注意）

- `core/i18n` 的 `R` 是 `com.ehviewer.core.i18n.R`，而 `LogScreen.kt` 等旧页用 `com.hippo.ehviewer.R` 的残留引用；新 key 一律进 core/i18n，勿在 app 新建第二套。
- `SearchFilter.kt`/语言标签与 `zh-rCN` 里 `search_language` 等既有 key 有重叠，抽 key 时先查 base 现有语义（避免同义词重复新增）。

## 5. #32 无障碍清单

### 5.1 已好（1.0.342 现状，无需重做；抽查代码）

| 位置 | 已具备 |
|---|---|
| `ui/common/QuickActionBar.kt:206-221` | 动作项 `clickable(role = Role.Button)` + `semantics { contentDescription = action.label; selected = … }`；图标 CD=null 但由语义合并承载 |
| `core/ui/.../FabLayout.kt:508-525` | 菜单小项：`semantics(mergeDescendants = true)` 设 `contentDescription = item.label`、`role = Role.Button`、禁用时 `disabled()` |
| `FabLayout.kt:218-241`（旧接口） | 小 FAB 的 `Icon(contentDescription = label)` |
| `ui/screen/detail/DetailInfoHeader.kt:149-166`（54c885d） | 编号行 `minimumInteractiveComponentSize()` + `combinedClickable(role = Role.Button, onClickLabel = copyLabel, onLongClickLabel = copyLabel)`；复制 `IconButton` 的 Icon CD=`copyLabel` |
| `ui/screen/detail/DetailTags.kt:95-112` | `DetailAuthorLink`：`minimumInteractiveComponentSize()` + `clickable(role = Role.Button)`，文字即名称 |
| `DetailTags.kt:120-137` | `DetailTagChip`：48dp 触控 + `onClickLabel`/`onLongClickLabel`、`combinedClickable` |
| `DetailActionBar.kt:76-127` | 三按钮均带文字（状态文案随资源）；进度圈 CD=null 属装饰（文字可读） |
| 五源详情 ⋮ 按钮 | `contentDescription = stringResource(R.string.more)`（Hitomi:165、Htmanga:145、Jm:198、Nhentai:192、Picacg:186） |
| `ui/screen/SearchPageScreen.kt:776` | 返回键 Icon CD=`R.string.search_back` |
| `ui/tools/Dialog.kt:688/740`、`PreferenceWidgets.kt:61/84`、`AccountsScreen.kt:113` 等 | 列表行有文字，前导/拖尾图标 CD=null 合并进行语义可接受（抽查，不算缺口） |

### 5.2 缺口（24 组 / 33 个源码位置；全部为静态核对，未用 TalkBack 实测）

| # | 位置 | 控件/状态 | 现状与影响 | 建议 |
|---|---|---|---|---|
| 1 | `ui/main/NavigationIcon.kt:13-14`（**36 个页面调用 `NavigationIcon()`**） | 所有二级页顶栏返回 | `IconButton` 内 `Icon(ArrowBack, contentDescription = null)`，无 `onClickLabel`；TalkBack 读到未命名「按钮」。覆盖：设置各页（Appearance/Download/Eh/ReaderSettings/SourceSettings/Storage/SyncBackup/Log/Advanced/Filter/MyTags/License/UConfig/EhAccount）及统一历史/收藏/下载页顶栏等 | 加 `stringResource(R.string.action_back)`（新 key「返回/Back/返回」，或复用已有 back 类 key）到 Icon；36 页一处定义改完全受益 |
| 2 | `ui/screen/detail/DetailChrome.kt:44-45` | 五源统一详情顶栏返回 | 同上，CD=null；五源详情页都受影响 | 同 #1；建议直接用 `DetailChrome` 内 key |
| 3 | `ui/screen/GalleryDetailScreen.kt:192,204,224,238` + `ui/main/GalleryDetail.kt:135-139` | E 站旧详情（MoreVert/分享/添加标签/刷新 4 图标 + 上传者左侧屏蔽图标嵌套 clickable） | 全部 CD=null；第 5 处是 `AssistChip` 内又套 `Modifier.clickable`（嵌套点击） | 随 E 站详情统一批次（#16a/#18）一次性替换为 DetailTopBar+⋮/菜单与 DetailAuthorLink；别单独补旧组件 |
| 4 | `ui/screen/DownloadsScreen.kt:544-559` | 自定义筛选「添加标签」 | Icon(NewLabel) CD=null | `contentDescription = stringResource(新建标签)`（复用 `download_labels` 相关 key 或新 `action_add_label`） |
| 5 | `DownloadsScreen.kt:708-727` | 标签抽屉「重命名」 | Icon(Edit) CD=null | 「重命名」/`rename` |
| 6 | `DownloadsScreen.kt:728-750` | 标签抽屉「拖动排序」手柄 | IconButton 内 Reorder CD=null，且只支持拖拽（无无障碍替代） | 给「排序/移动」CD；TalkBack 下至少可读，理想提供上移/下移菜单（不阻塞本轮） |
| 7 | `DownloadsScreen.kt:847-850` | 列表/网格切换 | Icon(icon) CD=null，图标随状态换但不读「将切换到…」 | 按规范：读动作结果（当前列表→「切换网格视图」，当前网格→「切换列表视图」）；可加 `stateDescription` 表示当前视图 |
| 8 | `DownloadsScreen.kt:851-853` | 顶栏「更多」 | Icon(MoreVert) CD=null | `R.string.more` |
| 9 | `ui/main/DownloadCard.kt:285-291` | 下载卡右下操作按钮（下载/重试/暂停等） | `IconButton(onClick = onActionClick)` 内 `Icon(icon, CD=null)` | 随卡片当前动作给 CD（下载/暂停/继续/重试，按现有状态字符串 key）；若与卡片状态文字重复，作为按钮 `onClickLabel` |
| 10 | `ui/screen/SearchBarScreen.kt:492-493` | 展开态返回（收搜索） | `IconButton` 内 ArrowBack CD=null | `action_back` 或「收起搜索」 |
| 11 | `SearchBarScreen.kt:518-519` | 清空输入 | Close CD=null | 复用 `R.string.search_clear_input`（base「Clear input」已有） |
| 12 | `SearchBarScreen.kt:522-523` | 以图搜图 | ImageSearch CD=null | 建议 `R.string.search_image` 或新 key「以图搜图」 |
| 13 | `SearchBarScreen.kt:557-560` | 删除搜索历史词 | Icon(Close) CD=null，且无上下文 | 「删除历史词 <关键词>」（可复用 `search_history_deleted` 的语义或新 key，带关键词占位符） |
| 14 | `ui/login/SignInScreen.kt:174-176` | 密码显示/隐藏切换 | IconButton 内 Visibility 图标 CD=null；状态切换不读 | 「显示密码」/「隐藏密码」随 `passwordHidden` 切换（可加 `stateDescription`） |
| 15 | `ui/screen/GalleryCommentsScreen.kt:501-507` | 发送评论 | IconButton 内 Send CD=null | 「发送评论/发送」（新 key） |
| 16 | `ui/screen/FavoritesScreen.kt:219-220` | 顶栏打开收藏夹侧栏 | IconButton 内 FolderSpecial CD=null | 「收藏夹」（新 key 或 `all_favourites` 语义） |
| 17 | `ui/settings/EhAccountScreen.kt:102-108` | 复制 Cookie 文本 | IconButton 内 ContentCopy CD=null | 「复制 Cookie」/`action_copy` + 上下文 |
| 18 | `ui/settings/FilterScreen.kt:194-206` | 顶栏过滤说明（问号） | IconButton 内 Help CD=null | 「过滤说明/帮助」 |
| 19 | `FilterScreen.kt:213-214` | 右下「添加过滤」FAB | Icon(Add) CD=null | 「添加过滤」（新 key；已有 `add` 可复用） |
| 20 | `ui/settings/UConfigScreen.kt:46-52` | 顶栏对勾（应用并返回） | Icon(Check) CD=null | 「应用并返回」 |
| 21 | `ui/screen/nhentai/NhentaiListScreen.kt:264-270` | 日期范围 chip 的清除叉 | `trailingIcon` 内 Icon(Close) 带 `.clickable`，CD=null、无 `Role.Button` | 拆成带 CD 的按钮（`clear_date_range`/「清除日期筛选」），避免嵌套无语义点击 |
| 22 | `core/ui/src/commonMain/kotlin/com/ehviewer/core/ui/component/FabLayout.kt:247-262`（另一重载 `:459-473`） | QuickMenu/下载/收藏页右下主 FAB 展开/收起 | `FloatingActionButton` 内 `Icon(Close, CD=null)`，无 `contentDescription`/`onClickLabel`；收起态同一按钮也无名 | 按规范固定文案（如「展开菜单」/「收起菜单」随 `expanded`，或收起固定「更多功能」）；`QuickMenu` 小项本身已好（§5.1） |
| 23 | `ui/tools/Dialog.kt:716-718` | 收藏备注输入框清空 | IconButton 内 Close CD=null | 「清空备注」（新 key 或 `search_clear_input` 不贴切，建议独立 key） |
| 24 | 硬编码中文 `contentDescription`（5 处）：`ui/reader/ReaderScreen.kt:1598`「刷新附近页面」；`eu/kanade/tachiyomi/ui/reader/BottomReaderBar.kt:91`「章节」`:97`「自动翻页」；`ui/screen/unified/UnifiedDownloadsScreen.kt:95`「下载管理」；`ui/screen/unified/UnifiedFavoritesScreen.kt:203`「同步站内收藏」 | 阅读器/统一下载/统一收藏按钮 | 非简体界面 TalkBack 读中文，且属于 i18n 漏网 | 跑 §1 的资源化同一批改：`contentDescription = stringResource(...)` |

补充（非缺口，核对过）：
- `SourceResearchScreen.kt` 8 处 CD=null、`SearchPageScreen.kt` 2 处、`Unified*` 列表前导图标、`PagerItem.kt` 图片 CD=null 均在上下文中为装饰（旁边有文字/整行可点），不列入。
- `JmListScreen.kt:179-188` 排序下拉箭头在含文字的 `clickable` 行里，整行可读；按规范「装饰图标不编意义」可接受，若想更清楚可把整行标成 `Role.Button`。
- `GalleryDetailContent.kt:445` 收藏图标 CD=null，但下方有 `favButtonText` 文本，可接受。
- 未做 Compose/TalkBack 真机遍历，以上只看 `contentDescription`/`semantics` 源码；动态 `stateDescription`/焦点顺序仍需质检用 `uiautomator dump` 或 TalkBack 抽查。

### 5.3 2.0 大字体 / 360dp 静态风险点（**未真机**，`KNOWN-ISSUES` 也标「360dp/大字体未测」）

| 位置 | 静态事实 | 风险（未测） |
|---|---|---|
| `ui/screen/detail/DetailActionBar.kt:71-127` | `Row` 三按钮 `weight(1f/1f/2f)`，间距 8dp，内边距 `horizontal=8dp`，全部 `maxLines=1`（下载/收藏 `softWrap=false`，阅读 Ellipsis） | 360dp 屏：内容宽约 328dp，下载/收藏各约 74dp 内容区；下载「下载中/已下载/已暂停」+16dp 进度圈在 fontScale 2.0 下会 Ellipsis（不重叠但状态读不全）；规范 #16 允许太窄改 `FlowRow` 折行，建议验收后决定 |
| `ui/screen/detail/DetailInfoHeader.kt:68-131` | 封面固定 116dp；标题 `maxLines=3`、subtitle/meta/infoLine `maxLines=2`，全 Ellipsis | 2.0 下右侧列宽约 166–198dp，中文标题 3 行很快省略；无溢出/重叠，但信息可读性下降；作者行 `FlowRow`（DetailTags）会换行、可控 |
| `ui/common/SourceFilterChips.kt:43,84-102` | 外层 `height(48.dp)`、行内 `height(32.dp)` 固定 | 2.0 字体下 chip 文字可能被固定高度裁切（源标签/筛选 chip 在统一历史/收藏/下载共用） |
| `core/ui/.../FabLayout.kt:583-604` | `FabLabelPill` 固定宽高、`maxLines=1` Ellipsis；`FabInterval=56.dp` 写死 | 2.0 下 QuickMenu 标签省略；不撑坏布局（3 列靠 `availableHeight/FabInterval` 算，未随字号变） |
| `ui/settings/PreferenceWidgets.kt:58` | 摘要 `maxLines=1` Ellipsis（`:83/:94` 的 `Preference` 不限行） | 2.0 下带摘要的 switch 行摘要被截断；后者会换行增高，不裁切 |
| `ui/main/DownloadCard.kt:151-152,323-330` | 标题 `maxLines=2` Ellipsis；章节清单 `heightIn(max=360.dp)+verticalScroll` | 标题截断可接受；清单可滚动 |
| `ui/screen/GalleryDetailContent.kt:373-393` | E 站旧横屏按钮固定 `height(56.dp)`/`width(192.dp)` | 2.0 下 E 站横屏有截断风险；E 站统一批次替换后消失 |
| `ui/reader/ReaderScreen.kt` / `BottomReaderBar.kt:152-166` | 阅读器提示多为画布上的 `Text`（无固定高度），`BottomReaderBar` 图标按钮容器随 M3 默认；阅读器正文不受系统字体缩放（Compose 画布） | 未发现硬性风险；需真机核 `fontScale 2.0` 下阅读器菜单/章节面板标题 |

## 6. 可执行分批（按改动风险与页面集中度，2–3 批 + 1 个资源补丁批）

> 原则：先共享组件/跨页高频、再源内旧区块、最后重灾区（WebDAV/更新/阅读器）；每批都要过简中 / 繁中(TW) / 繁中(HK) / 英文四语截图 = #31 完成标准。归属按规范 #31：码匠（app UI 调用点）＋铁匠（core/i18n 四语资源与共享层）；本表给切分与顺序，具体任务号由领航派。

| 批次 | 范围（对应 §1/§2/§5） | 预估条数 | 谁做 | 风险/注意 |
|---|---|---|---|---|
| **P0 资源补丁（可立即做，无调用改动）** | §4：四语缺 key（zh-CN 5 个 UI key、zh-TW 194、zh-HK 335；来源分类原文键可列豁免）、zh-CN 2 个繁体 key、zh-HK 2 个简体 key + 术语统一（登入/設定/連結/檔案/資訊/載入/帳號/網絡）、en `Favourite` 统一、`logs_hint` 旧名；再加 §5.2 #1、#2（共享返回键 CD，1 个 key 覆盖 36+5 页） | 约 540 个 key 值（194+335+5+4）+ 2 处返回键 CD（1 个新 key） | 铁匠（资源、校验脚本）+ 码匠（返回键 CD） | 纯资源风险最低；`LocalizedError` 匹配串不在这批；缺 key 补齐后检查 base 占位符一致（`%1$s` 编号对齐）；P0 可独立先合 |
| **P1 共享骨架 + 主路径高频**（§1 的 59 个文件里挑出） | 来源名集中（`SourceBadge`/`SourceCapsule`/`SourceTabStrip`/`SiteSwitcher`/`CommonOperations`/`DownloadCard:350-354`/`SourceResearch*` 内「禁漫」）；`ListErrorText` 10 条；搜索/全源结果（`SearchFilter` 27 + `SourceResearchScreen` 18 + `SourceResearchViewModel` 5 + `SourceSearchApi` 4）；分类页 UI（`CategoryCatalog` 20 + `CategoryPageScreen` 9 + `CategoryViewModel` 1）；统一历史/收藏/下载页（`UnifiedFavorites` 21 + `UnifiedDownloads` 10 + `UnifiedHistory` 3 + `UnifiedRow` 4 + `UnifiedHistoryPresentation` 1）；下载页/卡（`DownloadsScreen` 2 + `DownloadCard` 6）；设置/账号/高级（`AccountsScreen` 12 + `AdvancedScreen` 33 + `ExportHistorySection` 10 + `LogScreen` 1 + `DownloadScreen` 2 + `EhAccountScreen` 3 + `SignInScreen` 4） | **约 225 处 UI + 4 处错误**（含 §5.2 #10-14、#17-21、#24 的部分） | 码匠（为主）+ 铁匠（补 key） | 多页共享 `search_source_*`；`SourceResearch` 拼接句优先改整句占位符；与 1.0.342「五源详情」已有 `detail_*` key 不冲突；改 `SearchFilter` 会动搜索页筛选 chip，需回归搜索/全源 |
| **P2 源内旧区块 + 错误消息**（§1 源文件 + §2 全量） | 禁漫：`JmDetailScreen` 8、`JmCommentsScreen` 9、`JmLoginScreen` 14、`JmFavoriteScreen` 6、`JmListScreen` 1、`JmApi` 13（分类/排序名）、`JmHistory` 2、`JmPageLoader` 2；哔咔：`PicacgDetailScreen` 27、`PicacgListScreen` 13、`PicacgAccountScreen` 23、`PicacgDetailViewModel` 2、`PicacgShared` 3；hitomi：`HitomiListScreen` 11、`HitomiShared` 4、`HitomiDetailScreen` 5；绅士漫画：`HtmangaListScreen` 10、`HtmangaDetailScreen` 3；nhentai：`NhentaiListScreen` 5。§2 错误消息 87 处（仓库/loader/downloader 54、收藏/同步/更新/文件 30、ConfigExport 3）与 `LocalizedError.kt` 40 处匹配串同步改造 | **约 165 处 UI + 约 83 处错误消息**（§2 余下；+ `LocalizedError` 匹配层改造） | 码匠（页面）+ 铁匠（错误类型/资源、core） | 最大风险在错误消息：先定「结构化错误/ErrorKind」再换文案，避免 `matchLocalizedError` 失效导致错误全都变兜底；繁简混排随本批消除；`PicacgDetailScreen` 弹窗与章节行要配合登录态回归；`Jm*` 可用 `detail_*`/`jm_*` 既有 key 复用 |
| **P3 重灾区**（§1 余下） | WebDAV/同步（`WebDavSyncSection` 72、`SyncWizardDialog` 27、`SyncTestConnection` 18、`DavAddress` 11、`AutoSync` 9、`AutoSyncNotifier` 6、`SyncRunner` 5、`SyncClientFactory` 2、`SyncConflictAction` 1 = 151）；更新/关于（`UpdateScreen` 25、`AboutScreen` 5；错误：`Updater` 4）；阅读器（`ReaderScreen` 19、`BottomReaderBar` 2）；导入导出/配置（UI：`DbTransferUi` 8、`ExportFailureGuide` 9、`EhDB` 3；错误：`SafDirectory` 8、`ConfigExport` 3、`FileUtils` 2） | **约 222 处 UI + 17 处错误**（像数略差以 §1/§2 表为准） | 铁匠（sync 层返回结构/资源、Updater）+ 码匠（页面渲染、通知、阅读器） | WebDAV 同步字符串部分在 `sync/` 层拼好（`SyncRunner`/`SyncTestConnection`/`SyncClientFactory`），建议返回 code+参数、UI 渲染资源，避免把整句本地化字符串传到非 UI 层；`AutoSyncNotifier` 通知渠道名、`UpdateScreen` 校验/拒绝文案需四语；`ReaderScreen` 与 `BottomReaderBar` 的 `contentDescription` 中文一并换（§5.2 #24）；可拆 P3a 同步、P3b 更新+阅读器+导入导出 |

> 估数说明：P1~P3 按 §1 的模块归类，但单文件跨模块时会重复/漏算；**以 §1/§2 表内文件与行号为准**，批次只给先后。合计 615（UI）+87（ERR）与 §0 对账。可顺手做但不算文案批次：§5.2 的无障碍按钮名称（#4-#9 下载页/下载卡 → P1；#15 评论发送、#16 收藏侧栏 → P2；#22 FAB、#23 弹窗 → 随所在页；#3 E 站旧详情 → E 站统一批次；`NavigationIcon` 与 `DetailChrome` 两个返回键 → P0），避免同一页面改两遍；#24 的 5 处中文 CD 已计入 P3 文案。

## 7. 未覆盖 / 需真机

- **未扫描**：`core/common`、`core/ui`（除无障碍抽查的 `FabLayout`）、`shared`、`core/data`、`core/database` 的 Kotlin 源码；`app/src/main/res`（无 strings.xml；只有 `debug` 调试资源）、`app/src/test`、`core/*/build`；这些地方的 UI 文案/异常未入计数。若只看 app UI 可认为 615+87 覆盖了主路径；下一批清 `sync`/`core/common` 时需要补扫。
- **未真机**：所有 TalkBack/`uiautomator dump` 核对、fontScale 2.0 与 360dp 截图（§5.3 全是静态推测）、Android 13+ 剪贴板系统提示与自定义 Snackbar 双提示的读屏行为、`Switch`/`FilterChip` 的选中态朗读（Compose 默认语义未逐个确认）。
- **回退行为未测**：zh-rTW/zh-rHK 缺 key 时实际显示英文还是 zh 兜底，需真机切换语言看一页（影响「补 key」优先级，不影响计数）。
- **旧页是否仍可达**：`HistoryScreen.kt`/`FavoritesScreen.kt` 的旧页面仍在代码中（主菜单当前走 `UnifiedHistoryScreen`/`UnifiedFavoritesScreen`，`SourcePager.kt:297/300`；旧 `HistoryScreen` 2 处 CD=null 未计入 24 组），如已无入口可在后续删除；`UnifiedDownloadsScreen` 已实现但主菜单仍进 `DownloadsScreen`（`SourcePager.kt:303`），它的 10 处 UI 与 2 处硬编码 CD 一并记录。
- 审计只读，未改业务代码；文档本身未提交前在工作区 `D:\dev\HentaiWorld-design` 的分支 `docs/i18n-a11y-audit-1219`。
