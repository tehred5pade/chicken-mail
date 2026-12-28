package com.chicken.mail.data.privacy

import java.net.URI

data class SanitizedEmailResult(
    val sanitizedText: String,
    val blockedTrackersCount: Int,
    val blockedRemoteImageUrls: List<String>
)

/**
 * Local-first privacy sanitizer:
 * 1. Detects and strips 1x1 / invisible tracking pixels and known spy-pixel hosts from HTML.
 * 2. Collects legitimate remote image URLs so they stay blocked until user taps "Load images".
 * 3. Strips URL tracking query parameters (utm_*, fbclid, gclid, mc_cid, _hsenc, etc.).
 */
object EmailPrivacySanitizer {

    private val TRACKER_DOMAINS = listOf(
        "list-manage.com/track",
        "mailchimp.com/track",
        "mandrillapp.com/track",
        "sendgrid.net/wf/open",
        "hubspotemail.net",
        "hs-analytics.net",
        "klaviyo.com",
        "doubleclick.net",
        "google-analytics.com",
        "mailtrack.io",
        "mixmax.com/api/track",
        "superhuman.com/r/",
        "constantcontact.com",
        "emltrk.com",
        "open.substack.com",
        "pstmrk.it",
        "pixel.",
        "track.",
        "/open?",
        "/o.gif",
        "/pixel.gif",
        "/spacer.gif"
    )

    private val TRACKING_QUERY_PARAMS = setOf(
        "utm_source", "utm_medium", "utm_campaign", "utm_term", "utm_content", "utm_id",
        "fbclid", "gclid", "dclid", "msclkid", "yclid", "igshid", "si",
        "mc_cid", "mc_eid", "mkt_tok", "_hsenc", "_hsmi", "vero_id", "vero_conv",
        "ref_src", "ref_url", "oly_enc_id", "oly_anon_id", "rb_clickid", "s_cid"
    )

    private val IMG_TAG_REGEX = Regex("""<img\b[^>]*>""", RegexOption.IGNORE_CASE)
    private val SRC_ATTR_REGEX = Regex("""src\s*=\s*["']([^"']+)["']""", RegexOption.IGNORE_CASE)
    private val TINY_DIM_REGEX = Regex("""(width|height)\s*=\s*["']?[01](px)?["']?""", RegexOption.IGNORE_CASE)
    private val HIDDEN_STYLE_REGEX = Regex("""display\s*:\s*none|visibility\s*:\s*hidden|opacity\s*:\s*0""", RegexOption.IGNORE_CASE)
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
                val src = SRC_ATTR_REGEX.find(tag)?.groupValues?.getOrNull(1)?.trim().orEmpty()
                val lowerSrc = src.lowercase()

                val isTinyPixel = TINY_DIM_REGEX.containsMatchIn(tag) || HIDDEN_STYLE_REGEX.containsMatchIn(tag)
                val isKnownTracker = TRACKER_DOMAINS.any { lowerSrc.contains(it) }

                when {
                    stripTrackers && (isTinyPixel || isKnownTracker) -> {
                        trackersBlocked++
                        ""
                    }
                    src.startsWith("http://", ignoreCase = true) || src.startsWith("https://", ignoreCase = true) -> {
                        legitimateRemoteImages += stripTrackingParamsFromUrl(src).first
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
