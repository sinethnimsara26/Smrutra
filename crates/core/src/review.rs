use fsrs::{DEFAULT_PARAMETERS, FSRS, MemoryState};
use serde::Serialize;

use crate::content::{Question, Skill, valid_id};

const RETENTION: f32 = 0.90;
const SECONDS_PER_DAY: i64 = 86_400;

#[derive(Debug, Clone, Copy, PartialEq, Eq, Serialize)]
#[serde(rename_all = "snake_case")]
pub enum Rating {
    Again,
    Hard,
    Good,
    Easy,
}

#[derive(Debug, Clone, Copy, Serialize)]
#[serde(rename_all = "snake_case")]
pub enum Practice {
    Recall,
    Recognition,
}

#[derive(Debug)]
pub struct Attempt<'a> {
    pub event_id: &'a str,
    pub utc_seconds: i64,
    pub practice: Practice,
    pub first_answer: &'a str,
    pub hint_used: bool,
    pub revealed_before_answer: bool,
    pub retries: u32,
    pub duration_ms: Option<u64>,
    pub requested_rating: Rating,
}

#[derive(Debug, Serialize)]
pub struct ReviewEvent<'a> {
    pub event_id: &'a str,
    pub item_id: &'a str,
    pub sense_id: &'a str,
    pub revision: u32,
    pub skill: Skill,
    pub utc_seconds: i64,
    pub practice: Practice,
    pub first_answer_correct: bool,
    pub hint_used: bool,
    pub revealed_before_answer: bool,
    pub retries: u32,
    pub duration_ms: Option<u64>,
    pub rating: Option<Rating>,
    pub schedule: Option<Schedule>,
}

#[derive(Debug, Serialize)]
pub struct Schedule {
    item_id: String,
    reviewed_utc_seconds: i64,
    model: &'static str,
    crate_version: &'static str,
    parameters: &'static [f32],
    retention: f32,
    interval_days: f32,
    due_utc_day: i64,
    stability: f32,
    stability_fast: f32,
    difficulty: f32,
}

pub fn review<'a>(
    question: &Question<'a>,
    attempt: Attempt<'a>,
    previous: Option<&Schedule>,
) -> Result<ReviewEvent<'a>, String> {
    if !valid_id(attempt.event_id) {
        return Err("invalid review event ID".into());
    }
    if let Some(previous) = previous {
        if previous.item_id != question.item_id {
            return Err("previous state belongs to a different item".into());
        }
        if attempt.utc_seconds < previous.reviewed_utc_seconds {
            return Err("review precedes the previous state".into());
        }
    }
    let correct = question.accepts(attempt.first_answer);
    let rating = match attempt.practice {
        Practice::Recognition => None,
        Practice::Recall if !correct || attempt.revealed_before_answer => Some(Rating::Again),
        Practice::Recall if attempt.hint_used => None,
        Practice::Recall => Some(attempt.requested_rating),
    };
    let schedule = rating
        .map(|rating| schedule(question.item_id, attempt.utc_seconds, previous, rating))
        .transpose()?;
    Ok(ReviewEvent {
        event_id: attempt.event_id,
        item_id: question.item_id,
        sense_id: question.sense_id,
        revision: question.revision,
        skill: question.skill,
        utc_seconds: attempt.utc_seconds,
        practice: attempt.practice,
        first_answer_correct: correct,
        hint_used: attempt.hint_used,
        revealed_before_answer: attempt.revealed_before_answer,
        retries: attempt.retries,
        duration_ms: attempt.duration_ms,
        rating,
        schedule,
    })
}

fn schedule(
    item_id: &str,
    utc_seconds: i64,
    previous: Option<&Schedule>,
    rating: Rating,
) -> Result<Schedule, String> {
    let today = utc_seconds.div_euclid(SECONDS_PER_DAY);
    let elapsed_days = previous.map_or(0, |state| {
        today - state.reviewed_utc_seconds.div_euclid(SECONDS_PER_DAY)
    });
    let elapsed_days = u32::try_from(elapsed_days).map_err(|_| "elapsed days out of range")?;
    let memory = previous.map(|state| MemoryState {
        stability: state.stability,
        stability_fast: state.stability_fast,
        difficulty: state.difficulty,
    });

    // Adapted from fsrs 7.0.0 inference.rs FSRS::next_states example.
    let model = FSRS::new(&DEFAULT_PARAMETERS).map_err(|error| error.to_string())?;
    let states = model
        .next_states(memory, RETENTION, elapsed_days)
        .map_err(|error| error.to_string())?;
    let state = match rating {
        Rating::Again => states.again,
        Rating::Hard => states.hard,
        Rating::Good => states.good,
        Rating::Easy => states.easy,
    };
    Ok(Schedule {
        item_id: item_id.into(),
        reviewed_utc_seconds: utc_seconds,
        model: "FSRS-7",
        crate_version: "7.0.0",
        parameters: &DEFAULT_PARAMETERS,
        retention: RETENTION,
        interval_days: state.interval,
        due_utc_day: today + state.interval.ceil() as i64,
        stability: state.memory.stability,
        stability_fast: state.memory.stability_fast,
        difficulty: state.memory.difficulty,
    })
}
