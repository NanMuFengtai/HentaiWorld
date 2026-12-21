#requires -Version 5.1
<#
  发布正式包到 GitHub Release（供 App 检查更新与自更新使用）。

  现行流程（安全加固后）：
    .\tools\publish-release.ps1 -NotesFile out\release-notes-1.0.342.md
    .\tools\publish-release.ps1 -Notes "评论分批加载 / N 站标签样式"
    .\tools\publish-release.ps1 -NotesFile ... -DryRun

  约定：
  - tag 为 vX.Y.Z，附件为 out\HentaiWorld-X.Y.Z-<versionCode>.apk（单个通用包）；
  - 发布前必须完整构建正式 Release 产物：
      app\build\generated\source\buildConfig\release\com\hippo\ehviewer\BuildConfig.java
      app\build\outputs\apk\release\app-universal-release.apk
    两者必须与当前 HEAD、文件名版本/versionCode 及待发布 APK 完全对应；
  - 本地校验（APK 实际版本、BuildConfig、Git HEAD、归档包与构建输出哈希、工作树）
    与只读远端校验（远端 TargetBranch HEAD、tag/Release 不存在）全部通过后才会写 GitHub；
  - 远端已有草稿/Release 只能用分页 Release 列表按 tag_name 精确发现（/releases/tags 对
    尚未建 tag 的草稿不可靠）；同 tag 多于一个 Release 时拒绝继续；
  - 先创建草稿 Release（目标本地 HEAD、不设 Latest），记录列表返回的 release id，再把
    tag 固定到本地 HEAD（若 GitHub 草稿阶段已自动建 tag 或并发方已建则校验其指向本地 HEAD），
    回读草稿（draft=true、资产
    name/size/digest、tag ref 指向本地 HEAD）通过后才用 --draft=false --latest 发布，
    最后回读公开发布态、tag、Latest、唯一附件和正文三行；
  - 发布前（草稿阶段）失败只清理本次脚本创建的草稿与 tag，不会触碰已有 tag/Release；
    发布命令报错或最终回读失败时会先确认线上是否已公开，绝不自动删除已公开 Release；
  - 正文保留人工说明，末尾追加机器可读三行：
      SHA256: <通用 APK 的 sha256>
      BUILD_TIME: <构建提交时间 epoch 秒>
      COMMIT: <构建提交短哈希>
  - 工作树有未提交改动时非 DryRun 拒绝；DryRun 只警告、只执行只读远端校验并打印计划，
    不创建 tag/Release、不发布；
  - 需要 gh 已登录且有目标仓库写权限；aapt2 自动从 ANDROID_HOME/ANDROID_SDK_ROOT/PATH 等
    位置查找，也可用 -Aapt2 指定；不得只看文件名。
#>
param(
    [string]$Notes = "",
    [string]$NotesFile = "",
    [string]$Repo = "NanMuFengtai/HentaiWorld",
    [string]$Apk = "",
    [string]$Title = "",
    [string]$TargetBranch = "main",
    [string]$Aapt2 = "",
    [switch]$DryRun
)

$ErrorActionPreference = 'Stop'
try {
    [Console]::OutputEncoding = New-Object System.Text.UTF8Encoding($false)
} catch {
    # 某些宿主没有控制台；读取 JSON 的机器字段都是 ASCII，不影响校验。
}
$root = Split-Path -Parent $PSScriptRoot
$legacyRepo = "NanMuFengtai/ehviewer-pro-apk"
$expectedPackage = "com.nmft.hentaiworld.app"
$verified = New-Object System.Collections.Generic.List[string]

function Add-Verified([string]$Message) {
    $script:verified.Add($Message)
}

function Invoke-Gh {
    param([string[]]$Arguments)
    # PowerShell 5.1 下把原生命令 stderr 重定向成 2>&1 会生成 ErrorRecord；
    # 临时放宽 EAP 才能读到退出码并自行判断 404/错误，不能在正常 404 查询时直接抛错。
    $oldEap = $ErrorActionPreference
    $ErrorActionPreference = 'Continue'
    try {
        $output = & gh @Arguments 2>&1
        $code = $LASTEXITCODE
    } finally {
        $ErrorActionPreference = $oldEap
    }
    $lines = @($output | ForEach-Object {
        if ($_ -is [System.Management.Automation.ErrorRecord]) { $_.ToString() } else { "$_" }
    })
    return [pscustomobject]@{
        ExitCode = $code
        Text     = ($lines -join "`n")
    }
}

function Invoke-GhText {
    param([string[]]$Arguments)
    $r = Invoke-Gh -Arguments $Arguments
    if ($r.ExitCode -ne 0) {
        throw "gh $($Arguments -join ' ') 失败（exit $($r.ExitCode)）：$($r.Text)"
    }
    return $r.Text
}

function Convert-GhJson {
    param([string]$Text, [string]$What)
    if ([string]::IsNullOrWhiteSpace($Text)) {
        throw "GitHub 返回为空（$What）"
    }
    try {
        return ($Text | ConvertFrom-Json)
    } catch {
        throw "解析 GitHub 响应失败（$What）：$($_.Exception.Message)"
    }
}

function Test-Gh404([string]$Text) {
    return ($Text -match 'HTTP 404|\(404\)|Not Found')
}

function Get-ReleaseByTag {
    param([string]$Tag)
    # /releases/tags/{tag} 只可靠发现已发布 Release：草稿不创建 Git tag，未建 tag 前会 404。
    # 与 .github/workflows/releases.yml 一致：翻完整 Release 列表（含草稿）按 tag_name 精确过滤。
    $r = Invoke-Gh -Arguments @('api', '--paginate', '--slurp', "repos/$Repo/releases?per_page=100")
    if ($r.ExitCode -ne 0) {
        throw "查询远端 Release 列表失败（exit $($r.ExitCode)）：$($r.Text)"
    }
    if ([string]::IsNullOrWhiteSpace($r.Text)) {
        throw "查询远端 Release 列表返回为空（$Repo）"
    }
    try {
        $parsed = $r.Text | ConvertFrom-Json
    } catch {
        throw "解析远端 Release 列表失败（$Repo）：$($_.Exception.Message)"
    }
    $matchedReleases = New-Object System.Collections.Generic.List[object]
    foreach ($entry in @($parsed)) {
        if ($null -eq $entry) { continue }
        # `--slurp` 把各页数组再包进一个数组；也兼容直接返回 Release 数组的测试/旧形态。
        foreach ($rel in @($entry)) {
            if ($null -eq $rel) { continue }
            if ([string]$rel.tag_name -ceq $Tag) { $matchedReleases.Add($rel) }
        }
    }
    if ($matchedReleases.Count -gt 1) {
        throw "远端有 $($matchedReleases.Count) 个 Release 共用 tag $Tag，无法确定草稿/发布状态；拒绝继续：$Repo"
    }
    if ($matchedReleases.Count -eq 1) {
        return $matchedReleases[0]
    }
    return $null
}

function Get-TagRefObject {
    param([string]$Tag)
    $escaped = [uri]::EscapeDataString($Tag)
    $r = Invoke-Gh -Arguments @('api', "repos/$Repo/git/ref/tags/$escaped")
    if ($r.ExitCode -eq 0) {
        return (Convert-GhJson -Text $r.Text -What "git/ref/tags/$Tag")
    }
    if (Test-Gh404 $r.Text) { return $null }
    throw "查询远端 tag ref $Tag 失败（exit $($r.ExitCode)）：$($r.Text)"
}

function Get-TagCommitSha {
    param([string]$Tag)
    $ref = Get-TagRefObject -Tag $Tag
    if ($null -eq $ref) { throw "远端找不到 tag ref：refs/tags/$Tag" }
    if ($null -eq $ref.object -or [string]::IsNullOrWhiteSpace([string]$ref.object.sha)) {
        throw "tag ref 响应缺少 object.sha：refs/tags/$Tag"
    }
    $sha = [string]$ref.object.sha
    if ([string]$ref.object.type -eq 'tag') {
        $tagObj = Convert-GhJson -Text (Invoke-GhText -Arguments @('api', "repos/$Repo/git/tags/$sha")) -What "git/tags/$sha"
        if ($null -eq $tagObj.object -or [string]::IsNullOrWhiteSpace([string]$tagObj.object.sha)) {
            throw "annotated tag 响应缺少 object.sha：$Tag"
        }
        $sha = [string]$tagObj.object.sha
    }
    return $sha.Trim().ToLowerInvariant()
}

function Assert-ReleaseAssets {
    param($Release, [string]$What)
    $assets = @($Release.assets)
    if ($assets.Count -ne 1) {
        throw "$What：线上资产数量应为 1，实际 $($assets.Count)"
    }
    $asset = $assets[0]
    if ([string]$asset.name -ne $apkName) {
        throw "$What：线上附件名 $($asset.name) 与本地 $apkName 不一致"
    }
    if ([long]$asset.size -ne $apkItem.Length) {
        throw "$What：线上附件大小 $($asset.size) 与本地 $($apkItem.Length) 不一致"
    }
    $expectedDigest = "sha256:$sha"
    if ([string]$asset.digest -ne $expectedDigest) {
        throw "$What：线上附件摘要 $($asset.digest) 与本地 $expectedDigest 不一致"
    }
    if ($null -ne $asset.state -and [string]$asset.state -ne 'uploaded') {
        throw "$What：线上附件状态不是 uploaded（$($asset.state)）"
    }
    return $asset
}

function Get-GitValue {
    param([string[]]$Arguments)
    $oldEap = $ErrorActionPreference
    $ErrorActionPreference = 'Continue'
    try {
        $output = & git -C $root @Arguments 2>&1
        $code = $LASTEXITCODE
    } finally {
        $ErrorActionPreference = $oldEap
    }
    $text = (@($output | ForEach-Object { "$_" }) -join "`n").Trim()
    if ($code -ne 0) {
        throw "git $($Arguments -join ' ') 失败（exit $code）：$text"
    }
    return $text
}

function Find-Aapt2Path {
    if (-not [string]::IsNullOrWhiteSpace($Aapt2)) {
        if (-not (Test-Path -LiteralPath $Aapt2)) {
            throw "指定的 -Aapt2 不存在：$Aapt2"
        }
        return (Resolve-Path -LiteralPath $Aapt2).Path
    }
    $sdkCandidates = @(
        $env:ANDROID_HOME,
        $env:ANDROID_SDK_ROOT,
        'D:\dev\android-toolchain\sdk'
    )
    if (-not [string]::IsNullOrWhiteSpace($env:LOCALAPPDATA)) {
        $sdkCandidates += (Join-Path $env:LOCALAPPDATA 'Android\Sdk')
    }
    $sdkCandidates = $sdkCandidates |
        Where-Object { -not [string]::IsNullOrWhiteSpace($_) -and (Test-Path -LiteralPath $_) } |
        Select-Object -Unique
    foreach ($sdk in $sdkCandidates) {
        $bt = Join-Path $sdk 'build-tools'
        if (Test-Path -LiteralPath $bt) {
            $candidates = Get-ChildItem -LiteralPath $bt -Directory -ErrorAction SilentlyContinue |
                Sort-Object Name -Descending |
                ForEach-Object { Join-Path $_.FullName 'aapt2.exe' } |
                Where-Object { Test-Path -LiteralPath $_ } |
                Select-Object -First 1
            if ($candidates) { return $candidates }
        }
    }
    $cmd = Get-Command aapt2 -ErrorAction SilentlyContinue | Select-Object -First 1
    if ($cmd) { return $cmd.Source }
    throw "找不到 Android SDK 的 aapt2；请先安装 build-tools，或设置 ANDROID_HOME/ANDROID_SDK_ROOT，或用 -Aapt2 指定 aapt2(.exe) 路径。"
}

# ---------------- 参数与本地静态校验 ----------------

$Repo = $Repo.Trim()
if ($Repo -notmatch '^[^/\s]+/[^/\s]+$') {
    throw "Repo 格式应为 owner/repo：$Repo"
}
if ([string]::IsNullOrWhiteSpace($TargetBranch)) { throw "TargetBranch 不能为空" }
if ($null -eq (Get-Command git -ErrorAction SilentlyContinue)) { throw "找不到 git" }
if ($null -eq (Get-Command gh -ErrorAction SilentlyContinue)) { throw "找不到 gh（GitHub CLI），请先安装并登录" }

if ([string]::IsNullOrWhiteSpace($Apk)) {
    $outDir = Join-Path $root 'out'
    $candidate = Get-ChildItem $outDir -Filter 'HentaiWorld-*-*.apk' -ErrorAction SilentlyContinue |
        Where-Object { $_.Name -match '^HentaiWorld-\d+\.\d+\.\d+-\d+\.apk$' } |
        Sort-Object LastWriteTime -Descending |
        Select-Object -First 1
    if (-not $candidate) {
        throw "找不到正式候选包：out\HentaiWorld-<版本>-<versionCode>.apk"
    }
    $Apk = $candidate.FullName
} elseif (-not [IO.Path]::IsPathRooted($Apk) -and -not (Test-Path -LiteralPath $Apk) -and (Test-Path -LiteralPath (Join-Path $root $Apk))) {
    $Apk = Join-Path $root $Apk
}
if (-not (Test-Path -LiteralPath $Apk)) { throw "找不到 APK：$Apk" }
$apkItem = Get-Item -LiteralPath $Apk
if ($apkItem.Length -le 0) { throw "APK 为空文件：$Apk" }
$apkName = $apkItem.Name
$match = [regex]::Match($apkName, '^HentaiWorld-([0-9]+\.[0-9]+\.[0-9]+)-([0-9]+)\.apk$')
if (-not $match.Success) {
    throw "APK 文件名必须是 HentaiWorld-<版本>-<versionCode>.apk（单个通用包）：$apkName"
}
$version = $match.Groups[1].Value
$versionCodeText = $match.Groups[2].Value
$versionCode = [long]$versionCodeText
$tag = "v$version"
if ([string]::IsNullOrWhiteSpace($Title)) { $Title = "HentaiWorld $version ($versionCodeText)" }

if ($Repo -ieq $legacyRepo -and $version -ne "1.0.236") {
    throw "旧仓 $legacyRepo 已冻结在 v1.0.236，不再发布新版本：$tag"
}

$dirty = Get-GitValue -Arguments @('status', '--porcelain')
if ($dirty) {
    if (-not $DryRun) {
        throw "工作树有未提交改动；请先提交再发布，确保包与 tag/BuildConfig 对应。"
    }
    Write-Warning "工作树有未提交改动（DryRun 仅预览）。"
}
$branch = Get-GitValue -Arguments @('branch', '--show-current')
if ($branch -ne $TargetBranch) {
    Write-Warning "当前分支是 $branch，发布目标为 $TargetBranch；请确认源提交已合入并推送。"
}
$localHead = (Get-GitValue -Arguments @('rev-parse', 'HEAD')).ToLowerInvariant()
if ($localHead -notmatch '^[0-9a-f]{7,64}$') { throw "取不到本地 HEAD 提交：$localHead" }
$commitShort = (Get-GitValue -Arguments @('rev-parse', '--short=7', 'HEAD')).ToLowerInvariant()
if ($commitShort.Length -ne 7 -or -not $localHead.StartsWith($commitShort)) {
    throw "取不到与 HEAD 一致的 7 位短提交：$commitShort"
}
$buildTime = Get-GitValue -Arguments @('log', '-1', '--format=%ct')
if ($buildTime -notmatch '^[0-9]+$') { throw "取不到构建时间：$buildTime" }
Add-Verified "Git HEAD：$localHead（短 $commitShort），BUILD_TIME=$buildTime"

# ---------------- BuildConfig / 路径 / 版本校验 ----------------

$buildConfigRel = 'app\build\generated\source\buildConfig\release\com\hippo\ehviewer\BuildConfig.java'
$buildConfigPath = Join-Path $root $buildConfigRel
if (-not (Test-Path -LiteralPath $buildConfigPath)) {
    throw "找不到 release 构建的 BuildConfig：$buildConfigRel 。请先用正式 Release 配置完成构建（生成 BuildConfig 与 app\build\outputs\apk\release\app-universal-release.apk）后再发布。"
}
$buildConfigText = [IO.File]::ReadAllText($buildConfigPath, [Text.Encoding]::UTF8)

function Get-BuildConfigRaw([string]$Name) {
    $pattern = '(?m)^\s*public static final (?:String|int|long|boolean) ' + [regex]::Escape($Name) + '\s*=\s*(.+?);\s*$'
    $m = [regex]::Match($script:buildConfigText, $pattern)
    if (-not $m.Success) { throw "BuildConfig 缺少字段 $Name（$buildConfigRel）" }
    return $m.Groups[1].Value.Trim()
}
function Get-BuildConfigString([string]$Name) {
    $raw = Get-BuildConfigRaw $Name
    $m = [regex]::Match($raw, '^"(.*)"$')
    if (-not $m.Success) { throw "BuildConfig 字段 $Name 不是字符串：$raw" }
    return $m.Groups[1].Value
}
function Get-BuildConfigNumber([string]$Name) {
    $raw = (Get-BuildConfigRaw $Name) -replace 'L$', ''
    if ($raw -notmatch '^[0-9]+$') { throw "BuildConfig 字段 $Name 不是非负整数：$raw" }
    return [long]$raw
}
function Get-BuildConfigBool([string]$Name) {
    $raw = Get-BuildConfigRaw $Name
    if ($raw -eq 'true') { return $true }
    if ($raw -eq 'false') { return $false }
    throw "BuildConfig 字段 $Name 不是布尔值：$raw"
}

$bcVersionName = Get-BuildConfigString 'VERSION_NAME'
$bcRawVersionName = Get-BuildConfigString 'RAW_VERSION_NAME'
$bcVersionCode = Get-BuildConfigNumber 'VERSION_CODE'
$bcCommitSha = Get-BuildConfigString 'COMMIT_SHA'
$bcCommitTime = Get-BuildConfigNumber 'COMMIT_TIME'
$bcSnapshot = Get-BuildConfigBool 'SNAPSHOT'
$bcDebug = Get-BuildConfigBool 'DEBUG'
$bcBuildType = Get-BuildConfigString 'BUILD_TYPE'
$bcAppId = Get-BuildConfigString 'APPLICATION_ID'

if ($bcVersionName -ne $version) { throw "BuildConfig VERSION_NAME=$bcVersionName 与 APK 文件名版本 $version 不一致" }
if ($bcRawVersionName -ne $version) { throw "BuildConfig RAW_VERSION_NAME=$bcRawVersionName 与 APK 文件名版本 $version 不一致" }
if ($bcVersionCode -ne $versionCode) { throw "BuildConfig VERSION_CODE=$bcVersionCode 与 APK 文件名 versionCode $versionCode 不一致" }
if ($bcCommitSha -ine $commitShort) { throw "BuildConfig COMMIT_SHA=$bcCommitSha 与当前 HEAD 短提交 $commitShort 不一致；APK/BuildConfig 不是当前 HEAD 构建产物" }
if ([string]$bcCommitTime -ne $buildTime) { throw "BuildConfig COMMIT_TIME=$bcCommitTime 与当前 HEAD 构建时间 $buildTime 不一致" }
if ($bcSnapshot) { throw "BuildConfig SNAPSHOT=true，不能用快照包发布正式版" }
if ($bcDebug) { throw "BuildConfig DEBUG=true，不能用 Debug 包发布" }
if ($bcBuildType -ne 'release') { throw "BuildConfig BUILD_TYPE=$bcBuildType，必须是 release" }
if ($bcAppId -ne $expectedPackage) { throw "BuildConfig APPLICATION_ID=$bcAppId，必须是 $expectedPackage" }
Add-Verified "BuildConfig：VERSION_NAME=$bcVersionName VERSION_CODE=$bcVersionCode COMMIT_SHA=$bcCommitSha COMMIT_TIME=$bcCommitTime BUILD_TYPE=$bcBuildType"

# ---------------- APK 实际版本 / 归档一致性校验 ----------------

$aapt2Path = Find-Aapt2Path
$oldEap = $ErrorActionPreference
$ErrorActionPreference = 'Continue'
try {
    $aaptOut = & $aapt2Path dump badging $apkItem.FullName 2>&1
    $aaptCode = $LASTEXITCODE
} finally {
    $ErrorActionPreference = $oldEap
}
$aaptText = (@($aaptOut | ForEach-Object { "$_" }) -join "`n")
if ($aaptCode -ne 0) { throw "aapt2 读取 APK 失败（exit $aaptCode）：$aaptText" }
$packageLine = ($aaptText -split "`r?`n" | Where-Object { $_ -like 'package:*' } | Select-Object -First 1)
if (-not $packageLine) { throw "aapt2 输出里没有 package 行：$apkName" }
$pkgMatch = [regex]::Match($packageLine, "name='([^']*)'")
$codeMatch = [regex]::Match($packageLine, "versionCode='([0-9]+)'")
$nameMatch = [regex]::Match($packageLine, "versionName='([^']*)'")
if (-not $pkgMatch.Success -or -not $codeMatch.Success -or -not $nameMatch.Success) {
    throw "无法从 aapt2 读取包名/versionCode/versionName：$packageLine"
}
$actualPackage = $pkgMatch.Groups[1].Value
$actualVersionCode = [long]$codeMatch.Groups[1].Value
$actualVersionName = $nameMatch.Groups[1].Value
if ($actualPackage -ne $expectedPackage) { throw "APK 包名是 $actualPackage，不是 $expectedPackage" }
if ($actualVersionName -ne $version) { throw "APK 实际 versionName=$actualVersionName 与文件名版本 $version 不一致" }
if ($actualVersionCode -ne $versionCode) { throw "APK 实际 versionCode=$actualVersionCode 与文件名 versionCode=$versionCode 不一致" }
Add-Verified "APK（aapt2）：package=$actualPackage versionName=$actualVersionName versionCode=$actualVersionCode"

$universalRel = 'app\build\outputs\apk\release\app-universal-release.apk'
$universalPath = Join-Path $root $universalRel
if (-not (Test-Path -LiteralPath $universalPath)) {
    throw "找不到当前构建的 universal 输出：$universalRel 。请先完整构建正式 Release 产物，再把 app-universal-release.apk 归档为 out\HentaiWorld-<版本>-<versionCode>.apk 后发布。"
}
$sha = (Get-FileHash -LiteralPath $apkItem.FullName -Algorithm SHA256).Hash.ToLowerInvariant()
$universalSha = (Get-FileHash -LiteralPath $universalPath -Algorithm SHA256).Hash.ToLowerInvariant()
if ($universalSha -ne $sha) {
    throw "待发布 APK 与当前构建输出不一致：$apkName sha256=$sha，$universalRel sha256=$universalSha 。请使用本次构建的 app-universal-release.apk 归档后再发布。"
}
Add-Verified "归档 APK 与 $universalRel 一致：sha256=$sha，size=$($apkItem.Length)"

# ---------------- 发布说明 ----------------

$notesText = ""
if (-not [string]::IsNullOrWhiteSpace($NotesFile)) {
    $notesPath = $NotesFile
    if (-not (Test-Path -LiteralPath $notesPath) -and -not [IO.Path]::IsPathRooted($notesPath)) {
        $rootRelative = Join-Path $root $notesPath
        if (Test-Path -LiteralPath $rootRelative) { $notesPath = $rootRelative }
    }
    if (-not (Test-Path -LiteralPath $notesPath)) { throw "找不到发布说明文件：$NotesFile" }
    $notesText = [IO.File]::ReadAllText((Resolve-Path -LiteralPath $notesPath).Path.Trim(), [Text.Encoding]::UTF8)
} elseif (-not [string]::IsNullOrWhiteSpace($Notes)) {
    $notesText = $Notes
}
# NotesFile 可能已经是上次生成的完整正文；剥离旧三行，按本次校验后的构建追加，避免重复。
$cleanNotes = (($notesText -split "`r?`n") | Where-Object { $_ -notmatch '^(SHA256|BUILD_TIME|COMMIT):' }) -join "`n"
$cleanNotes = $cleanNotes.Trim()
$machineLines = "SHA256: $sha`nBUILD_TIME: $buildTime`nCOMMIT: $commitShort"
$body = if ($cleanNotes) { "$cleanNotes`n`n$machineLines`n" } else { "$machineLines`n" }

# ---------------- 远端只读校验（DryRun 也执行） ----------------

$remoteHeadText = Invoke-GhText -Arguments @('api', "repos/$Repo/commits/$([uri]::EscapeDataString($TargetBranch))")
$remoteHead = ([string](Convert-GhJson -Text $remoteHeadText -What "commits/$TargetBranch").sha).Trim().ToLowerInvariant()
if ([string]::IsNullOrWhiteSpace($remoteHead)) { throw "读取远端 $TargetBranch HEAD 为空" }
if ($remoteHead -ne $localHead) {
    throw "远端 $TargetBranch 提交（$remoteHead）与本地 HEAD（$localHead）不一致；请先 push 到 $Repo 的 $TargetBranch 后再发布。"
}
Add-Verified "远端 $TargetBranch HEAD：$remoteHead（与本地 HEAD 一致）"

$existingTagRef = Get-TagRefObject -Tag $tag
if ($null -ne $existingTagRef) {
    throw "远端 tag $tag 已存在（refs/tags/$tag）；不会覆盖或移动已有 tag，请升版本。"
}
Add-Verified "远端 tag $tag 不存在"

$existingRelease = Get-ReleaseByTag -Tag $tag
if ($null -ne $existingRelease) {
    throw "远端已存在 Release $tag（draft=$($existingRelease.draft)）；不会覆盖已有 Release，请升版本或先人工处理草稿。"
}
Add-Verified "远端 Release $tag 不存在"

$outDir = Join-Path $root 'out'
if ($DryRun) {
    $notesOut = Join-Path $env:TEMP "hentaiworld-release-notes-$version.md"
} else {
    if (-not (Test-Path -LiteralPath $outDir)) { New-Item -ItemType Directory -Force -Path $outDir | Out-Null }
    $notesOut = Join-Path $outDir "release-notes-$version.md"
}
[IO.File]::WriteAllText($notesOut, $body, (New-Object Text.UTF8Encoding($false)))

$tagCreateArgs = @('api', '-X', 'POST', "repos/$Repo/git/refs", '-f', "ref=refs/tags/$tag", '-f', "sha=$localHead")
$releaseCreateArgs = @(
    'release', 'create', $tag, $apkItem.FullName,
    '--repo', $Repo,
    '--title', $Title,
    '--notes-file', $notesOut,
    '--target', $localHead,
    '--draft',
    '--latest=false'
)
$publishArgs = @('release', 'edit', $tag, '--repo', $Repo, '--draft=false', '--latest')

if ($DryRun) {
    Write-Host "校验通过（DryRun，只读，不写入 GitHub）：" -ForegroundColor Green
    foreach ($v in $verified) { Write-Host "  - $v" }
    Write-Host "  - notes $notesOut"
    Write-Host ""
    Write-Host "----- release notes -----"
    Write-Host $body.TrimEnd()
    Write-Host "-------------------------"
    Write-Host "将执行的写入步骤（DryRun 均不会执行）："
    $display = $tagCreateArgs | ForEach-Object { if ($_ -match '\s') { '"' + $_ + '"' } else { $_ } }
    Write-Host ("gh " + ($display -join ' '))
    $display = $releaseCreateArgs | ForEach-Object { if ($_ -match '\s') { '"' + $_ + '"' } else { $_ } }
    Write-Host ("gh " + ($display -join ' '))
    Write-Host "  -> 回读草稿：draft=true、tag/target、唯一资产 name/size/digest、tag ref 指向本地 HEAD"
    $display = $publishArgs | ForEach-Object { if ($_ -match '\s') { '"' + $_ + '"' } else { $_ } }
    Write-Host ("gh " + ($display -join ' '))
    Write-Host "  -> 回读公开态：非草稿非预览、Latest=$tag、tag ref、唯一资产、正文三行"
    return
}

# ---------------- 写入阶段：tag -> 草稿 -> 校验 -> 发布 -> 最终回读 ----------------

$phase = 'write-tag'
$tagCreatedByUs = $false
$draftCreatedByUs = $false
$draftId = $null
$published = $false

try {
    # 1) 先建草稿（不带 --latest；草稿不公开、不会成为 Latest）。
    $phase = 'create-draft'
    $createResult = Invoke-Gh -Arguments $releaseCreateArgs
    if ($createResult.ExitCode -ne 0) {
        throw "草稿 Release 创建失败（exit $($createResult.ExitCode)）：$($createResult.Text)"
    }
    $draftCreatedByUs = $true
    $phase = 'locate-draft'
    # 在创建后立刻从分页列表记下本次 Release 的 id：后面即使 tag 创建失败也能按 id 清理并核验。
    $draft = Get-ReleaseByTag -Tag $tag
    if ($null -eq $draft) { throw "草稿创建后在 Release 列表中找不到 $tag" }
    $draftId = ([string]$draft.id).Trim()
    if ([string]::IsNullOrWhiteSpace($draftId)) { throw "草稿 Release 缺少 id：$tag" }
    $phase = 'ensure-tag'

    # 2) 把 tag 固定到已校验的本地 HEAD：GitHub 对草稿可能等发布时才建 tag，
    #    因此这里显式建 ref，确保草稿回读和最终发布时 tag 都指向本地 HEAD。
    $tagCreate = Invoke-Gh -Arguments $tagCreateArgs
    if ($tagCreate.ExitCode -eq 0) {
        $tagCreatedByUs = $true
    } elseif ($tagCreate.Text -match 'already exists|Reference already exists|HTTP 409|HTTP 422') {
        # 兼容 GitHub 在草稿阶段已自动建 tag 的情况：必须是本地 HEAD，否则不接管。
        $refNowCommit = Get-TagCommitSha -Tag $tag
        if ($refNowCommit -ne $localHead) {
            throw "tag $tag 已存在且指向 $refNowCommit，不是本地 HEAD $localHead；拒绝继续发布。"
        }
        $tagCreatedByUs = $true
    } else {
        throw "创建 tag ref $tag 失败（exit $($tagCreate.ExitCode)）：$($tagCreate.Text)"
    }
    $phase = 'draft-readback'

    $draft = Get-ReleaseByTag -Tag $tag
    if ($null -eq $draft) { throw "草稿校验时读不到 Release $tag" }
    if (([string]$draft.id).Trim() -ne $draftId) {
        throw "草稿 Release id 发生变化（$draftId -> $($draft.id)）：$tag"
    }
    if (-not [bool]$draft.draft) { throw "新建 Release 不是草稿态（draft=$($draft.draft)）：$tag" }
    if ([bool]$draft.prerelease) { throw "草稿 Release 被标记为 prerelease：$tag" }
    if ([string]$draft.tag_name -ne $tag) { throw "草稿 tag_name=$($draft.tag_name) 与 $tag 不一致" }
    $draftTarget = ([string]$draft.target_commitish).Trim()
    if ($draftTarget -ine $TargetBranch -and $draftTarget -ine $localHead -and $draftTarget -ine $commitShort) {
        throw "草稿 target_commitish=$draftTarget 与目标分支 $TargetBranch/本地 HEAD $localHead 不一致"
    }
    $null = Assert-ReleaseAssets -Release $draft -What "草稿 Release"
    $draftTagCommit = Get-TagCommitSha -Tag $tag
    if ($draftTagCommit -ne $localHead) {
        throw "草稿阶段 tag ref 指向 $draftTagCommit，不是本地 HEAD $localHead"
    }
    Add-Verified "草稿校验通过：id=$draftId draft=true target=$draftTarget 资产=1 tag->$draftTagCommit"

    # 3) 草稿校验全部通过后才公开发布，并设为 Latest。
    $phase = 'publish'
    $publishResult = Invoke-Gh -Arguments $publishArgs
    if ($publishResult.ExitCode -ne 0) {
        # 发布命令可能报错但线上实际已公开：先查状态，已公开时绝不按草稿清理。
        $state = $null
        try { $state = Get-ReleaseByTag -Tag $tag } catch { }
        if ($null -ne $state -and -not [bool]$state.draft) {
            $published = $true
            throw "发布命令报错（exit $($publishResult.ExitCode)），但线上 Release $tag 已是公开状态（不会自动删除）；请按回读结果人工确认：$($publishResult.Text)"
        }
        throw "发布草稿失败（exit $($publishResult.ExitCode)）：$($publishResult.Text)"
    }
    $phase = 'final-readback'

    # 4) 最终回读：公开态、Latest、tag ref、唯一资产、正文三行。
    $final = Get-ReleaseByTag -Tag $tag
    if ($null -eq $final) { $published = $true; throw "发布后读不到 Release $tag" }
    if ([bool]$final.draft) { throw "发布后 Release 仍是草稿：$tag" }
    if ([bool]$final.prerelease) { throw "发布后 Release 仍是 prerelease：$tag" }
    if ([string]$final.tag_name -ne $tag) { throw "发布后 tag_name=$($final.tag_name) 与 $tag 不一致" }
    $published = $true
    $null = Assert-ReleaseAssets -Release $final -What "公开 Release"
    $finalTagCommit = Get-TagCommitSha -Tag $tag
    if ($finalTagCommit -ne $localHead) {
        throw "公开后 tag ref 指向 $finalTagCommit，不是本地 HEAD $localHead"
    }
    $bodyLines = @(([string]$final.body) -split "`r?`n" | ForEach-Object { $_.TrimEnd() })
    foreach ($line in @("SHA256: $sha", "BUILD_TIME: $buildTime", "COMMIT: $commitShort")) {
        if ($bodyLines -notcontains $line) { throw "公开 Release 正文缺少机器字段：$line" }
    }
    $latestText = Invoke-GhText -Arguments @('api', "repos/$Repo/releases/latest")
    $latest = Convert-GhJson -Text $latestText -What 'releases/latest'
    $latestTag = ([string]$latest.tag_name).Trim()
    if ([string]::IsNullOrWhiteSpace($latestTag)) { throw "线上没有 Latest Release（$Repo）" }
    if ($latestTag -ne $tag) { throw "Release $tag 未成为 Latest（线上 latest=$latestTag）" }

    Write-Host ""
    Write-Host "校验通过：" -ForegroundColor Green
    foreach ($v in $verified) { Write-Host "  - $v" }
    Write-Host "  - 草稿校验通过（draft=true，target=$draftTarget，资产=1，tag ref=$draftTagCommit）"
    Write-Host ""
    Write-Host "已发布：https://github.com/$Repo/releases/tag/$tag" -ForegroundColor Green
    Write-Host "  tag        $tag"
    Write-Host "  commit     $localHead（$commitShort）"
    Write-Host "  APK        $apkName ($($apkItem.Length) bytes)"
    Write-Host "  SHA256     $sha"
    Write-Host "  BUILD_TIME $buildTime"
    Write-Host "  latest     $latestTag"
    Write-Host "  notes      $notesOut"
    Write-Host ""
    Write-Host "手机打开 App → 设置 → 检查更新 即可看到这一版。"
} catch {
    $original = $_
    if (-not $DryRun -and -not $published) {
        # 只清理本次脚本创建的草稿与 tag；已有 tag/Release 不碰；无法确认状态时保留现场。
        $stateLookupOk = $false
        $state = $null
        if ($tagCreatedByUs -or $draftCreatedByUs) {
            try {
                $state = Get-ReleaseByTag -Tag $tag
                $stateLookupOk = $true
            } catch {
                Write-Warning "清理前查询 Release $tag 失败，保留现场：$($_.Exception.Message)"
            }
        }
        if ($stateLookupOk) {
            $blockTagCleanup = $false
            if ($null -ne $state -and -not [bool]$state.draft) {
                $published = $true
                $blockTagCleanup = $true
                Write-Warning "线上 Release $tag 已是非草稿状态，不会自动删除；请人工核对。"
            } elseif ($null -ne $state -and [bool]$state.draft) {
                if (-not $draftCreatedByUs) {
                    $blockTagCleanup = $true
                    Write-Warning "发现草稿 Release $tag，但无法确认由本次脚本创建；不自动删除草稿或 tag，保留现场，请人工核对。"
                } else {
                    $foundId = ([string]$state.id).Trim()
                    if ([string]::IsNullOrWhiteSpace($draftId)) {
                        $blockTagCleanup = $true
                        Write-Warning "未记录到本次创建的草稿 Release id，无法安全自动清理；保留草稿与 tag 现场，请手工处理 $tag。"
                    } elseif ($foundId -ne $draftId) {
                        $blockTagCleanup = $true
                        Write-Warning "远端同 tag 草稿 id=$foundId 与本次记录的 $draftId 不一致；不自动删除，保留现场，请人工核对。"
                    } else {
                        $delRelease = Invoke-Gh -Arguments @('api', '-X', 'DELETE', "repos/$Repo/releases/$draftId")
                        if ($delRelease.ExitCode -eq 0) {
                            $verifyDelete = Invoke-Gh -Arguments @('api', "repos/$Repo/releases/$draftId")
                            if ($verifyDelete.ExitCode -ne 0 -and (Test-Gh404 $verifyDelete.Text)) {
                                Write-Host "已清理并核验本次创建的草稿 Release：id=$draftId tag=$tag" -ForegroundColor Yellow
                                $draftCreatedByUs = $false
                            } else {
                                $blockTagCleanup = $true
                                Write-Warning "草稿删除命令已返回成功，但回读未确认删除（id=$draftId）；保留 tag 现场，请人工核对：$($verifyDelete.Text)"
                            }
                        } else {
                            $blockTagCleanup = $true
                            Write-Warning "清理草稿 Release 失败（id=$draftId）；保留 tag 现场，请手工处理：$($delRelease.Text)"
                        }
                    }
                }
            }
            if ($tagCreatedByUs -and -not $blockTagCleanup) {
                try {
                    $refNow = Get-TagRefObject -Tag $tag
                    if ($null -eq $refNow) {
                        Write-Host "本次创建的 tag ref $tag 已不存在"
                    } else {
                        $refSha = ([string]$refNow.object.sha).Trim().ToLowerInvariant()
                        $refType = [string]$refNow.object.type
                        if ($refType -eq 'tag') {
                            $tagObjNow = Convert-GhJson -Text (Invoke-GhText -Arguments @('api', "repos/$Repo/git/tags/$refSha")) -What "git/tags/$refSha"
                            $refSha = ([string]$tagObjNow.object.sha).Trim().ToLowerInvariant()
                        }
                        if ($refSha -eq $localHead) {
                            $delTag = Invoke-Gh -Arguments @('api', '-X', 'DELETE', "repos/$Repo/git/refs/tags/$tag")
                            if ($delTag.ExitCode -eq 0) {
                                Write-Host "已清理本次创建的 tag：$tag" -ForegroundColor Yellow
                            } else {
                                Write-Warning "清理 tag $tag 失败；请手工处理：$($delTag.Text)"
                            }
                        } else {
                            Write-Warning "tag $tag 当前指向 $refSha（不是本地 HEAD $localHead），不自动删除，请人工核对。"
                        }
                    }
                } catch {
                    Write-Warning "清理 tag $tag 前核对失败，保留现场：$($_.Exception.Message)"
                }
            }
        }
    }
    throw $original
}
