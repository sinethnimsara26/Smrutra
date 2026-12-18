# SM-JOURNEY-04 source and asset notes

The user-provided Android reference lasts 14.09 seconds. Local sampling at 12 Hz around the answer shows the existing third option light up around 8.0 seconds, the status panel enter from the bottom around 8.1 seconds, and the character change to the raised-fist reaction around 8.3 seconds. The audible segment crosses −35 dB at 8.112 seconds and drops below it at 8.920 seconds. The clip provides a correct-answer example. Smrutra applies its own gentler treatment to a wrong answer. The reference remains local.

The native AGSL chrome effect follows the bounded lens and separate refraction height/amount pattern in [AndroidLiquidGlass Lens.kt](https://github.com/Kyant0/AndroidLiquidGlass/blob/28df770f7a7b4e5aec58b3a27e4e242c72739625/backdrop/src/commonMain/kotlin/com/kyant/backdrop/effects/Lens.kt) and the sampled/blurred backdrop treatment in [LiquidButton.kt](https://github.com/Kyant0/AndroidLiquidGlass/blob/28df770f7a7b4e5aec58b3a27e4e242c72739625/app/src/commonMain/kotlin/com/kyant/backdrop/catalog/components/LiquidButton.kt). The app uses its own chrome scene shader. Its visible header and capsule share scene coordinates, and the capsule offsets and filters samples from that field. Android API 26–32 uses a solid fallback. The Apache-2.0 notice is saved in the licenses directory. No library dependency or toolchain change.

The weekday development wardrobe uses the approved Rachel character as a reference. The seven designs are lavender cardigan and jeans, printed short-sleeve blouse and denim shorts, long-sleeve white blouse and pleated skirt, sleeveless collared midi dress, striped long-sleeve shirt and overalls, zip-front track jacket and joggers, and a cable-knit sweater with wide-leg trousers. Originals and earlier alternate-color sets remain local. Export-RachelWardrobe.ps1 cuts the five reviewed atlases, verifies transparency and silhouette size, pads assets, and writes the local asset hashes. The current set has two full-body poses and four lesson renderings per outfit. Two lesson renderings are waist-up derivatives of the matching path poses. The other two are separately drawn thinking and supportive gestures.

A separate lesson atlas provides crop top, V-neck and beach swim-top looks, each with a pleading and a celebratory pose. Recognition uses the V-neck look. Contextual questions use the crop-top look except for explicitly beach or swim prompts, which use the swim look. The seven weekday outfits continue to drive the path and other lessons. The supplemental atlas adds six original poses.

Follow-up reaction sheet extra-reactions.png uses extra-tops.png as its image reference. Each column adds supportive and thinking views in the same outfit. Total 42 weekday renderings plus 12 themed lesson views, including 14 derived weekday crops. Private source atlases and the localCastAssets directory are local build inputs. Recognition now progresses from thinking through pleading to support or cheering. A miss no longer requests the celebration intermediate frame.

## Final weekday artwork
The expanded set supersedes the intermediate crop counts above. The local source directory contains 16 transparent sheets. New add1–3 use the original full-body sheets as references for wave and invitation. Add4–7 use the weekday portrait sheets for eight reactions. Add8–9 replace the 14 waist crops with original open-palm and heart gestures. The exporter reads the reviewed row boundaries, preserving earlier source files. All seven weekdays have four path and twelve lesson cells, plus twelve separately themed views. Total WebP bytes 14,117,144. See JOURNEY-04-WARDROBE.json for the per-cell manifest. Source sheets and packaged art stay local.

Run tools/Export-RachelWardrobe.ps1 with -SourceDirectory pointing at the private sheets and -AssetDirectory android/app/build/localCastAssets/cast/wardrobe before assembly. Run the isolated connected suite with -e requireWardrobe true to enforce the 124-file matrix and alpha checks. New rating reactions are support, reflection, thumbs up and laughter. Completion uses surprise, laughter and applause. Recognition keeps its themed outfit. The popup now samples the shared chrome scene through a rounded rectangle lens whose sample origin tracks arrival. The drawer header uses the capsule lens. This samples app-owned texture only and does not capture arbitrary underlying text or artwork.

## Consecutive correct recognition answers
Rechecked the supplied local video at 7.5–9.5 s. At about 7.9 s the diagonal answer sweep starts, the character dips, and the bottom edge rises. Around 8.3 s the fist peaks. The original six-frame Rachel illustration in victory.png uses a 3 by 2 grid with shared baseline. The exporter writes cast/motion/victory.webp (864 by 576, 458690 bytes). RecognitionGuide advances at 65, 185, 255, 380, 510 and 640 ms on the answer clock. The single active recognition question holds the decoded strip, 1,990,656 bytes at ARGB8888. Each correct result plays the original dip, leap and rebound. Other activities retain clothing-specific gestures. Reduced motion bypasses the jump. The response surface rises with its action, particles and edge arcs, while the tile gets a 355 ms light sweep. The source clip stays private.

## One-shot celebration and return to rest

The owner requested a single cheer, a smooth return and eye-only blinking while waiting. Sampling the supplied reference at 8 Hz and then 24–30 Hz across the release and blink shows one raised-arm hold, a return around 2.6 seconds after success and a blink about 1.3 seconds later. The previous repeat is retired.

The original private nine-frame settle.png (1254 square, SHA-256 78123cd0f29b3e6dc8abf9f019fa2fb9d0f22c52ce9cc990f3251a2d9f77988a) was generated from Rachel’s own bent-arm and relaxed portraits. Keep it beside victory.png when running the existing exporter. The new 864-square lossless sheet costs 2,985,984 decoded ARGB bytes. At 2070 ms the return begins, reaching its final frame at 2690 ms. At rest, two registered eyelid paths change for 164 ms at a time. No moving body, looping victory, second sound or second haptic. Reduced motion skips this sequence. The recording and vibration log verify behavior, not subjective animation approval.

## Unfinished activity motion

Inspected the 54.109 s owner recording (720 by 1610, 3659 frames, variable cadence). A path overview located the idle section at 11–25 s, launch and dismissal cycles at 25–31 s and a course tray at 45–50 s. The tray slides from the header over a shaded path and was left unchanged in this pass.

Sampled the green panel bounds at quarter resolution with decoded presentation timestamps. The first observed panel width was 76 px at 25.805 s, 120 at 25.866, 142 at 25.944 and 146 at 25.986. The second went from 95 at 27.895 to 146 at 28.045. The top stayed at crop row 62–63. At 30.720 the width was 145, at 30.771 it was 80 and at 30.870 it was 1. Timing precision is limited by frame cadence. The action arrives after the title. The idle symbol bobs under uneven bursts of pale light. No source video or reference artwork is shipped.

Smrutra uses a 220 ms cubic expansion about the pointer and a 142 ms collapse. The action reveals from 94 to 185 ms with a reflected band from 165 to 710 ms. Each unfinished activity has a plan-dependent 1810–2342 ms period. A rim light, short angular flashes and a moving glyph share one draw clock per visible active bubble. Completed nodes have a static glass face. Idle motion pauses during scrolling and is omitted under reduced motion.

## Self-rating reaction set

The five looks rotate by plan day plus slot ordinal. A four-question plan shows four of five looks, with the next day rotating the starting look. The reveal and saved reaction stay in the same outfit. Again rests a hand on the heart, Hard lifts a fist, Good winks with a thumb up and Easy laughs with two raised fists. Reduced motion shows the final still. The recognition victory sheet remains separate.

Generate the 30 private 320px WebP portraits before assembling with tools/Export-RatingArt.ps1 -SourceDirectory <private-rating-art> from the repo root. This uses three original imagegen atlases based on the existing adult Rachel portraits. As with the weekday wardrobe, retain the source PNGs locally. The connected wardrobe test now verifies the rating set too. SHA-256 source checksums follow.
- cobalt.png 8D5FBA845C3DC05019A00F010A401A31FAC658BAA13EEDDF0FFB954F36FEE80B
- prompts.png 5BD766B8C1D2C5515FD40BF9F12B9E526BEB594F0727E92A5AF1BA4D8731CD93
- reactions.png 8C2100C6A35FA24FC6D815EC47A400738C4AC8DAC3B7445E66FBE198510B122F

AnswerGlass is an original Android RuntimeShader using rounded distance, a bent light field and directional edge reflections. It renders behind live text. API levels below 33 and the solid audit variant use a high-contrast opaque fallback.

## Home idle animation

Reviewed the owner’s 68.01 s screen recording (19:39:17) locally. It shows recurring short poses, prop interactions and pauses on the path. No reference frames or audio are bundled. Seven original transparent imagegen atlases use the existing Rachel outfits. The Wednesday sheet established the gesture layout for the other six. Keep the source sheets as 1.png through 7.png in the private idle directory. From repo root run tools/Export-Idle.ps1 -SourceDirectory <private idle directory> before assembly. The following SHA-256 values identify the inputs.
- 1.png DA7C932FB89244613BE1705FDC72F29DF111287B11C91A664A6AF3580CDDBCAC
- 2.png A129EC817ABF8108A923415F76D8A6C73EBB7C350F265219F55B6F334DAA04B4
- 3.png 5054522BCCF43CCC56F1FBB9AB40B97FDABA555B6FABE906978395745BC79C3B
- 4.png 91F612AA55E96CBB8A37F3C5BC1CAB3F8FB30DA9D6DB417F5FD95C30AE1ED3F0
- 5.png 1FA2EC2198B5A070F67D872238AC2686CAEB4E03135C7FCE935BBB1EE566C289
- 6.png 13F34CEAF594C12DE28B247719D2804A3287094C210AFE3FBE5EFB336B53DDC8
- 7.png D13DA8D446C4062A66AF71104E9CA3EBF968FE15ECED8DA8A12EA00E2DB2BAA2

Each 1080 by 1520 WebP contains 30 cells at 180 by 304. The visible weekday loads on an IO dispatcher, about 6.26 MiB decoded ARGB. The animation shuffles seven standing phrases and varies their rests, then reaches, pulls in a chair, sits, dozes, stretches and stands. Adjacent drawings play through seven precomputed motion frames. A reverse transition reads its strip backwards. The timeline stops when focus or resumed lifecycle is lost. Reduced motion and disabled system animators use the still wardrobe. Invitations, greetings and milestone reactions take priority. Missing local artwork falls back to the existing still.

### In-between frames and sharpness
Key poses use lossless WebP. The offline build uses [nihui/rife-ncnn-vulkan 20221029](https://github.com/nihui/rife-ncnn-vulkan/releases/tag/20221029) (MIT, Copyright 2020 nihui), model rife-v4.6, based on RIFE by Huang et al. No executable, weights, Vulkan dependency or inference is included in the Android app. From the repo root run the following with the extracted Windows package and an empty scratch folder after Export-Idle.ps1.

    powershell.exe -NoProfile -File tools/Bake-IdleMotion.ps1 -RifeDirectory <package> -Scratch <work>

The offline tool stages 24-bit RGB over a key color, samples eight frames per interval, restores transparency and packs the seven interior frames as one 1260 by 304 strip per unique edge. Use Windows PowerShell with System.Drawing and FFmpeg. The input walk and IdleCycle.kt must stay in sync. One day contains 30 original cells plus 41 strips of seven images, 317 frames per day. The active strip adds about 1.46 MiB decoded. The generated intermediates approximate occlusions, especially fingers and chair edges, and are not hand-drawn. Only reviewed synthetic screen recordings belong on visual-evidence.

Android 13+ applies a bounded five-sample local contrast pass after scaling. Earlier versions display the lossless keys and the same motion strips without that pass.

## Lesson motion and finish
The local 119.42 second owner reference (20:51:28) shows blue selection, a diagonal light pass and result wave around 11–15s. The last answer is followed by a character and headline around 105–107s, then staggered statistics at 107–109s. No original reference media is included. Smrutra uses local progress only. Recognition shows correct count, rounded accuracy and longest consecutive run. Ratings count each self-assessment independently. Completed primary sessions preserve unaided, assisted and missed totals. No artificial time or XP.

The finish uses the packaged Bricolage Grotesque display face, timed scale and movement, a shared FinishLight shader for the background, refractive stats panel and action, and a specular Continue sweep. The glass is a procedural Android effect with an opaque pre-33 fallback. The button can be used during the sequence. A random Rachel gesture marks the midpoint of recognition without intercepting taps. Suppress animation for reduced motion or disabled Android animators.

Use the idle export dependencies above with tools/Bake-IdleMotion.ps1 -Lesson after generating the existing rating and victory/settle assets. Use a separate scratch directory for the lesson build. Its 38 transparent strips include seven RIFE in-betweens each. They cover the jump, return to rest, rating reveals and rating gestures. The source drawings, binary tools and private cast pack remain local. Interpolation can soften very fast hand motion. Playback samples by elapsed time, so short intervals can skip frames.

### Proportions and light
At 111 seconds the reference character spans roughly half the width, with three compact metrics. Our earlier circular backdrop occupied about two thirds and added a second outline above the glass. Keep the portrait free of that ring, feather its base and use one divided panel. Compare [Apple Liquid Glass](https://www.apple.com/newsroom/2025/06/apple-introduces-a-delightful-and-elegant-new-software-design/) for continuous lighting and [Workout Sum](https://workout-sum.com/) for compact colour-coded metrics on dark surfaces. This implementation refracts its own scene, without sampling system content. In the HONOR comparison at 135% text the third label initially fell below the viewport. Use horizontal label/value pairs for large text and keep scrolling available for smaller screens.

The same lighting follows lesson progress across the question background, prompt and answer choices. Keep neutral options darker than active or graded states. The bottom action lights up on selection. The lesson composition scopes these changes so game controls outside lessons keep their original style. Compared the same compass prompt on the HONOR before and after, including a wrapped two-line choice.

### Shared application lighting
Replaced the separate home chrome shaders with the lesson lighting, including the drawer, course picker, overview cards, settings and library header. Flat library rows avoid individual shader instances. The shared 96 by 192 ARGB texture stores only low-frequency lighting (72 KiB). Android samples the texture with linear filtering. Rim and press shading remain per pixel. Home has no continuous light animation. Motion remains tied to existing gestures, mascot beats and transitions.

One matched HONOR API 34 debug comparison using a synthetic English demo library after four recognition and four rating answers. Force-stop and reopen, wait three seconds, capture Home, reset gfxinfo, swipe up/down for 450 ms each with 700 ms rests, open menu, wait one second, sample gfxinfo and meminfo. Before the application-wide light update vs after, p50/p90/p95 in ms were 16/30/36 vs 14/23/31. PSS 172258 vs 168737 KiB. Cold launch 1687 vs 1706 ms. Final Android jank 26 of 317 frames. This is a single observation with variable mascot motion and device load. No claim of a general speedup or battery improvement.

### Motion and legibility follow-up (2026-12-16)
Owner requested smoother Continue and route changes, readable low-vision typography, title-initial demo words, fewer empty regions except reserved variable content, and glass activity circles and panels with limited overhead. Baseline 4cb55ee2027158793ed0e3dabc4d14cb0165b2a6 on PR #10.

- [Atkinson Hyperlegible Next](https://github.com/google/fonts/tree/main/ofl/atkinsonhyperlegiblenext) adopted locally for reading. Font Git blob 92a357554bdcca62a7e80d5e3724bf4eb8932e5e and bundled OFL blob 88955733b80000358ef3e5521f3369b276e066a9. License in About. Preserve display face for headlines. Initial titlecase changes presentation only and preserves the rest of the spelling.
- [Jetsnack](https://github.com/android/compose-samples/blob/main/Jetsnack/app/src/main/java/com/example/jetsnack/ui/JetsnackApp.kt) informed coordinated layer fades and persistent navigation state. Use existing Compose layers for direction and easing. Keep one live destination, avoiding duplicate lesson effects. The progress track stays fixed. Feedback departs over 105 ms and the next body settles over 360 ms. Reduced motion skips the handoff.
- [AndroidLiquidGlass Lens](https://github.com/Kyant0/AndroidLiquidGlass/blob/28df770f7a7b4e5aec58b3a27e4e242c72739625/backdrop/src/commonMain/kotlin/com/kyant/backdrop/effects/Lens.kt) informed separating refraction width and displacement. Our circular lens samples the existing 72 KiB illumination map with a half-diameter radius, preserving node fill and icon. Cached brushes supply the reflections. No live blur capture, new animation timer, vendor SDK or copied reference code.
- [Apple typography](https://developer.apple.com/design/human-interface-guidelines/typography) and [motion](https://developer.apple.com/design/human-interface-guidelines/motion) informed hierarchy, scaling, and the stable anchor. The question reserves space for variable feedback and a midpoint caption. At 200% the first candidate needed scrolling for the last choice. Tighter insets and a smaller guide brought all three into view on the HONOR. Scroll remains for longer prompts.

One shader and paint are remembered per mounted lens. Only the soft circular lighting sample ignores shifts under 24 physical pixels. Geometry and hit bounds retain full precision. The OFL is verbatim including upstream trailing space on line 21.

Same debug Home swipe/drawer method as above. The earlier build measured 14/23/31 ms and 168737 KiB PSS once. First candidate measured 14/27/36 and 174180 KiB with 24/318 frames janky. Final three cold starts in ms, gfxinfo percentiles, janky/total frames and PSS in KiB follow.

| Launch | p50 | p90 | p95 | Janky | PSS |
| --- | --- | --- | --- | --- | --- |
| 1690 | 14 | 26 | 38 | 23/306 | 178256 |
| 1860 | 15 | 27 | 32 | 32/314 | 167364 |
| 1798 | 13 | 25 | 30 | 18/313 | 171936 |

No demonstrated across-the-board resource reduction. These samples do not measure every navigation frame. The audit captures cover recognition, all four self-ratings, Home, drawer, Library, Progress and Settings. Accessibility checks here are a 200% sample and visual review, not certification. Verify longer user decks and subjective timing with the owner.

### Living glass, 2026-12-16
Owner follow-up from d8d52f7. Keep glass moving subtly, remove distracting decoration, preserve low-vision legibility and improve hierarchy and spacing. Rust does the exposure calculation at build preparation time. No new runtime dependency. From the repository root run:

    rustc --edition 2024 tools/glass.rs -o ../bakeglass.exe
    ../bakeglass.exe
    rustc --edition 2024 --test tools/glass.rs -o ../testglass.exe
    ../testglass.exe

The generator constrains relative luminance after 8-bit quantization. Android reads the checked-in RGBA8 map. The 73,728 byte APK entry matched SHA-256 BEFE79BE521DED8BB8559BCBCB5450AE279DC661AF3D5B1CF6666F2B69583C30. All 18,432 samples and the shader interior ceiling passed 7:1 for #C5D2E5 and 4.5:1 for #FF898D. Scope is the tested palette on the field and glass interior. Other overlays, transitions, font rasterization, real-world vision and panel colour reproduction need separate review.

One lifecycle-bound clock moves narrow cached reflections. No per-frame FFI or full-screen backdrop capture. Reduced motion, disabled system animators and power save suppress drift. Older Android uses solid colours. The separate answer shader, angular flashes and duplicate highlights were removed. The success glint stays on the lip. Library filters wrap in a shared row. Settings descriptions, result labels and portrait spacing were adjusted. The reserved lesson area accommodates wrapped answers, a midpoint cue and feedback wave without moving the Continue target.

HONOR API 34 synthetic audit. With the Compass prompt untouched, reset gfxinfo then sample five seconds. Moving the entire lighting field initially produced p50/p95 20/46 ms and 43/50 janky frames. Two moving radial gradients produced 27/40 and 39/39. Final static field plus narrow strips measured 15/24 and 28/78. Different update frequencies, one run each, still missed deadlines. Home swipe and drawer check per above measured 14/26/34 ms, 22/327 janky, 174903 KiB PSS. No general battery or speed claim.

Two idle PNG captures separated by 4.6 seconds plus capture latency changed in the answer group but matched exactly within the first two answer labels and bottom action. On the published 720-wide cropped images driftA and driftB, compare FFmpeg crop=w:h:x:y and -f md5 using 640:750:40:606 (different), 540:110:90:694, 540:58:90:910 and 550:60:86:1396 (identical). Reduce motion toggled off/on/off in the audit app. Two app-only captures while enabled both had decoded MD5 1a04cb010140780dabb29178701314d9, so only one is archived. Tested Compass at 200%, 4/4 recognition and one of each self-rating. No personal captures published.
