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
    /// Create a portable .smrpack from raw JSON or SMR1 (- reads stdin).
    Pack {
        file: PathBuf,
        output: PathBuf,
        #[arg(long, value_parser = parse_uuid)]
        package_id: Option<Uuid>,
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
    // A temporary sibling prevents a failed write from leaving a usable-looking package.
    let temp = path.with_extension(format!("{}.tmp", Uuid::new_v4()));
    let result = (|| -> io::Result<()> {
        use io::Write;
        let mut file = fs::OpenOptions::new()
            .write(true)
            .create_new(true)
            .open(&temp)?;
        file.write_all(bytes)?;
        file.sync_all()?;
        fs::hard_link(&temp, path)
    })();
    let _ = fs::remove_file(&temp);
    result.map_err(|e| format!("{}: {e}", path.display()))
}

fn run(command: Command) -> Result<(), String> {
    match command {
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
                })
            );
        }
        Command::Validate { file } => {
            let content = load(file)?;
            println!(
                "Valid content v1 ({} learning items)",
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
