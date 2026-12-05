use crate::models::{LatestRelease, ReleaseAsset, RepoLicense, RepoOwner, Repository};
use crate::pb;
use prost::Message;
use serde::{Deserialize, Serialize};
use std::collections::{HashMap, HashSet};
use std::path::PathBuf;
use std::sync::{Mutex, OnceLock};
use std::time::{SystemTime, UNIX_EPOCH};

pub const TASTE_DIM: usize = 256;
pub const MAX_CORPUS_ENTRIES: usize = 1_200;
pub const MAX_FEED_INDICES: usize = 48;
pub const MAX_ETAG_ENTRIES: usize = 120;

const CORPUS_FILE_NAME: &str = "ogv_corpus_v1.pb";
const TASTE_FILE_NAME: &str = "ogv_taste_v1.pb";

#[derive(Debug, Clone)]
struct CorpusRecord {
    repo: Repository,
    last_seen_ms: u64,
    last_engaged_ms: u64,
    value_score: f32,
    pinned: bool,
    impressions: u32,
    verified_hits: u32,
}

#[derive(Debug, Clone)]
pub struct FeedIndexRecord {
    pub key: String,
    pub repo_ids: Vec<u64>,
    pub total_count: u64,
    pub has_more: bool,
    pub updated_ms: u64,
    pub etag: String,
    pub adaptive_ttl_secs: u32,
}

#[derive(Debug, Clone)]
pub struct EtagRecord {
    pub url: String,
    pub etag: String,
    pub body_json: String,
    pub updated_ms: u64,
    pub ttl_secs: u32,
}

#[derive(Debug, Clone, Serialize, Deserialize, Default)]
#[serde(default)]
pub struct CacheBrainTelemetry {
    pub corpus_repos: usize,
    pub pinned_repos: usize,
    pub verified_apk_repos: usize,
    pub indexed_tokens: usize,
    pub cached_feeds: usize,
    pub cached_etags: usize,
    pub total_events: u32,
    pub total_etags_saved: u32,
    pub total_coalesced_hits: u32,
    pub top_languages: Vec<String>,
    pub top_topics: Vec<String>,
    pub prefetch_order: Vec<String>,
    pub storage_bytes: u64,
}

#[derive(Debug, Clone, Serialize, Deserialize, Default)]
#[serde(default)]
pub struct AdaptivePrefetchPlan {
    pub ordered_tabs: Vec<String>,
    pub preferred_topics: Vec<String>,
    pub preferred_languages: Vec<String>,
}

struct TasteState {
    weights: Vec<f32>,
    lang_counts: HashMap<String, u32>,
    tab_counts: HashMap<String, u32>,
    category_counts: HashMap<String, u32>,
    topic_counts: HashMap<String, u32>,
    last_decay_ms: u64,
    total_events: u32,
    total_etags_saved: u32,
    total_coalesced_hits: u32,
}

impl Default for TasteState {
    fn default() -> Self {
        Self {
            weights: vec![0.0; TASTE_DIM],
            lang_counts: HashMap::new(),
            tab_counts: HashMap::new(),
            category_counts: HashMap::new(),
            topic_counts: HashMap::new(),
            last_decay_ms: now_ms(),
            total_events: 0,
            total_etags_saved: 0,
            total_coalesced_hits: 0,
        }
    }
}

pub struct CacheBrain {
    storage_dir: Option<PathBuf>,
    entries: HashMap<u64, CorpusRecord>,
    slug_to_id: HashMap<String, u64>,
    pinned_ids: HashSet<u64>,
    feeds: HashMap<String, FeedIndexRecord>,
    etags: HashMap<String, EtagRecord>,
    inverted: HashMap<String, Vec<(u64, f32)>>,
    taste: TasteState,
    dirty_corpus: bool,
    dirty_taste: bool,
}

impl Default for CacheBrain {
    fn default() -> Self {
        Self {
            storage_dir: None,
            entries: HashMap::new(),
            slug_to_id: HashMap::new(),
            pinned_ids: HashSet::new(),
            feeds: HashMap::new(),
            etags: HashMap::new(),
            inverted: HashMap::new(),
            taste: TasteState::default(),
            dirty_corpus: false,
            dirty_taste: false,
        }
    }
}

static BRAIN: OnceLock<Mutex<CacheBrain>> = OnceLock::new();

fn brain() -> &'static Mutex<CacheBrain> {
    BRAIN.get_or_init(|| Mutex::new(CacheBrain::default()))
}

fn now_ms() -> u64 {
    SystemTime::now()
        .duration_since(UNIX_EPOCH)
        .unwrap_or_default()
        .as_millis() as u64
}

fn stable_hash64(s: &str) -> u64 {
    let mut h: u64 = 0xcbf29ce484222325;
    for &b in s.as_bytes() {
        h ^= b as u64;
        h = h.wrapping_mul(0x100000001b3);
    }
    h
}

fn effective_repo_id(repo: &Repository) -> u64 {
    if repo.id > 0 {
        repo.id
    } else {
        let slug = repo.full_name.trim().to_lowercase();
        let h = stable_hash64(&slug) & 0x3FFF_FFFF_FFFF_FFFF;
        h.max(1)
    }
}

fn hash_feature(key: &str) -> (usize, f32) {
    let h = stable_hash64(key);
    let idx = (h as usize) % TASTE_DIM;
    let sign = if ((h >> 31) & 1) == 0 { 1.0 } else { -1.0 };
    (idx, sign)
}

fn is_stopword(w: &str) -> bool {
    matches!(
        w,
        "the"
            | "and"
            | "for"
            | "with"
            | "from"
            | "this"
            | "that"
            | "your"
            | "you"
            | "are"
            | "can"
            | "not"
            | "using"
            | "based"
            | "open"
            | "source"
            | "app"
            | "into"
            | "via"
            | "simple"
            | "built"
    )
}

fn tokenize_alnum_parts(raw: &str) -> Vec<String> {
    let mut tokens = Vec::new();
    let mut cur = String::new();
    for ch in raw.chars() {
        if ch.is_ascii_alphanumeric() {
            if ch.is_ascii_uppercase()
                && !cur.is_empty()
                && cur.chars().last().map(|c| c.is_ascii_lowercase()).unwrap_or(false)
            {
                if cur.len() >= 2 {
                    tokens.push(cur.to_lowercase());
                }
                cur.clear();
            }
            cur.push(ch);
        } else if !cur.is_empty() {
            if cur.len() >= 2 {
                tokens.push(cur.to_lowercase());
            }
            cur.clear();
        }
    }
    if cur.len() >= 2 {
        tokens.push(cur.to_lowercase());
    }
    tokens
}

fn repo_search_tokens(repo: &Repository) -> Vec<(String, f32)> {
    let mut weights: HashMap<String, f32> = HashMap::new();
    let mut add = |tok: String, w: f32| {
        if tok.len() >= 2 && !is_stopword(&tok) {
            weights
                .entry(tok)
                .and_modify(|cur| {
                    if w > *cur {
                        *cur = w;
                    }
                })
                .or_insert(w);
        }
    };

    let name_alnum: String = repo
        .name
        .chars()
        .filter(|c| c.is_ascii_alphanumeric())
        .flat_map(|c| c.to_lowercase())
        .collect();
    if name_alnum.len() >= 2 {
        add(name_alnum, 4.8);
    }
    for tok in tokenize_alnum_parts(&repo.name) {
        add(tok, 4.0);
    }
    for tok in tokenize_alnum_parts(&repo.owner.login) {
        add(tok, 2.2);
    }
    if let Some(lang) = &repo.language {
        let l = lang.trim().to_lowercase();
        if !l.is_empty() {
            add(l, 2.8);
        }
    }
    for topic in repo.topics.iter().take(12) {
        let lower_t = topic.trim().to_lowercase();
        if lower_t.len() >= 2 {
            add(lower_t.clone(), 3.2);
        }
        for tok in tokenize_alnum_parts(&lower_t) {
            add(tok, 2.6);
        }
    }
    if let Some(desc) = &repo.description {
        for tok in tokenize_alnum_parts(desc).into_iter().take(28) {
            add(tok, 1.2);
        }
    }
    if repo.has_apks
        || repo
            .latest_release
            .as_ref()
            .map(|r| r.assets.iter().any(|a| a.is_apk))
            .unwrap_or(false)
    {
        add("apk".to_string(), 2.5);
        add("android".to_string(), 2.0);
    }

    weights.into_iter().collect()
}

pub fn featurize_repo(repo: &Repository) -> Vec<(usize, f32)> {
    let mut sparse: HashMap<usize, f32> = HashMap::new();
    let mut push_feat = |name: &str, mag: f32| {
        let (idx, sign) = hash_feature(name);
        *sparse.entry(idx).or_insert(0.0) += sign * mag;
    };

    if let Some(lang) = &repo.language {
        let clean = lang.trim().to_lowercase();
        if !clean.is_empty() {
            push_feat(&format!("lang:{clean}"), 1.45);
        }
    }
    for topic in repo.topics.iter().take(10) {
        let t = topic.trim().to_lowercase();
        if !t.is_empty() {
            push_feat(&format!("topic:{t}"), 1.15);
        }
    }
    let mut seen_kw = HashSet::new();
    for tok in tokenize_alnum_parts(&repo.name)
        .into_iter()
        .chain(repo.description.as_deref().map(tokenize_alnum_parts).unwrap_or_default().into_iter().take(14))
    {
        if !is_stopword(&tok) && seen_kw.insert(tok.clone()) {
            push_feat(&format!("kw:{tok}"), 0.65);
        }
    }
    if repo.has_apks {
        push_feat("meta:has_apks", 1.0);
    }
    let pop_bucket = match repo.stargazers_count {
        s if s >= 25_000 => "pop:mega",
        s if s >= 3_000 => "pop:high",
        s if s >= 300 => "pop:mid",
        _ => "pop:rising",
    };
    push_feat(pop_bucket, 0.55);

    let norm = sparse.values().map(|v| v * v).sum::<f32>().sqrt();
    if norm > 1e-6 {
        for v in sparse.values_mut() {
            *v /= norm;
        }
    }
    sparse.into_iter().collect()
}

fn dot_taste(weights: &[f32], features: &[(usize, f32)]) -> f32 {
    let mut sum = 0.0_f32;
    for &(idx, val) in features {
        if let Some(&w) = weights.get(idx) {
            sum += w * val;
        }
    }
    sum
}

fn category_keywords(category_id: &str) -> Vec<&'static str> {
    match category_id {
        "media" => vec!["video", "music", "audio", "player", "stream", "youtube", "podcast", "iptv", "anime", "manga"],
        "tools" => vec!["tool", "utility", "file", "manager", "sync", "backup", "terminal", "ssh", "note", "markdown", "pdf"],
        "privacy" => vec!["privacy", "security", "password", "auth", "vpn", "adblock", "firewall", "dns", "encrypt", "foss"],
        "launchers" => vec!["launcher", "theme", "icon", "widget", "material", "wallpaper", "customization", "ui"],
        "ai-apps" | "ai" => vec!["ai", "llm", "ollama", "chat", "assistant", "voice", "whisper", "agent", "mcp"],
        "games" => vec!["game", "emulator", "retro", "gaming", "controller"],
        "android" | "android-app" | "android-apks" | "direct-apk" => vec!["android", "apk"],
        "mobile-app" | "mobile" => vec!["mobile", "flutter", "android", "react"],
        "devtools" | "systems" => vec!["cli", "rust", "compiler", "editor", "devtools", "terminal", "git"],
        "web" => vec!["web", "frontend", "react", "typescript", "nextjs", "vite"],
        _ => Vec::new(),
    }
}

impl CacheBrain {
    fn index_single_repo(&mut self, id: u64, repo: &Repository) {
        let slug = repo.full_name.trim().to_lowercase();
        if !slug.is_empty() {
            self.slug_to_id.insert(slug, id);
        }
        for (tok, w) in repo_search_tokens(repo) {
            let list = self.inverted.entry(tok).or_default();
            if let Some(existing) = list.iter_mut().find(|(rid, _)| *rid == id) {
                existing.1 = w;
            } else {
                list.push((id, w));
            }
        }
    }

    fn rebuild_inverted_index(&mut self) {
        self.inverted.clear();
        self.slug_to_id.clear();
        let pairs: Vec<(u64, Repository)> = self
            .entries
            .iter()
            .map(|(id, rec)| (*id, rec.repo.clone()))
            .collect();
        for (id, repo) in pairs {
            self.index_single_repo(id, &repo);
        }
    }

    fn apply_daily_decay(&mut self, ts_ms: u64) {
        if self.taste.last_decay_ms == 0 || ts_ms <= self.taste.last_decay_ms {
            self.taste.last_decay_ms = ts_ms;
            return;
        }
        let elapsed_ms = ts_ms - self.taste.last_decay_ms;
        if elapsed_ms < 3_600_000 {
            return;
        }
        let days = (elapsed_ms as f32 / 86_400_000.0).min(60.0);
        let factor = 0.96_f32.powf(days);
        for w in &mut self.taste.weights {
            *w *= factor;
        }
        self.taste.last_decay_ms = ts_ms;
        self.dirty_taste = true;
    }

    fn evict_corpus_if_needed(&mut self, now: u64) {
        if self.entries.len() <= MAX_CORPUS_ENTRIES {
            return;
        }
        let taste_w = &self.taste.weights;
        let mut scored: Vec<(u64, f32)> = self
            .entries
            .iter()
            .map(|(id, rec)| {
                let age_hours = (now.saturating_sub(rec.last_seen_ms) as f32) / 3_600_000.0;
                let recency = (-age_hours / 48.0).exp() * 2.0;
                let apk_bonus = if rec.repo.has_apks && rec.verified_hits > 0 { 2.5 } else { 0.0 };
                let taste_bonus = dot_taste(taste_w, &featurize_repo(&rec.repo)).max(0.0);
                let pin_bonus = if rec.pinned { 10_000.0 } else { 0.0 };
                (*id, pin_bonus + rec.value_score + apk_bonus + taste_bonus + recency)
            })
            .collect();
        scored.sort_by(|a, b| a.1.partial_cmp(&b.1).unwrap_or(std::cmp::Ordering::Equal));
        let drop_count = self.entries.len().saturating_sub(MAX_CORPUS_ENTRIES);
        let mut removed_any = false;
        for (id, score) in scored.into_iter().take(drop_count) {
            if score < 9_000.0 {
                self.entries.remove(&id);
                removed_any = true;
            }
        }
        if removed_any {
            self.rebuild_inverted_index();
        }
    }

    pub fn load_from_dir(&mut self, dir: PathBuf, pinned_ids: &[u64]) -> usize {
        let _ = std::fs::create_dir_all(&dir);
        self.storage_dir = Some(dir.clone());
        let corpus_path = dir.join(CORPUS_FILE_NAME);
        if let Ok(bytes) = std::fs::read(&corpus_path) {
            if let Ok(store) = pb::RepoCorpusStore::decode(bytes.as_slice()) {
                self.entries.clear();
                self.feeds.clear();
                self.etags.clear();
                for pe in store.entries {
                    if let Some(pr) = pe.repo {
                        let repo = pb_to_repo(pr);
                        let id = effective_repo_id(&repo);
                        self.entries.insert(
                            id,
                            CorpusRecord {
                                repo,
                                last_seen_ms: pe.last_seen_ms,
                                last_engaged_ms: pe.last_engaged_ms,
                                value_score: pe.value_score,
                                pinned: pe.pinned,
                                impressions: pe.impressions,
                                verified_hits: pe.verified_hits,
                            },
                        );
                    }
                }
                for pf in store.feeds {
                    self.feeds.insert(
                        pf.key.clone(),
                        FeedIndexRecord {
                            key: pf.key,
                            repo_ids: pf.repo_ids.into_iter().filter(|id| *id > 0).map(|id| id as u64).collect(),
                            total_count: pf.total_count,
                            has_more: pf.has_more,
                            updated_ms: pf.updated_ms,
                            etag: pf.etag,
                            adaptive_ttl_secs: pf.adaptive_ttl_secs,
                        },
                    );
                }
                for et in store.etags {
                    if !et.url.is_empty() && !et.etag.is_empty() {
                        self.etags.insert(
                            et.url.clone(),
                            EtagRecord {
                                url: et.url,
                                etag: et.etag,
                                body_json: et.body_json,
                                updated_ms: et.updated_ms,
                                ttl_secs: et.ttl_secs,
                            },
                        );
                    }
                }
                self.rebuild_inverted_index();
            }
        }

        let taste_path = dir.join(TASTE_FILE_NAME);
        if let Ok(bytes) = std::fs::read(&taste_path) {
            if let Ok(pt) = pb::TasteModelState::decode(bytes.as_slice()) {
                let mut w = pt.weights;
                w.resize(TASTE_DIM, 0.0);
                self.taste = TasteState {
                    weights: w,
                    lang_counts: pt.lang_counts,
                    tab_counts: pt.tab_counts,
                    category_counts: pt.category_counts,
                    topic_counts: pt.topic_counts,
                    last_decay_ms: if pt.last_decay_ms > 0 { pt.last_decay_ms } else { now_ms() },
                    total_events: pt.total_events,
                    total_etags_saved: pt.total_etags_saved,
                    total_coalesced_hits: pt.total_coalesced_hits,
                };
            }
        }

        self.pinned_ids.extend(pinned_ids.iter().copied());
        for (id, rec) in &mut self.entries {
            if self.pinned_ids.contains(id) {
                rec.pinned = true;
            } else if rec.pinned {
                self.pinned_ids.insert(*id);
            }
        }
        self.apply_daily_decay(now_ms());
        self.entries.len()
    }

    pub fn flush(&mut self) -> Result<u64, String> {
        let Some(dir) = self.storage_dir.clone() else {
            return Ok(0);
        };
        let _ = std::fs::create_dir_all(&dir);
        let mut total_bytes = 0u64;

        if self.dirty_corpus {
            let store = pb::RepoCorpusStore {
                version: 1,
                entries: self
                    .entries
                    .values()
                    .map(|rec| pb::CorpusEntry {
                        repo: Some(repo_to_pb(&rec.repo)),
                        last_seen_ms: rec.last_seen_ms,
                        last_engaged_ms: rec.last_engaged_ms,
                        value_score: rec.value_score,
                        pinned: rec.pinned,
                        impressions: rec.impressions,
                        verified_hits: rec.verified_hits,
                    })
                    .collect(),
                feeds: self
                    .feeds
                    .values()
                    .map(|f| pb::FeedIndexList {
                        key: f.key.clone(),
                        repo_ids: f.repo_ids.iter().map(|id| *id as i64).collect(),
                        total_count: f.total_count,
                        has_more: f.has_more,
                        updated_ms: f.updated_ms,
                        etag: f.etag.clone(),
                        adaptive_ttl_secs: f.adaptive_ttl_secs,
                    })
                    .collect(),
                etags: self
                    .etags
                    .values()
                    .map(|e| pb::EtagCacheEntry {
                        url: e.url.clone(),
                        etag: e.etag.clone(),
                        body_json: e.body_json.clone(),
                        updated_ms: e.updated_ms,
                        ttl_secs: e.ttl_secs,
                    })
                    .collect(),
            };
            let encoded = store.encode_to_vec();
            total_bytes += encoded.len() as u64;
            atomic_write(&dir.join(CORPUS_FILE_NAME), &encoded)?;
            self.dirty_corpus = false;
        }

        if self.dirty_taste {
            let pt = pb::TasteModelState {
                version: 1,
                weights: self.taste.weights.clone(),
                lang_counts: self.taste.lang_counts.clone(),
                tab_counts: self.taste.tab_counts.clone(),
                category_counts: self.taste.category_counts.clone(),
                topic_counts: self.taste.topic_counts.clone(),
                last_decay_ms: self.taste.last_decay_ms,
                total_events: self.taste.total_events,
                total_etags_saved: self.taste.total_etags_saved,
                total_coalesced_hits: self.taste.total_coalesced_hits,
            };
            let encoded = pt.encode_to_vec();
            total_bytes += encoded.len() as u64;
            atomic_write(&dir.join(TASTE_FILE_NAME), &encoded)?;
            self.dirty_taste = false;
        }
        Ok(total_bytes)
    }

    pub fn ingest(&mut self, repos: &[Repository], verified_apk_batch: bool, feed_key: Option<(&str, u64, bool, u32)>) {
        if repos.is_empty() {
            return;
        }
        let ts = now_ms();
        let mut feed_ids = Vec::with_capacity(repos.len());
        for incoming in repos {
            let id = effective_repo_id(incoming);
            feed_ids.push(id);
            let incoming_has_rel = incoming
                .latest_release
                .as_ref()
                .map(|r| r.assets.iter().any(|a| a.is_apk))
                .unwrap_or(false);

            let mut merged_repo = incoming.clone();
            if merged_repo.id == 0 {
                merged_repo.id = id;
            }
            let (prev_seen, prev_val, prev_pinned, prev_imp, prev_hits) = if let Some(existing) = self.entries.get(&id) {
                if !incoming_has_rel && existing.repo.has_apks && existing.repo.latest_release.is_some() {
                    merged_repo.has_apks = true;
                    merged_repo.apk_count = existing.repo.apk_count;
                    merged_repo.latest_release = existing.repo.latest_release.clone();
                }
                (
                    existing.last_engaged_ms,
                    existing.value_score,
                    existing.pinned,
                    existing.impressions,
                    existing.verified_hits,
                )
            } else {
                (0, (incoming.stargazers_count.max(1) as f32).log10() * 0.4, false, 0, 0)
            };

            let hits = if verified_apk_batch || incoming_has_rel {
                prev_hits.saturating_add(1)
            } else {
                prev_hits
            };
            let is_pinned = prev_pinned || self.pinned_ids.contains(&id);
            self.entries.insert(
                id,
                CorpusRecord {
                    repo: merged_repo.clone(),
                    last_seen_ms: ts,
                    last_engaged_ms: prev_seen,
                    value_score: prev_val,
                    pinned: is_pinned,
                    impressions: prev_imp,
                    verified_hits: hits,
                },
            );
            self.index_single_repo(id, &merged_repo);
        }

        if let Some((key, total_count, has_more, ttl_secs)) = feed_key {
            if !self.feeds.contains_key(key) && self.feeds.len() >= MAX_FEED_INDICES {
                if let Some(oldest) = self
                    .feeds
                    .iter()
                    .min_by_key(|(_, f)| f.updated_ms)
                    .map(|(k, _)| k.clone())
                {
                    self.feeds.remove(&oldest);
                }
            }
            self.feeds.insert(
                key.to_string(),
                FeedIndexRecord {
                    key: key.to_string(),
                    repo_ids: feed_ids,
                    total_count,
                    has_more,
                    updated_ms: ts,
                    etag: String::new(),
                    adaptive_ttl_secs: ttl_secs,
                },
            );
        }
        self.evict_corpus_if_needed(ts);
        self.dirty_corpus = true;
    }

    pub fn update_verified_release(&mut self, slug: &str, release: &LatestRelease) {
        let key = slug.trim().to_lowercase();
        let Some(&id) = self.slug_to_id.get(&key) else {
            return;
        };
        let Some(rec) = self.entries.get_mut(&id) else {
            return;
        };
        let apk_cnt = release.assets.iter().filter(|a| a.is_apk).count() as u32;
        if apk_cnt > 0 {
            rec.repo.has_apks = true;
            rec.repo.apk_count = Some(apk_cnt);
            rec.repo.latest_release = Some(release.clone());
            rec.verified_hits = rec.verified_hits.saturating_add(1);
            rec.last_seen_ms = now_ms();
            let updated_repo = rec.repo.clone();
            self.index_single_repo(id, &updated_repo);
            self.dirty_corpus = true;
        }
    }

    pub fn query_local_index(
        &self,
        query: &str,
        apk_only: bool,
        category_id: &str,
        language: &str,
        limit: usize,
    ) -> Vec<Repository> {
        if self.entries.is_empty() {
            return Vec::new();
        }
        let clean_q = query.trim().to_lowercase();
        let clean_lang = language.trim().to_lowercase();
        let cat_kws = category_keywords(category_id);

        let mut score_map: HashMap<u64, f32> = HashMap::new();
        let mut token_hits: HashMap<u64, usize> = HashMap::new();
        let mut matched_joined: HashSet<u64> = HashSet::new();
        let base_tokens: Vec<String> = tokenize_alnum_parts(&clean_q);
        let joined_q: String = clean_q
            .chars()
            .filter(|c| c.is_ascii_alphanumeric())
            .collect();
        let mut q_tokens = base_tokens.clone();
        if base_tokens.len() >= 2 && joined_q.len() >= 3 && !q_tokens.contains(&joined_q) {
            q_tokens.push(joined_q.clone());
        }

        if !q_tokens.is_empty() {
            for (ti, qtok) in q_tokens.iter().enumerate() {
                let is_joined_tok = ti >= base_tokens.len();
                let mut seen_this_tok = HashSet::new();
                if let Some(exact_list) = self.inverted.get(qtok) {
                    for &(rid, w) in exact_list {
                        *score_map.entry(rid).or_insert(0.0) += w * if is_joined_tok { 2.4 } else { 1.5 };
                        if is_joined_tok {
                            matched_joined.insert(rid);
                        } else if seen_this_tok.insert(rid) {
                            *token_hits.entry(rid).or_insert(0) += 1;
                        }
                    }
                }
                if qtok.len() >= 3 {
                    for (idx_tok, list) in &self.inverted {
                        if idx_tok != qtok && idx_tok.starts_with(qtok) {
                            for &(rid, w) in list {
                                *score_map.entry(rid).or_insert(0.0) += w * 0.85;
                                if is_joined_tok {
                                    matched_joined.insert(rid);
                                } else if seen_this_tok.insert(rid) {
                                    *token_hits.entry(rid).or_insert(0) += 1;
                                }
                            }
                        }
                    }
                }
            }
        } else if !cat_kws.is_empty() {
            for kw in &cat_kws {
                if let Some(list) = self.inverted.get(*kw) {
                    for &(rid, w) in list {
                        *score_map.entry(rid).or_insert(0.0) += w;
                    }
                }
            }
            // Also include all entries if general android-apks/global browse so empty category still serves corpus
            if matches!(category_id, "all" | "android" | "android-apks" | "direct-apk" | "mobile-app" | "mobile") {
                for id in self.entries.keys() {
                    score_map.entry(*id).or_insert(0.5);
                }
            }
        } else {
            for id in self.entries.keys() {
                score_map.entry(*id).or_insert(0.5);
            }
        }

        let now = now_ms();
        let mut ranked: Vec<(f32, &Repository)> = Vec::new();
        for (id, lex_score) in score_map {
            let Some(rec) = self.entries.get(&id) else {
                continue;
            };
            let repo = &rec.repo;
            if apk_only {
                let has_real_apk = repo.has_apks
                    && repo
                        .latest_release
                        .as_ref()
                        .map(|r| r.assets.iter().any(|a| a.is_apk))
                        .unwrap_or(false);
                if !has_real_apk {
                    continue;
                }
            }
            if !clean_lang.is_empty()
                && !repo
                    .language
                    .as_deref()
                    .map(|l| l.eq_ignore_ascii_case(&clean_lang))
                    .unwrap_or(false)
            {
                continue;
            }
            let norm_name: String = if !joined_q.is_empty() {
                repo.name
                    .chars()
                    .filter(|c| c.is_ascii_alphanumeric())
                    .flat_map(|c| c.to_lowercase())
                    .collect()
            } else {
                String::new()
            };
            let is_exact_or_prefix = !joined_q.is_empty()
                && (norm_name == joined_q || norm_name.starts_with(&joined_q));
            let hits_count = token_hits.get(&id).copied().unwrap_or(0);
            let matched_comp = matched_joined.contains(&id) || is_exact_or_prefix;
            if base_tokens.len() >= 2 && !matched_comp && hits_count < base_tokens.len() {
                // Avoid partial single-word noise (e.g. matching only "one" for "one gitvault")
                continue;
            }
            let exact_bonus = if !joined_q.is_empty() {
                if norm_name == joined_q {
                    16.0
                } else if norm_name.starts_with(&joined_q) {
                    8.0
                } else if matched_comp {
                    4.0
                } else {
                    0.0
                }
            } else {
                0.0
            };
            let star_boost = (repo.stargazers_count.max(1) as f32).log10() * 0.9;
            let taste_boost = dot_taste(&self.taste.weights, &featurize_repo(repo)) * 0.6;
            let age_hours = (now.saturating_sub(rec.last_seen_ms) as f32) / 3_600_000.0;
            let recency = (-age_hours / 72.0).exp() * 0.8;
            let apk_boost = if repo.has_apks { 1.2 } else { 0.0 };

            let final_score = lex_score * 2.2 + exact_bonus + star_boost + taste_boost + recency + apk_boost;
            ranked.push((final_score, repo));
        }
        ranked.sort_by(|a, b| b.0.partial_cmp(&a.0).unwrap_or(std::cmp::Ordering::Equal));
        ranked.into_iter().take(limit.max(1)).map(|(_, r)| r.clone()).collect()
    }

    pub fn record_signal(&mut self, repo: &Repository, kind: &str, tab: &str, category: &str) {
        let ts = now_ms();
        self.apply_daily_decay(ts);
        let reward: f32 = match kind {
            "apk_download" => 3.2,
            "star" => 2.8,
            "cowatch" => 2.5,
            "save" => 2.2,
            "detail_open" => 1.2,
            "translate" | "summary_read" => 1.0,
            "view" => 0.7,
            "skip" => -0.4,
            _ => 0.5,
        };
        let lr: f32 = 0.18;
        let feats = featurize_repo(repo);
        for (idx, val) in feats {
            if let Some(w) = self.taste.weights.get_mut(idx) {
                *w = (*w + lr * reward * val).clamp(-6.0, 6.0);
            }
        }
        if reward > 0.0 {
            if let Some(lang) = &repo.language {
                let clean = lang.trim();
                if !clean.is_empty() {
                    let bump = if reward >= 2.0 { 2 } else { 1 };
                    *self.taste.lang_counts.entry(clean.to_string()).or_insert(0) += bump;
                }
            }
            for t in repo.topics.iter().take(5) {
                let clean = t.trim().to_lowercase();
                if !clean.is_empty() {
                    *self.taste.topic_counts.entry(clean).or_insert(0) += 1;
                }
            }
        }
        if !tab.trim().is_empty() {
            *self
                .taste
                .tab_counts
                .entry(tab.trim().to_lowercase())
                .or_insert(0) += 1;
        }
        if !category.trim().is_empty() {
            *self
                .taste
                .category_counts
                .entry(category.trim().to_lowercase())
                .or_insert(0) += 1;
        }
        self.taste.total_events = self.taste.total_events.saturating_add(1);
        self.dirty_taste = true;

        self.ingest(std::slice::from_ref(repo), false, None);
        let id = effective_repo_id(repo);
        if let Some(rec) = self.entries.get_mut(&id) {
            rec.value_score = (rec.value_score + reward).clamp(-5.0, 200.0);
            rec.impressions = rec.impressions.saturating_add(1);
            rec.last_engaged_ms = ts;
            if matches!(kind, "save" | "star" | "cowatch" | "apk_download") {
                rec.pinned = true;
                self.pinned_ids.insert(id);
            }
            self.dirty_corpus = true;
        }
    }

    pub fn rerank_with_bandit(
        &mut self,
        repos: Vec<Repository>,
        mode: &str,
        seen_ids: &HashSet<u64>,
    ) -> Vec<Repository> {
        if repos.len() <= 2 {
            return repos;
        }
        let n_events = (self.taste.total_events.max(2)) as f32;
        let len_f = repos.len() as f32;
        let (taste_w_blend, explore_alpha) = match mode {
            "spotlight" => (0.72_f32, 0.55_f32),
            "apps" => (0.28_f32, 0.18_f32),
            _ => (0.32_f32, 0.22_f32),
        };
        let orig_blend = 1.0 - taste_w_blend;

        let mut scored: Vec<(f32, Repository)> = repos
            .into_iter()
            .enumerate()
            .map(|(idx, r)| {
                let id = effective_repo_id(&r);
                let orig_score = 1.0 - (idx as f32 / len_f.max(1.0));
                let impressions = self.entries.get(&id).map(|e| e.impressions).unwrap_or(0) as f32;
                let dot = dot_taste(&self.taste.weights, &featurize_repo(&r));
                let ucb = explore_alpha * (n_events.ln() / (impressions + 1.0)).sqrt();
                let seen_pen = if seen_ids.contains(&id) { -2.4 } else { 0.0 };
                let s = taste_w_blend * (dot + ucb) + orig_blend * orig_score + seen_pen;
                (s, r)
            })
            .collect();

        scored.sort_by(|a, b| b.0.partial_cmp(&a.0).unwrap_or(std::cmp::Ordering::Equal));

        // Diversity pass for Spotlight/Explore: prevent >2 consecutive repos by the exact same owner
        let mut out = Vec::with_capacity(scored.len());
        let mut delayed: Vec<Repository> = Vec::new();
        for (_, r) in scored {
            let tail_same = out
                .iter()
                .rev()
                .take(2)
                .filter(|prev: &&Repository| prev.owner.login.eq_ignore_ascii_case(&r.owner.login))
                .count();
            if tail_same >= 2 {
                delayed.push(r);
            } else {
                out.push(r);
            }
        }
        out.extend(delayed);
        out
    }

    pub fn adaptive_prefetch_plan(&self) -> AdaptivePrefetchPlan {
        let default_tabs = [
            "discover",
            "android_apps",
            "trending",
            "spotlight",
            "ai_lab_mcp",
            "ai_lab_eval",
        ];
        let mut ordered: Vec<(u32, usize, &str)> = default_tabs
            .iter()
            .enumerate()
            .map(|(idx, &t)| {
                let cnt = self.taste.tab_counts.get(t).copied().unwrap_or(0);
                (cnt, idx, t)
            })
            .collect();
        ordered.sort_by(|a, b| b.0.cmp(&a.0).then_with(|| a.1.cmp(&b.1)));

        let mut langs: Vec<(&String, &u32)> = self.taste.lang_counts.iter().collect();
        langs.sort_by(|a, b| b.1.cmp(&a.1).then_with(|| a.0.cmp(b.0)));

        let mut topics: Vec<(&String, &u32)> = self.taste.topic_counts.iter().collect();
        topics.sort_by(|a, b| b.1.cmp(&a.1).then_with(|| a.0.cmp(b.0)));

        AdaptivePrefetchPlan {
            ordered_tabs: ordered.into_iter().map(|(_, _, t)| t.to_string()).collect(),
            preferred_topics: topics.into_iter().take(4).map(|(k, _)| k.clone()).collect(),
            preferred_languages: langs.into_iter().take(3).map(|(k, _)| k.clone()).collect(),
        }
    }

    pub fn telemetry(&self) -> CacheBrainTelemetry {
        let plan = self.adaptive_prefetch_plan();
        let storage_bytes = self
            .storage_dir
            .as_ref()
            .map(|d| {
                let c = std::fs::metadata(d.join(CORPUS_FILE_NAME))
                    .map(|m| m.len())
                    .unwrap_or(0);
                let t = std::fs::metadata(d.join(TASTE_FILE_NAME))
                    .map(|m| m.len())
                    .unwrap_or(0);
                c + t
            })
            .unwrap_or(0);
        let pinned_repos = self.entries.values().filter(|r| r.pinned).count();
        let verified_apk_repos = self.entries.values().filter(|r| r.repo.has_apks).count();
        CacheBrainTelemetry {
            corpus_repos: self.entries.len(),
            pinned_repos,
            verified_apk_repos,
            indexed_tokens: self.inverted.len(),
            cached_feeds: self.feeds.len(),
            cached_etags: self.etags.len(),
            total_events: self.taste.total_events,
            total_etags_saved: self.taste.total_etags_saved,
            total_coalesced_hits: self.taste.total_coalesced_hits,
            top_languages: plan.preferred_languages,
            top_topics: plan.preferred_topics,
            prefetch_order: plan.ordered_tabs,
            storage_bytes,
        }
    }

    pub fn get_etag_entry(&self, key: &str) -> Option<(String, String)> {
        self.etags
            .get(key)
            .map(|e| (e.etag.clone(), e.body_json.clone()))
    }

    pub fn put_etag_entry(&mut self, key: String, etag: String, body_json: String, ttl_secs: u32) {
        if etag.trim().is_empty() || body_json.trim().is_empty() {
            return;
        }
        if !self.etags.contains_key(&key) && self.etags.len() >= MAX_ETAG_ENTRIES {
            if let Some(oldest) = self
                .etags
                .iter()
                .min_by_key(|(_, e)| e.updated_ms)
                .map(|(k, _)| k.clone())
            {
                self.etags.remove(&oldest);
            }
        }
        self.etags.insert(
            key.clone(),
            EtagRecord {
                url: key,
                etag,
                body_json,
                updated_ms: now_ms(),
                ttl_secs,
            },
        );
        self.dirty_corpus = true;
    }

    pub fn clear_ephemeral(&mut self) {
        self.feeds.clear();
        self.etags.clear();
        self.entries.retain(|_, rec| rec.pinned);
        self.rebuild_inverted_index();
        self.dirty_corpus = true;
    }
}

fn atomic_write(path: &PathBuf, bytes: &[u8]) -> Result<(), String> {
    let tmp = path.with_extension("pb.tmp");
    std::fs::write(&tmp, bytes).map_err(|e| format!("write failed: {e}"))?;
    std::fs::rename(&tmp, path).map_err(|e| format!("rename failed: {e}"))?;
    Ok(())
}

// ─── Lossless Model <-> Protobuf Conversions ───
fn repo_to_pb(r: &Repository) -> pb::Repository {
    pb::Repository {
        id: r.id as i64,
        name: r.name.clone(),
        full_name: r.full_name.clone(),
        description: r.description.clone(),
        html_url: r.html_url.clone(),
        stargazers_count: r.stargazers_count as i64,
        forks_count: r.forks_count as i64,
        open_issues_count: r.open_issues_count as i64,
        watchers_count: r.watchers_count as i64,
        language: r.language.clone(),
        topics: r.topics.clone(),
        updated_at: r.updated_at.clone(),
        created_at: r.created_at.clone(),
        pushed_at: r.pushed_at.clone(),
        clone_url: r.clone_url.clone(),
        default_branch: r.default_branch.clone(),
        owner: Some(pb::RepoOwner {
            login: r.owner.login.clone(),
            avatar_url: r.owner.avatar_url.clone(),
            html_url: r.owner.html_url.clone(),
        }),
        license: r.license.as_ref().map(|l| pb::RepoLicense {
            key: l.key.clone(),
            name: l.name.clone(),
            spdx_id: l.spdx_id.clone(),
        }),
        has_apks: r.has_apks,
        apk_count: r.apk_count.map(|c| c as i32),
        latest_release: r.latest_release.as_ref().map(release_to_pb),
    }
}

fn release_to_pb(rel: &LatestRelease) -> pb::LatestRelease {
    pb::LatestRelease {
        tag_name: rel.tag_name.clone(),
        name: rel.name.clone(),
        published_at: rel.published_at.clone(),
        html_url: rel.html_url.clone(),
        body: rel.body.clone(),
        assets: rel
            .assets
            .iter()
            .map(|a| pb::ReleaseAsset {
                id: a.id as i64,
                name: a.name.clone(),
                size: a.size as i64,
                download_count: a.download_count as i64,
                browser_download_url: a.browser_download_url.clone(),
                content_type: a.content_type.clone(),
                is_apk: a.is_apk,
                release_tag: a.release_tag.clone(),
                release_name: a.release_name.clone(),
                release_url: a.release_url.clone(),
                published_at: a.published_at.clone(),
                digest: a.digest.clone(),
            })
            .collect(),
    }
}

fn pb_to_repo(p: pb::Repository) -> Repository {
    Repository {
        id: p.id.max(0) as u64,
        name: p.name,
        full_name: p.full_name,
        description: p.description,
        html_url: p.html_url,
        stargazers_count: p.stargazers_count.max(0) as u64,
        forks_count: p.forks_count.max(0) as u64,
        open_issues_count: p.open_issues_count.max(0) as u64,
        watchers_count: p.watchers_count.max(0) as u64,
        language: p.language,
        topics: p.topics,
        updated_at: p.updated_at,
        created_at: p.created_at,
        pushed_at: p.pushed_at,
        clone_url: p.clone_url,
        default_branch: p.default_branch,
        owner: p
            .owner
            .map(|o| RepoOwner {
                login: o.login,
                avatar_url: o.avatar_url,
                html_url: o.html_url,
            })
            .unwrap_or_default(),
        license: p.license.map(|l| RepoLicense {
            key: l.key,
            name: l.name,
            spdx_id: l.spdx_id,
        }),
        has_apks: p.has_apks,
        apk_count: p.apk_count.map(|c| c.max(0) as u32),
        latest_release: p.latest_release.map(|rel| LatestRelease {
            tag_name: rel.tag_name,
            name: rel.name,
            published_at: rel.published_at,
            html_url: rel.html_url,
            body: rel.body,
            assets: rel
                .assets
                .into_iter()
                .map(|a| ReleaseAsset {
                    id: a.id.max(0) as u64,
                    name: a.name,
                    size: a.size.max(0) as u64,
                    download_count: a.download_count.max(0) as u64,
                    browser_download_url: a.browser_download_url,
                    content_type: a.content_type,
                    is_apk: a.is_apk,
                    release_tag: a.release_tag,
                    release_name: a.release_name,
                    release_body: None,
                    release_url: a.release_url,
                    published_at: a.published_at,
                    digest: a.digest,
                })
                .collect(),
        }),
    }
}

// ─── Public Thread-Safe Facade Used Across Rust Core & JNI ───
pub fn init_from_dir(dir_str: &str, pinned_ids: &[u64]) -> CacheBrainTelemetry {
    let dir = PathBuf::from(dir_str);
    if let Ok(mut guard) = brain().lock() {
        let _ = guard.load_from_dir(dir, pinned_ids);
        return guard.telemetry();
    }
    CacheBrainTelemetry::default()
}

pub fn flush_if_dirty() -> u64 {
    if let Ok(mut guard) = brain().lock() {
        return guard.flush().unwrap_or(0);
    }
    0
}

pub fn ingest_repositories(repos: &[Repository], verified_apk_batch: bool, feed_key: Option<(&str, u64, bool, u32)>) {
    if let Ok(mut guard) = brain().lock() {
        guard.ingest(repos, verified_apk_batch, feed_key);
    }
}

pub fn update_verified_release(slug: &str, release: &LatestRelease) {
    if let Ok(mut guard) = brain().lock() {
        guard.update_verified_release(slug, release);
    }
}

pub fn query_local(
    query: &str,
    apk_only: bool,
    category_id: &str,
    language: &str,
    limit: usize,
) -> Vec<Repository> {
    if let Ok(guard) = brain().lock() {
        return guard.query_local_index(query, apk_only, category_id, language, limit);
    }
    Vec::new()
}

pub fn record_signal(repo: &Repository, kind: &str, tab: &str, category: &str) -> CacheBrainTelemetry {
    if let Ok(mut guard) = brain().lock() {
        guard.record_signal(repo, kind, tab, category);
        let _ = guard.flush();
        return guard.telemetry();
    }
    CacheBrainTelemetry::default()
}

pub fn rerank_repos(repos: Vec<Repository>, mode: &str, seen_ids: &HashSet<u64>) -> Vec<Repository> {
    if let Ok(mut guard) = brain().lock() {
        return guard.rerank_with_bandit(repos, mode, seen_ids);
    }
    repos
}

pub fn get_prefetch_plan() -> AdaptivePrefetchPlan {
    if let Ok(guard) = brain().lock() {
        return guard.adaptive_prefetch_plan();
    }
    AdaptivePrefetchPlan::default()
}

pub fn get_telemetry() -> CacheBrainTelemetry {
    if let Ok(guard) = brain().lock() {
        return guard.telemetry();
    }
    CacheBrainTelemetry::default()
}

pub fn get_etag(key: &str) -> Option<(String, String)> {
    brain().lock().ok().and_then(|g| g.get_etag_entry(key))
}

pub fn put_etag(key: String, etag: String, body_json: String, ttl_secs: u32) {
    if let Ok(mut guard) = brain().lock() {
        guard.put_etag_entry(key, etag, body_json, ttl_secs);
    }
}

pub fn record_etag_saved() {
    if let Ok(mut guard) = brain().lock() {
        guard.taste.total_etags_saved = guard.taste.total_etags_saved.saturating_add(1);
        guard.dirty_taste = true;
    }
}

pub fn record_coalesced_hit() {
    if let Ok(mut guard) = brain().lock() {
        guard.taste.total_coalesced_hits = guard.taste.total_coalesced_hits.saturating_add(1);
        guard.dirty_taste = true;
    }
}

pub fn clear_ephemeral() {
    if let Ok(mut guard) = brain().lock() {
        guard.clear_ephemeral();
        let _ = guard.flush();
    }
}
