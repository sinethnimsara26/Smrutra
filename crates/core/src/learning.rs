use std::collections::HashSet;

use serde::{Deserialize, Serialize};
use unicode_normalization::UnicodeNormalization;

use crate::content::{check_text, valid_id};

#[derive(Debug, Clone, PartialEq, Eq, Deserialize, Serialize)]
#[serde(tag = "type", rename_all = "snake_case", deny_unknown_fields)]
pub enum Exercise {
    Cloze {
        id: String,
        before: String,
        after: String,
        answers: Vec<String>,
        explanation: String,
    },
    Contrast {
        id: String,
        prompt: String,
        choices: Vec<Choice>,
        correct: usize,
        explanation: String,
    },
}

#[derive(Debug, Clone, PartialEq, Eq, Deserialize, Serialize)]
#[serde(deny_unknown_fields)]
pub struct Choice {
    pub text: String,
    pub explanation: String,
}

#[derive(Debug, Clone, PartialEq, Eq, Deserialize, Serialize)]
#[serde(deny_unknown_fields)]
pub struct Scene {
    pub id: String,
    pub item_id: String,
    pub turns: Vec<Turn>,
    pub explanation: String,
}

#[derive(Debug, Clone, PartialEq, Eq, Deserialize, Serialize)]
#[serde(deny_unknown_fields)]
pub struct Turn {
    pub character_id: String,
    pub expression: String,
    pub text: String,
}

pub(crate) fn normalize(text: &str, language: &str) -> String {
    let text = text.trim();
    if language
        .split('-')
        .next()
        .is_some_and(|lang| lang.eq_ignore_ascii_case("en"))
    {
        text.to_lowercase().nfc().collect()
    } else {
        text.nfc().collect()
    }
}

fn contains_answer(text: &str, answer: &str, language: &str) -> bool {
    let text = normalize(text, language);
    let answer = normalize(answer, language);
    !answer.is_empty()
        && text.match_indices(&answer).any(|(start, value)| {
            let end = start + value.len();
            let is_word = |ch: char| {
                ch.is_alphanumeric() || unicode_normalization::char::is_combining_mark(ch)
            };
            !text[..start].chars().next_back().is_some_and(is_word)
                && !text[end..].chars().next().is_some_and(is_word)
        })
}

impl Exercise {
    pub fn id(&self) -> &str {
        match self {
            Self::Cloze { id, .. } | Self::Contrast { id, .. } => id,
        }
    }

    pub fn accepts(&self, answer: &str, language: &str) -> bool {
        let answer = normalize(answer, language);
        match self {
            Self::Cloze { answers, .. } => answers
                .iter()
                .any(|form| normalize(form, language) == answer),
            Self::Contrast {
                choices, correct, ..
            } => choices
                .get(*correct)
                .is_some_and(|choice| normalize(&choice.text, language) == answer),
        }
    }

    pub(crate) fn validate(&self, language: &str, targets: &[&str]) -> Result<(), String> {
        let id = self.id();
        if !valid_id(id) {
            return Err(format!("invalid exercise ID {id:?}"));
        }
        let (forms, prompt, explanation) = match self {
            Self::Cloze {
                before,
                after,
                answers,
                explanation,
                ..
            } => {
                if before.trim().is_empty() && after.trim().is_empty() {
                    return Err(format!("{id}: cloze must have context"));
                }
                for segment in [before, after] {
                    if !segment.is_empty() {
                        bounded_text(segment, "cloze segment", id)?;
                    }
                }
                if !(1..=8).contains(&answers.len()) {
                    return Err(format!("{id}: cloze requires 1–8 answers"));
                }
                let forms: Vec<_> = answers.iter().map(String::as_str).collect();
                if targets.iter().chain(&forms).any(|target| {
                    contains_answer(before, target, language)
                        || contains_answer(after, target, language)
                }) {
                    return Err(format!("{id}: cloze prompt reveals its answer"));
                }
                (forms, None, explanation)
            }
            Self::Contrast {
                prompt,
                choices,
                correct,
                explanation,
                ..
            } => {
                if !(2..=4).contains(&choices.len()) || *correct >= choices.len() {
                    return Err(format!(
                        "{id}: contrast requires 2–4 choices and a valid correct index"
                    ));
                }
                if !targets.iter().any(|target| {
                    normalize(target, language) == normalize(&choices[*correct].text, language)
                }) {
                    return Err(format!(
                        "{id}: correct contrast choice must match its sense"
                    ));
                }
                if choices.iter().enumerate().any(|(index, choice)| {
                    index != *correct
                        && targets.iter().any(|target| {
                            normalize(target, language) == normalize(&choice.text, language)
                        })
                }) {
                    return Err(format!("{id}: more than one choice matches the sense"));
                }
                if targets
                    .iter()
                    .any(|target| contains_answer(prompt, target, language))
                {
                    return Err(format!("{id}: contrast prompt reveals its answer"));
                }
                for choice in choices {
                    bounded_text(&choice.explanation, "choice explanation", id)?;
                }
                (
                    choices.iter().map(|choice| choice.text.as_str()).collect(),
                    Some(prompt),
                    explanation,
                )
            }
        };
        let mut seen = HashSet::new();
        for form in forms {
            bounded_text(form, "answer", id)?;
            if !seen.insert(normalize(form, language)) {
                return Err(format!("{id}: duplicate answer"));
            }
        }
        if let Some(prompt) = prompt {
            bounded_text(prompt, "contrast prompt", id)?;
        }
        bounded_text(explanation, "exercise explanation", id)
    }
}

impl Scene {
    pub(crate) fn validate(
        &self,
        item: &str,
        language: &str,
        targets: &[&str],
    ) -> Result<(), String> {
        let id = &self.id;
        if !valid_id(id) || self.item_id != item || !(2..=5).contains(&self.turns.len()) {
            return Err(format!(
                "{id}: scene requires its own item ID and 2–5 turns"
            ));
        }
        for turn in &self.turns {
            if !matches!(turn.character_id.as_str(), "lead_male" | "lead_female") {
                return Err(format!(
                    "{id}: unknown speaker {}; use lead_male or lead_female",
                    turn.character_id
                ));
            }
            if turn.expression.split('.').count() > 2 || !turn.expression.split('.').all(valid_id) {
                return Err(format!("{id}: invalid expression ID"));
            }
            bounded_text(&turn.text, "turn", id)?;
            if targets
                .iter()
                .any(|target| contains_answer(&turn.text, target, language))
            {
                return Err(format!("{id}: scene reveals its answer"));
            }
        }
        bounded_text(&self.explanation, "scene explanation", id)
    }
}

pub(crate) fn bounded_text(text: &str, field: &str, id: &str) -> Result<(), String> {
    if text.len() > 2048 {
        return Err(format!("{id}: {field} exceeds 2048 UTF-8 bytes"));
    }
    check_text(text, field, id)
}
