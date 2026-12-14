use serde_json::{Value, to_value};
use smrutra_core::{Attempt, Content, Practice, Rating, review};

const GOLDEN: &str = include_str!("../../../specs/fixtures/content-v1.json");

fn attempt(rating: Rating) -> Attempt<'static> {
    Attempt {
        event_id: "event-01",
        utc_seconds: 86_399,
        practice: Practice::Recall,
        first_answer: "bank",
        hint_used: false,
        revealed_before_answer: false,
        retries: 0,
        duration_ms: None,
        requested_rating: rating,
    }
}

#[test]
fn stable_senses_phrase_and_indic_graphemes() {
    let content = Content::from_json(GOLDEN).unwrap();
    let questions: Vec<_> = content.questions(true).collect();
    assert_eq!(questions.len(), 4);
    assert_ne!(questions[0].sense_id, questions[1].sense_id);
    assert_ne!(questions[0].item_id, questions[1].item_id);
    assert!(questions[0].accepts(" BANK "));
    assert!(questions[1].accepts("bank"));
    assert_eq!(questions[0].hint.as_deref(), Some("b＿＿k"));
    assert_eq!(questions[2].hint.as_deref(), Some("p＿＿ a＿＿＿n＿＿＿n"));
    assert_eq!(questions[3].hint.as_deref(), Some("क्ष＿＿"));
    assert!(questions[3].accepts("सामर्थ्य"));
    assert!(!questions[3].accepts("कषमता"));
    assert!(
        content
            .questions(false)
            .all(|question| question.hint.is_none())
    );
    let revised = GOLDEN.replace(
        "The land along the edge of a river.",
        "Ground beside a river.",
    );
    let revised = Content::from_json(&revised).unwrap();
    assert_eq!(
        revised.questions(false).nth(1).unwrap().item_id,
        questions[1].item_id
    );
}

#[test]
fn answer_normalizes_canonical_equivalents_and_preserves_other_scripts() {
    let source = GOLDEN.replace("क्षमता", "अंक").replace("bank", "café");
    let content = Content::from_json(&source).unwrap_err();
    assert!(content.contains("invalid ID"));
    let source = GOLDEN.replace("\"form\": \"bank\"", "\"form\": \"café\"");
    let content = Content::from_json(&source).unwrap();
    let question = content.questions(false).next().unwrap();
    assert!(question.accepts("CAFE\u{301}"));
    assert!(!question.accepts("cafe"));
    let non_nfc = source.replace("café", "cafe\u{301}");
    assert!(Content::from_json(&non_nfc).unwrap_err().contains("NFC"));
}

#[test]
fn rejects_duplicate_unknown_version_and_unknown_fields() {
    let duplicate = include_str!("../../../specs/fixtures/invalid-duplicate-v1.json");
    assert!(
        Content::from_json(duplicate)
            .unwrap_err()
            .contains("duplicate ID")
    );
    assert!(
        Content::from_json(&GOLDEN.replace("version\": 1", "version\": 2"))
            .unwrap_err()
            .contains("unsupported schema_version 2")
    );
    assert!(
        Content::from_json(&GOLDEN.replace("\"meaning\"", "\"typo\""))
            .unwrap_err()
            .contains("unknown field")
    );
    assert!(
        Content::from_json(&GOLDEN.replace("\"en\"", "\"_en\""))
            .unwrap_err()
            .contains("invalid language tag")
    );
}

fn close(value: &Value, expected: f64) {
    let actual = value.as_f64().unwrap();
    assert!(
        (actual - expected).abs() <= 1e-6 * expected.abs().max(1e-4),
        "{actual} vs {expected}"
    );
}

#[test]
fn reproduces_upstream_fsrs_7_first_review_vectors() {
    let content = Content::from_json(GOLDEN).unwrap();
    let question = content.questions(false).next().unwrap();
    // BSD-3-Clause, fsrs 7.0.0 src/inference.rs next_states rustdoc example.
    for (rating, interval, stability, difficulty, stability_fast) in [
        (Rating::Again, 3.8275626e-5, 0.1104, 6.1686, 0.08832),
        (Rating::Hard, 0.5974598, 2.2395, 5.261278, 1.7916001),
        (Rating::Good, 4.7777247, 3.9221, 3.5307243, 3.13768),
        (Rating::Easy, 53.869392, 11.7841, 1.0, 9.427279),
    ] {
        let event = review(&question, attempt(rating), None).unwrap();
        assert_eq!(event.rating, Some(rating));
        let state = to_value(event.schedule.unwrap()).unwrap();
        assert_eq!(state["model"], "FSRS-7");
        close(&state["interval_days"], interval);
        close(&state["stability"], stability);
        close(&state["difficulty"], difficulty);
        close(&state["stability_fast"], stability_fast);
    }
}

#[test]
fn elapsed_utc_day_and_previous_state_are_used() {
    let content = Content::from_json(GOLDEN).unwrap();
    let mut questions = content.questions(false);
    let question = questions.next().unwrap();
    let other_sense = questions.next().unwrap();
    let current = review(&question, attempt(Rating::Good), None)
        .unwrap()
        .schedule
        .unwrap();
    assert_eq!(to_value(&current).unwrap()["due_utc_day"], 5);
    let mut second = attempt(Rating::Good);
    second.utc_seconds += 1;
    second.event_id = "event-02";
    assert!(review(&other_sense, attempt(Rating::Good), Some(&current)).is_err());
    let updated = review(&question, second, Some(&current))
        .unwrap()
        .schedule
        .unwrap();
    let updated = to_value(updated).unwrap();
    let baseline = fsrs::FSRS::default()
        .next_states(
            Some(fsrs::MemoryState {
                stability: 3.9221,
                difficulty: 3.5307243,
                stability_fast: 3.13768,
            }),
            0.9,
            1,
        )
        .unwrap()
        .good;
    close(&updated["interval_days"], f64::from(baseline.interval));
    close(&updated["stability"], f64::from(baseline.memory.stability));
    let mut older = attempt(Rating::Good);
    older.utc_seconds -= 1;
    assert!(review(&question, older, Some(&current)).is_err());
}

#[test]
fn first_attempt_policy_keeps_aided_success_out_of_unaided_state() {
    let content = Content::from_json(GOLDEN).unwrap();
    let question = content.questions(true).next().unwrap();
    let mut aided = attempt(Rating::Easy);
    aided.hint_used = true;
    let event = review(&question, aided, None).unwrap();
    assert_eq!(event.rating, None);
    assert!(event.schedule.is_none());

    let mut wrong = attempt(Rating::Easy);
    wrong.first_answer = "shore";
    wrong.hint_used = true;
    wrong.retries = 3;
    wrong.duration_ms = Some(20_000);
    let event = review(&question, wrong, None).unwrap();
    assert_eq!(event.rating, Some(Rating::Again));
    assert!(!event.first_answer_correct);
    assert_eq!(event.retries, 3);
    assert_eq!(event.duration_ms, Some(20_000));

    let mut revealed = attempt(Rating::Easy);
    revealed.revealed_before_answer = true;
    assert_eq!(
        review(&question, revealed, None).unwrap().rating,
        Some(Rating::Again)
    );

    let mut recognized = attempt(Rating::Easy);
    recognized.practice = Practice::Recognition;
    assert!(
        review(&question, recognized, None)
            .unwrap()
            .schedule
            .is_none()
    );
    let mut rehearsal = attempt(Rating::Easy);
    rehearsal.practice = Practice::Rehearsal;
    assert!(
        review(&question, rehearsal, None)
            .unwrap()
            .schedule
            .is_none()
    );
}
