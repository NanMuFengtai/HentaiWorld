# 跨源搜索：单站故障不影响其他站（2026-12-13）

砖家五条里的「搜索体验」。要查两件事，并给出实测。

## 一、结论先说

**现状不是串行。** 五个源各起一个 job 同时发请求，每个源各自 8s 上限，谁先回来谁先上屏；一个源超时/报错只让它自己那一段显示失败，其余照常。

真机实测（同一秒内五个请求全发出，hitomi 卡了 8s）：

| 事件 | 时间 | 距提交 |
|---|---|---|
| 提交（点搜索） | 18:21:42.081 | — |
| 五源请求并发发出 | 42.505 ~ 42.559 | +0.42 ~ +0.48s |
| 哔咔失败（未登录） | 42.638 | +0.56s |
| E-Hentai 返回 25 条 | 43.504 | +1.42s |
| nhentai 返回 25 条 | 43.745 | +1.66s |
| 绅士漫画返回 24 条 | 44.542 | +2.46s |
| **hitomi 超时（8s）** | 51.520 | **+9.44s**（只影响它自己） |
| 禁漫（单独一段）返回 80 条 | 52.446 | +10.4s |

hitomi 卡住的 8 秒里，E/nhentai/绅士漫画 的结果早已在屏幕上（截图 3）；页顶只多一行红字「hitomi 超时，其它源结果照常显示」（截图 2）。禁漫是另一条通路，也不受 hitomi 影响。

## 二、超时常量在哪

| 项 | 位置 | 值 |
|---|---|---|
| 单源超时 | `SourceSearchApi.kt:86` `private val timeoutMs: Long = 8_000L` | 8s，包住整条链路（含 E 站那一次退避重试） |
| E 站并发上限 | `SourceSearchApi.kt:83` `ehParallelism: Int = 3` | 最多 3 个 E 站请求同时在飞 |
| 失败退避 | `SourceSearchApi.kt:84` `retryDelayMs = 700L` | 只重试一次 |
| 页面侧超时文案 | `SourceResearchViewModel.kt:315` | 「X 超时（8s），其它源照常」 |

8s 是否过大：页面是逐段渲染的，别的源不等它，所以用户不会因为某个源慢而干等；8s 只是「这一段什么时候变成超时提示」。真要更快可以调这个常量，但再短会误伤慢网络下的正常源。

## 三、这次改了什么

功能上没改逻辑（现状已经满足要求），补了两样能复验的东西：

1. **每源一行耗时日志**（`SourceSearchApi.fetchPage`）：`SourceSearch: HITOMI done 8995ms TIMEOUT` / `PICACG done 70ms FAIL Unauthorized`。以后谁慢一眼看得出，不用猜。
2. **`SourceSearchIsolationTest` 4 条**：五源并发不是 1500ms 的串行、卡死源被超时截断而其余照常、快源不等慢源、单源报错不污染别家。

## 四、证据

- `docs/evidence/search-isolation/5560-logcat.txt`（完整时间线，含上面那些行）
- `1-first-source-4s.png`：提交后约 4 秒，E 站段已满、其余段在加载
- `2-hitomi-timeout-banner.png`：顶部红字「hitomi 超时，其它源结果照常显示」
- `3-nhentai-alive-while-hitomi-timeout.png`：hitomi 超时提示还在，nhentai 结果正常显示
- `4-picacg-needs-login.png`：哔咔失败只影响自己那一段（「需要登录」）
- `5-hitomi-segment-timeout.png`：hitomi 段自己的超时提示

## 五、已知限制

- 这次真机跑的时候 E 站出口 IP 已经解封，所以「故障源」是 hitomi（真超时 8s）和哔咔（未登录报错），不是 E 站。
- 8s 超时用单测证明（200ms 配置下卡死源被截断），真机上只遇到 hitomi 这一例。
- 禁漫不走 `ResearchSource`（core 枚举不能动），它的超时不在这条链里，目前单独 8s。
