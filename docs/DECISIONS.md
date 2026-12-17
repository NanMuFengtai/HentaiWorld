# HentaiWorld 重要决策记录

> 记录影响产品定位、仓库/发布链路、数据格式、技术方向等的决定；没验证到的如实写「未验」。

## 2026-12-17 · 仓库与发布迁移（旧仓 ehviewer-pro-apk → 新仓 HentaiWorld）

**背景**：所有者 12-17 15:39 指示：项目目录改名 `HentaiWorld`（不再叫 `EhViewerPro-main`）；仓库新建 `NanMuFengtai/HentaiWorld` 作为以后发布仓库；过渡期检查更新同时查两个仓库，HentaiWorld 有更新优先，逐步抛弃旧仓。

**决定**

1. 新建公开仓 `NanMuFengtai/HentaiWorld`（默认分支 main），镜像旧仓 `NanMuFengtai/ehviewer-pro-apk` 全部 121 分支 + 32 标签；不 rename / transfer 旧仓，旧仓保留可查。
2. 本地主仓（common dir `D:\dev\EhViewerPro`）远端 origin 指向新仓，旧仓保留为 remote `legacy`；目录 `D:\dev\EhViewerPro-main` 改名 `D:\dev\HentaiWorld`（linked worktree，用 `git worktree repair` 修复）；旧路径临时 junction 在所有现役成员 work_dir 改到新目录后撤掉。
3. 更新检查双源过渡（实现 `8499b8f`）：
   - `Updater.reposForSetting`：默认值 / 新仓值 / 旧仓值 → 同时查两仓；自定义 `owner/repo` → 只查自定义源。
   - 两仓并发；tag 可解析 `vX.Y.Z` 则比版本号，旧式 `build-<ts>` 退比构建时间；同版本优先 HentaiWorld；单仓失败 / 404 / 无 release 跳过；两仓全失败才抛错；取消异常原样上抛。
   - 稳定通道（`AppUpdater`，启动检查/关于页）同套规则且跳过 draft / prerelease；`Updater` / 设置页「检查更新」保留原有预览版可识别语义；CI 快照通道不改。
   - 下载 URL 白名单只允许这两个仓的官方 release 附件（`requirePublicApk(url, Collection)`；协议 / 域名 / 路径 / query / fragment / normalize 校验不放宽）。
   - `Settings.updateRepo` 键名保留（`update_repo`），默认值改为 `NanMuFengtai/HentaiWorld`。
4. 发布：沿用本地正式签名包 + `gh release create vX.Y.Z --notes-file --target main --latest`，附件 `HentaiWorld-<ver>-<code>.apk`，正文必须含 `SHA256:` / `BUILD_TIME:` / `COMMIT:` 三行；质检可发即发 Latest（用户 12-17 09:07 约定）。不启用 CI 自动发布（新仓无 `ANDROID_KEYSTORE_BASE64` secret；`releases.yml` 自动发布正文缺三行的既有问题另治）。
5. 过渡：1.0.236 同时发新仓与旧仓（均 Latest）；之后只发 HentaiWorld，旧仓冻结在 1.0.236。
6. 不变项：包名 `com.nmft.hentaiworld.app`、正式签名（证书 `a35077ad51bfde9184dce2a3af5722f3d254d313cfca515a9ee7a9cf9675a7de`）、版本方案（`8aa9527..HEAD` 提交数 → `1.0.<n>` / `10000+n`）、数据格式不改。

**验证**

- 迁移-03（质检独立强制重跑）：`:app:testDebugUnitTest --rerun-tasks` 588/588 通过、`spotlessCheck` 通过；巡检审查无阻断、可合并。
- `qa-20261206`（质检，x86_64 / Android 14）：官方 1.0.232 重装后覆盖升级 1.0.236 成功；`progress.json` MD5 前后一致，`eh.db` v27 / integrity ok / 94 行 / 逻辑 dump 一致（文件 MD5 变化仅 WAL checkpoint）；冷启动/首页→详情→返回→退出正常，logcat 无 FATAL/ANR；设置→检查更新显示「已是最新版本」（当时新仓 0 release，真实网络回退旧仓 v1.0.232 命中）。
- 发布回读：两仓 `v1.0.236` 均 Latest、tag 指向 `8499b8f`、非草稿非预览、附件 13,197,708 字节、digest 与本地一致、正文三行齐；两仓附件下载重算 sha256 均为 `8175d915…f3436d`。
- 后续实测（12-17 19:46–19:47，质检 `qa-update-path-1.0.236`）：降级装 1.0.236 → 设置→检查更新从新仓取到 1.0.242（旧仓只有 1.0.236，新仓版本更高真实命中）→ 下载 `cache/update/update.apk` 13,214,088 字节 sha256 `046e21fa…b2b5` 一致 → 系统安装器升级为 1.0.242 → `progress.json`/`eh.db` 逻辑数据不变、logcat 无 FATAL/ANR。新仓优先与更新下载安装链路 PASS。
- 仍未验证：arm64 真机；GitHub 限流 403/500/超时；校验失败/断连/未知来源授权页 UI 等异常路径；启动/关于页自动检查通道；全量回归与阅读器深度场景。

**遗留（另行排期）**

- 设置页下载路径未走 `requirePublicApk`（既有，中）。
- `.github/workflows/releases.yml` 正式发布正文不含 `SHA256/BUILD_TIME/COMMIT` 三行（启用 CI 发布前必须补；中）。
- `tools/publish-release.ps1` 仍为旧式 `build-<ts>` / `default.apk` 流程（中）。
- 单仓失败 + 另一仓 404 静默成「无更新」、混合 tag 比较无测试、repo 大小写敏感、docs 小不一致（低）。
