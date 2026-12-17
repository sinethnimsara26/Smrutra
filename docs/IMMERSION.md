# Offline Demo speech and Rachel motion

## Rebuild the private audio

Use the PC environment in AUDIO-02 with edge-tts 7.4.2, the reader's edge_speech module, ffmpeg and its existing gain pass. Run from the repository root with an external private workspace.

```powershell
python -m edge_tts --list-voices | Select-String 'hi-IN-SwaraNeural|en-US-AvaNeural'
python tools/swara.py $privateHindi
python tools/verify_immersion.py $auditResults $existingAvaPack "$privateHindi/Hindi.sma"
```

Only the authored Demo fixture is sent for synthesis. Preserve the original English SMA1 sidecar. The additional SMA2 file covers 16 Hindi journey senses and two learning senses. Each target and example uses Swara. Each English definition uses Ava. Default rate and pitch, no transliteration. Rebuild after changing a text or revision, and keep DemoExamples.kt synchronized. Import each sidecar through Demo's existing import action. They may be installed in either order. Reimport both after moving a database backup to another device. Neither the MP3s nor the active index are in the backup.

SMA2 uses UTF-8, with a header of tab-separated SMA2, roles, +0%, +0Hz, mp3, gain1. Append course ID, locale and voice ID to each legacy seven-field row. Keep one blank line, first-occurrence-ordered unique MP3 payloads and the 32-byte SHA-256 trailer. The atomic index holds at most 256 roles and 64 KiB. Imports retain the other course, require exact sense, revision, role and text, and check hashes, MP3 framing and Android decode before committing. A corrupt stored asset fails closed. Reimport its course to repair it. Keep the combined unique bytes plus metadata within 4 MiB.

For the isolated test package, stage Ava.sma and Hindi.sma in files on a clean audit profile. Run the connected suite with requireAva, requireHindi and requireWardrobe true. The VoiceJourneyTest opt-in runner takes voiceJourney=true, language=hi or en, and batch. Use rating and recall for Hindi. Keep the existing English rating, recognition, extra, cloze, contrast, recall and reopen runs. Save each runner log plus files/matrix-BATCH.tsv and files/timing-BATCH.tsv as BATCH.log, BATCH.tsv and timing-BATCH.tsv. Prefix Hindi batch names with hi-. Export active, sha256sum *.mp3 and wc -c *.mp3 from the isolated no_backup/demo-ava directory as index.txt, installed.txt and sizes.txt. The verifier checks both sidecars and all callback traces. Test sequences are synthetic and never touch the main profile.

## Rebuild motion

Use the existing private Export-Idle and Export-RachelWardrobe outputs and RIFE ncnn Vulkan v4.6. Bake-IdleMotion.ps1 takes RifeDirectory, Scratch and Assets (the cast directory). Use distinct, empty scratch directories for the standing pass, the -Lesson pass and the -Scout pass. The latter takes the private 2172 by 724 transparent Monday pose sheet and uses three poses. Retain the original source privately. Check the staged assets with python tools/check_motion.py CAST_DIRECTORY. Check intermediate frames composited on the actual background, because RGB in transparent pixels may contain matte colors.

* Seven daily 30-cell Home atlases share 41 undirected edge names each. Monday adds hands on hips, scouting and a forward lean, and three additional edges. A horizontal Home strip contains fifteen 180 by 304 cells. Standing motion uses 510 ms and chair movement 620 ms per edge. Reverse playback reuses one strip. Trigger only on uninterrupted Home inactivity, once per visit. Touch moves the deadline. Focus loss, overlays and lifecycle suspension cancel the wait.
* Lessons draw from a shuffled deck of day1 through day7, cobalt, v-neck, coral, beach and crop. Six endpoint poses per look share five directed strips through ready. Weekday originals use think, ready, reflect, support, thumb and laugh. The special looks use think, ready, again, hard, good and easy. Each 3840 by 256 strip holds 15 frames. Sample 32 subdivisions offline and accelerate across weekday arm occlusions. No runtime inference. The same display-frame clock drives Home and lessons, skipping obsolete frames after a stall.
* Each finish uses the stored last look and one of three paths from ready. The paths are easy → ready → good, good → ready → easy, and again → ready → easy. This gives 36 combinations from shared poses. Each settles back into the open-eyed ready portrait. FinishEyes.kt defines eye landmarks per ready illustration in a 400-unit square. Recheck them on the handset if replacing a sprite. The stars pulse and turn on the portrait's exact strip frames. A 225 ms eyelid gesture fires after settling, then sleeps for a randomized 2.9–5.5 s between blinks. Lifecycle suspension cancels the coroutine and the reduced-motion path stays still. The independent audit fixture ImmersionTest#completionMatrix accepts matrix=true and count=36. It renders real completion components with synthetic stats. It does not submit answers. For continuity also test a real Demo lesson.
* Profile-local wardrobe preferences retain 128 logical question choices and 32 recent session finals, including the selected variant. The selector avoids consecutive repeats at deck boundaries. Restoration skips the completion movement. Reduced motion selects the final endpoint. Do not preload a wardrobe or keep all decoded strips in memory. One full lesson strip costs 3,932,160 bytes in RGBA and one Home strip costs 3,283,200. Measure process PSS separately.

No generated audio, private art, test profile dumps or signing material belongs in Git.
