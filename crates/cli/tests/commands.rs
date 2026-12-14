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
            .contains("duplicate ID")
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

#[test]
fn backup_inspect_accepts_a_verified_logical_archive() {
    use smrutra_core::portable::{Backup, BackupSettings, pack_backup};
    use uuid::Uuid;

    let content =
        smrutra_core::Content::from_json(include_str!("../../../specs/fixtures/content-v1.json"))
            .unwrap();
    let backup = Backup {
        schema_version: 1,
        content,
        events: Vec::new(),
        settings: BackupSettings {
            daily_goal: 5,
            reduced_motion: false,
            haptics: true,
        },
    };
    let id = Uuid::new_v4();
    let file = std::env::temp_dir().join(format!("smrutra-test-{id}.smrbackup"));
    std::fs::write(&file, pack_backup(&backup, id).unwrap()).unwrap();
    let result = Command::new(env!("CARGO_BIN_EXE_smrutra"))
        .arg("backup-inspect")
        .arg(&file)
        .output();
    std::fs::remove_file(file).unwrap();
    let result = result.unwrap();
    assert!(result.status.success());
    let summary: serde_json::Value = serde_json::from_slice(&result.stdout).unwrap();
    assert_eq!(summary["items"], 4);
    assert_eq!(summary["events"], 0);
    assert_eq!(summary["manifest"]["package_id"], id.to_string());
}
