use crate::github_client::{gist_request_json, github_get_text, sanitize_token};
use crate::models::{RepoLicense, RepoOwner, Repository};
use serde::{Deserialize, Serialize};
use std::collections::HashMap;
use std::sync::atomic::{AtomicU64, Ordering};
use std::time::{SystemTime, UNIX_EPOCH};

pub const SHARED_ROOM_GIST_FILENAME: &str = "onegitvault-shared-room.json";
const ROOM_SCHEMA: &str = "onegitvault-shared-room/v1";
static PIN_COUNTER: AtomicU64 = AtomicU64::new(1);

fn default_true() -> bool {
    true
}

#[derive(Debug, Clone, Serialize, Deserialize, Default)]
#[serde(default)]
pub struct SharedRoomRepoItem {
    pub repo: Repository,
    pub added_by: String,
    pub added_at: String,
    pub note: Option<String>,
    pub reaction: Option<String>,
}

#[derive(Debug, Clone, Serialize, Deserialize, Default)]
#[serde(default)]
pub struct SharedRoomPartner {
    pub gist_id: String,
    pub label: String,
    pub items: Vec<SharedRoomRepoItem>,
    pub last_synced_at: Option<String>,
}

#[derive(Debug, Clone, Serialize, Deserialize, Default)]
#[serde(default)]
pub struct SharedRoomPartnerRef {
    #[serde(alias = "gistId")]
    pub gist_id: String,
    pub label: String,
}

#[derive(Debug, Clone, Serialize, Deserialize)]
pub struct SharedRoomPayload {
    pub schema: String,
    pub room_name: String,
    pub owner_login: String,
    pub updated_at: String,
    pub items: Vec<SharedRoomRepoItem>,
    pub partner_gist_id: Option<String>,
    pub partner_label: Option<String>,
    #[serde(default)]
    pub partners: Vec<SharedRoomPartnerRef>,
    #[serde(default)]
    pub room_pin: Option<String>,
    #[serde(default = "default_true")]
    pub public_pin: bool,
}

#[derive(Debug, Clone, Serialize, Deserialize, Default)]
#[serde(default)]
pub struct SharedVaultRoom {
    pub id: String,
    pub room_name: String,
    pub my_gist_id: Option<String>,
    pub my_label: String,
    pub my_items: Vec<SharedRoomRepoItem>,
    pub friend_gist_id: Option<String>,
    pub friend_label: String,
    pub friend_items: Vec<SharedRoomRepoItem>,
    pub partners: Vec<SharedRoomPartner>,
    pub last_synced_at: Option<String>,
    pub created_at: String,
    pub room_pin: Option<String>,
    #[serde(default = "default_true")]
    pub public_pin: bool,
}

#[derive(Debug, Clone, Serialize, Deserialize)]
pub struct MergedSharedRepo {
    pub key: String,
    pub repo: Repository,
    pub in_mine: bool,
    pub in_friend: bool,
    pub status: String,
    pub my_item: Option<SharedRoomRepoItem>,
    pub friend_item: Option<SharedRoomRepoItem>,
    pub partner_items: Vec<SharedRoomRepoItem>,
    pub contributor_labels: Vec<String>,
    pub contributor_count: usize,
    pub latest_added_at: String,
}

#[derive(Debug, Clone, Serialize, Deserialize)]
pub struct SharedSyncResult {
    pub ok: bool,
    pub room: SharedVaultRoom,
    pub message: String,
    pub share_code: Option<String>,
    pub warning: Option<String>,
}

fn is_valid_gist_id(s: &str) -> bool {
    let len = s.len();
    (20..=64).contains(&len) && s.chars().all(|c| c.is_ascii_alphanumeric())
}

pub fn parse_shared_room_code(raw: &str) -> Option<String> {
    let trimmed = raw.trim();
    if trimmed.is_empty() {
        return None;
    }
    let without_prefix = if let Some(rest) = trimmed.strip_prefix("ogv-room:") {
        // Handle ogv-room:v1:<id>
        rest.split_once(':')
            .map(|(_, id)| id.trim())
            .unwrap_or(trimmed)
    } else if let Some(rest) = trimmed
        .strip_prefix("ogv://room/")
        .or_else(|| trimmed.strip_prefix("OGV://room/"))
    {
        rest.trim_end_matches('/').trim()
    } else {
        trimmed
    };
    if is_valid_gist_id(without_prefix) {
        return Some(without_prefix.to_string());
    }
    if let Ok(parsed) = url::Url::parse(without_prefix) {
        let host = parsed.host_str().unwrap_or("").to_lowercase();
        if host != "gist.github.com" && host != "api.github.com" && host != "onegitvault.app" {
            return None;
        }
        let seg = parsed.path_segments()?.rfind(|s| !s.is_empty())?;
        if is_valid_gist_id(seg) {
            return Some(seg.to_string());
        }
    }
    None
}

pub fn format_shared_room_code(gist_id: &str) -> String {
    format!("ogv-room:v1:{gist_id}")
}

pub fn generate_random_room_pin() -> String {
    let nanos = SystemTime::now()
        .duration_since(UNIX_EPOCH)
        .map(|d| d.as_nanos() as u64)
        .unwrap_or(482_915);
    let seq = PIN_COUNTER.fetch_add(1, Ordering::Relaxed);
    let mixed = nanos ^ seq.wrapping_mul(6364136223846793005);
    let pin_num = 100_000 + (mixed % 900_000);
    format!("{pin_num:06}")
}

pub fn normalize_room_pin(raw: &str) -> Option<String> {
    let digits = raw.trim().trim_start_matches('#').trim();
    if (4..=10).contains(&digits.len()) && digits.bytes().all(|b| b.is_ascii_digit()) {
        Some(digits.to_string())
    } else {
        None
    }
}

pub fn parse_user_pin_input(raw: &str) -> Option<(Option<String>, String)> {
    let trimmed = raw.trim();
    if trimmed.is_empty() {
        return None;
    }
    if let Some(pin) = normalize_room_pin(trimmed) {
        return Some((None, pin));
    }
    if let Some((left, right)) = trimmed.split_once('#') {
        let user = left.trim().trim_start_matches('@').trim();
        let pin = normalize_room_pin(right)?;
        if !user.is_empty() && !user.contains(' ') && user.len() <= 39 {
            return Some((Some(user.to_string()), pin));
        }
    }
    let parts: Vec<&str> = trimmed.split_whitespace().collect();
    if parts.len() == 2 {
        let user = parts[0].trim_start_matches('@').trim();
        let pin = normalize_room_pin(parts[1])?;
        if !user.is_empty() && user.len() <= 39 {
            return Some((Some(user.to_string()), pin));
        }
    }
    None
}

fn extract_pin_from_description(desc: &str) -> Option<String> {
    let marker = "[OGV-PIN:";
    let idx = desc.find(marker)?;
    let rest = &desc[idx + marker.len()..];
    let end = rest.find(']')?;
    normalize_room_pin(&rest[..end])
}

fn gist_matches_room_pin(g: &serde_json::Value, pin: &str, token: &str) -> Option<String> {
    let id = g.get("id").and_then(|v| v.as_str())?;
    let desc = g.get("description").and_then(|v| v.as_str()).unwrap_or("");
    let has_room_file = g
        .get("files")
        .and_then(|f| f.as_object())
        .map(|obj| obj.contains_key(SHARED_ROOM_GIST_FILENAME))
        .unwrap_or(false);
    if extract_pin_from_description(desc).as_deref() == Some(pin) && has_room_file {
        return Some(id.to_string());
    }
    if has_room_file {
        if let Ok(payload) = pull_gist_room_payload(id, token) {
            if payload.room_pin.as_deref() == Some(pin) {
                return Some(id.to_string());
            }
        }
    }
    None
}

fn search_public_gist_by_pin(pin: &str, token: &str) -> Option<String> {
    let url = format!("https://gist.github.com/search?q=%22OGV-PIN%3A{pin}%22");
    let (status, html) = github_get_text(&url, "", "text/html").ok()?;
    if !(200..300).contains(&status) {
        return None;
    }
    let mut candidates = Vec::new();
    let mut cursor = html.as_str();
    while let Some(pos) = cursor.find("href=\"/") {
        let rest = &cursor[pos + 7..];
        let Some(end) = rest.find('"') else {
            break;
        };
        let path = &rest[..end];
        let segs: Vec<&str> = path.split('/').filter(|s| !s.is_empty()).collect();
        if segs.len() == 2 && is_valid_gist_id(segs[1]) && !candidates.contains(&segs[1].to_string()) {
            candidates.push(segs[1].to_string());
            if candidates.len() >= 4 {
                break;
            }
        }
        cursor = &rest[end..];
    }
    for gid in candidates {
        if let Ok(payload) = pull_gist_room_payload(&gid, token) {
            if payload.room_pin.as_deref() == Some(pin) {
                return Some(gid);
            }
        }
    }
    None
}

pub fn resolve_room_input_to_gist_id(raw: &str, token: &str) -> Result<String, String> {
    if let Some(gid) = parse_shared_room_code(raw) {
        return Ok(gid);
    }
    let clean = sanitize_token(token);
    if let Some((maybe_user, pin)) = parse_user_pin_input(raw) {
        if let Some(username) = maybe_user {
            let url = format!(
                "https://api.github.com/users/{}/gists?per_page=30",
                crate::github_client::encode_q(&username)
            );
            let (status, val) = gist_request_json("GET", &url, None, &clean)?;
            if (200..300).contains(&status) {
                if let Some(arr) = val.as_array() {
                    for g in arr.iter().take(20) {
                        if let Some(gid) = gist_matches_room_pin(g, &pin, &clean) {
                            return Ok(gid);
                        }
                    }
                }
            }
            return Err(format!(
                "Room #{pin} was not found in @{username}'s public Gists. Confirm Public Room Number is enabled or paste the full room code."
            ));
        }

        // Pure numeric PIN: check signed-in user's own gists first, then GitHub public Gist search
        if !clean.is_empty() {
            if let Ok((status, val)) = gist_request_json("GET", "https://api.github.com/gists?per_page=30", None, &clean) {
                if (200..300).contains(&status) {
                    if let Some(arr) = val.as_array() {
                        for g in arr.iter().take(20) {
                            if let Some(gid) = gist_matches_room_pin(g, &pin, &clean) {
                                return Ok(gid);
                            }
                        }
                    }
                }
            }
        }
        if let Some(gid) = search_public_gist_by_pin(&pin, &clean) {
            return Ok(gid);
        }
        return Err(format!(
            "Room #{pin} wasn't found via quick PIN lookup yet. Enter @friend#{pin} or paste their room code."
        ));
    }

    Err("Invalid Room PIN or code. Enter 6-digit PIN (e.g. 482915), @friend#482915, or room code.".into())
}

pub fn parse_all_room_codes_from_text(text: &str) -> Vec<String> {
    let mut out = Vec::new();
    for raw_tok in text.split(|c: char| c.is_whitespace() || matches!(c, ',' | ';' | ')' | '(' | '"' | '\'' | '<' | '>')) {
        let cleaned = raw_tok.trim_matches(|c: char| !c.is_ascii_alphanumeric() && c != ':' && c != '/' && c != '-' && c != '.');
        if cleaned.is_empty() {
            continue;
        }
        if let Some(id) = parse_shared_room_code(cleaned) {
            if !out.contains(&id) {
                out.push(id);
            }
        }
    }
    out
}

fn announce_join_via_gist_comment(host_gist_id: &str, my_gist_id: &str, my_label: &str, token: &str) {
    let clean = sanitize_token(token);
    if clean.is_empty() || host_gist_id.is_empty() || my_gist_id.is_empty() || host_gist_id == my_gist_id {
        return;
    }
    let comments_url = format!("https://api.github.com/gists/{host_gist_id}/comments?per_page=30");
    if let Ok((status, val)) = gist_request_json("GET", &comments_url, None, &clean) {
        if (200..300).contains(&status) {
            if let Some(arr) = val.as_array() {
                let already_present = arr.iter().any(|c| {
                    c.get("body")
                        .and_then(|b| b.as_str())
                        .map(|b| b.contains(my_gist_id))
                        .unwrap_or(false)
                });
                if already_present {
                    return;
                }
            }
        }
    }
    let handle = if my_label.trim().is_empty() || my_label == "You" {
        "friend".to_string()
    } else {
        my_label.trim().trim_start_matches('@').to_string()
    };
    let comment_body = serde_json::json!({
        "body": format!("OneGitVault Co-Watch joined (@{handle}): ogv-room:v1:{my_gist_id}")
    });
    let post_url = format!("https://api.github.com/gists/{host_gist_id}/comments");
    let _ = gist_request_json("POST", &post_url, Some(&comment_body), &clean);
}

fn discover_comment_partners(my_gist_id: &str, token: &str) -> Vec<(String, String)> {
    let clean = sanitize_token(token);
    if my_gist_id.trim().is_empty() {
        return Vec::new();
    }
    let comments_url = format!("https://api.github.com/gists/{my_gist_id}/comments?per_page=50");
    let Ok((status, val)) = gist_request_json("GET", &comments_url, None, &clean) else {
        return Vec::new();
    };
    if !(200..300).contains(&status) {
        return Vec::new();
    }
    let Some(arr) = val.as_array() else {
        return Vec::new();
    };
    let mut found = Vec::new();
    for c in arr {
        let body = c.get("body").and_then(|v| v.as_str()).unwrap_or("");
        let author = c
            .get("user")
            .and_then(|u| u.get("login"))
            .and_then(|l| l.as_str())
            .unwrap_or("Friend")
            .to_string();
        for gid in parse_all_room_codes_from_text(body) {
            if gid != my_gist_id && !found.iter().any(|(existing, _)| existing == &gid) {
                found.push((gid, author.clone()));
            }
        }
    }
    found
}

fn is_valid_slug_part(s: &str) -> bool {
    !s.is_empty()
        && s.len() <= 100
        && !s.contains("..")
        && s.chars()
            .all(|c| c.is_ascii_alphanumeric() || matches!(c, '_' | '.' | '-'))
}

pub fn parse_repo_full_name(raw: &str) -> Option<String> {
    let mut candidate = raw.trim().trim_end_matches(".git").trim().to_string();
    if candidate.is_empty() {
        return None;
    }
    if candidate.to_lowercase().starts_with("http://")
        || candidate.to_lowercase().starts_with("https://")
    {
        let parsed = url::Url::parse(&candidate).ok()?;
        if parsed.host_str()?.to_lowercase() != "github.com" {
            return None;
        }
        let parts: Vec<&str> = parsed.path_segments()?.filter(|s| !s.is_empty()).collect();
        if parts.len() < 2 {
            return None;
        }
        candidate = format!("{}/{}", parts[0], parts[1]);
    }
    let (owner_raw, name_raw) = candidate.split_once('/')?;
    let owner = owner_raw.trim();
    let name = name_raw.trim();
    if name.contains('/') || !is_valid_slug_part(owner) || !is_valid_slug_part(name) {
        return None;
    }
    Some(format!("{owner}/{name}"))
}

fn stable_positive_id(raw_id: u64, full_name: &str) -> u64 {
    if raw_id > 0 {
        return raw_id;
    }
    let mut hash: u32 = 2_166_136_261;
    for b in full_name.as_bytes() {
        hash ^= *b as u32;
        hash = hash.wrapping_mul(16_777_619);
    }
    (hash as u64).max(1)
}

fn sanitize_safe_url(raw: &str, fallback: &str) -> String {
    let trimmed = raw.trim();
    if let Ok(parsed) = url::Url::parse(trimmed) {
        if parsed.scheme() == "https" || parsed.scheme() == "http" {
            return parsed.to_string();
        }
    }
    fallback.to_string()
}

pub fn sanitize_shared_repo(raw: Repository) -> Option<Repository> {
    let full_name = parse_repo_full_name(&raw.full_name)?;
    let (fallback_owner, fallback_name) = full_name.split_once('/')?;
    let name = if raw.name.trim().is_empty() {
        fallback_name.to_string()
    } else {
        raw.name.trim().to_string()
    };
    let owner_login = if raw.owner.login.trim().is_empty() {
        fallback_owner.to_string()
    } else {
        raw.owner.login.trim().to_string()
    };
    let default_now = "2026-11-30T12:00:00Z".to_string();
    let has_apks = raw.has_apks
        || raw
            .topics
            .iter()
            .any(|t| t.to_lowercase().contains("android") || t.to_lowercase().contains("apk"));

    Some(Repository {
        id: stable_positive_id(raw.id, &full_name),
        name,
        full_name: full_name.clone(),
        description: raw
            .description
            .map(|d| d.chars().take(500).collect::<String>()),
        html_url: sanitize_safe_url(&raw.html_url, &format!("https://github.com/{full_name}")),
        stargazers_count: raw.stargazers_count,
        forks_count: raw.forks_count,
        open_issues_count: raw.open_issues_count,
        watchers_count: raw.watchers_count.max(raw.stargazers_count),
        language: raw.language,
        topics: raw.topics.into_iter().take(20).collect(),
        updated_at: if raw.updated_at.is_empty() {
            default_now.clone()
        } else {
            raw.updated_at
        },
        created_at: if raw.created_at.is_empty() {
            default_now.clone()
        } else {
            raw.created_at
        },
        pushed_at: if raw.pushed_at.is_empty() {
            default_now
        } else {
            raw.pushed_at
        },
        clone_url: sanitize_safe_url(
            &raw.clone_url,
            &format!("https://github.com/{full_name}.git"),
        ),
        default_branch: if raw.default_branch.trim().is_empty() {
            "main".into()
        } else {
            raw.default_branch.trim().to_string()
        },
        owner: RepoOwner {
            login: owner_login.clone(),
            avatar_url: sanitize_safe_url(
                &raw.owner.avatar_url,
                &format!("https://github.com/{owner_login}.png?size=80"),
            ),
            html_url: sanitize_safe_url(
                &raw.owner.html_url,
                &format!("https://github.com/{owner_login}"),
            ),
        },
        license: raw.license.map(|l| RepoLicense {
            key: l.key,
            name: l.name,
            spdx_id: if l.spdx_id.is_empty() {
                "OSS".into()
            } else {
                l.spdx_id
            },
        }),
        has_apks,
        apk_count: raw.apk_count,
        latest_release: raw.latest_release,
    })
}

pub fn merge_shared_room_items(room: &SharedVaultRoom) -> Vec<MergedSharedRepo> {
    let mut map: HashMap<String, MergedSharedRepo> = HashMap::new();
    let my_name = if room.my_label.trim().is_empty() {
        "You".to_string()
    } else {
        room.my_label.trim().to_string()
    };

    for item in &room.my_items {
        let key = item.repo.full_name.to_lowercase();
        map.insert(
            key.clone(),
            MergedSharedRepo {
                key,
                repo: item.repo.clone(),
                in_mine: true,
                in_friend: false,
                status: "mine".into(),
                my_item: Some(item.clone()),
                friend_item: None,
                partner_items: Vec::new(),
                contributor_labels: vec![my_name.clone()],
                contributor_count: 1,
                latest_added_at: item.added_at.clone(),
            },
        );
    }

    // Gather all partner streams cleanly (multi-friend `partners` + backward-compatible legacy `friend_*`)
    let mut partner_streams: Vec<(String, &[SharedRoomRepoItem])> = Vec::new();
    for p in &room.partners {
        let lbl = if p.label.trim().is_empty() {
            "Friend".to_string()
        } else {
            p.label.trim().to_string()
        };
        partner_streams.push((lbl, p.items.as_slice()));
    }
    let has_legacy_in_partners = room
        .friend_gist_id
        .as_deref()
        .map(|fg| room.partners.iter().any(|p| p.gist_id == fg))
        .unwrap_or(false);
    if !has_legacy_in_partners && (!room.friend_items.is_empty() || room.friend_gist_id.is_some()) {
        let lbl = if room.friend_label.trim().is_empty() {
            "Friend".to_string()
        } else {
            room.friend_label.trim().to_string()
        };
        partner_streams.push((lbl, room.friend_items.as_slice()));
    }

    for (partner_lbl, p_items) in partner_streams {
        for raw_item in p_items {
            let mut item = raw_item.clone();
            if item.added_by.trim().is_empty() || item.added_by == "Friend" {
                item.added_by = partner_lbl.clone();
            }
            let author_label = item.added_by.clone();
            let key = item.repo.full_name.to_lowercase();
            if let Some(existing) = map.get_mut(&key) {
                if item.repo.stargazers_count > existing.repo.stargazers_count {
                    existing.repo = item.repo.clone();
                }
                if item.added_at > existing.latest_added_at {
                    existing.latest_added_at = item.added_at.clone();
                }
                existing.in_friend = true;
                if existing.friend_item.is_none() {
                    existing.friend_item = Some(item.clone());
                }
                existing.partner_items.push(item);
                if !existing.contributor_labels.contains(&author_label) {
                    existing.contributor_labels.push(author_label);
                }
                existing.contributor_count = existing.contributor_labels.len();
                existing.status = if existing.in_mine || existing.contributor_count >= 2 {
                    "both".into()
                } else {
                    "friend".into()
                };
            } else {
                map.insert(
                    key.clone(),
                    MergedSharedRepo {
                        key,
                        repo: item.repo.clone(),
                        in_mine: false,
                        in_friend: true,
                        status: "friend".into(),
                        my_item: None,
                        friend_item: Some(item.clone()),
                        partner_items: vec![item],
                        contributor_labels: vec![author_label],
                        contributor_count: 1,
                        latest_added_at: raw_item.added_at.clone(),
                    },
                );
            }
        }
    }

    let mut list: Vec<MergedSharedRepo> = map.into_values().collect();
    list.sort_by(|a, b| b.latest_added_at.cmp(&a.latest_added_at));
    list
}

fn sanitize_items(raw: Vec<SharedRoomRepoItem>, fallback_author: &str) -> Vec<SharedRoomRepoItem> {
    let mut seen: HashMap<String, SharedRoomRepoItem> = HashMap::new();
    for item in raw {
        if let Some(repo) = sanitize_shared_repo(item.repo) {
            let key = repo.full_name.to_lowercase();
            seen.insert(
                key,
                SharedRoomRepoItem {
                    repo,
                    added_by: if item.added_by.trim().is_empty() {
                        fallback_author.into()
                    } else {
                        item.added_by.chars().take(60).collect()
                    },
                    added_at: if item.added_at.is_empty() {
                        "2026-11-30T12:00:00Z".into()
                    } else {
                        item.added_at
                    },
                    note: item
                        .note
                        .map(|n| n.trim().chars().take(240).collect::<String>())
                        .filter(|n| !n.is_empty()),
                    reaction: item
                        .reaction
                        .map(|r| r.trim().chars().take(24).collect::<String>())
                        .filter(|r| !r.is_empty()),
                },
            );
        }
    }
    seen.into_values().take(150).collect()
}

pub fn pull_gist_room_payload(gist_id: &str, token: &str) -> Result<SharedRoomPayload, String> {
    let clean_id = parse_shared_room_code(gist_id)
        .ok_or_else(|| "Invalid Shared Room code or Gist ID.".to_string())?;
    let (status, val) = gist_request_json(
        "GET",
        &format!("https://api.github.com/gists/{clean_id}"),
        None,
        token,
    )?;
    if status == 404 {
        return Err(
            "Shared Room Gist not found. Make sure your friend shared their live room code."
                .into(),
        );
    }
    if !(200..300).contains(&status) {
        return Err(format!("Could not fetch friend's Gist (HTTP {status})."));
    }

    let files = val
        .get("files")
        .and_then(|f| f.as_object())
        .ok_or_else(|| "Gist does not contain a OneGitVault Shared Room file.".to_string())?;
    let file_obj = files
        .get(SHARED_ROOM_GIST_FILENAME)
        .or_else(|| files.values().next())
        .ok_or_else(|| "Shared Room JSON file missing in Gist.".to_string())?;
    let content_str = file_obj
        .get("content")
        .and_then(|c| c.as_str())
        .ok_or_else(|| "Empty Shared Room Gist content.".to_string())?;

    let owner_login = val
        .get("owner")
        .and_then(|o| o.get("login"))
        .and_then(|l| l.as_str())
        .unwrap_or("Friend")
        .to_string();

    let parsed: serde_json::Value = serde_json::from_str(content_str)
        .map_err(|_| "Shared Room JSON in Gist is malformed.".to_string())?;
    let raw_items: Vec<SharedRoomRepoItem> = parsed
        .get("items")
        .cloned()
        .and_then(|v| serde_json::from_value(v).ok())
        .unwrap_or_default();

    let room_name = parsed
        .get("room_name")
        .or_else(|| parsed.get("roomName"))
        .and_then(|v| v.as_str())
        .map(|s| s.trim().chars().take(60).collect::<String>())
        .filter(|s| !s.is_empty())
        .unwrap_or_else(|| "Shared Watch Room".into());
    let payload_owner = parsed
        .get("owner_login")
        .or_else(|| parsed.get("ownerLogin"))
        .and_then(|v| v.as_str())
        .map(|s| s.trim().to_string())
        .filter(|s| !s.is_empty())
        .unwrap_or(owner_login);
    let updated_at = parsed
        .get("updated_at")
        .or_else(|| parsed.get("updatedAt"))
        .and_then(|v| v.as_str())
        .unwrap_or("2026-11-30T12:00:00Z")
        .to_string();

    let partner_gist_id = parsed
        .get("partner_gist_id")
        .or_else(|| parsed.get("partnerGistId"))
        .and_then(|v| v.as_str())
        .and_then(parse_shared_room_code);
    let partner_label = parsed
        .get("partner_label")
        .or_else(|| parsed.get("partnerLabel"))
        .and_then(|v| v.as_str())
        .map(|s| s.to_string());
    let parsed_partners: Vec<SharedRoomPartnerRef> = parsed
        .get("partners")
        .and_then(|v| v.as_array())
        .map(|arr| {
            arr.iter()
                .filter_map(|p| {
                    let raw_gid = p
                        .get("gistId")
                        .or_else(|| p.get("gist_id"))
                        .and_then(|v| v.as_str())
                        .and_then(parse_shared_room_code)?;
                    let lbl = p
                        .get("label")
                        .and_then(|v| v.as_str())
                        .unwrap_or("Friend")
                        .trim()
                        .to_string();
                    Some(SharedRoomPartnerRef {
                        gist_id: raw_gid,
                        label: if lbl.is_empty() { "Friend".into() } else { lbl },
                    })
                })
                .collect()
        })
        .unwrap_or_default();

    let desc_pin = val
        .get("description")
        .and_then(|v| v.as_str())
        .and_then(extract_pin_from_description);
    let room_pin = parsed
        .get("roomPin")
        .or_else(|| parsed.get("room_pin"))
        .and_then(|v| v.as_str())
        .and_then(normalize_room_pin)
        .or(desc_pin);
    let public_pin = parsed
        .get("publicPin")
        .or_else(|| parsed.get("public_pin"))
        .and_then(|v| v.as_bool())
        .or_else(|| val.get("public").and_then(|v| v.as_bool()))
        .unwrap_or(true);

    Ok(SharedRoomPayload {
        schema: ROOM_SCHEMA.into(),
        room_name,
        owner_login: payload_owner.clone(),
        updated_at,
        items: sanitize_items(raw_items, &payload_owner),
        partner_gist_id,
        partner_label,
        partners: parsed_partners,
        room_pin,
        public_pin,
    })
}

pub fn push_my_room_half(
    mut room: SharedVaultRoom,
    token: &str,
    now_iso: &str,
) -> SharedSyncResult {
    let clean = sanitize_token(token);
    if clean.is_empty() {
        return SharedSyncResult {
            ok: false,
            room,
            message: "Connect your GitHub account first to publish your Shared Room code.".into(),
            share_code: None,
            warning: Some("Sign in required for Shared Room creation.".into()),
        };
    }

    if room.my_label.trim().is_empty() || room.my_label == "You" {
        if let Some(profile) = crate::github_client::fetch_authenticated_user(&clean) {
            room.my_label = profile.login;
        }
    }

    let pin = room
        .room_pin
        .as_deref()
        .and_then(normalize_room_pin)
        .unwrap_or_else(generate_random_room_pin);
    room.room_pin = Some(pin.clone());

    // Write camelCase + snake_case compatible payload so Desktop/PWA & Native interoperate 100%!
    let partner_refs: Vec<serde_json::Value> = room
        .partners
        .iter()
        .map(|p| serde_json::json!({ "gistId": p.gist_id, "label": p.label }))
        .collect();
    let payload_json = serde_json::json!({
        "schema": ROOM_SCHEMA,
        "roomName": room.room_name,
        "ownerLogin": room.my_label,
        "roomPin": pin,
        "publicPin": room.public_pin,
        "updatedAt": now_iso,
        "items": room.my_items.iter().map(|it| serde_json::json!({
            "repo": it.repo,
            "addedBy": it.added_by,
            "addedAt": it.added_at,
            "note": it.note,
            "reaction": it.reaction,
        })).collect::<Vec<_>>(),
        "partnerGistId": room.friend_gist_id,
        "partnerLabel": room.friend_label,
        "partners": partner_refs,
    });
    let file_content = serde_json::to_string_pretty(&payload_json).unwrap_or_default();
    let description = format!("Shared Watch Room — {} [OGV-PIN:{pin}] (OGV-Collab)", room.room_name);

    let patch_body = serde_json::json!({
        "description": description,
        "files": {
            SHARED_ROOM_GIST_FILENAME: {
                "content": file_content
            }
        }
    });
    let body = serde_json::json!({
        "description": description,
        "public": room.public_pin,
        "files": {
            SHARED_ROOM_GIST_FILENAME: {
                "content": file_content
            }
        }
    });

    if let Some(existing_id) = room.my_gist_id.clone() {
        match gist_request_json(
            "PATCH",
            &format!("https://api.github.com/gists/{existing_id}"),
            Some(&patch_body),
            &clean,
        ) {
            Ok((status, _)) if (200..300).contains(&status) => {
                room.last_synced_at = Some(now_iso.into());
                for host_id in room
                    .partners
                    .iter()
                    .map(|p| p.gist_id.as_str())
                    .chain(room.friend_gist_id.as_deref())
                    .take(3)
                {
                    announce_join_via_gist_comment(host_id, &existing_id, &room.my_label, &clean);
                }
                return SharedSyncResult {
                    ok: true,
                    message: format!("Published {} repos to your Shared Room Gist.", room.my_items.len()),
                    share_code: Some(format_shared_room_code(&existing_id)),
                    warning: None,
                    room,
                };
            }
            Ok((404, _)) => {}
            Ok((status, _)) => {
                return SharedSyncResult {
                    ok: false,
                    message: format!("GitHub Gist update failed (HTTP {status})."),
                    share_code: None,
                    warning: None,
                    room,
                };
            }
            Err(e) => {
                return SharedSyncResult {
                    ok: false,
                    message: format!("Network error: {e}"),
                    share_code: None,
                    warning: None,
                    room,
                };
            }
        }
    }

    match gist_request_json("POST", "https://api.github.com/gists", Some(&body), &clean) {
        Ok((status, val)) if (200..300).contains(&status) => {
            let new_id = val
                .get("id")
                .and_then(|v| v.as_str())
                .unwrap_or("")
                .to_string();
            room.my_gist_id = Some(new_id.clone());
            room.last_synced_at = Some(now_iso.into());
            if !new_id.is_empty() {
                for host_id in room
                    .partners
                    .iter()
                    .map(|p| p.gist_id.as_str())
                    .chain(room.friend_gist_id.as_deref())
                    .take(3)
                {
                    announce_join_via_gist_comment(host_id, &new_id, &room.my_label, &clean);
                }
            }
            SharedSyncResult {
                ok: true,
                message: format!("Created Watch Room! PIN #{} — share with a friend.", pin),
                share_code: if new_id.is_empty() {
                    None
                } else {
                    Some(format_shared_room_code(&new_id))
                },
                warning: None,
                room,
            }
        }
        Ok((status, _)) => SharedSyncResult {
            ok: false,
            room,
            message: format!("Could not create Shared Room Gist (HTTP {status}). Check 'gist' token scope."),
            share_code: None,
            warning: None,
        },
        Err(e) => SharedSyncResult {
            ok: false,
            room,
            message: format!("Network error: {e}"),
            share_code: None,
            warning: None,
        },
    }
}

pub fn sync_shared_room(
    mut room: SharedVaultRoom,
    token: &str,
    now_iso: &str,
) -> SharedSyncResult {
    let mut friend_ok = false;
    let mut notes = Vec::new();

    // Ensure legacy single friend_gist_id is mirrored cleanly into partners
    if let Some(fgid) = room.friend_gist_id.clone() {
        if !fgid.trim().is_empty() && !room.partners.iter().any(|p| p.gist_id == fgid) {
            room.partners.insert(
                0,
                SharedRoomPartner {
                    gist_id: fgid,
                    label: room.friend_label.clone(),
                    items: room.friend_items.clone(),
                    last_synced_at: room.last_synced_at.clone(),
                },
            );
        }
    }

    // Auto-discover any friends who joined our room via Gist comments (1-code magic join!)
    if let Some(my_gid) = room.my_gist_id.clone() {
        for (comment_gid, comment_author) in discover_comment_partners(&my_gid, token) {
            if !room.partners.iter().any(|p| p.gist_id == comment_gid) {
                room.partners.push(SharedRoomPartner {
                    gist_id: comment_gid,
                    label: comment_author,
                    items: Vec::new(),
                    last_synced_at: None,
                });
            }
        }
    }

    let my_gid_ref = room.my_gist_id.as_deref().unwrap_or("").to_string();
    let mut refreshed_partners = Vec::with_capacity(room.partners.len());
    let mut discovered_peer_refs: Vec<SharedRoomPartnerRef> = Vec::new();
    for mut p in std::mem::take(&mut room.partners) {
        if p.gist_id == my_gid_ref {
            continue;
        }
        match pull_gist_room_payload(&p.gist_id, token) {
            Ok(payload) => {
                friend_ok = true;
                p.label = payload.owner_login;
                p.items = payload.items;
                p.last_synced_at = Some(now_iso.into());
                notes.push(format!("Pulled {} from @{}", p.items.len(), p.label));
                for pref in payload.partners {
                    discovered_peer_refs.push(pref);
                }
                if let Some(pgid) = payload.partner_gist_id {
                    discovered_peer_refs.push(SharedRoomPartnerRef {
                        gist_id: pgid,
                        label: payload.partner_label.unwrap_or_else(|| "Friend".into()),
                    });
                }
            }
            Err(e) => notes.push(e),
        }
        refreshed_partners.push(p);
    }
    for pref in discovered_peer_refs {
        if refreshed_partners.len() >= 8 {
            break;
        }
        if pref.gist_id != my_gid_ref && !refreshed_partners.iter().any(|p| p.gist_id == pref.gist_id) {
            if let Ok(payload) = pull_gist_room_payload(&pref.gist_id, token) {
                friend_ok = true;
                notes.push(format!("Linked @{} ({})", payload.owner_login, payload.items.len()));
                refreshed_partners.push(SharedRoomPartner {
                    gist_id: pref.gist_id,
                    label: payload.owner_login,
                    items: payload.items,
                    last_synced_at: Some(now_iso.into()),
                });
            }
        }
    }
    room.partners = refreshed_partners;

    if let Some(first) = room.partners.first() {
        room.friend_gist_id = Some(first.gist_id.clone());
        room.friend_label = first.label.clone();
        room.friend_items = first.items.clone();
    } else if let Some(fgid) = room.friend_gist_id.clone() {
        match pull_gist_room_payload(&fgid, token) {
            Ok(payload) => {
                friend_ok = true;
                room.friend_label = payload.owner_login;
                room.friend_items = payload.items;
                notes.push(format!("Pulled {} from @{}", room.friend_items.len(), room.friend_label));
            }
            Err(e) => notes.push(e),
        }
    }

    if !sanitize_token(token).is_empty() {
        let push_res = push_my_room_half(room.clone(), token, now_iso);
        room = push_res.room;
        if push_res.ok {
            notes.push(format!("Pushed {} yours", room.my_items.len()));
            room.last_synced_at = Some(now_iso.into());
            return SharedSyncResult {
                ok: true,
                share_code: room.my_gist_id.as_deref().map(format_shared_room_code),
                message: if notes.is_empty() {
                    "Synced Shared Watch Room.".into()
                } else {
                    notes.join(" · ")
                },
                warning: None,
                room,
            };
        }
        return SharedSyncResult {
            ok: friend_ok,
            message: notes.join(" · "),
            share_code: room.my_gist_id.as_deref().map(format_shared_room_code),
            warning: Some(push_res.message),
            room,
        };
    }

    if friend_ok {
        room.last_synced_at = Some(now_iso.into());
    }
    SharedSyncResult {
        ok: friend_ok,
        share_code: room.my_gist_id.as_deref().map(format_shared_room_code),
        message: if notes.is_empty() {
            "Connect GitHub or pair a friend's room code to sync.".into()
        } else {
            notes.join(" · ")
        },
        warning: None,
        room,
    }
}

pub fn join_friend_room(friend_code: &str, token: &str, now_iso: &str) -> SharedSyncResult {
    let friend_gist_id = match resolve_room_input_to_gist_id(friend_code, token) {
        Ok(id) => id,
        Err(msg) => {
            return SharedSyncResult {
                ok: false,
                room: SharedVaultRoom::default(),
                message: msg,
                share_code: None,
                warning: None,
            };
        }
    };

    let payload = match pull_gist_room_payload(&friend_gist_id, token) {
        Ok(p) => p,
        Err(e) => {
            return SharedSyncResult {
                ok: false,
                room: SharedVaultRoom::default(),
                message: e,
                share_code: None,
                warning: None,
            };
        }
    };

    let mut my_label = "You".to_string();
    let clean = sanitize_token(token);
    if !clean.is_empty() {
        if let Some(user) = crate::github_client::fetch_authenticated_user(&clean) {
            my_label = user.login;
        }
    }

    let mut partners = Vec::new();
    partners.push(SharedRoomPartner {
        gist_id: friend_gist_id.clone(),
        label: payload.owner_login.clone(),
        items: payload.items.clone(),
        last_synced_at: Some(now_iso.into()),
    });
    for pref in &payload.partners {
        if partners.len() >= 8 {
            break;
        }
        if pref.gist_id != friend_gist_id && !partners.iter().any(|p| p.gist_id == pref.gist_id) {
            if let Ok(peer_payload) = pull_gist_room_payload(&pref.gist_id, token) {
                partners.push(SharedRoomPartner {
                    gist_id: pref.gist_id.clone(),
                    label: peer_payload.owner_login,
                    items: peer_payload.items,
                    last_synced_at: Some(now_iso.into()),
                });
            }
        }
    }

    let room = SharedVaultRoom {
        id: format!("room_{}", friend_gist_id.chars().take(12).collect::<String>()),
        room_name: payload.room_name.clone(),
        my_gist_id: None,
        my_label,
        my_items: Vec::new(),
        friend_gist_id: Some(friend_gist_id),
        friend_label: payload.owner_login.clone(),
        friend_items: payload.items.clone(),
        partners,
        last_synced_at: Some(now_iso.into()),
        created_at: now_iso.into(),
        room_pin: payload.room_pin.clone().or_else(|| Some(generate_random_room_pin())),
        public_pin: payload.public_pin,
    };

    if !clean.is_empty() {
        let mut push_res = push_my_room_half(room, &clean, now_iso);
        if push_res.ok {
            push_res.message = format!(
                "Joined \"{}\"! Synced {} repos from @{} (auto-linked!).",
                push_res.room.room_name,
                push_res.room.friend_items.len(),
                push_res.room.friend_label
            );
        }
        return push_res;
    }

    SharedSyncResult {
        ok: true,
        message: format!(
            "Joined \"{}\" read-only ({} repos from @{}). Connect GitHub to co-add repos.",
            room.room_name,
            room.friend_items.len(),
            room.friend_label
        ),
        share_code: None,
        warning: Some("Read-only mode until you connect GitHub.".into()),
        room,
    }
}

pub fn discover_shared_rooms(token: &str, now_iso: &str) -> Result<Vec<SharedVaultRoom>, String> {
    let clean = sanitize_token(token);
    if clean.is_empty() {
        return Ok(Vec::new());
    }
    let (status, val) = gist_request_json("GET", "https://api.github.com/gists?per_page=40", None, &clean)?;
    if !(200..300).contains(&status) {
        return Err(format!("Could not list Gists (HTTP {status})."));
    }
    let mut rooms = Vec::new();
    let Some(arr) = val.as_array() else {
        return Ok(rooms);
    };
    for g in arr {
        let has_room_file = g
            .get("files")
            .and_then(|f| f.as_object())
            .map(|obj| obj.contains_key(SHARED_ROOM_GIST_FILENAME))
            .unwrap_or(false);
        if !has_room_file {
            continue;
        }
        let Some(id) = g.get("id").and_then(|v| v.as_str()) else {
            continue;
        };
        if let Ok(payload) = pull_gist_room_payload(id, &clean) {
            let mut partners = Vec::new();
            let mut friend_label = payload.partner_label.clone().unwrap_or_else(|| "Friend".into());
            let mut friend_items = Vec::new();
            let mut partner_ids: Vec<String> = Vec::new();
            if let Some(fid) = payload.partner_gist_id.as_deref() {
                partner_ids.push(fid.to_string());
            }
            for pref in &payload.partners {
                if !partner_ids.contains(&pref.gist_id) {
                    partner_ids.push(pref.gist_id.clone());
                }
            }
            for (comment_gid, _) in discover_comment_partners(id, &clean) {
                if !partner_ids.contains(&comment_gid) {
                    partner_ids.push(comment_gid);
                }
            }
            for fid in partner_ids.into_iter().filter(|f| f != id).take(8) {
                if let Ok(fp) = pull_gist_room_payload(&fid, &clean) {
                    if friend_items.is_empty() {
                        friend_label = fp.owner_login.clone();
                        friend_items = fp.items.clone();
                    }
                    partners.push(SharedRoomPartner {
                        gist_id: fid,
                        label: fp.owner_login,
                        items: fp.items,
                        last_synced_at: Some(now_iso.into()),
                    });
                }
            }
            rooms.push(SharedVaultRoom {
                id: format!("room_{}", id.chars().take(12).collect::<String>()),
                room_name: payload.room_name,
                my_gist_id: Some(id.to_string()),
                my_label: payload.owner_login,
                my_items: payload.items,
                friend_gist_id: payload.partner_gist_id,
                friend_label,
                friend_items,
                partners,
                last_synced_at: Some(now_iso.into()),
                created_at: now_iso.into(),
                room_pin: payload.room_pin,
                public_pin: payload.public_pin,
            });
        }
    }
    Ok(rooms)
}
