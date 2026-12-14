# Author a Smrutra pack

Ask the authoring model to return a line containing `SMR1` followed by a single UTF-8 JSON object. Use [content v1](content-v1.schema.json) and provide the existing IDs and revisions when requesting edits. Save the output as text and run:

```sh
smrutra pack my-content.txt my-content.smrpack
smrutra validate my-content.smrpack
smrutra unpack my-content.smrpack
```

Prompt template:

> Produce synthetic Smrutra v1 vocabulary content for [language and subject]. Use NFC text and BCP 47 language tags. For each entry use a stable opaque ID, a form, and one or more separate senses. Give each sense an ID, positive revision, meaning-first prompt and one item with its own stable ID and skill `meaning_to_form`. Include short original examples and optional accepted variants, part of speech, tags or a character ID where useful. Distinguish separate meanings of the same word and include phrases as entries. Avoid answers or examples that reveal the answer in the meaning prompt. Reuse supplied IDs for edits, increment the revision, and assign new IDs for a materially different sense. Include no personal data, markdown fences, binary encoding, hashes or outside assets. Output `SMR1` on its own line followed by the JSON object.

See [the synthetic demo](fixtures/demo-v1.json) for a worked example. The Rust CLI generates the archive manifest, UUID and SHA-256 checksums.
For optional v2 usage notes, cloze, contrast, original two-speaker scenes and the Windows authoring workflow, see [Learning content v2](LEARNING-V2.md).
