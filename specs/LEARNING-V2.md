# Learning content v2

Use the existing package manifest and logical backup format. Content carries schema_version 1 or 2. Legacy v1 JSON and SMR1 tokens are accepted as before. Version 2 adds optional learning metadata on a sense. The app keeps the entry, sense and item IDs, revision rules and original scheduled item. Mixed catalogs use the higher content schema version. An older app rejects v2 content instead of silently dropping its metadata.

## Authoring instructions

Give your assistant content-v2.schema.json, a small set of examples, and the selected entries from author-context. Ask it to return exactly one SMR2 token followed by UTF-8 JSON, with no fences or commentary. Keep the original stable IDs and raise the revision for an enrichment. Give new entries opaque unique IDs. Use a fresh entry/sense/item ID when meaning changes materially. Keep each definition to one sense. Include explicit acceptable forms only. Related words and synonym contrasts are explanations, not spellings that automatically pass recall.

A learning object may include usage, contrasts, exercises and scene. Use original everyday language. Cloze supplies explicit before and after strings, accepted inflections and explanation. Contrast supplies two to four choices, an explanation for each choice, one correct zero-based index and a shared explanation. Do not include the target or accepted answer in pre-answer clues, prompt or dialogue. Scenes contain two to five turns. Link the scene to its sense's item ID. Use lead_male for Jake and lead_female for Rachel. Use known expression IDs from author-context. Unknown well-formed expression IDs fall back to neutral. No media paths, HTML rendering or executable content.

The synthetic learning-demo-v2.json fixture includes examples of every exercise type. Here is the Windows workflow.

```powershell
.\smrutra.exe author .\lesson.smr2 --preview
.\smrutra.exe author .\lesson.smr2 .\lesson.smrpack
.\smrutra.exe catalog-extract .\phone.smrbackup .\catalog.json
.\smrutra.exe author-context .\catalog.json learning-item-0
.\smrutra.exe author .\lesson.smr2 .\lesson.smrpack --catalog .\catalog.json --save-catalog-to .\catalog-next.json
```

Select existing IDs from your own catalog instead of the example ID. Review events are excluded from catalog-extract. The catalog is a local snapshot and the phone must still import the pack. Use a new output path for the pack and the next snapshot. The author command publishes each new output atomically on a local volume that supports hard links, for example NTFS. Copy the resulting pack to the phone only after it is complete. Existing pack, unpack, validate and backup-inspect remain available. Use a single hyphen as the input filename to read a token from standard input.

Auxiliary cloze and contrast feedback is session-local. Rust grades explicit options and accepted forms using the same locale-sensitive normalization as primary recall. These attempts do not write events, advance due scheduling, or award XP.
The author preview includes duplicate_lemma_candidates as pairs of different entry IDs with the same language and normalized form. Review these pairs before importing. They may represent intentional separate entries. Only stable IDs and revisions control updates.
Author preview reports the comparison catalog path and last modified time when available. It lists unknown expression IDs that will use neutral poses. Author-context includes a synthetic example even when no existing item is selected.
When an SMR1 pack updates a sense that already has v2 lessons, the merge preserves its lesson metadata and validates the result. Use SMR2 to edit or remove lesson metadata.
