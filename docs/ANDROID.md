# Smrutra Android development build

On the Windows build host use JDK 21, Gradle 8.13 (wrapper supplied), SDK platform 36, Build Tools 35.0.0 or newer, and the pinned Android NDK r27c (27.2.12479018). The device build uses arm64-v8a, minSdk 26 and package ID `com.smrutra.app`. The Gradle distribution is checksummed by the wrapper. The Windows NDK r27c archive SHA-1 from the official release is `ac5f7762764b1f15341094e148ad4f847d050c38`. Install the matching Rust target once:

```powershell
rustup target add aarch64-linux-android
./android/build-android.ps1 -Sdk F:/Android/Sdk -DeviceTests
```

The script links the Rust JNI library with the NDK's API 26 Clang wrapper, builds the demo asset from the Rust CLI, runs Gradle unit tests, and assembles the debug APK. Omit `-DeviceTests` to skip ADB instrumentation. Add `-Release` to verify unsigned release packaging. For a populated local Gradle cache, set `GRADLE_USER_HOME` or supply the cached 8.13 `gradle.bat` via `-Gradle`.

Use the debug APK from `android/app/build/outputs/apk/debug/app-debug.apk` for local testing. The repo has no app signing keys.

```powershell
adb install -r android/app/build/outputs/apk/debug/app-debug.apk
cargo run --locked -p smrutra -- pack specs/fixtures/demo-v1.json demo.smrpack
adb push demo.smrpack /sdcard/Download/Smrutra-demo.smrpack
```

On first launch use **Open sample pack** to preview the bundled copy, or use **Import a pack** and select the transferred file. A second import should show every item unchanged. Use **Study new items** or **Review due items** to practice. Try a length hint, a letter hint, a revealed answer, and an unaided rated answer. **Settings** contains the backup export and restore actions. Restore previews the backup before replacing the local library and shows an explicit replacement confirmation.

## Review and backup invariants

The Room transaction writes an event and its new memory state together. Duplicate event IDs return the recorded event. UTC seconds are canonical and the device's local date at review time supplies an epoch day for elapsed FSRS study days and daily progress. Travel across the date line clamps negative elapsed study days to zero. Absolute time governs due availability even if the zone changes. Reviews preceding an item's last timestamp are rejected with a device-time message.

First Again schedules a five-minute learning step, and a subsequent Again a ten-minute relearning step. First Hard schedules fifteen minutes. Other responses use the actual FSRS-7 fractional interval converted to seconds with a one-minute floor. All scheduled ratings use the upstream FSRS transition and save both stability values and difficulty. A correct attempt made with help, recognition, and immediate rehearsal produce no schedule or XP. XP is once per item per local study day for correct scheduled unaided recall. A process restart resumes from persisted reviews, with any unfinished question safely restarted.

Logical backups contain the validated catalog, review events (including scheduler states), and settings. On import the Rust core validates hashes and replays the recorded events against the pinned FSRS model before Room commits the replacement. Latest states and XP are reconstructed from those events. Use `smrutra backup-inspect FILE.smrbackup` on PC to check a backup and summarize its contents.

## Device checks

The connected instrumentation test covers Android's merged INTERNET permission, the linked native library, first and subsequent FSRS transitions, independent sense state, Hindi clusters, duplicate import and review, persisted Room state after reopen, logical backup roundtrip and malformed import rollback. For physical UI checks, verify USB/SAF import and export, full backup restore preview, actual typing and IME, font scaling to 200%, TalkBack labels, reduced motion, accessibility contrast, and restarting after force-stop. Test airplane mode only with the device owner's consent and restore its original settings.
