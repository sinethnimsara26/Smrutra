# Resource checkpoint for PR #10

Owner requested pure optimization while preserving animation and visual quality. Target remains open. Release 41d8bf59e0657ddec70c1ae38f86d01beb167028 reuses question animation strips, isolates rim and orbit invalidation, caches shader output, skips resting or covered work and enables R8.

HONOR Android 14, same course, same main data, arm64. Cold start, wait 5s, measure Home 25s, open drawer, settle 2s, measure 12s. Close, then four paired swipes using tools/Measure-Resources.ps1. Process CPU seconds divided by elapsed seconds, endpoint PSS KiB and gfxinfo. Control c927c33 repeated after candidate. No battery or GPU energy claims.

|Build and view|CPU cores|PSS KiB|p95 ms|Janky / frames|
|---|---:|---:|---:|---:|
|Control Home|.847|112525|29|0/1529|
|Repeat Home|.766|127341|32|0/1532|
|Candidate Home|.621|86033|18|21/1454|
|Control drawer|.592|141309|13|1/969|
|Repeat drawer|.590|139924|13|0/967|
|Candidate drawer|.412|103309|12|5/746|
|Repeat scroll|.890|107934|17|10/959|
|Candidate scroll|.794|83433|16|12/975|

Before APK 8400ecec831dddd2c0818fc8b244ce81908be15b3373215d32fcfb1085804da5. After APK 79016aac421ce2d673490a4aa82eecd0fa1977124509f3a20784236a2ba816d7 verified on device. Only main installed before and after. In-place updates, no main data wipe. Airplane mode off, on during isolated tests, restored off. Both audit packages removed. Unit 33 passed, offline audit 18 passed, release assembled. All 544 non-profile assets hash-identical. No new visual approval inferred.

Next isolate RenderThread and scroll invalidation, check frame deadline misses and compare full lessons on isolated release data. Simpleperf unavailable on this device. Faster percentiles alone do not establish equal smoothness or 50 percent savings.

## Scroll renderer experiment

Benchmark revision e4fb9c821cc0f3289181f36229bbc66649fa794e separates CPU counters for main and RenderThread. Rejected direct drawing during lens movement with one fewer circular clip. Eight swipes consumed 8.76 CPU seconds including 4.49 renderer, 3.04 main, 16/959 janky. Previous release repeated after restoring it took 8.40 CPU seconds including 3.89 renderer, 3.22 main and 10/960 janky. Single runs with different warmup are directional. APK hash before and after matched 79016aac, no settings or data cleared. Goal still open.

## Finish animation retention

Implementation 7fea0dcf8460e5d58dc7da9044b8ce65049b22f3. One-shot finish animation releases the jump sheet and 13 bridges after settling and uses only the resting atlas on restore. Questions keep their reusable set. On HONOR the isolated VictoryRetentionTest at 240 dp reported 29,016,064 bytes live in the art set at playback and 3,096,576 retained at rest (89.3% less). This counts bitmap allocationByteCount in the asset holder, not OS reclamation or whole-process PSS. Unit 33 passed, airplane-mode audit 19 passed, targeted rerun passed. Release signed and launched, all 544 assets identical to original. Before 79016aac, after 1d36bf4e4feb8f25f1e697be8eae3b7d238e6b2b1a9ad16b1d59cef12fa9a1e1. Airplane mode off before and after, audit packages removed, main updated in place. Overall 50% target still open. Need matched full lesson PSS and CPU, plus further rendering work.

## Complete lesson measurements

Implementation 7214ec75021da03d484cb118a21643ee15efd4b8. The known halfway reaction loads its starting poses and just its own transition strip. Unanswered self-rating still preloads every option. The strip-selection clock stops invalidating composition beyond the 240 ms strip while the original transform and reverse motion use the full clock.

Release audit package, HONOR 720x1610, fresh isolated data per run, same Rust library and 544 identical assets. Open demo library, enter the first Compass question, then run tools/Measure-Resources.ps1 -Package com.smrutra.app.audit -Workload DemoLesson. All six scores verified 4/4 and 100%. Timings start on the first question, exclude navigation and UI tree checks, and include each celebration through settled results. Endpoint PSS is neither a peak nor a measure of energy.

|Revision|Wall s|Process CPU s|UI s|Renderer s|PSS KiB|p95 ms|Janky / frames|
|---|---:|---:|---:|---:|---:|---:|---:|
|c927c33|30.81|17.71|6.35|7.64|256512|24|165/1551|
|c927c33|29.91|17.64|6.32|7.60|250620|24|157/1512|
|7fea0dc|29.48|15.81|5.32|7.84|177458|23|87/1510|
|7fea0dc|29.72|15.65|5.25|7.83|193602|24|80/1506|
|7214ec7|31.27|16.17|5.43|8.14|151476|20|83/1536|
|7214ec7|29.63|15.70|5.29|7.82|185535|20|86/1500|

Compared with c927c33, two-run mean endpoint PSS decreased 33.5% and CPU time decreased 9.8%. Against 7fea0dc CPU seconds slightly increased and PSS ranges overlap. No independent CPU gain attributed to this edit. Original and final renderer CPU still near eight seconds. Overall goal remains open. Check renderer workloads and GPU buffer lifetime next.

34 unit tests and 19 offline instrumentation tests passed. Airplane mode off before and after. Main upgraded in place from 1d36bf4e to e5e8133d0de195491990316210e0623c3332440ff02f03f4719fa124f352d59a. Temporary audit packages removed. No personal answers submitted.

## Vector evaluation

Eight of eight drawable XML icons are already native Android vector paths. Scanning nontransparent RGBA pixels of the original artwork with FFmpeg found 43,148 distinct colors in wardrobe/1/lesson-cheer and 329,230 in idle/1. This is a complexity check, not a benchmark of every possible SVG representation. No lossy outline tracing or palette reduction.

A separate trial shared one native vector outline for six finish stars and cached particle geometry. Two isolated release lessons verified 4/4. Settled crop x=0 y=80 width=720 height=740 was identical across 532800 RGB pixels against 7214ec7. The immediate prior run used 16.04 CPU seconds, 176077 KiB PSS, p95 19 ms. Trials used 15.66 and 15.59 CPU seconds, 199402 and 203104 KiB PSS, p95 20 and 24 ms. Timing and memory variance preclude attributing this to the paths. No convincing overall saving, so the trial was excluded. Main unchanged at 7214ec7, temporary package removed.

## 17 December indexed grading and shared sheets

Implementation c7de3c8b38ef930d587f5d5483a28739e26b9c01. One lesson owns two original-resolution atlases. Phone assertions verify bitmap identity through the size change and double bridge height on the larger screen. Room reads the exact plan slot and item revision through existing primary keys. Saved choices remain authoritative, older missing-choice plans still rebuild the bank. No migration.

Ten matching target reads on a synthetic 4096-row in-memory Room database took 1000.47 ms with the original list/filter path versus 9.14 ms with the primary key. This is elapsed read time from a debug instrumentation rerun, not whole-app CPU. Invalid choices, duplicate and stale submissions tested. 34 unit and 20 offline phone tests passed.

Same audit release DemoLesson on HONOR. Each achieved 4/4. Sample count and variable wall times preclude a firm speedup estimate.

|Revision|Wall s|CPU s|UI s|Renderer s|PSS KiB|p95 ms|Janky/frames|
|---|---:|---:|---:|---:|---:|---:|---:|
|c927c33|34.71|18.18|6.52|7.84|243677|24|181/1599|
|c7de3c8|35.89|16.60|5.71|8.25|177546|23|82/1619|
|c7de3c8|29.46|14.94|4.96|7.55|186054|24|52/1512|

Post-run gfxinfo snapshots for original and first candidate reported 131.41 and 77.52 MiB GPU caches, of which 125.18 and 70.29 MiB purgeable. No forced collection. Main installed in place from e5e8133d to 0e529bbc5a61e4402cdea30ec08c7d347a46087fac0ab06c673aeb0e842ce38f. 544 assets unchanged. Airplane mode off before and after. Isolated test packages removed. Overall goal open, renderer CPU is still similar.

## 17 December retained highlights and daily planning

728185db65c0432b5d6e9011c9939e3d7dfaf11c. On Android 13+ wide glass highlights use two strip-sized cached graphics layers, moved by a lifecycle-bound Choreographer callback at the existing 50 ms delay. Circular rims keep arc drawing. A separate diagnostic APK with glass disabled took 10.68 CPU seconds in DemoLesson and is excluded from delivery and savings. No reduction in artwork, sample quality or animation timing.

Audit measurements of the new renderer before the planner change on the same Compass question for 15 seconds: c927c33 3.33 CPU s / 123551 KiB PSS / 232 frames / p95 19 ms, new 2.27 CPU s / 111011 KiB / 232 frames / p95 16 ms. Screenshot RGB changes restricted to the same 18 rows of the 720x740 answer crop as the previous release. Complete demo 4/4 in 15.40 CPU seconds / 182991 KiB / p95 24 ms / 76 of 1562 janky. No inference of app-wide halving.

Within a single Room transaction, query only the course and standard activities, reuse history and one library snapshot for all missing daily plans. CourseHistoryTest with 90 past days checks one library item read, one slot query, saved draft, order, isolation and repeat planning. Combined 34 unit tests and 21 offline phone tests passed. Signed release assembled and launched, 544 assets identical. Main upgraded from 0e529bbc to e91c1554d8139101cde61dd8db936efa33573dda957e4384e0107a00ce480070. Airplane mode restored off. Only the main app remains installed.

Matched previous release vs combined build, CPU cores / endpoint PSS KiB / p95 ms:
- Home .612 / 93935 / 19 to .630 / 91184 / 21.
- Drawer .403 / 108039 / 11 to .400 / 103865 / 10.
- Eight swipes .809 / 88401 / 14 to .790 / 83449 / 16.

Home and scrolling p95 worsened in this pair, so repeat before drawing conclusions on smoothness. Goal open. Rendering cost during continuous interaction still dominates.

Reverse order repeat c7de3c8 vs 728185d: Home .618 vs .647 cores, 88402 vs 92922 KiB, both p95 20 ms. Drawer .414 vs .405 cores, 105928 vs 106471 KiB, p95 10 vs 11 ms. Scroll .781 vs .794 cores, 84003 vs 84673 KiB, p95 13 vs 15 ms. Same 2 ms scroll gap in both pairs. Restored e91c1554 and verified on-device SHA-256.

440325a73ed6aa5e6798a7d9d38ffd93938ef0d9 limits retained strips and Choreographer to Study, Rating, Auxiliary and Summary. Home and navigation use the prior Compose clock. The combined audit confirmed movement on the same 18 rows and navigation back to English Home. 34 unit and 21 offline tests passed. Main updated in place from e91c1554 to 417e2b879179e3e987560392301f4d1515a763f058e662b6a17d701dc870754b, verified, 544 assets identical. Airplane mode restored off and audit packages removed. Release Home .604 cores, 93517 KiB, p95 25ms (9/1477 janky), drawer .412 cores, 104173 KiB p95 11ms (1/740), eight swipes .789 cores, 84810 KiB, p95 17ms (8/984). Frame time variability remains after restoring the previous Home clock. No proof of overall 50% reduction.

## Cycle close, 17 December

Owner requested the best tested build installed and this cycle ended. Implementation ebcdec3c57621773881fc734ed3e956db73d4413. Shared frame callback and cached bubble reflection. Excluded a slower per-layer state experiment. Verified installed SHA-256 3234124fafce79f157ce9b0815243900224c0d71de50060be22b9b8a96eaaecc after in-place install and cold launch. Started cycle segment at 417e2b87. Only main remains, airplane mode restored off. 35 unit and 21 offline phone tests passed. All 544 assets unchanged. APK 68052587 to 61449779 bytes (-9.7%).

Against original c927c33 controls above, arithmetic mean CPU seconds per wall second and endpoint PSS KiB. Two runs per build except one original scroll. Final Home .499/.602 cores, 106121/82808 KiB (31.7% CPU, 21.2% PSS saved). Drawer .391/.402 cores, 102060/102050 KiB (32.9%, 27.4%). Scroll .751/.717 cores, 96474/80351 KiB (17.6%, 18.1%). Final Home p95 18/19ms. Workload and run variation apply. No measured 50% app-wide reduction or energy claim. No further work scheduled.

## Reuse in future features
[Android performance guide](https://github.com/sinethnimsara26/Smrutra/blob/144838242e2b776ed777a74bf789a92c8b046003/docs/ANDROID-PERFORMANCE.md) links to the implementation and tests, explains the alternatives and includes a handoff template.

Final comparison inputs from the original and installed APKs. Each cell contains CPU seconds / wall seconds / endpoint PSS KiB. Average the per-run CPU rates and PSS values separately before comparing builds.

| Workload | Original c927c33 | Installed ebcdec3 |
| --- | --- | --- |
| Home | 21.32 / 25.1673295 / 112525 and 19.30 / 25.1963302 / 127341 | 12.59 / 25.2269207 / 106121 and 15.16 / 25.1777867 / 82808 |
| Drawer | 7.20 / 12.1536818 / 141309 and 7.18 / 12.1752765 / 139924 | 4.77 / 12.1941587 / 102060 and 4.91 / 12.225219 / 102050 |
| Scroll | 9.64 / 10.8257002 / 107934 | 8.29 / 11.0405436 / 96474 and 8.03 / 11.2023127 / 80351 |

The excluded separate-phase experiment used 15.08 and 16.50 CPU seconds on Home, 5.02 and 5.09 in the drawer, and 8.82 and 8.85 for scrolling. It had lower mean endpoint Home PSS than the chosen version but lost on CPU across these workloads. Keep both metrics in future comparisons.
