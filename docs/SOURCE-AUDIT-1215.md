# 内容源主动排查（2026-12-15）

基线 `main @ 75d94be`（1.0.172）。范围：E站 / 里站 / 哔咔 / hitomi / 绅士漫画 / 禁漫 + 换源重搜 + 搜索页筛选。
挑了两个**不需要账号就能复现、且确认是代码 bug** 的修了，都在搜索页的语言筛选上。

## 一、nhentai：搜索页选了语言，请求里根本没带

**现象**：搜索页目标选 nhentai → 语言选「中文」→ 搜 `love`，结果和没选语言一样。
**根因**：`SearchFilterOptions.languagesOf(SiteKey.NHENTAI)` 返回 14 个语言选项，UI 也画出来了；
但 `SourceSearchApi.kt` 的 `NhentaiSearchHandler` 只用了 `filter.sort`，`filter.language` 从头到尾没读，
`NhentaiApi.search(mapping.text, …)` 直接发裸词。

**nhentai 的接口事实**（2026-12-15 在本机实测）：
- 语言不是独立参数，是 `query` 里的 `language:<tag>` 前缀；
- `query=love` → total 21434；`language:chinese love` → 4386；`language:japanese love` → 10686；`language:korean love` → 0。
所以前缀确实生效，只是我们没拼。

**修法**：新增 `nhentaiSearchQuery(text, language)`（`SourceSearchApi.kt`）：
- 语言值只在 `SearchFilterOptions.LANGUAGE_TAGS`（UI 那 14 个）里才拼，别把任意串塞进查询；
- 用户自己已经写了 `language:` 就不叠第二层；
- 空/未选保持原样。
handler 改用它，并打一行 `SourceSearch: NHENTAI query=… sort=…`，以后能直接看发出去的查询。

## 二、E 站：选「日文」会被静默丢掉

**现象**：搜索页目标 E-Hentai → 语言选「日文」→ 搜 `love`，URL 里没有语言条件，等于没筛。
**根因**：`SearchFilterOptions.ehLanguageIndex("japanese")` 走
`GalleryInfo.S_LANG_TAGS.indexOf("language:japanese")`，而 `S_LANG_TAGS`（`core/.../GalleryInfo.kt:119`）
只有 14 项、**没有 japanese**（那张表是给画廊语言识别用的），查回 -1；`ListUrlBuilder` 拿到 -1 就当「没选语言」。
**修法**：`ehSearchUrlBuilder` 在「下标查不到但值在 UI 的合法语言表里」时，把 `language:<tag>` 自己拼进关键词
（E 站搜索本身认 `language:japanese`），中文/英文这些表里有的继续走原来的下标路径。没动 core（iOS 共享面）。

## 三、改了哪些文件

| 文件 | 改动 |
|---|---|
| `app/src/main/kotlin/com/hippo/ehviewer/ui/screen/research/SearchFilter.kt` | 新增 `SearchFilterOptions.LANGUAGE_TAGS`（合法语言标签集合）；`ehLanguageIndex` 注释写明 japanese 不在 S_LANG_TAGS |
| `app/src/main/kotlin/com/hippo/ehviewer/ui/screen/research/SourceSearchApi.kt` | `ehSearchUrlBuilder` 补 japanese 兜底；新增 `nhentaiSearchQuery`；`NhentaiSearchHandler` 用上它并打日志 |
| `app/src/test/kotlin/com/hippo/ehviewer/ui/screen/research/SearchFilterUrlTest.kt` | 新增 4 条：E 站日文前缀、中文仍走下标记、未知语言不注入、nhentai 查询前缀（空/已带 language:/未知值） |

## 四、验证

- 单测：`SearchFilterUrlTest` 9 条全绿（新增 4 条）；`spotlessCheck` 绿。
- 模拟器（emulator-5560，本分支 x86_64 debug 包）实测 logcat：

```
12-15 20:52:00.779 I/SourceSearch: fetch EH page=0 sort=- lang=japanese cats=0
12-15 20:52:00.817 I/SourceSearch: EH url=https://e-hentai.org?f_cats=767&f_search=language%3Ajapanese+love
12-15 20:52:02.472 I/SourceSearch: EH done 1677ms ok
12-15 20:55:13.452 I/SourceSearch: fetch NHENTAI page=0 sort=- lang=chinese cats=0
12-15 20:55:13.458 I/SourceSearch: NHENTAI query=language:chinese loves sort=date
12-15 20:55:14.053 I/SourceSearch: NHENTAI done 594ms ok
```

操作：搜索页 → 目标 E-Hentai → 语言「日文」→ 搜 `love`；搜索页 → 目标 nhentai → 语言「中文」→ 搜 `love`。
日志、截图在 `docs/evidence/source-audit-1215/`。

## 五、没动但值得记的

- `SearchFilterOptions.EH_LANGUAGES` 没有「匈牙利文」，而 `S_LANG_TAGS` 里有 `language:hungarian`；不是 bug，是选项少一个。
- hitomi 语言走 `SourceQuery.language`，`HitomiSource` 已在 SEARCH/LATEST/POPULAR/TAGS 里都使用，未发现丢失。
