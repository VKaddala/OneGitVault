use serde::{Deserialize, Serialize};
use std::collections::HashMap;

pub const DAILY_GOAL: u32 = 5;

#[derive(Debug, Clone, Serialize, Deserialize)]
pub struct BuilderRankInfo {
    pub title: String,
    pub min_score: u32,
    pub next_title: Option<String>,
    pub next_target: Option<u32>,
}

#[derive(Debug, Clone, Serialize, Deserialize, Default)]
#[serde(default)]
pub struct DailyHabitState {
    pub streak_days: u32,
    pub best_streak: u32,
    pub last_goal_completed_date: String,
    pub last_active_date: String,
    pub today_date: String,
    pub today_reviewed_keys: Vec<String>,
    pub total_reviewed: u32,
    pub total_saved: u32,
    pub total_cowatched: u32,
    pub lang_counts: HashMap<String, u32>,
}

#[derive(Debug, Clone, Serialize, Deserialize)]
pub struct DevDnaSnapshot {
    pub streak_days: u32,
    pub best_streak: u32,
    pub today_count: u32,
    pub daily_goal: u32,
    pub daily_completed: bool,
    pub total_reviewed: u32,
    pub total_saved: u32,
    pub total_cowatched: u32,
    pub rank: BuilderRankInfo,
    pub progress_pct: u32,
    pub top_languages: Vec<String>,
    pub persona_headline: String,
    pub share_text: String,
}

#[derive(Debug, Clone, Serialize, Deserialize)]
pub struct HabitUpdateResult {
    pub state: DailyHabitState,
    pub snapshot: DevDnaSnapshot,
    pub completed_just_now: bool,
}

fn ranks() -> Vec<BuilderRankInfo> {
    vec![
        BuilderRankInfo {
            title: "Repo Scout".to_string(),
            min_score: 0,
            next_title: Some("Stack Tinkerer".to_string()),
            next_target: Some(5),
        },
        BuilderRankInfo {
            title: "Stack Tinkerer".to_string(),
            min_score: 5,
            next_title: Some("Open Source Navigator".to_string()),
            next_target: Some(20),
        },
        BuilderRankInfo {
            title: "Open Source Navigator".to_string(),
            min_score: 20,
            next_title: Some("System Architect".to_string()),
            next_target: Some(50),
        },
        BuilderRankInfo {
            title: "System Architect".to_string(),
            min_score: 50,
            next_title: Some("Vault Legend".to_string()),
            next_target: Some(120),
        },
        BuilderRankInfo {
            title: "Vault Legend".to_string(),
            min_score: 120,
            next_title: None,
            next_target: None,
        },
    ]
}

fn compute_rank(score: u32) -> (BuilderRankInfo, u32) {
    let all = ranks();
    let mut active = all[0].clone();
    for r in all {
        if score >= r.min_score {
            active = r;
        }
    }
    let Some(next_target) = active.next_target else {
        return (active, 100);
    };
    let span = next_target.saturating_sub(active.min_score).max(1);
    let progress = score.saturating_sub(active.min_score);
    let pct = ((progress * 100) / span).min(100);
    (active, pct)
}

pub fn rollover_if_needed(state: &mut DailyHabitState, today: &str, yesterday: &str) {
    if state.today_date == today {
        return;
    }
    let keep_streak =
        state.last_goal_completed_date == today || state.last_goal_completed_date == yesterday;
    state.today_date = today.to_string();
    state.today_reviewed_keys.clear();
    if !keep_streak {
        state.streak_days = 0;
    }
}

pub fn build_snapshot(state: &DailyHabitState) -> DevDnaSnapshot {
    let mut langs: Vec<(&String, &u32)> = state.lang_counts.iter().collect();
    langs.sort_by(|a, b| b.1.cmp(a.1).then_with(|| a.0.cmp(b.0)));
    let top_languages: Vec<String> = langs.into_iter().take(3).map(|(k, _)| k.clone()).collect();

    let score = state.total_reviewed + state.total_saved * 2 + state.total_cowatched * 3;
    let (rank, progress_pct) = compute_rank(score);
    let persona_headline = match top_languages.len() {
        0 => "Open-Source Explorer".to_string(),
        1 => format!("{} Explorer", top_languages[0]),
        _ => format!("{} & {} Builder", top_languages[0], top_languages[1]),
    };

    let today_count = (state.today_reviewed_keys.len() as u32).min(DAILY_GOAL);
    let stack = if top_languages.is_empty() {
        "Open Source".to_string()
    } else {
        top_languages.join(" · ")
    };
    let share_text = format!(
        "My OneGitVault Dev DNA — {} ({})\nDaily Streak: {}d (Best: {}d)\nReviewed: {} repos | Vaulted: {} | Co-Watched: {}\nTop Stack: {}\nDiscover & collaborate on Android APKs & AI repos with OneGitVault!",
        rank.title,
        persona_headline,
        state.streak_days,
        state.best_streak,
        state.total_reviewed,
        state.total_saved,
        state.total_cowatched,
        stack
    );

    DevDnaSnapshot {
        streak_days: state.streak_days,
        best_streak: state.best_streak,
        today_count,
        daily_goal: DAILY_GOAL,
        daily_completed: state.today_reviewed_keys.len() as u32 >= DAILY_GOAL,
        total_reviewed: state.total_reviewed,
        total_saved: state.total_saved,
        total_cowatched: state.total_cowatched,
        rank,
        progress_pct,
        top_languages,
        persona_headline,
        share_text,
    }
}

pub fn record_engagement(
    mut state: DailyHabitState,
    repo_full_name: &str,
    language: Option<&str>,
    kind: &str,
    today: &str,
    yesterday: &str,
) -> HabitUpdateResult {
    rollover_if_needed(&mut state, today, yesterday);

    let key = repo_full_name.trim().to_lowercase();
    if !key.is_empty() && !state.today_reviewed_keys.iter().any(|k| k == &key) {
        state.today_reviewed_keys.push(key);
        state.total_reviewed += 1;
    }

    match kind {
        "save" => state.total_saved += 1,
        "cowatch" => state.total_cowatched += 1,
        _ => {}
    }

    if let Some(lang) = language {
        let trimmed = lang.trim();
        if !trimmed.is_empty() {
            let weight = if kind == "view" { 1 } else { 2 };
            *state.lang_counts.entry(trimmed.to_string()).or_insert(0) += weight;
        }
    }

    state.last_active_date = today.to_string();

    let mut completed_just_now = false;
    if state.today_reviewed_keys.len() as u32 >= DAILY_GOAL && state.last_goal_completed_date != today
    {
        state.streak_days = if state.last_goal_completed_date == yesterday {
            state.streak_days + 1
        } else {
            1
        };
        state.best_streak = state.best_streak.max(state.streak_days);
        state.last_goal_completed_date = today.to_string();
        completed_just_now = true;
    }

    let snapshot = build_snapshot(&state);
    HabitUpdateResult {
        state,
        snapshot,
        completed_just_now,
    }
}
