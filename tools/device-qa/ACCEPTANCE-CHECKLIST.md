# Smrutra Physical-Device Acceptance Checklist

Tied directly to the published Android implementation (`MainActivity.kt`, `Screens.kt`, `Store.kt`, `Native.kt`) and existing automated tests (`OfflineFlowTest.kt`, `StudyDayTest.kt`).

## What Automated Tests Already Cover (Do Not Duplicate Manually)

| Gate | Covered by | Exact scope |
|---|---|---|
| No `INTERNET` permission | `OfflineFlowTest.kt:19-20` & `build-android.ps1:43-46` | Verified in merged manifest & APK |
| Native `arm64-v8a` JNI load + FSRS-7 parity | `OfflineFlowTest.kt:37-69` | First hinted/no-schedule, first Good, restart DB, lapse Again (`+600s`), recovered Good |
| Polysemy / independent sense state | `OfflineFlowTest.kt:45` | `item-bank-finance` reviewed while `item-bank-river` stays new |
| Hindi cluster hint (`क्ष＿＿`) | `OfflineFlowTest.kt:33-34` | `item-capacity-ability` length/letter hint |
| Duplicate import & duplicate event ID | `OfflineFlowTest.kt:31-32, 47-48` | Second `demo.smrpack` preview = 0 added / 27 unchanged; duplicate `eventId` returns prior event |
| Backwards device clock rejection | `OfflineFlowTest.kt:75-80` | `now < last` throws `IllegalArgumentException`, zero events written |
| Logical backup roundtrip & malformed rollback | `OfflineFlowTest.kt:70-87` | Export/preview/applyRestore + truncated `.smrpack` rollback |
| Local study day / midnight / streak / XP dedup | `StudyDayTest.kt:9-22` | `Asia/Colombo` vs `UTC` boundary, `calculateStreak`, `xpKeys` |

---

## Physical-Device Acceptance Matrix (720x1610 xhdpi / Android 14 / `arm64-v8a`)

Record **PASS / FAIL / NOT_RUN** per run. Do not commit screenshots or logs containing personal files or device serials.

### 1. First Launch, Sample Pack & USB/SAF Import
- [ ] **Today empty state** (`Screens.kt:177-183`): Verify **"Start your vocabulary library"**, **"Import a pack"**, and **"Open sample pack"** render cleanly without clipping.
- [ ] **Bundled sample preview** (`MainActivity.kt:120-126`, `Screens.kt:116-124`): Tap **"Open sample pack"** -> **Import preview** dialog shows `27 new · 0 updated · 0 unchanged`. Tap **"Apply import"** -> snackbar **"Content imported."** and Today updates to `0 of 5 items practiced`, `0 due`, **"Study new items (27)"**.
- [ ] **USB/MTP + SAF `.smrpack` import** (`MainActivity.kt:242-244, 263`): Stage a synthetic pack via `run-device-qa.ps1 -StageFixture -FixturePath ...`, tap **"Import a pack"**, pick via Android Files picker. Verify preview counts, apply, and re-import same file -> **`0 new · 0 updated · 27 unchanged`** and snackbar **"Your library already has this content."**
- [ ] **Revision update preservation**: Import a pack where one sense has `revision: 2` while retaining prior review history -> confirm **Import preview** shows `1 updated` and existing XP/due state is preserved (`"Existing review history is kept."`).
- [ ] **Malformed archive rollback**: Pick a truncated/corrupted `.smrpack` via SAF -> snackbar error appears, `busy` returns to `false`, existing library & history stay intact.

### 2. Study Flow, Hints, Polysemy, Native FSRS & Persistence
- [ ] **Polysemy distinction** (`Screens.kt:304`): Start **"Study new items"**; verify `"bank"` finance vs river senses present distinct meanings and schedule independently.
- [ ] **Length & letter clues** (`Screens.kt:321`, `MainActivity.kt:174-181`): Tap **"Show word length"** (`hintLevel = 1`), then **"Show letter clues"** (`hintLevel = 2`). Verify `क्ष＿＿` renders cleanly on `item-capacity-ability` without Devanagari matra/conjunct clipping.
- [ ] **Hinted correct answer** (`MainActivity.kt:192`, `Screens.kt:326, 334-336`): Submit correct answer after a clue -> shows **"Correct with a clue"**, awards **0 XP** and **no FSRS schedule**, offers **"Practice once more"** (`rehearsal`) and **"Next item"**.
- [ ] **Wrong / Revealed answer** (`MainActivity.kt:191`, `Screens.kt:326, 334-336`): Submit wrong answer -> **"Not quite"** (auto-rated `again`, `+5 min` due); tap **"Reveal answer"** -> **"Answer revealed"** (auto-rated `again`).
- [ ] **Unaided recall & FSRS rating** (`Screens.kt:340-352`): Answer unaided -> **Again / Hard / Good / Easy** buttons appear -> tap **Good** (`+10 XP` once per item per local day).
- [ ] **Session summary** (`Screens.kt:358-367`): Complete or tap **"End session"** -> **Session complete** shows correct/assisted/missed counts.
- [ ] **Due times & process death**: Force-stop (`adb shell am force-stop com.smrutra.app`) after saving a review, relaunch -> verify persisted XP, daily progress, and due count match pre-kill state. Verify **"Review due items"** enables once `due_utc_seconds <= now` (15s ticker or reopen).
- [ ] **Configuration change / backgrounding check** (known risk in `MainActivity.kt:241`): Rotate device or switch apps mid-card -> record whether in-progress card state resets back to `Today` (expected P0 gap unless `AppController` moves to `ViewModel`).

### 3. Backup Export & Restore Preview
- [ ] **Export `.smrbackup`** (`Screens.kt:279`, `MainActivity.kt:142-158`): Open **Settings** -> **"Export backup"** -> save via SAF `CreateDocument`. Pull/inspect with PC CLI `cargo run --locked -p smrutra -- backup-inspect FILE.smrbackup`.
- [ ] **Restore preview & cancellation** (`Screens.kt:125-133, 280`): Tap **"Restore backup"** -> confirm **"Replace local library?"** shows exact review count -> tap **"Keep current data"** -> verify zero changes.
- [ ] **Restore replacement**: Complete **"Replace and restore"** -> verify snackbar **"Backup restored."**, events, due items, XP, and settings match backup.
- [ ] **Malformed backup**: Pick a truncated `.smrbackup` -> snackbar error, existing library untouched.

### 4. Keyboard/IME, Hindi Shaping, Accessibility & 720x1610 Display
- [ ] **Hindi IME & shaping**: Switch Gboard/SwiftKey to Hindi/Devanagari and type `क्षमता`, `पानी`, `धन्यवाद` into `"Your answer"` (`Screens.kt:316-319`). Check IME `Done` action submits, `imePadding()` keeps input/Check button reachable, and note whether predictive autocorrect leaks hints (cf. `autoCorrectEnabled = null` for `"hi"` at `Screens.kt:318`).
- [ ] **Library search with IME open** (`Screens.kt:235-238`): On **Library**, tap **"Search words and meanings"**; verify `Scaffold` bottom bar + `imePadding()` doesn't squeeze results excessively on `720x1610`.
- [ ] **200% font scale** (`run-device-qa.ps1 -Launch -CaptureUi -TestFontScale200`): Inspect **Today**, **Library**, **Settings**, **Study**, **Summary**, and bottom nav tabs (`"Today"`, `"Library"`, `"Settings"`) for wrapping, clipping, or off-screen dialog buttons.
- [ ] **Dark contrast & High Contrast** (`-TestHighContrast`): Verify dark palette (`#10171C` / `#182229` / `#F0F4F3`) readability and check disabled button legibility (`Review due items` when 0 due).
- [ ] **Reduced motion** (`-TestReducedMotion` + in-app **Reduce motion** switch): Verify progress bar and transitions respect reduced motion.
- [ ] **TalkBack navigation** (`com.google.android.marvin.talkback`): Swipe through **Today**, **Library**, **Settings** (`PreferenceSwitch` double-focus check at `Screens.kt:285-290`), **Study** (live region announcements on hint & feedback), and verify all tap targets >= `48dp`.
- [ ] **Offline verification** (`-TestAirplaneMode -ConfirmAirplaneMode`): Confirm zero network calls/errors across import, study, and backup export/restore while offline; verify airplane mode is restored afterward.
