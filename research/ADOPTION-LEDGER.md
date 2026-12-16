# Adoption ledger

SM-001 adopted pinned FSRS-RS, Clap, Serde, Unicode libraries and a BCP 47 parser. See the [ledger at the verified implementation commit](https://github.com/sinethnimsara26/Smrutra/blob/da924e4afae2913997e2ffd1e4268f3e89ca70de/research/ADOPTION-LEDGER.md) for exact releases, upstream sources and licenses, local modifications and host/Android evidence. Candidate survey: [FOSS landscape](FOSS-LANDSCAPE.md).

## SM-JOURNEY-01

Reuse the existing pinned Compose BOM 2026.01.01, Material3 components, Room 2.7.2, Rust FSRS-RS 7.0.0, existing feedback dispatcher, cast cache and audit-only layout activity. Journey paths use native lazy lists, saveable page state, popup positioning, Compose drawing and animation with original Kotlin code. Existing course data continues through the JNI and Room interfaces. No dependency additions, public third-party app asset reuse, or AnkiDroid source transplant. Duolingo screenshots were visual references only. The local full-body illustration was prepared from the approved R-C character design, packaged as an opt-in local WebP via `-JourneyPortrait`, and kept outside the public tree under the established cast policy.

## SM-JOURNEY-02 / U030

Reused the existing Compose drawing, native lazy lists, accessibility and popup primitives, app audio/cast infrastructure and the Android audit runner. No dependency changes. The distinct full-body reaction is a targeted edit of the approved Rachel R-C art, supplied locally with the existing portrait build flow. Reference app recordings and screenshots stayed local. ADB screenrecord and FFmpeg were used for the motion audit. The Android host/device test, signing and alignment toolchain stayed on the existing build path. See [handoff](../coordination/HANDOFF.md) for source, checksums and verification.

## SM-JOURNEY-03

Reviewed the actual MIT implementation for the winding activity nodes, stationary button base and spring-travel face, and the matching lip displacement. Adapted these behavioral patterns into Kotlin Compose with existing theme, accessibility actions, and native press cancellation. The original code, exact source files, pinned commits and license notices are recorded in [UI sources on the implementation branch](https://github.com/sinethnimsara26/Smrutra/blob/9c3228ee98ab09591dc69b98e8f6cd43d4c2febf/docs/UI-SOURCES.md). The branch uses existing Compose, Room, Rust SMR2 validation and Android signing tooling. Demo state lives under the separately installed Android application ID.
SM-JOURNEY-04 AndroidLiquidGlass 28df770f7a7b4e5aec58b3a27e4e242c72739625 Apache-2.0 Lens.kt and LiquidButton.kt patterns adapted in bounded API33 AGSL chrome with solid fallback. See docs/JOURNEY-04-SOURCES.md at c70f05ef4f5689f347ab849349ecf38ff457e7d6. Release build and handset path checked. Isolated cost open.
