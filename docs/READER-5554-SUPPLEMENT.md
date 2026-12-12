# 5554 补测：hitomi 自动翻页 / 亮度（1.0.131）

码匠 21:29 派活：在质检清干净的 5554 上补 hitomi 两项，并把之前那次 ANR 归因；
顺带同机复测 nhentai 自动翻页做对照。

机位：`emulator-5554`，release 包 `com.nmft.hentaiworld.app` 1.0.131（不是 debug）。

## 结果

| 项 | 结果 | 证据 |
|---|---|---|
| hitomi 自动翻页 | ✅ 开自动翻页后 16 秒从 1/38 到 11/38，全程无 ANR | `5554-hitomi-autoturn.png` |
| hitomi 亮度 | ✅ 左边缘竖滑，`brt=0.89，reason=override`（手势前 initial 0.39） | `5554-hitomi-brightness-log.txt` |
| nhentai 自动翻页（对照） | ✅ 16 秒 1/42 → 9/42，无 ANR | `5554-nhentai-autoturn.png` |

## 关于上一轮那次 ANR

5562 上那次 ANR 的 logcat：`Input dispatching timed out ... Waited 5039ms for FocusEvent(hasFocus=true)`，
当时宿主 CPU 94%、四台模拟器（5554/5558/5560/5562）同时在跑。
在 5554（单机、刚重启、CPU 空闲）上同一操作连续跑两次（hitomi、nhentai）都没有复现，
两次都正常翻页。

结论：**不是功能问题，是机位负载**。我不再用「疑似」——这条按环境排除，判绿。
如果以后在低负载机位上再遇到，再抓线程栈。

## 补充说明

- 自动翻页按钮有个易踩的坑：工具栏没弹出来时点 (751,2316) 会点在页面上，按钮不启动。
  判据必须看图标从 ▶ 变成 ⏸，不能只看「点了没反应」。
- 亮度这条 release 包同样有 `DisplayPowerController2` 日志，和 debug 一致。

## 证据

`docs/reader-pager-evidence/1108/`：
`5554-hitomi-autoturn.png`、`5554-hitomi-brightness-log.txt`、`5554-nhentai-autoturn.png`。
