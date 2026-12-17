# SM-AUDIO-02 | English Demo speech correction

SM-AUDIO-01 was delivered for engineering review. The owner rejected the listening experience. The new candidate still needs owner listening review.

## Diagnosis

The original application had a complete pack. On the audit copy of 7c46aaed4287f2243e724b7449543686883b99b5, Compass started at 118660.505 s and finished at 118661.901 s. Reopening its checkpoint at 118670.831 s played the navigation cue with no automatic target. Manual playback still worked. I completed the four-question run in audit. The original shared flag suppressed checkpoint entry and could be discarded before output readiness. Missing roles were silently filtered, example validation was a substring test and separate UI buttons had different paths through the answer state. The checkpoint omission was reproduced. The evidence cannot attribute every past report to a particular race.

## Repair

- One legal sequence per visible Demo visit, question, revision and phase. Dispatch waits for window, frame, verified index and output. Consumed phases survive restoration. A deliberate revisit gets a fresh key. Generation checks discard callbacks from interrupted sequences. Private file opening and digest verification run off the UI thread.
- Rachel alone stops or repeats legal audio, with an accessible action and a static indicator when motion is reduced. No spoken choices. Rating reveals the definition and one example immediately. Grading cancels speech. Recognition plays the outcome cue before definition and example. Recall and cloze speak the answer after submission, then the cue and example. A miss locks advance until completion or explicit skip/error. A correct answer permits early action. No arbitrary speech on contrast, dialogue or Hindi.
- Same English en-US-AvaNeural +0%, +0Hz. No synthesis, conversion, new service or scheduling change. Both senses of charge share the target file and keep separate explanations. See docs/AVA-DEMO.md and tools/verify_voice_journey.py on the implementation branch for reproduction.

## Coverage and limitations

- 36/36 English senses, 108/108 revision-one bindings. All digests, sizes, text, installed index, decode checks and role starts/completions passed. 107 distinct assets. No mismatched, duplicate-key, stale or missing binding. No unexpected role starts in the checked sequences. No per-ID failures. One Hindi cloze excluded. No observed normal-flow focus denial, mute or decode failure.
- Actual Android instrumented synthetic plans used the controller, Room, Compose, real media and completion callbacks. Recognition 4/4 eligible with same-part-of-speech distractors and 4/4 historical replay. Rating 36/36 plus a four-slot prerequisite and four fresh Extra slots. Recall 36/36, with correct, wrong, reveal and duplicate submit attempts. Context 8/8 cloze (alternating correct and wrong) and 6/6 contrast silent. Explicit checkpoint reopen played twice across two visits, then recreation stayed quiet. Tests drive some controller actions directly. The physical tap harness for Show answer and Continue targets the audit device at 720 × 1610.
- Handset interruption checks used Home, background process kill and cold return during Harbor target, correct cue, manual example and rating reveal. No repeat speech or repeated reward. Rachel stopped a required reveal, issued one missed cue and enabled Next. Manual replay did not relock. Assisted retry played target then cue then example. Early Continue suppressed the prior meaning queue. Rapid grade during meaning and example cancelled remaining speech. Host fakes exercised late index/output, focus loss, mute, missing role, timeout and stale completion paths. These are not forced OS decoder failures.
- The full matrix spans two audit builds. The last change only bounded the waveform entrance. Rechecked the integrated suite and checkpoint on that final revision. 45 host tests and 22 regular device cases passed, plus the opt-in journey test run separately by mode. Runner prints 23 including the opt-in assumption in the regular run. No Rust changes. Vital lint, signing continuity, 16 KiB alignment, arm64, no INTERNET, 112 wardrobe renders and twelve supplementary looks checked.

## Matched resource check

One roughly 12-second release-equivalent speech run per build on the same phone. Used Measure-Resources counters with its idle wait replaced in memory by selection of the correct Compass answer, Check, 2.2 seconds, speech track sample, 5.7 seconds, Continue and 3 seconds on Harbor. The JSON wrapper's Idle label describes the counter mode only. Effects and speech on. All three runs used the existing pack.

| Build | CPU seconds | PSS KiB | Janky frames | p50/95/99 ms |
|---|---:|---:|---:|---|
| Prior 310fe708b01a9e0541d24ac4af9380098f3f265a7af8a59ad024672d23a6c8c5 | 3.78 | 137241 | 46/381 | 13/19/57 |
| Continuous waveform | 6.16 | 139892 | 28/703 | 14/27/42 |
| Final 140 ms entrance | 3.98 | 148724 | 77/389 | 14/20/53 |

The continuous indicator drove unnecessary frames. The short pulse brought the frame count back near baseline. Final CPU was 5.3% higher and sampled PSS 8.4% higher than the prior build. Jank increased in this small sample. These are single observations and do not establish a performance improvement.

## Delivery and device state

- [PR #10](https://github.com/sinethnimsara26/Smrutra/pull/10) work/014-continuous-journey repair ae970ccac06b45022c1c3ad34d8fbfa1f221f879, final 2e80b14908ea90d97d3dbe77223bd7bd6fc6672a. [Sanitized evidence and hashes](https://github.com/sinethnimsara26/Smrutra/tree/2babe644399b2cdda3d6f8720c4389886261d592/evidence/SM-AUDIO-02) including [role matrix](https://github.com/sinethnimsara26/Smrutra/blob/2babe644399b2cdda3d6f8720c4389886261d592/evidence/SM-AUDIO-02/coverage.csv). No private recordings, generated speech or APK committed.
- Main 0.6.0-dev (10) replaced in place. Prior 25c4aac6bb4de9e4ca0fbae1c6e1b8aa6f4f2c079d81acc5b488296ffe187dc0 kept privately. Local outputs/Smrutra-Audio02/Smrutra-0.6.0-dev-arm64.apk installed hash 5c9e47f2db740dcb5eeca8c39a2caaa8c7fcb2fa3d1b0ea706085985b32587b7. Signer 9eb2d55b6555ecc1986e4648db09283a702f5ce5dd52c0286290196821e3fcbf. Local outputs/Smrutra-Ava/Smrutra-Ava.sma c748c040dc5edbf751926d740834e49d8dee3b3b940de4eda6db72730422eae1.
- Before and after one main package, Demo English, speech 85%, effects 65%, haptics on, airplane off. Temporary airplane mode during isolated tests and main verification. Archived six previous Demo/app artifacts privately with hash checks. Removed phone staging copy after import, audit packages and temporary captures. Owner explicitly requested clearing every activity, overriding prior Demo progress retention. Used Reset demo progress across courses. No personal profile reset. English recall, recognition and rating 0/4 each, context 0/1. No main answer submitted.
- After cold start without staged pack, Compass automatic and Rachel replay both reported unmuted 24 kHz MediaPlayer speech for the main process in airplane mode. Left first question open. Direct private file hashes were measured in audit. Main used verified import, in-app integrity checks, settings count and stream observations. No app-only acoustic capture available. Speaker quality and listening acceptance await owner review. No engineering blocker.
