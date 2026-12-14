use serde_json::{Value, json};
use smrutra_core::{Content, portable};
use uuid::Uuid;

fn fixture() -> Value {
    json!({
        "schema_version": 2,
        "entries": [{
            "id": "entry-impulsive",
            "language": "en",
            "form": "impulsive",
            "senses": [{
                "id": "sense-impulsive",
                "revision": 1,
                "meaning": "Acting without thinking through the consequences.",
                "item": {"id": "item-impulsive", "skill": "meaning_to_form"},
                "learning": {
                    "usage": "Usually describes a decision or action.",
                    "exercises": [
                        {"type": "cloze", "id": "cloze-plan", "before": "Changing the plans in an instant was an ",
                         "after": " decision.", "answers": ["impulsive"], "explanation": "She did not pause to consider it."},
                        {"type": "contrast", "id": "contrast-plan", "prompt": "What describes an unplanned sudden decision?",
                         "correct": 0, "choices": [
                             {"text": "impulsive", "explanation": "It was done without deliberation."},
                             {"text": "methodical", "explanation": "It would have followed a careful plan."}
                         ], "explanation": "Speed here reflects lack of deliberation."}
                    ],
                    "scene": {"id": "scene-plan", "item_id": "item-impulsive", "explanation": "She made a sudden decision.",
                        "turns": [
                            {"character_id": "lead_female", "expression": "relationship.teasing", "text": "I bought us train tickets for today."},
                            {"character_id": "lead_male", "expression": "face.surprised", "text": "You didn't even stop to check the schedule?"}
                        ]}
                }
            }]
        }]
    })
}

#[test]
fn parses_bom_token_and_roundtrips_package() {
    let value = fixture();
    let content = portable::read_token(format!("\u{feff}SMR2\r\n{value}").as_bytes()).unwrap();
    let question = content.questions(false).next().unwrap();
    let learning = question.learning.unwrap();
    assert!(
        learning
            .exercises
            .iter()
            .all(|e| e.accepts(" IMPULSIVE ", "en-US"))
    );
    assert!(
        learning
            .exercises
            .iter()
            .all(|e| !e.accepts("methodical", "en-US"))
    );
    let bytes = portable::pack(&content, Uuid::from_u128(1)).unwrap();
    assert_eq!(portable::unpack(&bytes).unwrap().content, content);
    assert!(portable::read_token(format!("SMR1 {value}").as_bytes()).is_err());
}

#[test]
fn preserves_v1_ids_and_rejects_equal_revision_edits() {
    let mut v2 = fixture();
    let mut v1 = v2.clone();
    v1["schema_version"] = json!(1);
    let sense = &mut v1["entries"][0]["senses"][0];
    sense.as_object_mut().unwrap().remove("learning");
    let v1 = Content::from_json(&v1.to_string()).unwrap();
    let incoming = Content::from_json(&v2.to_string()).unwrap();
    assert!(v1.clone().merge(incoming).is_err());
    v2["entries"][0]["senses"][0]["revision"] = json!(2);
    let incoming = Content::from_json(&v2.to_string()).unwrap();
    let (merged, counts) = v1.merge(incoming.clone()).unwrap();
    assert_eq!(merged.version(), 2);
    assert_eq!(counts.updated, 1);
    assert_eq!(
        merged.questions(false).next().unwrap().item_id,
        "item-impulsive"
    );
    assert_eq!(merged.merge(incoming).unwrap().1.unchanged, 1);
}

#[test]
fn rejects_answer_leak_bad_links_and_duplicate_options() {
    let mut value = fixture();
    let sense = &mut value["entries"][0]["senses"][0]["learning"];
    sense["exercises"][0]["before"] = json!("An IMPULSIVE decision was ");
    assert!(
        Content::from_json(&value.to_string())
            .unwrap_err()
            .contains("reveals")
    );

    let mut value = fixture();
    value["entries"][0]["senses"][0]["learning"]["scene"]["item_id"] = json!("wrong");
    assert!(
        Content::from_json(&value.to_string())
            .unwrap_err()
            .contains("own item")
    );

    let mut value = fixture();
    value["entries"][0]["senses"][0]["learning"]["exercises"][1]["choices"][1]["text"] =
        json!("Impulsive");
    assert!(
        Content::from_json(&value.to_string())
            .unwrap_err()
            .contains("more than one")
    );
}

#[test]
fn reports_duplicate_lemmas_without_merging_distinct_ids() {
    let original = fixture();
    let mut alternate = original.clone();
    let entry = &mut alternate["entries"][0];
    entry["id"] = json!("entry-alternate");
    entry["language"] = json!("EN");
    entry["form"] = json!("Impulsive");
    let first = Content::from_json(&original.to_string()).unwrap();
    let second = Content::from_json(&alternate.to_string()).unwrap();
    assert!(first.duplicate_lemmas(Some(&first)).is_empty());
    assert_eq!(
        second.duplicate_lemmas(Some(&first)),
        [("entry-alternate".to_owned(), "entry-impulsive".to_owned())]
    );
}

#[test]
fn legacy_enrichment_does_not_erase_existing_v2_lessons() {
    let value = fixture();
    let current = Content::from_json(&value.to_string()).unwrap();
    let mut legacy = value;
    legacy["schema_version"] = json!(1);
    let sense = &mut legacy["entries"][0]["senses"][0];
    sense.as_object_mut().unwrap().remove("learning");
    let same = Content::from_json(&legacy.to_string()).unwrap();
    assert_eq!(current.clone().merge(same).unwrap().1.unchanged, 1);
    let sense = &mut legacy["entries"][0]["senses"][0];
    sense["revision"] = json!(2);
    sense["examples"] = json!(["That was an impulsive choice."]);
    let edit = Content::from_json(&legacy.to_string()).unwrap();
    let (merged, counts) = current.merge(edit).unwrap();
    let question = merged.questions(false).next().unwrap();
    assert_eq!(counts.updated, 1);
    assert_eq!(question.item_id, "item-impulsive");
    assert_eq!(question.revision, 2);
    assert_eq!(question.learning.unwrap().exercises.len(), 2);
}
