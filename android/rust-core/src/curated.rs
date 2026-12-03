use crate::models::{
    CategoryMeta, LatestRelease, ReleaseAsset, RepoLicense, RepoOwner, Repository, SpotlightKeyword,
};

pub fn is_mcp_repository(repo: &Repository) -> bool {
    const MCP_TOPICS: &[&str] = &[
        "mcp",
        "mcp-server",
        "mcp-client",
        "model-context-protocol",
        "fastmcp",
    ];
    for t in &repo.topics {
        let lower = t.to_lowercase();
        if MCP_TOPICS.contains(&lower.as_str()) {
            return true;
        }
    }
    let ident = format!("{} {}", repo.full_name, repo.name).to_lowercase();
    for token in ident.split(|c: char| !c.is_alphanumeric() && c != '-') {
        if matches!(token, "fastmcp" | "mcp" | "mcp-server" | "mcp-client") {
            return true;
        }
    }
    if let Some(desc) = &repo.description {
        if desc.to_lowercase().contains("model context protocol") {
            return true;
        }
    }
    false
}

pub fn apk_categories() -> Vec<CategoryMeta> {
    vec![
        cat(
            "android-apks",
            "Android",
            "Android",
            "topic:android",
            "All Android repositories, mobile frameworks, tools, and applications",
        ),
        cat(
            "direct-apk",
            "APK",
            "InstallMobile",
            "topic:apk",
            "Repositories focused on standalone Android APK releases",
        ),
        cat(
            "android-app",
            "Android App",
            "PhoneAndroid",
            "topic:android-app",
            "Native & cross-platform Android applications",
        ),
        cat(
            "mobile-app",
            "Mobile App",
            "Apps",
            "topic:mobile-app",
            "Mobile applications targeting Android and cross-platform devices",
        ),
        cat(
            "mobile",
            "Mobile",
            "Devices",
            "topic:mobile",
            "Mobile ecosystems, SDKs, utilities, and companion mobile builds",
        ),
        cat(
            "android-media",
            "Media & Streaming",
            "VideoLibrary",
            "topic:android media",
            "Video players, audio streams, YouTube clients, and media downloader APKs",
        ),
        cat(
            "android-tools",
            "Tools & System",
            "Build",
            "topic:android tools",
            "Terminal emulators, file managers, debuggers, and system utility APKs",
        ),
        cat(
            "android-security",
            "Privacy & Security",
            "Security",
            "topic:android privacy",
            "VPNs, firewalls, encrypted vaults, and security tool APKs",
        ),
        cat(
            "android-custom",
            "Launchers & UI",
            "PhoneAndroid",
            "topic:android launcher",
            "Custom home launchers, weather apps, and user interface APKs",
        ),
        cat(
            "android-ai",
            "AI & Productivity",
            "AutoAwesome",
            "topic:android notes",
            "On-device AI assistants, readers, and productivity Android APKs",
        ),
    ]
}

pub fn verified_apk_seed_slugs(category_id: &str) -> Vec<&'static str> {
    match category_id {
        "mobile-app" | "mobile" => vec![
            "immich-app/immich",
            "organicmaps/organicmaps",
            "localsend/localsend",
            "ente-io/ente",
            "bitwarden/android",
            "ankidroid/Anki-Android",
            "syncthing/syncthing-android",
            "nextcloud/android",
            "TeamNewPipe/NewPipe",
            "JunkFood02/Seal",
            "ProtonVPN/android-app",
            "beemdevelopment/Aegis",
        ],
        "android-media" => vec![
            "TeamNewPipe/NewPipe",
            "libre-tube/LibreTube",
            "JunkFood02/Seal",
            "deniscerri/ytdlnis",
            "OuterTune/OuterTune",
            "AntennaPod/AntennaPod",
            "vfsfitvnm/ViMusic",
            "KRTirtho/spotube",
            "Sangwan5688/BlackHole",
            "anilbeesetti/nextplayer",
            "aniyomiorg/aniyomi",
            "fast4x/RiMusic",
        ],
        "android-tools" => vec![
            "ImranR98/Obtainium",
            "localsend/localsend",
            "termux/termux-app",
            "ReVanced/revanced-manager",
            "whyorean/AuroraStore",
            "Droid-ify/client",
            "F-Droid/fdroidclient",
            "T8RIN/ImageToolbox",
            "RikkaApps/Shizuku",
            "FossifyOrg/Gallery",
            "FossifyOrg/File-Manager",
            "syncthing/syncthing-android",
        ],
        "android-security" => vec![
            "beemdevelopment/Aegis",
            "M66B/NetGuard",
            "Kunzisoft/KeePassDX",
            "2dust/v2rayNG",
            "MatsuriDayo/NekoBoxForAndroid",
            "celzero/rethink-app",
            "bitwarden/android",
            "uazo/cromite",
            "Mullvad/mullvadvpn-app",
            "ProtonVPN/android-app",
        ],
        "android-custom" => vec![
            "LawnchairLauncher/lawnchair",
            "breezy-weather/breezy-weather",
            "MM2-0/Kvaesitso",
            "d4rken-org/sdmaid-se",
            "NeoApplications/Neo-Launcher",
            "Helium314/HeliBoard",
            "FossifyOrg/Launcher",
            "FossifyOrg/Calendar",
        ],
        "android-ai" => vec![
            "mihonapp/mihon",
            "Ashinch/ReadYou",
            "KotatsuApp/Kotatsu",
            "organicmaps/organicmaps",
            "streetcomplete/StreetComplete",
            "ankidroid/Anki-Android",
            "FossifyOrg/Notes",
            "tuskyapp/Tusky",
            "nextcloud/android",
            "Thunderbird/thunderbird-android",
        ],
        _ => vec![
            "TeamNewPipe/NewPipe",
            "ImranR98/Obtainium",
            "localsend/localsend",
            "JunkFood02/Seal",
            "libre-tube/LibreTube",
            "beemdevelopment/Aegis",
            "termux/termux-app",
            "mihonapp/mihon",
            "breezy-weather/breezy-weather",
            "ReVanced/revanced-manager",
            "M66B/NetGuard",
            "immich-app/immich",
            "OuterTune/OuterTune",
            "AntennaPod/AntennaPod",
            "deniscerri/ytdlnis",
            "T8RIN/ImageToolbox",
            "Droid-ify/client",
            "Kunzisoft/KeePassDX",
            "LawnchairLauncher/lawnchair",
            "MM2-0/Kvaesitso",
            "organicmaps/organicmaps",
            "ankidroid/Anki-Android",
            "Helium314/HeliBoard",
            "d4rken-org/sdmaid-se",
            "F-Droid/fdroidclient",
            "2dust/v2rayNG",
            "celzero/rethink-app",
            "RikkaApps/Shizuku",
            "anilbeesetti/nextplayer",
            "Ashinch/ReadYou",
            "FossifyOrg/Gallery",
            "FossifyOrg/File-Manager",
            "FossifyOrg/Notes",
            "uazo/cromite",
            "nextcloud/android",
            "bitwarden/android",
        ],
    }
}

pub fn explore_categories() -> Vec<CategoryMeta> {
    vec![
        cat("all", "Explore", "AutoAwesome", "stars:>1000", "Global open source repositories across all technology sectors"),
        cat("ai-ml", "AI & Machine Learning", "Psychology", "ai machine-learning OR deep-learning OR llm stars:>=100", "Deep learning models, LLM frameworks, and agentic tools"),
        cat("llm-evals", "LLM Evals & Red-Team", "Biotech", "llm-evaluation OR prompt-injection OR synthetic-data in:name,description,topics stars:>=50", "Synthetic test generators, prompt injection scanners, and eval harnesses"),
        cat("videography-media", "Videography & Media", "VideoLibrary", "media video OR audio OR ffmpeg OR streaming stars:>=100", "Video editors, ffmpeg pipelines, and streaming engines"),
        cat("web-frameworks", "Web & Frameworks", "Language", "web react OR vue OR svelte OR frontend stars:>=100", "Frontend frameworks, fullstack runtimes, and UI engines"),
        cat("developer-tools", "Developer Tools", "Build", "developer-tools OR cli OR compiler OR debugger stars:>=100", "Compilers, package managers, CLIs, and debuggers"),
        cat("security-privacy", "Security & Privacy", "Security", "security vpn OR privacy OR cryptography stars:>=100", "Auditing tools, zero-knowledge, and defense suites"),
        cat("cloud-devops", "Cloud & DevOps", "CloudQueue", "devops docker OR kubernetes OR cloud stars:>=100", "Container runtimes, IaC, and orchestration"),
        cat("databases-storage", "Databases & Storage", "Storage", "database sql OR nosql OR redis OR postgresql stars:>=100", "Distributed databases, vector stores, and SQL engines"),
        cat("mobile-desktop", "Mobile & Desktop", "PhoneAndroid", "mobile flutter OR react-native OR desktop OR kotlin stars:>=100", "Native mobile clients and cross-platform apps"),
    ]
}

pub fn spotlight_keywords() -> Vec<SpotlightKeyword> {
    vec![
        kw("🤖 AI Agents", "ai-agents"),
        kw("🧠 Local LLM", "ollama"),
        kw("🧪 LLM Red-Team", "llm-evaluation"),
        kw("📱 Android APK", "android apk"),
        kw("🦀 Rust CLI", "rust cli"),
        kw("📦 Self-Hosted", "self-hosted"),
        kw("🔒 Cybersecurity", "cybersecurity"),
        kw("🎥 Screen Mirror", "scrcpy"),
        kw("⚡ Material You", "jetpack-compose"),
        kw("🎮 Godot Engine", "godot"),
    ]
}

fn kw(label: &str, query: &str) -> SpotlightKeyword {
    SpotlightKeyword {
        label: label.to_string(),
        query: query.to_string(),
    }
}

fn cat(id: &str, label: &str, icon: &str, query: &str, description: &str) -> CategoryMeta {
    CategoryMeta {
        id: id.to_string(),
        label: label.to_string(),
        icon: icon.to_string(),
        query: query.to_string(),
        description: description.to_string(),
    }
}

#[allow(clippy::too_many_arguments)]
fn make_repo(
    id: u64,
    full_name: &str,
    description: &str,
    stars: u64,
    forks: u64,
    language: &str,
    topics: &[&str],
    avatar_url: &str,
    spdx: &str,
    branch: &str,
) -> Repository {
    let (login, name) = full_name.split_once('/').unwrap_or((full_name, full_name));
    Repository {
        id,
        name: name.to_string(),
        full_name: full_name.to_string(),
        description: Some(description.to_string()),
        html_url: format!("https://github.com/{full_name}"),
        stargazers_count: stars,
        forks_count: forks,
        open_issues_count: 90,
        watchers_count: stars,
        language: Some(language.to_string()),
        topics: topics.iter().map(|s| (*s).to_string()).collect(),
        updated_at: "2026-11-30T12:00:00Z".to_string(),
        created_at: "2024-01-01T00:00:00Z".to_string(),
        pushed_at: "2026-11-30T12:00:00Z".to_string(),
        clone_url: format!("https://github.com/{full_name}.git"),
        default_branch: branch.to_string(),
        owner: RepoOwner {
            login: login.to_string(),
            avatar_url: avatar_url.to_string(),
            html_url: format!("https://github.com/{login}"),
        },
        license: Some(RepoLicense {
            key: spdx.to_lowercase(),
            name: spdx.to_string(),
            spdx_id: spdx.to_string(),
        }),
        has_apks: false,
        apk_count: None,
        latest_release: None,
    }
}

#[allow(clippy::too_many_arguments)]
fn make_apk_repo(
    id: u64,
    full_name: &str,
    description: &str,
    stars: u64,
    forks: u64,
    language: &str,
    topics: &[&str],
    avatar_url: &str,
    branch: &str,
    tag: &str,
    release_name: &str,
    published_at: &str,
    asset_id: u64,
    apk_name: &str,
    apk_size: u64,
    dl_url: &str,
) -> Repository {
    let mut r = make_repo(id, full_name, description, stars, forks, language, topics, avatar_url, "GPL-3.0", branch);
    r.has_apks = true;
    r.apk_count = Some(1);
    r.latest_release = Some(LatestRelease {
        tag_name: tag.to_string(),
        name: release_name.to_string(),
        published_at: published_at.to_string(),
        html_url: Some(format!("https://github.com/{full_name}/releases/tag/{tag}")),
        body: None,
        assets: vec![ReleaseAsset {
            id: asset_id,
            name: apk_name.to_string(),
            size: apk_size,
            download_count: 250000,
            browser_download_url: dl_url.to_string(),
            content_type: "application/vnd.android.package-archive".to_string(),
            is_apk: true,
            release_tag: Some(tag.to_string()),
            release_name: Some(release_name.to_string()),
            release_body: None,
            release_url: Some(format!("https://github.com/{full_name}/releases/tag/{tag}")),
            published_at: Some(published_at.to_string()),
            digest: None,
        }],
    });
    r
}

pub fn curated_android_apks() -> Vec<Repository> {
    vec![
        make_apk_repo(
            111001, "TeamNewPipe/NewPipe",
            "A libre lightweight streaming front-end for Android without proprietary Google Play Services.",
            31200, 2900, "Java", &["android", "apk", "youtube", "streaming", "foss", "privacy"],
            "https://avatars.githubusercontent.com/u/19208000?v=4", "dev",
            "v0.27.2", "NewPipe v0.27.2", "2024-10-15T14:30:00Z", 501,
            "NewPipe_v0.27.2.apk", 13800000,
            "https://github.com/TeamNewPipe/NewPipe/releases/download/v0.27.2/NewPipe_v0.27.2.apk",
        ),
        make_apk_repo(
            111002, "ReVanced/revanced-manager",
            "The official Android application to use ReVanced on Android. Patch your favorite Android apps on-device.",
            18400, 1250, "Flutter", &["android", "apk", "revanced", "patcher", "flutter", "mod"],
            "https://avatars.githubusercontent.com/u/100788647?v=4", "main",
            "v1.20.1", "ReVanced Manager v1.20.1", "2024-11-02T18:00:00Z", 502,
            "revanced-manager-v1.20.1.apk", 26500000,
            "https://github.com/ReVanced/revanced-manager/releases/download/v1.20.1/revanced-manager-v1.20.1.apk",
        ),
        make_apk_repo(
            111003, "JunkFood02/Seal",
            "Video/Audio downloader for Android, based on yt-dlp, designed with Material You.",
            16800, 780, "Kotlin", &["android", "apk", "material-you", "yt-dlp", "downloader", "kotlin"],
            "https://avatars.githubusercontent.com/u/51933454?v=4", "main",
            "v1.12.4", "Seal 1.12.4", "2024-09-18T10:00:00Z", 503,
            "Seal-1.12.4-arm64-v8a-release.apk", 38400000,
            "https://github.com/JunkFood02/Seal/releases/download/v1.12.4/Seal-1.12.4-arm64-v8a-release.apk",
        ),
        make_apk_repo(
            111004, "termux/termux-app",
            "Termux - a terminal emulator application for Android OS extendible by variety of packages.",
            34100, 4200, "Java", &["android", "apk", "terminal", "linux", "bash", "cli"],
            "https://avatars.githubusercontent.com/u/13210343?v=4", "master",
            "v0.118.1", "Termux v0.118.1", "2024-08-10T12:00:00Z", 504,
            "termux-app_v0.118.1+github-debug_arm64-v8a.apk", 97800000,
            "https://github.com/termux/termux-app/releases/download/v0.118.1/termux-app_v0.118.1+github-debug_arm64-v8a.apk",
        ),
        make_apk_repo(
            111005, "vfsfitvnm/ViMusic",
            "An Android application for streaming music from YouTube Music without account or ads.",
            14500, 980, "Kotlin", &["android", "apk", "music", "streaming", "material-you", "kotlin"],
            "https://avatars.githubusercontent.com/u/25123961?v=4", "master",
            "v0.5.4", "ViMusic v0.5.4", "2023-10-12T16:00:00Z", 505,
            "app-release.apk", 5800000,
            "https://github.com/vfsfitvnm/ViMusic/releases/download/v0.5.4/app-release.apk",
        ),
        make_apk_repo(
            111006, "LawnchairLauncher/lawnchair",
            "Free, open-source, customizable launcher for Android based on Launcher3.",
            13200, 1800, "Kotlin", &["android", "apk", "launcher", "pixel", "customization", "kotlin"],
            "https://avatars.githubusercontent.com/u/32790695?v=4", "develop",
            "14-beta2", "Lawnchair 14 Beta 2", "2024-07-25T11:00:00Z", 506,
            "Lawnchair.14.Beta.2.apk", 21400000,
            "https://github.com/LawnchairLauncher/lawnchair/releases/download/14-beta2/Lawnchair.14.Beta.2.apk",
        ),
        make_apk_repo(
            111007, "whyorean/AuroraStore",
            "Aurora Store is an unofficial, FOSS client to Google Play store with an elegant Material design.",
            9800, 890, "Kotlin", &["android", "apk", "play-store", "privacy", "f-droid", "foss"],
            "https://avatars.githubusercontent.com/u/15264022?v=4", "master",
            "4.5.1", "Aurora Store 4.5.1", "2024-05-19T10:00:00Z", 507,
            "AuroraStore_4.5.1.apk", 7900000,
            "https://github.com/whyorean/AuroraStore/releases/download/4.5.1/AuroraStore_4.5.1.apk",
        ),
        make_apk_repo(
            111008, "M66B/NetGuard",
            "A simple way to block access to the internet per application on Android without rooting.",
            11400, 1300, "Java", &["android", "apk", "firewall", "security", "privacy", "vpn"],
            "https://avatars.githubusercontent.com/u/2552790?v=4", "master",
            "2.316", "NetGuard 2.316", "2024-03-14T08:00:00Z", 508,
            "NetGuard-v2.316-release.apk", 3800000,
            "https://github.com/M66B/NetGuard/releases/download/2.316/NetGuard-v2.316-release.apk",
        ),
    ]
}

pub fn curated_mcp_repos() -> Vec<Repository> {
    vec![
        make_repo(890668799, "modelcontextprotocol/servers", "Model Context Protocol Reference Servers for databases, filesystems, web fetching, and developer integrations.", 92379, 11996, "TypeScript", &["mcp", "mcp-server", "model-context-protocol", "ai-agents", "typescript"], "https://avatars.githubusercontent.com/u/182288589?v=4", "MIT", "main"),
        make_repo(896335270, "punkpeye/awesome-mcp-servers", "A curated collection of Model Context Protocol servers across hardware GPIO, CRM tools, databases, and design tokens.", 98667, 21278, "TypeScript", &["ai", "mcp", "mcp-server", "awesome"], "https://avatars.githubusercontent.com/u/108313943?v=4", "MIT", "main"),
        make_repo(288180001, "PrefectHQ/fastmcp", "The fast, Pythonic way to build Model Context Protocol (MCP) servers and clients.", 28818, 2150, "Python", &["mcp", "fastmcp", "python", "mcp-server", "ai-agents"], "https://avatars.githubusercontent.com/u/39270919?v=4", "Apache-2.0", "main"),
        make_repo(862584018, "modelcontextprotocol/python-sdk", "The official Python SDK for Model Context Protocol servers and clients.", 25015, 4189, "Python", &["mcp", "mcp-client", "mcp-server", "python"], "https://avatars.githubusercontent.com/u/182288589?v=4", "MIT", "main"),
        make_repo(862578138, "modelcontextprotocol/typescript-sdk", "The official TypeScript SDK for Model Context Protocol servers and clients.", 13851, 2453, "TypeScript", &["mcp", "mcp-client", "mcp-server", "typescript"], "https://avatars.githubusercontent.com/u/182288589?v=4", "MIT", "main"),
        make_repo(931892749, "GLips/Figma-Context-MCP", "MCP server to provide Figma layout information and design component tokens to AI coding agents like Cursor.", 16347, 1299, "TypeScript", &["ai", "cursor", "figma", "mcp", "typescript"], "https://avatars.githubusercontent.com/u/842883?v=4", "MIT", "main"),
        make_repo(955620917, "upstash/context7", "Pulls live, version-accurate library documentation directly into AI coding assistants via MCP.", 65693, 3289, "TypeScript", &["mcp", "mcp-server", "llm", "docs", "typescript"], "https://avatars.githubusercontent.com/u/74989412?v=4", "MIT", "main"),
        make_repo(952688112, "microsoft/playwright-mcp", "Official Microsoft Playwright MCP server enabling AI agents to interact with live web pages reliably.", 40349, 3516, "TypeScript", &["mcp", "playwright", "browser", "automation"], "https://avatars.githubusercontent.com/u/6154722?v=4", "Apache-2.0", "main"),
        make_repo(942771284, "github/github-mcp-server", "GitHub official MCP server for browsing issues, PRs, code scanning alerts, and repositories.", 34868, 5457, "Go", &["github", "mcp", "mcp-server", "go"], "https://avatars.githubusercontent.com/u/9919?v=4", "MIT", "main"),
        make_repo(867337374, "modelcontextprotocol/inspector", "Visual developer debugger and deterministic testing tool for Model Context Protocol servers.", 11392, 1591, "TypeScript", &["mcp", "debug", "cli", "testing"], "https://avatars.githubusercontent.com/u/182288589?v=4", "MIT", "main"),
        make_repo(956283541, "BrowserMCP/mcp", "Automate your existing browser tab cleanly with Claude, Cursor, and coding assistants over MCP.", 7429, 613, "TypeScript", &["mcp", "browser-automation", "cursor", "claude"], "https://avatars.githubusercontent.com/u/206284192?v=4", "Apache-2.0", "main"),
        make_repo(897809208, "sooperset/mcp-atlassian", "MCP server connecting AI assistants to Confluence workspaces, Jira tickets, and CRM/ops sprints.", 6175, 1470, "Python", &["mcp", "jira", "confluence", "crm", "atlassian"], "https://avatars.githubusercontent.com/u/32061883?v=4", "MIT", "main"),
        make_repo(945530209, "bytebase/dbhub", "Token-conscious database MCP server for Postgres, MySQL, SQL Server, Oracle, SQLite, and ClickHouse.", 4026, 372, "TypeScript", &["mcp", "database", "sql", "postgres", "sqlite"], "https://avatars.githubusercontent.com/u/74386897?v=4", "MIT", "main"),
        make_repo(895268756, "cloudflare/mcp-server-cloudflare", "Cloudflare MCP servers for managing Workers, D1 databases, KV storage, and R2 buckets via AI.", 4505, 588, "TypeScript", &["mcp", "cloudflare", "database", "cloud"], "https://avatars.githubusercontent.com/u/314135?v=4", "Apache-2.0", "main"),
        make_repo(906447572, "supabase/mcp", "Connect Supabase Postgres databases, Edge Functions, and auth tables safely to your AI assistants.", 3030, 447, "TypeScript", &["mcp", "supabase", "postgres", "database"], "https://avatars.githubusercontent.com/u/54469796?v=4", "Apache-2.0", "main"),
        make_repo(905450127, "zcaceres/markdownify-mcp", "Convert PDFs, webpages, slides, audio, and docs directly into clean Markdown via Model Context Protocol.", 3009, 253, "TypeScript", &["mcp", "markdown", "claude", "documents"], "https://avatars.githubusercontent.com/u/10032979?v=4", "MIT", "main"),
    ]
}

pub fn curated_eval_repos() -> Vec<Repository> {
    vec![
        make_repo(633927609, "promptfoo/promptfoo", "Test prompts, agents & RAGs. Red-teaming, pentesting, and CI/CD vulnerability scanning for AI apps.", 27857, 2890, "TypeScript", &["evaluation", "llm", "red-teaming", "prompt-injection"], "https://avatars.githubusercontent.com/u/137907881?v=4", "MIT", "main"),
        make_repo(642497346, "langfuse/langfuse", "Open-source AI engineering platform for tracing, dataset evals, prompt testing, and observability.", 38018, 4351, "TypeScript", &["evaluation", "observability", "llmops", "tracing"], "https://avatars.githubusercontent.com/u/134601687?v=4", "MIT", "main"),
        make_repo(587050620, "stanfordnlp/dspy", "Framework for systematically evaluating, testing, and optimizing structured LLM programs.", 39323, 3569, "Python", &["llm", "evaluation", "rag", "optimization"], "https://avatars.githubusercontent.com/u/3046006?v=4", "MIT", "main"),
        make_repo(676829188, "confident-ai/deepeval", "The open-source LLM Evaluation Framework for hallucinations, faithfulness, synthetic edge cases, and agent tests.", 19739, 2291, "Python", &["evaluation-framework", "llm-evaluation", "synthetic-data", "hallucination"], "https://avatars.githubusercontent.com/u/130858411?v=4", "Apache-2.0", "main"),
        make_repo(592489166, "openai/evals", "Framework for evaluating LLMs and LLM systems with an open-source registry of benchmarks.", 19820, 3137, "Python", &["evaluation", "benchmarks", "llm", "testing"], "https://avatars.githubusercontent.com/u/14957082?v=4", "MIT", "main"),
        make_repo(637924634, "vibrantlabsai/ragas", "Evaluation and synthetic test-data generation framework for RAG accuracy and faithfulness.", 16484, 1877, "Python", &["evaluation", "llm", "rag", "synthetic-data"], "https://avatars.githubusercontent.com/u/122604797?v=4", "Apache-2.0", "main"),
        make_repo(564072810, "Arize-ai/phoenix", "AI Observability and Evaluation platform for benchmarking hallucinations, traces, and experiments.", 12490, 1347, "Python", &["ai-observability", "evaluation", "hallucination"], "https://avatars.githubusercontent.com/u/59858760?v=4", "Apache-2.0", "main"),
        make_repo(132975485, "cleanlab/cleanlab", "Data-centric AI engine for detecting hallucinations, label errors, and confidence scores in LLM data.", 11763, 945, "Python", &["synthetic-data", "hallucination", "evaluation"], "https://avatars.githubusercontent.com/u/90712480?v=4", "Apache-2.0", "main"),
        make_repo(639097338, "NVIDIA/garak", "LLM vulnerability scanner: probes for prompt injection, jailbreaks, hallucinations, and data leaks.", 10257, 1550, "Python", &["llm-evaluation", "llm-security", "prompt-injection"], "https://avatars.githubusercontent.com/u/1728152?v=4", "Apache-2.0", "main"),
        make_repo(594609262, "guardrails-ai/guardrails", "Validate structured LLM outputs, enforce input/output safety policies, and block PII or prompt leaks.", 7656, 751, "Python", &["guardrails", "llm-safety", "validation"], "https://avatars.githubusercontent.com/u/140440022?v=4", "Apache-2.0", "main"),
        make_repo(629494390, "NVIDIA-NeMo/Guardrails", "Programmable safety and security guardrails for LLM chatbots and agentic applications.", 7614, 921, "Python", &["guardrails", "llm-safety", "llm-security", "jailbreak"], "https://avatars.githubusercontent.com/u/213689629?v=4", "Apache-2.0", "main"),
        make_repo(717825710, "Giskard-AI/giskard-oss", "Open-Source Evaluation & Testing library for LLM Agents, edge-case generation, and robustness scanning.", 5976, 520, "Python", &["llm-evaluation", "synthetic-data", "red-teaming"], "https://avatars.githubusercontent.com/u/71782571?v=4", "Apache-2.0", "main"),
        make_repo(309504885, "truera/trulens", "Evaluation and tracking for RAG groundedness, relevance, and multi-step AI agents.", 3708, 418, "Python", &["agent-evaluation", "observability", "rag"], "https://avatars.githubusercontent.com/u/51224128?v=4", "MIT", "main"),
        make_repo(705695450, "argilla-io/distilabel", "Framework for synthetic data and AI feedback pipelines to build scalable evaluation benchmarks.", 3473, 269, "Python", &["synthetic-data", "llms", "rlaif"], "https://avatars.githubusercontent.com/u/18415507?v=4", "Apache-2.0", "main"),
        make_repo(748650671, "huggingface/lighteval", "Hugging Face all-in-one toolkit for evaluating LLMs accurately across custom suites.", 2595, 633, "Python", &["evaluation-framework", "huggingface", "llm"], "https://avatars.githubusercontent.com/u/25720743?v=4", "MIT", "main"),
    ]
}

pub fn curated_global_repos() -> Vec<Repository> {
    let mut base = vec![
        make_repo(10270250, "react/react", "The library for web and native user interfaces, maintained by Meta and the open source community.", 252982, 51897, "JavaScript", &["javascript", "frontend", "ui", "web", "frameworks"], "https://avatars.githubusercontent.com/u/102812?v=4", "MIT", "main"),
        make_repo(658928958, "ollama/ollama", "Get up and running with Llama, Mistral, Gemma, and other large language models locally.", 188636, 19302, "Go", &["llm", "ai", "llama", "local-ai", "machine-learning"], "https://avatars.githubusercontent.com/u/151674099?v=4", "MIT", "main"),
        make_repo(31792824, "flutter/flutter", "Build fast, multi-platform apps for mobile, web, and desktop from a single Dart codebase.", 181495, 31979, "Dart", &["flutter", "dart", "cross-platform", "mobile"], "https://avatars.githubusercontent.com/u/14101776?v=4", "BSD-3-Clause", "master"),
        make_repo(155220641, "huggingface/transformers", "State-of-the-art Machine Learning for PyTorch, TensorFlow, and JAX with pre-trained models.", 169437, 35343, "Python", &["deep-learning", "nlp", "pytorch", "machine-learning", "ai"], "https://avatars.githubusercontent.com/u/25720743?v=4", "Apache-2.0", "main"),
        make_repo(552661142, "langchain-ai/langchain", "Build context-aware reasoning applications and AI workflows with composable abstractions.", 150195, 25215, "Python", &["llm", "agent", "langchain", "ai"], "https://avatars.githubusercontent.com/u/126733545?v=4", "MIT", "master"),
        make_repo(70107786, "vercel/next.js", "The React Framework for the Web enabling full-stack SSR, routing, and TypeScript apps.", 143859, 32655, "JavaScript", &["nextjs", "react", "web", "typescript", "frameworks"], "https://avatars.githubusercontent.com/u/14985020?v=4", "MIT", "canary"),
        make_repo(612354784, "ggml-org/llama.cpp", "LLM inference in C/C++ with minimal setup across CPUs, Apple Silicon, CUDA, and Vulkan.", 136767, 26311, "C++", &["llm", "c-plus-plus", "quantization", "inference"], "https://avatars.githubusercontent.com/u/134263123?v=4", "MIT", "master"),
        make_repo(196701619, "tauri-apps/tauri", "Build smaller, faster, and more secure desktop and mobile apps with a web UI and Rust backend.", 113328, 4250, "Rust", &["tauri", "rust", "desktop", "systems", "mobile"], "https://avatars.githubusercontent.com/u/54536011?v=4", "Apache-2.0", "dev"),
        make_repo(599547518, "vllm-project/vllm", "A high-throughput and memory-efficient inference and serving engine for LLMs.", 97914, 25504, "Python", &["llm", "inference", "cuda", "serving", "ai"], "https://avatars.githubusercontent.com/u/136984999?v=4", "Apache-2.0", "main"),
        make_repo(1614410, "FFmpeg/FFmpeg", "Cross-platform multimedia framework to decode, encode, transcode, stream, and filter media.", 68534, 14806, "C", &["video", "media", "ffmpeg", "streaming", "videography"], "https://avatars.githubusercontent.com/u/729418?v=4", "NOASSERTION", "master"),
        make_repo(137078487, "vuejs/core", "An approachable, performant, and versatile TypeScript framework for building web interfaces.", 55174, 9314, "TypeScript", &["vue", "frontend", "web", "typescript", "frameworks"], "https://avatars.githubusercontent.com/u/6128107?v=4", "MIT", "main"),
        make_repo(3671479, "nmap/nmap", "Open-source network exploration tool and security scanner for auditing hosts and services.", 14149, 3011, "C", &["security", "cybersecurity", "networking", "scanner"], "https://avatars.githubusercontent.com/u/63385?v=4", "NOASSERTION", "master"),
    ];
    base.extend(curated_eval_repos());
    base
}
