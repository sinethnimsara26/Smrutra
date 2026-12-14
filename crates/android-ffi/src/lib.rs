use jni::{
    JNIEnv,
    objects::{JByteArray, JObject},
    sys::{jbyteArray, jint},
};
use serde::{Deserialize, Serialize, de::DeserializeOwned};
use serde_json::json;
use smrutra_core::{Attempt, Content, Practice, Rating, Schedule, portable, study_review};
use uuid::Uuid;

#[derive(Deserialize)]
#[serde(deny_unknown_fields)]
struct Merge {
    current: Option<Content>,
    incoming: Content,
}

#[derive(Deserialize)]
#[serde(deny_unknown_fields)]
struct QuestionRequest {
    content: Content,
    item_id: String,
    hint: bool,
    answer: Option<String>,
}

#[derive(Deserialize)]
#[serde(deny_unknown_fields)]
struct ExerciseRequest {
    content: Content,
    item_id: String,
    exercise_id: String,
    answer: String,
}

#[derive(Deserialize)]
#[serde(deny_unknown_fields)]
struct ReviewRequest {
    content: Content,
    item_id: String,
    event_id: String,
    study_day: i64,
    utc_seconds: i64,
    answer: String,
    hint: bool,
    revealed: bool,
    rating: Rating,
    practice: Practice,
    previous: Option<Schedule>,
}

fn decode<T: DeserializeOwned>(bytes: &[u8]) -> Result<T, String> {
    serde_json::from_slice(bytes).map_err(|error| error.to_string())
}

fn encode<T: Serialize>(value: &T) -> Result<Vec<u8>, String> {
    serde_json::to_vec(value).map_err(|error| error.to_string())
}

fn run(op: jint, bytes: &[u8]) -> Result<Vec<u8>, String> {
    match op {
        0 => encode(&portable::unpack(bytes)?.content),
        1 => {
            let request: Merge = decode(bytes)?;
            request.incoming.validate()?;
            let (content, counts) = match request.current {
                Some(current) => {
                    current.validate()?;
                    current.merge(request.incoming)?
                }
                None => {
                    let added = request.incoming.questions(false).count();
                    (
                        request.incoming,
                        smrutra_core::ImportCounts {
                            added,
                            ..Default::default()
                        },
                    )
                }
            };
            encode(&json!({"content": content, "counts": counts}))
        }
        2 => {
            let request: QuestionRequest = decode(bytes)?;
            request.content.validate()?;
            let question = request
                .content
                .questions(request.hint)
                .find(|q| q.item_id == request.item_id)
                .ok_or("unknown item")?;
            let feedback = request.answer.as_ref().map(|answer| json!({
                "correct": question.accepts(answer), "answer": question.answer(), "examples": question.examples,
                "usage": question.learning.and_then(|learning| learning.usage.as_deref()),
                "known_contrast": question.learning.is_some_and(|learning| learning.contrasts.iter().any(|form| form.eq_ignore_ascii_case(answer.trim())))
            }));
            encode(&json!({
                "length_hint": request.hint.then(|| question.length_hint()),
                "letter_clues": request.hint.then(|| question.letter_clues()).flatten(),
                "question": question,
                "feedback": feedback
            }))
        }
        3 => {
            let request: ReviewRequest = decode(bytes)?;
            request.content.validate()?;
            let question = request
                .content
                .questions(false)
                .find(|q| q.item_id == request.item_id)
                .ok_or("unknown item")?;
            let event = study_review(
                &question,
                Attempt {
                    event_id: &request.event_id,
                    utc_seconds: request.utc_seconds,
                    practice: request.practice,
                    first_answer: &request.answer,
                    hint_used: request.hint,
                    revealed_before_answer: request.revealed,
                    retries: 0,
                    duration_ms: None,
                    requested_rating: request.rating,
                },
                request.previous.as_ref(),
                request.study_day,
            )?;
            encode(&event)
        }
        4 => portable::pack_backup(&portable::Backup::parse(bytes)?, Uuid::new_v4()),
        5 => encode(&portable::unpack_backup(bytes)?.1),
        6 => {
            let request: ExerciseRequest = decode(bytes)?;
            request.content.validate()?;
            let question = request
                .content
                .questions(false)
                .find(|q| q.item_id == request.item_id)
                .ok_or("unknown item")?;
            let exercise = question
                .learning
                .and_then(|learning| {
                    learning
                        .exercises
                        .iter()
                        .find(|e| e.id() == request.exercise_id)
                })
                .ok_or("unknown exercise")?;
            encode(&json!({"correct": exercise.accepts(&request.answer, question.language)}))
        }
        _ => Err("unknown bridge operation".into()),
    }
}

/// JNI input and output are length-delimited UTF-8 or archive bytes. The
/// first result byte is zero on success and one for a UTF-8 error message.
#[unsafe(no_mangle)]
pub extern "system" fn Java_com_smrutra_app_Native_call(
    env: JNIEnv<'_>,
    _object: JObject<'_>,
    op: jint,
    input: JByteArray<'_>,
) -> jbyteArray {
    let result = std::panic::catch_unwind(|| {
        let limit = if op == 0 {
            portable::MAX_PACKAGE
        } else {
            portable::MAX_BACKUP + 16 * 1024
        };
        let length = env.get_array_length(&input).map_err(|e| e.to_string())?;
        if length as usize > limit {
            return Err("native input exceeds limit".to_owned());
        }
        run(
            op,
            &env.convert_byte_array(&input).map_err(|e| e.to_string())?,
        )
    })
    .unwrap_or_else(|_| Err("native operation failed".into()));
    let (status, payload) = match result {
        Ok(bytes) => (0, bytes),
        Err(error) => (1, error.into_bytes()),
    };
    let mut output = Vec::with_capacity(payload.len() + 1);
    output.push(status);
    output.extend(payload);
    env.byte_array_from_slice(&output)
        .map_or(std::ptr::null_mut(), |array| array.into_raw())
}
