use std::io::{Cursor, Write};

use smrutra_core::{Content, portable::*};
use uuid::Uuid;
use zip::{ZipWriter, write::SimpleFileOptions};

const DEMO: &str = include_str!("../../../specs/fixtures/demo-v1.json");
const GOLDEN: &str = include_str!("../../../specs/fixtures/content-v1.json");
const ID: Uuid = Uuid::from_u128(123);

fn zip_members(members: &[(&str, &[u8])]) -> Vec<u8> {
    let options = SimpleFileOptions::default();
    let mut writer = ZipWriter::new(Cursor::new(Vec::new()));
    for (name, data) in members {
        writer.start_file(*name, options).unwrap();
        writer.write_all(data).unwrap();
    }
    writer.finish().unwrap().into_inner()
}

#[test]
fn token_and_archive_roundtrip_are_deterministic() {
    let content = read_token(format!("SMR1\n{DEMO}").as_bytes()).unwrap();
    assert_eq!(content.questions(false).count(), 27);
    let bytes = pack(&content, ID).unwrap();
    let archive = unpack(&bytes).unwrap();
    assert_eq!(archive.manifest.package_id, ID);
    assert_eq!(archive.content, content);
    assert_eq!(pack(&archive.content, ID).unwrap(), bytes);
    assert!(read_token(b"SMR1{bad}").is_err());
    assert!(read_token(b"SMR1\n{").is_err());
    assert!(read_token(b"\xff").is_err());
    assert!(read_token(&vec![0; MAX_CONTENT + 1]).is_err());
}

#[test]
fn rejects_truncated_tampered_and_wrong_zip_profiles() {
    let content = Content::from_json(GOLDEN).unwrap();
    let mut archive = pack(&content, ID).unwrap();
    assert!(unpack(&archive[..archive.len() - 1]).is_err());
    let offset = archive.windows(9).position(|w| w == b"entry-ban").unwrap();
    archive[offset] ^= 1;
    assert!(unpack(&archive).is_err());
    let manifest =
        serde_json::to_vec(&unpack(&pack(&content, ID).unwrap()).unwrap().manifest).unwrap();
    let raw = serde_json::to_vec(&content).unwrap();
    let traversal = zip_members(&[("manifest.json", &manifest), ("../content.json", &raw)]);
    assert!(unpack(&traversal).is_err());
    let excess = zip_members(&[
        ("manifest.json", &manifest),
        ("content.json", &vec![0; MAX_CONTENT + 1]),
    ]);
    assert!(unpack(&excess).is_err());

    let mut duplicate = zip_members(&[("manifest.json", &manifest), ("manifesz.json", &raw)]);
    for offset in (0..duplicate.len() - 13).rev() {
        if &duplicate[offset..offset + 13] == b"manifesz.json" {
            duplicate[offset + 7] = b't';
        }
    }
    assert!(unpack(&duplicate).is_err());

    let mut symlink = ZipWriter::new(Cursor::new(Vec::new()));
    symlink
        .start_file("manifest.json", SimpleFileOptions::default())
        .unwrap();
    symlink.write_all(&manifest).unwrap();
    symlink
        .add_symlink("content.json", "somewhere", SimpleFileOptions::default())
        .unwrap();
    assert!(unpack(&symlink.finish().unwrap().into_inner()).is_err());

    let mut wrong_version: serde_json::Value = serde_json::from_slice(&manifest).unwrap();
    wrong_version["schema_version"] = 2.into();
    let bytes = zip_members(&[
        (
            "manifest.json",
            &serde_json::to_vec(&wrong_version).unwrap(),
        ),
        ("content.json", &raw),
    ]);
    assert!(
        unpack(&bytes)
            .unwrap_err()
            .contains("unsupported manifest version")
    );

    let mut wrong_hash: serde_json::Value = serde_json::from_slice(&manifest).unwrap();
    wrong_hash["entries"][0]["sha256"] = "wrong".into();
    let bytes = zip_members(&[
        ("manifest.json", &serde_json::to_vec(&wrong_hash).unwrap()),
        ("content.json", &raw),
    ]);
    assert!(unpack(&bytes).unwrap_err().contains("SHA-256"));
}

#[test]
fn stages_idempotent_and_compatible_revisions_and_rejects_conflicts() {
    let old = Content::from_json(GOLDEN).unwrap();
    let (same, counts) = old.clone().merge(old.clone()).unwrap();
    assert_eq!(same, old);
    assert_eq!(counts.unchanged, 4);

    let incompatible = GOLDEN.replace("item-finance", "other-item");
    assert!(
        old.clone()
            .merge(Content::from_json(&incompatible).unwrap())
            .is_err()
    );
    let changed = GOLDEN.replace("and lends money.", "for its customers.");
    assert!(
        old.clone()
            .merge(Content::from_json(&changed).unwrap())
            .is_err()
    );
    let updated = changed.replacen("\"revision\": 1", "\"revision\": 2", 1);
    let (new, counts) = old
        .clone()
        .merge(Content::from_json(&updated).unwrap())
        .unwrap();
    assert_eq!(counts.updated, 1);
    assert_eq!(new.questions(false).next().unwrap().item_id, "item-finance");
    assert_eq!(new.clone().merge(old).unwrap().0, new);
}

#[test]
fn portable_backup_validates_review_replay_and_rejects_invalid_state() {
    use smrutra_core::{Attempt, Practice, Rating, study_review};
    let content = Content::from_json(GOLDEN).unwrap();
    let question = content.questions(false).next().unwrap();
    let review = study_review(
        &question,
        Attempt {
            event_id: "backup-event",
            utc_seconds: 86_399,
            first_answer: "bank",
            practice: Practice::Recall,
            hint_used: false,
            revealed_before_answer: false,
            retries: 0,
            duration_ms: None,
            requested_rating: Rating::Good,
        },
        None,
        1,
    )
    .unwrap();
    let first = serde_json::to_value(review).unwrap();
    let review = study_review(
        &question,
        Attempt {
            event_id: "backup-event-2",
            utc_seconds: 86_401,
            first_answer: "shore",
            practice: Practice::Recall,
            hint_used: false,
            revealed_before_answer: false,
            retries: 0,
            duration_ms: None,
            requested_rating: Rating::Easy,
        },
        Some(&serde_json::from_value(first["schedule"].clone()).unwrap()),
        0,
    )
    .unwrap();
    assert_eq!(review.rating, Some(Rating::Again));
    let second = serde_json::to_value(review).unwrap();
    assert_eq!(second["schedule"]["due_utc_seconds"], 87_001);
    let mut backup = Backup {
        journey: None,
        decks: None,
        schema_version: 1,
        content,
        events: vec![first, second],
        settings: BackupSettings {
            daily_goal: 5,
            course_workloads: None,
            reduced_motion: false,
            haptics: true,
        },
    };
    let bytes = pack_backup(&backup, ID).unwrap();
    assert_eq!(unpack_backup(&bytes).unwrap().1.events.len(), 2);
    let memberships = backup
        .content
        .questions(false)
        .map(|question| BackupDeckMembership {
            item_id: question.item_id.to_owned(),
            deck_id: ID,
        })
        .collect();
    backup.schema_version = 2;
    assert!(unpack_backup(&pack_backup(&backup, ID).unwrap()).is_err());
    backup.decks = Some(BackupDecks {
        definitions: vec![BackupDeck {
            id: ID,
            name: "English Academic".into(),
        }],
        memberships,
    });
    let restored = unpack_backup(&pack_backup(&backup, ID).unwrap()).unwrap().1;
    assert_eq!(restored.decks, backup.decks);
    assert_eq!(restored.events, backup.events);
    let membership = &mut backup.decks.as_mut().unwrap().memberships;
    membership.push(BackupDeckMembership {
        item_id: membership[0].item_id.clone(),
        deck_id: ID,
    });
    assert!(unpack_backup(&pack_backup(&backup, ID).unwrap()).is_err());
    backup.decks.as_mut().unwrap().memberships.pop();
    backup.schema_version = 3;
    let completion = &backup.events[0];
    let day = completion["study_day"].as_i64().unwrap();
    backup.journey = Some(vec![BackupJourneyPlan {
        checkpoint: None,
        id: ID,
        course_id: "en".into(),
        day,
        activity: "Recall".into(),
        slots: vec![BackupJourneySlot {
            recognized: None,
            recognition_choices: None,
            self_rating: None,
            item_id: completion["item_id"].as_str().unwrap().into(),
            item_revision: completion["revision"].as_u64().unwrap() as u32,
            generation: None,
            completion_event_id: Some(completion["event_id"].as_str().unwrap().into()),
            completion_day: Some(day),
        }],
    }]);
    let extra_id = uuid::Uuid::from_u128(2);
    let extra_source = &backup.journey.as_ref().unwrap()[0].slots[0];
    let extra_slot = BackupJourneySlot {
        recognized: None,
        recognition_choices: None,
        self_rating: None,
        item_id: extra_source.item_id.clone(),
        item_revision: extra_source.item_revision,
        generation: extra_source.completion_event_id.clone(),
        completion_event_id: None,
        completion_day: None,
    };
    backup.journey.as_mut().unwrap().push(BackupJourneyPlan {
        checkpoint: None,
        id: extra_id,
        course_id: "en".into(),
        day,
        activity: format!("ExtraRecall/{ID}/0"),
        slots: vec![extra_slot],
    });
    let restored = unpack_backup(&pack_backup(&backup, ID).unwrap()).unwrap().1;
    let journey = restored.journey.unwrap();
    assert_eq!(journey[0].slots[0].completion_day, Some(day));
    assert_eq!(journey[1].id, extra_id);
    assert_eq!(restored.events, backup.events);
    backup.journey.as_mut().unwrap()[1].activity = format!("ExtraRecall/{ID}/1");
    assert!(unpack_backup(&pack_backup(&backup, ID).unwrap()).is_err());
    backup.journey.as_mut().unwrap()[1].activity = format!("ExtraRecall/{ID}/0");
    backup.journey.as_mut().unwrap()[1].checkpoint = Some(BackupJourneyCheckpoint {
        ordinal: 0,
        event_id: uuid::Uuid::from_u128(11),
        answer: String::new(),
        missing: "an".into(),
        hint_level: 1,
        full_answer: false,
        checked: false,
    });
    let restored = unpack_backup(&pack_backup(&backup, ID).unwrap()).unwrap().1;
    assert_eq!(
        restored.journey.unwrap()[1]
            .checkpoint
            .as_ref()
            .unwrap()
            .missing,
        "an"
    );
    backup.journey.as_mut().unwrap()[1]
        .checkpoint
        .as_mut()
        .unwrap()
        .ordinal = 1;
    assert!(unpack_backup(&pack_backup(&backup, ID).unwrap()).is_err());
    backup.journey.as_mut().unwrap()[1].checkpoint = None;
    let replay = BackupJourneyPlan {
        checkpoint: None,
        id: uuid::Uuid::from_u128(3),
        course_id: "en".into(),
        day,
        activity: format!("ReplayRecall/{ID}/0"),
        slots: vec![BackupJourneySlot {
            recognized: None,
            recognition_choices: None,
            self_rating: None,
            item_id: completion["item_id"].as_str().unwrap().into(),
            item_revision: completion["revision"].as_u64().unwrap() as u32,
            generation: None,
            completion_event_id: None,
            completion_day: None,
        }],
    };
    backup.journey.as_mut().unwrap().push(replay);
    assert!(unpack_backup(&pack_backup(&backup, ID).unwrap()).is_ok());
    let replay_slot = &mut backup.journey.as_mut().unwrap()[2].slots[0];
    replay_slot.completion_event_id = Some(completion["event_id"].as_str().unwrap().into());
    replay_slot.completion_day = Some(day);
    assert!(unpack_backup(&pack_backup(&backup, ID).unwrap()).is_err());
    backup.journey.as_mut().unwrap().pop();
    backup.journey.as_mut().unwrap().push(BackupJourneyPlan {
        checkpoint: None,
        id: uuid::Uuid::from_u128(4),
        course_id: "en".into(),
        day,
        activity: "MeaningRating".into(),
        slots: vec![BackupJourneySlot {
            recognized: None,
            recognition_choices: None,
            self_rating: Some("Hard".into()),
            item_id: completion["item_id"].as_str().unwrap().into(),
            item_revision: completion["revision"].as_u64().unwrap() as u32,
            generation: None,
            completion_event_id: None,
            completion_day: Some(day),
        }],
    });
    let rated = unpack_backup(&pack_backup(&backup, ID).unwrap()).unwrap().1;
    assert_eq!(rated.events, backup.events);
    backup.journey.as_mut().unwrap().last_mut().unwrap().slots[0].self_rating =
        Some("Perfect".into());
    assert!(unpack_backup(&pack_backup(&backup, ID).unwrap()).is_err());
    let recognition = backup.journey.as_mut().unwrap().last_mut().unwrap();
    recognition.activity = "Recognition".into();
    recognition.slots[0].self_rating = None;
    recognition.slots[0].recognized = Some(true);
    let ordered_choices = vec!["third".into(), "first".into(), "second".into()];
    recognition.slots[0].recognition_choices = Some(ordered_choices.clone());
    let restored = unpack_backup(&pack_backup(&backup, ID).unwrap()).unwrap().1;
    assert_eq!(
        restored.journey.unwrap().last().unwrap().slots[0].recognition_choices,
        Some(ordered_choices)
    );
    backup.journey.as_mut().unwrap().last_mut().unwrap().slots[0].recognition_choices =
        Some(vec!["same".into(), "same".into(), "distinct".into()]);
    assert!(unpack_backup(&pack_backup(&backup, ID).unwrap()).is_err());
    backup.journey.as_mut().unwrap().pop();
    let slot = &mut backup.journey.as_mut().unwrap()[0].slots[0];
    slot.completion_day = Some(day - 1);
    assert!(unpack_backup(&pack_backup(&backup, ID).unwrap()).is_err());
    backup.journey.as_mut().unwrap()[0].slots[0].completion_day = Some(day);
    backup.events[1]["schedule"]["difficulty"] = 99.into();
    assert!(unpack_backup(&pack_backup(&backup, ID).unwrap()).is_err());
    backup.events[1] = backup.events[0].clone();
    assert!(unpack_backup(&pack_backup(&backup, ID).unwrap()).is_err());
}

#[test]
fn audio_sidecar_refuses_untrusted_paths_and_stale_text_before_loading() {
    let content = smrutra_core::Content::from_json(include_str!(
        "../../../specs/fixtures/learning-demo-v2.json"
    ))
    .unwrap();
    for (role, text, hash) in [
        ("target", "impulsive", "../bad".to_string()),
        ("meaning", "wrong definition", "a".repeat(64)),
        ("unexpected", "impulsive", "a".repeat(64)),
    ] {
        let row = format!("learning-sense-0\t1\t{role}\t{text}\t{hash}\t2880\t480\n");
        assert!(
            smrutra_core::portable::audio_pack(std::slice::from_ref(&content), &row, |_| panic!(
                "invalid lookup"
            ))
            .is_err()
        );
    }
    let row = format!(
        "learning-sense-0\t1\ttarget\timpulsive\t{}\t2880\t480\n",
        "a".repeat(64)
    );
    assert!(smrutra_core::portable::audio_pack(&[content], &row, |_| Ok(vec![0; 2880])).is_err());
}
