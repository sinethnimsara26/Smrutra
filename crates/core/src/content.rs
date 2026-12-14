use std::collections::HashSet;

use language_tags::LanguageTag;
use serde::{Deserialize, Serialize};
use unicode_normalization::{UnicodeNormalization, is_nfc};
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
    item: Item,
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

    pub fn validate(&self) -> Result<(), String> {
        if self.schema_version != 1 {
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
                for variant in &sense.variants {
                    check_text(variant, "variant", &sense.id)?;
                }
            }
        }
        Ok(())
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
            for sense in entry.senses {
                let Some(old) = current.senses.iter_mut().find(|old| old.id == sense.id) else {
                    counts.added += 1;
                    current.senses.push(sense);
                    continue;
                };
                if sense.item != old.item {
                    return Err(format!("sense {} changes its learning item", sense.id));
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
        let normalize = |text: &str| -> String {
            let text = text.trim();
            if self
                .language
                .split('-')
                .next()
                .unwrap_or("")
                .eq_ignore_ascii_case("en")
            {
                return text.to_lowercase().nfc().collect();
            }
            text.nfc().collect()
        };
        let answer = normalize(answer);
        std::iter::once(self.form)
            .chain(self.variants.iter().map(String::as_str))
            .any(|form| answer == normalize(form))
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

fn check_text(text: &str, field: &str, id: &str) -> Result<(), String> {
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
