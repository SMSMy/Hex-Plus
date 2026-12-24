# Publishes a Hex+ release: verifies the built APK, generates latest.json with SHA-256, and creates the GitHub Release.
# Usage:
#   .\publish-hex-ar-release.ps1                 # generate latest.json + create GitHub Release & upload APK
#   .\publish-hex-ar-release.ps1 -DryRun         # only regenerate latest.json and print the release command
param(
    [string]$Repo = 'SMSMy/Hex-Plus',
    [string]$Branch = 'main',
    [string]$Notes = '',
    [switch]$DryRun
)
$ErrorActionPreference = 'Stop'
$root = Split-Path -Parent $MyInvocation.MyCommand.Path
$gradleFile = Join-Path $root 'android\app\build.gradle.kts'
$content = Get-Content $gradleFile -Raw -Encoding UTF8
$baseVersion = ([regex]::Match($content, 'versionName\s*=\s*"([^"]+)"')).Groups[1].Value
$code = [int]([regex]::Match($content, 'versionCode\s*=\s*(\d+)')).Groups[1].Value
if (-not $baseVersion -or $code -le 0) { throw 'Could not read versionName/versionCode from android/app/build.gradle.kts' }
$version = "$baseVersion-plus"
$tag = "v$version"
$apkName = "Hex-Plus-$version.apk"
$apkPath = Join-Path $root "dist\$apkName"
if (-not (Test-Path $apkPath)) { throw "Missing APK: $apkPath (run .\build-hex-ar.ps1 first)" }

$item = Get-Item $apkPath
$sha256 = (Get-FileHash $apkPath -Algorithm SHA256).Hash.ToLowerInvariant()
$url = "https://github.com/$Repo/releases/download/$tag/$apkName"
$published = (Get-Date).ToUniversalTime().ToString("yyyy-MM-ddTHH:mm:ssZ")
$noteList = @(
    "Hex+ $version (build $code)",
    "تحديث مباشر داخل التطبيق وعبر زر صغير في شريط الكيبورد (تنزيل + تحقق SHA-256 + تثبيت بنقرة)",
    "SHA-256: $sha256"
)

$latest = [ordered]@{
    versionCode = $code
    versionName = $version
    version     = $version
    minSdk      = 31
    published   = $published
    notes       = $noteList
    apk         = [ordered]@{
        url    = $url
        size   = [long]$item.Length
        sha256 = $sha256
    }
} | ConvertTo-Json -Depth 5
Set-Content -Path (Join-Path $root 'latest.json') -Value $latest -Encoding UTF8
Write-Host "Wrote latest.json (version=$version, code=$code, size=$($item.Length), sha256=$sha256)"

if ($DryRun) {
    Write-Host "DryRun: run 'gh release create $tag $apkPath --repo $Repo --target $Branch' after pushing latest.json."
    exit 0
}

$releaseNotes = if ($Notes) { $Notes } else {
    @"
## Hex+ $version (build $code)

- Direct in-app updates (HTTPS + SHA-256 verification + native Android installer) and a compact update pill directly in the keyboard strip.
- Distinct emerald & gold Hex+ Hex+ launcher icon.
- Arabic predictive text, clipboard manager (text + images + permanent/temporary retention), 9 AI providers, and AI Settings Assistant.

**SHA-256:** ``$sha256``
"@
}

gh release create $tag $apkPath --repo $Repo --target $Branch --title "Hex+ $version" --notes $releaseNotes
if ($LASTEXITCODE -ne 0) { throw "gh release create failed ($LASTEXITCODE)" }
Write-Host "Release published: https://github.com/$Repo/releases/tag/$tag"
