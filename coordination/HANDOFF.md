# Handoff log
## 2026-12-14 — ChatGPT → Codex
Read SM-001. Initial baseline: main contains README only. Coordination branch holds specifications and queue. No build claimed. Keep all new work synthetic. Report actual build results and exact locked dependency versions, including FSRS algorithm generation and Android cross-build viability.
## Completion template
Assignment / agent / date / branch / starting SHA / result SHA / PR / scope shipped / tests with actual output / artifact / dependency reuse and licenses / deviations / blockers / next action.

## 2026-12-14 — SM-001 / Codex

- Starting SHA: `2fca438dbb710fc4d41d6b0559a4661aac0edc96` (origin/main).
- Result SHA: [`da924e4afae2913997e2ffd1e4268f3e89ca70de`](https://github.com/sinethnimsara26/Smrutra/commit/da924e4afae2913997e2ffd1e4268f3e89ca70de) on `work/001-foundation`. [PR #1](https://github.com/sinethnimsara26/Smrutra/pull/1) targets main and awaits review.
- Shipped the locked Rust workspace, content v1 schema, synthetic fixtures, CLI validate/inspect/review, Unicode hints, independent sense/item identity, and upstream FSRS-7 state at 0.90 retention. See [adoption ledger](https://github.com/sinethnimsara26/Smrutra/blob/da924e4afae2913997e2ffd1e4268f3e89ca70de/research/ADOPTION-LEDGER.md).
- Windows MSVC Rust 1.99.0: `cargo fmt --check`, `cargo test --locked` (8 passed, 0 failed), `cargo clippy --locked --all-targets -- -D warnings`, and `cargo build --locked --offline` all exited 0. A development test exposed a mismatch for accented uppercase input. Unicode lowercase before NFC fixed it, and the full suite passed afterward.
- Artifact: local `F:/FrameFlowDev/CargoTarget/debug/smrutra.exe`. Direct validation of `specs/fixtures/content-v1.json` exited 0 with `Valid content v1 (4 learning items)`. Direct validation of `invalid-duplicate-v1.json` exited 1 with `duplicate ID "item-bank"`. Inspect returned distinct finance/river questions, phrase masks, and `क्ष＿＿` for Hindi. The CLI tests also verified emitted review JSON.
- Android: SDK platform 36, Gradle 8.13 and ADB confirmed preferred device ABI arm64-v8a. After installing the Rust target standard library, `cargo check --locked -p smrutra-core --target aarch64-linux-android` exited 0. `cargo ndk -t arm64-v8a build --locked -p smrutra-core` stopped at `no such command: ndk`. No NDK was found. No native link, Kotlin binding, APK or device execution was verified.
- Blockers and handoff: review and integrate PR #1 before SM-002. The CLI review is first-review only and the demo due-day projection uses UTC boundaries. Android native integration should provision one pinned NDK and cargo-ndk, then link and run the same vectors through an arm64 binding. JVM fallback needs model/parameter parity. Project license is unresolved. Cargo audit and deny were unavailable. SM-002 can then address token/package, archive hardening, and import staging on user launch.

## 2026-12-14 — SM-RAPID-02 (Section A Preflight) / Antigravity

- Branch / starting SHA: `middle-man` at `bc666f9f734f91b1de17d08021d89f5892f82735` (remote heads checked via `git ls-remote --heads origin`: `main`, `middle-man`, `work/001-foundation`; `work/002-003-rapid` and APK not yet present).
- Scope completed: Section A independent preflight only (read-only host toolchain inspection + Hindi app build/deploy reuse audit + sanitized physical-device ADB preflight). Did not touch Codex's checkout or run any SDK/NDK installs. Section B (Real APK gate) and Section C (Targeted product polish) are **NOT RUN** (gated on Codex APK).
- Existing Hindi app environment (`hindi-textbook-reader\work\android-impl\android`):
  - AGP `8.13.2`, Kotlin `2.3.21`, Compose BOM `2026.01.01`, `compileSdk = 36`, `minSdk = 28`, `targetSdk = 36`, JVM target `17`.
  - Reusable deploy/capture script at `android\tools\deploy.ps1`: loads User-scope `JAVA_HOME`, `ANDROID_HOME`, `GRADLE_USER_HOME`, builds via `.\gradlew.bat`, installs with `adb install -r` (preserving app data), launches via `am start -W`, checks `pidof`, and captures `dumpsys meminfo`/`gfxinfo`, `logcat --pid`, and `exec-out screencap -p`.
- Host toolchain verified (exact paths/versions):
  - User env vars (note: resolve `[Environment]::GetEnvironmentVariable(..., 'User')` in fresh PowerShell sessions if not in process env): `ANDROID_HOME=F:\Android\Sdk`, `GRADLE_USER_HOME=F:\Android\gradle`, `JAVA_HOME=C:\Program Files\Eclipse Adoptium\jdk-21.0.12.101-hotspot`.
  - JDK: Temurin OpenJDK `21.0.12.1+1-LTS` (`C:\Program Files\Eclipse Adoptium\jdk-21.0.12.101-hotspot\bin\java.exe`).
  - Android SDK (`F:\Android\Sdk`): `platform-tools` (`adb.exe` 1.0.41 / `37.0.4-17106620`), `build-tools\35.0.0` & `36.0.0`, `platforms\android-36`, `cmdline-tools\latest`, `licenses`.
  - Gradle: `8.13` cached under `F:\Android\gradle\wrapper\dists\gradle-8.13-bin\5xuhj0ry160q40clulazy9h7d\gradle-8.13` (and `F:\Android\tmp\gradle-dist\gradle-8.13`).
  - Rust (`C:\Users\sinet\.cargo\bin`): `rustc 1.99.0`, `cargo 1.99.0`, `rustup 1.29.1`; installed targets: `aarch64-linux-android`, `wasm32-unknown-unknown`, `x86_64-pc-windows-msvc`. (`CARGO_TARGET_DIR` convention in Hindi app: `F:\FrameFlowDev\CargoTarget`).
- Missing native Android build components (NOT installed by AG; Codex owns install):
  - `F:\Android\Sdk\ndk` directory is absent (no NDK installed yet). Example install command for owner: `& "F:\Android\Sdk\cmdline-tools\latest\bin\sdkmanager.bat" --sdk_root="F:\Android\Sdk" "ndk;<pinned-version>"` (or `android sdk` CLI).
  - `cargo-ndk` is absent from `C:\Users\sinet\.cargo\bin` (`cargo --list` shows no `ndk` subcommand). Example install command for owner: `cargo install --locked cargo-ndk`.
- Physical device preflight (sanitized — no serial or personal identifiers; settings unmodified):
  - Connected & authorized (`device`): HONOR `ALT-LX2`, Android `14` (API `34`), ABIs `arm64-v8a,armeabi-v7a,armeabi`.
  - Display: `720x1610`, `320` dpi (`xhdpi`).
  - Current settings (baseline read-only): `font_scale=1.0`, `animator_duration_scale=1.0`, `transition_animation_scale=1.0`, `window_animation_scale=1.0`, `high_text_contrast_enabled=null`, `accessibility_enabled=0`, `ui_night_mode=2` (dark mode).
  - Test & accessibility capabilities verified: `/system/bin/uiautomator`, `screencap`, `cmd`, `settings`, `wm`, `am`, `pm` available; TalkBack (`com.google.android.marvin.talkback`) and Voice Access (`com.google.android.apps.accessibility.voiceaccess`) installed; Devanagari/Indic fonts present in `/system/fonts` (`NotoSansDevanagari-VF.ttf`, `NotoSansDevanagariUI-VF.ttf`, `NotoSerifDevanagari-VF.ttf`, `NotoSansSinhala-VF.ttf`, `NotoSansTamil-VF.ttf`, `NotoSansBengali-VF.ttf`); IMEs installed (`com.google.android.inputmethod.latin`, `com.touchtype.swiftkey`, `lk.bhasha.helakuru`, Google Voice IME).
- Device tests run: **none** (APK not yet delivered by Codex; no nonexistent app tested).
- Next action: Codex installs pinned NDK + `cargo-ndk` and delivers SM-RAPID-01 APK on `work/002-003-rapid`; then re-invoke AG for SM-RAPID-02 Sections B–D.

## 2026-12-14 — SM-RAPID-01 in progress

- [PR #1 merged](https://github.com/sinethnimsara26/Smrutra/pull/1) at `66046590c9821b9de9841621bb2338083ce8b07e` after a local review. `cargo fmt --check`, `cargo clippy --locked --offline --all-targets -- -D warnings`, `cargo test --locked` (8 passed) and `cargo build --locked --offline` passed at the reviewed foundation head. No GitHub checks were configured.
- [Draft PR #2](https://github.com/sinethnimsara26/Smrutra/pull/2), branch `work/002-003-rapid`. Host `cargo test --locked` passed 12 tests at the rapid milestone. CLI validated 27 demo items; raw JSON and SMR1 stdin produced byte-identical packs with the demo UUID. `cargo build --locked --release -p smrutra-core --target aarch64-linux-android` compiled the Rust library. A final JNI shared library and APK still require the pinned NDK link and Gradle build.
- SDK/Gradle are present. Codex owns the resumable official NDK r27c download and Android builds on this host. Gradle resolved the project model and dependencies, but AAR fetches were interrupted by DNS/connection failures and are being retried. No APK is ready for device or polish work. AG can use its independent preflight without running concurrent installs.

## SM-RAPID-01 — debug APK available for AG

- Source: [2a5fd8bd78889e5f40fb19d548baa8832a025778](https://github.com/sinethnimsara26/Smrutra/commit/2a5fd8bd78889e5f40fb19d548baa8832a025778), [PR #2](https://github.com/sinethnimsara26/Smrutra/pull/2).
- Shared local workspace: `outputs/Smrutra-debug-arm64.apk` in the Codex task folder `2026-12-14/clone-or-open-https-github-com`. Debug, 12,591,982 bytes, SHA-256 `f7bb8ea9b5e814419795174feca6d1da63d089c1ac031ed226d4543fe4d7301c`. Install with `adb install -r Smrutra-debug-arm64.apk`; package `com.smrutra.app`, arm64-v8a, minSdk 26, target 36.
- AAPT verification found the arm64 FSRS JNI library, 27-item demo and BSD notice. Merged manifest has no INTERNET permission. Use Open sample pack, or transfer the sibling `outputs/Smrutra-demo.smrpack` through SAF.
- NDK r27c native link and Gradle :app:assembleDebug passed. Codex connected instrumentation owns the attached device until the follow-up result is posted. Coordinate before starting installs or device work.

## SM-RAPID-01 final verification and device handoff

- Result SHA `2a5fd8bd78889e5f40fb19d548baa8832a025778` on `work/002-003-rapid`. [PR #2](https://github.com/sinethnimsara26/Smrutra/pull/2) awaits integration. The debug APK and demo from the previous handoff are the final files. Demo SHA-256 `e8f01da8fafa80be2b65a12cb2a21aff5faac6259546000bbc097d7b4c195c44`.
- Gate 1: `cargo fmt --check`, `cargo test --locked --offline` (13 passed), `cargo clippy --locked --offline --all-targets -- -D warnings` and `cargo build --locked --offline` passed. CLI raw JSON and SMR1 stdin roundtripped identical 27-item packs and backup inspect is covered. Rust tests covered malformed, truncated, oversized, traversal, symlink, duplicate, checksums, conflict and replay.
- Gates 2–3: `android/build-android.ps1 -Sdk F:/Android/Sdk -DeviceTests -Release` passed with Gradle 8.13, NDK 27.2.12479018 and JDK 21. It linked the arm64 JNI library and ran :app:testDebugUnitTest (2 passed), :app:assembleDebug, :app:connectedDebugAndroidTest (1 passed, 0 failed) and :app:assembleRelease including release vital lint. The physical Android 14 instrumented run verified first, lapse and same-day FSRS-7 vectors, Room reopen and backup/restore, duplicate handling and invalid input rejection. The NDK archive SHA-1 matched official metadata. AAPT verified both arm64 package variants and no INTERNET permission. Debug APK passed `zipalign -c -P 16 -v 4`. Unsigned release APK SHA-256 `4dd591765ce496294dce43efc1357f23bd69f84910324874312f1572b3309c11`.
- Gates 3–4 device smoke: `adb install -r` succeeded. ADB UI verified launch, demo preview and cancel, import, typed answer after both hint levels, assisted summary, and daily progress after force-stop and cold restart. Unit tests verified daily timezone, streak and XP deduplication. The connected test verified XP from actual scheduled recalls.
- AG follow-up: device is available. Broader manual SAF picker/USB, airplane mode, TalkBack, 200% fonts and reduced-motion visual evaluation remain SM-RAPID-02 checks. Original character art is a later phase. Project license and production signing remain open. No public binary release was made.

## 2026-12-14 — SM-PARALLEL-QA / Antigravity

- Branch / starting SHA: `work/parallel-qa` at [`d300300d6bb3f16f079d548baa8832a025778`](https://github.com/sinethnimsara26/Smrutra/commit/d300300d6bb3f16f079d548baa8832a025778) based on `origin/work/002-003-rapid` (`2a5fd8bd78889e5f40fb19d548baa8832a025778`); coordination review published in `coordination/QA-PARALLEL.md` on `middle-man`.
- Scope shipped:
  - `tools/device-qa/run-device-qa.ps1`: PowerShell 5.1 physical-device QA runner (User/Process SDK env discovery, APK SHA-256 + `aapt` manifest/ABI/no-`INTERNET` checks, opt-in `adb install -r` preserving data, `-Launch`, `-CaptureUi` screenshot + `uiautomator dump`, `-Diagnostics` `meminfo`/`gfxinfo`/scoped `logcat`, opt-in 200% font/reduced-motion/high-contrast/airplane-mode checks with guaranteed `finally` restore, sanitized JSON/Markdown reports outside Git).
  - `tools/device-qa/ACCEPTANCE-CHECKLIST.md` & `tools/device-qa/README.md`: interactive acceptance checklist tied to `Screens.kt`/`MainActivity.kt` and existing `OfflineFlowTest.kt`/`StudyDayTest.kt` coverage.
  - Independent read-only source review (`coordination/QA-PARALLEL.md`): identified confirmed P0 `AppController` state/export loss on Activity recreation (`MainActivity.kt:58-78, 142-158, 241`), confirmed P1 `PreferenceSwitch` TalkBack double-focus (`Screens.kt:285-290`), Hindi IME `autoCorrectEnabled = null` leak (`Screens.kt:318`), Study live-region/missing labels (`Screens.kt:195, 311-332`), bottom-nav 200%-font wrapping risk (`Screens.kt:89-99`), and `Store.question()` per-check catalog re-validation (`Store.kt:167-168`), plus device hypotheses for `720x1610`.
- Tests run:
  - PowerShell 5.1 AST parse check on `tools/device-qa/run-device-qa.ps1`: **0 parse errors**.
  - `powershell -ExecutionPolicy Bypass -File .\tools\device-qa\run-device-qa.ps1 -PreflightOnly`: **exited 0** (`PRE-01..04 PASS`, `APK-01`/`RUN-01..02 NOT_RUN`, `MAN-01..02 MANUAL`); sanitized report written outside Git (`%LOCALAPPDATA%\Smrutra\device-qa\20261214-173644\qa-report.md`).
- Handoff / Next action: Codex verified `SM-RAPID-01` and released the device (`d1765e8`). Ready for user to invoke **SM-RAPID-02 Sections B–D** using the verified debug APK (`f7bb8ea9b5e814419795174feca6d1da63d089c1ac031ed226d4543fe4d7301c`) and `tools/device-qa/run-device-qa.ps1`.
