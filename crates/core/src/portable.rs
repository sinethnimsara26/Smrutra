use std::io::{Cursor, Read, Write};

use serde::{Deserialize, Serialize};
use sha2::{Digest, Sha256};
use uuid::Uuid;
use zip::{CompressionMethod, ZipArchive, ZipWriter, write::SimpleFileOptions};

use crate::Content;

pub const MAX_CONTENT: usize = 1024 * 1024;
pub const MAX_BACKUP: usize = 8 * 1024 * 1024;
pub const MAX_PACKAGE: usize = MAX_CONTENT + 16 * 1024;
const MAX_MANIFEST: usize = 4096;

#[derive(Debug, Serialize, Deserialize)]
#[serde(deny_unknown_fields)]
pub struct Manifest {
    pub schema_version: u32,
    pub package_id: Uuid,
    pub producer_version: String,
    pub entries: [Member; 1],
}

#[derive(Debug, Serialize, Deserialize)]
#[serde(deny_unknown_fields)]
pub struct Member {
    pub path: String,
    pub bytes: usize,
    pub sha256: String,
}

#[derive(Debug)]
pub struct Package {
    pub manifest: Manifest,
    pub content: Content,
}

fn hash(bytes: &[u8]) -> String {
    use std::fmt::Write as _;
    let mut hex = String::with_capacity(64);
    for byte in Sha256::digest(bytes) {
        write!(&mut hex, "{byte:02x}").expect("writing to String cannot fail");
    }
    hex
}

fn member(path: &str, bytes: &[u8]) -> Member {
    Member {
        path: path.into(),
        bytes: bytes.len(),
        sha256: hash(bytes),
    }
}

fn json<T: Serialize>(value: &T) -> Result<Vec<u8>, String> {
    serde_json::to_vec(value).map_err(|e| e.to_string())
}

pub fn bounded_read(reader: impl Read, max: usize) -> Result<Vec<u8>, String> {
    let mut result = Vec::new();
    reader
        .take((max + 1) as u64)
        .read_to_end(&mut result)
        .map_err(|e| e.to_string())?;
    if result.len() > max {
        return Err(format!("input exceeds {max} bytes"));
    }
    Ok(result)
}

pub fn read_token(bytes: &[u8]) -> Result<Content, String> {
    if bytes.len() > MAX_CONTENT {
        return Err("content input exceeds limit".into());
    }
    let text = std::str::from_utf8(bytes).map_err(|e| format!("expected UTF-8: {e}"))?;
    let text = text.trim_start_matches('\u{feff}').trim_start();
    for (prefix, version) in [("SMR1", 1), ("SMR2", 2)] {
        if let Some(body) = text.strip_prefix(prefix) {
            if !body.starts_with(char::is_whitespace) {
                return Err(format!("{prefix} must be followed by whitespace and JSON"));
            }
            let content = Content::from_json(body.trim_start())?;
            if content.version() != version {
                return Err(format!("{prefix} requires schema_version {version}"));
            }
            return Ok(content);
        }
    }
    Content::from_json(text)
}

pub fn pack(content: &Content, package_id: Uuid) -> Result<Vec<u8>, String> {
    let bytes = json(content)?;
    if bytes.len() > MAX_CONTENT {
        return Err("serialized content exceeds limit".into());
    }
    let manifest = Manifest {
        schema_version: 1,
        package_id,
        producer_version: env!("CARGO_PKG_VERSION").into(),
        entries: [member("content.json", &bytes)],
    };
    write_zip(&manifest, &bytes)
}

fn write_zip(manifest: &Manifest, payload: &[u8]) -> Result<Vec<u8>, String> {
    let options = SimpleFileOptions::default().compression_method(CompressionMethod::Stored);
    let mut zip = ZipWriter::new(Cursor::new(Vec::new()));
    for (name, data) in [
        ("manifest.json", json(manifest)?.as_slice()),
        (manifest.entries[0].path.as_str(), payload),
    ] {
        zip.start_file(name, options).map_err(|e| e.to_string())?;
        zip.write_all(data).map_err(|e| e.to_string())?;
    }
    Ok(zip.finish().map_err(|e| e.to_string())?.into_inner())
}

fn read_zip(bytes: &[u8], path: &str, max: usize) -> Result<(Manifest, Vec<u8>), String> {
    if bytes.len() > max + 16 * 1024 {
        return Err("archive exceeds limit".into());
    }
    // Bound the index before constructing ZipArchive. The supported profile
    // uses two members and a single, uncommented end-of-directory record.
    let end = bytes.len().checked_sub(22).ok_or("truncated ZIP")?;
    let eocd = &bytes[end..];
    if eocd[..4] != *b"PK\x05\x06"
        || eocd[4..12] != [0, 0, 0, 0, 2, 0, 2, 0]
        || eocd[20..22] != [0, 0]
        || !bytes.starts_with(b"PK\x03\x04")
    {
        return Err("unsupported ZIP directory".into());
    }
    let mut zip = ZipArchive::new(Cursor::new(bytes)).map_err(|e| e.to_string())?;
    if zip.len() != 2 {
        return Err("expected two unique ZIP members".into());
    }
    let mut manifest_bytes = None;
    let mut payload = None;
    for index in 0..2 {
        let mut file = zip.by_index(index).map_err(|e| e.to_string())?;
        let (slot, limit) = match file.name().map_err(|e| e.to_string())?.as_ref() {
            "manifest.json" => (&mut manifest_bytes, MAX_MANIFEST),
            name if name == path => (&mut payload, max),
            name => return Err(format!("unexpected archive member {name:?}")),
        };
        if slot.is_some()
            || !file.is_file()
            || file.is_symlink()
            || file.encrypted()
            || !matches!(
                file.compression(),
                CompressionMethod::Stored | CompressionMethod::Deflated
            )
            || file.size() > limit as u64
            || file.compressed_size() > limit as u64
        {
            return Err("invalid ZIP member type, size or duplication".into());
        }
        // The ZIP index supplies the name used by the library. Check the
        // duplicate local header name as well before reading any payload.
        let start =
            usize::try_from(file.header_start()).map_err(|_| "invalid local header offset")?;
        let data_start = usize::try_from(file.data_start().ok_or("missing ZIP data offset")?)
            .map_err(|_| "invalid ZIP data offset")?;
        let header = bytes.get(start..data_start).ok_or("invalid local header")?;
        if header.len() < 30 || !header.starts_with(b"PK\x03\x04") {
            return Err("invalid local ZIP header".into());
        }
        let name_len = u16::from_le_bytes([header[26], header[27]]) as usize;
        if header.get(30..30 + name_len) != Some(file.name_raw()) {
            return Err("ZIP local name conflicts with directory".into());
        }
        let data = bounded_read(&mut file, limit)?;
        if data.len() as u64 != file.size() {
            return Err("ZIP member size mismatch".into());
        }
        *slot = Some(data);
    }
    let manifest: Manifest = serde_json::from_slice(&manifest_bytes.ok_or("missing manifest")?)
        .map_err(|e| format!("invalid manifest: {e}"))?;
    let payload = payload.ok_or("missing payload")?;
    if manifest.schema_version != 1
        || manifest.package_id.is_nil()
        || manifest.producer_version.trim().is_empty()
    {
        return Err("unsupported manifest version or missing metadata".into());
    }
    let entry = &manifest.entries[0];
    if entry.path != path || entry.bytes != payload.len() || entry.sha256 != hash(&payload) {
        return Err("manifest path, size or SHA-256 mismatch".into());
    }
    Ok((manifest, payload))
}

pub fn unpack(bytes: &[u8]) -> Result<Package, String> {
    let (manifest, data) = read_zip(bytes, "content.json", MAX_CONTENT)?;
    let text = std::str::from_utf8(&data).map_err(|e| e.to_string())?;
    Ok(Package {
        manifest,
        content: Content::from_json(text)?,
    })
}

#[derive(Debug, Serialize, Deserialize)]
#[serde(deny_unknown_fields)]
pub struct Backup {
    pub schema_version: u32,
    pub content: Content,
    pub events: Vec<serde_json::Value>,
    pub settings: BackupSettings,
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub decks: Option<BackupDecks>,
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub journey: Option<Vec<BackupJourneyPlan>>,
}

#[derive(Debug, Serialize, Deserialize)]
#[serde(deny_unknown_fields)]
pub struct BackupJourneyPlan {
    pub id: Uuid,
    pub course_id: String,
    pub day: i64,
    pub activity: String,
    pub slots: Vec<BackupJourneySlot>,
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub checkpoint: Option<BackupJourneyCheckpoint>,
}

#[derive(Debug, Serialize, Deserialize)]
#[serde(deny_unknown_fields)]
pub struct BackupJourneyCheckpoint {
    pub ordinal: usize,
    pub event_id: Uuid,
    pub answer: String,
    pub missing: String,
    pub hint_level: u8,
    pub full_answer: bool,
    pub checked: bool,
}

#[derive(Debug, Serialize, Deserialize)]
#[serde(deny_unknown_fields)]
pub struct BackupJourneySlot {
    pub item_id: String,
    pub item_revision: u32,
    pub generation: Option<String>,
    pub completion_event_id: Option<String>,
    pub completion_day: Option<i64>,
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub self_rating: Option<String>,
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub recognized: Option<bool>,
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub recognition_choices: Option<Vec<String>>,
}

#[derive(Debug, Serialize, Deserialize, PartialEq, Eq)]
#[serde(deny_unknown_fields)]
pub struct BackupDecks {
    pub definitions: Vec<BackupDeck>,
    pub memberships: Vec<BackupDeckMembership>,
}

#[derive(Debug, Serialize, Deserialize, PartialEq, Eq)]
#[serde(deny_unknown_fields)]
pub struct BackupDeck {
    pub id: Uuid,
    pub name: String,
}

#[derive(Debug, Serialize, Deserialize, PartialEq, Eq)]
#[serde(deny_unknown_fields)]
pub struct BackupDeckMembership {
    pub item_id: String,
    pub deck_id: Uuid,
}

impl BackupDecks {
    fn validate(&self, mut items: std::collections::HashSet<&str>) -> Result<(), String> {
        let mut ids = std::collections::HashSet::new();
        for deck in &self.definitions {
            if deck.id.is_nil()
                || !ids.insert(deck.id)
                || deck.name.is_empty()
                || deck.name != deck.name.trim()
                || deck.name.chars().count() > 60
                || deck.name.chars().any(char::is_control)
            {
                return Err("invalid or duplicate backup deck".into());
            }
        }
        for membership in &self.memberships {
            if !ids.contains(&membership.deck_id) || !items.remove(membership.item_id.as_str()) {
                return Err("invalid or duplicate backup deck membership".into());
            }
        }
        if !items.is_empty() {
            return Err("backup deck membership is missing an item".into());
        }
        Ok(())
    }
}

#[derive(Debug, Serialize, Deserialize)]
#[serde(deny_unknown_fields)]
pub struct BackupSettings {
    pub daily_goal: u8,
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub course_workloads: Option<std::collections::BTreeMap<String, u8>>,
    pub reduced_motion: bool,
    pub haptics: bool,
}

impl Backup {
    pub fn parse(bytes: &[u8]) -> Result<Self, String> {
        if bytes.len() > MAX_BACKUP {
            return Err("backup payload exceeds limit".into());
        }
        let backup: Self = serde_json::from_slice(bytes).map_err(|e| e.to_string())?;
        if !matches!(
            (backup.schema_version, &backup.decks, &backup.journey),
            (1, None, None) | (2, Some(_), None) | (3, Some(_), Some(_))
        ) || !(1..=30).contains(&backup.settings.daily_goal)
            || backup
                .settings
                .course_workloads
                .as_ref()
                .is_some_and(|workloads| {
                    backup.schema_version < 3
                        || workloads.iter().any(|(course, goal)| {
                            !matches!(course.as_str(), "en" | "hi") || !(1..=30).contains(goal)
                        })
                })
        {
            return Err("unsupported backup schema or invalid settings".into());
        }
        backup.content.validate()?;
        if json(&backup.content)?.len() > MAX_CONTENT {
            return Err("backup catalog exceeds content limit".into());
        }
        let questions: std::collections::HashMap<_, _> = backup
            .content
            .questions(false)
            .map(|question| (question.item_id, question))
            .collect();
        if let Some(decks) = &backup.decks {
            decks.validate(questions.keys().copied().collect())?;
        }
        let mut ids = std::collections::HashSet::new();
        let mut schedules = std::collections::HashMap::new();
        let mut timestamps = std::collections::HashMap::new();
        let mut recall = std::collections::HashMap::new();
        let mut last_recall = std::collections::HashMap::new();
        let mut rehearsal = std::collections::HashMap::new();
        for raw in &backup.events {
            let mut event: crate::review::SavedEvent = serde_json::from_value(raw.clone())
                .map_err(|e| format!("invalid backup event: {e}"))?;
            let question = questions
                .get(event.item_id.as_str())
                .ok_or("backup event references unknown item")?;
            if !ids.insert(event.event_id.clone())
                || timestamps
                    .insert(event.item_id.clone(), event.utc_seconds)
                    .is_some_and(|last| last > event.utc_seconds)
            {
                return Err("duplicate or out-of-order backup event".into());
            }
            event.verify(question, schedules.get(&event.item_id))?;
            if event.practice == crate::review::Practice::Recall && backup.journey.is_some() {
                let previous = last_recall.insert(event.item_id.clone(), event.event_id.clone());
                recall.insert(
                    event.event_id.clone(),
                    (
                        event.item_id.clone(),
                        event.revision,
                        event.study_day,
                        previous,
                    ),
                );
            }
            if event.practice == crate::review::Practice::Rehearsal && backup.journey.is_some() {
                rehearsal.insert(
                    event.event_id.clone(),
                    (event.item_id.clone(), event.revision, event.study_day),
                );
            }
            if let Some(state) = event.schedule.take() {
                schedules.insert(event.item_id, state);
            }
        }
        if let Some(plans) = &backup.journey {
            use std::collections::{HashMap, HashSet};
            let mut plan_ids = HashSet::new();
            let mut dates = HashSet::new();
            let normal: HashMap<_, _> = plans
                .iter()
                .filter(|plan| {
                    matches!(
                        plan.activity.as_str(),
                        "Recall" | "MeaningRating" | "Recognition" | "Context"
                    )
                })
                .map(|plan| (plan.id, plan))
                .collect();
            let mut derived_runs: HashMap<(Uuid, bool), HashSet<usize>> = HashMap::new();
            let mut replay_completions = HashSet::new();
            let mut checkpoint_ids = HashSet::new();
            for plan in plans {
                if plan.id.is_nil()
                    || !plan_ids.insert(plan.id)
                    || !dates.insert((plan.course_id.as_str(), plan.day, plan.activity.as_str()))
                    || !matches!(plan.course_id.as_str(), "en" | "hi")
                    || !(1..=30).contains(&plan.slots.len())
                    || !(-365_243_219_162..=365_241_780_471).contains(&plan.day)
                {
                    return Err("invalid or duplicate journey plan".into());
                }
                let (kind, suffix) = plan
                    .activity
                    .split_once('/')
                    .unwrap_or((&plan.activity, ""));
                let replay = kind.starts_with("Replay");
                let derived_mode = kind
                    .strip_prefix(if replay { "Replay" } else { "Extra" })
                    .filter(|mode| {
                        !suffix.is_empty()
                            && matches!(
                                *mode,
                                "Recall" | "MeaningRating" | "Recognition" | "Context"
                            )
                    });
                let mode = derived_mode.unwrap_or(&plan.activity);
                let rating = mode == "MeaningRating" && plan.course_id == "en";
                let recognition = mode == "Recognition" && plan.course_id == "en";
                let contextual = mode == "Context" && plan.course_id == "en";
                if contextual && plan.slots.len() != 1 {
                    return Err("invalid contextual plan size".into());
                }
                if derived_mode.is_some()
                    || (plan.activity != "Recall" && !rating && !recognition && !contextual)
                {
                    let (source, sequence) = derived_mode
                        .filter(|mode| *mode == "Recall" || rating || recognition || contextual)
                        .map(|_| suffix)
                        .and_then(|name| name.split_once('/'))
                        .ok_or("unknown journey activity")?;
                    let source =
                        Uuid::parse_str(source).map_err(|_| "invalid extra journey origin")?;
                    let number = sequence
                        .parse::<usize>()
                        .map_err(|_| "invalid extra pack ordinal")?;
                    let origin = normal.get(&source).ok_or("missing extra journey origin")?;
                    if sequence != number.to_string()
                        || !derived_runs
                            .entry((source, replay))
                            .or_default()
                            .insert(number)
                        || origin.activity != mode
                        || origin.course_id != plan.course_id
                        || origin.day > plan.day
                        || origin.slots.len() < plan.slots.len()
                        || origin
                            .slots
                            .iter()
                            .any(|slot| slot.completion_day.is_none_or(|day| day > plan.day))
                    {
                        return Err("invalid extra journey pack".into());
                    }
                    if replay
                        && (origin.slots.len() != plan.slots.len()
                            || origin
                                .slots
                                .iter()
                                .zip(&plan.slots)
                                .any(|(saved, repeated)| {
                                    saved.item_id != repeated.item_id
                                        || saved.item_revision != repeated.item_revision
                                        || repeated.generation.is_some()
                                        || saved.recognition_choices != repeated.recognition_choices
                                        || (recognition && saved.recognition_choices.is_none())
                                }))
                    {
                        return Err("replay questions differ from their origin".into());
                    }
                }
                if let Some(checkpoint) = &plan.checkpoint
                    && (((rating || recognition)
                        && (!checkpoint.missing.is_empty()
                            || checkpoint.hint_level != 0
                            || checkpoint.checked
                            || (rating && !checkpoint.answer.is_empty())
                            || (recognition && checkpoint.full_answer)))
                        || checkpoint.event_id.is_nil()
                        || !checkpoint_ids.insert(checkpoint.event_id)
                        || ids.contains(&checkpoint.event_id.to_string())
                        || plan
                            .slots
                            .get(checkpoint.ordinal)
                            .is_none_or(|slot| slot.completion_event_id.is_some())
                        || checkpoint.answer.chars().count() > 512
                        || checkpoint.answer.chars().any(char::is_control)
                        || checkpoint.missing.len() > 512
                        || !checkpoint
                            .missing
                            .bytes()
                            .all(|letter| matches!(letter, b'!'..=b'~'))
                        || checkpoint.hint_level > 2
                        || (checkpoint.checked && checkpoint.answer.trim().is_empty()))
                {
                    return Err("invalid journey checkpoint".into());
                }
                let mut items = HashSet::new();
                for slot in &plan.slots {
                    let item = questions
                        .get(slot.item_id.as_str())
                        .ok_or("unknown journey item")?;
                    if !items.insert(&slot.item_id)
                        || slot.item_revision == 0
                        || slot.item_revision > item.revision
                        || !item
                            .language
                            .split('-')
                            .next()
                            .is_some_and(|tag| tag.eq_ignore_ascii_case(&plan.course_id))
                        || slot.generation.as_ref().is_some_and(|id| {
                            recall.get(id).is_none_or(|source| source.0 != slot.item_id)
                        })
                    {
                        return Err("invalid journey occurrence".into());
                    }
                    if !recognition && slot.recognition_choices.is_some() {
                        return Err("meaning choices on a different activity".into());
                    }
                    if rating {
                        if slot.recognized.is_some()
                            || slot.generation.is_some()
                            || slot.completion_event_id.is_some()
                            || !match (&slot.self_rating, slot.completion_day) {
                                (None, None) => true,
                                (Some(grade), Some(day)) => {
                                    day >= plan.day
                                        && matches!(
                                            grade.as_str(),
                                            "Again" | "Hard" | "Good" | "Easy"
                                        )
                                }
                                _ => false,
                            }
                        {
                            return Err("invalid meaning self-rating".into());
                        }
                        continue;
                    }
                    if recognition || contextual {
                        if slot.recognition_choices.as_ref().is_some_and(|choices| {
                            choices.len() != 3
                                || choices.iter().any(|choice| choice.trim().is_empty())
                                || choices.iter().collect::<HashSet<_>>().len() != 3
                        }) || slot.generation.is_some()
                            || slot.completion_event_id.is_some()
                            || slot.self_rating.is_some()
                            || !match (slot.recognized, slot.completion_day) {
                                (None, None) => true,
                                (Some(_), Some(day)) => day >= plan.day,
                                _ => false,
                            }
                        {
                            return Err("invalid meaning recognition result".into());
                        }
                        continue;
                    }
                    if slot.self_rating.is_some() || slot.recognized.is_some() {
                        return Err("self-rating on a scheduled recall slot".into());
                    }
                    match (&slot.completion_event_id, slot.completion_day) {
                        (None, None) => {}
                        (Some(id), Some(day))
                            if replay
                                && day >= plan.day
                                && rehearsal.get(id).is_some_and(|result| {
                                    result.0 == slot.item_id
                                        && result.1 == slot.item_revision
                                        && result.2 == day
                                })
                                && replay_completions.insert(id) => {}
                        (Some(id), Some(day))
                            if !replay
                                && day >= plan.day
                                && recall.get(id).is_some_and(|result| {
                                    result.0 == slot.item_id
                                        && result.1 == slot.item_revision
                                        && result.2 == day
                                        && result.3 == slot.generation
                                }) => {}
                        _ => return Err("invalid journey completion".into()),
                    }
                }
            }
            if derived_runs
                .values()
                .any(|indices| (0..indices.len()).any(|index| !indices.contains(&index)))
            {
                return Err("missing derived journey ordinal".into());
            }
        }
        Ok(backup)
    }
}

pub fn pack_backup(backup: &Backup, id: Uuid) -> Result<Vec<u8>, String> {
    let bytes = json(backup)?;
    if bytes.len() > MAX_BACKUP {
        return Err("backup payload exceeds limit".into());
    }
    write_zip(
        &Manifest {
            schema_version: 1,
            package_id: id,
            producer_version: env!("CARGO_PKG_VERSION").into(),
            entries: [member("backup.json", &bytes)],
        },
        &bytes,
    )
}

pub fn unpack_backup(bytes: &[u8]) -> Result<(Manifest, Backup), String> {
    let (manifest, data) = read_zip(bytes, "backup.json", MAX_BACKUP)?;
    Ok((manifest, Backup::parse(&data)?))
}

/// SMA1 is a companion to existing content. Only hash-derived paths are allowed.
/// A bounded TSV index precedes the distinct raw MP3 files in first-use order.
pub fn audio_pack(
    sources: &[Content],
    manifest: &str,
    mut load: impl FnMut(&str) -> Result<Vec<u8>, String>,
) -> Result<Vec<u8>, String> {
    use std::collections::{HashMap, HashSet};
    if manifest.is_empty()
        || manifest.len() > 65536
        || !manifest.ends_with('\n')
        || manifest.lines().count() > 256
    {
        return Err("Invalid audio index".into());
    }
    let mut clips = HashMap::new();
    let mut roles = HashSet::new();
    let mut output = b"SMA1\ten-US-AvaNeural\t+0%\t+0Hz\tmp3\tgain1\n".to_vec();
    output.extend_from_slice(manifest.as_bytes());
    output.push(b'\n');
    for line in manifest.lines() {
        let cols = line.split('\t').collect::<Vec<_>>();
        let &[id, rev, role, text, hash, size, duration] = cols.as_slice() else {
            return Err("Bad audio row".into());
        };
        let q = sources
            .iter()
            .flat_map(|c| c.questions(false))
            .find(|q| q.sense_id == id && q.language == "en" && q.revision.to_string() == rev)
            .ok_or("Unknown English sense")?;
        if !roles.insert((id, role))
            || text.len() > 1024
            || text.chars().any(char::is_control)
            || !match role {
                "target" => text == q.answer(),
                "meaning" => text == q.meaning,
                "example" => text.contains(q.answer()),
                _ => false,
            }
            || hash.len() != 64
            || !hash
                .bytes()
                .all(|b| b.is_ascii_hexdigit() && !b.is_ascii_uppercase())
        {
            return Err("Invalid role, text or hash".into());
        }
        if !clips.contains_key(hash) {
            let bytes = load(hash)?;
            if !(1872..=72000).contains(&bytes.len())
                || bytes.len() % 144 != 0
                || bytes
                    .chunks_exact(144)
                    .any(|f| f[..3] != [255, 243, 100] || f[3] >> 6 != 3)
                || self::hash(&bytes) != hash
                || output.len() + bytes.len() > 4194304 - 32
            {
                return Err("Invalid MP3 or pack size".into());
            }
            clips.insert(hash, bytes.len());
            output.extend(bytes);
        }
        if size != clips[hash].to_string() || duration != (clips[hash] / 6).to_string() {
            return Err("Audio length mismatch".into());
        }
    }
    let sum = Sha256::digest(&output);
    output.extend(sum);
    Ok(output)
}
