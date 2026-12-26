<!-- tallow -->
# Hex Agent Guide

## Hex+ Android App Guide (Mandatory Rules & Checklist)

> **Hex+ Android app — Arabic + English only.**
> This repository (`SMSMy/Hex-Plus`, branch `main`) is a standalone Android-only fork based on `anomalyco/hex`.
> Before editing or building, read [`HEX_AR_README.md`](HEX_AR_README.md).
> Release publish script: `.\publish-hex-ar-release.ps1`; build: `.\build-hex-ar.ps1`; translation check: `.\check-hex-ar-translations.ps1`.

### 1) Identity & Language Boundary
- Application ID: `ly.anoma.hex.plus` (`applicationIdSuffix = ".plus"`), `versionNameSuffix = "-plus"`, app name **Hex+** (installs side-by-side with Google Play `ly.anoma.hex`).
- **Arabic + English ONLY**:
  - Never restore `values-de`, `values-es`, `values-fr`, `values-it`, `values-nb`, `values-ru`, `values-tr`, `values-zh-rCN`.
  - Never re-add non-English files to `app/src/main/assets/typing/` — keep ONLY `en.hextm`, `en.valid`, `en.capitals`, `en.spellings`, `never-suggest.tsv`, `SHA256SUMS`.
  - Never expose other languages in `DictationLanguage.supported`, `Spoken.available()`, or `locales_config.xml` (`ar` + `en` only).
- Preserve force-RTL support (`supportsRtl=true`) and keep Arabic dictation/translation wiring (`SpeechOptions.kt`, `hexspeech.cpp`).

### 2) Smart Settings Assistant Expansion (MANDATORY for every setting change)
Whenever any user-facing setting is added, renamed, removed, or has its options changed, update **all three** files in the same task:
- `app/src/main/java/ly/anoma/hex/speech/AiSettingsAgent.kt` — add/update `SettingId`, `SettingsCatalog.specs`, and Arabic/English colloquial hints. Never whitelist API keys, custom URLs, AI providers/models, destructive wipes, or non-AR/EN languages.
- `app/src/main/java/ly/anoma/hex/AiSettingsAssistant.kt` — read current value, apply setting, undo/snapshot restore, and localized EN/AR labels.
- `app/src/test/java/ly/anoma/hex/speech/AiSettingsAgentTest.kt` — keep unit tests covering the updated catalog.

### 3) Bilingual Translations & Arabic Plurals
- Add or update every UI string in BOTH `app/src/main/res/values/strings*.xml` and `app/src/main/res/values-ar/strings*.xml`.
- Every `<plurals>` in `values-ar/` must include all 6 Arabic plural forms (`zero`, `one`, `two`, `few`, `many`, `other`) with identical format placeholders in every form.
- Run `.\check-hex-ar-translations.ps1` after any string change and require 0 errors.

### 4) Themes, Contrast & Layout Direction Parity
- Pull all keyboard, strip, overlay, clipboard, and services-hub colors from `KeyPaints` (`KeyColors.kt`) — never hardcode white/black text or icons. Always verify light themes (including clipboard labels and `ic_hex_plus_mark_on_light.png`).
- Preserve `KeyColor.LEGACY_ALIASES` for seamless migration of saved user preferences when renaming or replacing theme IDs.
- Propagate new visual/theme preferences into `KeyboardView.BuildAppearance` (e.g., `dynamicSeed` for Material You) and refresh on `typingChanged` and `onStartInputView`.
- Keep `KeyboardView` key plane `LAYOUT_DIRECTION_LTR`; keep menus and overlays (`ServicesHubView`, `SpeechMenu`, `ClipboardPage`, `AssistantPanel`) `LAYOUT_DIRECTION_LOCALE`.
- Keep `ThemesTest.kt` passing contrast checks across every theme in both Light and Dark modes.

### 5) Privacy, Encryption & Product Policy
- **100% local dictation ONLY** (Cohere Transcribe 2 Nano / Whisper / Parakeet) — never send audio to cloud APIs.
- **BYOK AI ONLY** (9 providers; API keys and clipboard data encrypted via `AndroidKeyStore` AES/GCM) — no Google ML Kit, no cloud accounts, no Play Services SMS/OTP permissions.
- **Clipboard security:** `ClipboardCrypto.seal()` must return `null` on Keystore failure (never fall back to plaintext); abort snapshot writes on `null`; encrypt undo backups too. Always honor `EXTRA_IS_SENSITIVE`, `secure` password fields, and `noLearning` fields. Clipboard search must never match or return `hidden` items or images.
- **In-app updater:** Keep `REQUEST_INSTALL_PACKAGES` and the direct GitHub Releases updater (`SMSMy/Hex-Plus`, SHA-256 verified, native Android installer).
- **Docs & Help sync:** Update `play/policy/privacy-policy.txt`, `Page.Privacy` strings, and offline `HelpPage.kt` whenever permissions, storage, or major features change.

### 6) Clean-Room & Open-Source Licensing
- Keep 100% original Kotlin code, original theme names/palettes, and open-licensed assets only.
- Every bundled third-party font, corpus, or library (e.g., `IBM Plex Sans Arabic` OFL, `wordfreq` CC BY-SA 4.0) must ship its license file in `app/src/main/assets/licenses/` and attribution in `credits.txt`.

### 7) Windows Build, Tests & Verification
- Require JDK 21 for all Gradle runs (`$env:JAVA_HOME = 'C:\Program Files\Eclipse Adoptium\jdk-21.0.12.101-hotspot'`).
- Preserve Windows native build fixes (`patch.exe` in `PATH`, `llvm-nm.exe` lookup in `app/build.gradle.kts`).
- Keep Keystore/crypto providers injectable so JVM unit tests run without Android runtime.
- Mandatory verification after edits:
  - `.\check-hex-ar-translations.ps1` (0 errors)
  - `.\gradlew.bat :app:testReleaseUnitTest --console=plain` (all tests passing, 0 failures)
  - `.\build-hex-ar.ps1` → `dist\Hex-Plus-<version>-plus.apk`
  - For UI/theme changes: install via ADB, confirm `logcat -d -s AndroidRuntime:E` is clean, and inspect screenshots.

### 8) Git & Release Hygiene
- Never run `git commit`, `git push`, or `.\publish-hex-ar-release.ps1` without explicit user approval.
- Push only to `origin main` (`SMSMy/Hex-Plus`) — never force-push.
- Stage only task-scoped files explicitly (`git add -- <paths>`); never stage secrets (`.keystore-ar/`, `local.properties`), build outputs (`dist/`, `*.apk`), or local research/study notes (`docs/studies/`, `HEX_AR_PLAN.md`).
- Keep private hostnames, local paths, usernames, and device IPs out of commits and docs.
