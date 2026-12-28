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
    private val HTML_TAG_REGEX = Regex("<[^>]+>")
    private val STYLE_OR_SCRIPT_REGEX = Regex("<(style|script)[^>]*>[\\s\\S]*?</\\1>", RegexOption.IGNORE_CASE)
    private val BLOCK_TAG_REGEX = Regex("</?(br|p|div|li|tr|h[1-6])[^>]*>", RegexOption.IGNORE_CASE)
    private val MULTI_BLANK_LINES = Regex("\n{3,}")

    fun stripHtml(html: String): String {
        val withoutStyles = STYLE_OR_SCRIPT_REGEX.replace(html, "")
        val withNewlines = BLOCK_TAG_REGEX.replace(withoutStyles, "\n")
        val noTags = HTML_TAG_REGEX.replace(withNewlines, "")
        return decodeHtmlEntities(noTags)
            .replace("\r\n", "\n")
            .replace(MULTI_BLANK_LINES, "\n\n")
            .trim()
    }

    fun cleanForChat(rawText: String, isHtml: Boolean = false): CleanedEmailBody {
        val normalized = (if (isHtml) stripHtml(rawText) else rawText)
            .replace("\r\n", "\n")
            .trim()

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

    private fun decodeHtmlEntities(text: String): String = text
        .replace("&nbsp;", " ")
        .replace("&amp;", "&")
        .replace("&lt;", "<")
        .replace("&gt;", ">")
        .replace("&quot;", "\"")
        .replace("&#39;", "'")
        .replace("&apos;", "'")
}
