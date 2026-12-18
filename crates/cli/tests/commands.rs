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
        journey: None,
        decks: None,
        schema_version: 1,
        content,
        events: Vec::new(),
        settings: BackupSettings {
            daily_goal: 5,
            course_workloads: None,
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

#[test]
fn author_writes_new_snapshot_after_pack_and_previews_repeat() {
    let dir = std::env::temp_dir().join(format!("smrutra-author-{}", uuid::Uuid::new_v4()));
    std::fs::create_dir(&dir).unwrap();
    let pack = dir.join("lesson.smrpack");
    let catalog = dir.join("catalog.json");
    let output = command(
        &["author"],
        "learning-demo-v2.json",
        &[
            pack.to_str().unwrap(),
            "--save-catalog-to",
            catalog.to_str().unwrap(),
        ],
    );
    assert!(
        output.status.success(),
        "{}",
        String::from_utf8_lossy(&output.stderr)
    );
    let bytes = std::fs::read(&pack).unwrap();
    let archive = smrutra_core::portable::unpack(&bytes).unwrap();
    assert_eq!(archive.content.version(), 2);
    assert_eq!(archive.content.questions(false).count(), 34);
    let repeat = command(
        &["author"],
        "learning-demo-v2.json",
        &["--catalog", catalog.to_str().unwrap(), "--preview"],
    );
    assert!(repeat.status.success());
    let summary: serde_json::Value = serde_json::from_slice(&repeat.stdout).unwrap();
    assert_eq!(summary["counts"]["unchanged"], 34);
    let collision = command(
        &["author"],
        "learning-demo-v2.json",
        &[pack.to_str().unwrap()],
    );
    assert!(!collision.status.success());
    assert_eq!(std::fs::read(&pack).unwrap(), bytes);
    std::fs::remove_file(pack).unwrap();
    std::fs::remove_file(catalog).unwrap();
    std::fs::remove_dir(dir).unwrap();
}
