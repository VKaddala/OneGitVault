use crate::github_client::{gist_request_json, sanitize_token};
use crate::models::{RepoLicense, RepoOwner, Repository};
use serde::{Deserialize, Serialize};
use std::collections::HashMap;

pub const SHARED_ROOM_GIST_FILENAME: &str = "onegitvault-shared-room.json";
const ROOM_SCHEMA: &str = "onegitvault-shared-room/v1";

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

#[derive(Debug, Clone, Serialize, Deserialize)]
pub struct SharedRoomPayload {
    pub schema: String,
    pub room_name: String,
    pub owner_login: String,
    pub updated_at: String,
    pub items: Vec<SharedRoomRepoItem>,
    pub partner_gist_id: Option<String>,
    pub partner_label: Option<String>,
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
    let (owner, name) = candidate.split_once('/')?;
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

    Ok(SharedRoomPayload {
        schema: ROOM_SCHEMA.into(),
        room_name,
        owner_login: payload_owner.clone(),
        updated_at,
        items: sanitize_items(raw_items, &payload_owner),
        partner_gist_id,
        partner_label,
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
            warning: Some("Sign in required for Secret Gist creation.".into()),
        };
    }

    if room.my_label.trim().is_empty() || room.my_label == "You" {
        if let Some(profile) = crate::github_client::fetch_authenticated_user(&clean) {
            room.my_label = profile.login;
        }
    }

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

    let body = serde_json::json!({
        "description": format!("Shared Watch Room — {} (OGV-Collab)", room.room_name),
        "public": false,
        "files": {
            SHARED_ROOM_GIST_FILENAME: {
                "content": serde_json::to_string_pretty(&payload_json).unwrap_or_default()
            }
        }
    });

    if let Some(existing_id) = room.my_gist_id.clone() {
        match gist_request_json(
            "PATCH",
            &format!("https://api.github.com/gists/{existing_id}"),
            Some(&body),
            &clean,
        ) {
            Ok((status, _)) if (200..300).contains(&status) => {
                room.last_synced_at = Some(now_iso.into());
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
            SharedSyncResult {
                ok: true,
                message: "Created unlisted Secret Gist room! Share your code with a friend.".into(),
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

    let mut refreshed_partners = Vec::with_capacity(room.partners.len());
    for mut p in std::mem::take(&mut room.partners) {
        match pull_gist_room_payload(&p.gist_id, token) {
            Ok(payload) => {
                friend_ok = true;
                p.label = payload.owner_login;
                p.items = payload.items;
                p.last_synced_at = Some(now_iso.into());
                notes.push(format!("Pulled {} from @{}", p.items.len(), p.label));
            }
            Err(e) => notes.push(e),
        }
        refreshed_partners.push(p);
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
    let Some(friend_gist_id) = parse_shared_room_code(friend_code) else {
        return SharedSyncResult {
            ok: false,
            room: SharedVaultRoom::default(),
            message: "Invalid room code. Paste ogv-room:v1:..., ogv://room/..., or Gist URL.".into(),
            share_code: None,
            warning: None,
        };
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

    let partner = SharedRoomPartner {
        gist_id: friend_gist_id.clone(),
        label: payload.owner_login.clone(),
        items: payload.items.clone(),
        last_synced_at: Some(now_iso.into()),
    };

    let room = SharedVaultRoom {
        id: format!("room_{}", friend_gist_id.chars().take(12).collect::<String>()),
        room_name: payload.room_name.clone(),
        my_gist_id: None,
        my_label,
        my_items: Vec::new(),
        friend_gist_id: Some(friend_gist_id),
        friend_label: payload.owner_login.clone(),
        friend_items: payload.items.clone(),
        partners: vec![partner],
        last_synced_at: Some(now_iso.into()),
        created_at: now_iso.into(),
    };

    if !clean.is_empty() {
        let mut push_res = push_my_room_half(room, &clean, now_iso);
        if push_res.ok {
            push_res.message = format!(
                "Joined \"{}\"! Loaded {} repos from @{}. Share your code back so they see yours!",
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
            if let Some(fid) = payload.partner_gist_id.as_deref() {
                if let Ok(fp) = pull_gist_room_payload(fid, &clean) {
                    friend_label = fp.owner_login.clone();
                    friend_items = fp.items.clone();
                    partners.push(SharedRoomPartner {
                        gist_id: fid.to_string(),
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
            });
        }
    }
    Ok(rooms)
}
