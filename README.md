# Smrutra

Before changing Android features, read the [performance guide](docs/ANDROID-PERFORMANCE.md) for reusable patterns, rejected experiments and device checks.

Smrutra is an offline, sense-first vocabulary trainer. The Rust CLI builds portable content packs. The native Android app imports packs, practices recall offline with FSRS-7, and exports logical backups.

## Build and try it

Verified with Rust 1.99.0 on `x86_64-pc-windows-msvc`. Build with the committed lockfile. Once Cargo has cached the dependencies, the same build works with `--offline`. The executable uses local files and requires no network.

```sh
cargo build --locked
cargo fmt --check
cargo test --locked
cargo clippy --locked --all-targets -- -D warnings
cargo run --locked -- validate specs/fixtures/content-v1.json
cargo run --locked -- inspect specs/fixtures/content-v1.json --hint
cargo run --locked -- review specs/fixtures/content-v1.json item-river bank --event-id sample-review --utc-seconds 0
```

`validate specs/fixtures/invalid-duplicate-v1.json` exits 1 with a duplicate item ID diagnostic. `review` emits one first-review event as JSON. The core also accepts the previous schedule for a repeat review. Follow the [v1 schema](specs/content-v1.schema.json) and [foundation policies](docs/FOUNDATION.md) when supplying content. See the [adoption ledger](research/ADOPTION-LEDGER.md) for provenance.

Agent assignments and status are on the [middle-man branch](https://github.com/sinethnimsara26/Smrutra/tree/middle-man).

## Packs and Android

```sh
cargo run --locked -p smrutra -- pack specs/fixtures/demo-v1.json Smrutra-demo.smrpack
cargo run --locked -p smrutra -- validate Smrutra-demo.smrpack
cargo run --locked -p smrutra -- unpack Smrutra-demo.smrpack
```

See the [Android build and test guide](docs/ANDROID.md), [portable format](specs/PORTABLE-V1.md), and [AI authoring template](specs/AI-AUTHORING.md).
