use std::{fs, io, path::PathBuf, process::ExitCode};

use clap::{Parser, Subcommand, ValueEnum};
use smrutra_core::portable::{self, MAX_BACKUP, MAX_PACKAGE, bounded_read};
use smrutra_core::{Attempt, Content, Practice, Rating, review};
use uuid::Uuid;

#[derive(Parser)]
#[command(version, about = "Validate and try Smrutra meaning-first content")]
struct Cli {
    #[command(subcommand)]
    command: Command,
}

#[derive(Subcommand)]
enum Command {
    /// Attach validated speech to existing content, without replacing its review history.
    AudioPack {
        directory: PathBuf,
        output: PathBuf,
        #[arg(required = true)]
        sources: Vec<PathBuf>,
    },
    /// Create a portable .smrpack from raw JSON, SMR1 or SMR2 (- reads stdin).
    Pack {
        file: PathBuf,
        output: PathBuf,
        #[arg(long, value_parser = parse_uuid)]
        package_id: Option<Uuid>,
    },
    /// Preview a token against an optional catalog and write a new pack.
    Author {
        file: PathBuf,
        output: Option<PathBuf>,
        #[arg(long)]
        catalog: Option<PathBuf>,
        #[arg(long)]
        save_catalog_to: Option<PathBuf>,
        #[arg(long)]
        preview: bool,
    },
    /// Verify a backup and write its catalog without review history.
    CatalogExtract { backup: PathBuf, output: PathBuf },
    /// Print bounded JSON authoring context for selected item IDs.
    AuthorContext {
        catalog: PathBuf,
        #[arg(num_args = 0..=24)]
        item_ids: Vec<String>,
    },
    /// Validate a .smrpack and emit its JSON content to stdout.
    Unpack { file: PathBuf },
    /// Verify and summarize a logical .smrbackup.
    BackupInspect { file: PathBuf },
    /// Validate a versioned UTF-8 JSON content file.
    Validate { file: PathBuf },
    /// Print meaning-first questions, optionally with grapheme hints.
    Inspect {
        file: PathBuf,
        #[arg(long)]
        hint: bool,
    },
    /// Evaluate one first review and print the event as JSON.
    Review {
        file: PathBuf,
        item_id: String,
        answer: String,
        #[arg(long)]
        event_id: String,
        #[arg(long, allow_hyphen_values = true)]
        utc_seconds: i64,
        #[arg(long)]
        hint_used: bool,
        #[arg(long)]
        revealed: bool,
        #[arg(long)]
        recognition: bool,
        #[arg(long, value_enum, default_value = "good")]
        rating: ReviewRating,
    },
}

#[derive(Clone, Copy, ValueEnum)]
enum ReviewRating {
    Again,
    Hard,
    Good,
    Easy,
}

fn parse_uuid(text: &str) -> Result<Uuid, String> {
    let id = Uuid::parse_str(text).map_err(|e| e.to_string())?;
    if id.is_nil() {
        return Err("package ID must be nonzero".into());
    }
    Ok(id)
}

fn read(file: &PathBuf, max: usize) -> Result<Vec<u8>, String> {
    if file.as_os_str() == "-" {
        return bounded_read(io::stdin().lock(), max);
    }
    let stream = fs::File::open(file).map_err(|error| format!("{}: {error}", file.display()))?;
    bounded_read(stream, max)
}

fn load(file: PathBuf) -> Result<Content, String> {
    let bytes = read(&file, MAX_PACKAGE)?;
    if bytes.starts_with(b"PK") || file.extension().is_some_and(|ext| ext == "smrpack") {
        return Ok(portable::unpack(&bytes)?.content);
    }
    portable::read_token(&bytes).map_err(|error| format!("{}: {error}", file.display()))
}

fn save_new(path: &PathBuf, bytes: &[u8]) -> Result<(), String> {
    use io::Write;
    let error = |e| format!("{}: {e}", path.display());
    // create_new avoids overwrites on both local and removable volumes.
    let mut file = fs::OpenOptions::new()
        .write(true)
        .create_new(true)
        .open(path)
        .map_err(error)?;
    let result = file.write_all(bytes).and_then(|()| file.sync_all());
    drop(file);
    if let Err(cause) = result {
        let _ = fs::remove_file(path);
        return Err(error(cause));
    }
    Ok(())
}

fn publish_new(path: &std::path::Path, bytes: &[u8]) -> Result<(), String> {
    let temp = path.with_file_name(format!(".smrutra-{}.tmp", Uuid::new_v4()));
    save_new(&temp, bytes)?;
    let linked = fs::hard_link(&temp, path).map_err(|e| format!(
        "could not publish {}: {e}. Choose an unused output on a local volume supporting hard links.",
        path.display()
    ));
    let _ = fs::remove_file(&temp);
    linked
}

const AUTHORING_EXPRESSIONS: &[&str] = &[
    "neutral",
    "greeting",
    "correct",
    "assisted",
    "try_again",
    "hint",
    "reflect",
    "celebrate",
    "face.skeptical",
    "face.surprised",
    "face.apologetic",
    "face.frustrated",
    "face.laughter",
    "face.worried",
    "face.determined",
    "gesture.shrug",
    "face.annoyed",
    "face.embarrassed",
    "dialogue.listen_attentive",
    "dialogue.explain",
    "relationship.teasing",
    "relationship.disagreement",
    "relationship.compliment",
    "face.relieved",
];

fn run(command: Command) -> Result<(), String> {
    match command {
        Command::AudioPack {
            directory,
            output,
            sources,
        } => {
            let sources = sources
                .iter()
                .map(|file| portable::read_token(&read(file, portable::MAX_CONTENT)?))
                .collect::<Result<Vec<_>, _>>()?;
            let manifest = read(&directory.join("clips.tsv"), 65536)?;
            let bytes = portable::audio_pack(
                &sources,
                std::str::from_utf8(&manifest).map_err(|_| "Invalid UTF8")?,
                |hash| read(&directory.join(format!("{hash}.mp3")), 72000),
            )?;
            save_new(&output, &bytes)?;
            println!("{} bytes", bytes.len());
        }
        Command::Author {
            file,
            output,
            catalog,
            save_catalog_to,
            preview,
        } => {
            let incoming = portable::read_token(&read(&file, portable::MAX_CONTENT)?)?;
            let baseline = catalog.clone().map(load).transpose()?;
            let duplicate_lemmas = incoming.duplicate_lemmas(baseline.as_ref());
            let unknown_expressions: std::collections::BTreeSet<_> = incoming
                .questions(false)
                .filter_map(|question| question.learning?.scene.as_ref())
                .flat_map(|scene| {
                    scene
                        .turns
                        .iter()
                        .map(move |turn| (&scene.id, &turn.expression))
                })
                .filter(|(_, expression)| !AUTHORING_EXPRESSIONS.contains(&expression.as_str()))
                .collect();
            let catalog_source = catalog.as_ref().map(|path| serde_json::json!({
                "path": path,
                "modified_unix_seconds": fs::metadata(path).and_then(|meta| meta.modified()).ok()
                    .and_then(|time| time.duration_since(std::time::UNIX_EPOCH).ok())
                    .map(|age| age.as_secs())
            }));
            let (merged, counts) = if let Some(existing) = baseline {
                existing.merge(incoming.clone())?
            } else {
                let added = incoming.questions(false).count();
                (
                    incoming.clone(),
                    smrutra_core::ImportCounts {
                        added,
                        ..Default::default()
                    },
                )
            };
            println!(
                "{}",
                serde_json::json!({
                    "schema_version": incoming.version(), "counts": counts,
                    "senses": incoming.questions(false).count(),
                    "scenes": incoming.questions(false).filter(|q| q.learning.is_some_and(|l| l.scene.is_some())).count(),
                    "exercises": incoming.questions(false).map(|q| q.learning.map_or(0, |l| l.exercises.len())).sum::<usize>(),
                    "duplicate_lemma_candidates": duplicate_lemmas,
                    "unknown_expression_fallbacks": unknown_expressions,
                    "catalog_snapshot": catalog_source,
                    "phone_imported": false
                })
            );
            if !preview {
                let id = Uuid::new_v4();
                let output =
                    output.unwrap_or_else(|| PathBuf::from(format!("smrutra-{id}.smrpack")));
                publish_new(&output, &portable::pack(&incoming, id)?)?;
                println!("Pack ready: {}", output.display());
                if let Some(path) = save_catalog_to {
                    let content = serde_json::to_vec_pretty(&merged).map_err(|e| e.to_string())?;
                    publish_new(&path, &content)?;
                    println!(
                        "Local snapshot: {} (phone import still pending)",
                        path.display()
                    );
                }
            }
        }
        Command::CatalogExtract { backup, output } => {
            let (manifest, backup) =
                portable::unpack_backup(&read(&backup, MAX_BACKUP + 16 * 1024)?)?;
            publish_new(
                &output,
                &serde_json::to_vec_pretty(&backup.content).map_err(|e| e.to_string())?,
            )?;
            eprintln!(
                "Catalog snapshot from backup {}. Review events were omitted.",
                manifest.package_id
            );
        }
        Command::AuthorContext { catalog, item_ids } => {
            let content = load(catalog)?;
            let selected = content.author_entries(&item_ids)?;
            let example = Content::from_json(include_str!(
                "../../../specs/fixtures/learning-demo-v2.json"
            ))?;
            let result = serde_json::json!({
                "schema_version": 2,
                "entry_selection": selected,
                "characters": {"lead_male": "Jake", "lead_female": "Rachel"},
                "expressions": AUTHORING_EXPRESSIONS,
                "example": example.author_entries(&["learning-item-0".to_owned()])?
            });
            println!(
                "{}",
                serde_json::to_string_pretty(&result).map_err(|e| e.to_string())?
            );
        }
        Command::Pack {
            file,
            output,
            package_id,
        } => {
            let content = portable::read_token(&read(&file, portable::MAX_CONTENT)?)?;
            let id = package_id.unwrap_or_else(Uuid::new_v4);
            let bytes = portable::pack(&content, id)?;
            save_new(&output, &bytes)?;
            println!(
                "{}",
                serde_json::json!({"package_id": id, "bytes": bytes.len()})
            );
        }
        Command::Unpack { file } => {
            let package = portable::unpack(&read(&file, MAX_PACKAGE)?)?;
            println!(
                "{}",
                serde_json::to_string_pretty(&package.content).map_err(|e| e.to_string())?
            );
        }
        Command::BackupInspect { file } => {
            let (manifest, backup) =
                portable::unpack_backup(&read(&file, MAX_BACKUP + 16 * 1024)?)?;
            println!(
                "{}",
                serde_json::json!({
                    "manifest": manifest,
                    "items": backup.content.questions(false).count(),
                    "events": backup.events.len(),
                    "backup_schema_version": backup.schema_version,
                    "decks": backup.decks.as_ref().map(|decks| &decks.definitions),
                })
            );
        }
        Command::Validate { file } => {
            let content = load(file)?;
            println!(
                "Valid content v{} ({} learning items)",
                content.version(),
                content.questions(false).count()
            );
        }
        Command::Inspect { file, hint } => {
            let content = load(file)?;
            let questions: Vec<_> = content.questions(hint).collect();
            println!(
                "{}",
                serde_json::to_string_pretty(&questions).map_err(|error| error.to_string())?
            );
        }
        Command::Review {
            file,
            item_id,
            answer,
            event_id,
            utc_seconds,
            hint_used,
            revealed,
            recognition,
            rating,
        } => {
            let content = load(file)?;
            let question = content
                .questions(false)
                .find(|question| question.item_id == item_id)
                .ok_or_else(|| format!("unknown item: {item_id}"))?;
            let event = review(
                &question,
                Attempt {
                    event_id: &event_id,
                    utc_seconds,
                    practice: if recognition {
                        Practice::Recognition
                    } else {
                        Practice::Recall
                    },
                    first_answer: &answer,
                    hint_used,
                    revealed_before_answer: revealed,
                    retries: 0,
                    duration_ms: None,
                    requested_rating: match rating {
                        ReviewRating::Again => Rating::Again,
                        ReviewRating::Hard => Rating::Hard,
                        ReviewRating::Good => Rating::Good,
                        ReviewRating::Easy => Rating::Easy,
                    },
                },
                None,
            )?;
            println!(
                "{}",
                serde_json::to_string_pretty(&event).map_err(|error| error.to_string())?
            );
        }
    }
    Ok(())
}

fn main() -> ExitCode {
    match run(Cli::parse().command) {
        Ok(()) => ExitCode::SUCCESS,
        Err(error) => {
            eprintln!(
                "{}",
                serde_json::json!({"error": "command_failed", "message": error})
            );
            ExitCode::FAILURE
        }
    }
}
