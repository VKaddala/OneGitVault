use crate::curated::{
    apk_categories, curated_android_apks, curated_eval_repos, curated_global_repos,
    curated_mcp_repos, explore_categories, is_mcp_repository,
};
use crate::models::{
    AppUpdateInfo, DeviceCodeSession, DevicePollResult, FetchRepositoriesResult,
    GitHubUserProfile, LatestRelease, RateLimitInfo, ReadmeSummary, ReleaseAsset, RepoDetailBundle,
    Repository,
};
use crate::readme_parser::parse_readme_summary;
use serde::Deserialize;
use std::collections::{HashMap, HashSet};
use std::io::Read;
use std::sync::{Mutex, OnceLock};
use std::time::{Duration, Instant, SystemTime, UNIX_EPOCH};

const BASE_API: &str = "https://api.github.com";
const UA: &str = "OneGitVault-Android/3.0.1";
const PERSONAL_GIST_FILENAME: &str = "onegitvault-bookmarks.json";
const PERSONAL_GIST_DESC: &str = "OneGitVault Bookmarks — synced automatically";

static SHARED_AGENT: OnceLock<ureq::Agent> = OnceLock::new();
static TRANSLATE_AGENT: OnceLock<ureq::Agent> = OnceLock::new();
static SEARCH_CACHE: OnceLock<Mutex<HashMap<String, (Instant, FetchRepositoriesResult)>>> = OnceLock::new();
static BUNDLE_CACHE: OnceLock<Mutex<HashMap<String, (Instant, RepoDetailBundle)>>> = OnceLock::new();
static SUMMARY_CACHE: OnceLock<Mutex<HashMap<String, (Instant, ReadmeSummary)>>> = OnceLock::new();
static TRANSLATE_CACHE: OnceLock<Mutex<HashMap<String, (Instant, String)>>> = OnceLock::new();

fn bounded_cache_insert<V>(
    map: &mut HashMap<String, (Instant, V)>,
    key: String,
    value: V,
    ttl: Duration,
    max_entries: usize,
) {
    if map.len() >= max_entries {
        map.retain(|_, (ts, _)| ts.elapsed() < ttl);
        if map.len() >= max_entries {
            if let Some(oldest_key) = map
                .iter()
                .max_by_key(|(_, (ts, _))| ts.elapsed())
                .map(|(k, _)| k.clone())
            {
                map.remove(&oldest_key);
            }
        }
    }
    map.insert(key, (Instant::now(), value));
}

fn summary_cache() -> &'static Mutex<HashMap<String, (Instant, ReadmeSummary)>> {
    SUMMARY_CACHE.get_or_init(|| Mutex::new(HashMap::new()))
}

fn translate_cache() -> &'static Mutex<HashMap<String, (Instant, String)>> {
    TRANSLATE_CACHE.get_or_init(|| Mutex::new(HashMap::new()))
}

fn shared_agent() -> &'static ureq::Agent {
    SHARED_AGENT.get_or_init(|| {
        ureq::AgentBuilder::new()
            .timeout_connect(Duration::from_secs(6))
            .timeout(Duration::from_secs(12))
            .build()
    })
}

fn translate_agent() -> &'static ureq::Agent {
    TRANSLATE_AGENT.get_or_init(|| {
        ureq::AgentBuilder::new()
            .timeout_connect(Duration::from_secs(3))
            .timeout(Duration::from_secs(6))
            .build()
    })
}

fn search_cache() -> &'static Mutex<HashMap<String, (Instant, FetchRepositoriesResult)>> {
    SEARCH_CACHE.get_or_init(|| Mutex::new(HashMap::new()))
}

fn bundle_cache() -> &'static Mutex<HashMap<String, (Instant, RepoDetailBundle)>> {
    BUNDLE_CACHE.get_or_init(|| Mutex::new(HashMap::new()))
}

fn invalidate_bundle_cache(slug: &str) {
    if let Ok(mut guard) = bundle_cache().lock() {
        guard.remove(&slug.to_lowercase());
    }
}

pub fn sanitize_token(raw: &str) -> String {
    let trimmed = raw.trim();
    let lower = trimmed.to_lowercase();
    if let Some(rest) = lower.strip_prefix("bearer ") {
        return trimmed[trimmed.len() - rest.len()..].trim().to_string();
    }
    if let Some(rest) = lower.strip_prefix("token ") {
        return trimmed[trimmed.len() - rest.len()..].trim().to_string();
    }
    trimmed.to_string()
}

fn build_agent() -> &'static ureq::Agent {
    shared_agent()
}

pub fn encode_q(raw: &str) -> String {
    url::form_urlencoded::byte_serialize(raw.as_bytes()).collect()
}

pub fn github_get_json(url: &str, token: &str) -> Result<(u16, serde_json::Value), String> {
    let agent = build_agent();
    let clean = sanitize_token(token);

    let send_once = |auth_header: Option<String>| -> Result<(u16, serde_json::Value), String> {
        let mut req = agent
            .get(url)
            .set("Accept", "application/vnd.github.v3+json")
            .set("User-Agent", UA);
        if let Some(auth) = auth_header {
            req = req.set("Authorization", &auth);
        }
        match req.call() {
            Ok(resp) => {
                let status = resp.status();
                let val = resp.into_json::<serde_json::Value>().unwrap_or_default();
                Ok((status, val))
            }
            Err(ureq::Error::Status(status, resp)) => {
                let val = resp.into_json::<serde_json::Value>().unwrap_or_default();
                Ok((status, val))
            }
            Err(e) => Err(e.to_string()),
        }
    };

    if clean.is_empty() {
        return send_once(None);
    }

    let (status, val) = send_once(Some(format!("token {clean}")))?;
    if status == 401 {
        let (s2, v2) = send_once(Some(format!("Bearer {clean}")))?;
        if s2 == 401 {
            return send_once(None);
        }
        return Ok((s2, v2));
    }
    Ok((status, val))
}

fn read_bounded_utf8(resp: ureq::Response, max_bytes: u64) -> String {
    let mut reader = resp.into_reader().take(max_bytes);
    let mut raw = Vec::new();
    let _ = reader.read_to_end(&mut raw);
    let text = String::from_utf8_lossy(&raw).into_owned();
    if text.ends_with('\u{FFFD}') {
        text.trim_end_matches('\u{FFFD}').to_string()
    } else {
        text
    }
}

pub fn github_get_text(url: &str, token: &str, accept: &str) -> Result<(u16, String), String> {
    let agent = build_agent();
    let clean = sanitize_token(token);

    let send_once = |auth_header: Option<String>| -> Result<(u16, String), String> {
        let mut req = agent.get(url).set("Accept", accept).set("User-Agent", UA);
        if let Some(auth) = auth_header {
            req = req.set("Authorization", &auth);
        }
        match req.call() {
            Ok(resp) => {
                let status = resp.status();
                Ok((status, read_bounded_utf8(resp, 256 * 1024)))
            }
            Err(ureq::Error::Status(status, resp)) => {
                Ok((status, read_bounded_utf8(resp, 64 * 1024)))
            }
            Err(e) => Err(e.to_string()),
        }
    };

    if clean.is_empty() {
        return send_once(None);
    }
    let (s, text) = send_once(Some(format!("token {clean}")))?;
    if s == 401 {
        return send_once(None);
    }
    Ok((s, text))
}

pub fn gist_request_json(
    method: &str,
    url: &str,
    body: Option<&serde_json::Value>,
    token: &str,
) -> Result<(u16, serde_json::Value), String> {
    let agent = build_agent();
    let clean = sanitize_token(token);

    let send_once = |auth_header: Option<String>| -> Result<(u16, serde_json::Value), String> {
        let mut req = agent
            .request(method, url)
            .set("Accept", "application/vnd.github.v3+json")
            .set("Content-Type", "application/json")
            .set("User-Agent", UA);
        if let Some(auth) = auth_header {
            req = req.set("Authorization", &auth);
        }
        let resp_res = if let Some(b) = body {
            req.send_json(b.clone())
        } else {
            req.call()
        };
        match resp_res {
            Ok(resp) => Ok((
                resp.status(),
                resp.into_json::<serde_json::Value>().unwrap_or_default(),
            )),
            Err(ureq::Error::Status(code, resp)) => Ok((
                code,
                resp.into_json::<serde_json::Value>().unwrap_or_default(),
            )),
            Err(e) => Err(e.to_string()),
        }
    };

    if clean.is_empty() {
        return send_once(None);
    }
    let (s, v) = send_once(Some(format!("token {clean}")))?;
    if s == 401 {
        return send_once(Some(format!("Bearer {clean}")));
    }
    Ok((s, v))
}

fn github_empty_action(method: &str, url: &str, token: &str) -> Result<u16, String> {
    let agent = build_agent();
    let clean = sanitize_token(token);
    if clean.is_empty() {
        return Err("Authentication token required.".into());
    }
    let call_once = |prefix: &str| -> Result<u16, String> {
        let mut req = agent
            .request(method, url)
            .set("Accept", "application/vnd.github.v3+json")
            .set("User-Agent", UA)
            .set("Authorization", &format!("{prefix} {clean}"));
        if method == "PUT" {
            req = req.set("Content-Length", "0");
        }
        match req.call() {
            Ok(r) => Ok(r.status()),
            Err(ureq::Error::Status(code, _)) => Ok(code),
            Err(e) => Err(e.to_string()),
        }
    };
    let s = call_once("token")?;
    if s == 401 {
        return call_once("Bearer");
    }
    Ok(s)
}

fn map_raw_repo(mut r: Repository, force_apk: bool) -> Repository {
    r.has_apks = force_apk
        || r.has_apks
        || r.topics
            .iter()
            .any(|t| t.to_lowercase().contains("android") || t.to_lowercase().contains("apk"));
    if r.default_branch.trim().is_empty() {
        r.default_branch = "main".into();
    }
    if r.clone_url.trim().is_empty() {
        r.clone_url = format!("https://github.com/{}.git", r.full_name);
    }
    if r.watchers_count == 0 {
        r.watchers_count = r.stargazers_count;
    }
    r
}

pub fn extract_possible_github_username(raw: &str) -> Option<String> {
    let trimmed = raw.trim();
    if trimmed.is_empty() || trimmed.contains(' ') || trimmed.contains(':') || trimmed.contains('/') {
        return None;
    }
    let handle = trimmed.strip_prefix('@').unwrap_or(trimmed);
    if handle.is_empty() || handle.len() > 39 {
        return None;
    }
    if handle.starts_with('-') || handle.ends_with('-') || handle.contains("--") {
        return None;
    }
    if handle
        .bytes()
        .all(|b| b.is_ascii_alphanumeric() || b == b'-')
    {
        Some(handle.to_string())
    } else {
        None
    }
}

fn fetch_user_public_repos(username: &str, token: &str) -> Vec<Repository> {
    let url = format!(
        "{BASE_API}/users/{}/repos?type=owner&sort=updated&per_page=100",
        encode_q(username)
    );
    let Ok((status, val)) = github_get_json(&url, token) else {
        return Vec::new();
    };
    if !(200..300).contains(&status) {
        return Vec::new();
    }
    let raw_items: Vec<Repository> = serde_json::from_value(val).unwrap_or_default();
    raw_items
        .into_iter()
        .filter(|r| !r.full_name.trim().is_empty())
        .map(|r| map_raw_repo(r, false))
        .collect()
}

pub fn build_search_query(
    category_id: &str,
    search_query: &str,
    min_stars: u64,
    is_apk_tab: bool,
    ignore_filters: bool,
) -> String {
    let mut parts = Vec::new();
    let q = search_query.trim();
    if !q.is_empty() {
        let stripped = q.strip_prefix('@').filter(|h| !h.contains(' '));
        if ignore_filters {
            if let Some(handle) = stripped {
                return format!("user:{handle}");
            }
            return q.to_string();
        }
        if is_apk_tab {
            parts.push(format!("{q} topic:android"));
        } else {
            parts.push(q.to_string());
        }
        if min_stars > 0 {
            parts.push(format!("stars:>={min_stars}"));
        }
        return parts.join(" ");
    }

    if is_apk_tab {
        let cats = apk_categories();
        let found = cats
            .iter()
            .find(|c| c.id == category_id)
            .map(|c| c.query.as_str())
            .unwrap_or("android (app OR apk OR client OR android-app)");
        parts.push(found.to_string());
    } else if category_id == "all" {
        if min_stars == 0 {
            parts.push("stars:>=100".to_string());
        }
    } else {
        let cats = explore_categories();
        if let Some(cat) = cats.iter().find(|c| c.id == category_id) {
            parts.push(cat.query.clone());
        }
    }

    if min_stars > 0 {
        parts.push(format!("stars:>={min_stars}"));
    }
    if parts.is_empty() {
        parts.push("stars:>=100".to_string());
    }
    parts.join(" ")
}

fn filter_curated_fallback(
    pool: Vec<Repository>,
    search_query: &str,
    min_stars: u64,
    sort: &str,
) -> Vec<Repository> {
    let lower_q = search_query.trim().to_lowercase();
    let mut filtered: Vec<Repository> = pool
        .into_iter()
        .filter(|r| {
            if r.stargazers_count < min_stars {
                return false;
            }
            if lower_q.is_empty() {
                return true;
            }
            let hay = format!(
                "{} {} {} {}",
                r.full_name,
                r.description.as_deref().unwrap_or(""),
                r.language.as_deref().unwrap_or(""),
                r.topics.join(" ")
            )
            .to_lowercase();
            lower_q.split_whitespace().all(|tok| hay.contains(tok))
        })
        .collect();

    match sort {
        "forks" => filtered.sort_by(|a, b| b.forks_count.cmp(&a.forks_count)),
        "updated" | "today" => filtered.sort_by(|a, b| b.updated_at.cmp(&a.updated_at)),
        "newest" => filtered.sort_by(|a, b| b.created_at.cmp(&a.created_at)),
        _ => filtered.sort_by(|a, b| b.stargazers_count.cmp(&a.stargazers_count)),
    }
    filtered
}

fn effective_search_params(sort: &str, period: &str) -> (&'static str, Option<u64>) {
    if sort == "today" {
        return ("stars", Some(3));
    }
    let api_sort = match sort {
        "forks" => "forks",
        "updated" => "updated",
        _ => "stars",
    };
    let days = match period {
        "today" | "daily" => Some(3),
        "week" | "weekly" => Some(7),
        "month" | "monthly" => Some(30),
        _ => None,
    };
    (api_sort, days)
}

fn append_date_window(q_base: &str, days: Option<u64>) -> String {
    match days {
        Some(d) if !q_base.contains("pushed:") && !q_base.contains("created:") => {
            format!("{q_base} pushed:>={}", utc_date_days_ago(d))
        }
        _ => q_base.to_string(),
    }
}

fn query_github_search_once(
    q: &str,
    api_sort: &str,
    page: u32,
    per_page: u32,
    is_apk_tab: bool,
    exclude_mcp: bool,
    token: &str,
) -> Result<(Vec<Repository>, u64), u16> {
    let clamped_per_page = per_page.clamp(1, 100);
    let url = format!(
        "{BASE_API}/search/repositories?q={}&sort={}&order=desc&per_page={}&page={}",
        encode_q(q),
        encode_q(api_sort),
        clamped_per_page,
        page.max(1)
    );
    let (status, val) = github_get_json(&url, token).map_err(|_| 0u16)?;
    if !(200..300).contains(&status) {
        return Err(status);
    }
    let total_count = val.get("total_count").and_then(|v| v.as_u64()).unwrap_or(0);
    let raw_items: Vec<Repository> = val
        .get("items")
        .cloned()
        .and_then(|v| serde_json::from_value(v).ok())
        .unwrap_or_default();

    let repos: Vec<Repository> = raw_items
        .into_iter()
        .map(|r| map_raw_repo(r, is_apk_tab))
        .filter(|r| !exclude_mcp || !is_mcp_repository(r))
        .collect();
    Ok((repos, total_count))
}

#[allow(clippy::too_many_arguments)]
pub fn fetch_repositories(
    category_id: &str,
    search_query: &str,
    sort: &str,
    period: &str,
    language: &str,
    page: u32,
    per_page: u32,
    is_apk_tab: bool,
    min_stars: u64,
    ignore_filters: bool,
    force_refresh: bool,
    token: &str,
) -> FetchRepositoriesResult {
    let trimmed_q = search_query.trim();
    let direct_user_search = ignore_filters && !trimmed_q.is_empty();
    let (api_sort, window_days) = if direct_user_search {
        ("", None)
    } else {
        effective_search_params(sort, period)
    };
    let clean_lang = if direct_user_search { "" } else { language.trim() };
    let effective_min_stars = if direct_user_search { 0 } else { min_stars };
    let mut q_base = build_search_query(
        category_id,
        trimmed_q,
        effective_min_stars,
        is_apk_tab,
        direct_user_search,
    );
    if !clean_lang.is_empty() && !q_base.to_lowercase().contains("language:") {
        let lang_term = if clean_lang.contains(' ') {
            format!("language:\"{clean_lang}\"")
        } else {
            format!("language:{clean_lang}")
        };
        q_base = format!("{q_base} {lang_term}");
    }
    let q = append_date_window(&q_base, window_days);
    let cache_key = if direct_user_search {
        format!("direct_search|{trimmed_q}|{page}|{per_page}")
    } else {
        format!(
            "search|{category_id}|{trimmed_q}|{sort}|{period}|{clean_lang}|{page}|{per_page}|{is_apk_tab}|{min_stars}"
        )
    };
    if !force_refresh {
        if let Ok(guard) = search_cache().lock() {
            if let Some((ts, cached)) = guard.get(&cache_key) {
                if ts.elapsed() < Duration::from_secs(240) {
                    return cached.clone();
                }
            }
        }
    }

    let clamped_per_page = per_page.clamp(1, 100);
    let mut owned_repos: Vec<Repository> = Vec::new();
    if direct_user_search && page == 1 {
        if let Some(handle) = extract_possible_github_username(trimmed_q) {
            owned_repos = fetch_user_public_repos(&handle, token);
        } else if !trimmed_q.contains(' ') && trimmed_q.contains('/') {
            if let Ok(exact_repo) = fetch_repo_by_full_name(trimmed_q, token) {
                owned_repos.push(exact_repo);
            }
        }
    }

    let search_q = trimmed_q
        .strip_prefix('@')
        .filter(|h| !h.contains(' '))
        .unwrap_or(trimmed_q);
    let effective_search_q = if direct_user_search { search_q } else { q.as_str() };
    let exclude_mcp = !direct_user_search;
    let force_apk_tag = is_apk_tab && !direct_user_search;

    match query_github_search_once(
        effective_search_q,
        api_sort,
        page,
        clamped_per_page,
        force_apk_tag,
        exclude_mcp,
        token,
    ) {
        Ok((mut repos, mut total_count)) => {
            // Smart fallback when strict "Today" window has very few hits for a niche filter
            if !direct_user_search && repos.len() < 12 && page == 1 && window_days.is_some() {
                if let Ok((broad_repos, broad_total)) = query_github_search_once(
                    &q_base,
                    api_sort,
                    page,
                    clamped_per_page,
                    force_apk_tag,
                    true,
                    token,
                ) {
                    if !broad_repos.is_empty() {
                        repos = broad_repos;
                        total_count = broad_total;
                    }
                }
            }
            if !owned_repos.is_empty() {
                let mut seen = std::collections::HashSet::new();
                let mut merged = Vec::with_capacity(owned_repos.len() + repos.len());
                for r in owned_repos.into_iter().chain(repos.into_iter()) {
                    if seen.insert(r.id) {
                        merged.push(r);
                    }
                }
                repos = merged;
                total_count = total_count.max(repos.len() as u64);
            } else if !direct_user_search && repos.is_empty() && page == 1 && is_apk_tab {
                repos = curated_android_apks();
            }
            let out = FetchRepositoriesResult {
                has_more: !repos.is_empty()
                    && (page * clamped_per_page) < (total_count.min(1000) as u32),
                repositories: repos,
                total_count,
                page,
                from_cache: false,
                is_rate_limit: false,
            };
            if let Ok(mut guard) = search_cache().lock() {
                bounded_cache_insert(&mut guard, cache_key, out.clone(), Duration::from_secs(240), 100);
            }
            out
        }
        Err(status) => {
            if !owned_repos.is_empty() {
                return FetchRepositoriesResult {
                    total_count: owned_repos.len() as u64,
                    repositories: owned_repos,
                    has_more: false,
                    page,
                    from_cache: false,
                    is_rate_limit: false,
                };
            }
            let is_rl = status == 403 || status == 429;
            let pool = if is_apk_tab && !direct_user_search {
                curated_android_apks()
            } else {
                curated_global_repos()
            };
            let mut fallback = filter_curated_fallback(pool, trimmed_q, effective_min_stars, sort);
            if !clean_lang.is_empty() {
                fallback.retain(|r| {
                    r.language
                        .as_deref()
                        .map(|l| l.eq_ignore_ascii_case(clean_lang))
                        .unwrap_or(false)
                });
            }
            FetchRepositoriesResult {
                total_count: fallback.len() as u64,
                repositories: if page == 1 { fallback } else { Vec::new() },
                has_more: false,
                page,
                from_cache: true,
                is_rate_limit: is_rl,
            }
        }
    }
}

fn utc_date_days_ago(days: u64) -> String {
    let now_secs = SystemTime::now()
        .duration_since(UNIX_EPOCH)
        .unwrap_or_default()
        .as_secs();
    let target_secs = now_secs.saturating_sub(days * 86_400);
    // Howard Hinnant civil-from-days algorithm
    let z = (target_secs / 86_400) as i64 + 719_468;
    let era = if z >= 0 { z } else { z - 146_096 } / 146_097;
    let doe = z - era * 146_097;
    let yoe = (doe - doe / 1460 + doe / 36_524 - doe / 146_096) / 365;
    let y = yoe + era * 400;
    let doy = doe - (365 * yoe + yoe / 4 - yoe / 100);
    let mp = (5 * doy + 2) / 153;
    let d = doy - (153 * mp + 2) / 5 + 1;
    let m = mp + if mp < 10 { 3 } else { -9 };
    let yr = y + if m <= 2 { 1 } else { 0 };
    format!("{yr:04}-{m:02}-{d:02}")
}

pub fn fetch_trending_repositories(
    scope: &str,
    period: &str,
    language: &str,
    force_refresh: bool,
    token: &str,
) -> FetchRepositoriesResult {
    let cache_key = format!("trending|{scope}|{period}|{}", language.trim().to_lowercase());
    if !force_refresh {
        if let Ok(guard) = search_cache().lock() {
            if let Some((ts, cached)) = guard.get(&cache_key) {
                if ts.elapsed() < Duration::from_secs(240) {
                    return cached.clone();
                }
            }
        }
    }

    let days = match period {
        "weekly" => 7,
        "monthly" => 30,
        _ => 3,
    };
    let date_str = utc_date_days_ago(days);
    let is_apk = scope == "apk";
    let mut query = if is_apk {
        format!("topic:android created:>={date_str}")
    } else {
        format!("created:>={date_str}")
    };
    if !language.trim().is_empty() {
        query.push_str(&format!(" language:{}", language.trim()));
    }
    let url = format!(
        "{BASE_API}/search/repositories?q={}&sort=stars&order=desc&per_page=75",
        encode_q(&query)
    );

    if let Ok((status, val)) = github_get_json(&url, token) {
        if (200..300).contains(&status) {
            let raw_items: Vec<Repository> = val
                .get("items")
                .cloned()
                .and_then(|v| serde_json::from_value(v).ok())
                .unwrap_or_default();
            let repos: Vec<Repository> = raw_items
                .into_iter()
                .map(|r| map_raw_repo(r, is_apk))
                .filter(|r| !is_mcp_repository(r))
                .collect();
            if !repos.is_empty() {
                let out = FetchRepositoriesResult {
                    total_count: repos.len() as u64,
                    repositories: repos,
                    has_more: false,
                    page: 1,
                    from_cache: false,
                    is_rate_limit: false,
                };
                if let Ok(mut guard) = search_cache().lock() {
                    bounded_cache_insert(&mut guard, cache_key, out.clone(), Duration::from_secs(240), 100);
                }
                return out;
            }
        }
    }

    let fallback = if is_apk {
        curated_android_apks()
    } else {
        curated_global_repos()
    };
    FetchRepositoriesResult {
        total_count: fallback.len() as u64,
        repositories: fallback,
        has_more: false,
        page: 1,
        from_cache: true,
        is_rate_limit: false,
    }
}

pub fn fetch_ai_lab_repositories(
    kind: &str,
    filter: &str,
    search_query: &str,
    sort: &str,
    page: u32,
    per_page: u32,
    force_refresh: bool,
    token: &str,
) -> FetchRepositoriesResult {
    let q_clean: String = search_query
        .trim()
        .chars()
        .filter(|c| c.is_alphanumeric() || matches!(c, ' ' | '.' | '_' | '-' | '/'))
        .collect();
    let cache_key = format!("ailab|{kind}|{filter}|{q_clean}|{sort}|{page}|{per_page}");
    if !force_refresh {
        if let Ok(guard) = search_cache().lock() {
            if let Some((ts, cached)) = guard.get(&cache_key) {
                if ts.elapsed() < Duration::from_secs(240) {
                    return cached.clone();
                }
            }
        }
    }

    let q_base = if kind == "mcp" {
        if !q_clean.is_empty() {
            format!("{q_clean} mcp OR {q_clean} fastmcp in:name,description,topics")
        } else {
            match filter {
                "database" => "mcp database OR mcp sqlite OR mcp duckdb OR mcp postgres in:name,description,topics".into(),
                "hardware" => "mcp raspberry OR mcp arduino OR mcp gpio OR mcp serial in:name,description,topics".into(),
                "crm" => "mcp crm OR mcp salesforce OR mcp hubspot OR mcp jira in:name,description,topics".into(),
                "figma" => "mcp figma OR mcp design tokens in:name,description,topics".into(),
                "fastmcp" => "fastmcp in:name,description,topics".into(),
                _ => "mcp OR fastmcp OR model-context-protocol in:name,description,topics stars:>=20".into(),
            }
        }
    } else if !q_clean.is_empty() {
        format!("{q_clean} evaluation OR {q_clean} guardrails OR {q_clean} synthetic in:name,description,topics")
    } else {
        match filter {
            "prompt-injection" => "prompt-injection OR llm-security OR red-teaming in:name,description,topics stars:>=20".into(),
            "hallucination-trap" => "hallucination llm OR groundedness OR deepeval OR ragas in:name,description,topics".into(),
            "synthetic" => "synthetic-data llm OR distilabel OR evaluation-framework in:name,description,topics".into(),
            "guardrails" => "llm guardrails OR nemo-guardrails in:name,description,topics".into(),
            _ => "llm-evaluation OR promptfoo OR deepeval OR garak OR guardrails in:name,description,topics stars:>=20".into(),
        }
    };

    let (api_sort, window_days) = effective_search_params(sort, if sort == "today" { "today" } else { "all" });
    let query = append_date_window(&q_base, window_days);
    let clamped_per_page = per_page.clamp(1, 100);

    if let Ok((mut repos, mut total_count)) =
        query_github_search_once(&query, api_sort, page, clamped_per_page, false, false, token)
    {
        if repos.len() < 12 && page == 1 && window_days.is_some() {
            if let Ok((broad_repos, broad_total)) =
                query_github_search_once(&q_base, api_sort, page, clamped_per_page, false, false, token)
            {
                if !broad_repos.is_empty() {
                    repos = broad_repos;
                    total_count = broad_total;
                }
            }
        }
        if !repos.is_empty() {
            let out = FetchRepositoriesResult {
                has_more: (page * clamped_per_page) < (total_count.min(1000) as u32),
                repositories: repos,
                total_count,
                page,
                from_cache: false,
                is_rate_limit: false,
            };
            if let Ok(mut guard) = search_cache().lock() {
                bounded_cache_insert(&mut guard, cache_key, out.clone(), Duration::from_secs(240), 100);
            }
            return out;
        }
    }

    let base_pool = if kind == "mcp" {
        curated_mcp_repos()
    } else {
        curated_eval_repos()
    };
    let mut filtered = filter_curated_fallback(base_pool.clone(), &q_clean, 0, sort);
    if filtered.is_empty() {
        filtered = base_pool;
    }
    FetchRepositoriesResult {
        total_count: filtered.len() as u64,
        repositories: if page == 1 { filtered } else { Vec::new() },
        has_more: false,
        page,
        from_cache: true,
        is_rate_limit: false,
    }
}

pub fn fetch_authenticated_user(token: &str) -> Option<GitHubUserProfile> {
    let clean = sanitize_token(token);
    if clean.is_empty() {
        return None;
    }
    let (status, val) = github_get_json(&format!("{BASE_API}/user"), &clean).ok()?;
    if !(200..300).contains(&status) {
        return None;
    }
    serde_json::from_value::<GitHubUserProfile>(val).ok()
}

pub fn fetch_rate_limits(token: &str) -> RateLimitInfo {
    let clean = sanitize_token(token);
    let Ok((status, val)) = github_get_json(&format!("{BASE_API}/rate_limit"), &clean) else {
        return RateLimitInfo {
            is_authenticated: !clean.is_empty(),
            ..Default::default()
        };
    };
    if !(200..300).contains(&status) {
        return RateLimitInfo {
            is_authenticated: !clean.is_empty(),
            ..Default::default()
        };
    }
    let res = val.get("resources");
    let core = res.and_then(|r| r.get("core"));
    let search = res.and_then(|r| r.get("search"));
    RateLimitInfo {
        core_limit: core.and_then(|c| c.get("limit")).and_then(|v| v.as_u64()).unwrap_or(60),
        core_remaining: core.and_then(|c| c.get("remaining")).and_then(|v| v.as_u64()).unwrap_or(0),
        core_reset_epoch: core.and_then(|c| c.get("reset")).and_then(|v| v.as_u64()).unwrap_or(0),
        search_limit: search.and_then(|c| c.get("limit")).and_then(|v| v.as_u64()).unwrap_or(10),
        search_remaining: search.and_then(|c| c.get("remaining")).and_then(|v| v.as_u64()).unwrap_or(0),
        search_reset_epoch: search.and_then(|c| c.get("reset")).and_then(|v| v.as_u64()).unwrap_or(0),
        is_authenticated: !clean.is_empty(),
    }
}

pub fn fetch_repo_by_full_name(full_name: &str, token: &str) -> Result<Repository, String> {
    let clean = crate::shared_vault::parse_repo_full_name(full_name)
        .ok_or_else(|| "Invalid repository owner/name.".to_string())?;
    let (status, val) = github_get_json(&format!("{BASE_API}/repos/{clean}"), token)?;
    if status == 404 {
        return Err(format!("Repository '{clean}' not found on GitHub."));
    }
    if !(200..300).contains(&status) {
        return Err(format!("GitHub returned HTTP {status}."));
    }
    let repo: Repository =
        serde_json::from_value(val).map_err(|e| format!("Invalid repository JSON: {e}"))?;
    Ok(map_raw_repo(repo, false))
}

#[derive(Debug, Deserialize, Default)]
#[serde(default)]
struct RawRelease {
    tag_name: String,
    name: Option<String>,
    published_at: Option<String>,
    html_url: Option<String>,
    body: Option<String>,
    assets: Vec<ReleaseAsset>,
}

pub fn decode_base64_utf8(encoded: &str) -> Option<String> {
    let clean: String = encoded.chars().filter(|c| !c.is_whitespace()).collect();
    let bytes = clean.as_bytes();
    let mut out = Vec::with_capacity((bytes.len() * 3) / 4);

    let decode_char = |b: u8| -> Option<u8> {
        match b {
            b'A'..=b'Z' => Some(b - b'A'),
            b'a'..=b'z' => Some(b - b'a' + 26),
            b'0'..=b'9' => Some(b - b'0' + 52),
            b'+' | b'-' => Some(62),
            b'/' | b'_' => Some(63),
            b'=' => Some(0),
            _ => None,
        }
    };

    let mut i = 0;
    while i < bytes.len() {
        if i + 3 >= bytes.len() {
            break;
        }
        let b0 = decode_char(bytes[i])?;
        let b1 = decode_char(bytes[i + 1])?;
        let b2 = decode_char(bytes[i + 2])?;
        let b3 = decode_char(bytes[i + 3])?;

        let triple = ((b0 as u32) << 18) | ((b1 as u32) << 12) | ((b2 as u32) << 6) | (b3 as u32);

        out.push(((triple >> 16) & 0xFF) as u8);
        if bytes[i + 2] != b'=' {
            out.push(((triple >> 8) & 0xFF) as u8);
        }
        if bytes[i + 3] != b'=' {
            out.push((triple & 0xFF) as u8);
        }
        i += 4;
    }
    String::from_utf8(out).ok()
}

pub fn extract_readme_text(raw_text: &str) -> String {
    let trimmed = raw_text.trim();
    if trimmed.is_empty() {
        return String::new();
    }
    if trimmed.starts_with('{') && trimmed.ends_with('}') {
        if let Ok(v) = serde_json::from_str::<serde_json::Value>(trimmed) {
            if v.get("encoding").and_then(|e| e.as_str()) == Some("base64") {
                if let Some(content_str) = v.get("content").and_then(|c| c.as_str()) {
                    return decode_base64_utf8(content_str).unwrap_or_default();
                }
            }
        }
    }
    trimmed.to_string()
}

pub fn fetch_repo_detail_bundle(
    repo_opt: Option<Repository>,
    full_name: &str,
    token: &str,
) -> Result<RepoDetailBundle, String> {
    let clean_slug = crate::shared_vault::parse_repo_full_name(full_name)
        .ok_or_else(|| "Invalid repository name.".to_string())?;

    let cache_key = clean_slug.to_lowercase();
    if let Ok(guard) = bundle_cache().lock() {
        if let Some((ts, cached)) = guard.get(&cache_key) {
            if ts.elapsed() < Duration::from_secs(600) {
                return Ok(cached.clone());
            }
        }
    }

    let mut repo = match repo_opt {
        Some(r) if r.full_name.eq_ignore_ascii_case(&clean_slug) => r,
        _ => fetch_repo_by_full_name(&clean_slug, token)?,
    };

    // Fetch README, releases, starred status, and watch subscription IN PARALLEL (4x faster)
    let has_auth = !sanitize_token(token).is_empty();
    let (readme_res, releases_res, starred_res, watched_res) = std::thread::scope(|s| {
        let readme_url = format!("{BASE_API}/repos/{clean_slug}/readme");
        let rel_url = format!("{BASE_API}/repos/{clean_slug}/releases?per_page=10");
        let star_url = format!("{BASE_API}/user/starred/{clean_slug}");
        let sub_url = format!("{BASE_API}/repos/{clean_slug}/subscription");

        let h_readme = s.spawn(move || github_get_text(&readme_url, token, "application/vnd.github.v3.raw"));
        let h_releases = s.spawn(move || github_get_json(&rel_url, token));
        let h_star = s.spawn(move || {
            if has_auth {
                matches!(github_get_json(&star_url, token), Ok((204, _)))
            } else {
                false
            }
        });
        let h_watch = s.spawn(move || {
            if has_auth {
                match github_get_json(&sub_url, token) {
                    Ok((st, v)) if (200..300).contains(&st) => {
                        v.get("subscribed").and_then(|b| b.as_bool()).unwrap_or(false)
                    }
                    _ => false,
                }
            } else {
                false
            }
        });

        (
            h_readme.join().ok(),
            h_releases.join().ok(),
            h_star.join().unwrap_or(false),
            h_watch.join().unwrap_or(false),
        )
    });

    let mut readme_markdown = match readme_res {
        Some(Ok((s, txt))) if (200..300).contains(&s) => extract_readme_text(&txt),
        _ => String::new(),
    };
    if readme_markdown.is_empty() {
        let raw_agent = shared_agent();
        let default_br = if repo.default_branch.trim().is_empty() {
            "main"
        } else {
            repo.default_branch.trim()
        };
        let mut branches = vec![default_br];
        for br in ["main", "master", "dev", "develop"] {
            if !branches.contains(&br) {
                branches.push(br);
            }
        }

        let candidates = [
            "README.md",
            "readme.md",
            "README.zh-CN.md",
            "README_zh.md",
            "README.ja.md",
            "README.ko.md",
            "README.ru.md",
            "README.rst",
        ];
        'raw_loop: for br in branches {
            for fname in candidates {
                let raw_url = format!("https://raw.githubusercontent.com/{clean_slug}/{br}/{fname}");
                match raw_agent.get(&raw_url).set("User-Agent", UA).call() {
                    Ok(resp) => {
                        if (200..300).contains(&resp.status()) {
                            let txt = read_bounded_utf8(resp, 256 * 1024);
                            let extracted = extract_readme_text(&txt);
                            if !extracted.trim().is_empty() {
                                readme_markdown = extracted;
                                break 'raw_loop;
                            }
                        }
                    }
                    Err(ureq::Error::Status(_, _)) => {
                        // File does not exist at this path (e.g. 404); try next candidate
                    }
                    Err(_) => {
                        // Network transport error (offline/timeout): abort fallback immediately
                        break 'raw_loop;
                    }
                }
            }
        }
    }
    if readme_markdown.is_empty() {
        readme_markdown = repo.description.clone().unwrap_or_default();
    }

    let mut releases = Vec::new();
    let mut apk_assets = Vec::new();
    if let Some(Ok((s, val))) = releases_res {
        if (200..300).contains(&s) {
            if let Ok(raw_list) = serde_json::from_value::<Vec<RawRelease>>(val) {
                for rr in raw_list {
                    let tag = rr.tag_name.clone();
                    let rel_name = rr.name.unwrap_or_else(|| tag.clone());
                    let pub_at = rr.published_at.unwrap_or_default();
                    let mapped_assets: Vec<ReleaseAsset> = rr
                        .assets
                        .into_iter()
                        .map(|mut a| {
                            let lower = a.name.to_lowercase();
                            let is_apk = lower.ends_with(".apk")
                                || lower.ends_with(".xapk")
                                || lower.ends_with(".aab")
                                || a.content_type == "application/vnd.android.package-archive";
                            a.is_apk = is_apk;
                            a.release_tag = Some(tag.clone());
                            a.release_name = Some(rel_name.clone());
                            a.release_url = rr.html_url.clone();
                            a.published_at = Some(pub_at.clone());
                            if is_apk {
                                apk_assets.push(a.clone());
                            }
                            a
                        })
                        .collect();

                    releases.push(LatestRelease {
                        tag_name: tag,
                        name: rel_name,
                        published_at: pub_at,
                        html_url: rr.html_url,
                        body: rr.body,
                        assets: mapped_assets,
                    });
                }
            }
        }
    }

    if !apk_assets.is_empty() {
        repo.has_apks = true;
        repo.apk_count = Some(apk_assets.len() as u32);
    }
    if repo.latest_release.is_none() {
        repo.latest_release = releases.first().cloned();
    }

    let summary = parse_readme_summary(&readme_markdown, &repo);
    let bundle = RepoDetailBundle {
        repo,
        readme_markdown,
        summary,
        releases,
        apk_assets,
        viewer_has_starred: starred_res,
        viewer_is_watching: watched_res,
    };

    if let Ok(mut guard) = bundle_cache().lock() {
        bounded_cache_insert(&mut guard, cache_key, bundle.clone(), Duration::from_secs(600), 40);
    }

    Ok(bundle)
}

pub fn fetch_readme_summary_fast(repo: &Repository, token: &str) -> ReadmeSummary {
    let key = repo.full_name.to_lowercase();
    if let Ok(guard) = summary_cache().lock() {
        if let Some((ts, cached)) = guard.get(&key) {
            if ts.elapsed() < Duration::from_secs(900) {
                return cached.clone();
            }
        }
    }
    if let Ok(guard) = bundle_cache().lock() {
        if let Some((ts, b)) = guard.get(&key) {
            if ts.elapsed() < Duration::from_secs(600) {
                return b.summary.clone();
            }
        }
    }

    let branch = if repo.default_branch.trim().is_empty() {
        "main"
    } else {
        repo.default_branch.as_str()
    };
    let raw_url = format!(
        "https://raw.githubusercontent.com/{}/{}/README.md",
        repo.full_name, branch
    );

    let agent = shared_agent();
    let mut md = String::new();
    if let Ok(resp) = agent.get(&raw_url).set("User-Agent", UA).call() {
        md = read_bounded_utf8(resp, 24 * 1024);
    }

    if md.trim().is_empty() {
        if let Ok((s, txt)) = github_get_text(
            &format!("{BASE_API}/repos/{}/readme", repo.full_name),
            token,
            "application/vnd.github.v3.raw",
        ) {
            if (200..300).contains(&s) {
                md = txt.chars().take(24 * 1024).collect();
            }
        }
    }

    let summary = parse_readme_summary(&md, repo);
    if let Ok(mut guard) = summary_cache().lock() {
        bounded_cache_insert(&mut guard, key, summary.clone(), Duration::from_secs(900), 120);
    }
    summary
}

pub fn toggle_repo_star(full_name: &str, star: bool, token: &str) -> Result<bool, String> {
    let clean = crate::shared_vault::parse_repo_full_name(full_name)
        .ok_or_else(|| "Invalid repo name.".to_string())?;
    let method = if star { "PUT" } else { "DELETE" };
    let status = github_empty_action(method, &format!("{BASE_API}/user/starred/{clean}"), token)?;
    invalidate_bundle_cache(&clean);
    Ok((200..300).contains(&status) || status == 204 || status == 304)
}

pub fn toggle_repo_watch(full_name: &str, watch: bool, token: &str) -> Result<bool, String> {
    let clean = crate::shared_vault::parse_repo_full_name(full_name)
        .ok_or_else(|| "Invalid repo name.".to_string())?;
    let url = format!("{BASE_API}/repos/{clean}/subscription");
    let ok = if watch {
        let body = serde_json::json!({ "subscribed": true });
        let (status, _) = gist_request_json("PUT", &url, Some(&body), token)?;
        (200..300).contains(&status)
    } else {
        let status = github_empty_action("DELETE", &url, token)?;
        (200..300).contains(&status) || status == 204
    };
    invalidate_bundle_cache(&clean);
    Ok(ok)
}

pub fn fetch_user_starred_repos(token: &str) -> Result<Vec<Repository>, String> {
    let clean = sanitize_token(token);
    if clean.is_empty() {
        return Ok(Vec::new());
    }
    let (status, val) =
        github_get_json(&format!("{BASE_API}/user/starred?per_page=60"), &clean)?;
    if !(200..300).contains(&status) {
        return Err(format!("Could not fetch starred repos (HTTP {status})."));
    }
    let repos: Vec<Repository> = serde_json::from_value(val).unwrap_or_default();
    Ok(repos.into_iter().map(|r| map_raw_repo(r, false)).collect())
}

pub fn fetch_user_watched_repos(token: &str) -> Result<Vec<Repository>, String> {
    let clean = sanitize_token(token);
    if clean.is_empty() {
        return Ok(Vec::new());
    }
    let (status, val) =
        github_get_json(&format!("{BASE_API}/user/subscriptions?per_page=60"), &clean)?;
    if !(200..300).contains(&status) {
        return Err(format!("Could not fetch watched repos (HTTP {status})."));
    }
    let repos: Vec<Repository> = serde_json::from_value(val).unwrap_or_default();
    Ok(repos.into_iter().map(|r| map_raw_repo(r, false)).collect())
}

pub fn oauth_device_start(client_id: &str) -> Result<DeviceCodeSession, String> {
    let clean_id = client_id.trim();
    if clean_id.is_empty() {
        return Err("GitHub OAuth App Client ID is required.".into());
    }
    let agent = build_agent();
    let form = format!(
        "client_id={}&scope={}",
        encode_q(clean_id),
        encode_q("public_repo gist")
    );
    let resp = agent
        .post("https://github.com/login/device/code")
        .set("Accept", "application/json")
        .set("Content-Type", "application/x-www-form-urlencoded")
        .set("User-Agent", UA)
        .send_string(&form)
        .map_err(|e| e.to_string())?;
    let val = resp.into_json::<serde_json::Value>().unwrap_or_default();
    if let Some(err) = val.get("error").and_then(|v| v.as_str()) {
        let desc = val
            .get("error_description")
            .and_then(|v| v.as_str())
            .unwrap_or(err);
        return Err(desc.to_string());
    }
    Ok(DeviceCodeSession {
        device_code: val
            .get("device_code")
            .and_then(|v| v.as_str())
            .unwrap_or("")
            .into(),
        user_code: val
            .get("user_code")
            .and_then(|v| v.as_str())
            .unwrap_or("")
            .into(),
        verification_uri: val
            .get("verification_uri")
            .and_then(|v| v.as_str())
            .unwrap_or("https://github.com/login/device")
            .into(),
        expires_in: val.get("expires_in").and_then(|v| v.as_u64()).unwrap_or(900),
        interval: val.get("interval").and_then(|v| v.as_u64()).unwrap_or(5),
    })
}

pub fn oauth_device_poll(
    client_id: &str,
    device_code: &str,
    interval: u64,
) -> Result<DevicePollResult, String> {
    let agent = build_agent();
    let form = format!(
        "client_id={}&device_code={}&grant_type={}",
        encode_q(client_id.trim()),
        encode_q(device_code.trim()),
        encode_q("urn:ietf:params:oauth:grant-type:device_code")
    );
    let resp = agent
        .post("https://github.com/login/oauth/access_token")
        .set("Accept", "application/json")
        .set("Content-Type", "application/x-www-form-urlencoded")
        .set("User-Agent", UA)
        .send_string(&form)
        .map_err(|e| e.to_string())?;
    let val = resp.into_json::<serde_json::Value>().unwrap_or_default();
    if let Some(tok) = val.get("access_token").and_then(|v| v.as_str()) {
        return Ok(DevicePollResult {
            status: "authorized".into(),
            access_token: Some(tok.to_string()),
            next_interval_sec: interval,
            message: None,
        });
    }
    let err = val.get("error").and_then(|v| v.as_str()).unwrap_or("error");
    Ok(match err {
        "authorization_pending" => DevicePollResult {
            status: "pending".into(),
            access_token: None,
            next_interval_sec: interval,
            message: None,
        },
        "slow_down" => DevicePollResult {
            status: "slow_down".into(),
            access_token: None,
            next_interval_sec: val
                .get("interval")
                .and_then(|v| v.as_u64())
                .unwrap_or(interval + 5),
            message: None,
        },
        "expired_token" => DevicePollResult {
            status: "expired".into(),
            access_token: None,
            next_interval_sec: interval,
            message: Some("Code expired. Start a new login code.".into()),
        },
        "access_denied" => DevicePollResult {
            status: "denied".into(),
            access_token: None,
            next_interval_sec: interval,
            message: Some("Authorization was cancelled on GitHub.".into()),
        },
        _ => DevicePollResult {
            status: "error".into(),
            access_token: None,
            next_interval_sec: interval,
            message: Some(
                val.get("error_description")
                    .and_then(|v| v.as_str())
                    .unwrap_or(err)
                    .to_string(),
            ),
        },
    })
}

pub fn pull_personal_bookmarks_gist(token: &str) -> Result<Option<serde_json::Value>, String> {
    let clean = sanitize_token(token);
    if clean.is_empty() {
        return Err("Sign in to sync your Vault Gist.".into());
    }
    let (status, val) =
        gist_request_json("GET", &format!("{BASE_API}/gists?per_page=40"), None, &clean)?;
    if !(200..300).contains(&status) {
        return Err(format!("Could not list personal Gists (HTTP {status})."));
    }
    let Some(arr) = val.as_array() else {
        return Ok(None);
    };
    for g in arr {
        let has_file = g
            .get("files")
            .and_then(|f| f.as_object())
            .map(|o| o.contains_key(PERSONAL_GIST_FILENAME))
            .unwrap_or(false);
        if !has_file {
            continue;
        }
        if let Some(id) = g.get("id").and_then(|v| v.as_str()) {
            let (ds, dv) =
                gist_request_json("GET", &format!("{BASE_API}/gists/{id}"), None, &clean)?;
            if (200..300).contains(&ds) {
                if let Some(content) = dv
                    .get("files")
                    .and_then(|f| f.get(PERSONAL_GIST_FILENAME))
                    .and_then(|f| f.get("content"))
                    .and_then(|c| c.as_str())
                {
                    if let Ok(parsed) = serde_json::from_str::<serde_json::Value>(content) {
                        return Ok(Some(serde_json::json!({
                            "gist_id": id,
                            "payload": parsed
                        })));
                    }
                }
            }
        }
    }
    Ok(None)
}

pub fn push_personal_bookmarks_gist(
    token: &str,
    gist_id: Option<&str>,
    payload: &serde_json::Value,
) -> Result<String, String> {
    let clean = sanitize_token(token);
    if clean.is_empty() {
        return Err("Sign in to sync your Vault Gist.".into());
    }
    let body = serde_json::json!({
        "description": PERSONAL_GIST_DESC,
        "public": false,
        "files": {
            PERSONAL_GIST_FILENAME: {
                "content": serde_json::to_string_pretty(payload).unwrap_or_default()
            }
        }
    });
    if let Some(gid) = gist_id.filter(|s| !s.trim().is_empty()) {
        let (s, _) =
            gist_request_json("PATCH", &format!("{BASE_API}/gists/{gid}"), Some(&body), &clean)?;
        if (200..300).contains(&s) {
            return Ok(gid.to_string());
        }
    }
    let (s, val) = gist_request_json("POST", &format!("{BASE_API}/gists"), Some(&body), &clean)?;
    if !(200..300).contains(&s) {
        return Err(format!("Could not write Vault Gist (HTTP {s})."));
    }
    Ok(val
        .get("id")
        .and_then(|v| v.as_str())
        .unwrap_or("")
        .to_string())
}

pub fn publish_public_gist(
    token: &str,
    filename: &str,
    description: &str,
    content: &str,
) -> Result<(String, String), String> {
    let clean = sanitize_token(token);
    if clean.is_empty() {
        return Err("Sign in to publish a Public Awesome-List Gist.".into());
    }
    let clean_name: String = filename
        .trim()
        .chars()
        .map(|c| {
            if c.is_ascii_alphanumeric() || matches!(c, '.' | '_' | '-') {
                c
            } else {
                '-'
            }
        })
        .collect();
    let safe_name = if clean_name.is_empty() {
        "awesome-onegitvault.md".to_string()
    } else if clean_name.to_lowercase().ends_with(".md") {
        clean_name
    } else {
        format!("{clean_name}.md")
    };
    let body = serde_json::json!({
        "description": description.trim(),
        "public": true,
        "files": {
            safe_name: {
                "content": content
            }
        }
    });
    let (s, val) = gist_request_json("POST", &format!("{BASE_API}/gists"), Some(&body), &clean)?;
    if !(200..300).contains(&s) {
        return Err(format!("Could not publish public Gist (HTTP {s}). Check 'gist' token scope."));
    }
    let gid = val.get("id").and_then(|v| v.as_str()).unwrap_or("").to_string();
    let html_url = val
        .get("html_url")
        .and_then(|v| v.as_str())
        .map(|u| u.to_string())
        .unwrap_or_else(|| format!("https://gist.github.com/{gid}"));
    Ok((gid, html_url))
}

pub fn find_repo_for_installed_app(
    package_name: &str,
    app_label: &str,
    known_slug: Option<&str>,
    token: &str,
) -> Option<Repository> {
    if let Some(slug) = known_slug.filter(|s| !s.trim().is_empty()) {
        if let Ok(r) = fetch_repo_by_full_name(slug, token) {
            return Some(r);
        }
    }
    let label_clean: String = app_label
        .trim()
        .chars()
        .filter(|c| c.is_alphanumeric() || *c == ' ' || *c == '-')
        .collect();
    let pkg_tail = package_name
        .split('.')
        .next_back()
        .unwrap_or("")
        .trim();
    let search_term = if label_clean.len() >= 3 {
        format!("{label_clean} topic:android")
    } else if pkg_tail.len() >= 3 {
        format!("{pkg_tail} topic:android")
    } else {
        return None;
    };
    if let Ok((repos, _)) = query_github_search_once(&search_term, "stars", 1, 5, true, true, token) {
        let pkg_lower = package_name.to_lowercase();
        let norm_label: String = label_clean
            .to_lowercase()
            .chars()
            .filter(|c| c.is_ascii_alphanumeric())
            .collect();
        return repos.into_iter().find(|r| {
            let rn: String = r
                .name
                .to_lowercase()
                .chars()
                .filter(|c| c.is_ascii_alphanumeric())
                .collect();
            let ro: String = r
                .owner
                .login
                .to_lowercase()
                .chars()
                .filter(|c| c.is_ascii_alphanumeric())
                .collect();
            rn == norm_label
                || (!norm_label.is_empty() && rn.contains(&norm_label))
                || (!rn.is_empty() && pkg_lower.contains(&rn))
                || (!ro.is_empty() && pkg_lower.contains(&ro) && r.stargazers_count >= 25)
        });
    }
    None
}

pub fn parse_semver(v: &str) -> [u32; 3] {
    let clean = v.trim().trim_start_matches(['v', 'V']);
    let mut parts = [0u32; 3];
    for (idx, seg) in clean.split('.').take(3).enumerate() {
        let digits: String = seg.chars().take_while(|c| c.is_ascii_digit()).collect();
        parts[idx] = digits.parse::<u32>().unwrap_or(0);
    }
    parts
}

pub fn compare_semver(a: &str, b: &str) -> i8 {
    let pa = parse_semver(a);
    let pb = parse_semver(b);
    for i in 0..3 {
        if pa[i] > pb[i] {
            return 1;
        }
        if pa[i] < pb[i] {
            return -1;
        }
    }
    0
}

pub fn is_trusted_release_asset_url(raw_url: &str) -> bool {
    let Ok(parsed) = url::Url::parse(raw_url.trim()) else {
        return false;
    };
    if parsed.scheme() != "https" {
        return false;
    }
    let host = parsed.host_str().unwrap_or("").to_lowercase();
    matches!(
        host.as_str(),
        "github.com"
            | "objects.githubusercontent.com"
            | "release-assets.githubusercontent.com"
            | "github-releases.githubusercontent.com"
    )
}

pub fn check_app_update(current_version: &str, token: &str) -> Result<AppUpdateInfo, String> {
    let url = format!("{BASE_API}/repos/VKaddala/OneGitVault/releases?per_page=10");
    let (status, val) = github_get_json(&url, token)?;
    if !(200..300).contains(&status) {
        return Err(format!("GitHub API returned {status}"));
    }
    let releases = val.as_array().cloned().unwrap_or_default();
    for rel in releases {
        let tag = rel.get("tag_name").and_then(|v| v.as_str()).unwrap_or("");
        let assets: Vec<ReleaseAsset> = rel
            .get("assets")
            .cloned()
            .and_then(|v| serde_json::from_value(v).ok())
            .unwrap_or_default();
        if let Some(apk) = assets.into_iter().find(|a| {
            a.name.to_lowercase().ends_with(".apk")
                && is_trusted_release_asset_url(&a.browser_download_url)
        }) {
            let latest_clean = tag.trim_start_matches(['v', 'V']).to_string();
            let has_update = compare_semver(&latest_clean, current_version) > 0;
            return Ok(AppUpdateInfo {
                has_update,
                current_version: current_version.to_string(),
                latest_version: latest_clean,
                release_name: rel
                    .get("name")
                    .and_then(|v| v.as_str())
                    .unwrap_or(tag)
                    .to_string(),
                release_body: rel
                    .get("body")
                    .and_then(|v| v.as_str())
                    .unwrap_or("")
                    .to_string(),
                published_at: rel
                    .get("published_at")
                    .and_then(|v| v.as_str())
                    .unwrap_or("")
                    .to_string(),
                release_url: rel
                    .get("html_url")
                    .and_then(|v| v.as_str())
                    .unwrap_or("https://github.com/VKaddala/OneGitVault/releases")
                    .to_string(),
                apk_download_url: Some(apk.browser_download_url),
                apk_name: Some(apk.name),
                apk_size: Some(apk.size),
                apk_digest: apk.digest,
            });
        }
    }
    Ok(AppUpdateInfo {
        has_update: false,
        current_version: current_version.to_string(),
        latest_version: current_version.to_string(),
        release_name: "Up to date".into(),
        release_body: String::new(),
        published_at: String::new(),
        release_url: "https://github.com/VKaddala/OneGitVault/releases".into(),
        apk_download_url: None,
        apk_name: None,
        apk_size: None,
        apk_digest: None,
    })
}

pub fn check_vault_latest_releases(
    full_names: &[String],
    token: &str,
) -> Vec<serde_json::Value> {
    let mut seen = HashSet::new();
    let mut out = Vec::new();
    for slug in full_names.iter().take(20) {
        let Some(clean) = crate::shared_vault::parse_repo_full_name(slug) else {
            continue;
        };
        if !seen.insert(clean.to_lowercase()) {
            continue;
        }
        if let Ok((status, val)) = github_get_json(
            &format!("{BASE_API}/repos/{clean}/releases/latest"),
            token,
        ) {
            if (200..300).contains(&status) {
                let tag = val
                    .get("tag_name")
                    .and_then(|v| v.as_str())
                    .unwrap_or("")
                    .to_string();
                if !tag.is_empty() {
                    let has_apk = val
                        .get("assets")
                        .and_then(|a| a.as_array())
                        .map(|arr| {
                            arr.iter().any(|item| {
                                item.get("name")
                                    .and_then(|n| n.as_str())
                                    .map(|s| s.to_lowercase().ends_with(".apk"))
                                    .unwrap_or(false)
                            })
                        })
                        .unwrap_or(false);
                    out.push(serde_json::json!({
                        "full_name": clean,
                        "tag_name": tag,
                        "published_at": val.get("published_at").and_then(|v| v.as_str()).unwrap_or(""),
                        "html_url": val.get("html_url").and_then(|v| v.as_str()).unwrap_or(""),
                        "has_apk": has_apk,
                    }));
                }
            }
        }
    }
    out
}

pub fn needs_translation(text: &str) -> bool {
    let trimmed = text.trim();
    if trimmed.len() < 2 || trimmed.is_ascii() {
        return false;
    }
    let mut accented_latin = 0usize;
    for ch in trimmed.chars() {
        let code = ch as u32;
        let is_non_latin_script = matches!(
            code,
            0x3040..=0x30FF
                | 0x3400..=0x4DBF
                | 0x4E00..=0x9FFF
                | 0xF900..=0xFAFF
                | 0x1100..=0x11FF
                | 0x3130..=0x318F
                | 0xAC00..=0xD7AF
                | 0x0400..=0x04FF
                | 0x0600..=0x06FF
                | 0x0900..=0x097F
                | 0x0E00..=0x0E7F
                | 0x0590..=0x05FF
                | 0x0370..=0x03FF
                | 0x1E00..=0x1EFF
        );
        if is_non_latin_script {
            return true;
        }
        if matches!(code, 0x00C0..=0x024F) && !matches!(code, 0x00D7 | 0x00F7) {
            accented_latin += 1;
            if accented_latin >= 4 {
                return true;
            }
        }
    }
    false
}

fn parse_gtx_json(val: &serde_json::Value) -> Option<String> {
    let sentences = val.get(0).and_then(|v| v.as_array())?;
    let mut out = String::new();
    for seg in sentences {
        if let Some(part) = seg.as_array().and_then(|a| a.first()).and_then(|s| s.as_str()) {
            out.push_str(part);
        }
    }
    let cleaned = out.trim();
    if cleaned.is_empty() {
        None
    } else {
        Some(cleaned.to_string())
    }
}

fn translate_chunk_http(chunk: &str) -> Option<String> {
    let agent = translate_agent();
    let encoded = encode_q(chunk);

    // Primary: Google Translate GTX POST (no URL query length cap, fast single round-trip)
    let form_body = format!("q={encoded}");
    if let Ok(resp) = agent
        .post("https://translate.googleapis.com/translate_a/single?client=gtx&sl=auto&tl=en&dt=t")
        .set("Content-Type", "application/x-www-form-urlencoded;charset=UTF-8")
        .set("User-Agent", UA)
        .send_string(&form_body)
    {
        if let Ok(val) = resp.into_json::<serde_json::Value>() {
            if let Some(res) = parse_gtx_json(&val) {
                return Some(res);
            }
        }
    }

    // Fallback: Bounded GET on Clients5 Anycast Edge
    if encoded.len() <= 1_450 {
        let primary_url = format!(
            "https://clients5.google.com/translate_a/t?client=dict-chrome-ex&sl=auto&tl=en&q={encoded}"
        );
        if let Ok(resp) = agent.get(&primary_url).set("User-Agent", UA).call() {
            if let Ok(val) = resp.into_json::<serde_json::Value>() {
                if let Some(arr) = val.as_array() {
                    let mut joined = String::new();
                    for item in arr {
                        if let Some(s) = item.as_str() {
                            joined.push_str(s);
                        } else if let Some(inner) =
                            item.as_array().and_then(|a| a.first()).and_then(|s| s.as_str())
                        {
                            joined.push_str(inner);
                        }
                    }
                    let cleaned = joined.trim();
                    if !cleaned.is_empty() {
                        return Some(cleaned.to_string());
                    }
                }
            }
        }
    }
    None
}

fn split_bounded_chunks(text: &str, max_bytes: usize) -> Vec<String> {
    if text.len() <= max_bytes {
        return vec![text.to_string()];
    }
    let mut chunks = Vec::new();
    let mut cur = String::new();
    for line in text.lines() {
        if !cur.is_empty() && cur.len() + line.len() + 1 > max_bytes {
            chunks.push(std::mem::take(&mut cur));
        }
        if line.len() > max_bytes {
            let mut slice_start = 0usize;
            for (byte_idx, _) in line.char_indices() {
                if byte_idx > slice_start && byte_idx - slice_start >= max_bytes {
                    chunks.push(line[slice_start..byte_idx].to_string());
                    slice_start = byte_idx;
                }
            }
            if slice_start < line.len() {
                chunks.push(line[slice_start..].to_string());
            }
        } else {
            if !cur.is_empty() {
                cur.push('\n');
            }
            cur.push_str(line);
        }
    }
    if !cur.is_empty() {
        chunks.push(cur);
    }
    chunks
}

fn translate_paragraph_bounded(para: &str) -> Option<String> {
    let subchunks = split_bounded_chunks(para, 1_400);
    if subchunks.len() == 1 {
        return translate_chunk_http(&subchunks[0]);
    }
    let mut out = Vec::with_capacity(subchunks.len());
    let mut any_ok = false;
    for chunk in subchunks {
        if needs_translation(&chunk) {
            if let Some(tr) = translate_chunk_http(&chunk) {
                out.push(tr);
                any_ok = true;
                continue;
            }
        }
        out.push(chunk);
    }
    if any_ok {
        Some(out.join("\n"))
    } else {
        None
    }
}

/// Fast single-round-trip batch translation for Spotlight cards (headline + highlights).
pub fn translate_texts_batch(texts: &[String]) -> (Vec<String>, bool) {
    let cleaned: Vec<String> = texts
        .iter()
        .map(|s| s.replace(['\r', '\n'], " ").trim().to_string())
        .collect();
    if cleaned.iter().all(|s| !needs_translation(s)) {
        return (cleaned, false);
    }
    let cache_key = format!("trb|{}", cleaned.join("\n"));
    if let Ok(guard) = translate_cache().lock() {
        if let Some((ts, cached)) = guard.get(&cache_key) {
            if ts.elapsed() < Duration::from_secs(900) {
                let parts: Vec<String> = cached.lines().map(|l| l.to_string()).collect();
                if parts.len() == cleaned.len() {
                    return (parts, true);
                }
            }
        }
    }

    let combined = cleaned.join("\n");
    if let Some(tr) = translate_chunk_http(&combined) {
        let lines: Vec<String> = tr.lines().map(|l| l.trim().to_string()).collect();
        if lines.len() == cleaned.len() {
            if let Ok(mut guard) = translate_cache().lock() {
                bounded_cache_insert(&mut guard, cache_key, tr, Duration::from_secs(900), 60);
            }
            return (lines, true);
        }
    }

    // Exact-count fallback if server merged a line: translate items concurrently in one scoped batch
    let out: Vec<Mutex<Option<String>>> = (0..cleaned.len()).map(|_| Mutex::new(None)).collect();
    std::thread::scope(|s| {
        for (idx, item) in cleaned.iter().enumerate() {
            if needs_translation(item) {
                let slot = &out[idx];
                s.spawn(move || {
                    if let Some(tr) = translate_chunk_http(item) {
                        if let Ok(mut g) = slot.lock() {
                            *g = Some(tr);
                        }
                    }
                });
            }
        }
    });
    let mut did_any = false;
    let final_vec: Vec<String> = cleaned
        .iter()
        .enumerate()
        .map(|(i, orig)| {
            if let Ok(g) = out[i].lock() {
                if let Some(tr) = g.as_ref() {
                    did_any = true;
                    return tr.clone();
                }
            }
            orig.clone()
        })
        .collect();
    if did_any {
        if let Ok(mut guard) = translate_cache().lock() {
            bounded_cache_insert(&mut guard, cache_key, final_vec.join("\n"), Duration::from_secs(900), 60);
        }
    }
    (final_vec, did_any)
}

pub fn translate_markdown_to_english(markdown: &str) -> (String, bool) {
    let clean_input = if markdown.contains('\0') {
        markdown.replace('\0', "")
    } else {
        markdown.to_string()
    };
    let bounded_md: &str = if clean_input.len() > 80_000 {
        let mut end = 80_000;
        while end > 0 && !clean_input.is_char_boundary(end) {
            end -= 1;
        }
        &clean_input[..end]
    } else {
        &clean_input
    };

    if !needs_translation(bounded_md) {
        return (bounded_md.to_string(), false);
    }

    let head: String = bounded_md.chars().take(64).collect();
    let cache_key = format!("tr|{}|{}", bounded_md.len(), head);
    if let Ok(guard) = translate_cache().lock() {
        if let Some((ts, cached)) = guard.get(&cache_key) {
            if ts.elapsed() < Duration::from_secs(900) {
                return (cached.clone(), true);
            }
        }
    }

    // Preserve fenced code blocks cleanly so code never gets altered
    let mut code_blocks: Vec<String> = Vec::new();
    let mut masked = String::with_capacity(bounded_md.len());
    let mut cursor = 0usize;
    let bytes = bounded_md.as_bytes();
    while cursor < bytes.len() {
        if let Some(start_rel) = bounded_md[cursor..].find("```") {
            let abs_start = cursor + start_rel;
            masked.push_str(&bounded_md[cursor..abs_start]);
            if let Some(end_rel) = bounded_md[abs_start + 3..].find("```") {
                let abs_end = abs_start + 3 + end_rel + 3;
                let idx = code_blocks.len();
                code_blocks.push(bounded_md[abs_start..abs_end].to_string());
                masked.push_str(&format!("__OGV_CODE_{idx}__"));
                cursor = abs_end;
            } else {
                masked.push_str(&bounded_md[abs_start..]);
                break;
            }
        } else {
            masked.push_str(&bounded_md[cursor..]);
            break;
        }
    }

    let paragraphs: Vec<String> = masked
        .split("\n\n")
        .take(55)
        .map(|s| s.to_string())
        .collect();
    let mut translated_paras = paragraphs.clone();

    // Batch consecutive non-English paragraphs up to ~1,350 bytes so a whole README translates in ~3-5 POST calls!
    struct ParaBatch {
        indices: Vec<usize>,
        combined: String,
    }
    let mut batches: Vec<ParaBatch> = Vec::new();
    let mut cur_indices: Vec<usize> = Vec::new();
    let mut cur_buf = String::new();

    for (idx, p) in paragraphs.iter().enumerate() {
        let translatable = !p.contains("__OGV_CODE_") && needs_translation(p);
        if !translatable {
            if !cur_indices.is_empty() {
                batches.push(ParaBatch {
                    indices: std::mem::take(&mut cur_indices),
                    combined: std::mem::take(&mut cur_buf),
                });
            }
            continue;
        }
        if !cur_buf.is_empty() && cur_buf.len() + p.len() + 2 > 1_350 {
            batches.push(ParaBatch {
                indices: std::mem::take(&mut cur_indices),
                combined: std::mem::take(&mut cur_buf),
            });
        }
        if !cur_buf.is_empty() {
            cur_buf.push_str("\n\n");
        }
        cur_buf.push_str(p);
        cur_indices.push(idx);
    }
    if !cur_indices.is_empty() {
        batches.push(ParaBatch {
            indices: cur_indices,
            combined: cur_buf,
        });
    }

    if batches.is_empty() {
        return (bounded_md.to_string(), false);
    }

    // Bounded 6-worker pool translates batched README chunks concurrently (~3-5x faster)
    let worker_count = batches.len().min(6);
    let queue = Mutex::new(batches.into_iter());
    let results: Mutex<Vec<(Vec<usize>, Option<String>)>> = Mutex::new(Vec::new());
    std::thread::scope(|s| {
        for _ in 0..worker_count {
            s.spawn(|| {
                let _ = std::panic::catch_unwind(std::panic::AssertUnwindSafe(|| loop {
                    let next = queue.lock().ok().and_then(|mut q| q.next());
                    let Some(batch) = next else {
                        break;
                    };
                    let translated = if batch.indices.len() == 1 && batch.combined.len() > 1_400 {
                        translate_paragraph_bounded(&batch.combined)
                    } else {
                        translate_chunk_http(&batch.combined)
                    };
                    if let Ok(mut out) = results.lock() {
                        out.push((batch.indices, translated));
                    }
                }));
            });
        }
    });

    let mut did_translate = false;
    if let Ok(done) = results.into_inner() {
        for (indices, maybe_tr) in done {
            let Some(tr) = maybe_tr else {
                continue;
            };
            did_translate = true;
            if indices.len() == 1 {
                translated_paras[indices[0]] = tr;
            } else {
                let parts: Vec<&str> = tr.split("\n\n").collect();
                if parts.len() == indices.len() {
                    for (slot_idx, orig_idx) in indices.iter().enumerate() {
                        translated_paras[*orig_idx] = parts[slot_idx].to_string();
                    }
                } else {
                    translated_paras[indices[0]] = tr;
                    for &extra_idx in indices.iter().skip(1) {
                        translated_paras[extra_idx].clear();
                    }
                }
            }
        }
    }

    let mut restored = translated_paras
        .into_iter()
        .filter(|s| !s.is_empty())
        .collect::<Vec<_>>()
        .join("\n\n");
    for (idx, block) in code_blocks.iter().enumerate() {
        restored = restored.replace(&format!("__OGV_CODE_{idx}__"), block);
    }
    if restored.contains('\0') {
        restored = restored.replace('\0', "");
    }

    if did_translate {
        if let Ok(mut guard) = translate_cache().lock() {
            bounded_cache_insert(&mut guard, cache_key, restored.clone(), Duration::from_secs(900), 40);
        }
    }

    (restored, did_translate)
}
