use serde::{Deserialize, Serialize};

#[derive(Debug, Clone, Serialize, Deserialize, Default)]
#[serde(default)]
pub struct RepoOwner {
    pub login: String,
    pub avatar_url: String,
    pub html_url: String,
}

#[derive(Debug, Clone, Serialize, Deserialize, Default)]
#[serde(default)]
pub struct RepoLicense {
    pub key: String,
    pub name: String,
    pub spdx_id: String,
}

#[derive(Debug, Clone, Serialize, Deserialize, Default)]
#[serde(default)]
pub struct ReleaseAsset {
    pub id: u64,
    pub name: String,
    pub size: u64,
    pub download_count: u64,
    pub browser_download_url: String,
    pub content_type: String,
    #[serde(default)]
    pub is_apk: bool,
    pub release_tag: Option<String>,
    pub release_name: Option<String>,
    pub release_body: Option<String>,
    pub release_url: Option<String>,
    pub published_at: Option<String>,
    pub digest: Option<String>,
}

#[derive(Debug, Clone, Serialize, Deserialize, Default)]
#[serde(default)]
pub struct LatestRelease {
    pub tag_name: String,
    pub name: String,
    pub published_at: String,
    pub html_url: Option<String>,
    pub body: Option<String>,
    pub assets: Vec<ReleaseAsset>,
}

#[derive(Debug, Clone, Serialize, Deserialize, Default)]
#[serde(default)]
pub struct Repository {
    pub id: u64,
    pub name: String,
    pub full_name: String,
    pub description: Option<String>,
    pub html_url: String,
    pub stargazers_count: u64,
    pub forks_count: u64,
    pub open_issues_count: u64,
    pub watchers_count: u64,
    pub language: Option<String>,
    pub topics: Vec<String>,
    pub updated_at: String,
    pub created_at: String,
    pub pushed_at: String,
    pub clone_url: String,
    pub default_branch: String,
    pub owner: RepoOwner,
    pub license: Option<RepoLicense>,
    #[serde(default)]
    pub has_apks: bool,
    pub apk_count: Option<u32>,
    pub latest_release: Option<LatestRelease>,
}

#[derive(Debug, Clone, Serialize, Deserialize)]
pub struct CategoryMeta {
    pub id: String,
    pub label: String,
    pub icon: String,
    pub query: String,
    pub description: String,
}

#[derive(Debug, Clone, Serialize, Deserialize)]
pub struct SpotlightKeyword {
    pub label: String,
    pub query: String,
}

#[derive(Debug, Clone, Serialize, Deserialize, Default)]
#[serde(default)]
pub struct FetchRepositoriesResult {
    pub repositories: Vec<Repository>,
    pub total_count: u64,
    pub has_more: bool,
    pub page: u32,
    pub from_cache: bool,
    pub is_rate_limit: bool,
    #[serde(default)]
    pub pending_candidates: Vec<Repository>,
}

#[derive(Debug, Clone, Serialize, Deserialize)]
pub struct ReadmeSummary {
    pub headline: String,
    pub highlights: Vec<String>,
    pub hero_media_url: Option<String>,
}

#[derive(Debug, Clone, Serialize, Deserialize)]
pub struct RepoDetailBundle {
    pub repo: Repository,
    pub readme_markdown: String,
    pub summary: ReadmeSummary,
    pub releases: Vec<LatestRelease>,
    pub apk_assets: Vec<ReleaseAsset>,
    pub viewer_has_starred: bool,
    pub viewer_is_watching: bool,
}

#[derive(Debug, Clone, Serialize, Deserialize, Default)]
#[serde(default)]
pub struct GitHubUserProfile {
    pub login: String,
    pub name: Option<String>,
    pub avatar_url: Option<String>,
    pub html_url: Option<String>,
}

#[derive(Debug, Clone, Serialize, Deserialize, Default)]
#[serde(default)]
pub struct RateLimitInfo {
    pub core_limit: u64,
    pub core_remaining: u64,
    pub core_reset_epoch: u64,
    pub search_limit: u64,
    pub search_remaining: u64,
    pub search_reset_epoch: u64,
    pub is_authenticated: bool,
}

#[derive(Debug, Clone, Serialize, Deserialize)]
pub struct AppUpdateInfo {
    pub has_update: bool,
    pub current_version: String,
    pub latest_version: String,
    pub release_name: String,
    pub release_body: String,
    pub published_at: String,
    pub release_url: String,
    pub apk_download_url: Option<String>,
    pub apk_name: Option<String>,
    pub apk_size: Option<u64>,
    pub apk_digest: Option<String>,
}

#[derive(Debug, Clone, Serialize, Deserialize)]
pub struct DeviceCodeSession {
    pub device_code: String,
    pub user_code: String,
    pub verification_uri: String,
    pub expires_in: u64,
    pub interval: u64,
}

#[derive(Debug, Clone, Serialize, Deserialize)]
pub struct DevicePollResult {
    pub status: String,
    pub access_token: Option<String>,
    pub next_interval_sec: u64,
    pub message: Option<String>,
}
