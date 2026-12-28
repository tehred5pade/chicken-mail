package com.chicken.mail.data.privacy

import java.net.URI

data class SanitizedEmailResult(
    val sanitizedText: String,
    val blockedTrackersCount: Int,
    val blockedRemoteImageUrls: List<String>
)

/**
 * Local-first privacy sanitizer:
 * 1. Detects and strips 1x1 / invisible spy pixels and explicit open-tracking URLs from HTML.
 * 2. Extracts all legitimate remote image URLs (decoding HTML entities like &amp; and protocol-relative // URLs)
 *    so real pictures render inline in Chicken's chat bubbles.
 * 3. Strips URL tracking query parameters (utm_*, fbclid, gclid, mc_cid, _hsenc, etc.).
 */
object EmailPrivacySanitizer {

    // Explicit open-tracking endpoints only (avoid blocking legitimate CDN product/newsletter photos)
    private val TRACKER_URL_PATTERNS = listOf(
        "list-manage.com/track/open",
        "mailchimp.com/track/open",
        "mandrillapp.com/track/open",
        "sendgrid.net/wf/open",
        "hubspotemail.net/e2t/o/",
        "hs-analytics.net",
        "doubleclick.net",
        "google-analytics.com/collect",
        "mailtrack.io/trace",
        "mixmax.com/api/track",
        "superhuman.com/r/",
        "emltrk.com",
        "open.substack.com/pub/",
        "click.pstmrk.it/open",
        "/open?",
        "/o.gif",
        "/pixel.gif",
        "/spacer.gif",
        "/track/open",
        "beacon.gif"
    )

    private val TRACKING_QUERY_PARAMS = setOf(
        "utm_source", "utm_medium", "utm_campaign", "utm_term", "utm_content", "utm_id",
        "fbclid", "gclid", "dclid", "msclkid", "yclid", "igshid", "si",
        "mc_cid", "mc_eid", "mkt_tok", "_hsenc", "_hsmi", "vero_id", "vero_conv",
        "ref_src", "ref_url", "oly_enc_id", "oly_anon_id", "rb_clickid", "s_cid"
    )

    private val IMG_TAG_REGEX = Regex("""<img\b[^>]*>""", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
    private val SRC_ATTR_REGEX = Regex("""\bsrc\s*=\s*(?:"([^"]+)"|'([^']+)'|([^\s>]+))""", RegexOption.IGNORE_CASE)
    private val TINY_DIM_REGEX = Regex("""\b(width|height)\s*=\s*["']?\s*[01](px)?\s*["']?""", RegexOption.IGNORE_CASE)
    private val HIDDEN_STYLE_REGEX = Regex("""display\s*:\s*none|visibility\s*:\s*hidden|opacity\s*:\s*0(?:\D|$)""", RegexOption.IGNORE_CASE)
    private val URL_REGEX = Regex("""https?://[^\s<>"')]+""", RegexOption.IGNORE_CASE)

    fun sanitizeHtmlAndText(
        rawBody: String,
        isHtml: Boolean,
        stripTrackers: Boolean = true
    ): SanitizedEmailResult {
        var trackersBlocked = 0
        val legitimateRemoteImages = linkedSetOf<String>()

        var processed = rawBody
        if (isHtml) {
            processed = IMG_TAG_REGEX.replace(processed) { match ->
                val tag = match.value
                val srcMatch = SRC_ATTR_REGEX.find(tag)
                val rawSrc = (srcMatch?.groupValues?.getOrNull(1)?.takeIf { it.isNotBlank() }
                    ?: srcMatch?.groupValues?.getOrNull(2)?.takeIf { it.isNotBlank() }
                    ?: srcMatch?.groupValues?.getOrNull(3))
                    ?.trim()
                    .orEmpty()
                val decodedSrc = normalizeImageUrl(rawSrc)
                val lowerSrc = decodedSrc.lowercase()

                val isTinyPixel = TINY_DIM_REGEX.containsMatchIn(tag) || HIDDEN_STYLE_REGEX.containsMatchIn(tag)
                val isKnownTracker = TRACKER_URL_PATTERNS.any { lowerSrc.contains(it) }

                when {
                    decodedSrc.isBlank() -> ""
                    stripTrackers && (isTinyPixel || isKnownTracker) -> {
                        trackersBlocked++
                        ""
                    }
                    decodedSrc.startsWith("https://", ignoreCase = true) ||
                        decodedSrc.startsWith("http://", ignoreCase = true) ||
                        decodedSrc.startsWith("data:image/", ignoreCase = true) -> {
                        legitimateRemoteImages += if (decodedSrc.startsWith("http", true)) {
                            stripTrackingParamsFromUrl(decodedSrc).first
                        } else {
                            decodedSrc
                        }
                        ""
                    }
                    else -> ""
                }
            }
        }

        if (stripTrackers) {
            processed = URL_REGEX.replace(processed) { match ->
                val (cleaned, removedCount) = stripTrackingParamsFromUrl(match.value)
                if (removedCount > 0) trackersBlocked += removedCount
                cleaned
            }
        }

        return SanitizedEmailResult(
            sanitizedText = processed,
            blockedTrackersCount = trackersBlocked,
            blockedRemoteImageUrls = legitimateRemoteImages.toList()
        )
    }

    /**
     * Produces a safe HTML document fragment for Chicken's Original Email View (Gmail-style):
     * - Strips executable content (<script>, <iframe>, <object>, <embed>, on*= handlers, javascript: URIs)
     * - Strips 1x1 spy pixels & known open-tracking beacons when [stripTrackers] is enabled
     * - Preserves original tables, typography, colors, links, and legitimate images
     */
    fun sanitizeHtmlForOriginalView(
        rawHtml: String,
        stripTrackers: Boolean = true
    ): String {
        if (rawHtml.isBlank()) return ""
        var cleaned = rawHtml
            .replace(Regex("""<script\b[^>]*>.*?</script>""", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)), "")
            .replace(Regex("""<iframe\b[^>]*>.*?</iframe>""", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)), "")
            .replace(Regex("""<(object|embed|applet|base|meta)\b[^>]*>""", RegexOption.IGNORE_CASE), "")
            .replace(Regex("""\son[a-z]+\s*=\s*(?:"[^"]*"|'[^']*'|[^\s>]+)""", RegexOption.IGNORE_CASE), "")
            .replace(Regex("""javascript\s*:""", RegexOption.IGNORE_CASE), "blocked:")

        cleaned = IMG_TAG_REGEX.replace(cleaned) { match ->
            val tag = match.value
            val srcMatch = SRC_ATTR_REGEX.find(tag)
            val rawSrc = (srcMatch?.groupValues?.getOrNull(1)?.takeIf { it.isNotBlank() }
                ?: srcMatch?.groupValues?.getOrNull(2)?.takeIf { it.isNotBlank() }
                ?: srcMatch?.groupValues?.getOrNull(3))
                ?.trim()
                .orEmpty()
            val decodedSrc = normalizeImageUrl(rawSrc)
            val lowerSrc = decodedSrc.lowercase()
            val isTinyPixel = TINY_DIM_REGEX.containsMatchIn(tag) || HIDDEN_STYLE_REGEX.containsMatchIn(tag)
            val isKnownTracker = TRACKER_URL_PATTERNS.any { lowerSrc.contains(it) }

            when {
                decodedSrc.isBlank() -> ""
                stripTrackers && (isTinyPixel || isKnownTracker) -> ""
                rawSrc.startsWith("//") -> tag.replace(rawSrc, decodedSrc)
                else -> tag
            }
        }
        return cleaned
    }

    /**
     * Decodes HTML entities inside `src` attributes (especially `&amp;` -> `&`) and upgrades
     * protocol-relative URLs (`//cdn.example.com/pic.jpg` -> `https://cdn.example.com/pic.jpg`).
     */
    fun normalizeImageUrl(rawSrc: String): String {
        val unescaped = rawSrc.trim()
            .replace("&amp;", "&")
            .replace("&#38;", "&")
            .replace("&#x26;", "&")
        return when {
            unescaped.startsWith("//") -> "https:$unescaped"
            else -> unescaped
        }
    }

    /**
     * Removes known analytics / tracking query parameters from a URL while preserving functional params.
     * Returns (cleanedUrl, removedParamCount).
     */
    fun stripTrackingParamsFromUrl(rawUrl: String): Pair<String, Int> {
        return runCatching {
            val uri = URI(rawUrl)
            val query = uri.rawQuery ?: return rawUrl to 0
            val pairs = query.split("&").filter { it.isNotBlank() }
            var removed = 0
            val kept = pairs.filter { pair ->
                val key = pair.substringBefore("=").lowercase()
                val isTracker = key in TRACKING_QUERY_PARAMS || key.startsWith("utm_")
                if (isTracker) removed++
                !isTracker
            }
            if (removed == 0) return rawUrl to 0

            val newQuery = if (kept.isEmpty()) null else kept.joinToString("&")
            val rebuilt = URI(
                uri.scheme,
                uri.rawUserInfo,
                uri.host,
                uri.port,
                uri.rawPath,
                newQuery,
                uri.rawFragment
            ).toASCIIString()
            rebuilt to removed
        }.getOrElse { rawUrl to 0 }
    }
}
