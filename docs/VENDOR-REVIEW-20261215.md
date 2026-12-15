# HentaiWorld 报毒厂商复核材料（本地，未提交、未外传）

> 整理时间：2026-12-16 00:15。状态：**只落在本地仓库 docs/，没有打开任何申诉页面，没有上传 APK、截图或包哈希到任何第三方。**
> 提交前需用户明确同意，并确认提交哪个包（被报的 1.0.176 还是最新候选 1.0.181）以及是否接受第三方留存 APK。

## 1. 用户实机告警原文

**1.0.176 安装界面（12-15 10:58 用户截图，来源 HentaiWorld）**

```text
HentaiWorld
版本：1.0.176 -> 1.0.176
安装来源：HentaiWorld

发现风险
安装该应用存在高风险，请谨慎安装！

风险详情
【高风险】包含病毒：a.gray.BulimiaTGen.h
该应用可能存在风险，为避免您的权益受损，请谨慎确认是否安装使用。

无视风险继续安装
取消更新
```

**1.0.172 安装界面（12-15 08:46 用户截图，来源 HentaiWorld）**：同样显示「发现风险 / 安装该应用存在高风险，请谨慎安装！/【高风险】包含病毒：a.gray.BulimiaTGen.h」，版本为 `1.0.172 -> 1.0.172`。

说明：两次都是应用内自更新下载后交给系统安装器时的提示；1.0.176 那次系统页显示同版，是因为 1.0.176 的检查更新存在「发布时间被当作构建时间」的版本比较 bug（已定位并修复，见 `docs/SECURITY-REVIEW-20261215.md` §5），与报毒无因果关系。

## 2. 已核验的包身份

| 项 | 被报的 1.0.176 | 最新候选 1.0.181 |
|---|---|---|
| 文件 | `HentaiWorld-1.0.176-10176.apk` | `HentaiWorld-1.0.181-10181.apk` |
| 大小 | 13,148,428 字节 | 13,148,428 字节 |
| sha256（universal） | `d458be3f66dceae92bbcb37ce4d0eeccff2c8d0e8ca0d0228f6ade3a82464bdf` | `75fc8b83d6875a3c9f2cafe8cb396b13bd6d9c413f62f438a983ed62ea92da10` |
| 包名 | `com.nmft.hentaiworld.app` | 同左 |
| versionName / versionCode | 1.0.176 / 10176 | 1.0.181 / 10181 |
| minSdk / targetSdk | 26 / 37 | 26 / 37 |
| 应用名 | HentaiWorld | HentaiWorld |
| 签名方案 | V3 | V3 |
| 签名证书 DN | `CN=HentaiWorld, OU=NanMuFengtai, O=HentaiWorld, L=China, C=CN` | 同左 |
| 证书 SHA-256 | `a35077ad51bfde9184dce2a3af5722f3d254d313cfca515a9ee7a9cf9675a7de` | 同左（与 1.0.172 逐条一致） |
| debuggable / testOnly | 无 | 无 |

复核命令（本机跑过，输出与上表一致）：

```powershell
sha256sum out/HentaiWorld-1.0.176-10176.apk out/HentaiWorld-1.0.181-10181.apk
apksigner verify --print-certs out/HentaiWorld-1.0.176-10176.apk
apksigner verify --print-certs out/HentaiWorld-1.0.181-10181.apk
aapt2 dump badging out/HentaiWorld-1.0.176-10176.apk | Select-String "^package:|uses-permission"
```

1.0.181 另有 arm64 包 `eaac37dd1b7d17ae81923bf370bbc2e8b81299c5ee19b311b81e658452708f47`（未上传）。

## 3. 权限清单（1.0.176 与 1.0.181 完全一致，aapt2 dump 比对无差异）

- `android.permission.POST_NOTIFICATIONS` — 通知
- `android.permission.INTERNET` — 网络
- `android.permission.ACCESS_NETWORK_STATE` — 网络状态
- `android.permission.FOREGROUND_SERVICE`、`FOREGROUND_SERVICE_DATA_SYNC` — 下载前台服务
- `android.permission.REQUEST_INSTALL_PACKAGES` — 应用内自更新安装（删除后系统不会建「安装未知应用」开关，自更新失效；现流程先检查授权、未授权跳系统授权页）
- `android.permission.WRITE_EXTERNAL_STORAGE` / `READ_EXTERNAL_STORAGE`（maxSdkVersion=28）— 旧系统写下载目录
- `android.permission.USE_BIOMETRIC`、`USE_FINGERPRINT` — 应用锁
- `android.permission.WAKE_LOCK` — 下载保持唤醒
- `android.permission.RECEIVE_BOOT_COMPLETED` — 自动同步/下载恢复
- `com.nmft.hentaiworld.app.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION` — 系统生成的签名级权限

**没有**：`QUERY_ALL_PACKAGES`、`READ_PHONE_STATE`、`READ_SMS`、`READ_CONTACTS`、`ACCESS_FINE_LOCATION`、`CAMERA`、`RECORD_AUDIO`。

## 4. 代码与依赖差异

- **1.0.172 → 1.0.176**（`git diff --stat 75d94be..ba21600`）：12 个文件（`MainActivity.kt`、`QuickMenu.kt`、`SourcePager.kt`、`GalleryListScreen.kt`、`DownloadsScreen.kt`、`FavoritesScreen.kt`、`HistoryScreen.kt`、`SearchBarScreen.kt`、3 份 strings.xml、设计文档），**无任何 gradle / 依赖文件改动**。
- **1.0.176 → 1.0.181**（`git diff --stat ba21600..e5dcdd0`）：`QuickMenu.kt`、`SourcePager.kt`、`FabLayout.kt`、`Updater.kt`、`UpdateScreen.kt`、`AboutScreen.kt`、`GithubRelease.kt`、两个测试、4 份文档；**无 gradle / 依赖文件改动**，无新依赖、无新权限。
- 自更新加固（1.0.181）：发布说明缺 `SHA256:` 或摘要/大小不符拒装；安装前核包名、versionCode（必须大于当前）、签名证书；关于页/自动检查与设置页检查更新两条路径都接入；同版不再提示更新。

## 5. 实现与验证过的安全措施（只列已核对项）

- `allowBackup=false`、禁明文流量（`network_security_config`）、正式 release 签名（12-10 起）。
- 禁漫账号 cookie 用 AES-GCM + AndroidKeyStore 加密落盘（12-10 设备实测，见 `docs/SECURITY.md` §4）。
- 2026-12-15 仓库侧把 nhentai access/refresh token 从明文 DataStore 迁到 AndroidKeyStore 加密（仓库报告已过 instrument；见当晚汇总）。
- 自更新下载包做大小 + SHA256 双校验、安装前身份三核（1.0.181；见 `docs/SECURITY-REVIEW-20261215.md` §7）。
- 日志不打印 cookie/token/密码（12-10 全量 grep）。

## 6. 未证实项 / 不能下的结论

1. **不能认定是误报**：`a.gray.BulimiaTGen.h` 的家族定义、判定依据我们没有厂商文档或引擎报告；本机没有腾讯引擎，无法在本地复现该告警。
2. **没有多引擎扫描结果**：未上传 VirusTotal / 哈勃 / 腾讯在线查杀，因此没有「N 引擎通过」这类证据。
3. 1.0.172 与 1.0.176 报的是同一个标签名，两版同签名、同权限结构；172→176 只改 UI 代码，但这只能说明「不是新版本新引入的权限/依赖」，不能代替厂商结论。
4. arm64 真机、哔咔登录态未验（无设备 / 无账号）。

## 7. 官方复核渠道（公开入口，均未打开/未提交）

| 渠道 | 地址 | 说明 |
|---|---|---|
| 腾讯手机管家申诉/反馈页 | https://m.qq.com/complaint/ | 网页表单：申诉类型、软件扫描截图、申诉 APK、企业/个人名称、申诉理由；据公开教程通常 1–3 个工作日反馈（需实测） |
| 腾讯安全实验室在线查杀 | https://m.qq.com/security_lab/scans_online.jsp | 可先上传 APK 获取在线查杀/风险诊断结果；上传即第三方可见 |
| VirusTotal 技术申诉 | https://www.virustotal.com/gui/contact-us/technical-support | 多引擎报告与误报联系入口；需把 APK 上传到第三方 |
| 腾讯反病毒实验室邮箱 | 第三方文章提及 `TAVfp@tencent.com` | **未在腾讯官方页面核实**，仅记录备用 |

## 8. 提交话术草稿（只在用户同意后使用，不预设「误报」结论）

> 应用名：HentaiWorld；包名：com.nmft.hentaiworld.app；版本：1.0.176（versionCode 10176）/ 1.0.181（10181）；签名证书 SHA-256：a35077ad…a75de。
> 应用为自研 Android 客户端，无动态加载 dex、无短信/通话/通讯录/应用列表权限；清单权限见上表，`REQUEST_INSTALL_PACKAGES` 仅用于应用内自更新，更新包已做 SHA256、包名、签名与版本号校验。
> 安装时提示【高风险】包含病毒：a.gray.BulimiaTGen.h。请求复核该标签的判定依据并重新检测；如需补充材料（扫描报告、说明文档）请告知。

## 9. 用户需先确认的事

1. 是否同意向腾讯手机管家提交复核（以及用哪个包：被报的 1.0.176 或候选 1.0.181）。
2. 是否同意把 APK / 截图 / 包哈希上传给第三方（VirusTotal、腾讯在线查杀）——上传即第三方留存。
3. 申诉页需要填写个人/企业名称与联系方式，由用户决定填什么。
