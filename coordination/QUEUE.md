# Assignment queue — accelerated 2026-12-14
User requested larger, precise batches to use remaining AG trial allowance before its reported expiry tonight (exact expiry not verified). Preserve gates, not the old one-assignment-per-launch cadence.
| ID | Owner | Status | Assignment | Work branch |
|---|---|---|---|---|
| SM-001 | Codex | INTEGRATED; PR #1 merged | [Foundation](../prompts/codex/001-foundation.md) | work/001-foundation |
| SM-002/003/005A (SM-RAPID-01) | Codex | IMPLEMENTED; verified debug APK, PR #2 | [Full offline Android vertical slice](../prompts/codex/002-003-005a-rapid.md) | work/002-003-rapid |
| SM-004/005B (SM-ANDROID-AUDIT-02) | Codex | IMPLEMENTED — physical critical checks passed, PR #3, manual accessibility follow-up | [Codex Android audit takeover](../prompts/codex/006-android-audit-takeover.md) | work/006-android-audit |
| SM-005 remainder (SM-EXPERIENCE-01) | Codex | IMPLEMENTED — installed and tested 0.2.0-dev, PR #4 | [Native learning experience and progression](../prompts/codex/007-learning-experience.md) | work/007-learning-experience |
| SM-IDENTITY-01 | Codex | IMPLEMENTED — 0.2.1-dev installed and tested, PR #5 | [Identity and feedback sprint](../prompts/codex/008-brand-motion-feedback.md) | work/008-brand-motion |
| SM-CAST-01 | Codex | PILOT DELIVERED — both designs rejected; see R2, PR #6 | [Jake & Rachel model pilot](../prompts/codex/009-cast-model-pilot.md) | work/009-cast-pilot |
| SM-CAST-01-R2 | Codex | APPROVED — Rachel R-C and Jake J-D | [Round 2 redesign](../prompts/codex/010-cast-revision-r2.md) | work/009-cast-pilot |
| SM-CAST-02 | Codex | DELIVERED — 24 waist-up expressions per lead and installed development APK | [Expression production and runtime pilot](../prompts/codex/011-cast-expression-production.md) | work/011-cast-expressions |
| SM-LEARNING-02 (STORY/CONTENT core) | Codex | IMPLEMENTED — 0.3.0-dev installed; PR #8 | [Functional learning sprint](../prompts/codex/012-learning-content-sprint.md) | work/012-learning-content |
| SM-REDESIGN-01 | Codex | IN REVIEW — installed redesign candidate, device acceptance in progress | [Detailed redesign assignment](../prompts/codex/013-major-ux-redesign.md) | work/013-ux-redesign |
| SM-JOURNEY-01 | Codex | INCOMPLETE — PR #10, user rejects visual result; finish under SM-JOURNEY-02 | [Full journey rewrite](../prompts/codex/014-continuous-journey-rewrite.md) | work/014-continuous-journey |
| SM-JOURNEY-02 | Codex | DEVELOPMENT BUILD INSTALLED — Library performance, remaining visual coverage and user approval open | [Corrective assignment](../prompts/codex/015-journey-visual-recovery.md) | work/014-continuous-journey |
| SM-JOURNEY-03 | Codex | DEMO INSTALLED — component recovery and offline handset review, visual acceptance and residual performance open | [Detailed assignment](../prompts/codex/016-game-ui-component-recovery.md) | work/014-continuous-journey |
| SM-JOURNEY-04 | Codex | SUCCESS FEEDBACK REVISED / owner review pending — true circles, liquid glass, animated seven-outfit Rachel, Git visual evidence, one-app delivery | [Tight goal specification](../prompts/codex/017-liquid-game-identity.md) | work/014-continuous-journey |
| SM-AUDIO-01 | Codex | [DELIVERED — owner listening REJECTED; repair under SM-AUDIO-02](AUDIO-01.md) | [Audio pilot](../prompts/codex/018-ava-english-audio-pilot.md) | work/014-continuous-journey |
| SM-AUDIO-02 | Codex | [DELIVERED — installed, owner listening pending](AUDIO-02.md) | [Corrective assignment](../prompts/codex/019-audio-consistency-rachel-replay.md) | work/014-continuous-journey |
| SM-POLISH-01 | Codex | [DELIVERED — installed, owner visual review pending](POLISH-01.md) | [Focused polish](../prompts/codex/020-compact-popup-interactive-glass.md) | work/014-continuous-journey |
| SM-IMMERSION-01 | Codex | INSTALLED — [verification and owner review](IMMERSION-01.md) | [Implementation goal](../prompts/codex/021-hindi-audio-rachel-motion.md) | work/014-continuous-journey |
| SM-CAST-03 | Codex | PLANNED — 100+ expressions, later wardrobe/supporting cast | [Character plan](../docs/CHARACTER-BIBLE-PLAN.md) | TBD |
| SM-CONTENT remainder / SM-SYNC-01 | Codex | PLANNED | [Updated roadmap](../docs/ROADMAP-IDENTITY-ADDENDUM.md) | TBD |
SM-RAPID-01 supersedes individual SM-002/003 launch gates and pulls minimum gamification forward. SM-RAPID-02 supersedes original SM-004 prompt. No agent runs automatically; launch explicitly. AG preflight may run independently without touching Codex implementation checkout or competing for SDK installs. Do not wait/poll for missing build; hand off and resume when APK is available.

2026-12-14: SM-PARALLEL-QA toolkit and review completed; prioritize SM-ANDROID-AUDIT-01 before further features. PR #2 remains open at assignment publication.

2026-12-14: User reports AG subscription ended. Codex owns all remaining assignments. Preserve prior AG toolkit and QA review; SM-ANDROID-AUDIT-02 inherits full SM-ANDROID-AUDIT-01 scope. Actual toolkit remote ref at takeover d300300d6bb3f16f079d36e405cd559178270fbc (verify current ref, historical handoff SHA differs). No audit repair branch visible at takeover; check local partial work before edits.

2026-12-14: User personally tested installed 0.1.1 and accepted it as a primitive prototype; next phase authorized. PR #2/#3 remain open, stack new work on audited head unless integrated with authorization. No need for another broad audit; preserve remaining manual coverage and regressions. SM-EXPERIENCE-01 prioritizes design, meaningful gameplay, durable progression and provisional character registry; final art, advanced exercises and sync later.

2026-12-14: New user visual and character requirements override older landscape/monochrome direction. Current experience head 6819ec4; verify current refs before launch, don't interfere with any ongoing Codex integration. See DESIGN-DIRECTION and ROADMAP-IDENTITY-ADDENDUM.

2026-12-14: User-selected Jake/Rachel canon added; do not interrupt active SM-IDENTITY-01. Codex art capability conditional; no mass asset production before approval. Launch commands one short sentence only; detailed instructions in Git.

2026-12-14: Both first-round models were rejected. The user approved round-two Rachel R-C and Jake J-D. See the character bible for reference hashes and preserve the short launch command convention.

2026-12-14: User requested next phase following R-C/J-D model approval. SM-CAST-02 implements expression production and real art runtime pilot; user review precedes 100+ expansion. Exact approved references pinned in character bible.

2026-12-14: User requests faster progress and precise next assignment after SM-CAST-02. Prioritize functional learning and daily AI-to-phone workflow over further art generation. Existing 48 poses sufficient for this batch; individual art review remains pending. SM-LEARNING-02 ready, exact base and acceptance gates in prompt.

2026-12-14: SM-LEARNING-02 complete (19 Rust, 8 Android unit, 6 connected reported); user rejects visual direction and requests major redesign. Execute SM-REDESIGN-01 next; preserve learning functionality, no mass art. Latest user navigation and mascot requirements supersede previous ones. See UX-REDESIGN.md.

2026-12-15: User authorizes implementation of U022–U026 in one major sprint SM-JOURNEY-01, superseding prior dashboard navigation. Base observed PR #9 e00b237; refresh and preserve verified work. No separate tiny prompts; checkpoint internally. FSRS unchanged, actual backup and device gates mandatory.

2026-12-15: U028 user rejects journey visuals and requests single large continuation. SM-JOURNEY-02 incorporates outstanding 014 gates and corrective visual acceptance; continue PR #10 rather than discard implementation. Refresh actual local/remote refs.

2026-12-16: U031 user rejects installed visual quality; SM-JOURNEY-03 continues unresolved 01/02 gates and supersedes conflicting header placement; safe installed demo required.

2026-12-16: U032 rejects 03 visual acceptance. Continue under SM-JOURNEY-04; 03 engineering delivery historical, remaining gates open.

2026-12-16 SM-JOURNEY-04 PR #10 correct-answer feedback verified at 89da602ff3245e5a4b0aa39da4cd0bf5756a3e9f. [Phone playback and vibration evidence](https://github.com/sinethnimsara26/Smrutra/tree/ae9adeaeb68ba38c81e4b45b5436fbf4e130f86d/evidence/SM-JOURNEY-04/feedback).

2026-12-16 SM-JOURNEY-04 PR #10 glass and demo reset at f25ddb9784ab21d833a5a70afd90cff704d07f6d. [Recording, timed frames and reset proof](https://github.com/sinethnimsara26/Smrutra/tree/6c784450774de73794fb3df8a1593b859f2049dd/evidence/SM-JOURNEY-04/glass).

2026-12-16 SM-JOURNEY-04 PR #10 Rachel follow-through at 11b75faac73f53981ac4fd029f7811ad5483f53c. [Held answer phone recording and reset](https://github.com/sinethnimsara26/Smrutra/tree/de191c94e6387b703c234b76b498a77acc7a3eb2/evidence/SM-JOURNEY-04/cheer).

2026-12-16 SM-JOURNEY-04 PR #10 one-shot celebration at 756e985eb7ccde214ea646e63be6879b6a1bc737. [Phone recording, nine-pose return and blink](https://github.com/sinethnimsara26/Smrutra/tree/3943dd245a96d16516ecf6a9b9c303694830aa7d/evidence/SM-JOURNEY-04/settle).

2026-12-16 SM-JOURNEY-04 PR #10 activity placement at 7021d8f66001ac4dd2d08353234eac48b19790dc. [Five phone views and transitions](https://github.com/sinethnimsara26/Smrutra/tree/acc2073f1e9d22fbf279424b17579c75f56f89ad/evidence/SM-JOURNEY-04/placement).

2026-12-16 SM-JOURNEY-04 PR #10 moving bubble gate at 964719b84358f714ade7ab49a967dd9e6632d04c. [Phone taps and bounded scroll](https://github.com/sinethnimsara26/Smrutra/tree/6045b0c668eaa75538c8130d8cac2b8258b43c41/evidence/SM-JOURNEY-04/bubble).

2026-12-16 SM-JOURNEY-04 PR #10 visible card cutoff at 9237f4a18591da8b2437a42e47909376fff462d1. [Phone boundary proof](https://github.com/sinethnimsara26/Smrutra/tree/fb554486caf7bdf496985217387f9ae8f0084c83/evidence/SM-JOURNEY-04/waist).

2026-12-16 SM-JOURNEY-04 PR #10 activity motion at 929b39016b9b7b9bb4d6eaf16ec4d211be5e1516. [Recording and timed frames](https://github.com/sinethnimsara26/Smrutra/tree/1793a64a95ad2a684d6a2b33b837579c1f6fa32a/evidence/SM-JOURNEY-04/path-light).

2026-12-16 SM-JOURNEY-04 PR #10 navigation at 5732365a1ab156a2cb72fad4263fcde825df7f59. [Phone evidence](https://github.com/sinethnimsara26/Smrutra/tree/13e464c07addc88b52b58c889e3814e5dfd9bd7c/evidence/SM-JOURNEY-04/navigation).

2026-12-16 SM-JOURNEY-04 PR #10 ratings at 724cb3f93e6910a3174b24ae3c59f5027970ead0. [Phone evidence](https://github.com/sinethnimsara26/Smrutra/tree/74182f7548228e535cc088ddb8af9c49a6a6e7ba/evidence/SM-JOURNEY-04/ratings).

2026-12-16 SM-JOURNEY-04 PR #10 ratings at b9b75f7c3aca0f978c78dc8981fd89facf2659e1. [Phone evidence](https://github.com/sinethnimsara26/Smrutra/tree/aaaef984ecd9a40e8b066c7a5d19c124e78c491e/evidence/SM-JOURNEY-04/rating-poses).

2026-12-16 SM-JOURNEY-04 PR #10 idle animation at 5e6a6f38ceb765cca5f9d1ced0e9f1979f9360de. [Phone evidence](https://github.com/sinethnimsara26/Smrutra/tree/7409bd20d2bb5b1a4090358d07da6bf89a454c37/evidence/SM-JOURNEY-04/idle).

2026-12-16 SM-JOURNEY-04 PR #10 lesson finish at 4cb55ee2027158793ed0e3dabc4d14cb0165b2a6. [Phone evidence](https://github.com/sinethnimsara26/Smrutra/tree/471f802f97aad5798e82e0d0d896ff1d3427894e/evidence/SM-JOURNEY-04/lesson-finish).

2026-12-16 SM-JOURNEY-04 PR #10 reading and page motion at d8d52f7f899553f8a01aba9abdc61022f37b491c. [Phone evidence](https://github.com/sinethnimsara26/Smrutra/tree/7fef43fe5a70f3cfd71e752057ef083d19b34e7d/evidence/SM-JOURNEY-04/reading-motion).

2026-12-16 SM-JOURNEY-04 PR #10 living glass at c927c3329744221baf6454c3e87721c7c8ea4d50. [Phone evidence](https://github.com/sinethnimsara26/Smrutra/tree/ab85417baf25d84b167a53d26cc67a69a7873f3c/evidence/SM-JOURNEY-04/living-glass).

2026-12-16 SM-JOURNEY-04 PR #10 resource checkpoint 41d8bf59e0657ddec70c1ae38f86d01beb167028. Owner goal remains OPEN for half CPU and memory without quality cuts. See coordination/RESOURCE-04.md.

PR #10 7fea0dcf8460e5d58dc7da9044b8ce65049b22f3 releases finish frames. See coordination/RESOURCE-04.md for hardware measurements. Overall resource goal open.

PR #10 7214ec75021da03d484cb118a21643ee15efd4b8. See coordination/RESOURCE-04.md for six full demo runs. Overall goal open.

PR #10 c7de3c8b38ef930d587f5d5483a28739e26b9c01. See coordination/RESOURCE-04.md for indexed grading, atlas sharing and HONOR runs. Overall half-resource goal open.

PR #10 728185db65c0432b5d6e9011c9939e3d7dfaf11c. See coordination/RESOURCE-04.md for daily planning, glass and device measurements. Goal open.

PR #10 440325a73ed6aa5e6798a7d9d38ffd93938ef0d9. Lesson-specific retained highlights, original Home clock. See RESOURCE-04.md. Goal open.

PR #10 optimization cycle closed at owner request. Installed ebcdec3c57621773881fc734ed3e956db73d4413. See RESOURCE-04.md. Half-resource target not reached.

2026-12-17 PR #10 performance documentation complete at 144838242e2b776ed777a74bf789a92c8b046003. [Guide](https://github.com/sinethnimsara26/Smrutra/blob/144838242e2b776ed777a74bf789a92c8b046003/docs/ANDROID-PERFORMANCE.md). Future Android work starts here and in [RESOURCE-04.md](RESOURCE-04.md). No new optimization cycle opened.

2026-12-17 PR #10 course picker edge fix complete at 7cdc6905375d3afe5af208d86d4bf07d6c43f471. [Phone checks](https://github.com/sinethnimsara26/Smrutra/tree/07a3f6fdfe05b479e383e90eaf845a89ce6a72a2/evidence/SM-JOURNEY-04/course-picker). Follow-up closed. No merge.

2026-12-17 PR #10 double-tap clearance complete at d5fac6fa16702e7e2ddec39c5556db1d071ff42f. [Device evidence](https://github.com/sinethnimsara26/Smrutra/tree/6f37e9c0ada8b07edd319506a672525ddb52318d/evidence/SM-JOURNEY-04/double-tap). Owner follow-up closed.

2026-12-17: U033 selects Edge TTS Ava and authorizes SM-AUDIO-01, English demo audio enrichment, playback ordering and safe installed single-app delivery. No reopening resource optimization cycle.

2026-12-17 U034: SM-AUDIO-01 listening acceptance rejected; SM-AUDIO-02 corrective goal queued, retain existing audio assets and one-app delivery.

2026-12-17 U035: SM-POLISH-01 focused UI polish queued; preserve AUDIO-02 and current learning/animation logic.

2026-12-17 U036: SM-IMMERSION-01 queued after POLISH-01; Hindi demo audio and Rachel motion expansion, preserve English and existing UI.

2026-12-17 U036 · [SM-IMMERSION-01](IMMERSION-01.md) installed for owner review. PR #10 2db88ab26801ca670190deb07f0ce81b4900329b. Demo holds 162 verified roles, including 54 Hindi-course roles. Rachel uses 12 looks, 36 completion combinations and synced stars with resting blinks. Cold update preserved progress. No merge or release.
