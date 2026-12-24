# Local build helper for Hex+ (Android) — Windows PowerShell
# Usage: .\build-hex-ar.ps1
$ErrorActionPreference = 'Stop'
$root = Split-Path -Parent $MyInvocation.MyCommand.Path
$android = Join-Path $root 'android'
$props = Join-Path $root '.keystore-ar\keystore.properties'
if (-not (Test-Path $props)) { throw "Missing keystore properties: $props" }

# CMake's FetchContent needs GNU patch (shipped with Git for Windows).
$gitPatchDir = 'C:\Program Files\Git\usr\bin'
if (Test-Path (Join-Path $gitPatchDir 'patch.exe')) { $env:PATH = "$gitPatchDir;$env:PATH" }
$env:HEX_ANDROID_KEYSTORE_PROPERTIES = $props

# Base version from app/build.gradle.kts (the release build appends "-plus").
$gradleFile = Join-Path $android 'app\build.gradle.kts'
$baseVersion = ([regex]::Match((Get-Content $gradleFile -Raw -Encoding UTF8), 'versionName\s*=\s*"([^"]+)"')).Groups[1].Value
if (-not $baseVersion) { throw 'Could not read versionName from android/app/build.gradle.kts' }

Push-Location $android
try {
    .\gradlew.bat :app:assembleRelease --console=plain
    if ($LASTEXITCODE -ne 0) { throw "Gradle build failed ($LASTEXITCODE)" }
} finally {
    Pop-Location
}

$apk = Join-Path $android 'app\build\outputs\apk\release\app-release.apk'
if (-not (Test-Path $apk)) { throw "APK not found: $apk" }
$outName = "Hex-Plus-$baseVersion-plus.apk"
$dist = Join-Path $root 'dist'
New-Item -ItemType Directory -Force -Path $dist | Out-Null
Copy-Item $apk (Join-Path $dist $outName) -Force
$out = Join-Path (Split-Path -Parent $root) $outName
Copy-Item $apk $out -Force
Write-Host "APK ready: $out"
Write-Host "Also copied to: $(Join-Path $dist $outName)"
