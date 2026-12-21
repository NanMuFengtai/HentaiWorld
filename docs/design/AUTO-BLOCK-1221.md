# 自动屏蔽（Auto-block）UX / 文案规格（2026-12-22）

- 基线：main `000a13b`（1.0.424 发布后），只读核对；**只写文档，不改代码/资源**。
- 需求口径（用户 12-21 定）：设置内独立入口（不与旧 E-Hentai 过滤合并）；右上角 + 添加关键字，关键字**区分大小写**；每条勾选「标题 / 标签」至少一项，都勾=任一命中即屏蔽；标题按**包含**匹配，标签按**整条精确**匹配（任意命名空间，可写 `female:ai` 限定命名空间）；不做正则；只过滤发现类列表（首页、分类、搜索、统一结果页、各源列表）；历史、收藏、下载不隐藏；不新增「已隐藏 N 部」提示。
- 数据层契约（`AutoBlockRule/AutoBlockStore/AutoBlockMatcher`、`auto_block_*` 存储、去重 OR flags、trim）按领航派给铁匠的契约；本文只管界面、交互和四语文案。
- 标签可用性事实（铁匠/领航已核）：E-Hentai、hitomi、哔咔列表带标签；**nhentai、绅士漫画、禁漫的列表接口不带标签**（标签只在详情），第一版不为它们补请求，所以标签规则只对前三个来源生效；界面必须如实说明，不能写成"全站标签都能过滤"。

## 1. 入口与设置首页摘要

- **位置**：设置首页「浏览与阅读」组（`SettingsScreen.kt:103-121`，现有 3 项：外观 / 阅读器 / 搜索与浏览）**末尾追加第 4 项「自动屏蔽」**；不改前 3 项顺序、不新增分组。复用 `PreferenceHeader`（`PreferenceWidgets.kt:49-65`）：左 icon、标题、单行摘要、右侧箭头。
- **图标**：`Icons.Default.Block`（与设置页现有 `Icons.Default.*` 线性图标一致；项目已用扩展图标）。**不要用 `Icons.Default.FilterAlt`**——旧 EhFilter 用的是它（`FilterScreen.kt:281`），会混淆两套过滤。若图标依赖不便，备选 `Icons.Default.VisibilityOff`。
- **标题**：`auto_block_title`。**摘要**：0 条显示 `auto_block_summary_empty`；≥1 条显示 `auto_block_summary_count`（`%1$d` = 规则条数）。摘要只放数量，不放关键字（"摘要最多 1 行省略"见 `PreferenceWidgets.kt:58`）。
- **导航**：新页面独立路由（如 `AutoBlockScreen`，放 `ui/settings/`，`@Destination<RootGraph>`），`SettingsScreen` 用 `navigator.navigate(AutoBlockScreenDestination)`；不改设置页别的行。
- **旧 EhFilter 不动**：E 站内的「屏蔽列表」（`EhScreen.kt:192` → `FilterScreenDestination`，标题 key 是 `filter`，四语叫「屏蔽列表 / 隱藏圖庫 / 屏蔽畫廊」）保持入口、数据、语义完全独立；新功能不叫「屏蔽列表」，key 全部 `auto_block_` 前缀，不复用 `filter*`。

## 2. 管理页（`AutoBlockScreen`）

**顶栏**：`TopAppBar`，标题 `auto_block_title`；`navigationIcon = { NavigationIcon() }`（`ui/main/NavigationIcon.kt:13-17` 已带返回键读屏名 `search_back`，不需要新 key）；`actions` 只有右上角一个 `IconButton(Icons.Default.Add)`，`contentDescription = stringResource(R.string.auto_block_add)`（≥48dp）。

**内容**（`Scaffold` 内 `LazyColumn` 或 `Column(verticalScroll)`，与其它设置子页一致；左右 16dp）：

1. **空态**（0 条）：居中 `Column`，`auto_block_empty_title`（titleMedium）+ 间距 + `auto_block_empty_desc`（bodyMedium onSurfaceVariant）。**空态不再放第二个添加按钮**——唯一添加入口是右上角 +，文案已指向它。
2. **规则列表**（≥1 条，按保存顺序，不排序）：每行高 ≥56dp，结构：
   - 左侧整块可点（`weight(1f)`，`clickable(role = Role.Button, onClickLabel = stringResource(R.string.auto_block_row_edit_a11y, keyword))`）→ 打开编辑弹窗（预填原值）。块内两行：**关键字原样显示**（bodyLarge、`maxLines = 2`、省略号；不改大小写、不省略中段）；**条件行**（labelMedium、onSurfaceVariant）：只勾标题=`auto_block_match_title`，只勾标签=`auto_block_match_tag`，都勾=`标题 + 标签`（两标签资源用 `" + "` 连接，三语与英文都自然）。
   - 右侧删除：`IconButton`（48dp，`Icons.Default.Delete`，tint 用 `onSurfaceVariant`），`contentDescription = stringResource(R.string.auto_block_row_delete_a11y, keyword)` → 弹删除确认。**不要**把删除放进编辑弹窗；左右两个点击区互不嵌套。
   - 行间用 `HorizontalDivider`（与设置页风格一致），不画卡片、不加圆角底色。
3. **说明区（始终显示，空态时也显示在空态下方）**：`auto_block_scope_title`（设置页 `SettingsGroupHeader` 同款小标题，或 labelMedium onSurfaceVariant）+ 三条正文（bodySmall onSurfaceVariant，行距自然、可换行）：
   - `auto_block_scope_where`
   - `auto_block_scope_tags`（诚实说明哪些源带标签、哪三个只按标题）
   - `auto_block_scope_case`
   放列表末尾（不吸底、不折叠、不弹教程）；不做成卡片或提示条。

**不要出现**：「已隐藏 N 部 / 已屏蔽 N 条」任何计数、Toast/Snackbar 报「已屏蔽」、被屏蔽项的占位卡或减低透明度（直接不显示，由各列表过滤实现）。

## 3. 添加 / 编辑弹窗（Material3 `AlertDialog`，沿用项目既有弹窗风格）

- **标题**：添加用 `auto_block_add`（与 + 读屏名同一条，长度短，直接复用）；编辑用 `auto_block_edit_title`。
- **关键字输入**：`OutlinedTextField`，`singleLine = true`，`label = auto_block_keyword`，`placeholder = auto_block_keyword_hint`，编辑时预填原关键字并选中/光标置尾。字段下方常驻说明 `auto_block_keyword_tip`（bodySmall onSurfaceVariant，最多两行）。不限制输入法类型（可输入英文、中文、冒号）。
- **条件选择**：小标题 `auto_block_match_section`（labelMedium onSurfaceVariant）+ 两行勾选，行高 ≥48dp、整行可点（`toggleable(role = Role.Checkbox)`）、`Checkbox` 在左 + 文字：
  - `auto_block_match_title`（标题包含，按字面子串，区分大小写）
  - `auto_block_match_tag`（标签整条匹配；含命名空间写法见上一条说明）
  两项互相独立、可都勾；不设默认勾选（新建时为全不勾，不替用户预设）。
- **保存按钮**：`auto_block` 弹窗 confirm 用既有 `action_save`（保存 / 儲存）；**始终可点**（只在保存中禁用）。点击时依次校验，不通过就把错误显示在对应位置、**不关闭弹窗**：
  1. 关键字 `trim()` 后为空 → 字段 `isError = true`，`supportingText` 显示 `auto_block_keyword_hint`（"输入关键字"，复用）；
  2. 两个都没勾 → 选项下显示 `auto_block_error_match_none`（error 色）；
  3. `trim()` 后长度 > 80（建议值）→ 字段错误 `auto_block_error_too_long`（`%1$d = 80`）；
  4. 重复：与其它规则 `trim()` 后**完全相同**（区分大小写，`"AI"` 与 `"ai"` 不算重复）→ 字段错误 `auto_block_error_duplicate`（编辑时排除自己）；不合并、不覆盖，用户可取消后去点已有规则编辑。
  用户改动关键字或勾选后清掉对应错误。`imeAction = Done` 触发同一次保存校验。
- **取消**：dismiss 按钮 `action_cancel`（新增通用 key；不复用 `history_cancel` 这类带页面前缀的 key）。
- **保存行为**：关键字只做首尾 trim，内部空格保留；新规则追加到列表末尾，编辑原位替换；写 `AutoBlockStore` 后关闭弹窗。**成功后不弹 Toast/计数**，列表和设置摘要随 `StateFlow` 即时更新。输入中途取消不保存。
- **长度上限理由**：80 字符足够覆盖 `namespace:tag` 和长标题片段，又防止误粘贴整段文本；只是 UI 上限，数据层仍按铁匠契约归一化（空关键字/两项都不勾丢弃、重复 keyword OR flags 去重）。
- **删除确认**（管理页点删除时）：`AlertDialog`，标题 `auto_block_delete_title`，正文 `auto_block_delete_message`（`%1$s` = 该规则关键字原文），confirm=`delete`（既有），dismiss=`action_cancel`；确认后立即删除（无撤销、无 Toast），取消回列表。删除确认不复述作用范围说明。
- **编辑弹窗**：不提供删除按钮；保存后回到列表；规则变化对已打开的发现列表是否立即刷新由数据/列表层决定（不改交互）。

## 4. 四语文案（新增 25 个 key：24 个 `auto_block_*` + 1 个通用 `action_cancel`）

写 `core/i18n/src/commonMain/moko-resources/{base,zh-rCN,zh-rTW,zh-rHK}/strings.xml`；占位符只用 `%1$s`（关键字）与 `%1$d`（数量/字数），四语一致。英文用美式拼写（`favorites`，与 1.0.359 en 统一方向一致）。

| key | base (en) | zh-rCN | zh-rTW | zh-rHK |
|---|---|---|---|---|
| `auto_block_title` | Auto-block | 自动屏蔽 | 自動隱藏 | 自動屏蔽 |
| `auto_block_summary_empty` | No rules | 未设置规则 | 尚未設定規則 | 尚未設定規則 |
| `auto_block_summary_count` | Rules: %1$d | 规则：%1$d 条 | 規則：%1$d 條 | 規則：%1$d 條 |
| `auto_block_add` | Add rule | 添加规则 | 新增規則 | 新增規則 |
| `auto_block_edit_title` | Edit rule | 编辑规则 | 編輯規則 | 編輯規則 |
| `auto_block_empty_title` | No rules yet | 还没有屏蔽规则 | 還沒有隱藏規則 | 還沒有屏蔽規則 |
| `auto_block_empty_desc` | Tap + in the top right to add a keyword. | 点右上角 + 添加关键字。 | 點右上角 + 新增關鍵字。 | 點右上角 + 新增關鍵字。 |
| `auto_block_keyword` | Keyword | 关键字 | 關鍵字 | 關鍵字 |
| `auto_block_keyword_hint` | Enter a keyword | 输入关键字 | 輸入關鍵字 | 輸入關鍵字 |
| `auto_block_keyword_tip` | Tag rules match the whole tag; write namespace:name (e.g. female:ai) to limit to one namespace. | 标签规则按整条匹配；可写「命名空间:标签」限定范围（如 female:ai）。 | 標籤規則按整條符合；可寫「命名空間:標籤」限定範圍（如 female:ai）。 | 標籤規則按整條符合；可寫「命名空間:標籤」限定範圍（如 female:ai）。 |
| `auto_block_match_section` | Block when | 屏蔽条件 | 隱藏條件 | 屏蔽條件 |
| `auto_block_match_title` | Title contains | 标题包含 | 標題包含 | 標題包含 |
| `auto_block_match_tag` | Tag matches whole tag | 标签整条匹配 | 標籤整條符合 | 標籤整條符合 |
| `auto_block_error_match_none` | Choose at least one condition | 至少勾选「标题包含」或「标签整条匹配」 | 至少勾選「標題包含」或「標籤整條符合」 | 至少勾選「標題包含」或「標籤整條符合」 |
| `auto_block_error_duplicate` | This keyword already exists. Edit that rule instead. | 该关键字已存在，请编辑已有规则 | 此關鍵字已存在，請編輯現有規則 | 此關鍵字已存在，請編輯現有規則 |
| `auto_block_error_too_long` | Keyword is too long (max %1$d characters) | 关键字过长（最多 %1$d 个字符） | 關鍵字過長（最多 %1$d 個字元） | 關鍵字過長（最多 %1$d 個字元） |
| `auto_block_scope_title` | What it affects | 作用范围 | 作用範圍 | 作用範圍 |
| `auto_block_scope_where` | Only filters browse lists: Home, Categories, Search, all-source results, and per-source lists. History, favorites and downloads are not hidden. | 只过滤发现内容的列表：首页、分类、搜索、全源结果和各来源列表；不影响历史、收藏和下载。 | 只過濾瀏覽內容的列表：首頁、分類、搜尋、全源結果與各來源列表；不影響歷史、收藏和下載。 | 只過濾瀏覽內容的列表：首頁、分類、搜尋、全源結果與各來源列表；不影響歷史記錄、收藏和下載。 |
| `auto_block_scope_tags` | Tag rules only work on sources whose lists include tags (E-Hentai, hitomi, PicACG). On nhentai, wnacg and JM lists, only title rules apply. | 标签规则只对列表带标签的来源生效（E-Hentai、hitomi、哔咔）；nhentai、绅士漫画、禁漫列表只按标题规则过滤。 | 標籤規則只對列表含標籤的來源生效（E-Hentai、hitomi、嗶咔）；nhentai、紳士漫畫、禁漫列表只按標題規則過濾。 | 標籤規則只對列表含標籤的來源生效（E-Hentai、hitomi、嗶咔）；nhentai、紳士漫畫、禁漫列表只按標題規則過濾。 |
| `auto_block_scope_case` | Keywords are case-sensitive. | 关键字区分大小写。 | 關鍵字區分大小寫。 | 關鍵字區分大小寫。 |
| `auto_block_row_edit_a11y` | Edit rule %1$s | 编辑规则 %1$s | 編輯規則 %1$s | 編輯規則 %1$s |
| `auto_block_row_delete_a11y` | Delete rule %1$s | 删除规则 %1$s | 刪除規則 %1$s | 刪除規則 %1$s |
| `auto_block_delete_title` | Delete rule? | 删除规则？ | 刪除規則？ | 刪除規則？ |
| `auto_block_delete_message` | Delete the rule “%1$s”? This cannot be undone. | 删除规则“%1$s”？此操作无法撤销。 | 刪除規則「%1$s」？此操作無法復原。 | 刪除規則「%1$s」？此操作無法復原。 |
| `action_cancel`（通用，新增） | Cancel | 取消 | 取消 | 取消 |

**复用既有 key（不新增）**：`action_save`（弹窗保存）、`delete`（删除确认按钮）、`search_back`（顶栏返回读屏名，`NavigationIcon` 已用）、`auto_block_keyword_hint`（同时作空白校验文案）。

**用词口径**：zh-rCN 用「屏蔽 / 关键字 / 标题 / 标签 / 保存(既有 action_save)」；zh-rTW 沿用该文件既有「隱藏」（filter 词系）与「關鍵字 / 標題 / 標籤 / 搜尋 / 儲存(既有)」，不复用 zh-rHK 的「屏蔽」；zh-rHK 沿用其资源多数派「屏蔽 / 標題 / 標籤 / 搜尋 / 儲存」，历史/下载分别用「歷史記錄 / 下載」（与既有 `history_clear_title` HK「歷史記錄」一致）。来源名与既有 `search_source_*` 一致：哔咔 / 嗶咔，绅士漫画 / 紳士漫畫，禁漫。不做「遮蔽」新译。

## 5. 边界、TalkBack 与不做

- **关键字归一化**：保存时首尾 trim；空（或全空白）→ 不保存并提示；内部空格保留（标题字面包含、标签整条精确都由 matcher 处理）；区分大小写，`AI` 与 `ai` 是两条不同规则；重复按 trim 后完全相等判断（区分大小写）。冒号/命名空间写法不由 UI 额外校验或拆词（`contains(':')` 交给 matcher），用户可输入但只有长度上限。
- **不做正则**、不做多关键字一条规则、不做按来源/按页面的开关、不做规则导入导出、不做排序/拖拽、不做撤销。
- **不做「已隐藏 N 部」**：不加计数、不加 empty→非空时的隐蔽反馈、不在错误/空态文案里暗示「可能被屏蔽了」；列表为空仍按原空态/无结果文案（发现页被规则滤空时同上，不新造「全部被屏蔽」状态）。
- **不影响**历史、收藏、下载、阅读器、本地搜索结果（它们在发现列表之外；由数据层保证，不在界面另做开关或提示）。旧 EhFilter 入口与行为不动。
- **TalkBack / 触控**：+ 按钮读 `auto_block_add`；规则行读「关键字 + 条件」，可点操作名 `auto_block_row_edit_a11y`；删除按钮读 `auto_block_row_delete_a11y`；勾选行 `Role.Checkbox` 暴露 checked 态；两处错误文本要能被读屏读到（沿用项目 `OutlinedTextField` `isError + supportingText` 与 `semantics { error(...) }` 的现有做法；选项错误用 `liveRegion` 或紧跟选项的文字节点）；所有可点区 ≥48dp（+ 按钮、规则行、删除按钮、两条勾选行、弹窗按钮）。大字体（fontScale 2.0）下：规则关键字 `maxLines=2` 省略不撑破行，说明文案正常换行，弹窗内容可纵向滚动（`AlertDialog` 内容套 `verticalScroll`）避免按钮被挤出屏幕；360dp 下不出现按钮换行错位（未真机，需质检核）。
- **数据/同步文案**：界面不宣称跨设备同步或导出（规则存本地由铁匠实现；同步/备份是否包含不在本规格范围，不写进 UI）。

## 6. 验收清单（给质检/验收）

- 设置首页「浏览与阅读」新增第 4 行：图标/标题正确，0 条摘要「未设置规则」，加 1 条后返回摘要「规则：1 条」；旧「屏蔽列表」入口仍独立可用。
- 管理页：空态两行 + 右上角 +（TalkBack 读「添加规则」）；有规则时行显示关键字原文 + 条件，点行开编辑，点删除弹确认，确认后行消失、摘要更新、0 条回空态；全程无任何「已隐藏 N」计数。
- 添加/编辑：空白点保存→字段报「输入关键字」；两项都不勾→报至少选一；重复关键字→报已存在（`AI` 与 `ai` 不冲突）；>80 字→报过长（若实现上限）；只勾标题/只勾标签/都勾各自保存成功，编辑预填正确，取消不保存。
- 说明区：三段文字始终可见（空态/列表态），四语无中文泄漏；英文无「favourites」拼写混用。
- 过滤验证：标签规则只在 E-Hentai / hitomi / 哔咔 命中；nhentai / 绅士漫画 / 禁漫 只按标题命中（标签规则不生效且界面已有说明）；历史/收藏/下载不被隐藏；改规则后重新进发现列表按新规则过滤（已打开列表是否即时刷新按实现说明验收）。
- 四语截图：设置首页、管理页（空态、有规则）、添加弹窗（默认、错误）、编辑弹窗、删除确认 × 简中/繁中/香港/英文；深色 + 大字体/横屏各至少 1 张；TalkBack 抽查 +、规则行、删除、勾选、错误提示。

## 7. 给码匠的落点（不改数据层契约）

- `ui/settings/SettingsScreen.kt`：在 `SettingsScreen.kt:103-121` 组的 `settings_item_search_browse` 后插入一行 `PreferenceHeader(icon = Icons.Default.Block, title = R.string.auto_block_title, childRoute = AutoBlockScreenDestination, navigator = navigator, summary = if (count == 0) stringResource(auto_block_summary_empty) else stringResource(auto_block_summary_count, count))`；`count` 从 `AutoBlockStore.rules.collectAsState()` 取。
- 新 `ui/settings/AutoBlockScreen.kt`（+ `AutoBlockScreenDestination`）：顶栏、空态、规则列表、说明区、添加/编辑弹窗、删除确认都在这一个文件内即可；状态只读 `AutoBlockStore.rules.collectAsState()`，写用 `replaceRules`（由 ViewModel/协程完成，不直接读 DataStore）。
- 资源：`core/i18n` 四份 `strings.xml` 加 §4 的 25 个 key；不要动 `filter*` / `eh_filter*`。上限 80 是否采用、弹窗内容滚动等实现细节如与铁匠契约冲突，以领航协调为准。
