# Jake and Rachel model pilot — rejected round 1

Both directions below were rejected and are retained as design history. See [round 2](ROUND-2.md) for the current candidates.

Two paired contact sheets were created with Codex's built-in image generator from text only. Each has Jake on the upper row and Rachel below. Read left to right for front, three-quarter, side and close-up. The candidates are local for review. No art is installed or packaged.

| Candidate | Jake | Rachel | Production review |
|---|---|---|---|
| A · Everyday | Slate overshirt, charcoal tee, straight jeans | Shoulder-length blonde hair, coral tee, straight jeans | Hands visible in the turnarounds. Stronger starting point for hand studies. |
| B · City weekend | Navy knit polo, cropped black hair, slate chinos | Wavy blonde bob, teal hoodie, wide-leg jeans | Cleaner outfit and head-shape contrast. Hands mostly in pockets. Needs a separate hand reference. |

Both close-ups show Jake's blue eyes and visible stubble and Rachel's green eyes. Fine details vary across angles. Standardize facial geometry, garment seams and iris colors after approval. Rachel is proposed as an adult aged 19. Neither sheet establishes precise relative height, body measurements, relationship history, or a runtime asset. A is the recommended reference direction for both characters. Reviewers can choose each character independently.

## Identity and production contract

The build-time lead map references the existing registry. Jake (lead_male) provisionally maps to context and Rachel (lead_female) to recall. The review guide and runtime labels stay as they are until approved integration. Use separate character, outfit, expression and variant IDs. A pose falls back to neutral only within the same lead, outfit, rendering variant and canvas/anchor. Otherwise the native placeholder remains available. Concept sheets stay in a local master folder outside Android assets. Only approved, transparent pose derivatives belong under derivatives. The QA workflow uses synthetic fixtures.

Run `powershell -File tools/Test-CastAssetPipeline.ps1` to verify the contract. Run `tools/Test-CastAssets.ps1 -Manifest <manifest> -AssetRoot <folder>` to validate assets. PNG requires System.Drawing on Windows. WebP validation uses cached ffprobe. Paths, revisions, SHA-256, actual canvas, anchor, provenance and compatible fallback are checked. Keep concept masters and generated output provenance together. This gate does not inspect alpha quality or pose anatomy. Check those visually on a dark background and at app size before shipping. Full-pose derivatives are the initial candidate. Layered art requires a later layer compatibility and compositing pilot.

Lossless WebP decoded to identical RGBA hashes on the two 1536 × 1024 sheets. Relative to PNG the bytes fell from 1,907,797 to 1,322,400 for A and from 1,954,612 to 1,305,856 for B. This supports lossless WebP as the initial derivative choice. These sheets are opaque. Measure alpha edges, decode latency and memory again on approved transparent sprites.

## Source records

| Master | SHA-256 | Provenance |
|---|---|---|
| A-everyday.png | 0e047d6476a60e6fc2b9aa0b1d215b52bc5d956e79c39ba672172cb7182cc6b8 | Built-in image generation, text-only, local review candidate |
| B-city-weekend.png | acc226f642650992c19c922da214001c54914b9028a8a198aa25717da0531192 | Built-in image generation, text-only, local review candidate |

Original generated proposals with no supplied franchise or third-party visual references. No distribution license has been assigned to the candidates. Art must clear the user approval and provenance checks before production. Deployment is unnecessary for model-sheet review.
