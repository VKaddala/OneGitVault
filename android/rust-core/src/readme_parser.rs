use crate::models::{ReadmeSummary, Repository};

const BADGE_HOSTS: &[&str] = &[
    "img.shields.io",
    "shields.io",
    "badge.fury.io",
    "codecov.io",
    "sonarcloud.io",
    "opencollective.com",
    "ko-fi.com",
    "gitter.im",
];

fn is_badge_or_tracker(url_lower: &str) -> bool {
    if let Ok(parsed) = url::Url::parse(url_lower) {
        if let Some(host) = parsed.host_str() {
            for badge_host in BADGE_HOSTS {
                if host == *badge_host || host.ends_with(&format!(".{badge_host}")) {
                    return true;
                }
            }
        }
    }
    url_lower.contains("github.com/workflows")
        || url_lower.contains("actions/workflows")
        || url_lower.contains("travis-ci")
        || url_lower.contains("patreon")
        || url_lower.contains("visitor-badge")
        || url_lower.contains("badge")
        || url_lower.contains("stars.svg")
        || url_lower.contains("forks.svg")
        || url_lower.contains("buymeacoffee")
        || url_lower.contains("discordapp.com/api/guilds")
}

fn resolve_media_url(raw_url: &str, repo_full_name: &str, branch: &str) -> Option<String> {
    let trimmed = raw_url.trim().trim_matches(|c| c == '"' || c == '\'' || c == '<' || c == '>');
    if trimmed.is_empty() || trimmed.starts_with("data:") {
        return None;
    }
    let lower = trimmed.to_lowercase();
    if is_badge_or_tracker(&lower) {
        return None;
    }
    if lower.starts_with("http://") || lower.starts_with("https://") {
        // Rewrite github.com blob image links cleanly into raw URLs when needed
        if let Some(rest) = trimmed.strip_prefix("https://github.com/") {
            if let Some((repo_part, blob_rest)) = rest.split_once("/blob/") {
                return Some(format!("https://raw.githubusercontent.com/{repo_part}/{blob_rest}"));
            }
        }
        return Some(trimmed.to_string());
    }
    let clean_path = trimmed.trim_start_matches("./").trim_start_matches('/');
    let b = if branch.is_empty() { "main" } else { branch };
    Some(format!("https://raw.githubusercontent.com/{repo_full_name}/{b}/{clean_path}"))
}

fn has_image_ext(candidate: &str) -> bool {
    let base = candidate.split(['?', '#']).next().unwrap_or(candidate).to_lowercase();
    base.ends_with(".png")
        || base.ends_with(".jpg")
        || base.ends_with(".jpeg")
        || base.ends_with(".gif")
        || base.ends_with(".webp")
        || candidate.contains("user-attachments/assets/")
}

fn extract_hero_media(markdown: &str, repo_full_name: &str, branch: &str) -> Option<String> {
    // 1. Scan Markdown image tags ![alt](url)
    let bytes = markdown.as_bytes();
    let mut i = 0;
    while let Some(rel) = markdown[i..].find("![") {
        let start = i + rel;
        if let Some(close_bracket) = markdown[start + 2..].find("](") {
            let url_start = start + 2 + close_bracket + 2;
            if let Some(close_paren) = markdown[url_start..].find(')') {
                let candidate = markdown[url_start..url_start + close_paren]
                    .split_whitespace()
                    .next()
                    .unwrap_or("");
                if has_image_ext(candidate) {
                    if let Some(resolved) = resolve_media_url(candidate, repo_full_name, branch) {
                        return Some(resolved);
                    }
                }
                i = url_start + close_paren + 1;
                continue;
            }
        }
        i = start + 2;
        if i >= bytes.len() {
            break;
        }
    }

    // 2. Fallback scan for HTML <img src="..."> (to_ascii_lowercase preserves 1:1 UTF-8 byte offsets)
    let lower = markdown.to_ascii_lowercase();
    let mut search_from = 0;
    while let Some(pos) = lower[search_from..].find("<img") {
        let tag_start = search_from + pos;
        let Some(tag_end_rel) = lower[tag_start..].find('>') else {
            break;
        };
        let Some(tag) = markdown.get(tag_start..tag_start + tag_end_rel) else {
            break;
        };
        let Some(tag_lower) = lower.get(tag_start..tag_start + tag_end_rel) else {
            break;
        };
        if let Some(src_pos) = tag_lower.find("src=") {
            if let Some(after_raw) = tag.get(src_pos + 4..) {
                let after_eq = after_raw.trim_start();
                let quote = after_eq.chars().next();
                let raw_url = if matches!(quote, Some('"') | Some('\'')) {
                    let q = quote.unwrap();
                    after_eq[1..].split(q).next().unwrap_or("")
                } else {
                    after_eq.split_whitespace().next().unwrap_or("")
                };
                if has_image_ext(raw_url) {
                    if let Some(resolved) = resolve_media_url(raw_url, repo_full_name, branch) {
                        return Some(resolved);
                    }
                }
            }
        }
        search_from = tag_start + tag_end_rel + 1;
    }

    None
}

fn strip_html_tags(input: &str) -> String {
    let mut out = String::with_capacity(input.len());
    let mut in_tag = false;
    let mut chars = input.chars().peekable();
    while let Some(c) = chars.next() {
        if c == '<' {
            in_tag = true;
            continue;
        }
        if c == '>' && in_tag {
            in_tag = false;
            out.push(' ');
            continue;
        }
        if !in_tag {
            out.push(c);
        }
    }
    out
}

pub fn clean_markdown(text: &str) -> String {
    // Strip HTML comments safely in iterative passes
    let mut s = text.to_string();
    for _ in 0..4 {
        let mut next = String::with_capacity(s.len());
        let mut rest = s.as_str();
        while let Some(start) = rest.find("<!--") {
            next.push_str(&rest[..start]);
            if let Some(end) = rest[start + 4..].find("-->") {
                rest = &rest[start + 4 + end + 3..];
            } else {
                rest = "";
                break;
            }
        }
        next.push_str(rest);
        if next.len() == s.len() {
            break;
        }
        s = next;
    }
    let stripped = strip_html_tags(&s);
    // Replace markdown links [label](url) -> label
    let mut link_free = String::with_capacity(stripped.len());
    let mut cursor = stripped.as_str();
    while let Some(open) = cursor.find('[') {
        link_free.push_str(&cursor[..open]);
        if let Some(mid) = cursor[open + 1..].find("](") {
            let label = &cursor[open + 1..open + 1 + mid];
            let after_mid = &cursor[open + 1 + mid + 2..];
            if let Some(close) = after_mid.find(')') {
                if !cursor[..open].ends_with('!') {
                    link_free.push_str(label);
                }
                cursor = &after_mid[close + 1..];
                continue;
            }
        }
        link_free.push('[');
        cursor = &cursor[open + 1..];
    }
    link_free.push_str(cursor);

    let no_md: String = link_free
        .replace("&nbsp;", " ")
        .chars()
        .filter(|c| !matches!(c, '*' | '_' | '~' | '`' | '#'))
        .collect();

    no_md.split_whitespace().collect::<Vec<_>>().join(" ")
}

fn is_noise_paragraph(text: &str) -> bool {
    let lower = text.to_lowercase();
    if lower.len() < 20 {
        return true;
    }
    if lower.starts_with('|') || lower.matches('|').count() > 2 {
        return true;
    }
    let noise_terms = [
        "---",
        "===",
        "read this in",
        "other language",
        "translations",
        "table of contents",
        "table of content",
        "licensed under",
        "license:",
        "apache license",
        "mit license",
        "gnu general",
        "donate",
        "sponsor",
        "patreon",
        "paypal",
        "discord.gg",
        "badge",
        "build status",
        "pull request",
        "code of conduct",
        "contributing.md",
        "all rights reserved",
    ];
    noise_terms.iter().any(|t| lower.contains(t))
}

fn extract_headline(markdown: &str, repo: &Repository) -> String {
    if let Some(desc) = &repo.description {
        let trimmed = desc.trim();
        if trimmed.len() >= 20 {
            return trimmed.to_string();
        }
    }

    let mut current = Vec::new();
    let mut paragraphs = Vec::new();
    for line in markdown.lines() {
        let t = line.trim();
        if t.starts_with('#')
            || t.starts_with("===")
            || t.starts_with("---")
            || t.starts_with("[![")
            || t.starts_with("![")
            || t.starts_with("<p ")
            || t.starts_with("<div")
            || t.starts_with("<img")
        {
            if !current.is_empty() {
                paragraphs.push(current.join(" "));
                current.clear();
            }
            continue;
        }
        if t.is_empty() {
            if !current.is_empty() {
                paragraphs.push(current.join(" "));
                current.clear();
            }
        } else {
            current.push(t.to_string());
        }
    }
    if !current.is_empty() {
        paragraphs.push(current.join(" "));
    }

    for p in paragraphs {
        let clean = clean_markdown(&p);
        if clean.len() > 30 && !is_noise_paragraph(&clean) {
            if clean.chars().count() > 240 {
                let truncated: String = clean.chars().take(237).collect();
                return format!("{truncated}...");
            }
            return clean;
        }
    }

    repo.description
        .as_deref()
        .filter(|s| !s.trim().is_empty())
        .unwrap_or("An open-source repository built for developers on GitHub.")
        .to_string()
}

fn extract_highlights(markdown: &str, repo: &Repository) -> Vec<String> {
    let mut highlights = Vec::new();
    let mut in_feature_section = false;

    for line in markdown.lines().take(240) {
        let trimmed = line.trim();
        if trimmed.starts_with("##") {
            let heading = trimmed.trim_start_matches('#').trim().to_lowercase();
            in_feature_section = heading.contains("feature")
                || heading.contains("highlight")
                || heading.contains("why")
                || heading.contains("capabilit")
                || heading.contains("what it does");
            continue;
        }
        if in_feature_section
            && (trimmed.starts_with("- ")
                || trimmed.starts_with("* ")
                || trimmed.starts_with("• "))
        {
            let clean = clean_markdown(&trimmed[2..]);
            if clean.len() > 12 && clean.len() < 150 && !is_noise_paragraph(&clean) {
                if !highlights.contains(&clean) {
                    highlights.push(clean);
                }
                if highlights.len() >= 4 {
                    break;
                }
            }
        }
    }

    if highlights.len() < 2 {
        for line in markdown.lines().take(120) {
            let trimmed = line.trim();
            if trimmed.starts_with("- ") || trimmed.starts_with("* ") || trimmed.starts_with("• ") {
                let body = trimmed.chars().skip(2).collect::<String>();
                let clean = clean_markdown(&body);
                if clean.len() > 15
                    && clean.len() < 140
                    && !is_noise_paragraph(&clean)
                    && !highlights.contains(&clean)
                {
                    highlights.push(clean);
                    if highlights.len() >= 3 {
                        break;
                    }
                }
            }
        }
    }

    if highlights.is_empty() {
        if let Some(lang) = &repo.language {
            if !lang.trim().is_empty() {
                highlights.push(format!("Engineered in {lang} with open-source source code."));
            }
        }
        highlights.push(format!(
            "Starred by {} developers on GitHub.",
            repo.stargazers_count
        ));
        if repo.has_apks {
            highlights.push("Provides direct installable Android APK builds.".to_string());
        } else {
            highlights.push("Ready for inspection, starring, and collaborative tracking.".to_string());
        }
    }

    highlights.truncate(4);
    highlights
}

pub fn parse_readme_summary(markdown: &str, repo: &Repository) -> ReadmeSummary {
    let branch = if repo.default_branch.trim().is_empty() {
        "main"
    } else {
        repo.default_branch.as_str()
    };
    ReadmeSummary {
        headline: extract_headline(markdown, repo),
        highlights: extract_highlights(markdown, repo),
        hero_media_url: extract_hero_media(markdown, &repo.full_name, branch),
    }
}
