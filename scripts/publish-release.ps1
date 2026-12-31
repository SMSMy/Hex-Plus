# Publishes a Hex+ release: verifies the built APK (package id, versionCode/versionName, signing certificate),
# generates latest.json with SHA-256, and creates the GitHub Release.
# Usage:
#   .\scripts\publish-release.ps1                 # verify APK + regenerate latest.json + create GitHub Release & upload APK
#   .\scripts\publish-release.ps1 -DryRun         # verify APK and print what would be published (never writes latest.json)
param(
    [string]$Repo = 'SMSMy/Hex-Plus',
    [string]$Branch = 'main',
    [string]$Notes = '',
    [switch]$DryRun
)
$ErrorActionPreference = 'Stop'
$root = Split-Path -Parent $PSScriptRoot
$gradleFile = Join-Path $root 'app\build.gradle.kts'
$content = Get-Content $gradleFile -Raw -Encoding UTF8
$baseVersion = ([regex]::Match($content, 'versionName\s*=\s*"([^"]+)"')).Groups[1].Value
$code = [int]([regex]::Match($content, 'versionCode\s*=\s*(\d+)')).Groups[1].Value
if (-not $baseVersion -or $code -le 0) { throw 'Could not read versionName/versionCode from app/build.gradle.kts' }
$version = "$baseVersion-plus"
$expectedPackage = 'ly.anoma.hex.plus'
$keystoreProps = Join-Path $root '.keystore-ar\keystore.properties'
$tag = "v$version"
$apkName = "Hex-Plus-$version.apk"
$apkPath = Join-Path $root "dist\$apkName"
if (-not (Test-Path $apkPath)) { throw "Missing APK: $apkPath (run .\scripts\build.ps1 first)" }

# Fail closed on the built APK before hashing or publishing it.
if (-not (Test-Path $keystoreProps)) { throw "Missing keystore properties: $keystoreProps" }
$keystoreValues = @{}
foreach ($line in Get-Content $keystoreProps) {
    if ($line -match '^\s*([^#=:]+?)\s*[=:]\s*(.*?)\s*$') { $keystoreValues[$Matches[1]] = $Matches[2] }
}
$storeFile = $keystoreValues['storeFile']
if (-not $storeFile) { throw "storeFile is missing from $keystoreProps" }
$keystorePath = if ([System.IO.Path]::IsPathRooted($storeFile)) { $storeFile } else { Join-Path (Split-Path -Parent $keystoreProps) $storeFile }
$keyAlias = $keystoreValues['keyAlias']
$storePass = $keystoreValues['storePassword']
if (-not (Test-Path $keystorePath) -or -not $keyAlias -or -not $storePass) {
    throw "Keystore properties in $keystoreProps are incomplete or the keystore is missing."
}

function Find-AndroidBuildTool([string]$name) {
    $candidates = @()
    $sdkRoots = @()
    if ($env:ANDROID_HOME) { $sdkRoots += $env:ANDROID_HOME }
    if ($env:ANDROID_SDK_ROOT) { $sdkRoots += $env:ANDROID_SDK_ROOT }
    $sdkRoots += (Join-Path $env:LOCALAPPDATA 'Android\Sdk')
    $localProps = Join-Path $root 'local.properties'
    if (Test-Path $localProps) {
        $sdkDir = ((Get-Content $localProps) | Where-Object { $_ -match '^sdk\.dir=(.+)$' } | Select-Object -First 1)
        if ($sdkDir) {
            $rawPath = $sdkDir -replace '^sdk\.dir=', ''
            $sdkRoots += $rawPath.Replace('\:', ':').Replace('\\', '\')
        }
    }
    foreach ($sdkRoot in ($sdkRoots | Where-Object { $_ } | Select-Object -Unique)) {
        $buildTools = Join-Path $sdkRoot 'build-tools'
        if (Test-Path $buildTools) {
            Get-ChildItem $buildTools -Directory | Sort-Object { try { [version]$_.Name } catch { [version]'0.0' } } -Descending | ForEach-Object {
                $exe = Join-Path $_.FullName "$name.exe"
                $bat = Join-Path $_.FullName "$name.bat"
                if (Test-Path $exe) { $candidates += $exe } elseif (Test-Path $bat) { $candidates += $bat }
            }
        }
    }
    if ($candidates.Count -gt 0) { return $candidates[0] }
    $onPath = Get-Command $name -ErrorAction SilentlyContinue
    if ($onPath) { return $onPath.Source }
    return $null
}

$aapt2 = Find-AndroidBuildTool 'aapt2'
if (-not $aapt2) { throw 'Android SDK build-tools (aapt2) not found; set ANDROID_HOME or local.properties before publishing.' }
$badging = & $aapt2 dump badging $apkPath 2>&1
if ($LASTEXITCODE -ne 0) { throw "aapt2 dump badging failed for $apkPath ($LASTEXITCODE): $badging" }
$badgingText = $badging -join "`n"
$pkgMatch = [regex]::Match($badgingText, "package:\s+name='([^']+)'\s+versionCode='(\d+)'\s+versionName='([^']+)'")
if (-not $pkgMatch.Success) { throw "Could not read package/version from APK badging: $apkPath" }
$actualPackage = $pkgMatch.Groups[1].Value
$actualCode = [int]$pkgMatch.Groups[2].Value
$actualName = $pkgMatch.Groups[3].Value
if ($actualPackage -ne $expectedPackage) {
    throw "APK package mismatch: expected '$expectedPackage', got '$actualPackage' ($apkPath)"
}
if ($actualCode -ne $code) {
    throw "APK versionCode mismatch: expected $code from build.gradle.kts, got $actualCode ($apkPath)"
}
if ($actualName -ne $version) {
    throw "APK versionName mismatch: expected '$version', got '$actualName' ($apkPath)"
}

$apksigner = Find-AndroidBuildTool 'apksigner'
if (-not $apksigner) { throw 'Android SDK build-tools (apksigner) not found; set ANDROID_HOME or local.properties before publishing.' }
$keytool = if ($env:JAVA_HOME -and (Test-Path (Join-Path $env:JAVA_HOME 'bin\keytool.exe'))) {
    Join-Path $env:JAVA_HOME 'bin\keytool.exe'
} else {
    $kt = Get-Command keytool -ErrorAction SilentlyContinue
    if ($kt) { $kt.Source } else { $null }
}
if (-not $keytool) { throw 'keytool not found; install a JDK or set JAVA_HOME before publishing.' }

$keytoolOut = & $keytool -list -v -keystore $keystorePath -alias $keyAlias -storepass $storePass 2>&1
if ($LASTEXITCODE -ne 0) { throw "keytool could not read $keystorePath ($LASTEXITCODE): $keytoolOut" }
$keytoolText = $keytoolOut -join "`n"
$expectedShaMatch = [regex]::Match($keytoolText, 'SHA256:\s*([0-9A-Fa-f:]{95})')
if (-not $expectedShaMatch.Success) { throw "Could not read keystore certificate SHA-256 from keytool output: $keytoolOut" }
$expectedSha = ($expectedShaMatch.Groups[1].Value -replace ':', '').ToLowerInvariant()

$actualCerts = & $apksigner verify --print-certs $apkPath 2>&1
if ($LASTEXITCODE -ne 0) { throw "apksigner verify failed for $apkPath ($LASTEXITCODE): $actualCerts" }
$actualText = $actualCerts -join "`n"
$actualSha = ([regex]::Match($actualText, 'certificate SHA-256 digest:\s*([0-9a-fA-F]{64})')).Groups[1].Value.ToLowerInvariant()
if (-not $actualSha) { throw "Could not read APK signing certificate SHA-256 from apksigner output: $actualCerts" }
if ($actualSha -ne $expectedSha) {
    throw "APK signing certificate mismatch: expected keystore SHA-256 $expectedSha, got $actualSha ($apkPath)"
}
Write-Host "Verified APK: package=$actualPackage versionCode=$actualCode versionName=$actualName signerSHA256=$actualSha"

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

if ($DryRun) {
    Write-Host "DryRun: APK verified (version=$version, code=$code, size=$($item.Length), sha256=$sha256); latest.json was not modified."
    Write-Host "DryRun: run 'gh release create $tag $apkPath --repo $Repo --target $Branch' after pushing latest.json."
    exit 0
}

$releaseNotes = if ($Notes) { $Notes } else {
    @"
## Hex+ $version (build $code)

- Direct in-app updates (HTTPS + SHA-256 verification + native Android installer) and a compact update pill directly in the keyboard strip.
- Distinct emerald & gold Hex+ launcher icon.
- Arabic predictive text, clipboard manager (text + images + permanent/temporary retention), 9 AI providers, and AI Settings Assistant.
- Swarm audit fixes: privacy/AI polish gating, Arabic predictor displays & dialect spelling, dictation context selection, installer-only updates, RTL header, and hardened release checks.
- Banking apps safe keyboard switch: choose banking apps (e.g. Al Rajhi) to switch automatically to the phone's keyboard on open, pin "Safe Open" home-screen shortcuts, and get a "Back to Hex+" notification to return.
- Hardened banking switch (0.3.3-plus): early switching in `onStartInput`, cold-start Safe Open wake-up + guard against opening bank when not switched, silent `back_to_hex_v2` notification with automatic cancellation on return, shortcut restore via `MY_PACKAGE_REPLACED`, bilingual Arabic/English bank search & precision catalog, off-main-thread app loading, emerald badge & pinned status, and vendor-neutral navigation bar copy for all Android brands.
- Keyboard OTA update visibility & AI Settings Assistant UX (0.3.4-plus): turquoise update pill visible alongside suggestions + subtle Hex-key dot + top menu row, automatic install resume after granting unknown-app permission, standalone highlighted AI Settings Assistant hero card with optional tint toggle, inline 1-tap enable switches, colloquial Arabic hints, longer network timeouts (12s connect / 30s read), and updated AI error copy.
- Calm hexagonal Hex aura & Arabic emoji search (0.3.5-plus): permanent subtle turquoise hexagonal comet aura (`HexAuraView`, 6.2s slow sweep along the emblem rim with calm brightness), offline Arabic+English emoji search (CLDR + everyday Arabic aliases, Arabic orthography folding, RTL start fix, color red heart font fix, ZWJ clipping filter, clean emoji bottom bar without the empty space box), «اكتب لي» Hex dictation & Copy/Paste fixes, stricter Arabic dialect preservation in AI polish/tools + Arabic filler/question-mark handling, and crisp vector navigation chevrons.
- Cohere Transcribe 2 Nano primary model & Arabic dictation fixes (0.3.6-plus): upgraded the primary on-device speech model to **Cohere Transcribe 2 Nano** (528 MB, Apache-2.0, `transcribe.cpp` `e5570b1e`) supporting Arabic, English, and Automatic `[Arabic, English]` language detection with verified local `.gguf` import and automatic built-in Whisper fallback (for first-launch use, low memory, and Arabic→English translation); fixed Arabic dictation accuracy by disabling mid-sentence 350ms/8s streaming chunk slicing (`PIPELINE_ENABLED = false`), inserting AI-polished dictation directly (`rawFirst = false`) so editor cursor echoes never drop polish, and refining Arabic ASR-repair + dialect-preservation prompts in `OpenCode.kt`; added animated hero GIF in README.
- Themes, Modern Look & Services Hub (0.3.7-plus): bundled `IBM Plex Sans Arabic` (OFL), full adaptive Light/Dark Themes page (`Obsidian`, `Stealth`, `Mechanical`, `Retro9009`, `Retro`, `Pastel`, plus Material You & classic themes) with contrast-verified light/dark surfaces, customizable corner radius/shadows/idle bar/bottom spacing, clean recording bar, and customizable 3×3 Services Hub + up to 4 Quick Keys; added App Profiles (per-app language memory, LRU 40), Fix Layout (AR↔EN), Inline Calculator, Quick Undo Delete, Smart Paste (tracking-link cleaner, IBAN/phone normalization), AES-256-GCM encrypted Clipboard with hidden items + Share-to-Clipboard + optional `ACTION_PROCESS_TEXT` menu, and Clipboard Home-Screen Widget; added opt-in reversible Arabic Light Auto-Fix (`ArabicFixes`, off by default), Instant Selection Toolbar (with Paste & Clipboard-only access in secure password fields while keeping capture/AI blocked), Long-Press Enter to Translate with subtle indicator + toggle/target setting, encrypted local `.hexbackup` export/restore (PBKDF2-SHA256 + GZIP + AES-256-GCM via SAF, zero secrets/clipboard included), offline Help & Privacy Policy updates, and expanded Smart Settings Assistant to 62 whitelisted settings; reduced APK size by ~30 MB (78 MB → 48 MB) by stripping unused non-Arabic/non-English typing models and reorganizing into a flattened Android-only repository layout.
- Comprehensive 0.3.8-plus update: fixed Samsung Notes backspace crash (`SamsungNotesDeleteTest`); restored visible English letter-key punctuation symbols (`letterSymbols`) and reliable spacebar language switching everywhere (including clipboard search) with a clean non-overlapping language pill (`LanguagePillView`); added two new Arabic layouts (`Arabic Classic` and `Arabic Full PC with ئ`, 7 Arabic layouts total) with live previews; added smooth one-handed & split keyboard modes with live two-finger pinch/drag shape gestures (`KeyboardShapeGesture`, `shapeGestures` toggle) and 4 compact shape chips in the Services header; integrated lightweight on-device **TinyASR** Arabic/English dictation engine (`libhextinyasr.so`, GPL-3.0 license bundled) alongside Cohere Transcribe 2 Nano and Whisper; upgraded banking apps for every user without Shizuku (reliable 1st-try Safe Open switching, "Hex+ keyboard" Quick Settings tile `ReturnToHexTileService`, "Back to Hex+" home-screen shortcut, direct notification action button, in-app return banner) plus optional Shizuku privileged shell watcher (`ShizukuImeBridge`) with transient system-overlay immunity (`com.google.android.permissioncontroller`, biometrics, Samsung Pass, GMS) and 3-poll exit debounce; upgraded Smart Settings Assistant to 66 whitelisted settings with multi-turn conversation context, tappable `quick_replies`, no raw snake_case IDs in replies, highlighted preview/clarify cards, and prominent primary apply button.
- Comprehensive 0.3.9-plus update: proactive Shizuku banking guard (`ShizukuImeBridge` kept warm with `logcat -b events` launch monitoring for instant switching ahead of bank anti-tamper checks, Nafath `sa.gov.nic.myid` & lock-screen/AOD exclusions, immediate `#7301` notification cancel, lightweight timing-only diagnostics log, and a «Phone keyboard» / «كيبورد الهاتف» card in the Services Hub); responsive 2-row one-handed trackpad action buttons in portrait (`< 140dp`) and 1-row in landscape; 7 `IdleBarMode` top-strip modes (`numbers_between_words`, `numbers_idle_only`, `numbers_pinned`, `quick_keys`, `tools`, `suggestions`, `no_bar`) resolving silent lab conflicts and capping live-copy pills at 15s in numeric modes; SAF-only automatic screenshots to clipboard (24h auto-expiry unless pinned, zero `READ_MEDIA_IMAGES`); 100% local instant selection text transforms (digits AR↔EN, case, diacritic stripping with Quranic verse guard, tatweel, space normalization, 10s in-place Undo); temporary session Incognito mode; vertical spacebar gestures (swipe down to hide, swipe up to open clipboard) + structured Gestures guide in Help; clipboard type filter pills, manual `+` add-text bar, local secret detection (API keys/JWT/Luhn cards/IBAN) with pin warning, and 24h financial auto-expiry; WCAG 7:1 `HighContrast` theme (Dark & Light) + `KeyTextScale` (`100% / 115% / 130%`); Smart Settings Assistant expanded to 70 whitelisted settings; and TinyASR updated to Apache-2.0 (`ded454fb883c967cbb970a866170ada4b7f85fc9`).
- Smart Spacing & Arabic UI refinement (0.3.9.1-plus, build 18): added 3 independent SwiftKey-style Smart Spacing policies (`autoSpacePunctuation`, `quickPeriod`, `enterTrimsTrailingSpace`) fixing double-space, Arabic punctuation (`، ؛ ؟`), vocalized Arabic diacritics, and mid-text Enter edge cases; eliminated Arabic font-padding clipping across the Services Hub, Clipboard search/filters/add bar, Assistant panel, StripView, and OneHandedPanelView; updated README and screenshots; expanded Smart Settings Assistant to 73 whitelisted settings.

**SHA-256:** ``$sha256``
"@
}

$notesFile = [System.IO.Path]::GetTempFileName()
try {
    [System.IO.File]::WriteAllText($notesFile, $releaseNotes, [System.Text.UTF8Encoding]::new($false))
    & gh release create $tag $apkPath --repo $Repo --target $Branch --title "Hex+ $version" --notes-file $notesFile
    if ($LASTEXITCODE -ne 0) { throw "gh release create failed ($LASTEXITCODE)" }
} finally {
    if (Test-Path -LiteralPath $notesFile) { Remove-Item -Force -LiteralPath $notesFile }
}
[System.IO.File]::WriteAllText((Join-Path $root 'latest.json'), $latest, [System.Text.UTF8Encoding]::new($false))
Write-Host "Wrote latest.json (version=$version, code=$code, size=$($item.Length), sha256=$sha256)"
Write-Host "Release published: https://github.com/$Repo/releases/tag/$tag"
