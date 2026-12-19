#requires -Version 5.1
<#
  发布正式包到 GitHub Release（供 App 检查更新与自更新使用）。

  当前流程（与 1.0.342 起的正式发布一致）：
    .\tools\publish-release.ps1 -NotesFile out\release-notes-1.0.342.md
    .\tools\publish-release.ps1 -Notes "评论分批加载 / N 站标签样式"
    .\tools\publish-release.ps1 -NotesFile ... -DryRun   # 只打印正文和命令，不触碰 GitHub

  约定：
  - tag 为 vX.Y.Z，附件为 out\HentaiWorld-X.Y.Z-<versionCode>.apk（单个通用包）；
  - 发布目标为 main，并设为 Latest；
  - 正文保留人工说明，末尾追加机器可读三行：
      SHA256: <通用 APK 的 sha256>
      BUILD_TIME: <构建提交时间 epoch 秒>
      COMMIT: <构建提交短哈希>
  - 不覆盖已发布的 Release；需要重新发布时先升版本。
#>
param(
    [string]$Notes = "",
    [string]$NotesFile = "",
    [string]$Repo = "NanMuFengtai/HentaiWorld",
    [string]$Apk = "",
    [string]$Title = "",
    [string]$TargetBranch = "main",
    [switch]$DryRun
)

$ErrorActionPreference = 'Stop'
$root = Split-Path -Parent $PSScriptRoot
$legacyRepo = "NanMuFengtai/ehviewer-pro-apk"
$apkName = $null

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
}
if (-not (Test-Path -LiteralPath $Apk)) { throw "找不到 APK：$Apk" }
$apkItem = Get-Item -LiteralPath $Apk
$apkName = $apkItem.Name
$match = [regex]::Match($apkName, '^HentaiWorld-([0-9]+\.[0-9]+\.[0-9]+)-([0-9]+)\.apk$')
if (-not $match.Success) {
    throw "APK 文件名必须是 HentaiWorld-<版本>-<versionCode>.apk（单个通用包）：$apkName"
}
$version = $match.Groups[1].Value
$versionCode = $match.Groups[2].Value
$tag = "v$version"
if ([string]::IsNullOrWhiteSpace($Title)) { $Title = "HentaiWorld $version ($versionCode)" }

if ($Repo -eq $legacyRepo -and $version -ne "1.0.236") {
    throw "旧仓 $legacyRepo 已冻结在 v1.0.236，不再发布新版本：$tag"
}

$dirty = (& git -C $root status --porcelain) -join ''
if ($dirty) {
    if (-not $DryRun) { throw "工作树有未提交改动；请先提交再发布，确保包与 tag/BuildConfig 对应。" }
    Write-Warning "工作树有未提交改动（DryRun 仅预览）。"
}
$branch = (& git -C $root branch --show-current).Trim()
if ($branch -ne $TargetBranch) {
    Write-Warning "当前分支是 $branch，发布目标为 $TargetBranch；请确认源提交已合入并推送。"
}
$buildTime = (& git -C $root log -1 --format=%ct).Trim()
$commitSha = (& git -C $root rev-parse --short=7 HEAD).Trim()
if ($buildTime -notmatch '^[0-9]+$') { throw "取不到构建时间" }
$sha = (Get-FileHash -LiteralPath $Apk -Algorithm SHA256).Hash.ToLower()

$notesText = ""
if (-not [string]::IsNullOrWhiteSpace($NotesFile)) {
    if (-not (Test-Path -LiteralPath $NotesFile)) { throw "找不到发布说明文件：$NotesFile" }
    $notesText = [IO.File]::ReadAllText((Resolve-Path -LiteralPath $NotesFile).Path.Trim(), [Text.Encoding]::UTF8)
} elseif (-not [string]::IsNullOrWhiteSpace($Notes)) {
    $notesText = $Notes
}
# NotesFile 可能已经是上次生成的完整正文；剥离旧三行，按本次构建重新追加，避免重复。
$cleanNotes = (($notesText -split "`r?`n") | Where-Object { $_ -notmatch '^(SHA256|BUILD_TIME|COMMIT):' }) -join "`n"
$cleanNotes = $cleanNotes.Trim()
$machineLines = "SHA256: $sha`nBUILD_TIME: $buildTime`nCOMMIT: $commitSha"
$body = if ($cleanNotes) { "$cleanNotes`n`n$machineLines`n" } else { "$machineLines`n" }

if ($DryRun) {
    $notesOut = Join-Path $env:TEMP "hentaiworld-release-notes-$version.md"
} else {
    $outDir = Join-Path $root 'out'
    if (-not (Test-Path -LiteralPath $outDir)) { New-Item -ItemType Directory -Force -Path $outDir | Out-Null }
    $notesOut = Join-Path $outDir "release-notes-$version.md"
}
[IO.File]::WriteAllText($notesOut, $body, (New-Object Text.UTF8Encoding($false)))

$ghArgs = @(
    'release', 'create', $tag, $Apk,
    '--repo', $Repo,
    '--title', $Title,
    '--notes-file', $notesOut,
    '--target', $TargetBranch,
    '--latest'
)
$sizeMb = [math]::Round($apkItem.Length / 1MB, 2)
if ($DryRun) {
    Write-Host "DryRun：不调用 GitHub。" -ForegroundColor Yellow
    Write-Host "  APK        $($apkItem.FullName)"
    Write-Host "  size       $($apkItem.Length) bytes ($sizeMb MB)"
    Write-Host "  repo       $Repo"
    Write-Host "  tag        $tag"
    Write-Host "  title      $Title"
    Write-Host "  target     $TargetBranch"
    Write-Host "  sha256     $sha"
    Write-Host "  build_time $buildTime"
    Write-Host "  commit     $commitSha"
    Write-Host "  notes      $notesOut"
    Write-Host ""
    Write-Host "----- release notes -----"
    Write-Host $body.TrimEnd()
    Write-Host "-------------------------"
    $display = $ghArgs | ForEach-Object { if ($_ -match '\s') { '"' + $_ + '"' } else { $_ } }
    Write-Host ("gh " + ($display -join ' '))
    return
}

& gh @ghArgs
if ($LASTEXITCODE -ne 0) { throw "gh release create 失败（exit $LASTEXITCODE）" }

$releaseJson = & gh api "repos/$Repo/releases/tags/$tag" | ConvertFrom-Json
if ($LASTEXITCODE -ne 0 -or -not $releaseJson) { throw "回读 Release 失败：$tag" }
if ([bool]$releaseJson.draft -or [bool]$releaseJson.prerelease) {
    throw "线上 Release 不是正式版（draft=$($releaseJson.draft), prerelease=$($releaseJson.prerelease)）"
}
$remoteAsset = @($releaseJson.assets | Where-Object { $_.name -eq $apkName }) | Select-Object -First 1
if (-not $remoteAsset) { throw "线上找不到附件：$apkName" }
if ([string]$remoteAsset.digest -ne "sha256:$sha") {
    throw "线上附件摘要与本地不一致：本地 sha256:$sha，线上 $($remoteAsset.digest)"
}
if ([long]$remoteAsset.size -ne $apkItem.Length) {
    throw "线上附件大小与本地不一致：本地 $($apkItem.Length)，线上 $($remoteAsset.size)"
}
# 当前 gh 版本的 release view 不支持 isLatest 字段（v1.0.370 发布时因此误报退出 1）；
# 改用 REST releases/latest 的 tag_name 与本次 tag 比较，失败/为空/不一致都抛错。
$latestTagRaw = & gh api "repos/$Repo/releases/latest" --jq .tag_name
if ($LASTEXITCODE -ne 0) { throw "回读 Latest Release 失败（exit $LASTEXITCODE）" }
$latestTag = ($latestTagRaw | Out-String).Trim()
if (-not $latestTag) { throw "线上没有 Latest Release（$Repo）" }
if ($latestTag -ne $tag) { throw "Release $tag 未成为 Latest（线上 latest=$latestTag）" }

Write-Host ""
Write-Host "已发布：https://github.com/$Repo/releases/tag/$tag" -ForegroundColor Green
Write-Host "  tag        $tag"
Write-Host "  commit     $commitSha"
Write-Host "  APK        $apkName ($($apkItem.Length) bytes)"
Write-Host "  SHA256     $sha"
Write-Host "  BUILD_TIME $buildTime"
Write-Host "  notes      $notesOut"
Write-Host ""
Write-Host "手机打开 App → 设置 → 检查更新 即可看到这一版。"
