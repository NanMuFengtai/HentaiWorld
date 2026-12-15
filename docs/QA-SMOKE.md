# HentaiWorld 出包冒烟清单

出包前必跑的一张可勾选清单。**跑不过不出包。**

为什么有这份东西：返回键失效、设置页退不出来、点了没反应这类问题，靠「改完点一遍」漏到用户手机上已经不是一次两次。清单的作用是把「我觉得没问题」换成一条条能重复执行、失败会留下证据的步骤。

- 自动化：`tools/qa-smoke.sh`（adb 驱动，无人值守）
- 像素判据：`tools/qa-tab-state.py`（判「哪个源标签是选中的」，见第 5 节）
- 手工补充：第 8 节（真机、账号、人工判断才能验的）
- 门禁写法：`docs/ACCEPTANCE.md` 的「出包门禁」一节
- 判据：脚本退出码 0；失败会打印「第 N 步失败：期望 X，实际 Y」，并把截图与 logcat 存到 `out/qa-smoke/<时间戳>/`

> **硬约定**：判据必须跟着交互走。抽屉结构、标签条、合并页、搜索流程一变，脚本和这份文档当天就要改——不改就是**假绿**，比不跑更危险。

---

## 1. 怎么跑

```bash
# 最常用：装新包并跑全套（门禁就是这一行）
bash tools/qa-smoke.sh -s emulator-5554 --pkg com.nmft.hentaiworld.app --apk out/HentaiWorld-<版本>.apk

# 已经装好了，直接跑
bash tools/qa-smoke.sh -s emulator-5554

# 只跑某一步（改完导航就只验导航相关）；单步跑会自动把应用拉回前台
bash tools/qa-smoke.sh --only S05

# 一趟跑完、把所有红都列出来（看「哪些功能还没落地」用这个）
bash tools/qa-smoke.sh --keep-going

# 看清单本身
bash tools/qa-smoke.sh --list
```

退出码：

| 退出码 | 含义 | 该怎么办 |
|---|---|---|
| 0 | 全部通过 | 可以出包 |
| 1 | 某一步失败（`--keep-going` 时是「有红」） | 看打印的「第 N 步失败」，翻 `out/qa-smoke/<时间戳>/stepN-*.png` |
| 2 | 没有可用设备 | 先起机位，**这种情况绝不当作通过** |

**两种跑法的区别**：默认一红就停（门禁用，快），`--keep-going` 每步在子 shell 里跑、红了继续（梳理「哪些还没做」用）。报告红清单时用后者，别拿默认那趟当结论。

**别用 `connectedAndroidTest` 当门禁**：它会把 debug 包往所有在线模拟器上装，别人正在验的机位会被搞成 offline（12-11 晚真发生过）。

---

## 2. 跑之前的前提

| 项 | 要求 | 为什么 |
|---|---|---|
| 设备 | API 26+，`adb devices` 里能看到 | 找不到就退 2，不假装通过 |
| 语言 | 中文或英文都行，但**两种文案都要认** | 「收藏」是写死简体，`历史/下载/设置` 走资源，英文机上是 History/Downloads/Settings |
| 包名 | 正式包 `com.nmft.hentaiworld.app`，debug 包 `…app.debug` | 前景判断两种写法都认（`mCurrentFocus` 报的是 manifest 包名，不带 `.debug`） |
| 网络 | 能通；断了会按「错误态 + 重试」判定为可接受（`NET_DEGRADED`） | 首屏要拉数据，绑太死会假红 |
| 签名 | 覆盖安装那步要求与设备上已装的包同签名 | 换签名必装不上：`INSTALL_FAILED_UPDATE_INCOMPATIBLE` |
| Python | `tools/qa-tab-state.py` 需要 Pillow（DSH 自带 python 有） | 像素判据只在这一处用到，可用 `PY=...` 覆盖 |

冷启动会依次撞上两个拦路的东西，脚本自动处理：

1. **「应用链接未验证」系统提醒**（Android 12+）——盖在列表上，不处理后面每一下都点在弹窗上。脚本勾「不再显示」再取消。
2. **免责声明 / 登录页**——脚本点「游客模式」（英文机 `Guest mode`）。

**每轮开局**先恢复设备库基线，报告里带一行「实验前提」：

```bash
bash tools/qa-db-snapshot.sh restore baseline   # 会打印 v27 GALLERIES=… DOWNLOADS=… HISTORY=… PROGRESS=…
```

---

## 3. 当前交互（12-12 目标形态）

```
内容页
  折叠搜索栏：汉堡 + 提示词（右上角不许有任何按钮）
  源标签条：E-Hentai / nhentai / hitomi / 绅士漫画 / 禁漫 / 哔咔（可横滑）
    └ 点标签 = 滑过去；手指左右滑 = 换相邻源；下滑时跟搜索栏一起收起
  列表：当前源内容
抽屉（固定，不随源变化）
  全局收藏 / 历史 / 下载（六源合并，页内有源筛选 chip）
  左下角：⚙ 设置（content-desc=设置，只有图标）
```

---

## 4. 清单（13 步）

| # | 步骤 | 判据 | 脚本函数 | 状态 |
|---|---|---|---|---|
| S01 | 冷启动到首屏 | 进程存活、前台是本应用、列表有内容（或错误态+重试） | `step1_cold_start` | [ ] |
| S02 | 抽屉 → 齿轮设置 → 返回 | 点 `content-desc=设置`；返回后回内容页，**应用没退出** | `step2_drawer_settings_back` | [ ] |
| S03 | 设置 → 检查更新 → 返回 | 回到**设置页**，不跳首屏 | `step3_settings_update_back` | [ ] |
| S04 | 设置 → 关于 → 返回 | 回到设置页 | `step4_settings_about_back` | [ ] |
| S05 | 点源标签切源 | 内容首屏文本变 **且** 选中态移到目标源（像素判据） | `step5_tap_source_tab` | [ ] |
| S06 | 左右滑手势切源 | 滑一下选中标签换到相邻源 **且** 内容跟着变 | `step6_swipe_source` | [ ] |
| S07 | 进详情 → 返回 | 列表位置保留（同一本还在） | `step7_detail_and_back` | [ ] |
| S08 | 全局下载页 | 从抽屉进；**有源筛选 chip**；能出 | `step8_unified_downloads` | [ ] |
| S09 | 全局历史页 | 同上 | `step9_unified_history` | [ ] |
| S10 | 全局收藏页 | 同上；「收藏」取第一个（全局在前、该源在后） | `step10_unified_favorites` | [ ] |
| S11 | 标签条跟随滚动 | 下滑三屏后标签条**收起**；上滑回来 | `step11_tab_strip_follows_scroll` | [ ] |
| S12 | 跨全部源搜索 | 点搜索栏→输词→回车；结果页出现 **≥2 个源标记** | `step12_search_all_sources` | [ ] |
| S13 | 覆盖安装后数据还在 | `eh.db` 不缩水、装完能启动（debug 包才验得了） | `step13_reinstall_keeps_data` | [ ] |

`[x]` 通过 / `[!]` 失败（附证据路径）/ `[~]` 跳过（写明原因）

---

## 5. 每条判据为什么能防假绿

这一节是这份清单的核心。断言的写法比覆盖多少条更重要。

### S05 点标签：为什么不能只看「标题变了」

标题变是最容易骗人的：折叠态搜索栏里的页面标题本身就叫「禁漫」，切源后它会跟着变，但内容可能根本没换（列表没重新拉、或者只是列表被清了）。所以两条一起验：

1. **内容区首屏文本签名变化**：取标签条以下、前 6 条长度 ≥6 的文本，拼成一个串；切源前后必须不同。
2. **选中态跟着走**：选中态只体现为底色/描边/字重，**不进无障碍树**——`uiautomator` 的 `text`/`bounds` 里读不到。所以用 `tools/qa-tab-state.py` 截图算像素：选中标签有一层该源色的浅底（alpha≈0.14）+ 描边，采样胶囊内边距处的均值色，和中位数比，最大差异那个就是选中。

判不出来时脚本**报红，不放过**（输出会说「判不出来」），因为放过就等于给自己发假绿。

两个实测踩出来的坑，写在这里免得下次再踩：

- **同名字节点**：页面标题也叫「禁漫」/「E-Hentai」，直接按文字点会点进搜索页（真实发生过）。所以点标签只认 `y1 > 200` 的那一行。
- **中文截断**：gawk 在 UTF-8 locale 下 `substr` 按字符算、在别的 locale 下按字节算，截中文会截出半个字，比对永远不相等。所以找节点用 `grep -F`、抠坐标用 `sed`，不碰多字节。

### S06 左右滑：这条是「Pager 落没落地」的探针

没有 `HorizontalPager` 时，手指在内容区横滑什么都发生不了（可能倒是触发了别的滑动）。判据是：**滑完选中标签必须换到相邻源，且内容跟着换**。只看「滑完没崩」是假绿。

### S11 标签条跟随滚动：区分「钉住」「滚走」「收起」

三个状态要分清：

- **钉住**（现在的 bug）：列表滚了，标签条不动。
- **滚走**：标签条在滚动内容里被一起推出去——看起来「没了」，但上滑回来时是跟着列表回来的，不是独立收起。
- **收起**（要的）：跟搜索栏一起折叠，上滑立刻回。

脚本判的是「下滑三屏后标签条不可见 + 上滑后回来」。这条判据能抓住「钉住」；对「滚走 vs 收起」分得不够细，**所以配一条人工确认**（手点一遍看它是不是跟搜索栏同步动）。判据不完美的地方写出来，比假装完备强。

### S12 跨源搜索：为什么必须数「源标记」

单源搜索结果页和跨源结果页长得几乎一样——都有列表、都有标题。唯一的结构差异是**结果里出现多个源的标记**。所以判据是：结果区（标签条以下，`y1 > 380`）出现过的源名 ≥2。

只看「有结果」会假绿：那个结果可能来自一个源。只看「有 chip」也不够：chip 是筛选器，跨源页和单源页可能都有。

顺带一条：`输入 → 回车` 之后不允许多一跳「选源」。脚本没检测中间页（步骤太碎，容易抖），这条留给人工。

---

## 6. 每一步失败了怎么查

| 现象 | 先查什么 | 结论 |
|---|---|---|
| 第 1 步红，`Error type 3` | `--pkg` 对不对、装没装 | 环境问题 |
| 第 1 步红，pidof 为空 | logcat 搜 `FATAL EXCEPTION` | 启动即崩，阻断 |
| 第 2/3 步红，返回后前台是 Launcher | 返回栈（NavHost start 计算、`lastNavIndex`） | 用户级事故，阻断 |
| 第 2 步红，找不到齿轮 | 齿轮的 `content-desc` 是否还是设置、insets 是否给 Bottom | 点了没反应 |
| 第 5 步红「找不到 X」 | 标签条是否在屏幕内（先 scroll_to_top）、标签文案是否改了 | 定位问题或文案改了 |
| 第 5 步红「判不出来」 | `qa-tab-state.py` 的距离输出：选中态差异是不是被改小了 | 判据不可用，别当成通过 |
| 第 6 步红 | 有没有 Pager；横滑手势是否被列表吃掉 | 功能没落地 |
| 第 8/9/10 步红「没 chip」 | 是不是点到该源自己的页面 | 入口或顺序变了 |
| 第 11 步红 | 标签条是不是钉在列表外面（不在滚动内容里） | 收起没做 |
| 第 12 步红 | 搜索是不是还按当前源走 | 跨源搜索没落地 |

---

## 7. 证据

每次运行一个目录 `out/qa-smoke/<YYYYmmdd-HHMMSS>/`：

```
step6-fail.png          失败那一步的屏幕
step6-logcat.txt        失败前 400 行 logcat
final-logcat.txt        跑完之后的 logcat（--keep-going 是 keepgoing-logcat.txt）
```

贴问题给码匠时**带上这两个文件**。`--only Sxx` 复跑单步，证据目录按时间戳新建，不覆盖上一次。

---

## 8. 手工补充项（脚本覆盖不到）

| # | 项 | 怎么做 | 判据 | 状态 |
|---|---|---|---|---|
| M01 | 应用内更新授权跳转 | 真机装旧包 → 检查更新 → 有更新时点「下载并安装」 | 未授权时**直接跳系统「安装未知应用」页**，不是先下 12MB 再报没权限 | [ ] |
| M02 | 自更新端到端 | 授权后回来再点一次 | 系统弹「是否更新」→ App installed → 数据没丢 | [ ] |
| M03 | 标签条「收起」的观感 | 手点：慢慢下滑再上滑 | 标签条与搜索栏**同步**收放，不是各自为政 | [ ] |
| M04 | 搜索流程的手感 | 手点：点搜索、输词、回车 | 中间没有「先选源」这一步；结果一页连续往下看 | [ ] |
| M05 | 抽屉切换不重建 | 切三个源，每切一次开抽屉看 | 抽屉项与顺序完全不变，不闪不重建 | [ ] |
| M06 | 真机覆盖安装 | 真机装新旧两版 | 能覆盖、能启动、历史/收藏都在 | [ ] |
| M07 | 收藏双写 | 详情页收藏一本有源的书 | 站内出现在该源收藏、本地也出现在全局收藏 | [ ] |
| M08 | 深色模式 | 外观切深色，重走 S02/S08/S09/S10 | 不白屏、不闪、文字可读 | [ ] |

M03/M04 是脚本判据的盲区，必须人工看一眼。

---

## 9. 什么时候必须跑

| 时机 | 跑什么 |
|---|---|
| 每晚合分支前 | 全套 13 步 |
| 08:00 出包前 | 全套 + 装的是**这一版要发出去的包** |
| 改抽屉 / 导航 / 设置入口 | S02、S03、S04、M05 |
| 改标签条 / Pager | S05、S06、S11、M03 |
| 改搜索 | S12、M04 |
| 改三个合并页 | S08、S09、S10、M07 |
| 改更新链路 | S03、M01、M02 |
| 改数据层 / 迁移 | S13、M06 |

---

## 10. 维护约定

- **新功能加一步**，别往别人那步里塞断言；编号顺排，`--list` 能看见。
- **写判据前先看真页面**：别想当然。（例：曾经拿「内容页有没有主页两个字」当判据，而「主页」是抽屉项，列表页上根本没有。）
- **能验「进的是哪一页 / 切到了哪个源」就别只验「进来了 / 变了」**。
- **写完先故意改坏一次**：传错包名、传不存在的设备、指到未落地的功能，确认它真会红、真留证、退出码真是 1/2。
- **文案会变、会分语言**：断言里的中文来自 `core/i18n/src/commonMain/moko-resources/zh-rCN/strings.xml`；抽屉里「收藏」是写死简体，其余走资源。

---

## 11. 最近一次基线

```
2026-12-12 10:45  设备 emulator-5554  debug 包（main=7c2692a，1.0.x-SNAPSHOT）
实验前提：restore baseline → v27 GALLERIES=9 DOWNLOADS=8 HISTORY=10 PROGRESS=0
命令：bash tools/qa-smoke.sh -s emulator-5554 --keep-going
绿：S01–S05、S07–S10（10 步）
红清单（3 步，全部对应还没落地的功能）：
  ✗ S06  左右滑手势切源：滑一下应该滑到相邻源（内容区没有 Pager，手指划不动）
  ✗ S11  源标签条跟随滚动：下滑收起、上滑回来（连翻三屏后标签条还钉在原地）
  ✗ S12  搜索：点搜索栏 → 输词 → 直接回车 → 跨全部源的结果（只数到 0 个源标记，还是单源搜索）
跳过：S13（没传 --apk）

失败路径复验：错包名 → 退出码 1 且留截图/logcat；不存在的设备 → 退出码 2。
```

红清单里这三条正是 12-12 白天要做的三件事。功能落地后这三步转绿才算完；**不要**为了变绿去放宽判据。

（每轮的数字与红清单写在这里，别写「应该没问题」。）

---

## 12. 待补判据（已确认现象、判据还没验证过）

用户 12-12 用 1.0.106 截图报了三条，其中两条这一轮没能量到，记在这里免得丢：

### A. 顶栏「卡片透底」（未复现）

- 现象：深色模式下，列表滚动时卡片内容从搜索条上方/两侧透出来（用户截图 1）。
- 浅色模式：**未复现**（列表页顶栏收起后是空白，不是透底）。
- 判据思路：顶栏可见时，取样左边缘 `x∈[0,40]`、`y∈[顶栏顶..顶栏底]` 的像素带，
  与背景色差异超过阈值即红。需要先在深色模式确认现象，再进脚本——
  **没验证过的判据不进脚本**，否则又是一条假绿。

### B. 绅士漫画详情顶部（未量到）

- 需要代理（`adb shell settings put global http_proxy 10.0.2.2:7890`）wnacg 才出图。
- 这一轮挂了代理但页面三分钟没加载出来，没拿到数值。等页面能加载再按 S14 同口径量。

### 已量到的（写进 S14）

| 站点 | 顶栏收起后第一个内容 y | 空隙（减状态栏 63） | 结论 |
|---|---|---|---|
| E 站 | 416 | **353px** | ❌ 空白带 |
| hitomi | 866 | **803px** | ❌ 空白带（与用户截图一致） |

---

## 13. 顶栏遮挡（S19，12-13 加）

用户 12-13 两次报「又顶到最上面了」：早上是**首页搜索胶囊**，中午是**搜索页输入框**
（截图里状态栏时钟直接压在搜索框上）。两次同一个根因——自绘顶栏把
windowInsetsPadding(statusBars) 放在了 .height() 之后，Compose 把它当成内部 padding，
节点外框仍贴 y=0。所以这条必须**同时看两个顶栏**，只验首页会漏掉搜索页。

判据（全部用 uiautomator dump 的 bounds，不目测）：

| 位置 | 判据 | 1.0.147 实测 | 1.0.148 实测 |
|---|---|---|---|
| 首页胶囊 | 顶边 ∈ [状态栏底, +8] | 63 ✅ | 63 ✅ |
| 搜索页输入框 | 顶边 ≥ 状态栏底 | **22** ❌ 被压住 | 85 ✅ |
| 返回首页 | 胶囊顶边不变形 | — | 63 ✅ |

为什么这样判：

- **胶囊不按文字节点量**：文字在胶囊内部，比外框小一圈，HentaiWorld 文字顶边 105，
  胶囊外框 63，差 42px。按文字量会把「贴顶」判成「正常」。
- **状态栏底不写死 63**：密度一变（wm density 560 时状态栏 84px）写死就全红。
  每次从 dumpsys window 的 	ype=statusBars frame= 读。
- **反向验证过**：1.0.147 上跑 S19 必红（「实测 22」），1.0.148 上必绿（85）。
  判据不会因为「页面刚好没打开」而假绿——读不到胶囊或输入框直接判红。

### 同轮扫过的同类页面（1.0.148，状态栏底 63）

| 页面 | 文本/可点节点最小顶边 | 结论 |
|---|---|---|
| 详情页 | 85 | ✅ |
| 历史 | 85 | ✅ |
| 下载 | 85 | ✅ |
| 全部收藏 | 85 | ✅ |
| 设置 | 85 | ✅ |
| 抽屉 | 63（抽屉面板从状态栏底开始） | ✅ |

口径：dump 里任何「有文字 / 有 content-desc / 可点」的节点，顶边 < 状态栏底即违例
（全屏容器除外）。这也能抓「返回按钮画进状态栏」这类变体。

### 环境坑：/sdcard/... 被 Git Bash 改写

db 是原生 Windows 程序，Git Bash 会把 uiautomator dump /sdcard/x.xml 的参数改写成
C:/Program Files/Git/sdcard/x.xml，dump 静默失败、cat 回空 → dump_ui 返回非零，
所有依赖 dump 的步骤一起假红。脚本顶部已 export MSYS_NO_PATHCONV=1。

---

## 14. 阅读进度防丢（tools/progress-kill-check.sh，12-13 加）

砖家 12-13 的硬指标是「异常退出重新打开，阅读进度不丢失」。这条判据量的是：
翻页 → m force-stop（模拟被系统杀）→ 重开 → 续读页码是否还在。

`ash
bash tools/progress-kill-check.sh -s emulator-5562 --page 7 --kill immediate
bash tools/progress-kill-check.sh -s emulator-5562 --page 7 --kill delay --delay-ms 1500
`

**页码从哪读**（不要用 uiautomator 的页码节点）：阅读器底部是 RollingNumber 逐位渲染，
dump 里是「291」「1」这种碎节点、RTL 下左右还反过来，拼出来会错（实测 dump 说 1、
logcat 说 2）。所以脚本用两路：进阅读器读 PageLoader: reader tick: 当前 N/M（每 ~10s 一行），
杀进程重开读详情页按钮 Read page N。

**翻页手势**：RTL 方向，左→右慢拖 input swipe 200 1200 900 1200 700 稳定 +1 页。
60ms 快甩实测有时不动、有时一下两页——别用它做判据。

### 实测：500ms 防抖窗口是真的（hitomi，v1.0.148）

ProgressStore 的设计是「内存先改、500ms 后落盘」，lush() 在生产代码里**没有任何调用点**
（只有 pp/src/test/.../ProgressStoreTest.kt 在调）。实测 hitomi（会写统一进度表的源）：

| 动作 | progress.json 里的 page |
|---|---|
| 翻页后 419ms 读 | 0（旧值） |
| 翻页后 901ms 读 | 1（新值） |
| 翻页后 337ms 读 | 0（旧值） |
| 再等 1.3s 读 | 1 |
| 翻页后立刻 force-stop | 停在 1（刚翻的第 2 页丢了） |

结论：**翻页后约 0.5s 内被杀，那一页必丢**；这不是猜，是读文件读出来的。

### 另一个更硬的问题：统一进度表只覆盖两个源

ProgressStore.set(site, id, ...) 只有在 progressSite/progressId 非空时才写。
四个 loader 都用 PageLoader(scope, null, ...)（info=null），其中只有
HitomiPageLoader / HtmangaPageLoader 覆写了 progressSite/progressId；
NhentaiPageLoader / JmPageLoader / PicacgPageLoader 没覆写 → site/id 是 null →
**统一进度表对这三个源从来没写过**。设备侧证据：在 nhentai 读到第 12 页后，
/data/data/<pkg>/files/progress.json 根本不存在；只有 iles/nhentai/history.json。

---

## 15. 进度强退矩阵（tools/progress-kill-matrix.sh，12-13 加）

砖家拍板后，把单次检查扩成矩阵：**固定同一本、同一章节**，A/B 两组各 N 次。

`ash
bash tools/progress-kill-matrix.sh -s emulator-5562 --site hitomi --group A --runs 5
bash tools/progress-kill-matrix.sh -s emulator-5562 --site hitomi --group B --delay-ms 1500 --runs 5
`

- **A 组**：翻页后立即 m force-stop（打 500ms 防抖窗口）
- **B 组**：翻页后等 1500ms 再 kill（对照，应该保住）

每轮三路证据：磁盘 iles/progress.json 里这本书的 page（adb root 读）、
重开详情页的「续读 N / Read page N」、阅读器 eader tick: 当前 N/M。

**两个必须知道的坑**（都踩过）：

1. **别用 700ms 慢拖做 A 组**：手势本身比 500ms 窗口长，杀进程时早落盘了，
   会量出「不丢」的假结论。A 组用「点左边缘翻一页」+ 同一条 shell 里立刻 kill。
2. **重开不会恢复阅读器**：实测 force-stop 后应用只回列表，必须按书名（前 10 字前缀）
   重新定位同一本。列表刷新会换掉第一张卡，按位置点会串书。

### 1.0.148 基线（旧实现，500ms 防抖）

hitomi《Tadareta Boshi no Himitsu》A 组（立即杀）：4 次有效，**4/4 都回到翻页前那页**（丢 1 页）。
同书 B 组（等 1.5s 杀）：3 次有效，**3/3 停在翻过去那页**（没丢）。
→ A/B 对照说明那一页确实翻过去了，差别只在杀的时间——窗口是真的。

---

## 16. v1.0.156 实测补充（12-13 晚）

包：pp-x86_64-release.apk，sha256 8304a8a9…652b3，versionName 1.0.156 / code 10156，
装在 5562（先卸旧 release 包再装）。

### 翻页到落盘的空窗（hitomi，新实现「立刻异步落盘」）

	ools/progress-flush-latency.sh：翻一页后每 100ms 读一次 progress.json。

| 时刻 | progress.json |
|---|---|
| 翻页前 | page=0 |
| 翻页后 271ms | page=0（旧值） |
| 翻页后 796ms | page=1（新值） |

同一次测量的首帧耗时（READER-FIRST-FRAME）中位数 **34ms**——也就是说页面早就翻过去了，
但进度要 0.3–0.8s 才写进文件。这段时间被杀就丢那一页。

### 矩阵（v1.0.156，hitomi《Hitozuma Nikubenki Koumon Jusei》id 4401334）

A 组（点击翻页 → 等 200ms → kill）：5 次，4 次有效，**4/4 回到翻页前那页**。
B 组（等 1500ms → kill）：3 次，页码从 1 推到 4，**没丢**。
→ 翻页与落盘机制本身正常，丢的是「翻完还没落盘」那段时间。

### 判据修正（比 1.0.148 那版更严）

- **A 组不能 0ms 杀**：点击还没被处理，等于「用户没翻页」，测出来全是丢，但那是假红。
  实测首帧 34ms，所以 A 组统一用「翻页后 200ms 杀」。
- **force-stop 后应用只回列表**，不恢复阅读器：每轮必须按书名前缀重新进同一本。

### 缓存翻页耗时（READER-FIRST-FRAME）

	ools/reader-frame-perf.sh：进阅读器后左右交替翻 10 次，取 READER-FIRST-FRAME ... ms=。

首轮 5 个样本：min 30 / 中位数 34 / max 75 ms。**模拟器上全在 100ms 以内**；
真机、六源、冷缓存都还没测，别当成达标结论。

---

## 16. 取消左抽屉（12-15 用户要求，脚本适配）

用户原话：「左下角点开后左侧栏，我感觉内容太少了，干脆就取消掉吧，历史、收藏、下载、设置 都移动到右下角的那个按钮内吧。」

导航入口从「左抽屉」换成「右下角快捷菜单」后，旧脚本里所有 `open_drawer` 的走法都会假红。
这一版把脚本改成**只认右下入口**，并把旧的 drawer 检测留着专门用于「左边缘手势不许再拉出东西」的反证。

### 改了哪几处（`tools/qa-smoke.sh`）

| 位置 | 改动 | 为什么能防假绿 |
|---|---|---|
| 面板识别 | 新增 `menu_scan / quick_menu_is_open / drawer_is_open` | 只认「入口文案」不够——旧抽屉也有这四样。用**位置**区分：抽屉贴左上（最上面入口 y < 屏高 45%），快捷菜单从右下弹出（入口都在下半屏）；描述 `关闭导航菜单` 仍算旧抽屉 |
| 入口按钮 | 新增 `menu_entry_center` | 先认 content-desc（菜单/更多/导航/操作/Menu/More/Navigation），认不到再按几何兜底（右下角 90–260px 可点方块取离右下角最近）；支持 `QA_MENU_XY="x y"` 钉坐标。找不到就报「菜单打不开」，不拿页面判据凑数 |
| S02 / S03 / S04 | 不再拉抽屉，改 `tap_menu_entry 设置` | 进设置前先 `ensure_content_page + scroll_to_top`，不依赖上一步状态 |
| S08 / S09 / S10 | 合并页入口改从快捷菜单点 | 返回后再开一次菜单验证「能回列表」，防止卡在合并页的假绿 |
| S17 | 「抽屉里没有更多」→「快捷菜单里没有更多，且同时看到 ≥3 个全局入口」 | 面板打不开会直接红；不再把抽屉项打出来当对账 |
| S18 | 旧的「左下按钮滚动隐藏/回顶回来」像素判据→「回顶后菜单能打开」 | 入口挪到右下后是否随滚动隐藏是设计选择，只记录不判红；但**回顶后必须能打开菜单** |
| **新增 S20** | 四入口（历史/收藏/下载/设置）**各自能进**，设置看「外观/Appearance」分组，另外三个看合并页的源筛选 chip；每个入口按一次返回后：焦点仍在 `MainActivity`、没退出应用、回到内容页（设置页必须已离开） | 用「进了什么页面」而不是「点了没反应」判进没进；返回后还查前台焦点，不只看页面文字 |
| **新增 S21** | 左边缘 `x=3→700` 右滑 3 次 + 左下角 `y=2300` 右滑 1 次，**`drawer_is_open` 必须为假**；滑动后源标签条还在（没误触横滑切源） | 专防「删了按钮没删手势」；描述或左上入口任一命中即判拉出了抽屉 |
| `STEPS` / `STEP_TOTAL` | 21 步（原 19 步） | — |

### 新增探针 `tools/qa-menu-probe.sh`

铁匠的分支落地前没法确定新入口的 content-desc 和四项文案。第一次跑回归前先跑探针（只读，最后按返回关面板）：

```bash
bash tools/qa-menu-probe.sh -s emulator-5554 --pkg com.nmft.hentaiworld.app.debug
```

它打印屏幕尺寸、前台窗口、右下角所有可点节点、算出来的入口候选点，以及点开入口后的全部文本/描述。
若入口 desc 或文案跟脚本的候选集对不上，把输出贴回来，改 `menu_entry_center` 的 desc 候选或 `tap_menu_entry` 的文案即可；
**不要**在没看到面板之前就把 S20 的红色当成功能红。

另外 `tools/qa-menu-selftest.sh` 用假 dump 离线验证判据本身（不起设备）：
新菜单/旧抽屉/内容页零散文本/入口按 desc 命中/几何兜底/`QA_MENU_XY` 覆盖，共 8 组，全绿才算判据可用。

### 12-15 预习 1.0.172 时修掉的一处判据失效（S05/S06 依赖）

`tools/qa-tab-state.py` 原来按「文字左右外移 PAD_X 采胶囊底色」判源标签选中态。
12-14 起顶栏源标签改成文字页签 + 下划线后，所有标签采到的都是背景色 → `AMBIGUOUS` → S05 假红。
实测（1.0.172，1080×2400）：E-Hentai 文字框 `[110,279][252,342]`，下划线在 y≈346–352，
彩色 `rgb(238,196,147)`；未选中的三个标签下划线区高饱和像素为 0。
现在先数文字底边下方 `y2+2..y2+18` 横带里的高饱和像素，唯一突出者即选中；判不出再退回旧的底色逻辑。
同截图复测：`underline E-Hentai score=567`，其余 0 → `SELECTED=E-Hentai`。

### 一轮耗时

21 步：S20 四入口约 +1.5 分钟（4×(确保内容页 + 开菜单 + 进入 + 返回)），S21 约 +25 秒，
整体 **8–10 分钟**（原 19 步约 6–7 分钟）。

### 抽屉相关调用点（给码匠的只读核对，当前 `chore/qa-smoke` 基线 c8908b7）

Android 侧 `navDrawerState` 除了 `SourcePager` 抽屉本体，还有这些引用点（铁匠删抽屉时要一起处理）：

- `app/src/main/kotlin/com/hippo/ehviewer/ui/MainActivity.kt`
  - 425 `rememberDrawerState`、432 `navDrawerState.close()`
  - 597–599 `LaunchedEffect(navDrawerState.isOpen)` 同步 `visualSite`
  - 601 `LocalNavDrawerState provides navDrawerState`
  - 623–733 `ModalNavigationDrawer(drawerContent = ModalDrawerSheet ...)`
  - 804–809 抽屉手势参数 + `calculateFraction(..., navDrawerState.currentOffset)`
  - 914 `LocalNavDrawerState` 定义（若其它文件还要用，需保留或一起删）
  - 603 / 916 / 920–932 `LocalDrawerHandle` + `DrawerHandle`
- `app/src/main/kotlin/com/hippo/ehviewer/ui/screen/SearchBarScreen.kt:265-268`：`LocalNavDrawerState.current` → `drawerState.open()` 的汉堡按钮（顶栏左侧）
- `app/src/main/kotlin/com/hippo/ehviewer/ui/screen/DownloadsScreen.kt:413` 用的是 `ProvideSideSheetContent`（`sideSheetState` 侧边面板，不是左抽屉），别误删
- `core/ui/.../MutableSideSheet.kt`、`SideDrawer.kt` 是共享侧面板组件；`shared/src/.../ios/App.kt` 的 `drawerState` 是 iOS 端自己的实现（果匠已停工），Android 改造不涉及
- 测试：`app/src/test/.../DrawerDownloadsEntryTest.kt`、`DownloadDrawerBadgeTest.kt` 直接引用 `DrawerEntry` 列表

`qa-smoke.sh` 里 `open_drawer` / `close_drawer_if_open` / `tap_drawer_capsule` 已删除（仅保留 `drawer_is_open` 作反证），
`grep -n "open_drawer\|close_drawer" tools/qa-smoke.sh` 应为空。

### 1.0.175 实测（侧栏改造落地）后补的判据适配

- **快捷菜单是右上角独立弹窗**（`mCurrentFocus=… 弹出式窗口`，窗口 bounds `[345,63][1080,715]`），
  弹窗打开时 uiautomator dump 里**只剩面板节点、底页全部消失**；文案：前往 = 历史 / 收藏 / 下载 / 设置，
  本页 = 随机 / 刷新 / 跳页 / 末页（只有列表页有）。因此 `quick_menu_is_open` 判「同屏 ≥3 个入口且 x 不在左 35%」，
  不再按「下半屏」判（面板在屏幕上方，按下半屏会把弹窗误判成旧抽屉）。
- 入口主按钮：1.0.175 的 uiautomator 里没有带 desc 的 clickable 节点，走几何兜底（右下 147×147，中心 964,2284）命中。
- 主按钮是 `功能菜单` 但 dump 里不在 clickable 节点上；`menu_entry_center` 的 desc 分支暂未命中，仍靠几何兜底。
- 空态合并页没有「单字源筛选 chip」：历史「这里是阅读历史」（有数据时只有卡片 + 底部「历史」）、
  下载「下载 - 全部 / 这里是下载项目」、收藏「本地收藏 / 什么都没有找到」。S08–S10 改用 `merged_page_kind` 判页面，
  并在 S20 用各页文案作进入判据，不再依赖数据是否为空。
- 弹窗动画/窗口切换比 1.6s 慢：`open_quick_menu` 点后轮询最多 ~4s；`tap_menu_entry` 的超时从面板打开后起算
  （原来从点入口前起算，忙时 `while` 直接不执行报「找不到入口」）。
- 收藏入口文案改用 `全部收藏|All favourites|收藏|Favourites`（1.0.175 菜单里是「收藏」）。
