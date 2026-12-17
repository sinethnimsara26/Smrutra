# Android performance guide for Smrutra

Start here when changing Home, lessons, artwork, data access or release packaging. The implementation examples are from `ebcdec3c57621773881fc734ed3e956db73d4413` on PR #10. The [device results and rejected trials](https://github.com/sinethnimsara26/Smrutra/blob/middle-man/coordination/RESOURCE-04.md) live on middle-man. Use the latest accepted build as the control for new work.

**Keep the experience intact.** Preserve source pixels, transition frames, gesture timing, sound, vibration, accessibility, offline operation and saved progress. Remove redundant work first. A lower frame rate, fewer effects, a smaller source image or a shorter celebration changes the workload and cannot demonstrate the same optimization.

## Choose a starting point

| Feature | Start with | Verify first |
| --- | --- | --- |
| Another animated path node | [ActivityMotion.kt](../android/app/src/main/java/com/smrutra/app/ActivityMotion.kt) and [JourneyScreen.kt](../android/app/src/main/java/com/smrutra/app/JourneyScreen.kt) | Phase, scroll, tap targets, drawer coverage, resume |
| New glass action, answer or panel | [GlassSurface.kt](../android/app/src/main/java/com/smrutra/app/GlassSurface.kt) and [Screens.kt](../android/app/src/main/java/com/smrutra/app/Screens.kt) | Stationary motion, pressed state, moving bounds, contrast |
| Character reaction or result | [CastArt.kt](../android/app/src/main/java/com/smrutra/app/CastArt.kt), [MeaningRatingScreen.kt](../android/app/src/main/java/com/smrutra/app/MeaningRatingScreen.kt) and [LessonFinish.kt](../android/app/src/main/java/com/smrutra/app/LessonFinish.kt) | First transition, reverse, final blink, restore, next question |
| New daily activity or grading rule | [Store.kt](../android/app/src/main/java/com/smrutra/app/Store.kt) and [JourneyRecords.kt](../android/app/src/main/java/com/smrutra/app/JourneyRecords.kt) | Query counts, revision, frozen choices, drafts, replay and course isolation |
| New platform dependency or native call | [Gradle release configuration](../android/app/build.gradle.kts) and [release.pro](../android/app/release.pro) | Signed release launch, JNI, persisted names, offline behavior |

### Animate only what moves

- Join the existing `rememberBubbleTicker()` for the path. Register active nodes with `bubbleClock` and remove them on disposal. A single Choreographer callback advances independent seeds using elapsed time and the system motion scale. Never synchronize all bubbles to the same phase. Skip completed, scrolling and fully covered nodes according to the existing visibility rules. Keep partially visible effects alive.
- Compute the next callback from the earliest wake-up across active nodes. The current last visible envelope ends at phase 0.61. If a new effect extends past it, update the sleep boundary and phase tests together. Preserve the early wake margin and reset on disabled motion. Check 0.5×, 1×, 2×, reduced motion and background/resume.
- Keep layout inputs stable. Read animation state in the draw or graphics-layer block that needs it. Cache size-dependent brushes, strokes and static geometry. The dome translates a cached ten-stop `glintBrush` and offsets the draw rectangle back to the original bounds. This preserves the highlight profile without allocating a gradient on each frame.
- Reuse `LivingGlass` and `finishLight`. The refractive field and static lens can outlive a moving glint. Refresh the recorded lens when its geometry, origin, pressure or phase changes. Keep the full-precision hit area independent of lighting. Preserve the pre-Android 13 fallback.
- On Study, Rating, Auxiliary and Summary, wide stationary controls use two strip-sized layers for rim motion. The callback updates translations, respects power saving and stops with the lifecycle. Circular rims use arcs. Home and navigation keep rim updates on Compose's frame clock alongside existing draws. The path's bubble ticker is separate from this rim clock. Recheck both scroll and stationary behavior before switching a new surface to retained layers.

### Choose asset lifetime by use

- Decode read-only, full-size display art off the UI thread using the existing decoder with its older-API fallback. Keep the original sampling policy. Avoid duplicate decoding when a question changes.
- Keep `VictorySheets` at lesson scope. Reuse the same jump and resting bitmaps across questions and results. Keep transition strips scoped to the actual presentation size. The 166 dp question and 240 dp result in the phone test share sheets, while the result strips are twice as tall. Do not reuse a small strip on a larger surface.
- For a predetermined halfway reaction, `ratingAssets` loads the necessary start and end poses and the selected transition. Keep all options available for an unanswered self-rating. A known Good cameo needs ready and good plus the good strip. Easy also needs hard. Hard also needs think. Preserve the reverse pass and the full transform after strip selection ends.
- Once a one-shot result settles and the resting image is available, release references to the jump and transition set. A restored result loads the resting art directly. Keep blinking active. Never recycle a bitmap that a display list may still use. Do not clear the reusable question set after each answer.
- [VictoryRetentionTest](../android/app/src/androidTest/java/com/smrutra/app/VictoryRetentionTest.kt) measured 29,016,064 to 3,096,576 retained bitmap bytes at 240 dp, down 89.3%. That measures references held by the animation. Android controls when GPU caches and process memory actually fall.

### Make data work scale with the requested operation

- Grade inside the existing Room transaction. Fetch the slot by plan ID and ordinal and the item by primary key plus revision. Check course eligibility, membership of the selected and correct choices, and the guarded update count. Use frozen choices when available. Rebuild the bank only for legacy plans missing them. Keep invalid, stale and duplicate answers rejected.
- Build the course path with scoped plan, slot and checkpoint queries. Fetch the library once when daily modes are missing. Reuse that transaction-local snapshot only while writes leave library inputs valid. A new mode that changes those inputs must refresh the affected data. Preserve chronological order, ordinal order, incomplete carry-over, replay isolation and checkpoint identity.
- [AnswerLookupTest](../android/app/src/androidTest/java/com/smrutra/app/AnswerLookupTest.kt) timed ten reads on 4,096 synthetic rows at 1,000.47 ms before and 9.14 ms after. This was a debug in-memory read comparison. [CourseHistoryTest](../android/app/src/androidTest/java/com/smrutra/app/CourseHistoryTest.kt) checks one ordered item read and one slot read over 90 prior days. Assert correctness and query counts in tests. Keep timing comparisons on a matched device.

### Preserve the release configuration

Keep R8 optimization enabled for release. Keep the existing stable-name, enum and native-method rules unless compatibility is established for saved data and JNI. Exercise the actual signed build. A debug suite alone cannot prove release behavior. The APK fell from 68,052,587 to 61,449,779 bytes across the cycle with 544 identical non-profile assets. Compare decoded content and asset hashes separately from compiler profiles, signatures and ZIP layout.

## Experiments to avoid repeating unchanged

| Trial | What happened on the HONOR | When to revisit |
| --- | --- | --- |
| Draw moving glass directly and remove a circular clip | Eight swipes took 8.76 CPU seconds and 16 janky frames. The restored renderer used 8.40 seconds and 10 janky frames in a repeat. | A different invalidation strategy or GPU with a matched scroll trace showing lower cost. |
| Retain every rim on every screen | Stationary questions benefited. Home scroll p95 rose from 14 to 16 ms and from 13 to 15 ms in reverse order. Restoring the Home clock did not eliminate timing variability. | A surface with stationary bounds, or a repeatable interaction win on the new layout. |
| Separate mutable phase streams for orbit, reflection and glyph | More bookkeeping. Home used 15.08 and 16.50 CPU seconds versus 12.59 and 15.16 for the shared phase over roughly 25 seconds. The simpler design also won on drawer and scroll CPU. | An effect with significantly longer independent still periods and a measured net benefit. |
| Convert detailed character art to flat SVG paths | Eight icons already use native vectors. A cheer pose had 43,148 distinct visible colors. A lossless character conversion was not demonstrated. | Original vector source or an exact, cheaper representation with verified edges and motion. |
| Share one finish-star vector and cache confetti | The settled crop matched all 532,800 pixels, but endpoint PSS rose from 176,077 to 199,402 and 203,104 KiB. Timing was variable. | Prove savings over a whole animated lesson, including memory. A matching still alone is insufficient. |
| Disable glass, force cache eviction or drop frames | The isolated solid control took 10.68 CPU seconds and stopped idle motion. It measured the cost of a different experience. Forced eviction can push work into the next interaction. | Use simplified controls only to diagnose costs. Keep them out of shipping comparisons. |

## Reproduce a comparison

1. Record the baseline and candidate Git SHAs, installed APK SHA-256, build variant, device, Android version, refresh rate, brightness, motion and power settings, day/wardrobe, course, plan state and fixture. Use the same signing and native inputs. Use [Android setup](ANDROID.md) for prerequisites and device isolation.
2. Compare release with release. Reserve the debug audit build for behavior checks. Use the isolated `com.smrutra.app.audit` with a signed release built with `-PauditSandbox` and without `-PauditSolidChrome` for scored trials. Never run synthetic grading against personal data. Recheck gesture coordinates if display size, font scale or layout changes.
3. Run [Measure-Resources.ps1](../tools/Measure-Resources.ps1) from the repository root. The script measures the foreground screen. Prepare each state separately. The original scroll and demo gestures assume a 720×1610 HONOR.

```powershell
# Run each line only after setting up its indicated screen.
# Home, five seconds after a cold launch
./tools/Measure-Resources.ps1 -Workload Idle -Seconds 25
# Drawer, two seconds after opening
./tools/Measure-Resources.ps1 -Workload Idle -Seconds 12
# Home again, drawer closed, four paired swipes
./tools/Measure-Resources.ps1 -Workload Scroll
# Isolated demo library, first Compass question, untouched
./tools/Measure-Resources.ps1 -Package com.smrutra.app.audit -Workload Idle -Seconds 15
# Same fresh question. This submits four synthetic answers and waits through the results.
./tools/Measure-Resources.ps1 -Package com.smrutra.app.audit -Workload DemoLesson
```

4. Repeat with fresh equivalent state, then reverse build order. Reject runs with a focus switch, restart, changed workload, failed score check or missing counters. The demo must finish at 4/4 and 100%. Check the actual number of rendered frames. Ignore frame percentiles from zero-frame intervals.
5. Compare process CPU seconds per elapsed second (`cores`) for fixed windows and CPU seconds per completed task for equal work. Inspect main and RenderThread separately. Both are already in process CPU. Read endpoint TOTAL PSS in KiB separately from peak memory, retained bitmap bytes and purgeable GPU cache. Calculate savings as `100 × (baseline mean − candidate mean) / baseline mean`. Keep the raw samples and report variation. Never add CPU and memory percentages or infer battery savings.
6. Check p50, p95, p99 and missed deadlines, then inspect screenshots and motion recordings on a synthetic fixture. The historical answer crop was 720×740 at (0,690). The highlights moved on 18 rows. Use this only for the same layout. Verify text, touch, transitions, reverse motion, reduced motion, foreground return, feedback cues and restore. Publish only sanitized synthetic evidence per the coordination rules.
7. Run affected tests, including [motion and placement](../android/app/src/test/java/com/smrutra/app/JourneyPopupPositionTest.kt) and [cast selection](../android/app/src/test/java/com/smrutra/app/CastArtTest.kt). Verify release launch and offline behavior. Preserve user data on in-place upgrades. Restore device settings and remove temporary test packages. Attach results and the exact SHA to the handoff.

## Historical reference, 17 December 2026

Original `c927c33` versus installed `ebcdec3`, Android 14. Two samples per build except one original scroll. The table uses CPU rate and endpoint PSS. These are observations from one device, not guaranteed budgets.

| Workload | CPU rate saved | PSS saved |
| --- | ---: | ---: |
| Animated Home | 31.7% | 21.2% |
| Open drawer | 32.9% | 27.4% |
| Eight swipes | 17.6% | 18.1% |

The cycle closed at the owner's request. The 50% whole-app target was not demonstrated. Earlier question and demo runs belong to the revisions listed in the benchmark record. Do not attribute an intermediate result to the installed release.

### Copy into the next feature handoff

- Baseline and candidate commits, APK hashes, fixture and device state
- Existing technique reused, suspected cost and single change under test
- Repeated elapsed time, CPU, PSS, frames, p95 and jank by workload
- Functional, visual, accessibility and offline checks, with evidence links
- Regressions, uncertainty, decision to keep or revert, and reason to revisit
