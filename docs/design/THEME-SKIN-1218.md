# 深浅色统一 + 「极简纸风」换肤设计规范

> 2026-12-18，皮匠。对象：`main` = `bb92524`（1.0.247 之后）。用户要求：①梳理精简深浅色模式逻辑；②在「设置 → 外观」增加换肤，参考 Clash Meta 风格截图（米白纸底、蓝色顶标/标题、圆角灰/白卡片、黑色线性图标行、干净列表），并配深色版。本文只定规则/token/验收，不改代码。
> 兼容：保留默认皮肤现有观感与品牌粉；布局、间距、字号、组件尺寸、信息层级、交互路径一律不动；换肤只换颜色（及列表图标着色），不搬 Clash 的结构。`UX-REVIEW-1218` 的设置重组（外观在「浏览与阅读」下）照旧，本页只是新增「皮肤」组。
> 记号：`码`=码匠（UI）；⚑=需所有者拍板（§7）。反引号色值均 sRGB。对比度为 WCAG 2.x 相对 luminance 实算，取两位小数。

---

## 1. 现状核查（当前 main 的事实）

### 1.1 模式链路：三个地方各说各话

| 事实 | 位置 |
|---|---|
| 模式存 `theme_2`，取值 `-1` 跟随系统 / `1` 关闭 / `2` 开启（= AppCompatDelegate 常量），默认 `-1` | `Settings.kt:80`、`app/src/main/res/values/arrays.xml:175-186` |
| 修改后等 100ms，Android 12+ 调 `UiModeManager.setApplicationNightMode`，所有版本再调 `AppCompatDelegate.setDefaultNightMode` | `SettingsCollector.kt:43-54` |
| `EhApplication` 启动时只在 `<S` 再设一次 `AppCompatDelegate`；`>=S` 两条路径不同 | `EhApplication.kt:143-147` |
| Compose 侧真正读的是 `isSystemInDarkTheme()`（`setMD3Content`），不是 `Settings.theme` | `ui/Theme.kt:32-33` |
| 界面文案仍写「总是关闭 / 总是开启」 | `zh-rCN/strings.xml:690-693` |
| 阅读器状态栏、画布随系统判定直接读 `isSystemInDarkTheme()` | `ReaderScreen.kt:757-761`、`:1381-1391`、`:265`、`:811` |
| `Color.scrim()` 同样按 `isSystemInDarkTheme()` 取 0.5/0.9 | `ui/theme/Theme.kt:117` |
| E 站分类文字色同样按 `isSystemInDarkTheme()` 选黑/白 | `client/EhUtils.kt:161-165` |
| 主题切换依赖配置变更/重建和 100ms 延迟；Compose 主题与 `Settings.theme` 之间没有单一解析点，强制模式与系统模式交界处会出现一帧到数帧不同步。`AppTheme` 是 `Theme.AppCompat.DayNight.NoActionBar`，`MainActivity` 是 `AppCompatActivity`（`MainActivity.kt:362`），状态栏由 `enableEdgeToEdge()`（`:411`）自动处理，无应用级深浅控制 | 上述 |

### 1.2 默认配色只写了一半角色，其余落到 M3 基线紫

- `HwLightScheme`（`Theme.kt:46-59`）只设 `primary/onPrimary/primaryContainer/onPrimaryContainer/background/onBackground/surface/onSurface/surfaceVariant/onSurfaceVariant/outline/error` 12 个角色；`HwDarkScheme`（`:61-74`）只多设 `onPrimaryContainer`，其余全缺。
- 代码实际在用、但默认皮肤没配的角色（用 grep 逐个核对）：`secondaryContainer` 4 处（`DrawerContentStyle.kt:11`、`DownloadCard.kt:215`、`HtmangaDetailScreen.kt:238` 等）、`surfaceContainerHigh` 4 处（`SearchBarScreen.kt:387`、`QuickActionBar.kt:169`、`ReaderScreen.kt:1226`、`DrawerContentStyle.kt:28`）、`surfaceContainerHighest` 1 处、`tertiaryContainer` 5 处（`GalleryTag.kt:100`、`HitomiDetailScreen.kt:322`、`NhentaiDetailScreen.kt:525` 等）、`tertiary` 2 处、`outlineVariant` 2 处（`SearchPageScreen.kt:466` 等）、`errorContainer/onErrorContainer`（`NhentaiAccountScreen.kt:208,215`）。这些会取 Material3 基线（淡紫/紫灰），与粉白/纸白底不搭：搜索条、抽屉、标签胶囊、错误容器正是最显眼的地方。
- `Theme.kt:57` 把 `outline` 设为 `#E6DCDE`（即 DESIGN-SPEC 的 `Outline` 分割线色），而 `DESIGN-SPEC.md:52,106` 规定 `outline = OutlineStrong #C9BBC0`、`#E6DCDE` 应留给 `outlineVariant`；默认皮肤也需按规范归位。
- 纯黑只覆盖 `surface/onSurface/background/onBackground`（`Theme.kt:29-38`），`surfaceContainer* / surfaceVariant / outline` 仍是深色紫灰底，所以 AMOLED 下搜索条、抽屉、卡片条仍是灰紫色。
- `DESIGN-SPEC.md:28-52` 写的 `HwColors` / `HwType` / `HwSpace` 令牌对象在代码里不存在（全仓 grep 无声明），颜色都直接写在 `Theme.kt`。

### 1.3 硬编码颜色盘点（`Color(0x…)` / `Color.White|Black…`）

| 文件 | 数量 | 性质 | 处理 |
|---|---|---|---|
| `ui/theme/Theme.kt` | 28 | 主题本身 | 收进统一 token 文件（§4） |
| `ui/reader/ReaderScreen.kt` | 17 | 画布 `Color.White/Black` + 半透明黑底白字提示 + 浮层 | 画布枚举保留；控件 chrome 走主题（§5 Phase 1）；图上叠字白/黑半透明保留为阅读器专用语义色 |
| `ui/main/SiteAccent.kt` | 13 | 六源身份色 + `onColor` | **保留**；换肤不改站点身份色 |
| `ui/screen/category/CategoryPageScreen.kt` | 8 | 分类/站点色块 | 保留（分类识别色）；仅随表面底变化 |
| `ui/reader/PagerItem.kt` | 5 | 阅读错误页/加载 | 主题化错误页时一并换 |
| `ui/reader/ColorFilterSetting.kt` | 3 | 色滤镜预览色 | 保留（滤镜内容色） |
| `ui/reader/NavigationOverlay.kt` | 2 | 图上白字/黑底 | 保留 |
| `client/EhUtils.kt:167` | 1 | 收藏心形 `#FF3040` | 保留（语义红心） |
| 其它 | — | 无 | — |

- E 站分类色：`EhUtils.kt:151-160` 在 `harmonize_category_color` 开（**默认 true**）时把分类色向 **`primaryContainer` 混合**；换成纸风浅底淡蓝后，全部分类胶囊会被一律拉成蓝灰。文字色 `:161-165` 还按系统深浅判黑/白。纸风皮肤必须禁用混合（不改存值）。

### 1.4 阅读器：画布、主题、状态栏是三条线

- 「阅读器 → 背景颜色」`Settings.readerTheme`（`Settings.kt:321`，默认 `1`），映射 `ReaderScreen.kt:1381-1391`：`0`=白、`1`=黑（默认）、`2`=灰（`R.color.reader_background_dark`）、`3`=跟随系统（深色灰/浅色白）、其它=黑。
- 控件的 `EhTheme`：`ReaderScreen.kt:265`（错误/加载页 `color != White`）、`:811`（阅读器主体 `bgColor != White`）——白画布用浅色 chrome，黑/灰画布用深色 chrome；但 `:757-761` 状态栏图标按 `isSystemInDarkTheme()`，与 chrome 判定不同源。
- 效果：浅色 app 默认进阅读器是黑底，默认皮肤深色 chrome 正常；但强制浅色/深色模式下系统配置滞后 100ms 时，状态栏与 chrome 可一帧相反；纸风皮肤下 chrome 也应为纸风对应深浅。
- 纯黑画布 `Color.Black` 不属皮肤；皮肤不重染阅读图片底色。

### 1.5 WebView、系统栏、Splash

- WebView 页面 4 处：`WebViewSignInScreen.kt:42,47`、`NhentaiAccountScreen.kt:201-204`、`MyTagsScreen.kt:36`、`UConfigScreen.kt:59`；创建时只调 `setDefaultSettings()`（`util/WebViewExtensions.kt`：缩放/JS/DOM/UA），**没有**设背景色、没有深浅适配、没有 CSS 注入。深色里加载时可能白闪/白页（未真机实测）。
- `MainActivity.kt:411` `enableEdgeToEdge()`，主界面状态栏图标靠系统/配置自动；阅读器用 `SystemUiController` 单独覆盖（`ReaderScreen.kt:274-277,757-761`）。
- 启动页 `AppTheme.Splash`（`res/values/styles.xml:21-23`）只设图标与 `postSplashScreenTheme`，未设 `windowSplashScreenBackground`，深浅由 DayNight 父主题带入，不跟皮肤。

---

## 2. 统一规则：一个解析器，一处生效

### 2.1 新增 `HwThemeState`（单一真源，纯函数可单测）

```
data class HwThemeState(
  dark: Boolean,          // 最终深浅
  skin: HwSkin,           // DEFAULT / PAPER
  pureBlack: Boolean,     // 仅 dark 时生效
  useDynamic: Boolean,    // 仅 DEFAULT 皮肤且系统支持时生效
  harmonizeCategory: Boolean, // 仅 DEFAULT 皮肤时生效
)
```

解析顺序（固定，不允许页面各自判断）：

1. `isDark = when (Settings.theme) { 2 -> true; 1 -> false; else -> isSystemInDarkTheme() }`。`-1` 才看系统；`1`=浅色、`2`=深色，**立即**以 `Settings.theme` 为准，不等 100ms 配置生效。`isSystemInDarkTheme()` 只保留在这一个入口与跟随系统分支里；全仓产品 UI 不再直接调用（`Theme.kt:117`、`ReaderScreen.kt:757,1383`、`EhUtils.kt:161` 全部改读 `LocalHwThemeState`）。
2. `skin` 选择对应浅/深基础方案（§3）。`theme == ON/OFF` 时与系统开关无关。
3. `pureBlack && isDark` → 在对应深色方案上叠「纯黑表面覆盖」；`isDark == false` 时不生效。
4. `useDynamic = (skin == DEFAULT) && Settings.dynamicColor && 平台支持`：沿用现有动态取色分支（`Theme.kt:85-102`）；仍叠 `pureBlack` 覆盖。`skin == PAPER` 时忽略此值（存值保留）。
5. `harmonizeCategory = (skin == DEFAULT) && Settings.harmonizeCategoryColor`：纸风下分类色不向主色混合；文字色由 `dark` 决定。

- **不改存储 key/值**：`theme_2`（-1/1/2）、`black_dark_theme`、`dynamic_color`、`harmonize_category_color` 原样保留，老用户选择不丢。
- **新增一个 key**：`theme_skin = stringPref("theme_skin", "default")`，值 `"default"` / `"paper"`；未知值回落 `"default"`。只影响颜色。
- **平台层仍同步**：`SettingsCollector.updateWhenThemeChanges` 继续驱动 `AppCompatDelegate` / `UiModeManager`（原生对话框、Splash、系统配置需要），但 Compose 颜色不再依赖它——即使平台重建晚 100ms，画面已按 `Settings.theme` 正确。若可安全去掉 100ms 延迟则去掉；保留也不可见错色。Activity 重建时滚动位置靠 `rememberSaveable` 保持。
- **系统栏**：composable 根部 `SideEffect` 用 `WindowCompat.getInsetsController(window, view)` 设 `isAppearanceLightStatusBars = !state.dark`（导航栏同）；阅读器打开时由阅读器按画布判定覆盖，退出恢复（保留 `SystemUiController` 逻辑但改吃 `state.dark`/画布值）。依赖 API 26+ 现有最低版本即可。
- **Provider**：`LocalHwThemeState` + `MaterialTheme(colorScheme = schemeFor(state))` 放 `EhTheme`；`ReaderScreen` 的两处 `EhTheme(useDarkTheme = …)` 改为 `EhTheme(state = base.copy(dark = canvas != Color.White))`（跟随画布深浅，皮肤仍用全局 skin，动态取色按 2.1 规则）。画布颜色仍由 `readerTheme` 决定，皮肤不改 `readerTheme`。
- `ProvidePreferenceTheme`（`ui/Theme.kt:34-37`）的 `iconColor`：默认皮肤继续 `primary`；纸风皮肤改为 `colorScheme.onSurface`（黑色线性图标行，§3.5）。

### 2.2 「设置 → 外观」页控件（精简后的最终形态）

顺序固定，分组标题 `labelLarge onSurfaceVariant`：

| 组 | 控件 | 说明 |
|---|---|---|
| 主题模式 | 下拉（沿用 `SimpleMenuPreferenceInt`） | 选项：**跟随系统 / 浅色 / 深色**（值不变：-1/1/2）。替换文案「总是关闭/总是开启」；标题仍「主题模式」（原「深色主题」）。 |
| 皮肤 | 两张预览选择卡（一行两列，等宽，≥96dp 高；色块：底色块、卡片白块、主色块、文字线）：「默认」（左下小字「品牌粉」）与「极简纸风」（小字「米白 · 蓝」）；选中主色描边 + 右上对勾；点击立即切换，无确认、不重启 | 新增；选择写 `theme_skin`。切换时不动其它开关值。预览只用纯色块，不放文字截图/图片资源。 |
| 深色 | 开关「深色用纯黑背景」+ 摘要「仅在深色模式下生效」 | 仅 `state.dark == true` 可点；浅色时置灰不隐藏（布局不跳）。存 `black_dark_theme`。纸风深色也生效（§3.4）。 |
| 配色（仅默认皮肤） | 开关「跟随壁纸取色」（摘要「用壁纸取色代替品牌粉，默认关闭」）+ 开关「类别颜色适配动态配色」 | 纸风皮肤下这两个开关**不显示**（不是灰掉占位）；值保留，切回默认恢复生效。 |

- 控件文案走 i18n；新增 key（暂名）：`skin`、`skin_default`、`skin_default_sub`（品牌粉）、`skin_paper`、`skin_paper_sub`（米白 · 蓝）、`theme_mode`、`dark_theme_light`（浅色）、`dark_theme_dark`（深色）、`black_dark_theme_summary`、`settings_skin_note`（可不加）。zh-rCN/zh-rTW/zh-rHK/base 同步；其它语种缺译回退 base。
- 旧 `dark_theme_follow_system` 保留复用；`dark_theme_off/on` 改值文案或新增 key，均不改变存储值。
- 「换肤」不得成为新一级设置项；就在「外观」页内（设置重组后仍在 浏览与阅读 → 外观）。

---

## 3. 极简纸风（PAPER）完整 tokens

设计取向（按用户描述提炼，不复刻 Clash 布局）：暖米白纸底；页面主色为克制的墨蓝 `#2B5FD9`（深色 `#8DB4FF`），只用于页面顶栏标题、选中指示、链接、主按钮、FAB；内容卡片近白、圆角沿用现有形状；列表行黑色线性图标，无粉色渐变/大面积品牌粉；输入框与胶囊是暖灰凹槽；错误/成功只做语义色。

### 3.1 浅色 `PaperLight`（对 `#F5F2EA` 纸底）

| 角色 | 色值 | 用途 / 对比度 |
|---|---|---|
| background / surfaceContainerLowest | `#F5F2EA` / `#FFFFFF` | 窗口纸底 / 浮层最底 |
| surface | `#FFFFFF` | 卡片、Sheet、列表浮层 |
| surfaceContainerLow | `#FAF8F2` | 次级卡、分组块 |
| surfaceContainer | `#F0EDE4` | 分组容器、输入槽 |
| surfaceContainerHigh | `#EBE7DC` | 搜索条、快捷面板、抽屉滚动态（替代现漏配角色） |
| surfaceContainerHighest | `#E4DFD2` | 浮起胶囊、深一档槽 |
| surfaceVariant | `#EFEBE2` | M3 兼容旧引用（`surfaceVariant` 23 处） |
| onSurface / onBackground | `#1B1D21` | 正文；对纸底 15.09:1，对白卡 16.88:1 |
| onSurfaceVariant | `#565D6A` | 副文/占位；对纸底 5.92:1、对白 6.63:1、对 `#EBE7DC` 5.36:1 |
| primary | `#2B5FD9` | 页面顶栏标题、链接、选中指示、主按钮；对纸底 5.02:1、对白 5.61:1 |
| onPrimary | `#FFFFFF` | 蓝底字/图标；5.61:1 |
| primaryContainer / onPrimaryContainer | `#DCE7FB` / `#122B55` | 选中胶囊、tonal 按钮；对比 11.23:1 |
| secondary / onSecondary | `#53627C` / `#FFFFFF` | 次要动作 |
| secondaryContainer / onSecondaryContainer | `#E4E8F0` / `#1A2433` | 标签中性底（纸风标签不再带粉） |
| tertiary / onTertiary | `#6B5B3E` / `#FFFFFF` | 少量提示、空态大图 |
| tertiaryContainer / onTertiaryContainer | `#EDE3CD` / `#2C2414` | 提示块 |
| outline / outlineVariant | `#B8B2A6` / `#E2DDD2` | 控件描边 / 分割线（1dp 内缩线） |
| error / onError | `#B3261E` / `#FFFFFF` | 错误字（对纸底 5.84:1）；实心错误按钮（6.54:1） |
| errorContainer / onErrorContainer | `#F9DEDC` / `#410E0B` | 错误条/横幅 |
| inverseSurface / inverseOnSurface / inversePrimary | `#2E3035` / `#F2F0EB` / `#A9C4FF` | Snackbar/反色 |
| success / successContainer / onSuccessContainer | `#2E7D4F` / `#D7EFE0` / `#0D3B22` | 成功状态（对纸底 4.51:1；只做字/图标） |
| warning / warningContainer / onWarningContainer | `#7A5200` / `#F6E2B8` / `#2E2100` | 警告（对纸底 6.19:1） |
| scrim | `#000000`（alpha 0.32） | 对话框/弹出遮罩；比现有品牌浅色更轻 |

### 3.2 深色 `PaperDark`（墨蓝碳灰，不是纯黑）

| 角色 | 色值 | 用途 / 对比度 |
|---|---|---|
| background | `#131519` | 窗口底 |
| surface / surfaceContainerLowest | `#1C1F25` / `#0D0F13` | 卡片、Sheet |
| surfaceContainerLow / surfaceContainer | `#181B20` / `#22262D` | 次级底 / 分组槽 |
| surfaceContainerHigh / surfaceContainerHighest | `#272B33` / `#2F343D` | 搜索条 / 浮起槽 |
| surfaceVariant | `#2A2E36` | 兼容旧引用 |
| onSurface / onBackground | `#E9EBEF` | 正文；对 `#131519` 15.31:1、对 `#1C1F25` 13.83:1 |
| onSurfaceVariant | `#A9B0BC` | 副文；对 `#131519` 8.38:1、对 `#1C1F25` 7.56:1、对 `#272B33` 6.50:1 |
| primary | `#8DB4FF` | 顶栏标题、链接、选中、主按钮；对 `#131519` 8.79:1、对 `#1C1F25` 7.94:1 |
| onPrimary | `#0A1D3D` | 蓝底字；8.05:1 |
| primaryContainer / onPrimaryContainer | `#1D3A6B` / `#D6E3FF` | 选中/tonal；8.71:1 |
| secondary / onSecondary | `#B9C4D9` / `#253044` | 次要动作 |
| secondaryContainer / onSecondaryContainer | `#2E3A4F` / `#DCE3F0` | 标签中性底 |
| tertiary / onTertiary | `#D9C48C` / `#3B2F0A` | 提示 |
| tertiaryContainer / onTertiaryContainer | `#4D4020` / `#F5E3B8` | 提示块 |
| outline / outlineVariant | `#596170` / `#2B3038` | 描边 / 分割线 |
| error / onError | `#FFB4AB` / `#690005` | 错误字（对 `#1C1F25` 9.72:1） |
| errorContainer / onErrorContainer | `#93000A` / `#FFDAD6` | 错误容器 |
| inverseSurface / inverseOnSurface / inversePrimary | `#E3E5E8` / `#2A2E33` / `#2B5FD9` | 反色 |
| success / successContainer / onSuccessContainer | `#7FD6A3` / `#14502F` / `#C5F3D8` | 成功（9.47:1） |
| warning / warningContainer / onWarningContainer | `#E9C46A` / `#55430F` / `#FCE4A6` | 警告 |
| scrim | `#000000`（alpha 0.55） | 遮罩 |

### 3.3 纯黑覆盖（开关打开且 `dark == true`）

只替换表面/底/描边组，主色与语义色不变；卡片仍可辨（不把 card 也变纯黑）。

- **默认皮肤 + 纯黑**：在 `HwDarkScheme` 上 `background #000000`、`surface #000000`、`surfaceContainerLowest #000000`、`surfaceContainerLow #0B0A0C`、`surfaceContainer #121014`、`surfaceContainerHigh #1A171C`、`surfaceContainerHighest #221E24`、`onBackground/onSurface #FFFFFF`；保留品牌粉主色与其余角色；`surfaceVariant #1F1C21`。（在现有 `Theme.kt:29-38` 只改 4 个字段的基础上补齐，消除 AMOLED 下紫灰搜索条。）
- **纸风 + 纯黑**：`background #000000`、`surface #0E1115`、`surfaceContainerLowest #000000`、`surfaceContainerLow #080A0D`、`surfaceContainer #12161B`、`surfaceContainerHigh #181C22`、`surfaceContainerHighest #20252D`、`surfaceVariant #1A1E25`、`outlineVariant #252A32`、`outline #4B5360`、`onBackground/onSurface #F0F1F4`；主色仍 `#8DB4FF`、语义色同 `PaperDark`。

### 3.4 组合矩阵

| `theme` 模式 | 皮肤 | 纯黑 | 动态取色 | 实际结果 |
|---|---|---|---|---|
| 跟随系统/浅色 | 默认 | 任意 | 关 | `DefaultLight`（品牌浅；补齐缺失角色，观感不变） |
| 跟随系统/深色、深色 | 默认 | 关 | 关 | `DefaultDark`（品牌深；补齐角色） |
| 任一深色 | 默认 | 开 | 关 | `DefaultDark + 纯黑覆盖`（§3.3） |
| 任一模式 | 默认 | 任意 | 开且平台支持 | 现有动态取色方案（+纯黑覆盖）；与今天一致 |
| 跟随系统/浅色 | 极简纸风 | 忽略 | 忽略（存值保留） | `PaperLight` |
| 跟随系统/深色、深色 | 极简纸风 | 关 | 忽略 | `PaperDark` |
| 任一深色 | 极简纸风 | 开 | 忽略 | `PaperDark + 纯黑覆盖` |
| 跟随系统 | 极简纸风 | 任意 | 忽略 | 跟随系统切换 `PaperLight/PaperDark` |

- 纸风 + 动态取色：主色始终蓝，不取壁纸色；`harmonize` 忽略，E 站分类胶囊用原分类色（`EhUtils.getCategoryColor` 不合并 `primaryContainer`），文字色按皮肤深浅取 `onSurface`/`surface`。
- 跟随系统且系统切换深浅：`PaperLight ⇄ PaperDark`、默认 ⇄ 默认深，立即生效不重建主题解析。

### 3.5 组件映射（色值由上面角色决定，不逐页写死）

| 部位 | 纸风规则 |
|---|---|
| 页面顶栏（36 处 `TopAppBar`，如 `SettingsScreen.kt:48-51`） | 容器 `background`（纸底/深底）；**页面标题文字 `primary`（蓝）**，加粗沿用现有 typography；返回/动作图标 `onSurface`（黑线/浅灰线）。实现：抽 `HwTopAppBar` 包装或统一传 `TopAppBarDefaults.topAppBarColors(containerColor=bg, titleContentColor=primary, navigationIconContentColor=onSurface, actionIconContentColor=onSurface)`；默认皮肤保持现状（标题 onSurface、容器默认）。 |
| 二级栏目/选中指示（`SourceSubTabs`、搜索页目标胶囊） | 选中下划线/选中文字 `primary`；未选 `onSurfaceVariant`；选中底 `primaryContainer`；六源标签的站点色点/淡底仍用 `SiteAccent`（身份色不换）。 |
| 搜索条/输入槽（`SearchBarScreen.kt:387`） | 底 `surfaceContainerHigh`；图标/文字 `onSurface`；提示 `onSurfaceVariant`；光标 `primary`。 |
| 卡片（E 站详细卡、网格、搜索卡、历史/收藏/下载行） | 底 `surface`；标题/正文 `onSurface`；副文 `onSurfaceVariant`；分割线 `outlineVariant`。圆角沿用当前组件（不改形状/高度）；不加投影，靠纸底/深底差与 1dp 边线分层（不额外加边线也可，保持现有卡片轮廓）。 |
| 标签/胶囊（不可点标签用文字） | 中性底 `secondaryContainer`/`onSecondaryContainer`；可点语义不变（`UX-REVIEW-1218` #19）。 |
| 设置/列表行（`PreferenceWidgets`） | 页面底 `background`；行文字 `onSurface`，摘要 `onSurfaceVariant`；左侧线性图标：默认皮肤 `primary`，纸风 `onSurface`（黑）；开关/下拉选中 `primary`；`SettingsGroupHeader` 用 `primary` 小标或 `onSurfaceVariant`（推荐后者，保持安静）。 |
| 按钮 | 主按钮 `primary`/`onPrimary`；tonal `primaryContainer`/`onPrimaryContainer`；描边 `outline` + `primary` 字；文字按钮 `primary`；禁用沿用 M3（onSurface 38%）。 |
| 右下主 FAB 及子 FAB（`FabLayout`） | 主 FAB `primary`/`onPrimary`（纸风为蓝；默认仍粉）；子 FAB 同现状用 `primaryContainer`/`onPrimaryContainer`。**⚑ D1** |
| Dialog / Sheet / 弹出菜单 | `surface` 底（纸白/深灰），标题 `onSurface`，选中 `primary`；遮罩用 `scrim` 色。 |
| 错误/成功/警告 | `error/onError/errorContainer` 等上表；成功/警告在新增 `LocalHwExtraColors` 或扩展 `HwSemanticColors` 取；不把红心、星级（`RatingWidget.kt:26` `#F9A825`）换色。 |
| 阅读器 | **画布**仍按「背景颜色」设置（白/黑/灰/跟随），皮肤不重染；**chrome**（顶栏/底栏/设置面板/快捷条/弹层）按 `canvas != White` 取纸风深/浅；图上白字黑底半透明遮罩保留。 |

- **不改**：字体（M3 typography 原样）、间距、圆角数值、列表高度、图标尺寸、组件层级、六源站点色 `SiteAccent.kt`、分类识别色（`CategoryPageScreen`）、评分星色、红心色、阅读图片色。纸风的「蓝标题」仅限页面级顶栏；卡片/段落/作品标题保持黑色，避免全屏蓝字。
- **默认皮肤补齐缺失角色**（解决 1.2，观感仍粉白；供 `HwLightScheme/HwDarkScheme` 直接补字段）：
  - 浅：`secondary #7A5E68`、`onSecondary #FFFFFF`、`secondaryContainer #F2E9EB`、`onSecondaryContainer #241A1E`、`tertiary #6C5B6E`、`onTertiary #FFFFFF`、`tertiaryContainer #EFE2EC`、`onTertiaryContainer #2A1B2A`、`surfaceContainerLowest #FFFFFF`、`surfaceContainerLow #FAF5F5`、`surfaceContainer #F7F0F1`、`surfaceContainerHigh #F2E9EB`、`surfaceContainerHighest #ECE2E5`、`outline #C9BBC0`、`outlineVariant #E6DCDE`、`errorContainer #F9DEDC`、`onError #FFFFFF`、`onErrorContainer #410E0B`、`inverseSurface #322A2E`、`inverseOnSurface #F8EFF1`、`inversePrimary #F986B1`、`scrim #000000`。
  - 深：`surfaceContainerLowest #0E0D10`、`surfaceContainerLow #161418`、`surfaceContainer #1F1C21`、`surfaceContainerHigh #2A262C`、`surfaceContainerHighest #322D34`、`secondary #C9B7BE`、`onSecondary #2D2025`、`secondaryContainer #3A2D33`、`onSecondaryContainer #F5E3EA`、`tertiary #D4B6D6`、`onTertiary #3A2340`、`tertiaryContainer #4A3350`、`onTertiaryContainer #F3DBF7`、`outline #4A444C`、`outlineVariant #343038`、`errorContainer #5C1A15`、`onError #3F0605`、`onErrorContainer #FFDAD6`、`inverseSurface #F5F1F3`、`inverseOnSurface #302A2D`、`inversePrimary #B23B68`、`scrim #000000`。

---

## 4. 实施路径（最小可落，按依赖）

**Phase 0 — 唯一解析 + 补齐默认皮肤（码 · 小-中；先做，独立可验收）**
1. 新建 `ui/theme/HwColors.kt`（或并入 `Theme.kt`）：上表 `DefaultLight/DefaultDark`（原 12 项 + 补齐角色）、`PaperLight/PaperDark`、`PURE_BLACK` 覆盖表、`HwSkin` 枚举；`Settings.kt` 加 `themeSkin = stringPref("theme_skin", "default")`。
2. 新增纯函数 `resolveHwTheme(mode, systemDark, skin, pureBlack, dynamicColor, harmonize)` → `HwThemeState`；`EhTheme` 接收 `HwThemeState`/context 读 `LocalHwThemeState`，按 §3.4 选 scheme。`ui/Theme.kt` 根去掉直接 `isSystemInDarkTheme()` 的传参，改为读取解析结果；`preferenceTheme(iconColor = …)` 按皮肤（§2.1）。
3. `Theme.kt:117` `Color.scrim()`、`ReaderScreen.kt:757,1383`、`EhUtils.kt:161-165` 改读解析结果；`ReaderScreen.kt:265,811` 的两个 `EhTheme(useDarkTheme = …)` 改传 `base.copy(dark = color/bgColor != Color.White)`。`MainActivity`/根部加 `SideEffect` 同步状态栏/导航栏图标（跟随 `state.dark`）。
4. `AppearanceScreen.kt:51-69` 按 §2.2 重排文案与控件（`SimpleMenuPreferenceInt` 值不动）；皮肤预览卡、条件显示、开关禁用态；新增 i18n 四份（base/zh-rCN/zh-rTW/zh-rHK）。
5. 单测：`resolveHwTheme` 覆盖 8+ 组合（跟随系统深浅、强制浅/深、纸风×纯黑、纸风忽略 dynamic、纯黑只在深色生效）；`settings_skin` 非法值回落；旧 `theme_2` 值兼容。

**Phase 1 — 换肤着色贯通（码 · 中）**
6. 顶栏：新增 `HwTopAppBar`（或统一 colors 参数），36 处 `TopAppBar` 迁到包装（纸风标题蓝、容器纸底；默认皮肤不变）。顺带覆盖 `SettingsScreen`、`SearchPageScreen`、六源列表/详情、下载/历史/收藏/设置/关于/更新。
7. 检查所有 `MaterialTheme.colorScheme` 引用：补齐的角色直接生效，无需改调用点；把漏配的硬编码主题色（`ReaderScreen` 控件部分、`PagerItem` 错误页、`NavigationOverlay` 视需要）换到 `colorScheme`/皮肤 token；站点色、星色、红心、滤镜色不动。
8. WebView 容器：4 个 WebView 页在 Android View 外层铺 `colorScheme.surface` 背景，`WebView.setBackgroundColor(surface.toArgb())`；不注入 CSS、不强制反色登录页；真机核对深浅/纸风下不白闪、登录流程不变（未验前标风险）。

**Phase 2 — 收尾/@验证（码 + 质检）**
9. 逐页截图矩阵（§5）；系统栏图标/边缘到边检查；切皮肤不改阅读画布/滚动位置/其它设置；无障碍（选中不只靠颜色：预览卡有勾 + `selected` 语义，`Role.RadioButton`/contentDescription 读「皮肤：极简纸风，已选中」）。
10. 文档：更新 `docs/design/DESIGN-SPEC.md` 的色板章节指向 `HwColors` 与两种皮肤（待获批后另提，不在本任务）。

**明确不做**：不改 `readerTheme` 默认值与纯黑画布逻辑；不换字形/圆角/间距/布局；不重排设置页（那是 `UX-REVIEW-1218` A 包）；不复制 Clash 的顶栏/卡片结构；不把 WebView 远程页面强行换肤；不改站点色/分类识别色/评分星/红心语义色；不为换肤加动效/渐变/阴影；不改切换模式的平台同步机制（只让 Compose 不再依赖它）；不动启动页品牌图与 `AppTheme.Splash`（已知不随皮肤，暂记）。

---

## 5. 验收判据

**切换与持久化（每项都要真机截图/操作）**
1. `设置 → 外观`：模式文案为「跟随系统 / 浅色 / 深色」；皮肤两张预览卡；选「极简纸风」立即换色（无确认、无重启、无闪白），外观页仍停原位；杀进程重开仍是极简纸风；切回默认立即恢复粉色。
2. 模式：强制「深色」→ 全 app 立即深色、状态栏图标变浅；强制「浅色」→ 浅色、图标变深；「跟随系统」随系统切换黑白。三项切换后无需重启，无半步深浅页；平台对话框/Splash 无错色白闪（若受系统限制记录）。
3. 组合矩阵逐格核对：默认浅/默认深/默认深+纯黑/纸风浅/纸风深/纸风深+纯黑/纸风+动态色开关开；纯黑仅深色可点，浅色时置灰且不生效；纸风下动态取色/分类适配开关不显示，切回默认仍保留原值并生效。
4. 老用户数据：已有 `theme_2/black_dark_theme/dynamic_color/harmonize_category_color` 值升级后全部保留；新 key 缺省 = 默认皮肤。
5. 阅读器：白/黑/灰/跟随画布色不被换肤改变；白画布 chrome 用纸风浅、黑/灰画布 chrome 用纸风深；状态栏图标与 chrome 一致；退出恢复主界面状态栏。默认皮肤行为与现在相同。
6. WebView 四页（E 站网页登录、nhentai 账号、我的标签、uConfig）在纸风深色下打开无整屏白闪/不透明白条；登录可用。未真机前标未验。

**逐页截图矩阵（极简纸风浅 / 极简纸风深 各一套；默认皮肤两态做回归）**
- 首页：E 站详细列表（白卡圆角/黑字/黑线性图标）、五源封面网格（纸底、卡片对角标/页数/进度可读）、右下菜单展开态（蓝 FAB×蓝 tonal 子按钮）、顶部搜索条 + 源标签 + 二级栏目。
- 搜索页（空输入/选源筛选展开/最近搜索）；全源结果（多源 + 空态 + 错误条）；历史/收藏（行文字、选中、空态）。
- 详情：E-Hentai、nhentai、hitomi、绅士漫画、哔咔、禁漫各 1 首屏（按钮行、标签、编号、章节/评论标题层级）；多话本章节。
- 阅读器：白画布 + 纸风浅 chrome 打开工具栏；黑画布 + 纸风深 chrome 打开设置面板/快捷条；错误页（#21 相关）。
- 下载：列表/网格、状态筛选条、多选底栏、删除确认、空态。
- 设置：首页 5 组或当前布局、外观页（默认皮肤与纸风各 1 张看控件差异）、存储/下载设置、关于/检查更新。
- 对话框/弹层/Snackbar/错误横幅各 1 张（surface 底、蓝选中、红错误）。

**色值与对比度（截图取色或代码审）**
- 纸风浅：`onSurface #1B1D21` on `#F5F2EA`=15.09、on `#FFFFFF`=16.88；`onSurfaceVariant #565D6A` on `#F5F2EA`=5.92、on `#FFFFFF`=6.63、on `#EBE7DC`=5.36；`primary #2B5FD9` on `#F5F2EA`=5.02、on `#FFFFFF`=5.61；白 on primary=5.61；`onPrimaryContainer #122B55` on `#DCE7FB`=11.23；错误字 `#B3261E` on `#F5F2EA`=5.84、白 on `#B3261E`=6.54；成功 `#2E7D4F` on `#F5F2EA`=4.51；警告 `#7A5200` on `#F5F2EA`=6.19。正文/控件文字 ≥4.5:1；禁用/纯装饰不计。纸风浅保持现有**暖纸底 `#F5F2EA`、白卡 `#FFFFFF`、蓝主色 `#2B5FD9`、近黑文字 `#1B1D21`、黑色线性列表图标**，页面内不出现品牌粉（`SiteAccent.NHENTAI #E0678A` 与评分黄、红心除外）。
- 纸风深：`#E9EBEF` on `#131519`=15.31、on `#1C1F25`=13.83；`#A9B0BC` on `#131519`=8.38、on `#1C1F25`=7.56、on `#272B33`=6.50；`#8DB4FF` on `#131519`=8.79、on `#1C1F25`=7.94；`#0A1D3D` on `#8DB4FF`=8.05；`#D6E3FF` on `#1D3A6B`=8.71；`#FFB4AB` on `#1C1F25`=9.72；`#7FD6A3` on `#1C1F25`=9.47。正文 ≥4.5:1；不用纯黑作正文背景（纯黑只覆盖底/面，纸风深默认 `#131519`）。
- 默认皮肤：现有对比（品牌粉 `#F986B1` 上只能用 `onPrimary #23101A`=7.82，不能用白；浅色主色 `#B23B68` 白字 5.65）不变；此前落到 M3 基线紫的 `surfaceContainerHigh/secondaryContainer/tertiaryContainer/errorContainer` 必须显示为上表粉调补齐色，搜索页截图取色不再是 `#ECE6F0` 一类基线值。
- 选中态不只靠颜色：胶囊选中 = 底 + 勾/粗体（沿用既有 `FilterChip` 图标），皮肤预览卡选中 = 描边 + 勾 + `selected` 语义；开关 `<Switch>` 有 on/off 位置。
- 无障碍：TalkBack 读出皮肤名与选中状态、模式当前值；图标按钮名称不受换肤影响；字号 2.0/横屏下不因换肤产生重叠（布局不变应保持通过）。

**未验证/风险（写进回报）**：所有截图需真机；WebView 深色行为、状态栏在强制模式切换时、Splash 与原生对话框的跟随时机、36 处 `TopAppBar` 迁移漏项、纸风皮肤标签/分类胶囊与动态色的组合。

---

## 6. 分工与量

| 工作 | 归属 | 块度 |
|---|---|---|
| `HwColors` + `resolveHwTheme` + `EhTheme` 接 `LocalHwThemeState` + 补默认角色/纯黑 + scrim/reader/EhUtils 改读解析结果 + 状态栏 SideEffect | 码 | 中 |
| `Settings.themeSkin` + `AppearanceScreen` 外观页控件/预览卡/条件显隐 + i18n 四份 | 码 | 中 |
| 36 处顶栏迁移（`HwTopAppBar` 或统一 colors） | 码 | 中 |
| 纸风下标签/分类（禁 harmonize）、红星/站点色保留核对 | 码 | 小 |
| WebView 背景防白闪 | 码 | 小（需真机验证） |
| 单测 `resolveHwTheme` / 旧值兼容 | 码 | 小 |
| 截图矩阵与色值取样、深浅强制/系统切换、重启保持 | 质检 | 中 |
| 默认皮肤角色补齐与纯黑覆盖对照、文档口径 | 皮（设计验收） | — |

建议顺序：Phase 0（解析+默认补全+外观控件）先单独提交验收 → Phase 1 顶栏/组件/WebView → Phase 2 截图矩阵。Phase 0 完成即可先修掉「深浅逻辑混乱」，不必等纸风全部铺完。

---

## 7. 需要所有者拍板

| 编号 | 事项 | 推荐 |
|---|---|---|
| D1 | 极简纸风下右下主 FAB 和主按钮用**皮肤蓝**还是**保留品牌粉**？ | **跟皮肤走蓝色**（纸底 + 蓝顶标 + 蓝主按钮一致；菜单位置/尺寸/交互不变）；默认皮肤仍是粉。若坚持全皮肤保留粉 FAB，另给纸风单独 FAB token，视觉会混粉蓝，不推荐。 |
| D2 | 极简纸风下「跟随壁纸取色」「类别颜色适配动态配色」怎么处理？ | **隐藏并忽略**（存值保留，切回默认恢复生效）：纸风必须固定蓝主色；分类胶囊保留原分类色不混蓝。若想纸风也用壁纸取色，需要另做纸风动态色板，本轮不做。 |
| D3 | 「蓝色标题」范围？ | **仅页面级顶栏标题（36 处 `TopAppBar`）+ 选中态/链接/主按钮**，卡片/段落/作品标题保持近黑；不把全页文字染蓝。 |

其余无需拍板：模式取值沿用 `-1/1/2`；皮肤 key 新加 `theme_skin`；现有设置值全部保留；不渲染 Clash 的结构。
