# 应用内更新（GitHub Release）

HentaiWorld 的自更新链路：App 读 GitHub Release → 下载 APK → 校验 → 交给系统安装器。

## 过渡期双仓库

- **新仓（HentaiWorld，优先）**：`https://github.com/NanMuFengtai/HentaiWorld`
- **旧仓（legacy，过渡保留）**：`https://github.com/NanMuFengtai/ehviewer-pro-apk`
- 默认值：`Updater.DEFAULT_REPO = NanMuFengtai/HentaiWorld`；`Settings.updateRepo` 仍用 `update_repo` 键。
- 行为：默认值、新仓值、旧默认值 `NanMuFengtai/ehviewer-pro-apk` 都按「新仓优先、需要时回退旧仓」检查：先查新仓，新仓正常拿到发布就短路、不再查旧仓；只有新仓失败 / 404 / 无发布才回退旧仓。
  - 两边都有可用更新时取版本更高者；版本相同优先 HentaiWorld。
  - 只有一边有更新就用那一边。
  - 一边失败 / 404 / 没有 release 不影响另一边；只有两个仓库都失败才算检查失败。
  - 若 `Settings.updateRepo` 被设成其它自定义 `owner/repo`，则只查那个自定义源。
- 启动自动检查与关于页「检查更新」（`AppUpdater` 稳定通道）同样新仓优先、必要时回退旧仓，同一版本优先规则；下载只接受这两个仓库的 GitHub Release 附件 URL，不放宽到任意域名/仓库。快照 / CI 通道（`useCIUpdateChannel`）不变。
- 手动检查更新页（设置 → 关于 HentaiWorld → 检查更新）的下载（`Updater.download`）同样在发请求前校验：`requireManualUpdateUrl(url, Settings.updateRepo)` 按 `reposForSetting` 决定允许仓库（默认/新仓/旧仓值允许两个官方仓，自定义 `owner/repo` 只允许该源），复用 `requirePublicApk` 规则，其它域名/协议/query/fragment/路径穿越都拒绝。
- 自动检查只有成功后（含「没有新版本」）才写 `last_update_time`；失败保留原成功时间并记录 `last_update_attempt`，30 分钟内下次启动不重复自动请求，满 30 分钟后下一次启动重试；手动「检查更新」随时可重试。
- GitHub 返回 403 / 429 时提示「GitHub 接口限流，请稍后再试」（不暴露原始状态串）；两仓都失败且其中一个限流时优先显示限流文案。现在 Updater/AppUpdater 会读取 `Retry-After` / `X-RateLimit-Reset` 的等待秒数并按服务端值倒计时（解析不到才按 30 秒兜底）；更新页在倒计时期间禁用重试和「下载并安装」，归零恢复，不自动重查。
- 过渡期结束（旧仓冻结）后，从双源常量与 `reposForSetting` 的兼容分支里移除旧仓即可。

## 组成

| 文件 | 作用 |
| --- | --- |
| `app/src/main/kotlin/com/hippo/ehviewer/update/Updater.kt` | 单仓 / 顺序回退双源检查更新、下载、sha256 校验、调安装器；`DEFAULT_REPO`、`LEGACY_REPO`、`TRANSITION_REPOS` |
| `app/src/main/kotlin/com/hippo/ehviewer/updater/AppUpdater.kt` | 启动自动检查与关于页稳定通道（双源），CI 快照通道（不变） |
| `app/src/main/kotlin/com/hippo/ehviewer/ui/screen/UpdateScreen.kt` | 「检查更新」页：版本信息、双源检查、下载进度 |
| `tools/publish-release.ps1` | 安全加固后的发布脚本：校验文件名版本/版本码、Generated BuildConfig、当前 HEAD/提交时间、工作树干净、`aapt2 dump badging` 实际 APK、待发 APK 与 `app-universal-release.apk` SHA256 一致；远端 main 必须等于本地 HEAD、tag/Release 不存在；先用分页 Release 列表发现草稿，再创建草稿→固定 tag→回读→公开→最终回读；失败只清理本次创建的草稿/tag；支持 `-DryRun`（只读校验）与 `-Aapt2`；默认新仓，旧仓仅允许 `1.0.236` |
| `Settings.updateRepo` | 更新源仓库，默认 `NanMuFengtai/HentaiWorld`；键名仍是 `update_repo` |

入口：**设置 → 关于 HentaiWorld → 检查更新**（更新页显示当前版本与构建号；`settings_about_check_for_updates` 沿用已有字符串）。

## 版本怎么比

- `Updater`（关于页的「检查更新」页直接调用的通道）：tag 能解析成 `vX.Y.Z` 时直接比较三段版本号（相等不算新）；解析不了的老式 `build-<epoch>` tag 退回比较构建时间：
  - 构建时间优先取 tag 里的 `build-<epoch>`；否则取发布说明里的 `BUILD_TIME: <epoch>`；都没有才用 `published_at` 兜底。
  - 旧式 tag 与 `BuildConfig.COMMIT_TIME` 比较，`release.buildTime > BuildConfig.COMMIT_TIME` 才算新版本。
- `AppUpdater.checkForUpdate` 稳定通道：只认正式版本 `vX.Y.Z`（跳过 draft / prerelease），用 `isNewerStableRelease` 比较版本号；`-SNAPSHOT` 可升级到同版本正式版。
- 正式 tag 统一为 `vX.Y.Z`；附件名 `HentaiWorld-<version>-<versionCode>.apk`（单个通用包，不带 ABI；多包发布时仍需命中 ABI 或 `-universal`）。
- 发布说明里保留三行机器可读信息：`SHA256: <hex>`、`BUILD_TIME: <epoch>`、`COMMIT: <sha>`。
- CI 正式发布（`.github/workflows/releases.yml`）用 `gh api releases/generate-notes` 保留自动说明后追加三行：`SHA256` 取 `release-manifest.json` 中 `-universal.apk` 的 sha256、`BUILD_TIME` 取源提交 epoch（`git show -s --format=%ct`，与 BuildConfig `COMMIT_TIME` 同源）、`COMMIT` 取源提交前 7 位；草稿与最终发布共用同一份 `release-notes.md`。本地 `tools/publish-release.ps1` 用 APK 实际 sha256 与本地 HEAD 生成同样三行。

## 发布流程

```powershell
# 1. 提交代码并保持工作树干净（非 DryRun 有未提交改动会拒绝）
git add -A; git commit -m "..."

# 2. 完整构建正式 Release 产物（构建时带代理环境变量，见 docs/BUILD-ENV.md）
#    产物：app\build\outputs\apk\release\app-universal-release.apk
#    确认已归档/准备好 out\HentaiWorld-<version>-<versionCode>.apk；不要替换 universal 输出包
#    校验 app\build\generated\source\buildConfig\release\com\hippo\ehviewer\BuildConfig.java 与当前 HEAD 对应

# 3. 写发布说明 out\release-notes-<version>.md，末尾带三行机器字段
#    SHA256: <APK 实际 sha256>
#    BUILD_TIME: <构建提交 epoch 秒>
#    COMMIT: <构建提交短哈希>
#    正文只用旧客户端可解析语法：标题/列表/粗体/行内代码/纯文本 URL；不要行首 > 引用或 [文字](URL) 链接

# 4. 推送 main，并确认远端 main 等于本地 HEAD（示例代理 7897，按本机实际）
git -c http.https://github.com.proxy=http://127.0.0.1:7897 push origin main
gh api repos/NanMuFengtai/HentaiWorld/commits/main --jq .sha

# 5. 发布（先只读预检 → 草稿 → 回读 → 公开 → 最终回读）
.\tools\publish-release.ps1 `
  -Apk .\out\HentaiWorld-<version>-<versionCode>.apk `
  -NotesFile .\out\release-notes-<version>.md `
  -Title "HentaiWorld <version> · 摘要"

# 预演/诊断：DryRun 会做本地校验与只读远端校验并打印计划，不创建 tag/Release、不写 GitHub
.\tools\publish-release.ps1 -Apk .\out\HentaiWorld-<version>-<versionCode>.apk -NotesFile .\out\release-notes-<version>.md -DryRun
```

- 脚本本地校验：文件名版本/版本码、Generated BuildConfig 的版本/commit/commit time/applicationId/debug/type/snapshot、当前 HEAD 与提交时间、`aapt2 dump badging` 实际包名/版本、待发 APK 与 `app/build/outputs/apk/release/app-universal-release.apk` SHA256 一致、工作树无未提交改动（DryRun 仅警告）；`aapt2` 自动从 `ANDROID_HOME`/`ANDROID_SDK_ROOT`/PATH 等位置查找，也可用 `-Aapt2` 指定。
- 远端只读校验：目标分支 HEAD 必须等于本地 HEAD；通过分页 Release 列表（`gh api --paginate --slurp repos/<repo>/releases?per_page=100`）按 `tag_name` 精确查找草稿/Release（不使用对草稿不可靠的 `/releases/tags`）；0 条才继续，同 tag 多于 1 条直接拒绝。
- 写入流程：`gh release create --draft --latest=false --target <已核验本地 HEAD SHA>` → 从列表记录本次草稿 release id → 固定 tag 指向本地 HEAD（已存在则必须指向本地 HEAD，409/422 竞争按幂等处理）→ 回读草稿（draft=true、目标、非 prerelease、唯一附件 name/size/digest、tag ref）→ `gh release edit --draft=false --latest` → 最终回读公开态、非草稿非预览、Latest 等于本 tag、tag ref、资产与正文三行。
- 失败处理：发布前失败只清理本次脚本确认创建的草稿（按 release id DELETE，再 GET 确认 404）与本次创建的 tag；release id 缺失/列表查询失败/删除未确认/已公开 Release 都保留现场并报错，不自动删除已公开 Release。发布命令报错或最终回读失败时先确认线上状态，若已公开则只报错提示人工处理。
- 过渡期旧仓 `NanMuFengtai/ehviewer-pro-apk` 冻结在 v1.0.236，脚本保留仅允许 `1.0.236` 的守卫；`-Repo` 可指定旧仓，默认目标新仓 `NanMuFengtai/HentaiWorld`。
- 发布后仍应人工回读 Latest/tag/digest/正文三行，并在 `docs/ACCEPTANCE.md` 记录证据；真实 GitHub 草稿发现/清理与最终回读以每次真实发版为准（1.0.424 首次走新流程）。

## App 侧流程

1. 设置 → 检查更新 → 「检查更新」
2. `GET https://api.github.com/repos/<repo>/releases?per_page=30`（匿名，限流 60 次/小时；新仓正常有发布时只查 1 次，回退旧仓时 2 次）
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
- **匿名限流**：每小时 60 次；新仓优先后通常只消耗 1 次，回退旧仓才 2 次，正常使用（一天查几次）碰不到。
- **过渡期双源**：先查新仓，失败/无发布才回退旧仓；旧仓冻结后按上文移除即可。
