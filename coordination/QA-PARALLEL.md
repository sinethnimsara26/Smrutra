# SM-PARALLEL-QA — Toolkit Checkpoint & Source Review

- **Date:** 2026-12-14
- **Toolkit branch:** `work/parallel-qa` at `d300300d6bb3f16f079d548baa8832a025778` (based on `origin/work/002-003-rapid` `2a5fd8bd78889e5f40fb19d548baa8832a025778`)
- **Toolkit files (unique paths, zero edits to Codex app files):**
  - `tools/device-qa/run-device-qa.ps1`
  - `tools/device-qa/ACCEPTANCE-CHECKLIST.md`
  - `tools/device-qa/README.md`

---

## 1. Toolkit Verification & Limitations

- **PowerShell 5.1 syntax check:** `[System.Management.Automation.Language.Parser]::ParseFile` on `tools/device-qa/run-device-qa.ps1` reported **0 parse errors**.
- **Safe device preflight run:** `powershell -ExecutionPolicy Bypass -File .\tools\device-qa\run-device-qa.ps1 -PreflightOnly` exited `0` against the attached HONOR `ALT-LX2` (Android 14 / API 34, `arm64-v8a`, `720x1610` @ `320` dpi), generating sanitized reports outside Git under `%LOCALAPPDATA%\Smrutra\device-qa\20261214-173644\qa-report.{md,json}`.
  - Note: Host PowerShell execution policy requires `-ExecutionPolicy Bypass` (documented in `tools/device-qa/README.md`).
- **Observed concurrent milestone during preflight:** `pm list packages com.smrutra.app` showed `com.smrutra.app` newly installed (`2026-12-14 17:36:41`) and `middle-man` commit `7013332` announced Codex's debug APK (`outputs/Smrutra-debug-arm64.apk`, SHA-256 `f7bb8ea9b5e814419795174feca6d1da63d089c1ac031ed226d4543fe4d7301c`) with connected tests running. Per `SM-PARALLEL-QA`, AG stopped device interaction immediately after preflight and did **not** run `-Install`, `-Launch`, or app tests yet.
- **Limitations:** Runner does not perform blind coordinate taps for SAF file pickers, IME input, or TalkBack gestures; those remain manual steps in `tools/device-qa/ACCEPTANCE-CHECKLIST.md`.

---

## 2. Independent Source Review (`2a5fd8bd78889e5f40fb19d548baa8832a025778`)

### P0 — State Loss Across Activity Recreation & SAF Export
- **Confirmed** — `MainActivity.kt:58-78, 241`: `SmrutraApp()` instantiates `AppController` via `remember { AppController(...) }` instead of a `ViewModel` / `SavedStateHandle` / `rememberSaveable`.
  - **Reproducible case 1 (Study loss):** Mid-session in `Page.Study`, rotating the screen, toggling 200% font scale, or letting Android recreate the Activity drops `page` back to `Page.Today`, clearing `queue`, `card`, `results`, `pendingImport`, and `pendingRestore`.
  - **Reproducible case 2 (Silent export failure):** `prepareBackup` (`MainActivity.kt:142-145, 265`) holds exported bytes only in `private var backup: ByteArray?` before launching `CreateDocument`. If `MainActivity` is recreated while the system SAF file picker is foregrounded (e.g. low-RAM / orientation change), `backup` becomes `null` and `saveBackup(uri)` (`MainActivity.kt:147-158`) silently returns without writing the file or notifying the user.
  - **Proposed fix (Codex or AG in SM-RAPID-02):** Move `AppController` state into an AndroidX `ViewModel` (or `SavedStateHandle` + `rememberSaveable` for study queue/card/page, and write export bytes to a cache file or generate them inside `saveBackup(uri)` after `CreateDocument` returns).

### P1 — Accessibility & Layout on `720x1610` (`360dp x 805dp`) / 200% Font Scale
1. **Confirmed — Double-focus & small-Row switch semantics (`Screens.kt:285-290`):** `PreferenceSwitch` places `Text(label)` and `Switch(..., modifier = Modifier.semantics { contentDescription = label })` side-by-side without `Modifier.toggleable(value = checked, role = Role.Switch, onValueChange = onChange)` on the `Row`. TalkBack users hear two consecutive `"Reduce motion"` focus stops instead of one unified switch row, and tapping the label text does not toggle the switch.
   - **Fix (AG polish):** Apply `.toggleable(value = checked, enabled = enabled, role = Role.Switch, onValueChange = onChange)` on the `Row` (with `padding` / `heightIn(min = 52.dp)`) and `clearAndSetSemantics {}` on the inner `Switch` (passing `onCheckedChange = null` to `Switch`).
2. **Confirmed — Study Hindi/non-English IME autocorrect leak (`Screens.kt:318`):** `KeyboardOptions(..., autoCorrectEnabled = if (card.item.language.substringBefore('-').equals("en", true)) false else null)` disables autocorrect only for `"en"`, leaving `null` (platform default) for Hindi (`"hi"`) and other languages, allowing Gboard/SwiftKey suggestion strips/autocorrect to modify or reveal Devanagari recall answers (`क्षमता`, `पानी`, `धन्यवाद`).
   - **Fix (AG polish):** Set `autoCorrectEnabled = false` unconditionally (and `KeyboardType.Text`) for recall input in `Study`.
3. **Confirmed — TalkBack focus & context loss on `Check answer` (`Screens.kt:311-332`):** Submitting an answer removes the input `OutlinedTextField` + `"Check answer"` button from composition while swapping in the feedback `Panel`. While `Text` has `LiveRegionMode.Polite`, `feedback.getString("answer")` (`Screens.kt:329`) and `examples` (`Screens.kt:331`) lack spoken field prefixes (`"Answer: ..."`, `"Example: ..."`), and `LinearProgressIndicator` (`Screens.kt:195`) has no `contentDescription`.
4. **Confirmed — Bottom nav label wrapping risk at 200% font scale (`Screens.kt:89-99`):** Three `TextButton`s with `Modifier.weight(1f)` on a `360dp` screen (`~112dp` each minus default `TextButton` horizontal padding) render `"Settings"` without `maxLines = 1` / `overflow` protection or `NavigationBarItem` semantics (`Role.Tab`).
5. **Hypothesis (needs physical device verification) — Library search + IME + bottomBar squeeze (`Screens.kt:106, 209-249`):** `Scaffold` retains `bottomBar` on `Page.Library` while the body uses `.padding(insets).imePadding()`. On `720x1610` with Gboard open and 200% font scale, `Search words and meanings` results may be squeezed into a tiny viewport, and `LibraryScreen` detail `AlertDialog` (`Screens.kt:251-258`) may clip or require scrolling for multi-example entries.
6. **Hypothesis (needs physical device verification) — Disabled button contrast (`Screens.kt:64-71, 162-169, 200`):** Hardcoded `night` `darkColorScheme` has strong active contrast (`#F0F4F3` on `#10171C`), but Material3 default disabled alpha (`0.12f` container / `0.38f` content) on `"Review due items"` when `due.isEmpty()` and `high_text_contrast_enabled=1` should be checked visually on `ALT-LX2`.
7. **Hypothesis (needs physical device verification) — Devanagari matra/conjunct line height (`Screens.kt:306, 329`):** `क्ष＿＿` (`titleLarge`) and `क्षमता` / `धन्यवाद` (`headlineMedium`) should be inspected at 200% font scale on HONOR `NotoSansDevanagari-VF.ttf` for vertical ascender/descender clipping.

### P1 — Performance / Ergonomics on Larger Packs
- **Confirmed — Per-keystroke / per-hint full-catalog JNI validation (`Store.kt:167-168`, `crates/android-ffi/src/lib.rs:76-82`):** `Store.question()` serializes the entire `Catalog.payload` string on every hint tap and answer check, and Rust `run(2, ...)` runs `request.content.validate()?` across every entry/sense in the catalog each time. Safe for the 27-item demo; will add noticeable UI latency if a user imports hundreds of items (hypothesis for larger packs — defer optimization unless needed, or cache validated catalog in Rust/Kotlin).
- **Verified OK (no defect found):**
  - `Store.applyRestore` (`Store.kt:216-227`) runs `clearEvents`, `clearMemory`, `writeContent`, `writeEvent`, `put(settings)` inside a single Room `withTransaction`.
  - `crates/android-ffi/src/lib.rs:131-155` wraps JNI in `std::panic::catch_unwind`, enforces `MAX_PACKAGE` / `MAX_BACKUP + 16 KiB` matching `MainActivity.kt:111`, and `MainActivity.kt:95` catches `LinkageError`.
  - `crates/core/src/review.rs:111-118, 182` clamps negative elapsed days on westward date-line travel and validates `study_day` within `±1` of `utc_day`.

---

## 3. Recommended Split
- **Codex (if touching before merge) or AG in SM-RAPID-02 B–D:** P0 `AppController` `ViewModel` / export survival fix (`MainActivity.kt`).
- **AG in SM-RAPID-02 B–D (after Codex posts connected-test handoff):** Real-device execution of `tools/device-qa/run-device-qa.ps1` + `ACCEPTANCE-CHECKLIST.md`, screenshot inspection on `720x1610` at 100%/200% font scale, and targeted accessibility/UI fixes (`PreferenceSwitch` `toggleable`, `autoCorrectEnabled = false`, TalkBack labels/progress semantics, bottom nav / dialog / contrast polish).
