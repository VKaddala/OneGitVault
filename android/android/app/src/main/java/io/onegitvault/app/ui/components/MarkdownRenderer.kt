package io.onegitvault.app.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withLink
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import androidx.compose.ui.text.LinkInteractionListener
import io.onegitvault.app.data.ShareHelper

sealed class MdBlock {
    data class Heading(val level: Int, val text: String) : MdBlock()
    data class Paragraph(val text: String) : MdBlock()
    data class Quote(val text: String) : MdBlock()
    data class BulletItem(val prefix: String, val text: String) : MdBlock()
    data class CodeBlock(val language: String, val code: String) : MdBlock()
    data class TableBlock(val headers: List<String>, val rows: List<List<String>>) : MdBlock()
    data class ImageBlock(val url: String, val alt: String) : MdBlock()
    data object Divider : MdBlock()
}

fun resolveGitHubMediaUrl(rawSrc: String, repoFullName: String, branch: String): String {
    val src = rawSrc.trim()
    if (src.isEmpty() || src.startsWith("data:") || src.startsWith("blob:") || src.startsWith("#")) return ""
    if (src.startsWith("//")) return "https:$src"

    BLOB_GITHUB_REGEX.find(src)?.let { m ->
        val cleanPath = m.groupValues[3].replace(RAW_QUERY_REGEX, "")
        return "https://raw.githubusercontent.com/${m.groupValues[1]}/${m.groupValues[2]}/$cleanPath"
    }
    if (src.startsWith("http://") || src.startsWith("https://")) return src
    if (repoFullName.isBlank()) return ""
    val cleanRel = src.replace(REL_PREFIX_REGEX, "").trimStart('/')
    val b = branch.ifBlank { "main" }
    return "https://raw.githubusercontent.com/$repoFullName/$b/$cleanRel"
}

private fun resolveGitHubWebUrl(rawHref: String, repoFullName: String, branch: String): String {
    val href = rawHref.trim()
    if (href.startsWith("http://") || href.startsWith("https://")) return href
    if (href.startsWith("//")) return "https:$href"
    if (repoFullName.isBlank()) return ""
    val cleanRel = href.replace(REL_PREFIX_REGEX, "").trimStart('/')
    if (cleanRel.isEmpty()) return "https://github.com/$repoFullName"
    val b = branch.ifBlank { "main" }
    return "https://github.com/$repoFullName/blob/$b/$cleanRel"
}

private fun isBadgeOrTrackerImage(url: String): Boolean {
    val clean = url.substringBefore('?').substringBefore('#').lowercase()
    return clean.contains("img.shields.io") ||
        clean.contains("shields.io/") ||
        clean.contains("badgen.net") ||
        clean.contains("badge.fury.io") ||
        clean.contains("forthebadge.com") ||
        clean.contains("flutter-dashboard.appspot.com") ||
        clean.contains("insights.linuxfoundation.org") ||
        clean.contains("bestpractices.coreinfrastructure.org") ||
        clean.contains("slsa.dev") ||
        clean.contains("codecov.io") ||
        clean.contains("sonarcloud.io") ||
        clean.contains("travis-ci.") ||
        clean.contains("coveralls.io") ||
        clean.contains("github.com") && clean.contains("/workflows/") ||
        clean.contains("api.star-history.com/svg") ||
        clean.endsWith("/badge") ||
        clean.endsWith("badge.svg")
}

private fun isAllowedReadmeImage(url: String): Boolean {
    if (url.isBlank() || isBadgeOrTrackerImage(url)) return false
    val clean = url.substringBefore('?').substringBefore('#').lowercase()
    if (clean.endsWith(".html") || clean.endsWith(".htm") || clean.endsWith(".md")) return false
    return true
}

private val REF_DEF_REGEX = Regex("""^\[([^\]]+)\]:\s*(\S+).*$""", RegexOption.MULTILINE)
private val REF_BADGE_IMG_REGEX = Regex("""\[!\[([^\]]*)\]\[([^\]]*)\]\]\[([^\]]+)\]""")
private val REF_IMG_REGEX = Regex("""!\[([^\]]*)\]\[([^\]]*)\]""")
private val REF_LINK_REGEX = Regex("""\[([^\]]+)\]\[([^\]]*)\]""")
private val CLICKABLE_BADGE_REGEX = Regex("""\[!\[([^\]]*)\]\(([^)\s]+)[^)]*\)\]\(([^)\s]+)[^)]*\)""")
private val HTML_LINE_BREAK_REGEX = Regex("""<br\s*/?>""", RegexOption.IGNORE_CASE)
private val HTML_TAG_STRIP_REGEX = Regex("""</?(?:a|p|div|center|span|h[1-6]|details|summary|strong|b|em|i|code|pre|blockquote|picture|source|kbd|table|thead|tbody|tr|th|td|ul|ol|li|hr|img)\b[^>\n]*>""", RegexOption.IGNORE_CASE)
private val EMPTY_LINK_REGEX = Regex("""\[\s*\]\([^)]+\)""")
private val DIVIDER_LINE_REGEX = Regex("""^(-{3,}|\*{3,}|_{3,})$""")
private val HEADING_LINE_REGEX = Regex("""^(#{1,4})\s+(.+)$""")
private val STANDALONE_IMG_REGEX = Regex("""^!\[([^\]]*)\]\(([^)\s]+)[^)]*\)$""")
private val TABLE_SEP_REGEX = Regex("""^\|?[\s:|-]+\|""")
private val TASK_LINE_REGEX = Regex("""^\s*[-*+]\s+\[([ xX])\]\s+(.+)$""")
private val BULLET_LINE_REGEX = Regex("""^\s*(?:[-*+]|(\d+\.))\s+(.+)$""")
private val BULLET_START_REGEX = Regex("""^(?:[-*+]|\d+\.)\s+""")
private val INLINE_IMG_REGEX = Regex("""!\[([^\]]*)\]\(([^)\s]+)[^)]*\)""")
private val REL_PREFIX_REGEX = Regex("""^(\.\.?/)+""")
private val RAW_QUERY_REGEX = Regex("""\?raw=true$""", RegexOption.IGNORE_CASE)
private val BLOB_GITHUB_REGEX = Regex("""^https?://github\.com/([^/]+/[^/]+)/(?:blob|raw)/([^/]+)/(.+)$""", RegexOption.IGNORE_CASE)
private val ANY_TAG_REGEX = Regex("""<[^>\n]+>""")

private const val MAX_README_PARSE_CHARS = 180_000
private const val MAX_INLINE_TEXT_CHARS = 8_000
private const val MAX_CODE_BLOCK_CHARS = 12_000

/** Bounded slice that drops any trailing unpaired UTF-16 high surrogate to keep Android/Compose text layout safe. */
private fun safeTakeValidUtf16(raw: String, maxChars: Int): String {
    if (raw.length <= maxChars) return raw
    val end = if (maxChars > 0 && Character.isHighSurrogate(raw[maxChars - 1])) maxChars - 1 else maxChars
    return raw.substring(0, end)
}

/** Strips HTML `<!-- ... -->` comments cleanly in linear O(N) time without regex recursion. */
private fun stripHtmlCommentsLinear(input: String): String {
    if (!input.contains("<!--")) return input
    val out = StringBuilder(input.length)
    var i = 0
    while (i < input.length) {
        val start = input.indexOf("<!--", i)
        if (start < 0) {
            out.append(input, i, input.length)
            break
        }
        out.append(input, i, start)
        val end = input.indexOf("-->", start + 4)
        if (end < 0) {
            // Unclosed comment: stop rather than blowing up downstream parsers
            break
        }
        out.append('\n')
        i = end + 3
    }
    return out.toString()
}

/** Extracts `src="..."` or `src=...` from a bounded `<img ...>` tag string without catastrophic regexes. */
private fun extractHtmlAttr(tag: String, attrName: String): String {
    val lower = tag.lowercase()
    var searchFrom = 0
    while (searchFrom < lower.length) {
        val idx = lower.indexOf(attrName, searchFrom)
        if (idx < 0) return ""
        val prevChar = if (idx > 0) lower[idx - 1] else ' '
        if (!prevChar.isWhitespace() && prevChar != '<') {
            searchFrom = idx + attrName.length
            continue
        }
        var j = idx + attrName.length
        while (j < tag.length && tag[j].isWhitespace()) j++
        if (j >= tag.length || tag[j] != '=') {
            searchFrom = j
            continue
        }
        j++
        while (j < tag.length && tag[j].isWhitespace()) j++
        if (j >= tag.length) return ""
        val q = tag[j]
        return if (q == '"' || q == '\'') {
            val endQ = tag.indexOf(q, j + 1)
            if (endQ > j) tag.substring(j + 1, endQ).trim() else ""
        } else {
            var k = j
            while (k < tag.length && !tag[k].isWhitespace() && tag[k] != '>' && tag[k] != '/') k++
            tag.substring(j, k).trim()
        }
    }
    return ""
}

private fun convertHtmlImagesLinear(input: String, repoFullName: String, branch: String): String {
    if (!input.contains("<img", ignoreCase = true)) return input
    val out = StringBuilder(input.length)
    var i = 0
    while (i < input.length) {
        val tagStart = input.indexOf("<img", i, ignoreCase = true)
        if (tagStart < 0) {
            out.append(input, i, input.length)
            break
        }
        out.append(input, i, tagStart)
        val nextChar = input.getOrNull(tagStart + 4)
        if (nextChar != null && !nextChar.isWhitespace() && nextChar != '>' && nextChar != '/') {
            out.append("<img")
            i = tagStart + 4
            continue
        }
        val tagEnd = input.indexOf('>', tagStart + 4)
        if (tagEnd < 0 || tagEnd - tagStart > 2_000) {
            out.append(input, tagStart, input.length)
            break
        }
        val tag = input.substring(tagStart, tagEnd + 1)
        val rawSrc = extractHtmlAttr(tag, "src")
        val resolved = resolveGitHubMediaUrl(rawSrc, repoFullName, branch)
        if (isAllowedReadmeImage(resolved)) {
            val alt = extractHtmlAttr(tag, "alt").ifBlank { "image" }
            out.append('\n').append("![").append(alt).append("](").append(resolved).append(")\n")
        }
        i = tagEnd + 1
    }
    return out.toString()
}

private fun unwrapHtmlBlocksLinear(
    input: String,
    openPrefix: String,
    closeTag: String,
    maxInnerLen: Int = 2_000,
    transform: (openTag: String, inner: String) -> String,
): String {
    if (!input.contains(openPrefix, ignoreCase = true)) return input
    val out = StringBuilder(input.length)
    var i = 0
    while (i < input.length) {
        val openStart = input.indexOf(openPrefix, i, ignoreCase = true)
        if (openStart < 0) {
            out.append(input, i, input.length)
            break
        }
        out.append(input, i, openStart)
        val openGt = input.indexOf('>', openStart + openPrefix.length)
        if (openGt < 0 || openGt - openStart > 800) {
            out.append(input, openStart, input.length)
            break
        }
        val closeStart = input.indexOf(closeTag, openGt + 1, ignoreCase = true)
        if (closeStart < 0 || closeStart - openGt > maxInnerLen) {
            out.append(input, openStart, openGt + 1)
            i = openGt + 1
            continue
        }
        val openTag = input.substring(openStart, openGt + 1)
        val inner = input.substring(openGt + 1, closeStart)
        out.append(transform(openTag, inner))
        i = closeStart + closeTag.length
    }
    return out.toString()
}

private fun preprocessMarkdown(raw: String, repoFullName: String, branch: String): String {
    val bounded = safeTakeValidUtf16(raw, MAX_README_PARSE_CHARS)

    // 1. Collect Markdown reference links: [ref-id]: https://...
    val refDefs = HashMap<String, String>(64)
    for (m in REF_DEF_REGEX.findAll(bounded)) {
        refDefs[m.groupValues[1].trim().lowercase()] = m.groupValues[2].trim()
    }
    var text = bounded.replace(REF_DEF_REGEX, "")

    // 2. Expand reference-style images & links
    text = text.replace(REF_BADGE_IMG_REGEX) { m ->
        val alt = m.groupValues[1]
        val imgRef = (m.groupValues[2].ifBlank { alt }).trim().lowercase()
        val linkRef = m.groupValues[3].trim().lowercase()
        val imgUrl = resolveGitHubMediaUrl(refDefs[imgRef].orEmpty(), repoFullName, branch)
        val linkUrl = refDefs[linkRef].orEmpty()
        if (isAllowedReadmeImage(imgUrl)) {
            "\n![$alt]($imgUrl)\n"
        } else if (linkUrl.isNotEmpty() && alt.isNotBlank() && !alt.lowercase().contains("badge")) {
            "[$alt]($linkUrl)"
        } else {
            ""
        }
    }
    text = text.replace(REF_IMG_REGEX) { m ->
        val alt = m.groupValues[1]
        val key = (m.groupValues[2].ifBlank { alt }).trim().lowercase()
        val url = resolveGitHubMediaUrl(refDefs[key].orEmpty(), repoFullName, branch)
        if (isAllowedReadmeImage(url)) "\n![$alt]($url)\n" else ""
    }
    text = text.replace(REF_LINK_REGEX) { m ->
        val label = m.groupValues[1]
        val key = (m.groupValues[2].ifBlank { label }).trim().lowercase()
        val url = refDefs[key]
        if (!url.isNullOrBlank()) "[$label]($url)" else label
    }

    // 3. Linear O(N) HTML comment removal & <img> conversion (zero regex backtracking)
    text = stripHtmlCommentsLinear(text)
    text = convertHtmlImagesLinear(text, repoFullName, branch)

    // 4. Linear O(N) HTML <summary>, <h1..4>, <a href=...> unwrapping
    text = unwrapHtmlBlocksLinear(text, "<summary", "</summary>") { _, inner ->
        val clean = inner.replace(ANY_TAG_REGEX, "").trim()
        if (clean.isNotEmpty()) "\n#### $clean\n" else "\n"
    }
    for (lvl in 1..6) {
        val headingPrefix = "#".repeat(lvl.coerceAtMost(4))
        text = unwrapHtmlBlocksLinear(text, "<h$lvl", "</h$lvl>") { _, inner ->
            val clean = inner.replace(ANY_TAG_REGEX, "").trim()
            if (clean.isNotEmpty()) "\n$headingPrefix $clean\n" else "\n"
        }
    }
    text = unwrapHtmlBlocksLinear(text, "<a", "</a>", maxInnerLen = 3_000) { openTag, inner ->
        val trimmedInner = inner.trim()
        val href = extractHtmlAttr(openTag, "href")
        when {
            trimmedInner.contains("![") -> trimmedInner
            href.startsWith("javascript:", ignoreCase = true) || href.startsWith("data:", ignoreCase = true) -> {
                trimmedInner.replace(ANY_TAG_REGEX, "").trim()
            }
            else -> {
                val cleanLabel = trimmedInner.replace(ANY_TAG_REGEX, "").trim()
                val resolvedHref = resolveGitHubWebUrl(href, repoFullName, branch)
                if (cleanLabel.isNotEmpty() && resolvedHref.isNotEmpty()) "[$cleanLabel]($resolvedHref)" else cleanLabel
            }
        }
    }

    // 5. Strip leftover HTML tags safely (restricted to single line `[^>\n]*>`)
    text = text.replace(HTML_LINE_BREAK_REGEX, "\n")
    text = text.replace(HTML_TAG_STRIP_REGEX, "")

    // 6. Collapse clickable badges [![alt](imgUrl)](linkUrl) -> drop shield badges or unwrap clean image
    text = text.replace(CLICKABLE_BADGE_REGEX) { m ->
        val alt = m.groupValues[1].trim()
        val imgUrl = resolveGitHubMediaUrl(m.groupValues[2], repoFullName, branch)
        val targetUrl = m.groupValues[3].trim()
        when {
            isAllowedReadmeImage(imgUrl) -> "\n![$alt]($imgUrl)\n"
            alt.isNotBlank() && !alt.lowercase().contains("badge") -> "[$alt]($targetUrl)"
            else -> ""
        }
    }

    // 7. Strip leftover empty-label markdown links `[](https://...)`
    text = text.replace(EMPTY_LINK_REGEX, "")

    return text
}

fun parseMarkdownBlocks(
    rawMarkdown: String,
    repoFullName: String,
    defaultBranch: String,
): List<MdBlock> = runCatching {
    val cleaned = preprocessMarkdown(rawMarkdown, repoFullName, defaultBranch)
    val lines = cleaned.lines()
    val blocks = mutableListOf<MdBlock>()
    var i = 0

    while (i < lines.size) {
        val line = lines[i].trim()
        if (line.isEmpty()) {
            i++
            continue
        }

        // Fenced Code Block
        if (line.startsWith("```") || line.startsWith("~~~")) {
            val fence = line.take(3)
            val lang = line.drop(3).trim()
            val sb = StringBuilder()
            i++
            while (i < lines.size && !lines[i].trim().startsWith(fence)) {
                sb.appendLine(lines[i])
                i++
            }
            if (i < lines.size) i++
            blocks.add(MdBlock.CodeBlock(lang, sb.toString().trimEnd()))
            continue
        }

        if (DIVIDER_LINE_REGEX.matches(line)) {
            blocks.add(MdBlock.Divider)
            i++
            continue
        }

        val headingMatch = HEADING_LINE_REGEX.find(line)
        if (headingMatch != null) {
            val lvl = headingMatch.groupValues[1].length
            val txt = headingMatch.groupValues[2].trimEnd('#').trim()
            blocks.add(MdBlock.Heading(lvl, txt))
            i++
            continue
        }

        val standaloneImg = STANDALONE_IMG_REGEX.find(line)
        if (standaloneImg != null) {
            val resolved = resolveGitHubMediaUrl(standaloneImg.groupValues[2], repoFullName, defaultBranch)
            if (isAllowedReadmeImage(resolved)) {
                blocks.add(MdBlock.ImageBlock(resolved, standaloneImg.groupValues[1]))
            }
            i++
            continue
        }

        if (line.startsWith("|") && i + 1 < lines.size && TABLE_SEP_REGEX.containsMatchIn(lines[i + 1].trim())) {
            val rowImages = mutableListOf<MdBlock.ImageBlock>()
            fun extractImgsFromCell(cell: String): String {
                for (m in INLINE_IMG_REGEX.findAll(cell)) {
                    val url = resolveGitHubMediaUrl(m.groupValues[2], repoFullName, defaultBranch)
                    if (isAllowedReadmeImage(url)) {
                        rowImages.add(MdBlock.ImageBlock(url, m.groupValues[1]))
                    }
                }
                return cell.replace(INLINE_IMG_REGEX, "").trim()
            }
            val headers = line.trim('|').split('|').map { extractImgsFromCell(it.trim()) }
            i += 2
            val rows = mutableListOf<List<String>>()
            while (i < lines.size && lines[i].trim().startsWith("|") && rows.size < 35) {
                rows.add(lines[i].trim().trim('|').split('|').map { extractImgsFromCell(it.trim()) })
                i++
            }
            // Skip any remaining overflow table rows cleanly
            while (i < lines.size && lines[i].trim().startsWith("|")) {
                i++
            }
            val hasTableText = headers.any { it.isNotBlank() } || rows.any { r -> r.any { it.isNotBlank() } }
            if (hasTableText) {
                blocks.add(MdBlock.TableBlock(headers, rows))
            }
            blocks.addAll(rowImages)
            continue
        }

        if (line.startsWith(">")) {
            val qLines = mutableListOf<String>()
            while (i < lines.size && lines[i].trim().startsWith(">")) {
                qLines.add(lines[i].trim().removePrefix(">").trim())
                i++
            }
            val joinedQ = qLines.joinToString(" ").trim()
            if (joinedQ.isNotEmpty()) blocks.add(MdBlock.Quote(joinedQ))
            continue
        }

        val taskMatch = TASK_LINE_REGEX.find(line)
        if (taskMatch != null) {
            val checked = taskMatch.groupValues[1].equals("x", ignoreCase = true)
            val body = taskMatch.groupValues[2].trim()
            if (body.isNotEmpty()) blocks.add(MdBlock.BulletItem(if (checked) "☑" else "☐", body))
            i++
            continue
        }

        val bulletMatch = BULLET_LINE_REGEX.find(line)
        if (bulletMatch != null) {
            val prefix = bulletMatch.groupValues[1].ifEmpty { "•" }
            val body = bulletMatch.groupValues[2].trim()
            if (body.isNotEmpty()) blocks.add(MdBlock.BulletItem(prefix, body))
            i++
            continue
        }

        val paraLines = mutableListOf<String>()
        while (i < lines.size) {
            val cur = lines[i].trim()
            if (cur.isEmpty() ||
                cur.startsWith("#") ||
                cur.startsWith("```") ||
                cur.startsWith("~~~") ||
                cur.startsWith(">") ||
                cur.startsWith("|") ||
                DIVIDER_LINE_REGEX.matches(cur) ||
                BULLET_START_REGEX.containsMatchIn(cur) ||
                STANDALONE_IMG_REGEX.matches(cur)
            ) {
                break
            }
            var sanitized = cur
            for (inlineImg in INLINE_IMG_REGEX.findAll(cur)) {
                val url = resolveGitHubMediaUrl(inlineImg.groupValues[2], repoFullName, defaultBranch)
                if (isAllowedReadmeImage(url)) {
                    blocks.add(MdBlock.ImageBlock(url, inlineImg.groupValues[1]))
                }
            }
            sanitized = sanitized.replace(INLINE_IMG_REGEX, "").trim()
            if (sanitized.isNotEmpty()) paraLines.add(sanitized)
            i++
        }
        val joined = paraLines.joinToString(" ").trim()
        if (joined.isNotEmpty()) {
            blocks.add(MdBlock.Paragraph(joined))
        }
    }

    blocks
}.getOrElse {
    listOf(MdBlock.Paragraph(rawMarkdown.take(4_000)))
}

// Flat non-backtracking inline regex (NO recursive link bracket repetition, lazy quantifiers!)
private val SIMPLE_INLINE_REGEX = Regex(
    """(`[^`\n]+`)|(\*\*[^*\n]+?\*\*)|(\~\~[^~\n]+?\~\~)|((?<!\*)\*(?!\*)[^*\n]+?\*(?!\*)|(?<!\w)_[^_\n]+?_(?!\w))|(https?://[^\s<>)\]]+)""",
)

private data class InlineLinkSpan(val start: Int, val endExclusive: Int, val label: String, val rawUrl: String)

/** Non-backtracking O(N) `[label](url)` link finder allowing up to 1 level of inner brackets without regex recursion. */
private fun findNextMarkdownLink(text: String, fromIndex: Int): InlineLinkSpan? {
    var searchIdx = fromIndex
    while (searchIdx < text.length) {
        val open = text.indexOf('[', searchIdx)
        if (open < 0) return null
        if (open > 0 && text[open - 1] == '!') {
            searchIdx = open + 1
            continue
        }
        var depth = 1
        var j = open + 1
        while (j < text.length && depth > 0 && j - open <= 500) {
            when (text[j]) {
                '[' -> depth++
                ']' -> depth--
                '\n' -> break
            }
            j++
        }
        if (depth == 0 && j < text.length && text[j] == '(') {
            val urlStart = j + 1
            var k = urlStart
            while (k < text.length && text[k] != ')' && !text[k].isWhitespace() && text[k] != '\n' && k - urlStart <= 1000) {
                k++
            }
            val closeParen = text.indexOf(')', k)
            val lineEnd = text.indexOf('\n', urlStart)
            val sameLine = lineEnd < 0 || closeParen < lineEnd
            if (sameLine && closeParen >= k && k > urlStart && closeParen - urlStart <= 1000) {
                val label = text.substring(open + 1, j - 1)
                val rawUrl = text.substring(urlStart, k)
                return InlineLinkSpan(open, closeParen + 1, label, rawUrl)
            }
        }
        searchIdx = open + 1
    }
    return null
}

private fun AnnotatedString.Builder.appendSimpleInlineTokens(
    text: String,
    linkColor: Color,
    codeBg: Color,
    linkListener: LinkInteractionListener?,
    depth: Int,
) {
    var idx = 0
    for (match in SIMPLE_INLINE_REGEX.findAll(text)) {
        if (match.range.first > idx) {
            append(text.substring(idx, match.range.first))
        }
        val tok = match.value
        when {
            tok.startsWith("`") && tok.endsWith("`") && tok.length >= 2 -> {
                val rawCode = tok.substring(1, tok.length - 1)
                withStyle(
                    SpanStyle(
                        fontFamily = FontFamily.Monospace,
                        background = codeBg,
                        fontWeight = FontWeight.Medium,
                    ),
                ) {
                    append(" $rawCode ")
                }
            }
            tok.startsWith("**") && tok.endsWith("**") && tok.length > 4 -> {
                val inner = tok.substring(2, tok.length - 2)
                withStyle(SpanStyle(fontWeight = FontWeight.Bold)) {
                    if (depth < 3) appendSimpleInlineTokens(inner, linkColor, codeBg, linkListener, depth + 1)
                    else append(inner)
                }
            }
            tok.startsWith("~~") && tok.endsWith("~~") && tok.length > 4 -> {
                val inner = tok.substring(2, tok.length - 2)
                withStyle(SpanStyle(textDecoration = TextDecoration.LineThrough)) {
                    append(inner)
                }
            }
            ((tok.startsWith("*") && tok.endsWith("*")) || (tok.startsWith("_") && tok.endsWith("_"))) && tok.length > 2 -> {
                val inner = tok.substring(1, tok.length - 1)
                withStyle(SpanStyle(fontStyle = FontStyle.Italic)) {
                    append(inner)
                }
            }
            tok.startsWith("http://") || tok.startsWith("https://") -> {
                val url = tok.trimEnd('.', ',', ';', ':')
                withLink(
                    LinkAnnotation.Url(
                        url = url,
                        styles = TextLinkStyles(
                            style = SpanStyle(
                                color = linkColor,
                                fontWeight = FontWeight.Medium,
                                textDecoration = TextDecoration.Underline,
                            ),
                        ),
                        linkInteractionListener = linkListener,
                    ),
                ) {
                    append(url)
                }
                val suffixLen = tok.length - url.length
                if (suffixLen > 0) append(tok.takeLast(suffixLen))
            }
            else -> append(tok)
        }
        idx = match.range.last + 1
    }
    if (idx < text.length) {
        append(text.substring(idx))
    }
}

private fun AnnotatedString.Builder.appendInlineMarkdown(
    text: String,
    repoFullName: String,
    defaultBranch: String,
    linkColor: Color,
    codeBg: Color,
    linkListener: LinkInteractionListener? = null,
    depth: Int = 0,
) {
    val safeText = if (text.length > MAX_INLINE_TEXT_CHARS) safeTakeValidUtf16(text, MAX_INLINE_TEXT_CHARS) + "..." else text
    if (depth > 3) {
        append(safeText)
        return
    }
    var idx = 0
    while (idx < safeText.length) {
        val link = findNextMarkdownLink(safeText, idx)
        if (link == null) {
            appendSimpleInlineTokens(safeText.substring(idx), linkColor, codeBg, linkListener, depth)
            break
        }
        if (link.start > idx) {
            appendSimpleInlineTokens(safeText.substring(idx, link.start), linkColor, codeBg, linkListener, depth)
        }
        val resolvedUrl = resolveGitHubWebUrl(link.rawUrl, repoFullName, defaultBranch)
        if (resolvedUrl.isNotEmpty() && (resolvedUrl.startsWith("http://") || resolvedUrl.startsWith("https://"))) {
            withLink(
                LinkAnnotation.Url(
                    url = resolvedUrl,
                    styles = TextLinkStyles(
                        style = SpanStyle(
                            color = linkColor,
                            fontWeight = FontWeight.SemiBold,
                            textDecoration = TextDecoration.Underline,
                        ),
                    ),
                    linkInteractionListener = linkListener,
                ),
            ) {
                appendSimpleInlineTokens(link.label, linkColor, codeBg, linkListener, depth + 1)
            }
        } else {
            appendSimpleInlineTokens(link.label, linkColor, codeBg, linkListener, depth + 1)
        }
        idx = link.endExclusive
    }
}

@Composable
fun buildInlineMarkdown(
    text: String,
    repoFullName: String,
    defaultBranch: String,
    linkColor: Color,
    codeBg: Color,
): AnnotatedString {
    val context = LocalContext.current
    val safeListener = remember(context) {
        LinkInteractionListener { annotation ->
            val url = (annotation as? LinkAnnotation.Url)?.url.orEmpty()
            if (url.isNotBlank()) ShareHelper.openExternalUrl(context, url)
        }
    }
    return remember(text, repoFullName, defaultBranch, linkColor, codeBg) {
        runCatching {
            buildAnnotatedString {
                appendInlineMarkdown(text, repoFullName, defaultBranch, linkColor, codeBg, safeListener)
            }
        }.getOrElse { AnnotatedString(text.take(4_000)) }
    }
}

@Composable
private fun MarkdownBlockItem(
    block: MdBlock,
    repoFullName: String,
    defaultBranch: String,
    linkColor: Color,
    codeBg: Color,
    onZoomImage: (String) -> Unit,
) {
    val context = LocalContext.current
    when (block) {
        is MdBlock.Heading -> {
            val style = when (block.level) {
                1 -> MaterialTheme.typography.headlineSmall
                2 -> MaterialTheme.typography.titleLarge
                else -> MaterialTheme.typography.titleMedium
            }
            Column(modifier = Modifier.padding(top = 6.dp)) {
                Text(
                    text = buildInlineMarkdown(block.text, repoFullName, defaultBranch, linkColor, codeBg),
                    style = style,
                    fontWeight = FontWeight.Bold,
                )
                if (block.level <= 2) {
                    HorizontalDivider(modifier = Modifier.padding(top = 6.dp), color = MaterialTheme.colorScheme.outlineVariant)
                }
            }
        }

        is MdBlock.Paragraph -> {
            Text(
                text = buildInlineMarkdown(block.text, repoFullName, defaultBranch, linkColor, codeBg),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.92f),
            )
        }

        is MdBlock.Quote -> {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.25f))
                    .padding(12.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Box(
                    modifier = Modifier
                        .width(3.dp)
                        .heightIn(min = 20.dp)
                        .background(MaterialTheme.colorScheme.primary),
                )
                Text(
                    text = buildInlineMarkdown(block.text, repoFullName, defaultBranch, linkColor, codeBg),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.85f),
                )
            }
        }

        is MdBlock.BulletItem -> {
            Row(
                modifier = Modifier.fillMaxWidth().padding(start = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = block.prefix,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.Bold,
                )
                Text(
                    text = buildInlineMarkdown(block.text, repoFullName, defaultBranch, linkColor, codeBg),
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.weight(1f),
                )
            }
        }

        is MdBlock.CodeBlock -> {
            Surface(
                color = Color(0xFF0D1117),
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(modifier = Modifier.padding(12.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = block.language.ifEmpty { "code" }.uppercase(),
                            style = MaterialTheme.typography.labelSmall,
                            color = Color(0xFF94A3B8),
                        )
                        IconButton(
                            onClick = { ShareHelper.copyText(context, "Code", block.code) },
                            modifier = Modifier.size(28.dp),
                        ) {
                            Icon(
                                Icons.Rounded.ContentCopy,
                                contentDescription = "Copy code",
                                tint = Color(0xFF94A3B8),
                                modifier = Modifier.size(16.dp),
                            )
                        }
                    }
                    val displayCode = remember(block.code) {
                        if (block.code.length > MAX_CODE_BLOCK_CHARS) {
                            safeTakeValidUtf16(block.code, MAX_CODE_BLOCK_CHARS) + "\n… [code truncated for stability]"
                        } else {
                            block.code
                        }
                    }
                    Text(
                        text = displayCode,
                        style = MaterialTheme.typography.bodySmall.copy(
                            fontFamily = FontFamily.Monospace,
                            color = Color(0xFFE2E8F0),
                        ),
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                    )
                }
            }
        }

        is MdBlock.TableBlock -> {
            Surface(
                color = MaterialTheme.colorScheme.surfaceContainer,
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            ) {
                Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                            .padding(horizontal = 8.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.spacedBy(16.dp),
                    ) {
                        block.headers.take(10).forEach { h ->
                            Text(
                                text = safeTakeValidUtf16(h, 160),
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.widthIn(min = 90.dp, max = 260.dp),
                            )
                        }
                    }
                    block.rows.take(25).forEach { row ->
                        Row(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                            horizontalArrangement = Arrangement.spacedBy(16.dp),
                        ) {
                            row.take(10).forEach { cell ->
                                Text(
                                    text = buildInlineMarkdown(safeTakeValidUtf16(cell, 300), repoFullName, defaultBranch, linkColor, codeBg),
                                    style = MaterialTheme.typography.bodySmall,
                                    modifier = Modifier.widthIn(min = 90.dp, max = 260.dp),
                                )
                            }
                        }
                    }
                }
            }
        }

        is MdBlock.ImageBlock -> {
            var imgFailed by remember(block.url) { mutableStateOf(false) }
            if (!imgFailed) {
                val imgReq = remember(block.url) {
                    ImageRequest.Builder(context)
                        .data(block.url)
                        .size(720, 440)
                        .allowHardware(false)
                        .crossfade(false)
                        .build()
                }
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    AsyncImage(
                        model = imgReq,
                        contentDescription = block.alt,
                        onError = { imgFailed = true },
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 260.dp)
                            .padding(8.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .clickable { onZoomImage(block.url) },
                        contentScale = ContentScale.Fit,
                    )
                }
            }
        }

        is MdBlock.Divider -> {
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        }
    }
}

@Composable
fun MarkdownLazyViewer(
    markdown: String,
    repoFullName: String,
    defaultBranch: String,
    modifier: Modifier = Modifier,
    headerContent: (@Composable () -> Unit)? = null,
) {
    val fastSmallBlocks = remember(markdown, repoFullName, defaultBranch) {
        if (markdown.length <= 12_000) parseMarkdownBlocks(markdown, repoFullName, defaultBranch).take(450)
        else null
    }
    val asyncBlocks by produceState<List<MdBlock>?>(
        initialValue = fastSmallBlocks,
        key1 = markdown,
        key2 = repoFullName,
        key3 = defaultBranch,
    ) {
        value = fastSmallBlocks ?: runCatching {
            withContext(Dispatchers.Default) {
                parseMarkdownBlocks(markdown, repoFullName, defaultBranch).take(450)
            }
        }.getOrElse {
            listOf(MdBlock.Paragraph(markdown.take(4_000)))
        }
    }
    val blocks = asyncBlocks
    var zoomUrl by remember { mutableStateOf<String?>(null) }
    val linkColor = MaterialTheme.colorScheme.primary
    val codeBg = MaterialTheme.colorScheme.surfaceContainerHigh

    if (blocks == null) {
        Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            CircularProgressIndicator(modifier = Modifier.size(28.dp), strokeWidth = 2.5.dp)
        }
    } else {
        val lazyState = remember(repoFullName, markdown.hashCode()) {
            androidx.compose.foundation.lazy.LazyListState()
        }
        LazyColumn(
            state = lazyState,
            modifier = modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 8.dp, bottom = 36.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (headerContent != null) {
                item(key = "md_header") {
                    headerContent()
                }
            }
            itemsIndexed(
                items = blocks,
                key = { index, block -> "$index:${block::class.simpleName}" },
            ) { _, block ->
                MarkdownBlockItem(
                    block = block,
                    repoFullName = repoFullName,
                    defaultBranch = defaultBranch,
                    linkColor = linkColor,
                    codeBg = codeBg,
                    onZoomImage = { zoomUrl = it },
                )
            }
        }
    }

    if (zoomUrl != null) {
        ZoomableImageViewerDialog(
            imageUrl = zoomUrl.orEmpty(),
            title = repoFullName,
            onDismiss = { zoomUrl = null },
        )
    }
}

@Composable
fun MarkdownRenderer(
    markdown: String,
    repoFullName: String,
    defaultBranch: String,
    modifier: Modifier = Modifier,
) {
    val blocks = remember(markdown, repoFullName, defaultBranch) {
        parseMarkdownBlocks(markdown, repoFullName, defaultBranch).take(120)
    }
    var zoomUrl by remember { mutableStateOf<String?>(null) }
    val linkColor = MaterialTheme.colorScheme.primary
    val codeBg = MaterialTheme.colorScheme.surfaceContainerHigh

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        blocks.forEach { block ->
            MarkdownBlockItem(
                block = block,
                repoFullName = repoFullName,
                defaultBranch = defaultBranch,
                linkColor = linkColor,
                codeBg = codeBg,
                onZoomImage = { zoomUrl = it },
            )
        }
    }

    if (zoomUrl != null) {
        ZoomableImageViewerDialog(
            imageUrl = zoomUrl.orEmpty(),
            title = repoFullName,
            onDismiss = { zoomUrl = null },
        )
    }
}
