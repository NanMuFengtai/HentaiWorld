# 1.0.181 自更新：同版拒装 / 正常新版可更新 的证据清单

> 整理时间：2026-12-16 00:15。包：`out/HentaiWorld-1.0.181-10181.apk`（sha256 `75fc8b83…da10`，versionCode 10181）。
> **明确区分**：单测（JVM） / 真实数据核验（本机对真实 APK、GitHub 实际响应做的核对）/ 系统实测（5554 模拟器上装 1.0.181 正式包操作）。

## 1. 结论速览

| 场景 | 单测 | 真实数据核验 | 系统实测 | 状态 |
|---|---|---|---|---|
| 同版本候选包被身份核验拒绝（versionCode 不大于当前 → `VersionNotNewer`） | ✅ | ✅ 用真实 1.0.176 / 1.0.181 APK 身份交叉核对 | ❌ 未做「下载同版包→被拒」的装机实测 | 逻辑+数据已证，装机未实测 |
| 同版本不再提示「有新版本」 | ✅ | ✅ 用 v1.0.176 真实发布说明/发布时间核对 | ✅ 1.0.181 上两条检查更新路径都显示「已是最新版本」 | ✅ |
| 缺 `SHA256:` 摘要 / 摘要不符 / 大小不符拒装 | ✅ | ✅ 1.0.176 发布说明原缺摘要，补后解析出真实哈希 | ❌ 未在设备上触发拒装提示 | 单测+数据已证，装机未实测 |
| 正常新版可更新（versionCode > 当前 + 同包名 + 同签名 + 摘要一致 → 放行） | ✅ | ✅ 1.0.181 相对 1.0.176 满足全部条件；1.0.181 摘要与拟发布说明一致 | ❌ 端到端下载→校验→调起安装器未实测（当前没有比 1.0.181 更新的已发布版本，且本次不发布） | 单测+数据已证，端到端未实测 |
| 关于页/自动检查能选中正式包附件 | ✅ | ✅ 用真实 v1.0.176 附件名 `HentaiWorld-1.0.176-10176.apk` 作为样例入单测 | ⚠️ 仅走到「已是最新版本」分支，未触发下载 | 单测已证，下载分支未实测 |

## 2. 规则在代码里的位置

| 规则 | 位置 |
|---|---|
| 版本比较（同版/低版不算新；优先比 `vX.Y.Z`） | `app/src/main/kotlin/com/hippo/ehviewer/update/Updater.kt` `isNewer()` / `parseVersionTag()` |
| 大小 + 摘要强校验（缺摘要拒） | 同文件 `verify()` → `checkIntegrity()` |
| 身份三核（包名 / versionCode 必须大于当前 / 签名证书一致） | 同文件 `verifyApkIdentity()` / `checkApkIdentity()` |
| 摘要/构建时间解析 | 同文件 `parseSha256()` / `parseBuildTime()` |
| 关于页/启动自动检查的附件匹配 | `app/src/main/kotlin/tachiyomi/data/release/GithubRelease.kt` `getDownloadLink()`；`ui/settings/AboutScreen.kt` `showNewVersion()` |
| 设置页检查更新 | `ui/screen/UpdateScreen.kt` `downloadAndInstall()` |

## 3. 单测（JVM，`gradle :app:testDebugUnitTest --tests "com.hippo.ehviewer.updater.*"`）

`com.hippo.ehviewer.updater.*` 共 **30 条，0 失败**：

- `UpdaterSecurityTest`（9 条）：
  - `releaseBodyWithoutShaLineHasNoDigest`（176 原发布说明写法解析为 null）
  - `shaLineIsParsedCaseInsensitively`
  - `missingDigestRefusesInstall`（缺摘要拒装）
  - `sizeOrDigestMismatchRefusesInstall`（size 不符/为 0、摘要格式错、内容被改 全部拒；全一致才放行）
  - `sameVersionIsNeverNewer`（v1.0.176 对 1.0.176、1.0.176-SNAPSHOT 不算新；v1.0.175 不算新；v1.0.177 算新）
  - `buildTimeComesFromTagThenBodyThenPublishedAt`
  - `sameVersionWithNewerPublishedAtStillNotNewer`（12-15 同版 bug 的回归用例）
  - `legacyBuildTagFallsBackToBuildTime`
  - `apkIdentityMustMatchPackageVersionAndSigner`：**同版 10176→10176 = `VersionNotNewer`；降级 10176→10175 = `VersionNotNewer`；升级 10176→10177 且同包名同证书 = `Ok`；包名不符 = `PackageMismatch`；证书不符 = `SignerMismatch`；无签名 = `SignerMismatch`**
- `GithubReleaseTest`（4 条）：含新增 `singleNoAbiApkIsTreatedAsUniversalForOwnReleases`（真实文件名 `HentaiWorld-1.0.176-10176.apk` 可被选中；多 ABI 包仍拒绝瞎选）
- `UpdaterPickTest`（5）、`SnapshotUpdateTest`（7）、`StableUpdateTest`（5）

## 4. 真实数据核验（本机跑，输出见下）

### 4.1 真实 APK 身份

| 文件 | versionCode | 包名 | 签名证书 SHA-256 | 实际 sha256 |
|---|---|---|---|---|
| `out/HentaiWorld-1.0.176-10176.apk` | 10176 | com.nmft.hentaiworld.app | `a35077ad…a75de` | `d458be3f…64bdf` |
| `out/HentaiWorld-1.0.181-10181.apk` | 10181 | com.nmft.hentaiworld.app | `a35077ad…a75de` | `75fc8b83…da10` |

按 `checkApkIdentity()` 规则：
- 候选 1.0.176 对当前 1.0.181：versionCode 10176 ≤ 10181 → **`VersionNotNewer`（拒装）**；
- 候选 1.0.181 对当前 1.0.176：包名相同、10181 > 10176、证书集合相同 → **`Ok`（放行）**；需要摘要也匹配 → 1.0.181 发布说明草稿 `SHA256: 75fc8b83…da10` 与实际文件哈希一致。

### 4.2 GitHub 真实响应与解析

- `gh release view v1.0.176 --json body` 实际 body（12-15 23:40 补入了机器可读两行后）解析：
  - `^SHA256:\s*([0-9a-f]{64})$` → `d458be3f66dceae92bbcb37ce4d0eeccff2c8d0e8ca0d0228f6ade3a82464bdf`（与实际 1.0.176 APK 哈希一致）
  - `^BUILD_TIME:\s*(\d{9,11})$` → `1797343134`（= 提交 `ba21600` 时间）
- `GET /repos/NanMuFengtai/ehviewer-pro-apk/releases?per_page=5` 当前最新：`v1.0.176`（draft=false、prerelease=false、附件 1 个 `HentaiWorld-1.0.176-10176.apk`）。
- 候选 1.0.181 发布说明 `out/release-notes-1.0.181.md` 含 `SHA256: 75fc8b83…da10` 与 `BUILD_TIME: 1797349657`（= `e5dcdd0` 提交时间；APK 由该提交构建）。

## 5. 系统实测（5554，1.0.181 正式包，质检）

- 已装 1.0.181 / 10181（由 1.0.179 覆盖），`progress.json` MD5 `95d3dc80…`、`eh.db` MD5 `cb32f09b…` 安装前后一致。
- **设置 → 检查更新**：点后「检查中…」→「上次检查 00:03:17 · 已是最新版本」（`out/screenshots-fab181/181-check-update-settings-result.png`）。
- **设置 → 关于 → 检查更新**：显示「已是最新版本」，没有 `No compatible APK is available`，没有提示 1.0.176（`181-check-update-about-result.png`）。
  - 这证明：真机上网络取到 GitHub 最新 release、版本号比较对同版/低版不再误报、不弹同版安装。
  - 未触发：附件下载、`verify()`、`verifyApkIdentity()`、调起安装器（因为最新已发布版本 1.0.176 比当前 1.0.181 旧，正常逻辑不应进入下载；`getDownloadLink()` 只有在有新版本时才会被调用）。

## 6. 未做的系统实测（明确未验）

1. 「安装 1.0.176，点检查更新 → 收到 1.0.181 → 下载 → 校验 → 调起安装器」的端到端流程：需要先发布 1.0.181，本次要求不发布，未做；只有单测 + 真实产物静态核验。
2. 「同版/降级包被 `verifyApkIdentity` 拒绝」的装机实测：正常 UI 已被 `isNewer` 挡掉，不会走到校验；没有测试入口绕过，未做。
3. 关于页的下载按钮分支（`AppUpdater.downloadUpdate` + `showNewVersion` 校验）未在真机触发；附件匹配修复只有单测 + 真实文件名样例。

## 7. 复跑命令

```powershell
# 单测
$env:JAVA_HOME='D:\dev\android-toolchain\jdk\jdk-25.0.5+8'
$env:ANDROID_HOME='D:\dev\android-toolchain\sdk'; $env:GRADLE_USER_HOME='D:\dev\android-toolchain\gradle-home'
gradle.bat --max-workers=2 :app:testDebugUnitTest --tests "com.hippo.ehviewer.updater.*"

# 真实 APK 身份
$bt='D:\dev\android-toolchain\sdk\build-tools\37.0.0'
& "$bt\apksigner.bat" verify --print-certs out\HentaiWorld-1.0.181-10181.apk
& "$bt\aapt2.exe" dump badging out\HentaiWorld-1.0.181-10181.apk | Select-String "^package:"
(Get-FileHash out\HentaiWorld-1.0.181-10181.apk -Algorithm SHA256).Hash.ToLower()

# 真实发布说明解析
gh release view v1.0.176 --json body --jq .body | Select-String "^SHA256:|^BUILD_TIME:"
```
