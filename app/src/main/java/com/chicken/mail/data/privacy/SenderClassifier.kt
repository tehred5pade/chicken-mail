package com.chicken.mail.data.privacy

import com.chicken.mail.data.model.EmailMessage
import com.chicken.mail.data.model.EmailThread

/**
 * Local heuristic classifier that distinguishes automated/business/newsletter emails from
 * person-to-person individual conversations:
 * - Suspected business / automated emails -> default to Original Gmail-style Email View
 * - Individual / human emails -> default to Chicken's SMS-style Chat View
 */
object SenderClassifier {

    private val PERSONAL_EMAIL_DOMAINS = setOf(
        "gmail.com", "googlemail.com", "yahoo.com", "ymail.com", "rocketmail.com",
        "outlook.com", "hotmail.com", "live.com", "msn.com",
        "icloud.com", "me.com", "mac.com",
        "aol.com", "proton.me", "protonmail.com", "pm.me",
        "fastmail.com", "fastmail.fm", "hey.com", "tutanota.com", "tuta.io",
        "zoho.com", "gmx.com", "gmx.net", "mail.com",
        "comcast.net", "verizon.net", "att.net", "sbcglobal.net",
        "cox.net", "charter.net", "bellsouth.net", "earthlink.net"
    )

    private val BUSINESS_LOCAL_PREFIXES = setOf(
        "noreply", "no-reply", "no_reply", "donotreply", "do-not-reply", "do_not_reply",
        "newsletter", "newsletters", "notifications", "notification", "notify",
        "alerts", "alert", "billing", "invoice", "invoices", "receipt", "receipts",
        "orders", "order", "shipping", "delivery", "tracking",
        "support", "help", "helpdesk", "customerservice", "customer-service", "care",
        "info", "hello", "team", "marketing", "promo", "promotions", "offers", "deals",
        "news", "updates", "update", "security", "verify", "verification", "auth",
        "account", "accounts", "service", "services", "automated", "auto",
        "mailer", "mailer-daemon", "postmaster", "bounce", "digest",
        "calendar", "reservations", "booking", "bookings", "tickets",
        "store", "shop", "sales", "contact", "press", "admin", "system",
        "communications", "comms", "members", "membership", "rewards", "loyalty",
        "statement", "statements", "payroll", "feedback", "survey", "events",
        "reply", "messages", "do.not.reply", "no.reply", "welcome", "concierge"
    )

    private val BUSINESS_SUBDOMAIN_PREFIXES = listOf(
        "mail.", "email.", "em.", "e.", "mkt.", "promo.", "notify.", "notifications.",
        "bounce.", "send.", "news.", "newsletter.", "transactional.", "mg.",
        "comms.", "reply.", "info.", "updates.", "alerts.", "account.", "accounts.",
        "billing.", "orders.", "support.", "service.", "mktg.", "campaign."
    )

    private val BUSINESS_NAME_KEYWORDS = listOf(
        "inc.", "inc", "llc", "ltd", "corp", "corporation", "co.",
        "team", "support", "service", "billing", "notifications", "alerts",
        "newsletter", "digest", "store", "shop", "bank", "credit union",
        "airlines", "airways", "hotel", "hotels", "delivery", "pharmacy",
        "rewards", "noreply", "no-reply", "do not reply", "auto-confirm",
        "security", "account", "statement", "membership", "press"
    )

    private val BUSINESS_HTML_FOOTER_REGEX = Regex(
        """(unsubscribe|manage\s+(your\s+)?preferences|view\s+(this\s+email\s+)?in\s+(your\s+)?browser|all\s+rights\s+reserved|privacy\s+policy|terms\s+of\s+(service|use))""",
        RegexOption.IGNORE_CASE
    )

    fun isSuspectedBusiness(
        thread: EmailThread?,
        messages: List<EmailMessage>
    ): Boolean {
        if (thread == null && messages.isEmpty()) return false

        // 1. Explicit mailing-list / newsletter headers or trackers
        if (thread != null) {
            if (thread.isNewsletter) return true
            if (thread.unsubscribeUrl.isNotBlank() || thread.unsubscribeMailto.isNotBlank()) return true
            if (thread.trackersBlockedCount > 0) return true
        }

        val incomingMessages = messages.filter { !it.isFromMe }
        val primaryEmail = (thread?.primarySenderEmail ?: incomingMessages.lastOrNull()?.senderEmail.orEmpty())
            .trim()
            .lowercase()
        val primaryName = (thread?.primarySenderName ?: incomingMessages.lastOrNull()?.senderName.orEmpty())
            .trim()
            .lowercase()

        if (primaryEmail.contains("@")) {
            val localPart = primaryEmail.substringBefore("@")
            val domain = primaryEmail.substringAfter("@")

            // 2. Role / automated address prefixes (noreply@, billing@, support@, etc.)
            val normalizedLocal = localPart.substringBefore("+")
            if (normalizedLocal in BUSINESS_LOCAL_PREFIXES ||
                BUSINESS_LOCAL_PREFIXES.any { prefix ->
                    normalizedLocal.startsWith("$prefix.") ||
                        normalizedLocal.startsWith("$prefix-") ||
                        normalizedLocal.startsWith("${prefix}_") ||
                        normalizedLocal.endsWith(".$prefix") ||
                        normalizedLocal.endsWith("-$prefix") ||
                        normalizedLocal.endsWith("_$prefix")
                }
            ) {
                return true
            }

            // 3. Dedicated marketing/transactional subdomains (e.g. em.uber.com, mail.github.com)
            if (BUSINESS_SUBDOMAIN_PREFIXES.any { domain.startsWith(it) }) {
                return true
            }

            // 4. Non-personal domain combined with rich HTML / marketing footer / business display name
            val isPersonalDomain = domain in PERSONAL_EMAIL_DOMAINS
            val latestIncoming = incomingMessages.lastOrNull()
            val html = latestIncoming?.bodyHtml.orEmpty()
            val plain = latestIncoming?.bodyPlain.orEmpty()

            if (hasRichBusinessHtml(html)) return true
            if (BUSINESS_HTML_FOOTER_REGEX.containsMatchIn(plain) || BUSINESS_HTML_FOOTER_REGEX.containsMatchIn(html)) {
                return true
            }

            val nameTokens = primaryName.split(Regex("""[\s,|/]+""")).filter { it.isNotBlank() }
            if (BUSINESS_NAME_KEYWORDS.any { kw ->
                    if (kw.contains(" ")) primaryName.contains(kw) else kw in nameTokens
                }
            ) {
                return true
            }

            // If a non-personal domain sends HTML with images or embedded styles, treat as business
            if (!isPersonalDomain && html.isNotBlank()) {
                val imgCount = latestIncoming?.remoteImageUrls?.lines()?.count { it.isNotBlank() } ?: 0
                if (imgCount >= 2 || html.contains("<style", ignoreCase = true)) {
                    return true
                }
            }
        }

        // Even from a personal domain, heavy multi-table marketing HTML with unsubscribe footer is business
        val anyBusinessHtml = incomingMessages.any { msg ->
            hasRichBusinessHtml(msg.bodyHtml) || BUSINESS_HTML_FOOTER_REGEX.containsMatchIn(msg.bodyHtml)
        }
        return anyBusinessHtml
    }

    private fun hasRichBusinessHtml(html: String): Boolean {
        if (html.isBlank()) return false
        val tableCount = Regex("""<table\b""", RegexOption.IGNORE_CASE).findAll(html).count()
        if (tableCount >= 2) return true
        if (html.length > 4000 && html.contains("<table", ignoreCase = true) && html.contains("<img", ignoreCase = true)) {
            return true
        }
        return false
    }
}
