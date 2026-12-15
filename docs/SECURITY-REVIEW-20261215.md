# 报毒复核材料（2026-12-15，未上传）

> 状态：**材料已备齐，尚未向任何厂商/第三方提交，也未上传 APK 到 VirusTotal/哈勃。**
> 是否提交、提交给谁，需用户明确同意后再做。本文件只记录能核到的事实与自查结论。

## 1. 被报的包

| 项 | 值 |
|---|---|
| 文件名 | `HentaiWorld-1.0.176-10176.apk` |
| 大小 | 13,148,428 字节 |
| SHA-256 | `d458be3f66dceae92bbcb37ce4d0eeccff2c8d0e8ca0d0228f6ade3a82464bdf` |
| 包名 | `com.nmft.hentaiworld.app` |
| versionName / versionCode | `1.0.176` / `10176` |
| minSdk / targetSdk | 26 / 37 |
| 应用名 | HentaiWorld |
| 源码提交 | `ba21600`（APK 由该提交构建，文档提交 `dd8c68d` 在其后） |

复核命令：

```bash
apksigner verify --print-certs out/HentaiWorld-1.0.176-10176.apk
aapt2 dump badging out/HentaiWorld-1.0.176-10176.apk | grep -E "package:|uses-permission|application-label|debuggable|testOnly"
sha256sum out/HentaiWorld-1.0.176-10176.apk
```

## 2. 签名

- 方案：V3（`V3.0 Signer`）
- 证书 DN：`CN=HentaiWorld, OU=NanMuFengtai, O=HentaiWorld, L=China, C=CN`
- 证书 SHA-256：`a35077ad51bfde9184dce2a3af5722f3d254d313cfca515a9ee7a9cf9675a7de`
- 证书 SHA-1：`f972ea3122039f963f68f6e9bc5c125d7bf28065`
- 与 `HentaiWorld-1.0.172-10172.apk` **一致**（逐条比对 apksigner 输出相同）。
- 发布包无 `debuggable=true`、无 `testOnly`。

## 3. 权限清单（1.0.176，aapt2 dump badging）

| 权限 | 说明 |
|---|---|
| `POST_NOTIFICATIONS` | 通知（下载/更新提醒） |
| `INTERNET` | 网络 |
| `ACCESS_NETWORK_STATE` | 网络状态 |
| `FOREGROUND_SERVICE` | 下载前台服务 |
| `FOREGROUND_SERVICE_DATA_SYNC` | Android 14+ 前台服务类型 |
| `REQUEST_INSTALL_PACKAGES` | **应用内自更新安装**（删除后系统不会给应用建「安装未知应用」开关，自更新彻底不可用；现流程是先查授权、未授权跳系统授权页） |
| `WRITE_EXTERNAL_STORAGE` / `READ_EXTERNAL_STORAGE`（仅 ≤ API 28） | 旧系统保存文件 |
| `USE_BIOMETRIC` / `USE_FINGERPRINT` | 应用锁 |
| `WAKE_LOCK` | 下载保持唤醒 |
| `RECEIVE_BOOT_COMPLETED` | 自动同步/下载恢复 |
| `com.nmft.hentaiworld.app.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION` | 系统自动生成的签名级权限 |

**没有**：`QUERY_ALL_PACKAGES`、`READ_PHONE_STATE`、`READ_SMS`、`ACCESS_FINE_LOCATION`、`CAMERA`、`RECORD_AUDIO`、`READ_CONTACTS`。

## 4. 1.0.172 → 1.0.176 差异

`git diff --stat 75d94be..ba21600`：共 12 个文件、563 增 / 294 删，全部是 UI 代码、三份 strings.xml、设计文档：

- `MainActivity.kt`（删左抽屉、删残留 blur）
- `ui/main/QuickMenu.kt`（新增右下菜单）
- `ui/main/SourcePager.kt`
- `screen/GalleryListScreen.kt`、`DownloadsScreen.kt`、`FavoritesScreen.kt`、`HistoryScreen.kt`、`SearchBarScreen.kt`
- `core/i18n .../strings.xml`（3 个文件各 +2 条文案）
- `docs/design/DRAWER-FINAL.md`

**依赖未变**：`gradle/libs.versions.toml`、`build.gradle.kts`、`app/build.gradle.kts` 在该区间零改动。

## 5. 同版安装的触发原因（已定位）

1.0.176 截图里「版本：1.0.176 -> 1.0.176」来自**应用内检查更新**（设置 → 检查更新 / 启动自动检查）的一条版本比较 bug，与报毒无因果关系：

- `Updater.parseBuildTime(tag, publishedAt)` 只认 `build-<epoch>` 形式的 tag；正式版 tag 改为 `v1.0.176` 后解析失败，退回用 GitHub 的 `published_at`（`2026-12-15T14:51:47Z`，epoch **1797346307**）当构建时间。
- 而本包 `BuildConfig.COMMIT_TIME` 是提交 `ba21600` 的时间 **1797343134**，发布时间比它晚约 53 分钟 → `isNewer()` 判为「有新版本」。
- 于是 1.0.176 用户点检查更新会再次收到 1.0.176；下载后系统安装器显示的正是「1.0.176 -> 1.0.176」。
- 这不是「同一包反复提醒」的玄学，也不是杀软判定依据。

## 6. 发布摘要解析与自更新校验复核

- 复核 `v1.0.176` 发布说明原文：里面只有 Markdown 片段（`- sha256（universal）：\`d458…\``、`- arm64 包 sha256：\`06a7…\``），**没有独立成行的 `SHA256: <64位hex>`**；`Updater.parseSha256()` 要求 `^\s*SHA256\s*:\s*([0-9a-f]{64})\s*$`，因此返回 `null`。
- `Updater.verify()` 旧实现：`val expected = release.sha256 ?: return true` —— **缺摘要时只比了大小就放行**。所以此前「大小 + sha256 双校验」的说法与实际不符，已撤回并修复。
- 同时发现第二条自更新路径 `AppUpdater`（设置 → 关于 → 检查更新、启动自动检查）下载完直接 `installPackage()`，**没有任何校验**。该路径的发布源同样是 GitHub Release，已一并纳入修复。

## 7. 已做修复（未发布，待 1.0.177）

| 位置 | 改动 |
|---|---|
| `update/Updater.kt` `verify()` / `checkIntegrity()` | 发布说明缺 `SHA256:`、摘要格式错、asset 大小缺失、大小不符、哈希不符 —— 任一条件拒装（此前缺摘要会放行） |
| `update/Updater.kt` `verifyApkIdentity()` / `checkApkIdentity()` | 下载包必须：包名 = 本应用、versionCode > 已安装版本（拒同版与降级）、签名证书摘要集合 = 已安装应用；用 `PackageManager.GET_SIGNING_CERTIFICATES` / `GET_SIGNATURES`（<28）读取 |
| `ui/screen/UpdateScreen.kt` | verify 通过后再做身份核验，失败删除下载包并给出具体原因（校验失败 / 签名不一致 / 非本应用 / 版本不更新） |
| `ui/settings/AboutScreen.kt` `showNewVersion()` | 下载后先按发布说明的 SHA256 校验（缺失或不等即丢弃），再核身份，通过才 `installPackage` |
| `update/Updater.kt` `isNewer()` / `parseBuildTime()` | 优先按 tag 的 `vX.Y.Z` 与当前版本号比较，同版/低版一律不提示更新；解析不了才比构建时间；构建时间优先取 tag `build-<epoch>`，其次发布说明 `BUILD_TIME: <epoch>`，最后才回落发布时间 |
| `v1.0.176` 发布说明 | 补了机器可读的 `SHA256:` 与 `BUILD_TIME: 1797343134` 两行（**只改发布说明文字，未重传、未替换 APK 附件**） |
| `tachiyomi/data/release/GithubRelease.kt` | 关于页/启动自动检查走的 AppUpdater 原先只按 ABI 名或 `-universal.apk` 选附件，认不出正式包 `HentaiWorld-<ver>-<code>.apk`（会抛 No compatible APK is available）；`e5dcdd0` 增加「唯一一个且名字不含任何 ABI 的 APK 视作通用包」，多包发布仍必须命中 ABI 或 universal；补单测 |
| 单测 | 新增 `UpdaterSecurityTest`（9 条：缺失摘要拒装、大小/哈希不符拒装、同版不算新、legacy tag 退回时间、构建时间取值顺序、包名/版本/签名核验），`com.hippo.ehviewer.updater.*` 29 条全部通过 |

## 8. 撤回的无证据断言

此前群内说过「`a.gray.BulimiaTGen.h` 是腾讯对成人内容、未上架渠道包的灰色软件家族标签，不是木马」——**没有厂商文档或引擎报告佐证，撤回。**

目前可确认的只有：

- 报毒提示来自用户手机安装时的系统/手机管家安全页，标签名 `a.gray.BulimiaTGen.h`；
- 本机没有该引擎，无法在本机复现或验证家族定义；
- 172 → 176 之间签名一致、权限清单一致、依赖零变化、仅 UI 代码变更；
- 包内没有动态加载 dex、没有 `QUERY_ALL_PACKAGES`、没有读取短信/通话/通讯录等权限。

## 9. 厂商复核需准备/提交的信息（待用户同意）

提交时建议附上：

1. APK 文件本身 + SHA-256 `d458be3f…64bdf`；
2. 包名 / versionCode / 签名证书 SHA-256；
3. 权限清单（本文 §3）与用途说明（尤其 `REQUEST_INSTALL_PACKAGES` 仅用于应用内自更新，且校验下载包摘要与签名）；
4. 报毒截图（用户 12-15 提供的 `1.0.176 -> 1.0.176` 截图）；
5. 申诉口径：自研客户端、无恶意行为、请求复核 `a.gray.BulimiaTGen.h` 归类与解除误报。

**未做**：未上传 APK 到 VirusTotal/哈勃/腾讯，未向任何厂商提交申诉。
