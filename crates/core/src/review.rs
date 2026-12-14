use fsrs::{DEFAULT_PARAMETERS, FSRS, MemoryState};
use serde::{Deserialize, Serialize};

use crate::content::{Question, Skill, valid_id};

const RETENTION: f32 = 0.90;
const SECONDS_PER_DAY: i64 = 86_400;

#[derive(Debug, Clone, Copy, PartialEq, Eq, Serialize, Deserialize)]
#[serde(rename_all = "snake_case")]
pub enum Rating {
    Again,
    Hard,
    Good,
    Easy,
}

#[derive(Debug, Clone, Copy, PartialEq, Eq, Serialize, Deserialize)]
#[serde(rename_all = "snake_case")]
pub enum Practice {
    Recall,
    Recognition,
    Rehearsal,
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
    pub study_day: i64,
    pub first_answer_correct: bool,
    pub hint_used: bool,
    pub revealed_before_answer: bool,
    pub retries: u32,
    pub duration_ms: Option<u64>,
    pub rating: Option<Rating>,
    pub schedule: Option<Schedule>,
}

#[derive(Debug, PartialEq, Serialize, Deserialize)]
#[serde(deny_unknown_fields)]
pub struct Schedule {
    item_id: String,
    reviewed_utc_seconds: i64,
    model: String,
    crate_version: String,
    parameters: Vec<f32>,
    retention: f32,
    interval_days: f32,
    due_utc_day: i64,
    study_day: i64,
    due_utc_seconds: i64,
    stability: f32,
    stability_fast: f32,
    difficulty: f32,
}

pub fn review<'a>(
    question: &Question<'a>,
    attempt: Attempt<'a>,
    previous: Option<&Schedule>,
) -> Result<ReviewEvent<'a>, String> {
    let study_day = attempt.utc_seconds.div_euclid(SECONDS_PER_DAY);
    study_review(question, attempt, previous, study_day)
}

impl Schedule {
    pub fn validate(&self, item_id: &str) -> Result<(), String> {
        check_study_day(self.reviewed_utc_seconds, self.study_day)?;
        if self.item_id != item_id
            || self.model != "FSRS-7"
            || self.crate_version != "7.0.0"
            || self.parameters != DEFAULT_PARAMETERS
            || self.retention != RETENTION
            || !(0.0..=1_000_000.0).contains(&self.interval_days)
            || !(0.0..=1_000_000.0).contains(&self.stability)
            || self.stability == 0.0
            || !(0.0..=1_000_000.0).contains(&self.stability_fast)
            || self.stability_fast == 0.0
            || !(1.0..=10.0).contains(&self.difficulty)
            || self.due_utc_seconds < self.reviewed_utc_seconds
            || self.due_utc_seconds > self.reviewed_utc_seconds + 1_000_000 * SECONDS_PER_DAY
            || self.due_utc_day
                != self.reviewed_utc_seconds.div_euclid(SECONDS_PER_DAY)
                    + self.interval_days.ceil() as i64
        {
            return Err("invalid persisted FSRS-7 state or item mismatch".into());
        }
        Ok(())
    }
}

fn check_study_day(utc_seconds: i64, study_day: i64) -> Result<(), String> {
    if !(-62_135_596_800..=253_402_300_799).contains(&utc_seconds)
        || study_day.abs_diff(utc_seconds.div_euclid(SECONDS_PER_DAY)) > 1
    {
        return Err("invalid review timestamp or local study day".into());
    }
    Ok(())
}

pub fn study_review<'a>(
    question: &Question<'a>,
    attempt: Attempt<'a>,
    previous: Option<&Schedule>,
    study_day: i64,
) -> Result<ReviewEvent<'a>, String> {
    check_study_day(attempt.utc_seconds, study_day)?;
    if !valid_id(attempt.event_id) {
        return Err("invalid review event ID".into());
    }
    if let Some(previous) = previous {
        previous.validate(question.item_id)?;
        if attempt.utc_seconds < previous.reviewed_utc_seconds {
            return Err("review precedes the previous state".into());
        }
    }
    let correct = question.accepts(attempt.first_answer);
    let rating = effective_rating(
        attempt.practice,
        correct,
        attempt.hint_used,
        attempt.revealed_before_answer,
        attempt.requested_rating,
    );
    let schedule = rating
        .map(|rating| {
            schedule(
                question.item_id,
                attempt.utc_seconds,
                study_day,
                previous,
                rating,
            )
        })
        .transpose()?;
    Ok(ReviewEvent {
        event_id: attempt.event_id,
        item_id: question.item_id,
        sense_id: question.sense_id,
        revision: question.revision,
        skill: question.skill,
        utc_seconds: attempt.utc_seconds,
        practice: attempt.practice,
        study_day,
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
    study_day: i64,
    previous: Option<&Schedule>,
    rating: Rating,
) -> Result<Schedule, String> {
    let today = utc_seconds.div_euclid(SECONDS_PER_DAY);
    let elapsed_days = previous.map_or(0, |state| (study_day - state.study_day).max(0));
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
    let interval_seconds = interval_seconds(rating, previous.is_some(), state.interval);
    let schedule = Schedule {
        item_id: item_id.into(),
        reviewed_utc_seconds: utc_seconds,
        model: "FSRS-7".into(),
        crate_version: "7.0.0".into(),
        parameters: DEFAULT_PARAMETERS.to_vec(),
        retention: RETENTION,
        interval_days: state.interval,
        due_utc_day: today + state.interval.ceil() as i64,
        study_day,
        due_utc_seconds: utc_seconds + interval_seconds,
        stability: state.memory.stability,
        stability_fast: state.memory.stability_fast,
        difficulty: state.memory.difficulty,
    };
    schedule.validate(item_id)?;
    Ok(schedule)
}

fn interval_seconds(rating: Rating, previously_seen: bool, interval: f32) -> i64 {
    match (rating, previously_seen) {
        (Rating::Again, false) => 300,
        (Rating::Again, true) => 600,
        (Rating::Hard, false) => 900,
        _ => (f64::from(interval) * SECONDS_PER_DAY as f64)
            .ceil()
            .max(60.0) as i64,
    }
}

fn effective_rating(
    practice: Practice,
    correct: bool,
    hint: bool,
    revealed: bool,
    requested: Rating,
) -> Option<Rating> {
    match practice {
        Practice::Recognition | Practice::Rehearsal => None,
        Practice::Recall if !correct || revealed => Some(Rating::Again),
        Practice::Recall if hint => None,
        Practice::Recall => Some(requested),
    }
}

#[derive(Deserialize)]
#[serde(deny_unknown_fields)]
pub(crate) struct SavedEvent {
    pub event_id: String,
    pub item_id: String,
    pub sense_id: String,
    pub revision: u32,
    pub skill: Skill,
    pub utc_seconds: i64,
    pub practice: Practice,
    pub study_day: i64,
    pub first_answer_correct: bool,
    pub hint_used: bool,
    pub revealed_before_answer: bool,
    #[serde(rename = "retries")]
    _retries: u32,
    #[serde(rename = "duration_ms")]
    _duration_ms: Option<u64>,
    pub rating: Option<Rating>,
    pub schedule: Option<Schedule>,
}

impl SavedEvent {
    pub fn verify(
        &self,
        question: &Question<'_>,
        previous: Option<&Schedule>,
    ) -> Result<(), String> {
        check_study_day(self.utc_seconds, self.study_day)?;
        if !valid_id(&self.event_id)
            || self.sense_id != question.sense_id
            || self.skill != question.skill
            || self.revision == 0
            || self.revision > question.revision
            || previous.is_some_and(|state| state.reviewed_utc_seconds > self.utc_seconds)
        {
            return Err(format!(
                "invalid event identity or chronology: {}",
                self.event_id
            ));
        }
        let rating = effective_rating(
            self.practice,
            self.first_answer_correct,
            self.hint_used,
            self.revealed_before_answer,
            self.rating.unwrap_or(Rating::Good),
        );
        if rating != self.rating {
            return Err(format!(
                "incorrect rating policy for event {}",
                self.event_id
            ));
        }
        let expected = rating
            .map(|rating| {
                schedule(
                    &self.item_id,
                    self.utc_seconds,
                    self.study_day,
                    previous,
                    rating,
                )
            })
            .transpose()?;
        if let (Some(expected), Some(saved), Some(rating)) = (expected, &self.schedule, rating) {
            saved.validate(&self.item_id)?;
            if saved.matches_replay(&expected)
                && saved.due_utc_seconds
                    == self.utc_seconds
                        + interval_seconds(rating, previous.is_some(), saved.interval_days)
            {
                return Ok(());
            }
        } else if rating.is_none() && self.schedule.is_none() {
            return Ok(());
        }
        Err(format!(
            "schedule did not replay for event {}",
            self.event_id
        ))
    }
}

impl Schedule {
    fn matches_replay(&self, expected: &Self) -> bool {
        // Floating-point math can vary slightly across Android and Windows.
        // Preserve the original state and verify it within a fixed tolerance.
        let close = |a: f32, b: f32| (a - b).abs() <= a.abs().max(b.abs()).max(1.0) * 1e-5;
        self.reviewed_utc_seconds == expected.reviewed_utc_seconds
            && self.study_day == expected.study_day
            && close(self.interval_days, expected.interval_days)
            && close(self.stability, expected.stability)
            && close(self.stability_fast, expected.stability_fast)
            && close(self.difficulty, expected.difficulty)
    }
}
