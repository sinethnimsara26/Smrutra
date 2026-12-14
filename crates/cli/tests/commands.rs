use std::{
    path::Path,
    process::{Command, Output},
};

fn command(args: &[&str], fixture: &str, extra: &[&str]) -> Output {
    let path = Path::new(env!("CARGO_MANIFEST_DIR"))
        .join("../../specs/fixtures")
        .join(fixture);
    Command::new(env!("CARGO_BIN_EXE_smrutra"))
        .args(args)
        .arg(path)
        .args(extra)
        .output()
        .unwrap()
}

#[test]
fn validates_and_rejects_fixtures() {
    let good = command(&["validate"], "content-v1.json", &[]);
    assert!(good.status.success());
    assert_eq!(
        String::from_utf8(good.stdout).unwrap().trim(),
        "Valid content v1 (4 learning items)"
    );

    let bad = command(&["validate"], "invalid-duplicate-v1.json", &[]);
    assert_eq!(bad.status.code(), Some(1));
    assert!(
        String::from_utf8(bad.stderr)
            .unwrap()
            .contains("duplicate ID \"item-bank\"")
    );
}

#[test]
fn inspects_question_and_emits_unrevealed_review_event() {
    let inspected = command(&["inspect"], "content-v1.json", &["--hint"]);
    assert!(inspected.status.success());
    let questions: serde_json::Value = serde_json::from_slice(&inspected.stdout).unwrap();
    assert_eq!(questions[3]["hint"], "क्ष＿＿");
    assert!(questions[3].get("form").is_none());
    assert!(questions[3].get("variants").is_none());

    let reviewed = command(
        &["review"],
        "content-v1.json",
        &[
            "item-river",
            "bank",
            "--event-id",
            "event-demo",
            "--utc-seconds",
            "0",
        ],
    );
    assert!(reviewed.status.success());
    let event: serde_json::Value = serde_json::from_slice(&reviewed.stdout).unwrap();
    assert_eq!(event["sense_id"], "sense-river");
    assert_eq!(event["rating"], "good");
    assert_eq!(event["schedule"]["due_utc_day"], 5);
    assert!(event.get("first_answer").is_none());
}
