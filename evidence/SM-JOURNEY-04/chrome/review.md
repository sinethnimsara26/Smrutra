# Handset chrome isolation
Build with -PauditSandbox and optionally -PauditSolidChrome. Use the same fullWeek fixture and tools/Measure-JourneyChrome.ps1. No screen recording during timings. Each run reinstalls in place, launches cold and performs three pairs of swipes in each view. The manifest contains the gfxinfo counters. The screens show slight variation in final fling positions.

| Debug configuration | Path p95 ms | Path janky frames | Library p95 ms |
|---|---|---|---|
| Glass | 48, 42 | 60/376, 59/478 | 15, 14 |
| Solid | 40, 44 | 67/467, 63/460 | 14, 14 |
| Glass with node layers | 32, 34 | 37/478, 42/478 | 14, 14 |

Order glass, solid, solid, glass, then two layer runs. Path GPU p95 5–6 ms. The shader toggle does not explain all path delay. Retained the layer change. Results are directional, with possible warmup and thermal effects. Earlier 29 ms path and 38–40 ms Library figures used different workloads. The layer path still missed frames. A tap at 524,680 opened recognition and a drag from the same position dismissed the press without opening a lesson. Installed is the signed release after audit cleanup.
