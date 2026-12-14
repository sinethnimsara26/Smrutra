# Adoption ledger

Exact releases are pinned in the workspace manifests and the full resolved graph and checksums are pinned in Cargo.lock. The versioned crates.io archives carry the upstream license files listed below. The adapted FSRS example and vector also retain the upstream [BSD notice](../licenses/FSRS-BSD-3-Clause.txt) in this repository.

| Component and published version | License and package paths | Adoption |
|---|---|---|
| [fsrs 7.0.0](https://docs.rs/crate/fsrs/7.0.0), c114a02fcd3108024e62c2bf8529be4329d7cbb6 | BSD-3-Clause, LICENSE | Standard package, no new features. Adapted the published `src/inference.rs` next_states example into a policy wrapper and reused its four first-review vectors. Explicit default parameters select FSRS-7. No upstream crate source modified. |
| [clap 4.6.10](https://crates.io/crates/clap/4.6.10), 54fac10c7b2287eed9eff478105f86dc69aaf0a4 | MIT OR Apache-2.0, LICENSE-MIT and LICENSE-APACHE | std, derive, help, usage, error-context. Validates command input and generates help. |
| [serde 1.0.230](https://crates.io/crates/serde/1.0.230), 0233d417233589e5429d6235cacdb93d738d543a | MIT OR Apache-2.0, LICENSE-MIT and LICENSE-APACHE | Default std + derive, typed content and event model. |
| [serde_json 1.0.157](https://crates.io/crates/serde_json/1.0.157), fb0e0849a5f39efdf2847519d762fd130ec9f290 | MIT OR Apache-2.0, LICENSE-MIT and LICENSE-APACHE | Default std, UTF-8 JSON parsing and CLI output. |
| [unicode-normalization 0.1.26](https://crates.io/crates/unicode-normalization/0.1.26), 16c9597b73ec5b6b8ed55f4249a5ac854892544c | (MIT OR Apache-2.0) AND Unicode-3.0, LICENSE-MIT, LICENSE-APACHE, LICENSE-UNICODE and COPYRIGHT | Default std, NFC validation and answer normalization. |
| [unicode-segmentation 1.14.0](https://crates.io/crates/unicode-segmentation/1.14.0), 35ee5c10a5ff119d9e9197a475bd27fbe260978f | MIT OR Apache-2.0, LICENSE-MIT, LICENSE-APACHE and COPYRIGHT | Default features, UAX 29 extended grapheme clustering for clues. |
| [language-tags 0.3.2](https://crates.io/crates/language-tags/0.3.2), 96171963d2767d2a3a9bbb994383cd70ed62e5df | MIT OR Apache-2.0, LICENSE | Default features, BCP 47 parser. |

Only the FSRS example and vectors were adapted. The rest are unmodified dependencies. `cargo tree --locked` showed FSRS numeric and parallel dependencies including ndarray, matrixmultiply, wide and rayon, with rand/getrandom for upstream capabilities. No Burn, web stack, telemetry dependency or network requirement for scheduling. No external data or media assets. Both `cargo audit --version` and `cargo deny --version` reported missing subcommands, so no automated advisory or license audit was run.

## Host evidence

`cargo fmt --check`, `cargo test --locked` (eight integration tests), `cargo clippy --locked --all-targets -- -D warnings` and `cargo build --locked --offline` passed. The tests cover the published four-rating FSRS vector, repeat review timing, hint and rating policy, distinct senses, canonical text and CLI good/bad fixtures.

## Android feasibility

Local SDK has platform android-36 and platform-tools. Cached Gradle is 8.13. ADB `shell getprop ro.product.cpu.abilist` confirmed arm64-v8a as the first ABI, corresponding to `aarch64-linux-android`. No NDK was found in the SDK and `cargo ndk --version` reported no such command. After installing only the Rust Android standard library with `rustup target add aarch64-linux-android`, `cargo check --locked -p smrutra-core --target aarch64-linux-android` passed. `cargo ndk -t arm64-v8a build --locked -p smrutra-core` could not start because cargo-ndk is absent. Native linking, binding generation and device execution require a later NDK-equipped run.

[UniFFI](https://github.com/mozilla/uniffi-rs) can expose the existing Rust policy and scheduler through generated Kotlin bindings. It adds native builds and ABI packaging, but preserves the existing model and review vectors. [FSRS-Kotlin](https://github.com/open-spaced-repetition/FSRS-Kotlin) declares MIT in its README and implements FSRS-6; [java-fsrs](https://github.com/open-spaced-repetition/java-fsrs) offers a published JVM library under MIT. Kotlin and Java candidates can avoid the NDK, but neither was verified with the selected FSRS-7 model and golden vectors. A JVM adoption needs a verified FSRS-7 implementation or an explicit decision to select a shared FSRS-6 profile with parity tests. No Android bridge or alternative scheduler was adopted. Voclet and OpenLingo were left for the stages involving native UI because they offer no required core component here.

## SM-RAPID-01 additions

Existing FSRS 7.0.0 and Unicode components continue to run on Android using the pinned Rust code. No JVM scheduler port or whole-app donor was incorporated.

| Component | Version and use | Upstream license and source |
|---|---|---|
| zip | 9.9.0. Stored output and optional deflate via flate2/zlib-rs. Other compression and encryption features disabled. | MIT, LICENSE in [zip crate](https://crates.io/crates/zip/9.9.0). |
| sha2 | 0.11.3. SHA-256 with default features off. | MIT OR Apache-2.0, published license files in [sha2 crate](https://crates.io/crates/sha2/0.11.3). |
| uuid | 1.29.3. v4 and serde for portable archive identity. | MIT OR Apache-2.0, published license files in [uuid crate](https://crates.io/crates/uuid/1.29.3). |
| jni | 0.21.1. Safe byte-array transfer methods with no invocation feature. | MIT OR Apache-2.0, published license files in [jni crate](https://crates.io/crates/jni/0.21.1). |
| AndroidX | Compose BOM 2026.01.01, Material 3 1.4.0, activity-compose 1.11.0, core-ktx 1.17.0, lifecycle 2.9.4 and Room 2.7.2. Native Compose controls, Room SQL and standard Android SAF contracts. | Apache-2.0 in [AndroidX source](https://github.com/androidx/androidx). |
| Gradle build | Wrapper 8.13, AGP 8.13.2, Kotlin and Compose compiler 2.3.21. The Room annotation processor uses kotlin-metadata-jvm 2.3.21 to read the compiler and stdlib metadata. | [Gradle source](https://github.com/gradle/gradle) and [Kotlin source](https://github.com/JetBrains/kotlin) use Apache-2.0. AGP is published by Android Tools. |

No dependency source forks. The lockfile pins the exact Rust release graph. Android dependency versions are pinned at the application level. Tests exercise a synthetic 27-item pack, incompatible and repeated import, archive corruption and oversized data, and FSRS-backed backup replay. Android build and device gates are recorded on middle-man.

## SM-REDESIGN-01

- Reused Compose BOM 2026.01.01 and Room 2.7.2. The dashboard uses the selectable-tab and animated-navigation patterns reviewed in [Jetsnack Home.kt](https://github.com/android/compose-samples/blob/924e1b5587f54f1a8b48c39aee0f30c2f503f97d/Jetsnack/app/src/main/java/com/example/jetsnack/ui/home/Home.kt), Apache-2.0. Smrutra uses its existing page controller, original symmetrical bar and direction-aware transitions. No sample source was copied. AnimatedContent and AnimatedVisibility follow the [official Compose animation reference](https://developer.android.com/develop/ui/compose/animation/composables-modifiers).
- Inter regular variable and Rajdhani Bold come unmodified from google/fonts commit 97b86ff6f36da243cc5de16185f9e82eebec2970 under SIL OFL 1.1. Actual paths are ofl/inter/Inter[opsz,wght].ttf and ofl/rajdhani/Rajdhani-Bold.ttf. Their individual notices ship in res/raw and are readable from Settings. Teko is a local audit candidate only. No font is fetched at runtime.
- Enabled float_roundtrip in the existing serde_json 1.0.157 to preserve parsed backup floating-point values across serialization. No package version or dependency resolution change. The portable tests compare exact nested review-event and schedule values in v2 backups.
- Reused the local 384-by-384 waist-up cast sprites and the existing 2 MiB bitmap LRU. Rachel-only general transitions vary the existing approved-identity poses and never need a video, atlas or network resource. The shipped binary depends on separately staged local art.

For the open dock follow-up, inspected a shallow sparse clone of Android Compose Samples at the same pinned commit. Jetsnack's spring-selected color treatment informed Smrutra's tab tint transition. Smrutra retains its own centered Home action, fade into the device edge, and static colors under reduced motion. No upstream code or artwork was copied.

The Home encouragement now uses Bricolage Grotesque at weight 800. The unchanged variable font is from google/fonts commit 97b86ff6f36da243cc5de16185f9e82eebec2970, ofl/bricolagegrotesque/BricolageGrotesque[opsz,wdth,wght].ttf, under SIL OFL 1.1. Its notice is bundled and accessible in Settings.
