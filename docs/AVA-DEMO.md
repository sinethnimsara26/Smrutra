# English demo audio (SM-AUDIO-01)

## Rebuild on the authoring PC

Use only the two synthetic Journey fixtures. The desktop tool uses the existing Hindi reader adapter and its pinned edge-tts 7.4.2 environment. Only missing texts are sent to Edge. Do not run against a personal export. Keep generated media, staging and enriched packs private. Service output has separate terms from the client library.

From the repository root in PowerShell with FFmpeg on PATH, set HINDI_READER to the Hindi textbook checkout. Choose an unused output filename because the Rust CLI refuses to overwrite files.

```powershell
$h = $env:HINDI_READER
$env:PYTHONPATH = "$h/tools"
$env:PYTHONDONTWRITEBYTECODE = '1'
$p = "$env:LOCALAPPDATA/SmrutraAva"
& "$h/work/edge-tts-venv/Scripts/python.exe" tools/ava.py $p
if ($LASTEXITCODE) { throw 'Incomplete speech batch' }
cargo run --locked --offline -p smrutra -- audio-pack $p "$p/English-Ava.sma" specs/fixtures/learning-demo-v2.json specs/fixtures/recognition-demo-v2.json
```

The adapter's exact-request cache lives under provider/. Raw role keys include sense, part of speech, text, role, voice, normalized gain policy version and default settings. The provider can reuse identical requests such as both payment and battery uses of “charge”. Their meanings and examples remain separate. Eight cloze examples come from authored exercises. The 28 new sentences live in the generator. Any authoring change needs review against the intended sense, including the spoken tense of “read the room”.

Each output is independently decoded. Keep the leading MP3 reservoir intact and 168–192 ms beyond the last sample above −60 dBFS where available. Change MPEG-2 mono global gain in 1.505 dB steps, verify reversible frame edits and measure integrated loudness and true peak again. No lossy transcode. The reference target is −19.5 LUFS with peak protection. The local audit.json rows append LUFS and dBTP to the fields below.

## Import and recovery

Open the isolated Demo library. Choose Import a pack from the drawer and select the .sma file. Allow the first import to finish while the decoder checks each unique clip. Reimport is safe. Settings → Feedback shows the installed clip count, speech toggle and speech volume independently of sound effects and haptics. No Android network access or speech synthesis is required.

SMA1 is an optional companion to existing SMR1/SMR2 content. It cannot create or update items, reviews, XP, or a plan. Android accepts it in Demo only. The format uses the following bytes in order.

1. UTF-8 header with tab-separated fields SMA1, en-US-AvaNeural, +0%, +0Hz, mp3, gain1 followed by LF.
2. One LF-terminated TSV row per (sense ID, revision, role, exact text, lowercase SHA-256, byte length, duration in ms). Allowed roles are target, meaning and example. A blank line ends the index. The hash binds the file and exact text is the text revision for this role.
3. One MP3 per distinct digest in first-reference order, followed by the raw SHA-256 of everything preceding the trailer. The only allowed relative filename is derived as <digest>.mp3. No supplied path, URL, archive traversal or compressed expansion. Integrity checks detect corruption. Use trusted packs only, since a checksum cannot authenticate a speaker or prove what the recording says.

The 4 MiB pack limit includes the index and trailer. Up to 256 rows, 64 KiB staging index, 72,000 bytes per clip, mono 24 kHz 48 kbps MP3. The importer checks lengths, revision, text, hashes and decodability before publishing an atomic index. Demo reset keeps that local index. Each question checks its current sense and revision. Missing audio falls back to text. A new sidecar replaces the previous index. Never restore a backup expecting portable media. Existing backups are capped at 8 MiB and exclude the audio directory. Keep the .sma alongside the backup and reimport it in Demo on a new installation. Restore on the same phone retains compatible media.

## Playback contract

A foreground owner handles one MediaPlayer, audio focus, a duration watchdog and existing SoundPool cues. The question token invalidates old callbacks. Stop cancels the current and queued clips. A submitted review uses existing grade transactions and checkpoints. Audio playback is transient and never replays a grade.

- Recognition says the word, then after Check plays feedback followed by meaning and example.
- Self-rating reveals immediately. Any grade interrupts explanation and keeps existing auxiliary scoring.
- Recall and typed cloze speak the correct form before the result. Correct and assisted results allow immediate action while the example plays. A miss waits for the full example unless skipped or interrupted. Back, missing files, mute and errors cannot leave a permanent lock.

For an isolated device test, build with -PauditSandbox and place the private .sma at files/Ava.sma under com.smrutra.app.audit using adb run-as. Pass -e requireAva true to AndroidJUnitRunner to require the real-media import test. Audit-only SmrVoice timestamps use the device monotonic clock. Effect times reflect SoundPool dispatch and known sample lengths. Hardware output latency and user preference require listening.
