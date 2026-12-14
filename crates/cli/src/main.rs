use std::{fs, path::PathBuf, process::ExitCode};

use clap::{Parser, Subcommand, ValueEnum};
use smrutra_core::{Attempt, Content, Practice, Rating, review};

#[derive(Parser)]
#[command(version, about = "Validate and try Smrutra meaning-first content")]
struct Cli {
    #[command(subcommand)]
    command: Command,
}

#[derive(Subcommand)]
enum Command {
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

fn load(file: PathBuf) -> Result<Content, String> {
    let json = fs::read_to_string(&file).map_err(|error| format!("{}: {error}", file.display()))?;
    Content::from_json(&json).map_err(|error| format!("{}: {error}", file.display()))
}

fn run(command: Command) -> Result<(), String> {
    match command {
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
            eprintln!("{error}");
            ExitCode::FAILURE
        }
    }
}
