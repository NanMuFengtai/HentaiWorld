# HentaiWorld 反人类操作清单（UX 审查 #1）

> 2026-12-10 夜。审查对象：`main` = `e760a2e` 之后的工作树（账号页、设置、哔咔源、抽屉）。
> 方法：逐个界面读代码 + 对着用户已经提过的抱怨反推。每条都能点到文件:行。
> 排序：严重度高的在前；同级按「一天里会撞几次」排。
> 配套：《设计规范》`DESIGN-SPEC.md`、《重构方案》`UI-REFACTOR.md`——本清单里的「改成什么」全部引用那两份里的令牌，不另造。

**结论先说**：17 条里 6 条是「用户会因此做错事或放弃」的，其余是「能用但难受」。最要命的一条不是控件丑，是**入口重复**——今晚新建的「账号」页和旧的「EH」页同时挂在设置首页，用户点哪个都说得通，但只有一个是对的。

---

## 一、清单

| # | 位置 | 现在怎么反人类 | 用户会怎样出错或放弃 | 改成什么 | 严重度 |
|---|---|---|---|---|---|
| 1 | `ui/settings/SettingsScreen.kt:57-68`；`ui/settings/EhScreen.kt:78` | 设置首页同时有「EH」和「账号」两个入口。点「账号」进新页（4 行状态 → 各站详情）；点「EH」进旧的 `EhScreen`（234 行：浏览站点、uConfig、我的标签、列表、过滤、通知混排）。而 `EhScreen` 里的「浏览站点」还被 `hasSignedIn` 包着——没登录的人根本看不到它。 | 用户按「账号归账号」的预期点「账号」，发现里面只有状态不能改设置；回头点「EH」又掉进一页杂项，找不到刚才那个开关。未登录用户会以为 E 站不支持浏览。 | ① 设置首页删掉「EH」这一条（`SettingsScreen.kt:57-62`），只留「账号」；② `EhScreen` 改名语义为「E-Hentai 站内设置」，从「账号 → E-Hentai 账号详情」页底部一行「站内设置与标签」进入；③ `EhScreen.kt:78` 的 `if (hasSignedIn)` 去掉，浏览站点（`gallerySite`）永远显示——它决定请求哪个域名，跟登录无关。 | 高 |
| 2 | `ui/MainActivity.kt:657-662` | 切站点时 `Settings.contentSource = target` 后直接 `navigate(navItemsOf(target)[0].direction)`——永远跳该源的**第一项**。用户在看 nhentai 收藏第 3 页，切到 E 站再切回来，回到的是 nhentai 首页，滚动位置、分类、搜索全丢。 | 切站是抽屉里最高频的动作。丢位置一次还能忍，两次之后用户就不切了，等于六个源退化成「只用 E 站」。 | 每源记一个 `lastDirection`（`rememberSaveable`，键为 site），切站时 `navigate(lastDirectionOf(target))` 而不是 `[0]`；首次进入才用 `[0]`。切回同一源同一个页面时不重新 navigate（比对当前 destination）。开关写进 `SourceNavSpec`（见重构方案 §5 P4）。 | 高 |
| 3 | `ui/MainActivity.kt:643-648` | 抽屉顶部是一张 `sadpanda_low_poly` 的 `fillMaxWidth()` 大图——原版很太之家的熊猫，品牌已经换成 HentaiWorld 的猫了。它还按宽高比占掉整屏，导航项被挤到首屏之外，每次开抽屉都要先滚一下。 | 用户第一眼看到的是旧品牌的熊猫，会以为装错了 App；每次找「收藏」都要多滑一次，抽屉失去「一眼看全」的意义。 | 删掉这张大图。顶部只留：24dp 内距 + 6 段胶囊（`SiteSwitcher`）+ 当前源名 `HwType.Headline`。品牌露出放到抽屉底部一行小 logo（24dp，`brand/hentaiworld-logo-1254.jpg` 裁成圆角方）。判据：抽屉打开后不滚动就能看到该源全部导航项。 | 高 |
| 4 | `ui/settings/AccountsScreen.kt:67-105` | 只有 4 行（E / nhentai / 哔咔 / 禁漫），胶囊里却是 6 段；每行左边都是同一个 `AccountCircle` 图标，没有站点色、没有分组；整行只能点进去，页面上没有「登录 / 退出 / 重登」任何一个直达按钮；标题和站名还是硬编码中文（57、68、89、90 行）。 | 用户打开「账号」页，看不出哪个是 hitomi、哪个已经登录（四行长得一样）；想退出某个站得先猜进哪一行；用英文系统的用户看到一片中文。 | ① 6 行全列，hitomi / 绅士两行状态写「免登录」；② 按 `UX 规范 §3.1`：左 36dp 站点色方块 + 站名 + 状态两行 + 右侧行动按钮；③ 已登录/未登录两个分组（`HwType.Title` 组标题 + 计数）；④ 状态四态用色（已登录 `TextSecondary`、失效 `Danger`、校验中带 20dp 转圈）；⑤ 全部文案改 `stringResource`，新增 `account_state_signed_in/expired/checking/free` 四条。 | 高 |
| 5 | `ui/settings/EhAccountScreen.kt:79-115` | 已登录时整页只有一行「Account · 显示名」，点它弹出的是「退出登录 / 清除 igneous / 查看 Cookie」三合一对话框。**想复制 Cookie 必须先点「退出登录」**——动作名字和结果完全相反。Cookie 还是明文铺在只读输入框里。 | 用户想导出身份，点「退出登录」心里发毛（以为一点就登出），干脆放弃；或者真按了确认，被登出后要重新登两次。明文 Cookie 被截屏就是账号泄漏。 | 拆成三行独立项：「会员 #3122175」纯展示行（不可点）／「导出身份 Cookie」→ 弹层里默认遮罩成 `ipb_member_id: ••••••`，一个「显示」眼睛再展开，右下手动「复制」；／「退出登录」红色文字行，二次确认才执行，确认框里写明「会清除本机登录态」。顺序按「看 → 拿 → 走」。 | 高 |
| 6 | `ui/screen/picacg/PicacgAccountScreen.kt:104-109` | 「退出登录」是 `OutlinedButton` 满宽，一按直接 `PicacgRepository.logout()`，没有确认、没有撤销。密码是加密存的，登出后要重新输一遍长密码才能回来。 | 单手拿手机时拇指划过就登出了；哔咔登录要邮箱+密码，重输一次很烦，用户会直接不再用哔咔。 | 改成文字按钮（右手边，`Danger` 色），点击弹 `AlertDialog`：「退出哔咔账号？本机保存的密码会一起删掉。」确认按钮「退出」在右、`Danger` 实心；取消在左。或提供 5 秒 Snackbar「已退出 · 撤销」。 | 高 |
| 7 | `ui/screen/picacg/PicacgAccountScreen.kt:157-199` | 账号页底部挂着「分流 / 图片质量 / 排序」三组 `ChoiceRow`——这三项是逛列表时的页面功能，不是账号。用户在账号页改「排序」，下次在列表页又找不到它。 | 用户改完排序回到列表，发现排序生效了但入口不在列表页；下次想改又得进账号页——正是用户这次要求拆掉的那种混乱，哔咔版又犯了一遍。 | 三项搬到「哔咔列表页 → 筛选面板」（顶栏筛选按钮弹出的面板第一组「浏览偏好」）。账号页只留：登录态、退出、密码说明。分流这种排障项放「高级 ⭢ 源调试」。 | 中 |
| 8 | `ui/screen/picacg/PicacgAccountScreen.kt:117-154` | 登录表单：密码没有「显示」眼睛（长密码几乎必错一次）；错误信息 `state.error` 渲染在按钮**下方**，键盘弹起时正好被挡住；登录失败后密码框不清空也不重新聚焦，用户要手动长按全选重打。 | 用户输错一次，看到按钮变灰但看不到原因，以为卡住了，反复点；或者以为密码错在邮箱，把邮箱也改了。 | ① 密码框 trailing 加眼睛（`Icons.Outlined.Visibility`），默认遮罩；② 错误信息移到**按钮上方**，且键盘弹出时 `bringIntoView`；③ 登录失败后自动 focus 密码框并全选；④ 错误文案统一走 `ListErrorText` 风格：「账号或密码不正确，再检查一次」。 | 中 |
| 9 | `ui/settings/AccountsScreen.kt:79-85`；`EhAccountScreen` 依赖的 `Settings.displayName` | 行内状态直接把 **邮箱**（哔咔 `state.email`）和**内部会员号**（E 站「会员 3122175」）当摘要铺出来。长度不一还会把行撑歪。 | 邮箱一屏可见，旁边有人就尴尬；「会员 3122175」像后台管理页，用户不知道自己是谁。 | 摘要只放「人能读的身份」：哔咔显示邮箱打码 `136****6685` 或昵称；E 站显示昵称，没有昵称时显示「已登录 · 会员 #3122175」（保留可辨识但降级为次级信息）；超长一律 `Ellipsis` 到 1 行。 | 中 |
| 10 | `ui/screen/picacg/PicacgListScreen.kt:188` | 搜索/分类无结果时只显示一行「没有结果」，没有图标、没有说明、没有「清空条件」。而同一个文件里 177-186 的「收藏空」却写得很好（两行 + 下一步）。 | 用户搜不到东西时分不清「真没有」和「筛选太窄」，只会换个词再搜，搜三次就退出。 | 换成统一空态结构（规范 §6）：「没找到匹配的内容」+「试试少几个关键词或换分类」+ 次按钮「清空条件」（左手边）。图标 48dp `TextTertiary`。 | 中 |
| 11 | `ui/screen/picacg/PicacgListScreen.kt:167-174` | 错误态的「重试」是一个裸 `Text` 加 `clickable`，内距 16/8，实际点击区约 32dp 高，没有按钮外观，和品牌色文字链接混在一起。 | 拇指点不中（48dp 是下限），点两次没反应就以为 App 挂了；也没有 loading 反馈，重复点会连发请求。 | 换成 `TextButton`（高 48dp，品牌色，按下 `SurfacePressed`），点击后立刻置 `loading` 并禁用直到返回；错误主句在上（`Body`），下面一行小字给原因。 | 中 |
| 12 | `ui/screen/picacg/PicacgListScreen.kt:190-194` | 网格固定 3 列、水平边距 6dp、列间距 6dp、行间距 10dp。大屏/平板上封面被拉得很大；小屏上左右几乎贴边，第一列和最后一列被裁。跟 E 站列表的 12dp 间距、16dp 页边距两套规矩。 | 平板用户看到 3 个巨无霸封面，一屏看不了几本；小屏用户觉得内容被切掉。 | 列数改自适应：`GridCells.Adaptive(minSize = 108.dp)`，`contentPadding = HwSpace.m`（12dp），间距 `HwSpace.s`（8dp）。与 E 站统一到同一套间距令牌。 | 中 |
| 13 | `ui/settings/AccountsScreen.kt:57,68,89,90`；`ui/settings/EhAccountScreen.kt:65,118` | 今晚新写的页面里，标题和说明是硬编码中文（"账号"、"禁漫天堂"、"未登录。登录后可看订阅…"）。App 支持多语言（`core/i18n` 有 moko-resources，base 是英文）。 | 系统语言是英文的用户，进设置看到半页中文；以后改文案要改代码。 | 全部换 `stringResource`，在 `core/i18n` 加 `settings_accounts`（已有）、`account_jm`、`account_state_signed_out_hint` 等；站名统一用已有的 `source_eh / source_nhentai / jm_site / hitomi_site / htmanga_site`。 | 中 |
| 14 | `ui/main/ListErrorText.kt:15,22,28,36` | 同一份文案表里四种收尾：「请稍后重试」/「请检查连接后重试」/「换个网络或稍后重试」/兜底直接截 80 字英文异常「加载失败：Exception in CronetUrlRequest: net::ERR_…」。 | 用户遇到没映射到的错误，屏幕上一段英文技术串，观感像崩溃；同一个功能不同错误说法不一，显得没人管。 | 兜底不再贴原文：统一「加载失败」+ 一行「已记入日志，可到 设置 ⭢ 日志 导出」；所有句子收尾统一成「…，重试一次」（不带「请」）；技术串只进日志。所有句子走 `stringResource`。 | 中 |
| 15 | `ui/settings/SettingsScreen.kt:56-117` | 设置首页仍是 10 个平铺入口，没有分组标题，也没有摘要：账号、外观、下载、存储、隐私、高级、日志、检查更新、关于并列，还夹着旧的「EH」。 | 用户找一个开关要一屏一屏扫，且分不清「存储」和「下载」的边界；新增设置项只能往队尾加。 | 按重构方案 §2.2 变 9 组，每组 `PreferenceGroupHeader`（18sp Medium）+ 每条右侧状态摘要（如「账号 · 2 个已登录」）。屏幕高度 640dp 内一屏能看到全部组标题。 | 低 |
| 16 | `ui/main/SiteSwitcher.kt:51-59` | 六段字母是 E / N / H / 禁 / 漫 / 哔——中英混排，字宽差异大（"E" 一行，"禁" 一行），同一排里视觉重量不一样。 | 用户第一次用不知道「漫」是绅士漫画、「哔」是哔咔；在 44dp 高度里中文字比拉丁字母显得更重。 | 保留字母但统一成「拉丁首字母 + 站点色」：E / N / H / W（wnacg=绅士）/ P（picacg=哔咔）/ J（JM=禁漫）。颜色区分交给 `SiteAccent`（规范 §1.4 六色相），字母只做辅助。 | 低 |
| 17 | `core/i18n` `gallery_list_empty_hit`；同 key 的 `gallery_list_empty_hit_subscription` | E 站空态还是「The World is Big and the panda sit alone」（原版梗，且 base 是英文，中文用户也看到英文）；订阅提示写「Settings->EH->My tags」，这条路今晚已经搬走了。 | 品牌调性对不上（用户要「高级、极简」），提示指的路径点不到，用户按图索骥找不到。 | 文案改「这里还空着」/「订阅标签后，新内容会出现在这里」；订阅入口直链到「内容源 ⭢ E-Hentai ⭢ 标签」（`MyTagsScreenDestination` 可直达），点整行跳转，不要让用户自己找路径。 | 低 |

### 严重度分布

- 高 6 条（1–6）：入口重复、切站丢位置、抽屉旧品牌大图、账号页缺行动、E 站账号页动作错位、哔咔退出无确认。
- 中 8 条（7–14）：页面功能混回账号页、登录表单可用性、身份信息裸露、空态/错误态不统一、触控区过小、栅格不一致、i18n 回归、错误文案兜底。
- 低 3 条（15–17）：设置未分组、胶囊字母混排、E 站空态文案过期。

---

## 二、前三名（今晚就能改，改动都小）

**① 设置首页去掉旧「EH」入口，并把 E 站浏览设置从登录态里放出来**
- `SettingsScreen.kt:57-62` 删掉那段 `PreferenceHeader(... settings_eh ...)`。
- `EhScreen.kt:78` 的 `if (hasSignedIn) {` 去掉包裹（`gallerySite` 那一项），后面的列表/过滤项不动。
- 判据：设置首页 10 → 9 条；退出 E 站登录后，从「账号 → E-Hentai」进站内设置，仍能看到「浏览站点」并可切换。
- 风险：几乎没有，两处删改，可单独 revert。

**② 切站点保留位置**
- `MainActivity.kt:659` 的 `navItemsOf(target, …)[0].direction` 换成按源记忆的 `lastDirectionOf(target)`；`rememberSaveable` 存一张 `site -> direction` 的 map。
- 判据：在 nhentai 收藏页 → 切 E 站 → 切回 nhentai，落回收藏页而不是首页；冷启动首次切站才用第一项。

**③ 抽屉顶部删掉原版熊猫大图**
- `MainActivity.kt:643-648` 整块 `Image(...)` 删除。
- 判据：抽屉打开不滚动即可看到当前源全部导航项；截图里不再有熊猫。
- 顺带：这张图在旧品牌里是彩蛋，新品牌里是错误信息，删了不会有人怀念。

---

## 三、怎么验（自测动作，交给质检或码匠跑）

1. **入口去重**：设置页数一遍条目 = 9；点「账号」→ 6 行；点 E 站行 → 账号详情；页底「站内设置」→ 能看见「浏览站点」。
2. **切站保位置**：nhentai 收藏 → 切 E → 切回 nhentai，仍在收藏；再切禁漫，仍在首次默认页。
3. **抽屉**：360×800 设备上开抽屉，不滚动截图里能看到 5–6 个导航项。
4. **账号页**：四个状态各造一次（登录 / 未登录 / 失效（改 token）/ 校验中），看颜色与按钮是否符合规范 §5.3；把系统语言切英文，页面不应出现中文。
5. **哔咔登出**：点「退出登录」→ 必须出现确认框；点取消后仍保持登录。
6. **空态**：哔咔搜一个乱码词 → 出现「没找到匹配的内容」+「清空条件」；E 站清空收藏分类 → 出现中文空态且「订阅标签」能点进去。
7. **触控**：开发者选项开「显示点按反馈」，量「重试」按钮点击区 ≥ 48dp。
8. **大屏**：平板或 720dp 宽模拟器，哔咔列表不应出现 3 个巨型封面。

---

## 四、下一轮要审的（本轮没覆盖，排队）

- 阅读器：工具栏自动隐藏后如何唤出、翻页误触、亮度调节阻力、双页跨页割裂。
- 下载：队列里怎么暂停单个、失败重试入口、存储不足提示。
- 详情页：收藏/下载/分享三个动作的落点，以及「换源」入口。
- 搜索：历史与联想、以图搜索、多标签页是否该有。
- 同步：WebDAV 向导的失败回退、冲突合并的提示语。

---

## 五、边界

本清单只出判断与改法，不写实现、不改代码。所有「改成什么」里的颜色/字号/间距/动效值，全部引用 `DESIGN-SPEC.md` 的令牌名，避免第三套参数出现。

---

## 三、落地记录（12-10 夜，码匠）

| # | 状态 | 落地内容 | 验证 |
|---|---|---|---|
| 1 | ✅ 已改 | 设置首页删掉「EH」入口（10→9）；`EhScreen` 的「浏览站点」不再被 `hasSignedIn` 包住；入口挪到 `账号 → E-Hentai → 站内设置与标签` | 真机 5560：设置 9 条、无 EH；账号页 → E 站账号页 → 站内设置，Gallery site = exhentai 可见 |
| 2 | ✅ 已改 | 每源记 `lastNavIndex`（放抽屉外层，否则关抽屉就丢）；**关键坑**：换源会让 NavHost 带新 `start` 重建，只在 onSwitch 里 navigate 一次会被重建冲掉，记忆值必须参与 `start` 计算 | 真机：E 站进 History → 切 N → 切回 E，落回 History（`Viewed galleries will be shown here`），日志 `switch target=0 index=5` |
| 3 | ✅ 已改 | 抽屉顶部 `sadpanda_low_poly` 大图删除 | 真机：抽屉打开不滚动即可看到该源全部 8 个导航项 |

第 4–6 条（账号页重做、E 站导出 Cookie 动作错位、哔咔退出无确认）排明晚。

---

## 六、12-17 晚 UI 审查（UX 审查 #2）

> 2026-12-17 夜，皮匠。审查对象：`main` = `16c6013`（1.0.242 之后，`origin` = `NanMuFengtai/HentaiWorld`），只读代码 + `out/` 下 12-16 / 12-17 真机截图与 UI XML；未上机复跑，以下行号均以当前 main 重新核对。严重度 P2 / P3。晚报的 5 条在此续编为 #18–#22；#18、#19、#20、#21 今晚做（领航已派），#22 需所有者确认、本轮不做。

### 6.1 今晚做（#18–#21）

#### #18 检查更新页 / 关于页更新弹窗：Release 说明的 Markdown 原样直出（晚报第 1 条 · P2 · 今晚做）

- **位置**：`app/src/main/kotlin/com/hippo/ehviewer/ui/screen/UpdateScreen.kt`、`app/src/main/kotlin/com/hippo/ehviewer/ui/settings/AboutScreen.kt`
- **现象（亲眼看到）**：1.0.236 检查到 1.0.242 后，更新页正文原样显示 `## HentaiWorld 1.0.242 (10242)`、`### 本次改动`、`- **绅士漫画：解析不到图片修复**`、行内反引号（`` `220260731_001.jpg` `` 等），整屏像未经排版的日志；「关于」页的更新弹窗用的是同一份 `changelog` 纯文本。
- **证据**：
  - 截图：`out/qa-update-path-1.0.236/08-update-check-result-236.png`（12-17 19:46，正文 19:46:22 之后的结果）；`out/qa-1.0.242/01-about-242.png`（12-17 19:11，关于页现状）。
  - 代码：`UpdateScreen.kt:212-222` 用 `Text(text = latest.notes.trim(), ...)` 直接铺说明（`:216-222`）；`:224` 的「安装包 …」紧随其后；顶部版本行 `:213`「新版本 HentaiWorld 1.0.242 · 绅士漫画解析/闪退修复 + 禁漫编号搜索（2026-12-17 19:04）」与说明第一行 `## HentaiWorld 1.0.242 (10242)` 重复。`AboutScreen.kt:103-119` 的 `showNewVersion` 弹窗同样 `Text(text = release.changelog)`（`:118`）。
- **影响**：检查更新是每个版本至少撞一次的高可见动作；满屏 `#` / `**` / 反引号会让用户以为页面没渲染完，也会让本来写得清楚的分节改动（绅士漫画 / 合集本 / 去重 / 禁漫编号）变得难扫读。
- **建议**：在 `ui/` 展示层抽一个共用的更新说明渲染器，`UpdateScreen` 与 `AboutScreen` 弹窗都用它；不新增依赖、不改发布说明原文：
  - `##` / `###` → 小节标题（`titleMedium` / `titleSmall`）；`- ` → 圆点列表、悬挂缩进；`**粗体**` → `FontWeight.SemiBold`；行内 `` `code` `` → 等宽字体、去掉反引号；链接若存在保留可点；空行分段。解析不了的标记按普通文字显示，不丢字。
  - 若 release 说明的首个标题与顶部版本行是同一句（如 `## HentaiWorld 1.0.242 (10242)`），跳过首个 H1，避免版本标题连出两次。
  - `AboutScreen` 弹窗内保持可滚动；`UpdateScreen` 的「安装包 12.6 MB · 含 SHA256 校验」与「下载并安装」位置不动。
- **验收判据**（需截图/实测，编译通过不算）：
  1. 从 1.0.236 点 设置 → 检查更新，拿到 1.0.242 的说明后：正文不再出现行首 `#` / `##` / `###`、成对的 `**`、反引号；「绅士漫画：解析不到图片修复」「合集本」等以加粗小节或列表项呈现。
  2. 1.0.242 说明首屏完整可读、不横向溢出、不串行；滚到底仍能看到「安装包 12.6 MB · 含 SHA256 校验」和「下载并安装」。
  3. 「关于」页触发的更新弹窗里，同一份说明同样渲染正确，不出现两套结果。
  4. 首个标题与顶部版本行去重：整页只出现一处版本标题。
  5. 回归：检查更新仍能拿到 1.0.242（或更新版），下载 / 校验 / 拉起系统安装流程不变。
  - 截图：UpdateScreen 顶部、中段各 1 张 + About 更新弹窗 1 张。

#### #19 全部源结果页：筛选 chip 缺「禁漫」、文案还是五源口径、重试点击区过小（晚报第 2 条 · P2 · 今晚做）

- **位置**：`app/src/main/kotlin/com/hippo/ehviewer/ui/screen/research/SourceResearchScreen.kt`（行号以当前 main 为准）
- **现象（亲眼看到）**：
  - `out/qa-1.0.242/04-allsearch-1363528.png`（12-17 19:13）里结果共六段：E-Hentai「这个查询它不支持」、nhentai「…」、hitomi「…」、绅士漫画「没找到」、哔咔「…」、禁漫「1 条」；顶部 chip 却只有「全部 / E / N / H / 漫 / 哔」，没有「禁漫」。紧接上一页的搜索页「目标」（`out/qa-1.0.242/03-searchpage-open.png`）用的是全名「全部源 / E-Hentai / nhentai / hitomi / 绅士漫画 / 哔咔 / 禁漫」。
  - 副标题写「五个源一起搜，按源分段」；单源不支持提示写「上面切到 E / H 再试」。
- **证据（当前 main）**：
  - `SourceResearchScreen.kt:159-183` 顶栏（`:165` 标题、`:171` 副标题）；`:233` 不支持提示；`:248-255` 单源错误态「重试」为裸 `Text`，`padding(horizontal = 16.dp, vertical = 8.dp)`（点击区约 32dp 高）；`:299-323` `SourceResearchChips`（`:313` 标签写「全部」、`:315` 只遍历 `ResearchSource.entries`）；`:389-486` `AllSourcesGrid`（禁漫在 `:427-486` 单独成段并显示 6 段）；`:449-457` 禁漫段头「重试」`padding(10.dp, 4.dp)`；`:599-630` 源段头，`:622-629` 失败态「重试」同样 `padding(10.dp, 4.dp)`；`:435` 段头字面量「禁漫」。
  - `core/common/src/commonMain/kotlin/com/ehviewer/core/source/search/QueryMapping.kt:12-25`：`ResearchSource` 只有 EH / NHENTAI / HITOMI / HTMANGA / PICACG 五项；搜索页的全名目标在 `app/src/main/kotlin/com/hippo/ehviewer/ui/screen/SearchPageScreen.kt:534-543`（`SearchTarget`：全部源 / E-Hentai / nhentai / hitomi / 绅士漫画 / 哔咔 / 禁漫）。
- **影响**：用户上一页刚看到「禁漫」，到结果页想只看禁漫却没有入口；「五个源」「E / H」与现在六源事实不符；三个位置的「重试」点击区 20–32dp，单手难点、无按钮外观，且可连点重复发请求。
- **建议 / 定稿**：
  - chip 文案与顺序对齐搜索页目标：`全部源`、`E-Hentai`、`nhentai`、`hitomi`、`绅士漫画`、`哔咔`、`禁漫`；一屏放不下用横向滚动或两行，不缩成单字。默认选中「全部源」。
  - 行为：「全部源」= 六段全显；点「禁漫」= 只显示禁漫段及它的卡片 / 加载 / 失败 / 重试（**不要求**把禁漫加进 `ResearchSource` 或 QueryMapping，不要求换源重搜）；点其余五源 = 只显示该源（可保留现有换源单源视图，也可页内筛段，两者皆可，但选中态与可见内容必须只对应那一个源）；再点「全部源」恢复六段，已取结果不丢、不必重拉。
  - 副标题（`vm.showAll`）：「六个源一起搜，按源分段」；单源维持「换源重搜，结果不混排」。
  - 不支持提示：「换到支持这条查询的源再试」（不点名 E / H）。
  - 「重试」：本页所有可点的重试（`:248-255`、`:449-457`、`:622-629`）统一成按钮样式，点击区高 ≥48dp；点一次后立即置加载 / 禁用，直到本次返回，避免连点和重复请求。
- **验收判据**：
  1. 搜索页输入 `1363528` 进入全部源结果页：顶部 chip 为上述 7 枚全名，没有 `E / N / H / 漫 / 哔` 单字；360dp 宽屏可滑到或看到「禁漫」。
  2. 点「禁漫」→ 屏幕上只剩禁漫段及其结果 / 加载 / 失败，其它五源的段头与卡片都不出现；点「全部源」→ 六段恢复，原结果仍在（不重新请求也可以）；点「E-Hentai」→ 只出现 E-Hentai 的内容、选中态正确。
  3. 全部源视图副标题为「六个源一起搜，按源分段」。
  4. 单源不支持场景（例如禁漫目标下搜不支持的查询）提示为「换到支持这条查询的源再试」，不再出现「E / H」。
  5. 断网或造失败让三个重试点都出现：`uiautomator dump` 量每个「重试」的 bounds 高 ≥48dp（1080p、density 2.75 时 ≥132px）；点一次后按钮禁用或变加载，返回前不重复发请求。
  6. 回归：禁漫编号直达、换源重搜、列表去重（413xxx 类重复 key）仍正常。

#### #20 下载空态：文案像占位符、没有下一步（晚报第 4 条 · P3 · 今晚做）

- **位置**：`app/src/main/kotlin/com/hippo/ehviewer/ui/screen/DownloadsScreen.kt:912-928`；`core/i18n/src/commonMain/moko-resources/<locale>/strings.xml`
- **现象（亲眼看到）**：空下载页只有一枚大号下载图标和「这里是下载项目」，没有说明、没有下一步。
- **证据**：
  - 截图：`out/screenshots-fab186b/186b-entry-下载.png`（12-16 01:06，1.0.186；当前 main 空态代码未变，12-17 未重截）。
  - 代码：`DownloadsScreen.kt:912-928`（`list.isEmpty()` 分支：`Icon(EhIcons.Big.Default.Download)` + `Text(R.string.no_download_info, style = headlineMedium)`，无第二行、无按钮）。
  - 文案：`zh-rCN/strings.xml:217`「这里是下载项目」；`base/strings.xml:234`「Download items will be shown here」；`zh-rTW/strings.xml:214`「下載項目將顯示在此」；`zh-rHK/strings.xml:219`「這裏是下載項目」。
- **影响**：从主页面菜单点进「下载」，这句话像开发占位符，用户分不清是没下过、还是加载失败；也没有直接回到内容页的出口。
- **定稿文案**（新增 2 个 key，改造 1 个已有 key；行尾标点照抄）：

  | key | base | zh-rCN | zh-rTW | zh-rHK |
  |---|---|---|---|---|
  | `no_download_title`（新，标题） | No downloads yet | 还没有下载 | 還沒有下載 | 還沒有下載 |
  | `no_download_info`（已有，改作正文） | Tap Download on a work's page and its progress will show up here. | 在作品详情页点「下载」，进度会显示在这里。 | 在作品詳情頁點「下載」，進度會顯示在這裡。 | 在作品詳情頁點「下載」，進度會顯示在這裏。 |
  | `no_download_action_home`（新，按钮） | Go to Home | 去首页 | 回首頁 | 回首頁 |

  - 其余语种（de / es / fr / ja / ko / nb-rNO / th / tr）：现有 `no_download_info` 旧句意思是「下载项会显示在这里」，放在新标题下不矛盾，本轮可不动；两个新 key 缺翻译时按项目机制回退 base 英文，不硬翻。**本轮必须到齐的是上表四个语种**。
- **版式与动作**：
  - 图标保留但收到 64dp（`primary`）；标题用 `titleLarge` 或 `titleMedium`（不再 `headlineMedium`）；正文 `bodyMedium`、`onSurfaceVariant`；三段垂直居中排列（不要贴屏幕中线以下也可，靠上约 1/4 屏更稳）；正文与按钮间距 16dp。
  - 「去首页」为 `TextButton`（或 `OutlinedButton`，整行不高过 48dp + 内距），点击回到六源主页面 `SourcePagerScreen` 并清掉下载空态这一层（返回栈里不叠第二个主页面，`popBackStack` 到 `SourcePagerScreen`，inclusive=false 或等价写法）。再按系统返回不回下载空态。
- **验收判据**：
  1. 无下载记录时，从六源主页面右下菜单 → 下载：页面依次显示图标、「还没有下载」、「在作品详情页点「下载」，进度会显示在这里。」、「去首页」；页面与资源里不再出现「这里是下载项目」。
  2. 点「去首页」→ 回到六源主页面（当前源/栏目/滚动位置不重置），按系统返回不回到下载空态；再次打开下载仍是空态。
  3. 系统语言切到 English / 繁體中文（台灣）/ 繁體中文（香港）：三段文案与上表一致，无硬编码中文；其它语种不出现中文残留（最差回退英文）。
  4. 有下载记录时列表样式与操作不变（只改 `list.isEmpty()` 分支）。
  5. 360×640 与 411×914 两种尺寸下空态不溢出、正文最多两行、按钮可单手点中（高度 ≥48dp）。截图：简中/繁中/繁港/英文各 1 张。

#### #21 首页搜索栏折叠态占位显示「HentaiWorld」（晚报第 5 条 · P3 · 今晚做）

- **位置**：`app/src/main/kotlin/com/hippo/ehviewer/ui/main/SourcePager.kt:199-213`；`app/src/main/kotlin/com/hippo/ehviewer/ui/screen/SearchBarScreen.kt:399-404,425-428`；`SearchPageScreen.kt:399`
- **现象（亲眼看到）**：首页（六源共用）顶部搜索条是放大镜 +「HentaiWorld」；切到绅士漫画也一样。同一控件在历史页显示「历史」、下载页显示「下载 - 全部」。
- **证据**：
  - 截图：`out/qa-update-path-1.0.236/01-236-home.png`、`04-236-quickmenu.png`（12-17 19:45，1.0.236）；`out/qa-1.0.242/02-htmanga-list.png`（12-17 19:12，绅士漫画选中仍显示 HentaiWorld）；`out/screenshots-fab186b/186b-entry-历史.png`（12-16 01:05，显示「历史」）、`186b-entry-下载.png`（显示「下载 - 全部」）。
  - 代码：`SourcePager.kt:199-213` 给六源共用的 `SearchBarScreen` 传 `expanded = false`（`:205`）、`title = "HentaiWorld"`（`:207`）、`searchFieldHint = "搜索全部源"`（`:208`），点它进 SearchPage（`:212`）；`SearchBarScreen.kt:399-404` 折叠态画 `text = title ?: searchFieldHint`；`:425-428` 展开输入时占位为 `title.takeUnless { expanded || contentActive } ?: searchFieldHint`。`SearchPageScreen.kt:399` 搜索页输入框的提示是「搜索 / 链接 / ID」。
- **影响**：首页第一屏最醒目的大字是品牌名，又在带放大镜的搜索条里，第一次打开容易以为已经输入了「HentaiWorld」；实际点它去的是搜索页，也不能就地输入，预期和看到的不一致。
- **定稿**：
  - 首页折叠态占位 = 「搜索 / 链接 / ID」，与点击后搜索页输入框提示**同一句**。`SourcePager` 不再传 `title = "HentaiWorld"`（传 `null` 或去掉，使折叠态落到 `searchFieldHint`）；`searchFieldHint` 改为这句，不再用「搜索全部源」。建议抽一条共用字符串资源，例如 `search_placeholder`：base `Search / link / ID`、zh-rCN `搜索 / 链接 / ID`、zh-rTW `搜尋 / 連結 / ID`、zh-rHK `搜尋 / 連結 / ID`，`SearchPageScreen.kt:399` 与 `SourcePager.kt:208` 共用，别留两处字面量。
  - 历史 / 下载页复用不动：折叠态继续显示页名（「历史」「下载 - 全部」）。理由：这是既有「折叠=页标题、展开=搜索提示」的约定，页名不是品牌名，不会像已输入关键词；这两页也没有单独的标题栏。以后若统一改成真正 AppBar 标题 + 独立搜索入口，再一起改。
- **验收判据**：
  1. 首页六个源（至少 E-Hentai、绅士漫画、nhentai 各 1 张）折叠态均显示「搜索 / 链接 / ID」，不再出现「HentaiWorld」。
  2. 点它进入搜索页，输入框占位同为「搜索 / 链接 / ID」，目标默认「全部源」不变。
  3. 历史页折叠态仍为「历史」、下载页仍为「下载 - 全部」；点开输入后出现各自搜索提示，行为不变。
  4. 系统语言为英文时首页显示 `Search / link / ID`（走资源，不是硬编码中文）。

### 6.2 需所有者确认（本轮不改）

#### #22 设置页分组 + 两个更新入口统一 + CI 开关收进高级（晚报第 3 条 · P3 · 需所有者确认）

- **位置**：`app/src/main/kotlin/com/hippo/ehviewer/ui/settings/SettingsScreen.kt:56-110`、`AboutScreen.kt:73-119`、`PreferenceWidgets.kt:40-52`
- **现象（亲眼看到 + 静态）**：
  - 设置首页 9 条平铺、同色同样式图标、无分组无摘要，下方半屏空白。
  - 「检查更新」既是设置一级项（`SettingsScreen.kt:98-103` → `UpdateScreen`），又嵌在「关于」页第四行（`AboutScreen.kt:91-97` → `AppUpdater.checkForUpdate` + `showNewVersion` 弹窗 `:103-119`，另一套实现）。同一动作，从设置进是完整更新页，从关于进是旧式弹窗。
  - 关于页把「更新前备份数据」「使用 CI 快照更新」「自动检查更新」三组开关/下拉与版本号平级（`AboutScreen.kt:73-98`）。
- **证据**：
  - 截图 / XML：`out/screenshots-fab186b/186b-entry-设置.png`（12-16 01:06）；`out/qa-update-path-1.0.236/05-236-settings.xml`（12-17 19:45，条目顺序：账号 / 外观 / 下载 / 存储 / 隐私 / 高级 / 日志 / 检查更新 / 关于）；`out/qa-1.0.242/01-about-242.png`（关于页 1.0.242）。
  - 代码：`SettingsScreen.kt:56-110` 9 个 `PreferenceHeader`，无组头、无 summary；`SettingsScreen.kt:98-103` vs `AboutScreen.kt:91-97`；`AboutScreen.kt:77-84`（备份 / CI 开关）。
- **影响**：找一个开关要扫全屏同样式的 9 行；「检查更新」两个入口结果长得不一样，用户不知道哪个是真的；偏开发的 CI 开关和日常版本信息混在一页。
- **推荐方案（供所有者选，本轮不实施）**：
  1. **分 4 组 8 条**：账号 ｜ 阅读与存储：外观、下载、存储 ｜ 系统：隐私、高级、日志 ｜ 应用：关于。加组标题（`titleSmall` / 13sp、`onSurfaceVariant`，不要卡片化），组内保留现有行高；入口条目右侧给状态摘要（账号「已登录 n 个」、存储占用、版本号）。不新增业务逻辑，摘要只读现有设置/状态。
  2. **更新只留一个入口**：设置首页删掉「检查更新」；「关于」页保留并改为跳 `UpdateScreen`（现有完整页）。旧 `AppUpdater.checkForUpdate + showNewVersion` 弹窗只留后台自动检查复用，或一并改用同一渲染。设置 → 关于 → 检查更新仍 2 步可达。
  3. **「使用 CI 快照更新」挪到「高级」**；「更新前备份数据」「自动检查更新」留在关于页（或合并成「更新」小组，二选一请所有者定）。
- **影响面**：`SettingsScreen.kt`（删 1 条、加 4 个组头与摘要）、`AboutScreen.kt`（`:77-119` 调整；`:91-97` 改跳转；`:103-155` 旧弹窗保留自动检查用或下线）、`PreferenceWidgets.kt`（需加组标题组件）、`core/i18n` 文案；`UpdateScreen` 本身不动。不碰数据库 / 下载 / 同步 / 更新源选择逻辑，不改数据。自动更新调用点（`AboutScreen.kt:93`、后台检查处）需回归。工作量约半天，建议批准后单独做，不与今晚四条混在一起。
- **验收判据（若批准）**：设置首页 4 组 8 条，一屏内能看到 4 个组标题；各条摘要与实际状态一致；「检查更新」只在关于页出现 1 次，进入即 `UpdateScreen`；CI 开关只在高级出现；关于页不再出现第二个检查更新入口。

### 6.3 今晚四条验收动作（交给质检）

| 条目 | 动作 | 证据 |
|---|---|---|
| #18 | 1.0.236 → 设置 → 检查更新 → 拿到 1.0.242 说明；顶部/中段截图；关于页弹窗同验 | 3 张截图 + 文案扫描无 `##` / `**` / 反引号 |
| #19 | 搜 `1363528` 进全部源结果；点「全部源 / 禁漫 / E-Hentai」各截一张；断网看三个重试点 | 截图 + `uiautomator dump` 量 >=48dp（>=132px）；`git grep` 无「五个源」「E / H」 |
| #20 | 无下载记录进下载；点「去首页」；切 简中 / 繁中 / 繁港 / 英文 | 4 张截图 + 返回后不回到空态 + `git grep` 无「这里是下载项目」 |
| #21 | 首页三个源 + 历史 + 下载 + 英文首页各 1 张；点首页搜索条进搜索页 | 6 张截图；首页无「HentaiWorld」占位 |

未验证：以上四条均未上机复跑；截图日期 12-16 / 12-17，代码行号已按当前 main 复核；下载空态最后一张实机截图是 1.0.186（12-16），当前代码未变但需重截。
