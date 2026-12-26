<!-- tallow -->
# Hex Agent Guide

## Hex+ Android Fork Guide (Mandatory Rules & Checklist)

> **Hex+ local fork — Arabic + English only.**
> This repository (`SMSMy/Hex-Plus`, branch `main`) is a local fork of `anomalyco/hex` for Android.
> Before editing, building, or merging upstream, read [`HEX_AR_README.md`](HEX_AR_README.md).
> Release publish script: `.\publish-hex-ar-release.ps1`; build: `.\build-hex-ar.ps1`; translation check: `.\check-hex-ar-translations.ps1`.

### 1) Identity & Language Boundary
- Application ID: `ly.anoma.hex.plus` (`applicationIdSuffix = ".plus"`), `versionNameSuffix = "-plus"`, app name **Hex+** (installs side-by-side with Google Play `ly.anoma.hex`).
- **Arabic + English ONLY**:
  - Never restore `values-de`, `values-es`, `values-fr`, `values-it`, `values-nb`, `values-ru`, `values-tr`, `values-zh-rCN`.
  - Never re-add non-English files to `android/app/src/main/assets/typing/` — keep ONLY `en.hextm`, `en.valid`, `en.capitals`, `en.spellings`, `never-suggest.tsv`, `SHA256SUMS`.
  - Never expose other languages in `DictationLanguage.supported`, `Spoken.available()`, or `locales_config.xml` (`ar` + `en` only).
- Preserve force-RTL support (`supportsRtl=true`) and keep Arabic dictation/translation wiring (`SpeechOptions.kt`, `hexspeech.cpp`).

### 2) Smart Settings Assistant Expansion (MANDATORY for every setting change)
Whenever any user-facing setting is added, renamed, removed, or has its options changed, update **all three** files in the same task:
- `android/app/src/main/java/ly/anoma/hex/speech/AiSettingsAgent.kt` — add/update `SettingId`, `SettingsCatalog.specs`, and Arabic/English colloquial hints. Never whitelist API keys, custom URLs, AI providers/models, destructive wipes, or non-AR/EN languages.
- `android/app/src/main/java/ly/anoma/hex/AiSettingsAssistant.kt` — read current value, apply setting, undo/snapshot restore, and localized EN/AR labels.
- `android/app/src/test/java/ly/anoma/hex/speech/AiSettingsAgentTest.kt` — keep unit tests covering the updated catalog.

### 3) Bilingual Translations & Arabic Plurals
- Add or update every UI string in BOTH `android/app/src/main/res/values/strings*.xml` and `android/app/src/main/res/values-ar/strings*.xml`.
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
- **Docs & Help sync:** Update `android/play/policy/privacy-policy.txt`, `Page.Privacy` strings, and offline `HelpPage.kt` whenever permissions, storage, or major features change.

### 6) Clean-Room & Open-Source Licensing
- Keep 100% original Kotlin code, original theme names/palettes, and open-licensed assets only.
- Every bundled third-party font, corpus, or library (e.g., `IBM Plex Sans Arabic` OFL, `wordfreq` CC BY-SA 4.0) must ship its license file in `android/app/src/main/assets/licenses/` and attribution in `credits.txt`.

### 7) Windows Build, Tests & Verification
- Require JDK 21 for all Gradle runs (`$env:JAVA_HOME = 'C:\Program Files\Eclipse Adoptium\jdk-21.0.12.101-hotspot'`).
- Preserve Windows native build fixes (`patch.exe` in `PATH`, `llvm-nm.exe` lookup in `android/app/build.gradle.kts`).
- Keep Keystore/crypto providers injectable so JVM unit tests run without Android runtime.
- Mandatory verification after edits:
  - `.\check-hex-ar-translations.ps1` (0 errors)
  - `cd android; .\gradlew.bat :app:testReleaseUnitTest --console=plain` (all tests passing, 0 failures)
  - `.\build-hex-ar.ps1` → `dist\Hex-Plus-<version>-plus.apk`
  - For UI/theme changes: install via ADB, confirm `logcat -d -s AndroidRuntime:E` is clean, and inspect screenshots.

### 8) Git & Release Hygiene
- Never run `git commit`, `git push`, or `.\publish-hex-ar-release.ps1` without explicit user approval.
- Push only to `origin main` (`SMSMy/Hex-Plus`) — never push to `upstream`.
- Stage only task-scoped files explicitly (`git add -- <paths>`); never stage pre-existing unrelated dirty files (`*.py`, `pyproject.toml`), secrets (`.keystore-ar/`, `android/local.properties`), build outputs (`dist/`, `*.apk`), or local research/study notes (`docs/studies/`).
- Keep private hostnames, local paths, usernames, and device IPs out of commits and docs.

---

## Upstream Reference (anomalyco/hex — Desktop / Shared Repo)

## Workflow

- `dev` is canonical and ships the Rune desktop UI on macOS, Windows, and Linux (there is no `main`).
- `dev` accepts changes only through pull requests. `production` only moves by a fast-forward from `dev` (`git push origin dev:production`, by thdxr, R44VC0RP or kitlangton), never a pull request: the repository allows no merge commits. `.github/`, `CODEOWNERS`, `src/updater*`, `app/update-requirement.txt`, `*.entitlements`, and release/signing scripts require Dax (`@thdxr`).
- Branch from `dev`, open a PR to `dev`, and merge once it compiles locally without waiting on CI (`compile.yml` runs `cargo clippy --locked --bin hex -- -D warnings`; full suites run in Release's `check`/`stable` channels and manual `check-<os>.yml` dispatches).
- Publish app releases from `dev` (`release.yml`). Fast-forward `production` from `dev` only to deploy the production site (`deploy.yml`); never commit directly to `production`.
- Any change to what the window draws must update goldens in the same PR (see [`docs/design-system.md`](docs/design-system.md) §Verification).
- Bump Hex's Rune pin (`rune`, `rune-kit`, `rune-theme-opencode`, `rune-motion` in `Cargo.toml` and `Cargo.lock`) only in a dedicated PR or when a task needs a Rune fix: adapt to Rune's `CHANGELOG.md`, update `cargoGitDependencies."rune-0.0.1"` in `nix/package.nix`, keep `windows` at `0.62.2` for `gpu-allocator` in `Cargo.lock`, and run `scripts/check rune_ui`. Report Rune bugs upstream rather than working around them. Never run `cargo publish`.

## Product & Surface Rules

Hex is a local, observable native-Rust voice appliance (`anomaly.hex`) for macOS, Linux (X11 and compatible Wayland), and Windows (x64 and ARM64). User settings persist in `<Application Support>/hex/settings.json`; deterministic personal transcript transformations live in `~/.config/hex/hex.config.ts` (QuickJS; contract at `site/public/docs/transforms.md`). Full documentation index: [`docs/README.md`](docs/README.md).

- **Labs gate (`src/labs/feature.rs`):**
  Every build shows General, Output, History, **Meetings** (off by default via `meetings.enabled`), **Capture** (Annotate on by default via `capture.enabled`), and Labs. **New, unproven, user-requested, and externally contributed features land in Labs, off by default** — never add a master switch or ship them on by default. Each `labs::Feature` declares its settings key, group, OSes, and audience (`Everyone` or `Dev`; stable builds never list, accept, or run `Dev` labs). Gate where the feature's work starts (worker, thread, capture), not only its UI. Adding, graduating (`GRADUATED` in `src/labs/cli.rs`), or retiring a lab keeps saved settings loading, regenerates `site/src/labs.json`, and runs the Lab checks below plus `bun test` in `site/`.
- **Desktop UI ([`docs/design-system.md`](docs/design-system.md)):** Read before touching any pane, capsule, or picker. Compose `rune-kit` components and Hex pieces (`src/rune_ui/{controls,lists}.rs`) using `rune-theme-opencode` tokens — never color literals or off-scale spacing. Keep shared UI in pane modules and OS behavior in `src/rune_ui/{macos,windows,linux}_host.rs`. `platform::Capabilities` gates per-OS panes/rows and every OS difference must name a reason in `platform::DIFFERENCES` (`parity_tests`). Use sentence case, "Hex" in copy, `desktop::i18n` (`tr`/`tr_fill`/`tr_named` across every language), AccessKit names on every control (`accessibility_tests`), and at most one accent Primary button per screen.

## Repo Map

- **Audio & dictation:** `src/{audio,dictation,suppression,recognition,paste,feedback}/`, `src/keyboard*.rs`, `src/continuation.rs`.
- **Transcription & streams:** `src/{transcription,parakeet}/`, `src/apple_speech.*` ([`docs/streams.md`](docs/streams.md)).
- **Meetings:** `src/meeting/`, `src/calendar*`, `src/microphone_activity/`, `src/apple_intelligence.*`.
- **Annotate:** `src/capture_host/`, `crates/{capture,capture-core,router}/` (`cfg(hex_capture)`; [`docs/hex-annotation.md`](docs/hex-annotation.md)).
- **Desktop hosts & HUD:** `src/{rune_ui,rune_hud,macos_rune,windows,linux,desktop}/`, `src/rune_hud.wgsl` ([`docs/linux.md`](docs/linux.md), [`docs/windows.md`](docs/windows.md), [`docs/nix.md`](docs/nix.md)).
- **Settings, CLI & network:** `src/{app_settings,control,local_api,personal_commands,net,updater}/`, `src/{app_paths,policy}.rs` ([`docs/cli.md`](docs/cli.md), [`docs/transcript-cli.md`](docs/transcript-cli.md), [`docs/downloads.md`](docs/downloads.md), [`docs/plans/release-service.md`](docs/plans/release-service.md)).
- **Ecosystem:** `sdk/typescript/` (`@kitlangton/hex`), `site/` (Worker for `anoma.ly/hex`), `perf/` ([`docs/perf.md`](docs/perf.md)), `ios/` and `android/` ([`docs/specs/hex-words.md`](docs/specs/hex-words.md)).

## Cross-Cutting Invariants

- **Code shape (`scripts/code-shape.py`):** Keep source files under 800 non-test lines (1,500 hard cap; inline `#[cfg(test)]` excluded; test files warn over 1,000). Ceilings in `scripts/file-size-exceptions.txt` only ratchet down (`python3 scripts/code-shape.py --update-exceptions`).
- **Startup & platform guards:** GUI startup must call `keyboard::initialize_layout` on the OS main thread before settings, keyboard-using workers, or Rune start (`rune::prewarm_gpu()` runs on macOS app launches only, never CLI commands). macOS `main` sets `GGML_METAL_TENSOR_DISABLE` first and exits through `desktop/process_exit` (drains workers under a 5 s deadline, then calls `_exit`). Linux `main` sets `DISABLE_RTKIT` before any ALSA/PipeWire stream opens.
- **Real-time capture & single model owner:** Audio capture is lossless against UI, context, inference, and paste stalls; queues stay bounded and accepted dictation jobs finish in submission order. One `TranscriptionEngine` thread owns the loaded dictation model; meeting chunks, Annotate word chunks, and `/streams` yield to dictation and never load a second copy. Widen `GGML_VULKAN_SHADER_TYPES` in `.cargo/config.toml` before adding a catalog model whose weights use tensor types beyond `f32,f16,q8_0,q5_0`. Cohere chunks stay capped at 35 s.
- **Settings resilience & CLI parity (`src/app_settings/persistence.rs`):** Settings errors never prevent launch. Invalid fields default in memory and back up the original to `settings.json.unreadable-<sha256>` (owner-only) before any save; non-object or invalid-JSON files refuse every save until restart. Keep saved JSON backward-compatible (omit unchosen `meetings.retention`; never omit optional fields like `paste_last_hotkey` whose absence restores a nonempty default; preserve missing custom-model selections while falling back at runtime). Every persisted setting requires a `hex settings` key (`every_persisted_setting_has_a_cli_key`), and breaking `/control` or transcript CLI JSON changes must bump `CONTROL_VERSION` / schema versions. Read-only CLIs (`hex history`, `hex meetings list|show|chapters|search`, `hex mcp`) and `/control` callers dispatch before logging, instance locks, GUI, or permissions, and never launch Hex (only `hex start` and `hex restart` launch it).
- **Paths, network, OpenCode, and subprocesses:** Derive user/data/document directories through `app_paths` (and `scrawl_router::user_dirs` in Annotate crates), never `dirs` directly. Make all outbound HTTPS requests through `src/net`, never by shelling out to `curl`. Construct child processes through `desktop::background_process`. Never start, probe, or search for an OpenCode binary; connect only to an already running service registered in `opencode/service*.json` via `desktop/opencode_service` ([`docs/opencode-compatibility.md`](docs/opencode-compatibility.md)). User `hex.config.ts` scripts reach `fetch` or `node:child_process` only after exact content-hash approval (`personal_commands/trust`).
- **Privacy & data liability:** Never persist captured audio by default (`HEX_RETAIN_DICTATION_AUDIO` and Labs › Keep recordings are explicit owner-only opt-ins). Event logs (`live.ndjson`, `process.log`, owner-only and trimmed under 10 MB) never record dictated text, full URLs, window titles, or transform payloads — `History` (7-day default retention, 10k entries / 16 MiB caps) is the only dictation text store. Meeting expiry and `hex meetings delete` move folders to the Trash (never `rm`; expiry never touches exported Markdown). Hugging Face cache scans (`found_models`) happen on demand, header-only and read-only. Keep private hostnames, devices, paths, accounts, and internal model names out of commits, PRs, fixtures, and screenshots.
- **Wayland & Linux boundaries ([`docs/linux.md`](docs/linux.md)):** Keep one general Wayland path (portals + `wl-copy` + `wtype`/RemoteDesktop; no compositor-specific code, raw input devices, or `uinput`, and XWayland only for the input-free HUD or explicit `gnome-*` Labs while XWayland already runs). The user-approved Read text from screen (`labs.local_ocr`) opt-in is the only exception: focused-window X11, Sway 1.12+ and compatible wlroots toplevel/image-copy protocols, and KWin ScreenShot2; GNOME on Wayland, Hyprland, niri, and unknown Wayland desktops return Unsupported with no portal or full-screen fallback. Bind all GlobalShortcuts in one session with one `BindShortcuts` call and never bind Escape on the portal.
- **Release & updater security boundary ([`docs/releasing.md`](docs/releasing.md), [`docs/windows-signing.md`](docs/windows-signing.md)):** Build jobs run with zero secrets; sign/publish/deploy jobs sparse-checkout only `.github/release/`, pin actions by SHA, and verify `SHA256SUMS`. Never overwrite published artifacts, never escalate privileges in updaters, and **never delete `docs/releases/*.md`** (changelog + stable release gate, alongside `scripts/check-onboarding.sh`).

## Development & Verification

```sh
./scripts/setup.sh && ./scripts/setup-parakeet.sh
scripts/check                          # fmt, clippy, code-shape, and cargo-nextest (read full output)
scripts/check meeting::query           # fmt, then matching nextest cases only
scripts/check labs control::settings every_lab_card_string_has_every_language
HEX_UPDATE_LABS_JSON=1 scripts/check labs::web  # regenerate site/src/labs.json after lab changes
cargo run -- status --json             # query running Hex over /control (docs/cli.md)
cargo run -- app -- --snap /tmp/hex-settings.png --scene mac-settings --theme dark
./scripts/test-app-identity.sh         # macOS bundle identity check
./scripts/test-install-linux-release.sh  # Linux installer + signature check (x86_64/aarch64)
```

- **Tests & headless UI:** Always run `scripts/check [filter]` rather than raw `cargo test` (`.config/nextest.toml` bounds hung tests). `--snap` renders fixture `SCENES` in `src/rune_ui/scenes.rs` without starting the runtime or touching user data (on GPU-less Linux, set `VK_ICD_FILENAMES=/usr/share/vulkan/icd.d/lvp_icd.json`). Never play live audio or wake displays during automated tests; `HEX_AUDIO_FIXTURE=<wav>` feeds real-time fixture audio without opening a microphone. Use `termctrl` to check `hex dev dashboard` TUI changes.
- **Benchmarks ([`docs/perf.md`](docs/perf.md)):** `strobe.json` and `perf/*.bench.ts` drive isolated release builds through AccessKit element keys; keep benchmarked keys stable and add a case alongside performance changes.
- **TypeScript SDK (`sdk/typescript`, `@kitlangton/hex`):** User-facing SDK changes require a Changeset under `sdk/.changeset/`. From `sdk/`, run `bun install --frozen-lockfile`, then in `sdk/typescript/` run `bun run check && bun run test && bun run build && npm pack --dry-run`. Releases publish via `.github/workflows/release-typescript.yml` (`--latest=false`), never direct `npm publish`.
