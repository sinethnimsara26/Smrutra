# User feedback and requirements register
| ID | Date | Requirement | State |
|---|---|---|---|
| U001 | 2026-12-14 | Fully offline Android and PC file transfer | Open |
| U002 | 2026-12-14 | Rust CLI token-to-file workflow like FrameFlow | Open |
| U003 | 2026-12-14 | Separate word senses; meaning-first recall and length-aware letter hints | Implemented in SM-001 core (meaning-first, stable senses and length-aware hints). Android integration pending. |
| U004 | 2026-12-14 | Engaging gamification and original recurring characters | Open |
| U005 | 2026-12-14 | Low-vision friendly polished dark UI | Open |
| U006 | 2026-12-14 | Future Hindi and other languages/phrases | Foundation verified for phrases and Hindi graphemes. Native language experience pending. |
| U007 | 2026-12-14 | Minimize AG/Codex credits by incorporating mature FOSS | Reuse verified in SM-001. Continues for later stages. |
| U008 | 2026-12-14 | Git coordination branch for short agent launch prompts | Implemented (branch created) |
Never delete feedback; link actual fixing commit and test when closing. Reopened bugs remain traceable.

SM-001 implementation and test evidence: [da924e4](https://github.com/sinethnimsara26/Smrutra/commit/da924e4afae2913997e2ffd1e4268f3e89ca70de) and [handoff](../coordination/HANDOFF.md).

SM-RAPID-01 implemented the Rust SMR1-to-pack workflow, offline Android study and backup, hints, daily progress and supported Hindi graphemes. Manual accessibility and device transfer checks remain in SM-RAPID-02. See [verified implementation](https://github.com/sinethnimsara26/Smrutra/commit/2a5fd8bd78889e5f40fb19d548baa8832a025778) and [handoff](../coordination/HANDOFF.md).
2026-12-14 — Codex owns Android, Rust and device QA following AG trial expiry. [Audit PR #3](https://github.com/sinethnimsara26/Smrutra/pull/3) addresses session loss, silent picker export failure, clue legibility, toggle semantics and expensive question validation. No new feature batch started. Verify spoken navigation and Hindi IME before claiming broad accessibility coverage.

2026-12-14 — U009: User personally tested 0.1.1 and described it as good enough for a primitive prototype, with a long way to go. Accepted checkpoint for continuing, not final visual/accessibility approval. Requests next phase. SM-EXPERIENCE-01 planned to improve learning experience, visual coherence, gamification and provisional character registry; no specific new visual preferences inferred beyond previously recorded U004/U005.
0.2.0-dev candidate installed in place. Grouped senses, due-first training and event-derived achievements are available. Layout follow-up remains in progress.
The final 0.2.0-dev candidate passed portrait and landscape checks. Spoken TalkBack, native Hindi input and optional cloze remain follow-up.

2026-12-14 — U010: Portrait-only phone experience for now; no dedicated landscape work. U011: current app feels black/white; use meaningful high-contrast color, glassy aesthetic and unified true SVG icons. U012: Devanagari visible brand with Sanskrit vocalic ṛ rather than u; working spelling स्मृत्र, technical IDs unchanged. U013: prioritize polished animations, original sound effects and phone haptics like the responsive learning experience of Duo; check keyboard/haptics and actual device behavior. U014: cute original anime cast inspired by the aesthetic of Hindi book app, mixed ages, central adult couple, drama/tension as memorable contexts, substantially richer facial/hand gestures, 100+ meaningful expression presets per character long-term. All open; no final artwork or cast approved. See docs/DESIGN-DIRECTION.md and docs/CHARACTER-BIBLE-PLAN.md. User did not request new landscape features; retain safe platform fallback.

2026-12-14 — U015 (standing correction): Codex chat launch commands must be tiny (one short sentence); all detailed specifications belong in Git middle-man. Do not repeat long instructions in chat. U016: English-first Western cast, cute anime aesthetic. Jake approx 25, tech graduate, entry-level job, serious/bossy, black hair, light beard, blue eyes. Rachel recent high-school graduate/unemployed, reckless/mischievous/bratty, blonde/green eyes, youthful teenage-looking adult anime art (exact age not stated, 19 proposed). Central adult couple, varied outfits. Codex to generate art if capable, not ChatGPT. See docs/characters/JAKE-RACHEL.md. No artwork approved or generated yet.
स्मृत्र 0.2.1-dev is installed. Verified both English and native Devanagari Gboard recall, font scaling, backup restore and the eight-expression placeholder preview. Audible and tactile perception remain manual under existing phone settings.
SM-CAST-01 generated two concepts each for Jake and Rachel via original text-only model sheets. A Everyday exposes the hands. B City Weekend has distinct silhouettes and pocket poses that need separate hand reference if selected. No model approved yet.

2026-12-14 — U017: User rejects both SM-CAST-01 candidate sheets. Jake needs clearly visible light beard, more athletic gym-going physique and better haircut; Rachel needs longer blonde hair, youthful adult anime appearance, more feminine naturally curvy silhouette and improved haircut. Both need distinctly anime, human-crafted illustration quality rather than generic Western-comic-looking art. Hair and wardrobe can vary later. No art approval; round 2 required before expression production. U015 reminder: do not put detailed instructions in the chat launch command; commit to middle-man first.
Round 2 delivered J-C swept taper, J-D fringe, R-C long waves, and R-D long tied-back hair. Round 1 A and B remain rejected. Awaiting separate Jake and Rachel selections.
2026-12-14 — User chose R-C, the first Rachel design, and J-D, the second Jake design, from round two.

2026-12-14 — U018: user requests next phase after approved Rachel R-C and Jake J-D references. SM-CAST-02 ready; proposed 12 then 24 expressions per lead and native integration candidate for user review. 100+ target remains; no derived expression approved yet.
2026-12-14 — During SM-CAST-02 review, user asked to keep the taller expression artwork for later and use above-waist framing as the main presentation.
During SM-CAST-02, user rejected the Rachel annoyance preview for malformed fingers/thumb and framing below the waist. Do not stage that image. Review wrists and all visible digits at full resolution and use strict waist-up crops for the display set.
SM-CAST-02 final review uses waist-up poses. Taller originals and rejected drafts are archived locally. The malformed Rachel hand preview was replaced with a newly generated waist-up pose with hands fully out of frame.

2026-12-14 — U019: User reports SM-CAST-02 done and feels progress has been slow over past hours; requests precise larger next-phase assignment and short launch command. Proposed response: combine learning modes, story scenes and PC token workflow, temporarily defer mass art; preserve 100+ goal and existing waist-up/hand QA requirements. This is not blanket approval of all 48 expressions. Next build should deliver an actual usable daily learning loop, not just infrastructure.
SM-LEARNING-02 now supports the PC token-to-phone loop, optional authored dialogue and auxiliary practice. Awaiting user product feedback. Inbox and reconstruction remain deferred.
