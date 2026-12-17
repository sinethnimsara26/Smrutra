# SM-AUDIO-02 | offline handset checks

Implementation 2e80b14908ea90d97d3dbe77223bd7bd6fc6672a, main 0.6.0-dev (10) arm64 APK 5c9e47f2db740dcb5eeca8c39a2caaa8c7fcb2fa3d1b0ea706085985b32587b7.
Synthetic audit profile only. Status and navigation cropped. Videos are silent screen captures. No microphone or playback capture. Separate main install checked by APK digest, Demo media status and Android speech track.

- beforeReopen and beforeFinish show the previous build. The silent restart was established from player events, not from the screenshots.
- batch images are real rating screens. recallFlow shows a missed response, deliberate reveal and a correct response. The visual recording alone cannot establish the speech timing.
- coverage.csv maps each role to its verified private MP3 digest and byte count. Mode columns repeat the sense-level sequence for comparison. Empty means not in that batch. Extra includes the four prerequisite words then four extra words. Recognition includes historical replay. Contrast has no authorized spoken roles.
- Mode TSVs are elapsed milliseconds, fixture sense, ordered roles and assertion outcome. timing files record Android accepted starts and successful completions in elapsed milliseconds. The rating run preceded writing the dedicated timing file. Its external sample starts partway into item one. All 108 expected rating role starts and completions were checked in-process.
- Debug rating build b0682f364473bca5cb604b6289236efa70dd64399c1463d4b2a758180f1d462c. Remaining matrix debug build 13f0d81f221fb4f3d0f551ba8874a75516e2fedb3a4b18d770889b1351f0125c includes the final readiness and reimport checks. Release-equivalent audit 7053890ac4cc0b7aa71638c2cffd01626bd0297e1f0469264eb3a0a6aa92344b.

- The full matrix and motion samples precede the indicator-only change from ae970ccac06b45022c1c3ad34d8fbfa1f221f879 to the final revision. Final debug d4ef5248999a972c8421598ac8e150382492192ae5b9b5bcea40afc8a2c48108 repeated checkpoint starts at 145123459 and 145125714 ms, completions at 145124878 and 145127186. Final release-equivalent audit ca5946c37b68feb23c257c27ebd497dc29c3e1c42b7d803a1ef8d930f7c7174f.
- The short named traces use monotonic log seconds, independent of the elapsed-time TSV clock. mascot.txt covers early advance and stop. skip shows stopping required listening and later manual replay. ratingStop shows early grading. See coordination/AUDIO-02.md on middle-man for benchmark details.
