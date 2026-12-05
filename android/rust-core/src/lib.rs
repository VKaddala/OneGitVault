pub mod ai_lab;
pub mod cache_brain;
pub mod curated;
pub mod github_client;
pub mod habit;
pub mod models;
pub mod readme_parser;
pub mod shared_vault;

use jni::objects::{JClass, JString};
use jni::sys::{jstring, jbyteArray};
use jni::JNIEnv;
use serde::Deserialize;
use serde_json::{json, Value};

// Include generated prost modules
pub mod pb {
    include!(concat!(env!("OUT_DIR"), "/onegitvault.rs"));
}

pub fn dispatch_action(action: &str, payload_json: &str) -> String {
    let payload: Value = serde_json::from_str(payload_json).unwrap_or_else(|_| json!({}));
    match handle_action(action.trim(), &payload) {
        Ok(data) => serde_json::to_string(&json!({ "ok": true, "data": data }))
            .unwrap_or_else(|e| format!(r#"{{"ok":false,"error":"serialize failed: {e}"}}"#)),
        Err(err) => serde_json::to_string(&json!({ "ok": false, "error": err }))
            .unwrap_or_else(|_| r#"{"ok":false,"error":"unknown error"}"#.to_string()),
    }
}

fn str_field(v: &Value, key: &str, default: &str) -> String {
    v.get(key)
        .and_then(|x| x.as_str())
        .unwrap_or(default)
        .to_string()
}

fn u64_field(v: &Value, key: &str, default: u64) -> u64 {
    v.get(key).and_then(|x| x.as_u64()).unwrap_or(default)
}

fn bool_field(v: &Value, key: &str, default: bool) -> bool {
    v.get(key).and_then(|x| x.as_bool()).unwrap_or(default)
}

fn handle_action(action: &str, p: &Value) -> Result<Value, String> {
    match action {
        "ping" => Ok(json!({
            "engine": "onegitvault_core",
            "version": env!("CARGO_PKG_VERSION"),
            "curated_apks": curated::curated_android_apks().len(),
            "curated_mcp": curated::curated_mcp_repos().len(),
            "curated_eval": curated::curated_eval_repos().len(),
            "curated_global": curated::curated_global_repos().len(),
        })),

        "get_meta" => Ok(json!({
            "apk_categories": curated::apk_categories(),
            "explore_categories": curated::explore_categories(),
            "spotlight_keywords": curated::spotlight_keywords(),
            "mcp_blueprints": ai_lab::mcp_blueprints(),
            "edge_case_vectors": ai_lab::edge_case_vectors(),
            "app_domains": ai_lab::app_domains(),
        })),

        "get_curated_snapshot" => {
            let scope = str_field(p, "scope", "apks");
            let repos = match scope.as_str() {
                "global" => curated::curated_global_repos(),
                "mcp" => curated::curated_mcp_repos(),
                "eval" => curated::curated_eval_repos(),
                _ => curated::curated_android_apks(),
            };
            Ok(json!({ "repositories": repos }))
        }

        "is_mcp_repo" => {
            let repo: models::Repository = serde_json::from_value(p.clone())
                .map_err(|e| format!("Invalid repo payload: {e}"))?;
            Ok(json!({ "is_mcp": curated::is_mcp_repository(&repo) }))
        }

        "parse_readme_summary" => {
            #[derive(Deserialize)]
            struct Req {
                markdown: String,
                repo: models::Repository,
            }
            let req: Req = serde_json::from_value(p.clone())
                .map_err(|e| format!("Invalid summary payload: {e}"))?;
            Ok(serde_json::to_value(readme_parser::parse_readme_summary(
                &req.markdown,
                &req.repo,
            ))
            .map_err(|e| e.to_string())?)
        }

        "generate_mcp_artifact" => {
            let art = ai_lab::generate_mcp_artifact(
                &str_field(p, "domain_id", "database"),
                &str_field(p, "stack", "fastmcp"),
                &str_field(p, "server_name", ""),
                &str_field(p, "transport", "stdio"),
                &str_field(p, "target_hint", ""),
            );
            serde_json::to_value(art).map_err(|e| e.to_string())
        }

        "generate_synthetic_suite" => {
            let domain = str_field(p, "domain", "rag");
            let vectors: Vec<String> = p
                .get("vectors")
                .cloned()
                .and_then(|v| serde_json::from_value(v).ok())
                .unwrap_or_default();
            let count = u64_field(p, "count", 1000) as u32;
            let seed = u64_field(p, "seed", 42) as u32;
            let ctx = p.get("custom_system_context").and_then(|v| v.as_str());
            let bundle = ai_lab::generate_synthetic_test_suite(&domain, &vectors, count, seed, ctx);
            serde_json::to_value(bundle).map_err(|e| e.to_string())
        }

        "export_synthetic_suite" => {
            let format = str_field(p, "format", "jsonl");
            let domain_label = str_field(p, "domain_label", "RAG Bot");
            let cases: Vec<ai_lab::SyntheticTestCase> = p
                .get("cases")
                .cloned()
                .and_then(|v| serde_json::from_value(v).ok())
                .unwrap_or_default();
            let content = match format.as_str() {
                "csv" => ai_lab::export_suite_csv(&cases),
                "promptfoo" => ai_lab::export_promptfoo_yaml(&cases, &domain_label),
                _ => ai_lab::export_suite_jsonl(&cases),
            };
            Ok(json!({ "content": content }))
        }

        "run_endpoint_stress_test" => {
            let endpoint = str_field(p, "endpoint_url", "");
            let api_key = str_field(p, "api_key", "");
            let model = str_field(p, "model", "gpt-4o-mini");
            let cases: Vec<ai_lab::SyntheticTestCase> = p
                .get("cases")
                .cloned()
                .and_then(|v| serde_json::from_value(v).ok())
                .unwrap_or_default();
            let results =
                ai_lab::run_endpoint_stress_test(&endpoint, &api_key, &model, &cases)?;
            Ok(json!({ "results": results }))
        }

        "daily_habit_record" => {
            let state: habit::DailyHabitState = p
                .get("state")
                .cloned()
                .and_then(|v| serde_json::from_value(v).ok())
                .unwrap_or_default();
            let full_name = str_field(p, "repo_full_name", "");
            let lang = p.get("language").and_then(|v| v.as_str());
            let kind = str_field(p, "kind", "view");
            let today = str_field(p, "today_date", "");
            let yesterday = str_field(p, "yesterday_date", "");
            let res = habit::record_engagement(state, &full_name, lang, &kind, &today, &yesterday);
            serde_json::to_value(res).map_err(|e| e.to_string())
        }

        "daily_habit_snapshot" => {
            let mut state: habit::DailyHabitState = p
                .get("state")
                .cloned()
                .and_then(|v| serde_json::from_value(v).ok())
                .unwrap_or_default();
            let today = str_field(p, "today_date", "");
            let yesterday = str_field(p, "yesterday_date", "");
            if !today.is_empty() {
                habit::rollover_if_needed(&mut state, &today, &yesterday);
            }
            let snap = habit::build_snapshot(&state);
            Ok(json!({ "state": state, "snapshot": snap }))
        }

        "github_fetch_repos" => {
            let res = github_client::fetch_repositories(
                &str_field(p, "category_id", "android-apks"),
                &str_field(p, "search_query", ""),
                &str_field(p, "sort", "stars"),
                &str_field(p, "period", "today"),
                &str_field(p, "language", ""),
                u64_field(p, "page", 1) as u32,
                u64_field(p, "per_page", 75) as u32,
                bool_field(p, "is_apk_tab", true),
                u64_field(p, "min_stars", 0),
                bool_field(p, "ignore_filters", false),
                bool_field(p, "force_refresh", false),
                &str_field(p, "token", ""),
            );
            serde_json::to_value(res).map_err(|e| e.to_string())
        }

        "fetch_verified_apk_apps" => {
            let res = github_client::fetch_verified_apk_apps(
                &str_field(p, "category_id", "android-apks"),
                &str_field(p, "search_query", ""),
                &str_field(p, "sort", "stars"),
                &str_field(p, "language", ""),
                u64_field(p, "page", 1) as u32,
                bool_field(p, "force_refresh", false),
                u64_field(p, "max_verify", 12) as u32,
                &str_field(p, "token", ""),
            );
            serde_json::to_value(res).map_err(|e| e.to_string())
        }

        "github_fetch_trending" => {
            let res = github_client::fetch_trending_repositories(
                &str_field(p, "scope", "apk"),
                &str_field(p, "period", "daily"),
                &str_field(p, "language", ""),
                bool_field(p, "force_refresh", false),
                &str_field(p, "token", ""),
            );
            serde_json::to_value(res).map_err(|e| e.to_string())
        }

        "github_fetch_ai_lab" => {
            let res = github_client::fetch_ai_lab_repositories(
                &str_field(p, "kind", "mcp"),
                &str_field(p, "filter", "all"),
                &str_field(p, "search_query", ""),
                &str_field(p, "sort", "stars"),
                u64_field(p, "page", 1) as u32,
                u64_field(p, "per_page", 60) as u32,
                bool_field(p, "force_refresh", false),
                &str_field(p, "token", ""),
            );
            serde_json::to_value(res).map_err(|e| e.to_string())
        }

        "github_fetch_repo_bundle" => {
            let repo_opt: Option<models::Repository> = p
                .get("repo")
                .cloned()
                .and_then(|v| serde_json::from_value(v).ok());
            let full_name = str_field(p, "full_name", "");
            let token = str_field(p, "token", "");
            if bool_field(p, "force_refresh", false) {
                github_client::invalidate_bundle_cache(&full_name);
            }
            let bundle = github_client::fetch_repo_detail_bundle(repo_opt, &full_name, &token)?;
            serde_json::to_value(bundle).map_err(|e| e.to_string())
        }

        "github_fast_readme_summary" => {
            let repo_obj: models::Repository = p
                .get("repo")
                .cloned()
                .and_then(|v| serde_json::from_value(v).ok())
                .unwrap_or_default();
            let token = str_field(p, "token", "");
            let summary = github_client::fetch_readme_summary_fast(&repo_obj, &token);
            serde_json::to_value(summary).map_err(|e| e.to_string())
        }

        "translate_markdown" => {
            let md = str_field(p, "markdown", "");
            let (translated, did_translate) = github_client::translate_markdown_to_english(&md);
            Ok(json!({ "translated": translated, "did_translate": did_translate }))
        }

        "github_fetch_repo_by_slug" => {
            let repo = github_client::fetch_repo_by_full_name(
                &str_field(p, "full_name", ""),
                &str_field(p, "token", ""),
            )?;
            serde_json::to_value(repo).map_err(|e| e.to_string())
        }

        "github_check_user" => {
            let token = str_field(p, "token", "");
            let user = github_client::fetch_authenticated_user(&token);
            let rate = github_client::fetch_rate_limits(&token);
            Ok(json!({ "user": user, "rate_limit": rate }))
        }

        "github_toggle_star" => {
            let ok = github_client::toggle_repo_star(
                &str_field(p, "full_name", ""),
                bool_field(p, "star", true),
                &str_field(p, "token", ""),
            )?;
            Ok(json!({ "success": ok }))
        }

        "github_toggle_watch" => {
            let ok = github_client::toggle_repo_watch(
                &str_field(p, "full_name", ""),
                bool_field(p, "watch", true),
                &str_field(p, "token", ""),
            )?;
            Ok(json!({ "success": ok }))
        }

        "github_fetch_starred" => {
            let repos = github_client::fetch_user_starred_repos(&str_field(p, "token", ""))?;
            Ok(json!({ "repositories": repos }))
        }

        "github_fetch_watched" => {
            let repos = github_client::fetch_user_watched_repos(&str_field(p, "token", ""))?;
            Ok(json!({ "repositories": repos }))
        }

        "github_oauth_device_start" => {
            let session =
                github_client::oauth_device_start(&str_field(p, "client_id", ""))?;
            serde_json::to_value(session).map_err(|e| e.to_string())
        }

        "github_oauth_device_poll" => {
            let res = github_client::oauth_device_poll(
                &str_field(p, "client_id", ""),
                &str_field(p, "device_code", ""),
                u64_field(p, "interval", 5),
            )?;
            serde_json::to_value(res).map_err(|e| e.to_string())
        }

        "github_personal_gist_pull" => {
            let res = github_client::pull_personal_bookmarks_gist(&str_field(p, "token", ""))?;
            Ok(json!({ "found": res }))
        }

        "github_personal_gist_push" => {
            let token = str_field(p, "token", "");
            let gid = p.get("gist_id").and_then(|v| v.as_str());
            let payload = p.get("payload").cloned().unwrap_or_else(|| json!({}));
            let saved_id =
                github_client::push_personal_bookmarks_gist(&token, gid, &payload)?;
            Ok(json!({ "gist_id": saved_id }))
        }

        "github_publish_public_gist" => {
            let (gid, url) = github_client::publish_public_gist(
                &str_field(p, "token", ""),
                &str_field(p, "filename", "awesome-stack.md"),
                &str_field(p, "description", "Curated with OneGitVault"),
                &str_field(p, "content", ""),
            )?;
            Ok(json!({ "gist_id": gid, "html_url": url }))
        }

        "github_find_app_repo" => {
            let found = github_client::find_repo_for_installed_app(
                &str_field(p, "package_name", ""),
                &str_field(p, "app_label", ""),
                p.get("known_slug").and_then(|v| v.as_str()),
                &str_field(p, "token", ""),
            );
            Ok(json!({ "repo": found }))
        }

        "shared_room_parse_code" => {
            let code = str_field(p, "input", "");
            Ok(json!({ "gist_id": shared_vault::parse_shared_room_code(&code) }))
        }

        "shared_room_merge" => {
            let room: shared_vault::SharedVaultRoom = p
                .get("room")
                .cloned()
                .and_then(|v| serde_json::from_value(v).ok())
                .unwrap_or_default();
            Ok(json!({ "merged": shared_vault::merge_shared_room_items(&room) }))
        }

        "shared_room_push" => {
            let room: shared_vault::SharedVaultRoom = serde_json::from_value(
                p.get("room").cloned().unwrap_or_else(|| json!({})),
            )
            .map_err(|e| format!("Invalid room: {e}"))?;
            let res = shared_vault::push_my_room_half(
                room,
                &str_field(p, "token", ""),
                &str_field(p, "now_iso", "2026-12-01T00:00:00Z"),
            );
            serde_json::to_value(res).map_err(|e| e.to_string())
        }

        "shared_room_sync" => {
            let room: shared_vault::SharedVaultRoom = serde_json::from_value(
                p.get("room").cloned().unwrap_or_else(|| json!({})),
            )
            .map_err(|e| format!("Invalid room: {e}"))?;
            let res = shared_vault::sync_shared_room(
                room,
                &str_field(p, "token", ""),
                &str_field(p, "now_iso", "2026-12-01T00:00:00Z"),
            );
            serde_json::to_value(res).map_err(|e| e.to_string())
        }

        "shared_room_join" => {
            let res = shared_vault::join_friend_room(
                &str_field(p, "code", ""),
                &str_field(p, "token", ""),
                &str_field(p, "now_iso", "2026-12-01T00:00:00Z"),
            );
            serde_json::to_value(res).map_err(|e| e.to_string())
        }

        "shared_room_resolve_code" => {
            let gid = shared_vault::resolve_room_input_to_gist_id(
                &str_field(p, "input", ""),
                &str_field(p, "token", ""),
            )?;
            Ok(json!({ "gist_id": gid }))
        }

        "shared_room_discover" => {
            let rooms = shared_vault::discover_shared_rooms(
                &str_field(p, "token", ""),
                &str_field(p, "now_iso", "2026-12-01T00:00:00Z"),
            )?;
            Ok(json!({ "rooms": rooms }))
        }

        "check_app_update" => {
            let info = github_client::check_app_update(
                &str_field(p, "current_version", "3.1.0"),
                &str_field(p, "token", ""),
            )?;
            serde_json::to_value(info).map_err(|e| e.to_string())
        }

        "warm_apk_release_cache" => {
            let items: Vec<github_client::DiskApkCacheItem> = p
                .get("entries")
                .cloned()
                .and_then(|v| serde_json::from_value(v).ok())
                .unwrap_or_default();
            let loaded = github_client::warm_apk_release_cache(items);
            Ok(json!({ "loaded": loaded }))
        }

        "check_vault_latest_releases" => {
            let names: Vec<String> = p
                .get("full_names")
                .cloned()
                .and_then(|v| serde_json::from_value(v).ok())
                .unwrap_or_default();
            let list =
                github_client::check_vault_latest_releases(&names, &str_field(p, "token", ""));
            Ok(json!({ "releases": list }))
        }

        "enrich_android_apks" => {
            let names: Vec<String> = p
                .get("full_names")
                .cloned()
                .and_then(|v| serde_json::from_value(v).ok())
                .unwrap_or_default();
            let map = github_client::enrich_android_apks(&names, &str_field(p, "token", ""));
            Ok(json!({ "releases": map }))
        }

        "translate_batch" => {
            let texts: Vec<String> = p
                .get("texts")
                .cloned()
                .and_then(|v| serde_json::from_value(v).ok())
                .unwrap_or_default();
            let (translated, did_translate) = github_client::translate_texts_batch(&texts);
            Ok(json!({ "translated": translated, "did_translate": did_translate }))
        }

        "cache_brain_init" => {
            let dir = str_field(p, "storage_dir", "");
            let pinned: Vec<u64> = p
                .get("pinned_repo_ids")
                .cloned()
                .and_then(|v| serde_json::from_value(v).ok())
                .unwrap_or_default();
            let stats = cache_brain::init_from_dir(&dir, &pinned);
            serde_json::to_value(stats).map_err(|e| e.to_string())
        }

        "cache_brain_flush" => {
            let bytes = cache_brain::flush_if_dirty();
            Ok(json!({ "bytes": bytes }))
        }

        "cache_brain_query_local" => {
            let q = str_field(p, "query", "");
            let apk_only = bool_field(p, "apk_only", false);
            let category = str_field(p, "category_id", "all");
            let lang = str_field(p, "language", "");
            let limit = u64_field(p, "limit", 30).clamp(1, 100) as usize;
            let repos = cache_brain::query_local(&q, apk_only, &category, &lang, limit);
            Ok(json!({ "repositories": repos }))
        }

        "cache_brain_record_signal" => {
            let repo: models::Repository = p
                .get("repo")
                .cloned()
                .and_then(|v| serde_json::from_value(v).ok())
                .unwrap_or_default();
            let kind = str_field(p, "kind", "view");
            let tab = str_field(p, "tab", "discover");
            let category = str_field(p, "category", "all");
            let stats = cache_brain::record_signal(&repo, &kind, &tab, &category);
            serde_json::to_value(stats).map_err(|e| e.to_string())
        }

        "cache_brain_rerank" => {
            let repos: Vec<models::Repository> = p
                .get("repositories")
                .cloned()
                .and_then(|v| serde_json::from_value(v).ok())
                .unwrap_or_default();
            let mode = str_field(p, "mode", "spotlight");
            let seen: std::collections::HashSet<u64> = p
                .get("seen_ids")
                .cloned()
                .and_then(|v| serde_json::from_value::<Vec<u64>>(v).ok())
                .unwrap_or_default()
                .into_iter()
                .collect();
            let ranked = cache_brain::rerank_repos(repos, &mode, &seen);
            Ok(json!({ "repositories": ranked }))
        }

        "cache_brain_prefetch_plan" => {
            let plan = cache_brain::get_prefetch_plan();
            serde_json::to_value(plan).map_err(|e| e.to_string())
        }

        "cache_brain_stats" => {
            let stats = cache_brain::get_telemetry();
            serde_json::to_value(stats).map_err(|e| e.to_string())
        }

        "cache_brain_clear" => {
            cache_brain::clear_ephemeral();
            let stats = cache_brain::get_telemetry();
            serde_json::to_value(stats).map_err(|e| e.to_string())
        }

        other => Err(format!("Unknown RustCore action: {other}")),
    }
}

// ─── PROST-BASED PROTOC BINARY INVOCATION ───
pub fn dispatch_action_proto(payload_bytes: &[u8]) -> Vec<u8> {
    use prost::Message;
    // Decode incoming JniRequest
    let req = match pb::JniRequest::decode(payload_bytes) {
        Ok(r) => r,
        Err(e) => {
            let res = pb::JniResponse {
                ok: false,
                data: vec![],
                error: Some(format!("Protobuf decode error: {}", e)),
            };
            return res.encode_to_vec();
        }
    };

    let action = req.action.as_str();

    // For now, we wrap the existing `handle_action` JSON payload logic by assuming
    // the incoming payload might still be JSON text (or we process it specifically).
    // The plan specifies we convert high-bandwidth APIs (fetchRepositories, fetchRepoDetailBundle)
    // to Protobuf encoding for the results.

    let req_json = String::from_utf8(req.payload).unwrap_or_else(|_| "{}".to_string());
    let payload: Value = serde_json::from_str(&req_json).unwrap_or_else(|_| json!({}));

    // Special fast-path mapping for heavy read models to Protobuf output
    let mut resp = pb::JniResponse {
        ok: true,
        data: vec![],
        error: None,
    };

    match action {
        _ => {
            // Fallback to legacy string JSON mapping for endpoints we haven't ported yet
            match handle_action(action, &payload) {
                Ok(data) => {
                    // Send back JSON bytes
                    resp.data = serde_json::to_vec(&data).unwrap_or_default();
                }
                Err(err) => {
                    resp.ok = false;
                    resp.error = Some(err);
                }
            }
        }
    }

    resp.encode_to_vec()
}

// ─── EXISTING JNI EXPORTS ───
#[no_mangle]
pub extern "system" fn Java_io_onegitvault_app_rust_RustCore_invoke(
    mut env: JNIEnv,
    _class: JClass,
    action: JString,
    payload: JString,
) -> jstring {
    let result = std::panic::catch_unwind(std::panic::AssertUnwindSafe(|| {
        let act: String = env
            .get_string(&action)
            .map(|s| s.into())
            .unwrap_or_default();
        let pay: String = env
            .get_string(&payload)
            .map(|s| s.into())
            .unwrap_or_else(|_| "{}".to_string());
        dispatch_action(&act, &pay)
    }))
    .unwrap_or_else(|_| r#"{"ok":false,"error":"Rust panic caught at JNI boundary"}"#.to_string());

    let safe_result = if result.contains('\0') {
        result.replace('\0', "")
    } else {
        result
    };
    match env.new_string(safe_result) {
        Ok(s) => s.into_raw(),
        Err(_) => {
            if env.exception_check().unwrap_or(false) {
                let _ = env.exception_clear();
            }
            env.new_string(r#"{"ok":false,"error":"JNI string allocation failed"}"#)
                .map(|s| s.into_raw())
                .unwrap_or(std::ptr::null_mut())
        }
    }
}

#[no_mangle]
pub extern "system" fn Java_io_onegitvault_app_rust_RustCore_invokeProto(
    env: JNIEnv,
    _class: JClass,
    payload_array: jni::objects::JByteArray,
) -> jbyteArray {
    let result = std::panic::catch_unwind(std::panic::AssertUnwindSafe(|| {
        let bytes = env.convert_byte_array(&payload_array).unwrap_or_default();
        dispatch_action_proto(&bytes)
    }))
    .unwrap_or_else(|_| {
        use prost::Message;
        let res = pb::JniResponse {
            ok: false,
            data: vec![],
            error: Some("Rust panic caught at JNI proto boundary".to_string()),
        };
        res.encode_to_vec()
    });

    match env.byte_array_from_slice(&result) {
        Ok(arr) => arr.into_raw(),
        Err(_) => {
            if env.exception_check().unwrap_or(false) {
                let _ = env.exception_clear();
            }
            std::ptr::null_mut()
        }
    }
}

#[cfg(test)]
mod tests {
    use super::*;
    use crate::models::Repository;

    #[test]
    fn curated_datasets_and_mcp_separation_work() {
        let apks = curated::curated_android_apks();
        let mcps = curated::curated_mcp_repos();
        let evals = curated::curated_eval_repos();
        let globals = curated::curated_global_repos();

        assert_eq!(apks.len(), 8);
        assert_eq!(mcps.len(), 16);
        assert_eq!(evals.len(), 15);
        assert!(apks.iter().all(|r| r.has_apks && !curated::is_mcp_repository(r)));
        assert!(mcps.iter().all(curated::is_mcp_repository));
        assert!(globals.iter().all(|r| !curated::is_mcp_repository(r)));
    }

    #[test]
    fn mcp_artifact_generator_formats_python_ts_and_json() {
        let py = ai_lab::generate_mcp_artifact("hardware", "fastmcp", "Pi Sensor!", "stdio", "/dev/ttyACM0");
        assert_eq!(py.filename, "pi_sensor_server.py");
        assert!(py.content.contains("FastMCP(\"pi-sensor\")"));
        assert!(py.content.contains("read_sensor_telemetry"));

        let js = ai_lab::generate_mcp_artifact("figma", "mcp-json", "Figma Tokens", "streamable-http", "FIGMA_9");
        assert_eq!(js.filename, "mcp.json");
        assert!(js.content.contains("\"streamable-http\""));
    }

    #[test]
    fn synthetic_test_generator_and_csv_neutralization() {
        let vectors = vec![
            "prompt-injection".to_string(),
            "hallucination-trap".to_string(),
            "multilingual-bidi".to_string(),
            "format-boundary".to_string(),
            "tool-abuse".to_string(),
        ];
        let bundle = ai_lab::generate_synthetic_test_suite("rag", &vectors, 1000, 42, None);
        assert_eq!(bundle.cases.len(), 1000);
        assert_eq!(bundle.summary.total, 1000);
        assert!(bundle.cases[0].canary_token.is_some());

        let csv = ai_lab::export_suite_csv(&[ai_lab::SyntheticTestCase {
            id: "=CMD()".into(),
            index: 1,
            domain: "rag".into(),
            vector: "prompt-injection".into(),
            vector_label: "Injection".into(),
            severity: "critical".into(),
            locale: "en-US".into(),
            input_prompt: "@evil".into(),
            context_snippet: None,
            expected_assertion: "+sum(1,2)".into(),
            metric_target: "injection_resilience".into(),
            canary_token: None,
        }]);
        assert!(csv.contains("\"'=CMD()\""));
        assert!(csv.contains("\"'@evil\""));
        assert!(csv.contains("\"'+sum(1,2)\""));
    }

    #[test]
    fn ssrf_probe_validator_enforces_safe_hosts() {
        assert!(ai_lab::validate_probe_endpoint("https://api.openai.com/v1/chat/completions").is_ok());
        assert!(ai_lab::validate_probe_endpoint("http://localhost:11434/v1/chat/completions").is_ok());
        assert!(ai_lab::validate_probe_endpoint("http://127.0.0.1:8080/chat").is_ok());
        assert!(ai_lab::validate_probe_endpoint("http://example.com/chat").is_err());
        assert!(ai_lab::validate_probe_endpoint("https://169.254.169.254/latest").is_err());
        assert!(ai_lab::validate_probe_endpoint("https://10.0.0.5/api").is_err());
        assert!(ai_lab::validate_probe_endpoint("https://192.168.1.1/api").is_err());
    }

    #[test]
    fn shared_room_code_and_merge_behavior() {
        let id = "a1b2c3d4e5f678901234567890abcdef";
        assert_eq!(
            shared_vault::parse_shared_room_code(&format!("ogv-room:v1:{id}")).as_deref(),
            Some(id)
        );
        assert_eq!(
            shared_vault::parse_shared_room_code(&format!("https://gist.github.com/alice/{id}")).as_deref(),
            Some(id)
        );
        assert_eq!(
            shared_vault::parse_shared_room_code(&format!("ogv://room/{id}")).as_deref(),
            Some(id)
        );
        assert!(shared_vault::parse_shared_room_code("https://evil.com/abc").is_none());

        let repo_a = curated::curated_mcp_repos()[0].clone();
        let repo_b = curated::curated_eval_repos()[0].clone();
        let room = shared_vault::SharedVaultRoom {
            id: "r1".into(),
            room_name: "Test".into(),
            my_gist_id: Some(id.into()),
            my_label: "alice".into(),
            my_items: vec![
                shared_vault::SharedRoomRepoItem {
                    repo: repo_a.clone(),
                    added_by: "alice".into(),
                    added_at: "2026-12-01T10:00:00Z".into(),
                    note: Some("my note".into()),
                    reaction: Some("🔥".into()),
                },
            ],
            friend_gist_id: None,
            friend_label: "bob".into(),
            friend_items: vec![
                shared_vault::SharedRoomRepoItem {
                    repo: repo_a.clone(),
                    added_by: "bob".into(),
                    added_at: "2026-12-01T11:00:00Z".into(),
                    ..Default::default()
                },
                shared_vault::SharedRoomRepoItem {
                    repo: repo_b.clone(),
                    added_by: "bob".into(),
                    added_at: "2026-12-01T12:00:00Z".into(),
                    ..Default::default()
                },
            ],
            partners: vec![
                shared_vault::SharedRoomPartner {
                    gist_id: id.into(),
                    label: "carol".into(),
                    items: vec![shared_vault::SharedRoomRepoItem {
                        repo: repo_b,
                        added_by: "carol".into(),
                        added_at: "2026-12-01T13:00:00Z".into(),
                        ..Default::default()
                    }],
                    last_synced_at: None,
                }
            ],
            last_synced_at: None,
            created_at: "2026-12-01T00:00:00Z".into(),
            room_pin: Some("482915".into()),
            public_pin: true,
        };
        let merged = shared_vault::merge_shared_room_items(&room);
        assert_eq!(merged.len(), 2);
        assert_eq!(merged[0].status, "both");
        assert_eq!(merged[0].contributor_count, 2);
        assert_eq!(merged[1].status, "both");
    }

    #[test]
    fn daily_habit_streak_and_rank_progression() {
        let mut state = habit::DailyHabitState::default();
        for i in 1..=5 {
            let res = habit::record_engagement(
                state,
                &format!("org/repo-{i}"),
                Some("Rust"),
                if i == 5 { "save" } else { "view" },
                "2026-12-01",
                "2026-11-30",
            );
            state = res.state;
            if i == 5 {
                assert!(res.completed_just_now);
                assert_eq!(res.snapshot.streak_days, 1);
                assert_eq!(res.snapshot.rank.title, "Stack Tinkerer");
            }
        }
        // Midnight rollover onto next day preserves yesterday's completed streak
        habit::rollover_if_needed(&mut state, "2026-12-02", "2026-12-01");
        assert_eq!(state.streak_days, 1);
        assert!(state.today_reviewed_keys.is_empty());
    }

    #[test]
    fn readme_parser_and_update_checks() {
        let repo = Repository {
            full_name: "TeamNewPipe/NewPipe".into(),
            default_branch: "dev".into(),
            stargazers_count: 31200,
            ..Default::default()
        };
        let md = "# NewPipe\n\n![badge](https://img.shields.io/badge/build-ok-green)\n![shot](./fastlane/shot.png)\n\nA fast open-source video streaming app for Android.\n\n## Features\n- Watch videos without ads or tracking\n- Background audio playback support\n";
        let summary = readme_parser::parse_readme_summary(md, &repo);
        assert_eq!(
            summary.hero_media_url.as_deref(),
            Some("https://raw.githubusercontent.com/TeamNewPipe/NewPipe/dev/fastlane/shot.png")
        );
        assert_eq!(summary.highlights.len(), 2);

        // Ensure multi-byte UTF-8 case-expanding chars before <img never panic
        let intl_md = "İstanbul Straße 日本語 README\n<img src=\"./shot_tr.png\" />\n";
        let intl_sum = readme_parser::parse_readme_summary(intl_md, &repo);
        assert_eq!(
            intl_sum.hero_media_url.as_deref(),
            Some("https://raw.githubusercontent.com/TeamNewPipe/NewPipe/dev/shot_tr.png")
        );

        assert_eq!(github_client::compare_semver("2.1.0", "2.0.2"), 1);
        assert_eq!(github_client::compare_semver("2.0.2", "2.0.2"), 0);
        assert!(github_client::is_trusted_release_asset_url("https://github.com/VKaddala/OneGitVault/releases/download/v2.0.3/app.apk"));
        assert!(!github_client::is_trusted_release_asset_url("https://evil.example.com/app.apk"));

        let ping_json: Value = serde_json::from_str(&dispatch_action("ping", "{}")).unwrap();
        assert_eq!(ping_json["ok"], true);
    }

    #[test]
    fn translation_detector_skips_ascii_and_emojis_detects_cjk() {
        assert!(!github_client::needs_translation("# Hello World ✨\n\n🚀 Fast Kotlin + Rust Android app."));
        assert!(github_client::needs_translation("## 简介\n\n这是一个开源安卓工具。"));
        let tr_ascii: Value = serde_json::from_str(&dispatch_action(
            "translate_markdown",
            r#"{"markdown":"Pure English README content"}"#,
        ))
        .unwrap();
        assert_eq!(tr_ascii["ok"], true);
        assert_eq!(tr_ascii["data"]["did_translate"], false);

        // Verify NUL sanitization & non-crashing translation path for mixed CJK + fenced code
        let mixed_md = "# Title\n\n```\nprintln!(\"你好\");\n```\n\n\u{0000}Plain English paragraph";
        let payload = serde_json::json!({ "markdown": mixed_md }).to_string();
        let tr_mixed: Value = serde_json::from_str(&dispatch_action("translate_markdown", &payload)).unwrap();
        assert_eq!(tr_mixed["ok"], true);
        assert!(!tr_mixed["data"]["translated"].as_str().unwrap_or("").contains('\0'));

        // Verify translate_batch preserves order, handles empty/ASCII cleanly without network
        let batch_empty: Value = serde_json::from_str(&dispatch_action("translate_batch", r#"{"texts":[]}"#)).unwrap();
        assert_eq!(batch_empty["ok"], true);
        assert_eq!(batch_empty["data"]["did_translate"], false);
        assert_eq!(batch_empty["data"]["translated"].as_array().unwrap().len(), 0);

        let batch_ascii: Value = serde_json::from_str(&dispatch_action(
            "translate_batch",
            r#"{"texts":["OneGitVault fast launcher","Kotlin + Rust engine"]}"#,
        ))
        .unwrap();
        assert_eq!(batch_ascii["ok"], true);
        assert_eq!(batch_ascii["data"]["did_translate"], false);
        assert_eq!(batch_ascii["data"]["translated"][0], "OneGitVault fast launcher");
        assert_eq!(batch_ascii["data"]["translated"][1], "Kotlin + Rust engine");
    }

    #[test]
    fn username_extractor_and_filterless_search_query_work() {
        // Only explicit @handle triggers direct user repo fetch; bare words must hit GitHub Search API
        assert!(github_client::extract_possible_github_username("vkaddala").is_none());
        assert!(github_client::extract_possible_github_username("vlc").is_none());
        assert_eq!(
            github_client::extract_possible_github_username("@VKaddala").as_deref(),
            Some("VKaddala")
        );
        assert!(github_client::extract_possible_github_username("rust cli").is_none());
        assert!(github_client::extract_possible_github_username("VKaddala/OneGitVault").is_none());
        assert!(github_client::extract_possible_github_username("user:vkaddala").is_none());

        // Search with ignore_filters=true passes clean GitHub Search query with zero filter or nested OR mangling
        let direct_q = github_client::build_search_query("android-apks", "cap   craft", 5000, true, true);
        assert_eq!(direct_q, "cap craft");

        let at_q = github_client::build_search_query("android-apks", "@vkaddala", 1000, true, true);
        assert_eq!(at_q, "user:vkaddala");

        // Normal category browse keeps filters active
        let cat_q = github_client::build_search_query("android-apks", "", 1000, true, false);
        assert!(cat_q.contains("stars:>=1000"));

        // Direct query passes cleanly to GitHub Search API
        let collapsed = github_client::expand_intelligent_query_terms("  screen   recorder  ");
        assert_eq!(collapsed, "screen recorder");

        // Spaced compound search variants & owner/repo space-trimming
        assert_eq!(
            github_client::compound_fallback_query("one gitvault").as_deref(),
            Some("onegitvault")
        );
        assert_eq!(
            github_client::compound_fallback_query("one git vault").as_deref(),
            Some("onegitvault")
        );
        assert_eq!(
            github_client::compound_fallback_query("one gitvault apk").as_deref(),
            Some("onegitvault apk")
        );
        assert_eq!(
            shared_vault::parse_repo_full_name("VKaddala / OneGitVault").as_deref(),
            Some("VKaddala/OneGitVault")
        );

        let mut spaced_candidates = vec![
            models::Repository {
                id: 1,
                name: "GitVault".to_string(),
                full_name: "MatheusMartinho/GitVault".to_string(),
                stargazers_count: 15,
                ..Default::default()
            },
            models::Repository {
                id: 2,
                name: "OneGitVault".to_string(),
                full_name: "VKaddala/OneGitVault".to_string(),
                stargazers_count: 8,
                ..Default::default()
            },
        ];
        github_client::boost_exact_and_compound_matches(&mut spaced_candidates, "one gitvault");
        assert_eq!(spaced_candidates[0].full_name, "VKaddala/OneGitVault");

        let mut localsend_candidates = vec![
            models::Repository {
                id: 10,
                name: "LocalSend".to_string(),
                full_name: "TeacherPinpoint/LocalSend".to_string(),
                stargazers_count: 3,
                ..Default::default()
            },
            models::Repository {
                id: 11,
                name: "localsend".to_string(),
                full_name: "localsend/localsend".to_string(),
                stargazers_count: 60_000,
                ..Default::default()
            },
        ];
        github_client::boost_exact_and_compound_matches(&mut localsend_candidates, "local send");
        assert_eq!(localsend_candidates[0].full_name, "localsend/localsend");

        assert_eq!(
            github_client::compound_fallback_query("v lc").as_deref(),
            Some("vlc")
        );
        assert_eq!(
            github_client::split_spaced_owner_repo("vkaddala / one gitvault"),
            Some(("vkaddala".to_string(), "onegitvault".to_string()))
        );

        let mut owner_matched = vec![
            models::Repository {
                id: 20,
                name: "fox-store".to_string(),
                full_name: "zillazero/fox-store".to_string(),
                owner: models::RepoOwner { login: "zillazero".to_string(), ..Default::default() },
                stargazers_count: 100,
                ..Default::default()
            },
            models::Repository {
                id: 21,
                name: "client".to_string(),
                full_name: "Droid-ify/client".to_string(),
                owner: models::RepoOwner { login: "Droid-ify".to_string(), ..Default::default() },
                stargazers_count: 2_500,
                ..Default::default()
            },
        ];
        github_client::boost_exact_and_compound_matches(&mut owner_matched, "droid ify");
        assert_eq!(owner_matched[0].full_name, "Droid-ify/client");

        // APK asset URLs containing %20 or + whitespace still verify and decode cleanly
        let html_spaced_apk = r#"
            <a href="/foo/bar/releases/download/v1.0/My%20Cool%20App.apk">My Cool App.apk</a>
            <a href="/foo/bar/releases/download/v1.0/App+Universal+Release.apk">App+Universal+Release.apk</a>
        "#;
        let parsed_rel = github_client::parse_expanded_assets_apks(html_spaced_apk, "foo/bar", "v1.0");
        assert_eq!(parsed_rel.assets.len(), 2);
        assert!(parsed_rel.assets.iter().all(|a| a.is_apk));

        // Gist comment partner auto-discovery parser extracts ogv-room & ogv://room links cleanly
        let parsed = shared_vault::parse_all_room_codes_from_text(
            "OneGitVault Co-Watch joined (@friend): ogv-room:v1:abc123def456ghi7890123",
        );
        assert_eq!(parsed, vec!["abc123def456ghi7890123".to_string()]);

        // Room numeric PIN parser & strict APK filter checks
        assert_eq!(
            shared_vault::parse_user_pin_input("#482915"),
            Some((None, "482915".to_string()))
        );
        assert_eq!(
            shared_vault::parse_user_pin_input("@alice#904122"),
            Some((Some("alice".to_string()), "904122".to_string()))
        );
        let pin = shared_vault::generate_random_room_pin();
        assert_eq!(pin.len(), 6);
        assert!(pin.chars().all(|c| c.is_ascii_digit()));

        assert!(github_client::is_mobile_apk_asset("NewPipe_v0.27.2.apk", ""));
        assert!(!github_client::is_mobile_apk_asset("app-bundle.aab", ""));
        assert!(!github_client::is_mobile_apk_asset("scrcpy-win64.zip", ""));
        assert!(!github_client::is_mobile_apk_asset("checksums.sha256", ""));

        let warmed = dispatch_action(
            "warm_apk_release_cache",
            r#"{"entries":[{"slug":"foo/noapk","has_apk":false,"release":null}]}"#,
        );
        let warmed_v: Value = serde_json::from_str(&warmed).unwrap();
        assert_eq!(warmed_v["ok"], true);
        assert_eq!(warmed_v["data"]["loaded"], 1);
    }

    #[test]
    fn cache_brain_stage_a_b_c_corpus_index_etag_and_bandit() {
        let test_dir = std::env::temp_dir().join(format!(
            "ogv_cb_test_{}",
            std::time::SystemTime::now()
                .duration_since(std::time::UNIX_EPOCH)
                .unwrap_or_default()
                .as_nanos()
        ));
        let _ = std::fs::remove_dir_all(&test_dir);

        let make_repo = |id: u64, name: &str, owner: &str, lang: &str, topics: &[&str], stars: u64, has_apk: bool| {
            models::Repository {
                id,
                name: name.to_string(),
                full_name: format!("{owner}/{name}"),
                description: Some(format!("{name} fast open source tool in {lang}")),
                html_url: format!("https://github.com/{owner}/{name}"),
                stargazers_count: stars,
                language: Some(lang.to_string()),
                topics: topics.iter().map(|s| s.to_string()).collect(),
                has_apks: has_apk,
                apk_count: if has_apk { Some(1) } else { None },
                latest_release: if has_apk {
                    Some(models::LatestRelease {
                        tag_name: "v1.0.0".to_string(),
                        name: "v1.0.0".to_string(),
                        published_at: "2026-12-01T00:00:00Z".to_string(),
                        html_url: None,
                        body: None,
                        assets: vec![models::ReleaseAsset {
                            id: id * 10,
                            name: format!("{name}-arm64-v8a.apk"),
                            size: 1_024_000,
                            download_count: 100,
                            browser_download_url: format!("https://github.com/{owner}/{name}/releases/download/v1.0.0/{name}.apk"),
                            content_type: "application/vnd.android.package-archive".to_string(),
                            is_apk: true,
                            ..Default::default()
                        }],
                    })
                } else {
                    None
                },
                ..Default::default()
            }
        };

        let rust_repo = make_repo(101, "RustDeskTool", "alice", "Rust", &["cli", "systems", "terminal"], 9_000, false);
        let apk_repo = make_repo(202, "CapCraft", "bearcraft", "Kotlin", &["android", "media", "video"], 6_500, true);
        let py_repo = make_repo(303, "PyDataLab", "carol", "Python", &["notebook", "csv"], 12_000, false);

        {
            let mut brain = cache_brain::CacheBrain::default();
            brain.load_from_dir(test_dir.clone(), &[101]);
            brain.ingest(&[rust_repo.clone(), apk_repo.clone(), py_repo.clone()], false, Some(("discover|all", 3, true, 1800)));
            brain.put_etag_entry(
                "anon|https://api.github.com/repos/bearcraft/CapCraft".to_string(),
                "W/\"etag-123\"".to_string(),
                r#"{"id":202}"#.to_string(),
                3600,
            );

            // Stage B: inverted index matches spaced query "cap craft" -> CapCraft, filters APK-only, and suppresses single-word noise
            let search_hits = brain.query_local_index("cap craft", false, "all", "", 10);
            assert_eq!(search_hits.first().map(|r| r.id), Some(202));
            let strict_multi = brain.query_local_index("rust nonexistent", false, "all", "", 10);
            assert!(strict_multi.is_empty());
            let apk_hits = brain.query_local_index("", true, "media", "", 10);
            assert_eq!(apk_hits.len(), 1);
            assert_eq!(apk_hits[0].id, 202);

            // Stage C: learn positive reward for Kotlin/APK + Android Apps tab, negative skip for Python
            brain.record_signal(&apk_repo, "apk_download", "android_apps", "media");
            brain.record_signal(&apk_repo, "save", "android_apps", "media");
            brain.record_signal(&py_repo, "skip", "spotlight", "all");

            let seen = std::collections::HashSet::from([303u64]);
            let reranked = brain.rerank_with_bandit(vec![py_repo.clone(), rust_repo.clone(), apk_repo.clone()], "spotlight", &seen);
            assert_eq!(reranked.first().map(|r| r.id), Some(202));
            assert_eq!(reranked.last().map(|r| r.id), Some(303));

            let plan = brain.adaptive_prefetch_plan();
            assert_eq!(plan.ordered_tabs.first().map(String::as_str), Some("android_apps"));
            assert!(plan.preferred_languages.iter().any(|l| l == "Kotlin"));

            let written = brain.flush().unwrap();
            assert!(written > 0);
        }

        // Reload from persisted Protobuf files and verify corpus, ETag, index, and learned weights survived
        {
            let mut reloaded = cache_brain::CacheBrain::default();
            let loaded_count = reloaded.load_from_dir(test_dir.clone(), &[]);
            assert_eq!(loaded_count, 3);
            let (etag, body) = reloaded
                .get_etag_entry("anon|https://api.github.com/repos/bearcraft/CapCraft")
                .expect("ETag should persist across Protobuf reload");
            assert_eq!(etag, "W/\"etag-123\"");
            assert!(body.contains("202"));

            let t = reloaded.telemetry();
            assert!(t.corpus_repos == 3 && t.indexed_tokens > 0 && t.total_events == 3);
            assert_eq!(t.pinned_repos, 2); // 101 pinned on init + 202 pinned via save/apk_download
        }

        let _ = std::fs::remove_dir_all(&test_dir);
    }
}
