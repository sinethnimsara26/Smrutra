# Adoption ledger

SM-001 adopted pinned FSRS-RS, Clap, Serde, Unicode libraries and a BCP 47 parser. See the [ledger at the verified implementation commit](https://github.com/sinethnimsara26/Smrutra/blob/da924e4afae2913997e2ffd1e4268f3e89ca70de/research/ADOPTION-LEDGER.md) for exact releases, upstream sources and licenses, local modifications and host/Android evidence. Candidate survey: [FOSS landscape](FOSS-LANDSCAPE.md).

## SM-JOURNEY-01

Reuse the existing pinned Compose BOM 2026.01.01, Material3 components, Room 2.7.2, Rust FSRS-RS 7.0.0, existing feedback dispatcher, cast cache and audit-only layout activity. Journey paths use native lazy lists, saveable page state, popup positioning, Compose drawing and animation with original Kotlin code. Existing course data continues through the JNI and Room interfaces. No dependency additions, public third-party app asset reuse, or AnkiDroid source transplant. Duolingo screenshots were visual references only. The local full-body illustration was prepared from the approved R-C character design, packaged as an opt-in local WebP via `-JourneyPortrait`, and kept outside the public tree under the established cast policy.
