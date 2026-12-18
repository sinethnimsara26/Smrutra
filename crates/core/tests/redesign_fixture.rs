use smrutra_core::{Attempt, Practice, Rating, portable::*, study_review};
use uuid::Uuid;

#[test]
fn synthetic_deck_history_can_be_replayed() {
    let decks = [
        (
            "English Academic",
            include_str!("../../../specs/fixtures/ux-redesign/English Academic.smr2"),
        ),
        (
            "English Everyday",
            include_str!("../../../specs/fixtures/ux-redesign/English Everyday.smr2"),
        ),
        (
            "Hindi Vocabulary",
            include_str!("../../../specs/fixtures/ux-redesign/Hindi Vocabulary.smr2"),
        ),
    ];
    let definitions: Vec<_> = decks
        .iter()
        .enumerate()
        .map(|(index, (name, _))| BackupDeck {
            id: Uuid::from_u128(1000 + index as u128),
            name: (*name).to_owned(),
        })
        .collect();
    let mut memberships = Vec::new();
    let mut catalogs = Vec::new();
    for ((_, token), deck) in decks.iter().zip(&definitions) {
        let catalog = read_token(token.as_bytes()).unwrap();
        memberships.extend(
            catalog
                .questions(false)
                .map(|question| BackupDeckMembership {
                    item_id: question.item_id.to_owned(),
                    deck_id: deck.id,
                }),
        );
        catalogs.push(catalog);
    }
    let mut catalogs = catalogs.into_iter();
    let academic = catalogs.next().unwrap();
    let content = catalogs.fold(academic, |merged, next| merged.merge(next).unwrap().0);
    let output = std::env::var_os("SMRUTRA_QA_BACKUP");
    let today = std::env::var("SMRUTRA_QA_LOCAL_DAY")
        .map(|value| value.parse::<i64>().unwrap())
        .unwrap_or(20_000);
    let utc = std::env::var("SMRUTRA_QA_UTC")
        .map(|value| value.parse::<i64>().unwrap())
        .unwrap_or(today * 86_400 + 12 * 3600);
    let mut events = Vec::new();
    for (index, question) in content.questions(false).step_by(4).take(8).enumerate() {
        let ago = (6_i64 - index as i64).max(0);
        let event_id = format!("qa-redesign-{index}");
        let is_incorrect = index % 3 == 0;
        let attempt = Attempt {
            event_id: &event_id,
            utc_seconds: utc - ago * 86_400 - 90,
            practice: Practice::Recall,
            first_answer: if is_incorrect { "" } else { question.answer() },
            hint_used: index % 3 == 1,
            revealed_before_answer: false,
            retries: 0,
            duration_ms: None,
            requested_rating: Rating::Good,
        };
        events.push(
            serde_json::to_value(study_review(&question, attempt, None, today - ago).unwrap())
                .unwrap(),
        );
    }
    let backup = Backup {
        journey: None,
        schema_version: 2,
        content,
        events,
        settings: BackupSettings {
            daily_goal: 5,
            course_workloads: None,
            reduced_motion: false,
            haptics: true,
        },
        decks: Some(BackupDecks {
            definitions,
            memberships,
        }),
    };
    let archive = pack_backup(&backup, Uuid::from_u128(4242)).unwrap();
    let restored = unpack_backup(&archive).unwrap().1;
    assert_eq!(restored.events, backup.events);
    assert_eq!(restored.decks, backup.decks);
    assert_eq!(restored.content.questions(false).count(), 46);
    if let Some(path) = output {
        std::fs::write(path, archive).unwrap();
    }
}
