# Phased roadmap — living, not a fixed contract
| Phase | Reuse-first deliverable | Gate | Agent |
|---|---|---|---|
| 0 | Shared specs, candidate evidence, build baseline | branch and assignment readable; license review before distribution | ChatGPT/Codex |
| 1 | Rust core, stable IDs, upstream FSRS, clue and answer policy | cargo test; deterministic vectors; Unicode cases; Android cross-build feasibility | Codex |
| 2 | CLI token/JSON -> package -> inspection/validation | malformed, duplicate, tamper, archive traversal, oversized input tests | Codex |
| 3 | Native Android library, import preview, meaning-first exercise, durable review | import golden package, review offline, restart, export backup, accessible Compose layout | Codex |
| 4 | Real-device release candidate | airplane mode, USB transfer, font scaling, TalkBack, process death, malformed import rollback, actual APK and logs | AG |
| 5 | Gamified learning loop | XP tied to meaningful practice, daily goal, streak forgiveness, original cast placeholders, reduce motion, no repeated XP farming | Codex then AG targeted |
| 6 | Hindi/Indic and richer exercises | native shaping, input IME, conjuncts, accepted forms, phrase masks, context/cloze, confusion drills | Codex |
| 7 | True two-way sync, optimizer, migration | replay idempotence, conflicts, corruption, restore; optional APKG importer with license audit | Codex |
| 8 | Optional audio, offline dictionary, share inbox, polish | rights and size checks; no mandatory internet; measured device quality | Codex/AG |
Phases may overlap when independent; keep one vertical slice usable early. Stop speculative spikes once decision evidence exists. New ideas enter FEEDBACK.md or backlog; classify must/should/later; change phase gate via ADR, retain history. No promised dates or agent-credit percentages.

## Newer identity amendment
[ROADMAP-IDENTITY-ADDENDUM.md](ROADMAP-IDENTITY-ADDENDUM.md) governs next assignments after 0.2.0-dev. Codex is sole implementation agent; prior AG references historical. Portrait-only phone focus supersedes landscape polish.
