package com.chicken.mail.data.remote

/**
 * Splits raw email text or HTML into a crisp text-message bubble body and an optional
 * expandable quoted/signature section so conversations feel like SMS/RCS messaging.
 */
data class CleanedEmailBody(
    val chatBody: String,
    val quotedSection: String
)

object EmailTextCleaner {

    private val ON_WROTE_REGEX = Regex(
        pattern = """^On .+ wrote:\s*$""",
        options = setOf(RegexOption.IGNORE_CASE)
    )
    private val ORIGINAL_MESSAGE_REGEX = Regex(
        pattern = """^-{2,}\s*(Original Message|Forwarded message)\s*-{2,}$""",
        options = setOf(RegexOption.IGNORE_CASE)
    )
    private val SIGNATURE_REGEX = Regex("""^(--\s*|Sent from my (iPhone|iPad|Android|Pixel|Samsung|Mail).*)$""", RegexOption.IGNORE_CASE)
    private val HTML_COMMENT_REGEX = Regex("<!--[\\s\\S]*?-->")
    private val NON_BODY_BLOCK_REGEX = Regex(
        "<(head|style|script|title|xml|noscript)\\b[^>]*>[\\s\\S]*?</\\1>",
        RegexOption.IGNORE_CASE
    )
    private val HTML_TAG_REGEX = Regex("<[^>]+>")
    private val BLOCK_TAG_REGEX = Regex("</?(br|p|div|li|tr|h[1-6]|table|section|article|header|footer|blockquote)[^>]*>", RegexOption.IGNORE_CASE)
    private val NUMERIC_ENTITY_REGEX = Regex("&#(x?[0-9a-fA-F]+);")
    private val HORIZONTAL_WHITESPACE_REGEX = Regex("[\\t\\u00A0\\u1680\\u2000-\\u200A\\u202F\\u205F\\u3000 ]+")
    private val INVISIBLE_SPACER_REGEX = Regex("[\\u00AD\\u034F\\u061C\\u115F\\u1160\\u17B4\\u17B5\\u180E\\u200B-\\u200F\\u202A-\\u202E\\u2060-\\u206F\\u2800\\u3164\\uFEFF\\uFFA0]")
    private val MULTI_BLANK_LINES = Regex("\n{3,}")
    private val ALL_WHITESPACE_REGEX = Regex("[\\s\\u00A0\\u1680\\u2000-\\u200A\\u202F\\u205F\\u3000]+")

    fun stripHtml(html: String): String {
        val withoutBlocks = NON_BODY_BLOCK_REGEX.replace(html, "")
        val withoutComments = HTML_COMMENT_REGEX.replace(withoutBlocks, "")
        val withNewlines = BLOCK_TAG_REGEX.replace(withoutComments, "\n")
        val noTags = HTML_TAG_REGEX.replace(withNewlines, "")
        return normalizeWhitespace(decodeHtmlEntities(noTags))
    }

    fun cleanForChat(rawText: String, isHtml: Boolean = false): CleanedEmailBody {
        val normalized = if (isHtml) stripHtml(rawText) else normalizeWhitespace(rawText)

        if (normalized.isEmpty()) return CleanedEmailBody("", "")

        val lines = normalized.lines()
        val splitIndex = lines.indexOfFirst { line ->
            val trimmed = line.trim()
            trimmed.startsWith(">") ||
                ON_WROTE_REGEX.matches(trimmed) ||
                ORIGINAL_MESSAGE_REGEX.matches(trimmed) ||
                SIGNATURE_REGEX.matches(trimmed)
        }

        if (splitIndex <= 0) {
            // If the entire message starts with a quote marker, keep it readable as the chat body
            return if (splitIndex == 0 && lines.any { !it.trim().startsWith(">") && it.isNotBlank() }) {
                val nonQuoted = lines.filterNot { it.trim().startsWith(">") }.joinToString("\n").trim()
                val quoted = lines.filter { it.trim().startsWith(">") }.joinToString("\n").trim()
                CleanedEmailBody(nonQuoted.ifEmpty { normalized }, quoted)
            } else {
                CleanedEmailBody(normalized, "")
            }
        }

        val chatPart = lines.subList(0, splitIndex).joinToString("\n").trim()
        val quotedPart = lines.subList(splitIndex, lines.size).joinToString("\n").trim()

        return if (chatPart.isEmpty()) {
            CleanedEmailBody(normalized, "")
        } else {
            CleanedEmailBody(chatPart, quotedPart)
        }
    }

    /**
     * Produces a compact, clean single-flow preview for Android notifications so HTML marketing
     * emails and invisible preheader spacers never create giant blank vertical gaps.
     */
    fun formatForNotification(
        rawBody: String,
        fallback: String,
        maxChars: Int = 220
    ): String {
        val compact = collapseToSingleLine(rawBody)
        if (compact.isBlank()) return collapseToSingleLine(fallback).ifBlank { "(New email)" }
        return if (compact.length <= maxChars) {
            compact
        } else {
            compact.take(maxChars - 1).trimEnd() + "…"
        }
    }

    /**
     * Produces a clean single-line snippet for inbox thread rows.
     */
    fun formatSnippet(rawBody: String, maxChars: Int = 140): String {
        val compact = collapseToSingleLine(rawBody)
        return if (compact.length <= maxChars) compact else compact.take(maxChars - 1).trimEnd() + "…"
    }

    private fun collapseToSingleLine(text: String): String {
        if (text.isBlank()) return ""
        val cleaned = INVISIBLE_SPACER_REGEX.replace(decodeHtmlEntities(text), "")
        return ALL_WHITESPACE_REGEX.replace(cleaned, " ").trim()
    }

    private fun normalizeWhitespace(text: String): String {
        val withoutInvisible = INVISIBLE_SPACER_REGEX.replace(text, "")
            .replace("\r\n", "\n")
            .replace('\r', '\n')
        val cleanedLines = withoutInvisible.lines().map { line ->
            HORIZONTAL_WHITESPACE_REGEX.replace(line, " ").trim()
        }
        return MULTI_BLANK_LINES.replace(cleanedLines.joinToString("\n"), "\n\n").trim()
    }

    private fun decodeHtmlEntities(text: String): String {
        val namedDecoded = text
            .replace("&nbsp;", " ", ignoreCase = true)
            .replace("&zwnj;", "", ignoreCase = true)
            .replace("&zwj;", "", ignoreCase = true)
            .replace("&shy;", "", ignoreCase = true)
            .replace("&amp;", "&", ignoreCase = true)
            .replace("&lt;", "<", ignoreCase = true)
            .replace("&gt;", ">", ignoreCase = true)
            .replace("&quot;", "\"", ignoreCase = true)
            .replace("&#39;", "'")
            .replace("&apos;", "'", ignoreCase = true)
            .replace("&mdash;", "—", ignoreCase = true)
            .replace("&ndash;", "–", ignoreCase = true)
            .replace("&hellip;", "…", ignoreCase = true)
            .replace("&lsquo;", "‘", ignoreCase = true)
            .replace("&rsquo;", "’", ignoreCase = true)
            .replace("&ldquo;", "“", ignoreCase = true)
            .replace("&rdquo;", "”", ignoreCase = true)
            .replace("&bull;", "•", ignoreCase = true)
            .replace("&middot;", "·", ignoreCase = true)
            .replace("&copy;", "©", ignoreCase = true)

        return NUMERIC_ENTITY_REGEX.replace(namedDecoded) { match ->
            val raw = match.groupValues[1]
            val codePoint = if (raw.startsWith("x", ignoreCase = true)) {
                raw.substring(1).toIntOrNull(16)
            } else {
                raw.toIntOrNull(10)
            }
            when {
                codePoint == null || codePoint <= 0 || codePoint > Character.MAX_CODE_POINT -> ""
                codePoint == 160 || codePoint in 0x2000..0x200A -> " "
                codePoint == 847 || codePoint == 173 || codePoint in 0x200B..0x200F || codePoint in 0x2060..0x206F || codePoint == 0xFEFF -> ""
                else -> String(Character.toChars(codePoint))
            }
        }
    }
}
