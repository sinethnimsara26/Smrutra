# Smrutra Android development build

Before changing Android features, read the [performance guide](ANDROID-PERFORMANCE.md) for reusable patterns, rejected experiments and device checks.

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

### Repeatable foundation audit

Run the build script above with both -DeviceTests and -Release. The connected phase uses -PauditSandbox and targets disposable com.smrutra.app.audit. Gradle removes test packages afterwards. Avoid invoking connectedDebugAndroidTest directly without that property on a populated phone. The subsequent build produces the normal app. For UI trials copy the sandbox APK aside before building the normal variant, or rebuild with -PauditSandbox :app:assembleDebug after saving the normal artifact. Use synthetic packs and the device-qa checklist. Keep logs, backups and screenshots local.

Activity recreation retains the controller, including drafts, queue and previews. After process loss, restart uncommitted study and preview work. Committed events stay in Room. For CreateDocument only the operation ID travels in saved state. The exact snapshot lives in private no-backup storage. Verify the provider's bytes after closing, remove staged data on completion or cancellation, and expire abandoned files after a day on controller startup. Providers denying readback produce a warning. If the process dies during writing, discard the potentially incomplete destination and export again.

AuditTest compares five warm question calls per path after warm-up (median microseconds logged under SmrutraTiming). It builds synthetic in-memory libraries of 27, 1000 and 5000 single-sense entries. applyUs measures Room application only. The full catalog is validated at import/restore. Question and review still validate a selected sense through Rust and compare the stored payload to invalidate cached slices. Reading the payload still scales with catalog size. These timings exclude Compose rendering and are not frame benchmarks.

### Learning experience

The dark palette uses solid reading surfaces, mint for the primary action and a neutral outline for secondary actions. Keep one primary training action on Today, show text alongside navigation icons, and give large text two rows of navigation when needed. Study feedback uses words and keeps the answer hidden until check or reveal. Meera, Kabir and Tara are provisional local guides with stable IDs and vector-style fallback faces.

Today orders due items first and fills the remaining daily goal with new items, with a 12-item session cap. When the goal is met and no review is due, extra new practice is optional. Search indexes vocabulary and meanings once per library snapshot and groups matching senses under the same displayed word and language.

A level advances every 100 XP. Existing XP rules award 10 XP once per sense and local study day for qualifying unaided recall. The daily goal counts distinct practiced senses including supported attempts. Achievements use saved review history for first qualifying recall, ten distinct qualifying senses and seven distinct practice days. A restore recomputes all progression from restored history. The scheduler, database schema and backup format are unchanged. Two demo senses have additive examples at revision 2.

### Identity and device feedback

The app-facing name is स्मृत्र (Smṛtra). Android renders the Devanagari text and the phone activity requests portrait orientation. Android 16 can disregard an orientation request on large screens. Navigation uses original SVG source files in assets/icons. Run tools/generate-identity-icons.ps1 to regenerate the checked-in 24-unit VectorDrawables. Lavender marks primary actions, mint green correct recall, amber assisted recall and XP, rose corrections and sky blue language accents. Surfaces use static shaded panels behind opaque text.

Study events are dispatched from controller transitions. Ratings, review history and achievements continue to use the existing Rust and Room paths. Short, original WAV clips are generated with tools/generate-feedback-audio.ps1. The foreground SoundPool releases on pause. Android performs haptics through the active view with platform preferences respected. Sound defaults off and the sound toggle and volume are stored locally on each device. Existing backups transfer learning data, haptics and motion settings. They retain the destination device sound settings so a restore cannot enable sound unexpectedly.

The existing provisional guide registry uses eight runtime placeholder presets and a 104-ID taxonomy shared by each guide. The contract records expression, gesture, variant, revision, anchor, asset path, hash, provenance and accessible copy. Actual pose assets require a later art approval.
# Named decks and logical backup v2

Room schema 2 adds stable UUID deck definitions and a membership row for each scheduled item. The explicit migration creates deterministic language decks for existing items. Import preview can route newly added senses into an existing or newly named deck. Existing item IDs, memberships, review history and schedules survive revisions and repeated imports. Library deck filters and sense detail expose rename and move actions.

The portable archive wrapper remains v1. The nested logical backup schema is v2 when it contains deck definitions and memberships. Rust verifies one known deck membership per item, UUID validity and uniqueness, names, content, review events and schedules before Android applies the transaction. V1 backups restore into deterministic language decks. Content packs remain compatible across SMR1 and SMR2. The updated CLI reports the logical schema version and deck definitions in `backup-inspect`.

The default recall screen uses Rust-generated fixed letters and reconstructs the candidate from the editable blanks before Rust validates it. Locked punctuation stays in place. The full-answer field supports different accepted variants and native Indic input. For scheduled practice without supplied clues, enable **Start recall without clues** in **Settings → Study** before beginning the session. Any shown letter clue remains assistance even after switching input fields.
