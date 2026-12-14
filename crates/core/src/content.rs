use std::collections::HashSet;

use crate::learning::{Exercise, Scene, bounded_text, normalize};
use language_tags::LanguageTag;
use serde::{Deserialize, Serialize};
use unicode_normalization::is_nfc;
use unicode_segmentation::UnicodeSegmentation;

#[derive(Debug, Clone, PartialEq, Eq, Deserialize, Serialize)]
#[serde(deny_unknown_fields)]
pub struct Content {
    schema_version: u32,
    entries: Vec<Entry>,
}

#[derive(Debug, Clone, PartialEq, Eq, Deserialize, Serialize)]
#[serde(deny_unknown_fields)]
struct Entry {
    id: String,
    language: String,
    form: String,
    senses: Vec<Sense>,
}

#[derive(Debug, Clone, PartialEq, Eq, Deserialize, Serialize)]
#[serde(deny_unknown_fields)]
struct Sense {
    id: String,
    revision: u32,
    meaning: String,
    #[serde(default)]
    variants: Vec<String>,
    #[serde(default, skip_serializing_if = "Vec::is_empty")]
    examples: Vec<String>,
    #[serde(default, skip_serializing_if = "Vec::is_empty")]
    tags: Vec<String>,
    #[serde(default, skip_serializing_if = "Option::is_none")]
    part_of_speech: Option<String>,
    #[serde(default, skip_serializing_if = "Option::is_none")]
    character_id: Option<String>,
    #[serde(
        default,
        deserialize_with = "read_learning",
        skip_serializing_if = "Option::is_none"
    )]
    learning: Option<Learning>,
    item: Item,
}

fn read_learning<'de, D: serde::Deserializer<'de>>(
    deserializer: D,
) -> Result<Option<Learning>, D::Error> {
    Learning::deserialize(deserializer).map(Some)
}

#[derive(Debug, Clone, PartialEq, Eq, Deserialize, Serialize)]
#[serde(deny_unknown_fields)]
pub struct Learning {
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub usage: Option<String>,
    #[serde(default, skip_serializing_if = "Vec::is_empty")]
    pub contrasts: Vec<String>,
    #[serde(default, skip_serializing_if = "Vec::is_empty")]
    pub exercises: Vec<Exercise>,
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub scene: Option<Scene>,
}

#[derive(Debug, Clone, PartialEq, Eq, Deserialize, Serialize)]
#[serde(deny_unknown_fields)]
pub struct Item {
    pub id: String,
    pub skill: Skill,
}

#[derive(Debug, Clone, Copy, PartialEq, Eq, Deserialize, Serialize)]
#[serde(rename_all = "snake_case")]
pub enum Skill {
    MeaningToForm,
}

#[derive(Debug, Serialize)]
pub struct Question<'a> {
    pub item_id: &'a str,
    pub sense_id: &'a str,
    pub revision: u32,
    pub skill: Skill,
    pub language: &'a str,
    pub meaning: &'a str,
    pub hint: Option<String>,
    #[serde(skip)]
    pub examples: &'a [String],
    #[serde(skip)]
    pub learning: Option<&'a Learning>,
    #[serde(skip)]
    form: &'a str,
    #[serde(skip)]
    variants: &'a [String],
}

impl Content {
    pub fn from_json(json: &str) -> Result<Self, String> {
        let content: Self = serde_json::from_str(json).map_err(|error| error.to_string())?;
        content.validate()?;
        Ok(content)
    }

    pub fn version(&self) -> u32 {
        self.schema_version
    }

    pub fn validate(&self) -> Result<(), String> {
        if !matches!(self.schema_version, 1 | 2) {
            return Err(format!(
                "unsupported schema_version {}",
                self.schema_version
            ));
        }
        if self.entries.is_empty() {
            return Err("entries must contain at least one entry".into());
        }
        let mut ids = HashSet::new();
        for entry in &self.entries {
            check_id(&entry.id, &mut ids)?;
            entry
                .language
                .parse::<LanguageTag>()
                .map_err(|error| format!("entry {}: invalid language tag: {error}", entry.id))?;
            check_text(&entry.form, "form", &entry.id)?;
            if entry.senses.is_empty() {
                return Err(format!("entry {} has no senses", entry.id));
            }
            for sense in &entry.senses {
                check_id(&sense.id, &mut ids)?;
                check_id(&sense.item.id, &mut ids)?;
                if sense.revision == 0 {
                    return Err(format!("sense {}: revision must be positive", sense.id));
                }
                check_text(&sense.meaning, "meaning", &sense.id)?;
                for text in sense
                    .variants
                    .iter()
                    .chain(&sense.examples)
                    .chain(&sense.tags)
                    .chain(sense.part_of_speech.iter())
                {
                    check_text(text, "sense metadata", &sense.id)?;
                }
                if sense
                    .character_id
                    .as_deref()
                    .is_some_and(|id| !valid_id(id))
                {
                    return Err(format!("{}: invalid character ID", sense.id));
                }
                if let Some(learning) = &sense.learning {
                    if self.schema_version != 2 {
                        return Err(format!(
                            "sense {}: learning metadata requires schema_version 2",
                            sense.id
                        ));
                    }
                    if let Some(usage) = &learning.usage {
                        bounded_text(usage, "usage", &sense.id)?;
                    }
                    if learning.exercises.len() > 8 || learning.contrasts.len() > 12 {
                        return Err(format!(
                            "sense {}: too many exercises or contrasts",
                            sense.id
                        ));
                    }
                    for contrast in &learning.contrasts {
                        bounded_text(contrast, "contrast", &sense.id)?;
                    }
                    let targets = std::iter::once(entry.form.as_str())
                        .chain(sense.variants.iter().map(String::as_str))
                        .collect::<Vec<_>>();
                    let mut scoped = HashSet::new();
                    for exercise in &learning.exercises {
                        check_id(exercise.id(), &mut scoped)?;
                        exercise.validate(&entry.language, &targets)?;
                    }
                    if let Some(scene) = &learning.scene {
                        check_id(&scene.id, &mut scoped)?;
                        let scene_targets: Vec<_> = targets
                            .iter()
                            .copied()
                            .chain(
                                learning
                                    .exercises
                                    .iter()
                                    .filter_map(|exercise| match exercise {
                                        Exercise::Cloze { answers, .. } => Some(answers),
                                        Exercise::Contrast { .. } => None,
                                    })
                                    .flatten()
                                    .map(String::as_str),
                            )
                            .collect();
                        scene.validate(&sense.item.id, &entry.language, &scene_targets)?;
                    }
                }
            }
        }
        Ok(())
    }

    /// Same-language, same-form entries with distinct stable IDs are review candidates.
    pub fn duplicate_lemmas(&self, baseline: Option<&Self>) -> Vec<(String, String)> {
        let mut index = std::collections::HashMap::<_, std::collections::BTreeSet<&str>>::new();
        for entry in self
            .entries
            .iter()
            .chain(baseline.into_iter().flat_map(|c| &c.entries))
        {
            let key = (
                entry.language.to_ascii_lowercase(),
                normalize(&entry.form, &entry.language),
            );
            index.entry(key).or_default().insert(&entry.id);
        }
        let mut matches = std::collections::BTreeSet::new();
        for entry in &self.entries {
            let key = (
                entry.language.to_ascii_lowercase(),
                normalize(&entry.form, &entry.language),
            );
            for &other in &index[&key] {
                if other != entry.id {
                    let mut pair = [entry.id.as_str(), other];
                    pair.sort_unstable();
                    matches.insert((pair[0].to_owned(), pair[1].to_owned()));
                }
            }
        }
        matches.into_iter().collect()
    }

    pub fn author_entries(&self, item_ids: &[String]) -> Result<serde_json::Value, String> {
        if item_ids.len() > 24 {
            return Err("select at most 24 items".into());
        }
        let mut found = HashSet::new();
        let entries: Vec<_> = self
            .entries
            .iter()
            .filter_map(|entry| {
                let mut selected = entry.clone();
                selected.senses.retain(|sense| {
                    if item_ids.contains(&sense.item.id) {
                        found.insert(sense.item.id.clone());
                        true
                    } else {
                        false
                    }
                });
                (!selected.senses.is_empty()).then_some(selected)
            })
            .collect();
        for id in item_ids {
            if !found.contains(id) {
                return Err(format!("unknown authoring item {id}"));
            }
        }
        serde_json::to_value(entries).map_err(|e| e.to_string())
    }

    pub fn questions(&self, with_hint: bool) -> impl Iterator<Item = Question<'_>> {
        self.entries.iter().flat_map(move |entry| {
            entry.senses.iter().map(move |sense| Question {
                item_id: &sense.item.id,
                sense_id: &sense.id,
                revision: sense.revision,
                skill: sense.item.skill,
                language: &entry.language,
                meaning: &sense.meaning,
                hint: with_hint.then(|| hint(&entry.form)),
                examples: &sense.examples,
                learning: sense.learning.as_ref(),
                form: &entry.form,
                variants: &sense.variants,
            })
        })
    }
}

#[derive(Debug, Default, Serialize)]
pub struct ImportCounts {
    pub added: usize,
    pub updated: usize,
    pub unchanged: usize,
}

impl Content {
    /// Preview additive changes against the current catalog. The caller owns
    /// the transaction and must merge against fresh state before applying.
    pub fn merge(mut self, incoming: Content) -> Result<(Self, ImportCounts), String> {
        self.validate()?;
        incoming.validate()?;
        let legacy = incoming.schema_version == 1;
        self.schema_version = self.schema_version.max(incoming.schema_version);
        let mut counts = ImportCounts::default();
        for entry in incoming.entries {
            let Some(current) = self.entries.iter_mut().find(|old| old.id == entry.id) else {
                counts.added += entry.senses.len();
                self.entries.push(entry);
                continue;
            };
            if entry.form != current.form || !entry.language.eq_ignore_ascii_case(&current.language)
            {
                return Err(format!(
                    "entry {} changes its form or language; use new IDs",
                    entry.id
                ));
            }
            for mut sense in entry.senses {
                let Some(old) = current.senses.iter_mut().find(|old| old.id == sense.id) else {
                    counts.added += 1;
                    current.senses.push(sense);
                    continue;
                };
                if sense.item != old.item {
                    return Err(format!("sense {} changes its learning item", sense.id));
                }
                // A v1 producer has no way to express an edit to v2 lesson metadata.
                if legacy {
                    sense.learning.clone_from(&old.learning);
                }
                match sense.revision.cmp(&old.revision) {
                    std::cmp::Ordering::Greater => {
                        *old = sense;
                        counts.updated += 1;
                    }
                    std::cmp::Ordering::Less => counts.unchanged += 1,
                    std::cmp::Ordering::Equal if sense == *old => counts.unchanged += 1,
                    std::cmp::Ordering::Equal => {
                        return Err(format!("conflicting revision for sense {}", sense.id));
                    }
                }
            }
        }
        self.validate()?;
        if serde_json::to_vec(&self)
            .map_err(|error| error.to_string())?
            .len()
            > crate::portable::MAX_CONTENT
        {
            return Err("merged catalog exceeds content limit".into());
        }
        Ok((self, counts))
    }
}

impl Question<'_> {
    pub fn letter_clues(&self) -> Option<(String, Option<String>)> {
        if !self.form.bytes().all(|byte| matches!(byte, b' '..=b'~')) {
            return None;
        }
        let mut slots: Vec<char> = hint(self.form)
            .chars()
            .zip(self.form.chars())
            .map(|(clue, actual)| {
                if matches!(actual, ' ' | '-' | '\'') {
                    actual
                } else {
                    clue
                }
            })
            .collect();
        let first_blank = slots.iter().position(|slot| *slot == '＿')?;
        let initial = slots.iter().collect();
        let extended = (slots.iter().filter(|slot| **slot == '＿').count() > 1).then(|| {
            slots[first_blank] = self.form.as_bytes()[first_blank].into();
            slots.into_iter().collect()
        });
        Some((initial, extended))
    }

    pub fn length_hint(&self) -> String {
        self.form
            .graphemes(true)
            .map(|cluster| if cluster == " " { " " } else { "＿" })
            .collect()
    }

    pub fn answer(&self) -> &str {
        self.form
    }
    pub fn accepts(&self, answer: &str) -> bool {
        let answer = normalize(answer, self.language);
        std::iter::once(self.form)
            .chain(self.variants.iter().map(String::as_str))
            .any(|form| answer == normalize(form, self.language))
    }
}

pub(crate) fn valid_id(id: &str) -> bool {
    !id.is_empty()
        && id.len() <= 64
        && id
            .bytes()
            .all(|byte| byte.is_ascii_alphanumeric() || b"_-".contains(&byte))
}

fn check_id<'a>(id: &'a str, ids: &mut HashSet<&'a str>) -> Result<(), String> {
    if !valid_id(id) {
        return Err(format!("invalid ID {id:?}"));
    }
    if !ids.insert(id) {
        return Err(format!("duplicate ID {id:?}"));
    }
    Ok(())
}

pub(crate) fn check_text(text: &str, field: &str, id: &str) -> Result<(), String> {
    if text.trim().is_empty() || !is_nfc(text) || text.chars().any(char::is_control) {
        return Err(format!(
            "{id}: {field} must be nonblank NFC text without control characters"
        ));
    }
    Ok(())
}

fn hint(form: &str) -> String {
    let graphemes: Vec<_> = form.graphemes(true).collect();
    graphemes
        .split_inclusive(|cluster| *cluster == " ")
        .map(|part| {
            let (word, separator) = part
                .strip_suffix(&[" "])
                .map_or((part, ""), |word| (word, " "));
            let len = word.len();
            let mut mask = String::new();
            for (index, grapheme) in word.iter().enumerate() {
                let reveal = len > 1
                    && (index == 0
                        || (len > 3 && index == len - 1)
                        || (len >= 8 && index == len / 2));
                mask.push_str(if reveal { grapheme } else { "＿" });
            }
            mask.push_str(separator);
            mask
        })
        .collect()
}
