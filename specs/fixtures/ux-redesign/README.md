# Redesign preview data

These vocabulary packs and review events are synthetic QA data. The three tokens contain 14 academic English, 18 everyday English and 14 Hindi senses. They reuse the original learning demo where it fits and add Hindi examples for conjuncts, matras and phrases.

Run the authoring CLI for each token from the repository root. For example:

```powershell
cargo run --locked -p smrutra -- author 'specs/fixtures/ux-redesign/English Academic.smr2' 'English Academic.smrpack'
```

Copy the packs to Downloads on the audit phone. In the audit app, select **Import a pack**, choose the file, then select **Create named deck**. The file name supplies the editable deck name. Reimporting the same pack retains the existing memberships.

The Rust integration test can also produce an optional sandbox-only backup containing all three decks and eight reviews across seven dates. Set task-specific values for the output path, the phone's current Unix timestamp in seconds and its current local date as days since 1970-01-01. Then run:

```powershell
cargo test --locked -p smrutra-core --test redesign_fixture
```

The three environment variables are `SMRUTRA_QA_BACKUP`, `SMRUTRA_QA_UTC` and `SMRUTRA_QA_LOCAL_DAY`. To load the history in the audit app, select **Settings → Data & import/export → Restore backup**. This replaces the sandbox library. Keep the QA backup out of the personal app.
