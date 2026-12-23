# Hex AR translation completeness check (Arabic + English only)
# Compares keys and format placeholders between res/values and res/values-ar.
$ErrorActionPreference = 'Stop'
$root = Split-Path -Parent $MyInvocation.MyCommand.Path
$base = Join-Path $root 'android\app\src\main\res\values'
$ar = Join-Path $root 'android\app\src\main\res\values-ar'
$files = @('strings.xml', 'strings_keyboard.xml', 'strings_diagnostics.xml', 'strings_feedback.xml', 'strings_emoji.xml')
$failed = $false

function Get-Placeholders([string]$text) {
    if ($null -eq $text) { return @() }
    $matches = [regex]::Matches($text, '%(?:\d+\$)?(?:\d+\.\d+f|\d+d|[sd])|%%')
    return @($matches | ForEach-Object { $_.Value } | Sort-Object -Unique)
}

function Read-PluralMap([string]$path) {
    [xml]$doc = Get-Content $path -Raw -Encoding UTF8
    $map = @{}
    foreach ($n in $doc.resources.ChildNodes) {
        if ($n.NodeType -ne [System.Xml.XmlNodeType]::Element -or $n.LocalName -ne 'plurals') { continue }
        $key = $n.GetAttribute('name')
        if (-not $key) { continue }
        $items = @{}
        foreach ($it in $n.SelectNodes('item')) { $items[$it.GetAttribute('quantity')] = $it.InnerText }
        $map[$key] = $items
    }
    return $map
}

function Read-ResourceMap([string]$path) {
    [xml]$doc = Get-Content $path -Raw -Encoding UTF8
    $map = @{}
    foreach ($n in $doc.resources.ChildNodes) {
        if ($n.NodeType -ne [System.Xml.XmlNodeType]::Element) { continue }
        $key = $n.GetAttribute('name')
        if (-not $key) { continue }
        if ($n.LocalName -eq 'string') {
            $map[$key] = $n.InnerText
        } elseif ($n.LocalName -eq 'plurals') {
            $items = @($n.SelectNodes('item') | ForEach-Object { $_.InnerText })
            $map[$key] = ($items -join ' | ')
        }
    }
    return $map
}

foreach ($name in $files) {
    $basePath = Join-Path $base $name
    $arPath = Join-Path $ar $name
    if (-not (Test-Path $basePath)) { Write-Host "SKIP (no base): $name" -ForegroundColor Yellow; continue }
    if (-not (Test-Path $arPath)) { Write-Host "MISSING FILE: values-ar\$name" -ForegroundColor Red; $failed = $true; continue }

    $b = Read-ResourceMap $basePath
    $a = Read-ResourceMap $arPath

    $missing = @($b.Keys | Where-Object { -not $a.ContainsKey($_) } | Sort-Object)
    $extra = @($a.Keys | Where-Object { -not $b.ContainsKey($_) } | Sort-Object)
    $placeholderMismatch = @()
    foreach ($key in $b.Keys) {
        if (-not $a.ContainsKey($key)) { continue }
        $bp = Get-Placeholders $b[$key]
        $ap = Get-Placeholders $a[$key]
        if (($bp -join ',') -ne ($ap -join ',')) {
            $placeholderMismatch += "$key  [en: $($bp -join ' ') | ar: $($ap -join ' ')]"
        }
    }

    # Arabic needs all six Android plural quantities, each keeping every placeholder of the English plural.
    $pluralProblems = @()
    $bp = Read-PluralMap $basePath
    $ap = Read-PluralMap $arPath
    $arabicQuantities = @('zero', 'one', 'two', 'few', 'many', 'other')
    foreach ($key in ($bp.Keys | Sort-Object)) {
        if (-not $ap.ContainsKey($key)) { continue }
        $needed = @()
        foreach ($q in $bp[$key].Keys) { $needed += Get-Placeholders $bp[$key][$q] }
        $needed = @($needed | Sort-Object -Unique)
        foreach ($q in $arabicQuantities) {
            if (-not $ap[$key].ContainsKey($q) -or [string]::IsNullOrWhiteSpace($ap[$key][$q])) {
                $pluralProblems += "$key missing quantity '$q'"
                continue
            }
            $have = Get-Placeholders $ap[$key][$q]
            $missingPh = @($needed | Where-Object { $have -notcontains $_ })
            if ($missingPh.Count) { $pluralProblems += "$key [$q] missing placeholders: $($missingPh -join ' ')" }
        }
    }

    if ($missing.Count -eq 0 -and $extra.Count -eq 0 -and $placeholderMismatch.Count -eq 0 -and $pluralProblems.Count -eq 0) {
        Write-Host "OK: $name ($($b.Count) keys)" -ForegroundColor Green
    } else {
        $failed = $true
        Write-Host "CHECK FAILED: $name" -ForegroundColor Red
        if ($missing.Count) { Write-Host "  Missing Arabic ($($missing.Count)): $($missing -join ', ')" }
        if ($extra.Count) { Write-Host "  Extra Arabic ($($extra.Count)): $($extra -join ', ')" }
        if ($placeholderMismatch.Count) {
            Write-Host "  Placeholder mismatch ($($placeholderMismatch.Count)):"
            $placeholderMismatch | ForEach-Object { Write-Host "    $_" }
        }
        if ($pluralProblems.Count) {
            Write-Host "  Plural problems ($($pluralProblems.Count)):"
            $pluralProblems | ForEach-Object { Write-Host "    $_" }
        }
    }
}

if ($failed) { exit 1 } else { Write-Host 'All Arabic translations are complete.' -ForegroundColor Green; exit 0 }
