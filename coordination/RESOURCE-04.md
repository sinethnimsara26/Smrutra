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
