# SM-001 foundation policies

Keep entry, sense and learning-item IDs explicit and globally unique within the content file. Preserve a sense and item's IDs when revising its wording, and increment the revision. Assign fresh IDs if changing the sense itself. Each sense gets one `meaning_to_form` item. Different senses can share the same written answer and accumulate independent review histories. Text must be nonblank NFC without control characters. The CLI also checks ID uniqueness and BCP 47 tag syntax beyond the JSON Schema's structural checks.

Answers use NFC and trim surrounding whitespace. English matching applies Unicode lowercase, while other languages compare canonical text exactly. Explicit accepted variants apply to their own sense. Hints process extended grapheme clusters before masking each space-delimited part of a phrase. Two- and three-cluster parts show the first cluster, four through seven show the first and last, and eight or more also show the middle cluster. One-cluster parts remain masked. Inspect supports unaided and hinted questions.

## Review policy

The scheduler pins FSRS-RS 7.0.0, the 34 released FSRS-7 defaults, and 0.90 desired retention. It persists the model label, crate version, parameter vector, stability (including the fast component), difficulty and raw fractional interval in the emitted schedule. Wrong or revealed first recall maps to Again. Correct hinted first recall and recognition produce an event without a schedule update. Correct unaided recall uses the requested rating, defaulting to Good in the CLI. Retries and timing are recorded independently and never change the rating. A missing schedule on a practice event means the caller keeps its previous schedule.

The demo stores UTC Unix seconds and measures elapsed days between UTC midnight boundaries. It projects a coarse UTC due day by rounding the raw interval up to a whole day. The raw interval remains available for later subday learning policy. Device-local day policy and durable event storage are future integration work. The CLI does not persist previous state.

## Android feasibility

Use the narrow Rust review boundary as the candidate UniFFI interface so Kotlin can share the exact scheduler and vectors. Binding generation, NDK linking, packaging an arm64-v8a shared library, and execution of the same vectors through Kotlin are the next gate. The [Android tooling findings](../research/ADOPTION-LEDGER.md#android-feasibility) record the measurements and JVM fallback constraints.
