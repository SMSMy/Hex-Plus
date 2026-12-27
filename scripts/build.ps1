# Local build helper for Hex+ (Android) — Windows PowerShell
# Usage: .\scripts\build.ps1
$ErrorActionPreference = 'Stop'
$root = Split-Path -Parent $PSScriptRoot
$props = Join-Path $root '.keystore-ar\keystore.properties'
if (-not (Test-Path $props)) { throw "Missing keystore properties: $props" }

# CMake's FetchContent needs GNU patch (shipped with Git for Windows).
$gitPatchDir = 'C:\Program Files\Git\usr\bin'
if (Test-Path (Join-Path $gitPatchDir 'patch.exe')) { $env:PATH = "$gitPatchDir;$env:PATH" }
# Rust/Cargo toolchain for tinyasr native library (libhextinyasr.so).
$cargoBin = Join-Path $env:USERPROFILE '.cargo\bin'
if (Test-Path (Join-Path $cargoBin 'cargo.exe')) { $env:PATH = "$cargoBin;$env:PATH" }
$env:HEX_ANDROID_KEYSTORE_PROPERTIES = $props

# Base version from app/build.gradle.kts (the release build appends "-plus").
$gradleFile = Join-Path $root 'app\build.gradle.kts'
$baseVersion = ([regex]::Match((Get-Content $gradleFile -Raw -Encoding UTF8), 'versionName\s*=\s*"([^"]+)"')).Groups[1].Value
if (-not $baseVersion) { throw 'Could not read versionName from app/build.gradle.kts' }

Push-Location $root
try {
    .\gradlew.bat :app:assembleRelease --console=plain
    if ($LASTEXITCODE -ne 0) { throw "Gradle build failed ($LASTEXITCODE)" }
} finally {
    Pop-Location
}

$apk = Join-Path $root 'app\build\outputs\apk\release\app-release.apk'
if (-not (Test-Path $apk)) { throw "APK not found: $apk" }
$outName = "Hex-Plus-$baseVersion-plus.apk"
$dist = Join-Path $root 'dist'
New-Item -ItemType Directory -Force -Path $dist | Out-Null
Copy-Item $apk (Join-Path $dist $outName) -Force
$out = Join-Path (Split-Path -Parent $root) $outName
Copy-Item $apk $out -Force
Write-Host "APK ready: $out"
Write-Host "Also copied to: $(Join-Path $dist $outName)"
