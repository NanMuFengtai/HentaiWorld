# 日志与崩溃诊断（HentaiWorld）

用户报错时可以直接把普通日志或崩溃诊断文件发出来，不用连 adb、不用 root。

## 入口与两个独立开关

设置 → 日志 控制普通日志；设置 → 高级 →「应用崩溃时保存错误日志」控制崩溃诊断。首次安装或从未改过时两个开关默认都关闭；已存的用户值升级后保留、不迁移。两个开关互相独立，开或关一个不会顺带开或关另一个。

| 开关 | 键 | 开启后负责 | 关闭后 |
|---|---|---|---|
| 记录日志到文件 | `log_enabled` | Logcat 接管、AppLog 内存环、应用内 `files/logs/hentaiworld-yyyyMMdd.log`、SAF 镜像目录普通日志、最近日志、崩溃文件里的 RecentLog、SAF 镜像崩溃副本（还需 `save_crash_log` 同时开） | 不写普通日志文件、不接管 Logcat、不写/刷新 SAF 镜像、最近日志为空；丢弃未镜像缓冲并停止镜像定时刷新；重新打开不补写关闭期间内容 |
| 应用崩溃时保存错误日志 | `save_crash_log` | 未捕获异常写入应用内 `files/crash/crash-yyyyMMdd-HHmmss.log`、外部 `files/crash/crash-*.log`、OOM hprof | 不写内部/外部崩溃文件和 hprof，崩溃文件里不附 RecentLog；仍继续调用系统默认异常处理器，不吞原始崩溃 |

两个开关都不控制过期清理：启动时只要 `files/logs` 或 `files/crash` 目录已存在，其中的过期普通文件就会被清理（见下）。

## 日志设置页（`ui/settings/LogScreen.kt`）

| 项 | 作用 |
|---|---|
| 记录日志到文件 | `log_enabled`，默认关 |
| 日志文件夹 | 系统文件夹选择器；开启日志后同一份日志自动同步到这个 SAF 目录 |
| 当前日志文件 | 显示当天文件名 `hentaiworld-yyyyMMdd.log`，点一下立即同步 |
| 查看最近日志 | 弹窗显示最近 300 行；日志关闭时为空 |
| 导出日志包 | 打成 zip：`files/logs/` 普通日志、`files/crash/`（在 zip 里前缀 `crash/`）、`info.txt`、`recent-log.txt`（日志关时为空）、`net-stats.txt`、`net-events.txt` |
| 清空日志 | 删掉应用内 `files/logs` 与 `files/crash` 的文件并清空内存日志缓冲；已同步到 SAF 文件夹的文件不动 |
| 占用 | `internalSizeKb()` 只统计已存在的 `files/logs` 与 `files/crash` 普通文件字节数，不为统计创建目录 |

## 文件长什么样

- 普通日志：应用内和 SAF 镜像都用 `hentaiworld-yyyyMMdd.log`（每天一个）。
- 内部崩溃诊断：`files/crash/crash-yyyyMMdd-HHmmss.log`。
- 外部崩溃诊断：外部 `files/crash/crash-<时间串>.log`；OOM 另存 `hprof-<时间串>.hprof`。
- 普通文件头部固定一段：版本/构建号/commit、Android 版本、厂商型号、ABI、启动时间。
- 正文每行：`11-20 22:16:05.445 I/NhentaiDetail: detail 698740 loaded pages=164 tags=5`；异常栈跟在后面。
- 崩溃文件结构：`Crash` 头（时间/线程）→ `PackageInfo` → `DeviceInfo`（内存、ABI、指纹等）→ `NetStats` → `CrashInfo`（完整栈）；仅在 `log_enabled` 开启时再附 `RecentLog`（崩溃前最多 200 行）。外部崩溃文件含时间、`PackageInfo`/`DeviceInfo`/`NetStats` 与 `CrashInfo`，不附内存日志。

## 落盘与清理策略（`util/AppLog.kt`、`util/CrashHandler.kt`、`util/LogPolicy.kt`）

1. **普通日志**：`AppLog` 单线程 `app-log` 写入应用内 `files/logs/` 与 SAF 镜像目录；`write()`/`isEnabled()`/`flushNow()`/`seedMirror()`/`recent()` 都按 `log_enabled` 门禁。写入串行化，避免选目录时补写和定时刷新各建一个文件。
2. **SAF 镜像**：目录树通过 `ACTION_OPEN_DOCUMENT_TREE` 授权并持久化；普通日志和每日镜像只在 `log_enabled=true` 时刷新；崩溃副本只在 `crashLogAllowed && logEnabled` 时额外镜像。
3. **崩溃诊断**：`CrashHandler.install()` 先调用 `AppLog.crash()`（只受 `save_crash_log` 控制，内部固定写 `files/crash`），再按 `save_crash_log` 写外部 crash/hprof，最后无条件调用原默认异常处理器。`AppLog.crash()` 内只在日志开启时刷出缓冲行并附 `RecentLog`/镜像崩溃副本。
4. **Logcat 接管**：`DeviceLogGate` 只跟踪 `log_enabled`；`EhApplication` 只据此安装/卸载 Logcat 日志器。关闭时 `LogcatLogger` 不接管系统日志。
5. **过期清理**：启动时 `AppLog.install()` 在写线程执行 `pruneOldLogs()`，清理已存在的 `files/logs` 与 `files/crash` 中 `lastModified` 早于 7 天前的普通文件；不创建目录、不递归子目录、满 7 天/近期/未来时间文件保留、删除异常不抛出。清理与两个开关无关，日志/崩溃都关也会执行。外部 `externalFilesDir/crash` 没有自动清理。
6. **主线程不碰磁盘**：普通日志与镜像写入走 `app-log` 单线程；崩溃路径在默认异常处理器内同步写内部与外部崩溃文件，并同步尝试 SAF 镜像（仅在日志开启时）。
7. **异常与关闭**：读取开关失败按关闭处理（`AppLog.isEnabled()` 兜底 false，`save_crash_log` 读取失败也按 false）；关闭日志后不补写关闭期间内容。

## 接日志的约定

普通日志统一用：

```kotlin
AppLog.i("Tag", "正常事件")
AppLog.w("Tag", "可恢复的问题", throwable)
AppLog.e("Tag", "失败的操作", throwable)
```

异常把 throwable 传进去。涉及账号、Cookie、URL 查询参数、搜索词等敏感内容先脱敏；业务日志只写安全摘要。

## 已验证

验证证据以 `docs/ACCEPTANCE.md` 1.0.424 节与 `out/qa-1.0.422/REPORT.md`、`REPORT-2.md` 为准。历史验证包括：SAF 目录正常日志单文件无 `(1)` 副本、异常栈和头部完整、应用内文件可 cat 读取；1.0.424 起真机补验两个开关默认关闭、四组合互不连坐、过期清理与崩溃/普通文件分离（SAF 镜像未验）。
