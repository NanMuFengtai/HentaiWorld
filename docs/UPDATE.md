# 应用内更新（GitHub Release）

HentaiWorld 的自更新链路：App 读 GitHub Release → 下载 APK → 校验 → 交给系统安装器。

## 过渡期双仓库

- **新仓（HentaiWorld，优先）**：`https://github.com/NanMuFengtai/HentaiWorld`
- **旧仓（legacy，过渡保留）**：`https://github.com/NanMuFengtai/ehviewer-pro-apk`
- 默认值：`Updater.DEFAULT_REPO = NanMuFengtai/HentaiWorld`；`Settings.updateRepo` 仍用 `update_repo` 键。
- 行为：默认值、新仓值、旧默认值 `NanMuFengtai/ehviewer-pro-apk` 都同时并发检查两个仓库。
  - 两边都有可用更新时取版本更高者；版本相同优先 HentaiWorld。
  - 只有一边有更新就用那一边。
  - 一边失败 / 404 / 没有 release 不影响另一边；只有两个仓库都失败才算检查失败。
  - 若 `Settings.updateRepo` 被设成其它自定义 `owner/repo`，则只查那个自定义源。
- 启动自动检查与关于页「检查更新」（`AppUpdater` 稳定通道）同样走双源、同一优先规则；下载只接受这两个仓库的 GitHub Release 附件 URL，不放宽到任意域名/仓库。快照 / CI 通道（`useCIUpdateChannel`）不变。
- 过渡期结束（旧仓冻结）后，从双源常量与 `reposForSetting` 的兼容分支里移除旧仓即可。

## 组成

| 文件 | 作用 |
| --- | --- |
| `app/src/main/kotlin/com/hippo/ehviewer/update/Updater.kt` | 单仓 / 双源并发检查更新、下载、sha256 校验、调安装器；`DEFAULT_REPO`、`LEGACY_REPO`、`TRANSITION_REPOS` |
| `app/src/main/kotlin/com/hippo/ehviewer/updater/AppUpdater.kt` | 启动自动检查与关于页稳定通道（双源），CI 快照通道（不变） |
| `app/src/main/kotlin/com/hippo/ehviewer/ui/screen/UpdateScreen.kt` | 「检查更新」页：版本信息、双源检查、下载进度 |
| `tools/publish-release.ps1` | 旧式发布脚本；默认 `-Repo` 已改为 `NanMuFengtai/HentaiWorld`，过渡版可用 `-Repo` 指定旧仓 |
| `Settings.updateRepo` | 更新源仓库，默认 `NanMuFengtai/HentaiWorld`；键名仍是 `update_repo` |

入口：**设置 → 检查更新**（`settings_about_check_for_updates`，沿用已有字符串）。

## 版本怎么比

- `Updater`（关于页的「检查更新」页直接调用的通道）：tag 能解析成 `vX.Y.Z` 时直接比较三段版本号（相等不算新）；解析不了的老式 `build-<epoch>` tag 退回比较构建时间：
  - 构建时间优先取 tag 里的 `build-<epoch>`；否则取发布说明里的 `BUILD_TIME: <epoch>`；都没有才用 `published_at` 兜底。
  - 旧式 tag 与 `BuildConfig.COMMIT_TIME` 比较，`release.buildTime > BuildConfig.COMMIT_TIME` 才算新版本。
- `AppUpdater.checkForUpdate` 稳定通道：只认正式版本 `vX.Y.Z`（跳过 draft / prerelease），用 `isNewerStableRelease` 比较版本号；`-SNAPSHOT` 可升级到同版本正式版。
- 正式 tag 统一为 `vX.Y.Z`；附件名 `HentaiWorld-<version>-<versionCode>.apk`（单个通用包，不带 ABI；多包发布时仍需命中 ABI 或 `-universal`）。
- 发布说明里保留三行机器可读信息：`SHA256: <hex>`、`BUILD_TIME: <epoch>`、`COMMIT: <sha>`。

## 发布流程

```powershell
# 1. 先提交（正式发布要求包与提交对应）
git add -A; git commit -m "..."

# 2. 出包
.\tools\dev-build.ps1        # 或按需 -Task / -ReleaseAbi；产物在 out\

# 3. 正式发布（示例见 docs/ACCEPTANCE.md：v1.0.232）
gh release create vX.Y.Z .\out\HentaiWorld-<version>-<versionCode>.apk `
  --repo NanMuFengtai/HentaiWorld `
  --title "HentaiWorld X.Y.Z · 摘要" `
  --notes-file out\release-notes-X.Y.Z.md --target main --latest
```

- 发布后回读：`gh release view <tag> --repo <repo> --json isLatest,isDraft,isPrerelease,assets`，核对附件大小、GitHub digest 与本地 sha256 一致。
- 过渡版需要旧仓也发时，把 `--repo` 换成 `NanMuFengtai/ehviewer-pro-apk` 再发一次（旧仓冻结前）。
- 注意：仓库里的 `tools/publish-release.ps1` 仍是旧式 `build-<ts>` tag + `default.apk` 附件的流程（本轮只改了默认 `-Repo`），与当前正式发布的 `vX.Y.Z` / `HentaiWorld-<version>-<versionCode>.apk` 命名不一致；用它发布前请先核对，别把正式版发成旧式 tag。

## App 侧流程

1. 设置 → 检查更新 → 「检查更新」
2. `GET https://api.github.com/repos/<repo>/releases?per_page=30`（匿名，限流 60 次/小时；双源各一次）
   - 不能改用 `/releases/latest`：它会排除所有 pre-release，而 CI 每晚发的 `-preview` 就会被永远判成「已是最新」。
   - 选发布时忽略 draft、忽略没有 APK 的发布；pre-release 也算候选（`Updater`）；稳定通道 `AppUpdater` 则跳过 draft / prerelease。
3. 有新版本 → 显示标题、更新时间、更新说明、包大小
4. 「下载并安装」→ 下载到 `cacheDir/update/update.apk`，进度条实时刷新，可取消
5. 校验：文件大小 + Release 说明里的 `SHA256`（缺摘要、大小/摘要不符都拒绝安装）后再校验包名 / versionCode / 签名证书
6. 调 `FileProvider` + `ACTION_VIEW` 打开系统安装器

## 发布仓库

- 新仓：`https://github.com/NanMuFengtai/HentaiWorld`（public，默认分支 main）
- 旧仓：`https://github.com/NanMuFengtai/ehviewer-pro-apk`（public，过渡保留，Latest 停在旧版）
- 空仓库不能建 Release：GitHub 会回 `422 Repository is empty`。
- 附件用 ASCII 名 `HentaiWorld-<version>-<versionCode>.apk`（单通用包）；上传路径里的中文文件名容易被截断/编码出错。

## 已知限制

- **安装要手动允许一次**：系统会弹「允许安装未知应用」。
- **签名必须一致**：换正式签名必须先卸载重装；debug 签名不能覆盖正式签名包。
- **国内网络**：`api.github.com` 和 release 下载可能慢或被墙。更新源可在设置里改成
  任意 `owner/repo`（此时只查自定义源）。
- **匿名限流**：每小时 60 次；双源检查每次消耗 2 次，正常使用（一天查几次）碰不到。
- **过渡期双源**：每轮检查会并发请求两个仓库，旧仓冻结后按上文移除即可。
