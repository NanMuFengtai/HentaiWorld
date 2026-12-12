# 搜索页筛选有没有真的进请求（2026-12-13）

码匠问的是这一句：UI 传下去的筛选，请求里到底带没带。

结论：**带了，逐项在 URL 里对上了。** 单源 only 模式也只请求了那一家。

## 一、这次的改动（只动了搜索这一支）

| 文件 | 改了什么 |
|---|---|
| `app/src/main/kotlin/com/hippo/ehviewer/ui/screen/research/SourceSearchApi.kt` | 把 E 站取数的 URL 拼装抽成 `ehSearchUrlBuilder(text, filter)` / `ehSearchUrl(...)`；`EhSearchHandler` 每发一次请求打一行 `SourceSearch: EH url=…` |
| `app/src/test/kotlin/com/hippo/ehviewer/ui/screen/research/SearchFilterUrlTest.kt` | 新增：筛选字段映射（分类位掩码 / 语言下标 / 星级 / 页数 / 已删除）、单源 only 只调一家、filter 原样到 handler |
| `tools/ui-probe.py` | 新增：按文本找控件并点（uiautomator dump + input tap），真机验收用，不写死坐标 |

抽 `ehSearchUrlBuilder` 的原因：`ListUrlBuilder.build()` 会读 Android 全局设置（域名/登录态），纯 JVM 单测跑不起来；而「UI 的值有没有落到字段上」正是最容易漂的一段。字段 → 参数的拼装还是既有 `ListUrlBuilder` 的活儿，每个列表页都在用。

## 二、真机证据（emulator-5560，装的是本分支 debug 包）

操作：搜索页 → 目标选 **E-Hentai** → 语言 **中文** → 高级选项 **Doujinshi** → 最少星级 **4** → 页数 **从 100 到 500** → **浏览已删除** → 输入 `love` → 点顶栏放大镜。

logcat（`docs/evidence/filter-url/5560-logcat.txt`）：

```
I/SourceSearch: fetch EH page=0 sort=- lang=chinese cats=1
I/SourceSearch: EH url=https://e-hentai.org?f_cats=1021&f_search=language%3Achinese+love
                                    &advsearch=1&f_sto=on&f_srdd=4&f_spf=100&f_spt=500
```

逐项对：

| UI 选的 | 请求里的 | 说明 |
|---|---|---|
| Doujinshi | `f_cats=1021` | `invCategory(0x2)=0x3FD`，E 站点参数是「排除未选分类」，1021 就是排除除 Doujinshi 外全部 |
| 中文 | `f_search=language%3Achinese+love` | E 站语言不是独立参数，是关键词前缀 `language:chinese` |
| 最少星级 4 | `f_srdd=4` | 同时带 `advsearch=1`（E 站高级搜索开关） |
| 页数 100~500 | `f_spf=100&f_spt=500` | |
| 浏览已删除 | `f_sto=on` | |

截图：`docs/evidence/filter-url/5560-filter-selected.png`（四个 chip 带勾 + 页数 100/500）、`5560-eh-filter-submit.png`（提交后的结果页）。

**单源 only 模式没有把五家都拉一遍**：同一段 logcat 里只有一条 `fetch EH`，没有 `NHENTAI page` / `HITOMI page` / `jm page`。

URL 打了两行是因为第一次请求被 E 站 IP 封禁拒了（这台出口 12-12 17:00 起被封 23h），走到了 `fetchPage` 里「失败退避一次」那条路径；参数完全一致，不是重复提交。

## 三、单测

`SearchFilterUrlTest`（4 条）+ 既有 `SourceSearchApiTest`：

- 筛选字段映射：`category=DOUJINSHI`、`language=language:chinese 的下标`、`minRating=4`、`pageFrom=100`、`pageTo=500`、`advanceSearch & STO != 0`；
- 不选任何筛选：全部保持默认（-1），不误开 advsearch；
- 不认识的分类 key 不把掩码算坏；
- 单源 `search(filter)` 只回调目标那一个 handler；
- filter 原样传到 handler，不串别的源的字段。

## 四、已知限制

- 真机只验了 E 站这一条链；nhentai / 禁漫 / 哔咔的 sort 早前用接口探针验过（`docs/SEARCH-FILTERS.md`），本轮没重跑。
- E 站请求本身仍失败（出口 IP 封禁），所以只证明「参数发对了」，没证明「参数改变了结果」——那条要等 IP 解封。
- `EH url=` 这行会打完整 URL（含搜索词）。日志只在 debug 包可读，但如果你不想让关键词进 logcat，我可以改成只打参数名不打值。
