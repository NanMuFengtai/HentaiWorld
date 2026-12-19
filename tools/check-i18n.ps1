#requires -Version 5.1
<#
  校验 core/i18n 四份 strings.xml：
  - XML 可解析、key 无重复；
  - zh-rCN / zh-rTW / zh-rHK 与 base 的 key 集一致；
  - 占位符（%1$s / %1$d / %d / %s / %2$.2f 等，支持 flags/width/precision）的编号、数量一致；含非编号占位符时还要求顺序一致；
  - 来源分类/站名原文 12 项按 base 原文保留（显式清单，不豁免缺 key）。

  用法：
    powershell -ExecutionPolicy Bypass -File tools\check-i18n.ps1
#>
[CmdletBinding()]
param(
    [string]$ResourcesRoot = ''
)

$ErrorActionPreference = 'Stop'
[Console]::OutputEncoding = [Text.UTF8Encoding]::new($false)
if ([string]::IsNullOrWhiteSpace($ResourcesRoot)) {
    $ResourcesRoot = Join-Path $PSScriptRoot '..\core\i18n\src\commonMain\moko-resources'
}

$locales = @('zh-rCN', 'zh-rTW', 'zh-rHK')
$allLocales = @('base') + $locales
$files = [ordered]@{}
foreach ($locale in $allLocales) {
    $files[$locale] = Join-Path $ResourcesRoot (Join-Path $locale 'strings.xml')
}

# 显式原文清单：来源分类/站名原文，不做翻译，只要求与 base 完全一致。
$sourceLiteralKeys = @(
    'site_e', 'site_ex', 'doujinshi', 'manga', 'artist_cg', 'game_cg',
    'western', 'non_h', 'image_set', 'cosplay', 'asian_porn', 'misc'
)

function Get-PlaceholderTokens {
    param([string]$Text)
    $tokens = New-Object System.Collections.Generic.List[string]
    # Java Formatter 占位符：%[argument_index$][flags][width][.precision]conversion
    foreach ($match in [regex]::Matches($Text, '%(?:\d+\$)?[-#+ 0,(<]*\d*(?:\.\d+)?(?:[tT][a-zA-Z]|[bBhHsScCdoxXeEfgGaAn%])')) {
        $tokens.Add($match.Value)
    }
    return $tokens.ToArray()
}

$data = @{}
$failed = $false

Write-Host "[i18n] root: $ResourcesRoot"
foreach ($locale in $allLocales) {
    $path = $files[$locale]
    if (-not (Test-Path -LiteralPath $path)) {
        Write-Host "[i18n] FAIL: missing file $path"
        $failed = $true
        continue
    }
    try {
        [xml]$xml = [IO.File]::ReadAllText($path, [Text.Encoding]::UTF8)
    } catch {
        Write-Host "[i18n] FAIL: invalid XML in $locale ($path): $($_.Exception.Message)"
        $failed = $true
        continue
    }

    $nodeList = $xml.SelectNodes('/resources/string')
    $keyCounts = @{}
    $values = @{}
    $order = New-Object System.Collections.Generic.List[string]
    foreach ($node in $nodeList) {
        $key = [string]$node.GetAttribute('name')
        if ($keyCounts.ContainsKey($key)) {
            $keyCounts[$key] = $keyCounts[$key] + 1
        } else {
            $keyCounts[$key] = 1
            $order.Add($key)
        }
        $values[$key] = $node.InnerText
    }
    $duplicates = @($keyCounts.GetEnumerator() | Where-Object { $_.Value -gt 1 } | Sort-Object Name)
    if ($duplicates.Count -gt 0) {
        $failed = $true
        $dupText = ($duplicates | ForEach-Object { "$($_.Name) x$($_.Value)" }) -join ', '
        Write-Host "[i18n] FAIL: duplicate key(s) in ${locale}: $dupText"
    }
    $data[$locale] = @{
        Values   = $values
        Order    = $order.ToArray()
        KeyCount = $nodeList.Count
    }
    Write-Host "[i18n] ${locale}: XML OK, keys=$($nodeList.Count), duplicate=$($duplicates.Count)"
}

if ($failed) {
    Write-Host '[i18n] FAIL: resource files are not valid.'
    exit 1
}

$baseValues = $data['base'].Values
$baseOrder = $data['base'].Order
$placeholderChecks = 0
$placeholderFailures = 0
$literalFailures = 0

foreach ($locale in $locales) {
    $values = $data[$locale].Values
    $langOrder = $data[$locale].Order
    $missing = @($baseOrder | Where-Object { -not $values.ContainsKey($_) })
    $extra = @($langOrder | Where-Object { -not $baseValues.ContainsKey($_) })

    $mismatchDetails = New-Object System.Collections.Generic.List[string]
    foreach ($key in $baseOrder) {
        if (-not $values.ContainsKey($key)) {
            continue
        }
        $placeholderChecks++
        $baseTokens = @(Get-PlaceholderTokens $baseValues[$key])
        $langTokens = @(Get-PlaceholderTokens $values[$key])

        $baseSorted = @($baseTokens | Sort-Object)
        $langSorted = @($langTokens | Sort-Object)
        $bad = ($baseSorted -join '|') -ne ($langSorted -join '|')

        # 有非编号占位符（%s/%d 等）时，顺序会影响实参；要求字面顺序也一致。
        if (-not $bad) {
            $hasUnnumbered = @($baseTokens | Where-Object { $_ -notmatch '^%\d+\$' -and $_ -ne '%%' }).Count -gt 0
            if ($hasUnnumbered -and (($baseTokens -join '|') -ne ($langTokens -join '|'))) {
                $bad = $true
            }
        }
        if ($bad) {
            $placeholderFailures++
            $mismatchDetails.Add(("{0} [base: {1}; {2}: {3}]" -f $key, ($baseTokens -join ' '), $locale, ($langTokens -join ' ')))
        }
    }

    $literalBad = New-Object System.Collections.Generic.List[string]
    foreach ($key in $sourceLiteralKeys) {
        if (-not $baseValues.ContainsKey($key)) {
            $literalBad.Add("$key (missing in base)")
        } elseif (-not $values.ContainsKey($key)) {
            $literalBad.Add("$key (missing in $locale)")
        } elseif ($baseValues[$key] -cne $values[$key]) {
            $literalBad.Add("$key (base='$($baseValues[$key])', $locale='$($values[$key])')")
        }
    }
    $literalFailures += $literalBad.Count

    Write-Host ("[i18n] ${locale}: keys=$($data[$locale].KeyCount), missing=$($missing.Count), extra=$($extra.Count), placeholderMismatch=$($mismatchDetails.Count)")
    if ($missing.Count -gt 0) {
        Write-Host ("[i18n]   missing: " + (($missing | Select-Object -First 30) -join ', ') + $(if ($missing.Count -gt 30) { ' ...' } else { '' }))
    }
    if ($extra.Count -gt 0) {
        Write-Host ("[i18n]   extra: " + (($extra | Select-Object -First 30) -join ', ') + $(if ($extra.Count -gt 30) { ' ...' } else { '' }))
    }
    foreach ($detail in ($mismatchDetails | Select-Object -First 20)) {
        Write-Host "[i18n]   placeholder: $detail"
    }
    foreach ($detail in $literalBad) {
        Write-Host "[i18n]   source literal: $detail"
    }

    if ($missing.Count -gt 0 -or $extra.Count -gt 0 -or $mismatchDetails.Count -gt 0 -or $literalBad.Count -gt 0) {
        $failed = $true
    }
}

Write-Host ("[i18n] source literal list (12 items, values must equal base): " + ($sourceLiteralKeys -join ', '))
Write-Host "[i18n] placeholder checks: $placeholderChecks, mismatches: $placeholderFailures; source literal mismatches: $literalFailures"

if ($failed) {
    Write-Host '[i18n] FAIL'
    exit 1
}

Write-Host '[i18n] PASS: all locales have the same key set, valid XML, consistent placeholders, and expected source literals.'
exit 0
