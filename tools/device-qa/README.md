# Smrutra Device QA Toolkit (`tools/device-qa`)

PowerShell 5.1-compatible runner and physical-device acceptance checklist for testing `com.smrutra.app` on an attached Android device without interfering with Gradle/NDK builds or wiping app data.

## Quick Commands

### 1. Safe Preflight / Dry-Run (Works Without an APK)
Checks `adb.exe` / `aapt.exe` discovery (inheriting User-scope `ANDROID_HOME`, `JAVA_HOME`, `GRADLE_USER_HOME`), connected device properties, Devanagari fonts, IMEs, TalkBack presence, and baseline settings without modifying anything on the phone:

```powershell
powershell -ExecutionPolicy Bypass -File .\tools\device-qa\run-device-qa.ps1 -PreflightOnly
```

Reports are written outside Git to `%LOCALAPPDATA%\Smrutra\device-qa\<timestamp>\qa-report.md` (and `qa-report.json`), with device serials redacted.

### 2. Verify APK, Install (`-r`, Preserving Data), Launch & Capture Diagnostics
Once `android\build-android.ps1` produces `android\app\build\outputs\apk\debug\app-debug.apk`:

```powershell
powershell -ExecutionPolicy Bypass -File .\tools\device-qa\run-device-qa.ps1 `
    -ApkPath .\android\app\build\outputs\apk\debug\app-debug.apk `
    -Install -Launch -CaptureUi -Diagnostics
```

### 3. Stage Synthetic `.smrpack` Fixture to `/sdcard/Download/`
```powershell
cargo run --locked -p smrutra -- pack .\specs\fixtures\demo-v1.json "$env:TEMP\demo.smrpack"
powershell -ExecutionPolicy Bypass -File .\tools\device-qa\run-device-qa.ps1 `
    -StageFixture -FixturePath "$env:TEMP\demo.smrpack"
```

### 4. Opt-In Accessibility / Offline Environment Sweeps
All setting overrides record baseline values first and **always restore them in a `finally` block**:

```powershell
# 200% font scale + reduced motion + high contrast capture:
powershell -ExecutionPolicy Bypass -File .\tools\device-qa\run-device-qa.ps1 `
    -Launch -CaptureUi -TestFontScale200 -TestReducedMotion -TestHighContrast

# Offline check (requires explicit -ConfirmAirplaneMode consent flag):
powershell -ExecutionPolicy Bypass -File .\tools\device-qa\run-device-qa.ps1 `
    -Launch -TestAirplaneMode -ConfirmAirplaneMode
```

## Safety Guardrails
- **Never uninstalls or clears app data** (uses `adb install -r` only when `-Install` is passed).
- **Never modifies global settings unless explicitly requested** via `-TestFontScale200`, `-TestReducedMotion`, `-TestHighContrast`, or `-TestAirplaneMode -ConfirmAirplaneMode`.
- **Never performs blind coordinate taps**; interactive SAF, IME, and TalkBack flows follow `tools\device-qa\ACCEPTANCE-CHECKLIST.md`.
- **Never writes device serials or output artifacts into the Git repo** (`OutDir` defaults to `%LOCALAPPDATA%\Smrutra\device-qa\`).
