package com.chicken.mail.data.remote

import com.chicken.mail.data.local.CredentialStore
import com.chicken.mail.data.model.EmailAccount
import com.chicken.mail.data.model.EmailMessage
import com.chicken.mail.data.model.EmailThread
import com.chicken.mail.data.model.MailFolder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.Properties
import javax.mail.Authenticator
import javax.mail.Flags
import javax.mail.Folder
import javax.mail.Message
import javax.mail.Multipart
import javax.mail.Part
import javax.mail.PasswordAuthentication
import javax.mail.Session
import javax.mail.Transport
import javax.mail.internet.InternetAddress
import javax.mail.internet.MimeMessage

/**
 * Real IMAPS + SMTPS client powered by Jakarta Mail (android-mail) so users can add Gmail
 * (via App Password), Outlook, Yahoo, iCloud, Fastmail, or any custom domain email.
 */
class ImapSmtpClient(
    private val credentialStore: CredentialStore,
    private val inlineImageDir: java.io.File? = null
) : EmailProviderClient {

    suspend fun testConnection(
        emailAddress: String,
        password: String,
        imapHost: String,
        imapPort: Int,
        useSsl: Boolean
    ): Result<Unit> = withContext(Dispatchers.IO) {
        val cleanPassword = normalizePassword(password, imapHost)
        runCatching {
            val props = buildImapProps(imapHost, imapPort, useSsl)
            val session = Session.getInstance(props)
            val store = session.getStore(if (useSsl) "imaps" else "imap")
            try {
                store.connect(imapHost, imapPort, emailAddress.trim(), cleanPassword)
                val inbox = store.getFolder("INBOX")
                inbox.open(Folder.READ_ONLY)
                inbox.close(false)
            } finally {
                if (store.isConnected) store.close()
            }
        }
    }

    override suspend fun syncRecentMail(account: EmailAccount, maxThreads: Int): SyncResult =
        withContext(Dispatchers.IO) {
            val password = credentialStore.getPassword(account.id)
                ?: return@withContext SyncResult(
                    emptyList(),
                    emptyList(),
                    "Missing password for ${account.emailAddress}."
                )

            try {
                val props = buildImapProps(account.imapHost, account.imapPort, account.useSsl)
                val session = Session.getInstance(props)
                val store = session.getStore(if (account.useSsl) "imaps" else "imap")
                store.connect(account.imapHost, account.imapPort, account.emailAddress, password)

                val inbox = store.getFolder("INBOX")
                inbox.open(Folder.READ_ONLY)

                val total = inbox.messageCount
                if (total == 0) {
                    inbox.close(false)
                    store.close()
                    return@withContext SyncResult(emptyList(), emptyList())
                }

                val start = (total - maxThreads + 1).coerceAtLeast(1)
                val fetched = inbox.getMessages(start, total)
                // Batch-fetch envelopes and flags in a single IMAP round-trip for efficiency
                val fp = javax.mail.FetchProfile().apply {
                    add(javax.mail.FetchProfile.Item.ENVELOPE)
                    add(javax.mail.FetchProfile.Item.FLAGS)
                    add(javax.mail.FetchProfile.Item.CONTENT_INFO)
                    add("List-Unsubscribe")
                    add("List-Unsubscribe-Post")
                }
                inbox.fetch(fetched, fp)

                // Group messages into conversational threads by normalized subject
                val grouped = linkedMapOf<String, MutableList<EmailMessage>>()
                val threadFlagged = mutableMapOf<String, Boolean>()
                val threadUnread = mutableMapOf<String, Boolean>()
                val threadAttachments = mutableMapOf<String, Boolean>()
                val threadUnsub = mutableMapOf<String, com.chicken.mail.data.privacy.UnsubscribeInfo>()
                val threadTrackers = mutableMapOf<String, Int>()
                val threadPgp = mutableMapOf<String, Boolean>()

                for (msg in fetched) {
                    val rawSubject = msg.subject?.trim().orEmpty().ifBlank { "(No subject)" }
                    val normalizedKey = normalizeSubjectKey(rawSubject)
                    val threadId = "${account.id}_${normalizedKey.hashCode().toUInt()}"
                    val fromAddr = (msg.from?.firstOrNull() as? InternetAddress)
                    val senderEmail = fromAddr?.address ?: "unknown@sender"
                    val senderName = fromAddr?.personal?.takeIf { it.isNotBlank() }
                        ?: senderEmail.substringBefore("@")
                    val toList = msg.getRecipients(Message.RecipientType.TO)
                        ?.filterIsInstance<InternetAddress>()
                        ?.joinToString(", ") { it.address }
                        .orEmpty()

                    val unsubHeader = msg.getHeader("List-Unsubscribe")?.firstOrNull()
                    val unsubPostHeader = msg.getHeader("List-Unsubscribe-Post")?.firstOrNull()
                    val unsubInfo = com.chicken.mail.data.privacy.UnsubscribeClient.parseHeaders(unsubHeader, unsubPostHeader)
                    if (unsubInfo.hasUnsubscribe) threadUnsub[threadId] = unsubInfo

                    val extracted = extractContent(msg, account.id)
                    val htmlSanitized = if (extracted.htmlText.isNotBlank()) {
                        com.chicken.mail.data.privacy.EmailPrivacySanitizer.sanitizeHtmlAndText(
                            rawBody = extracted.htmlText,
                            isHtml = true,
                            stripTrackers = true
                        )
                    } else null

                    val plainSanitized = if (extracted.plainText.isNotBlank()) {
                        com.chicken.mail.data.privacy.EmailPrivacySanitizer.sanitizeHtmlAndText(
                            rawBody = extracted.plainText,
                            isHtml = false,
                            stripTrackers = true
                        )
                    } else null

                    val cleaned = if (plainSanitized != null) {
                        EmailTextCleaner.cleanForChat(plainSanitized.sanitizedText, isHtml = false)
                    } else {
                        EmailTextCleaner.cleanForChat(htmlSanitized?.sanitizedText.orEmpty(), isHtml = true)
                    }

                    val trackersBlocked = maxOf(
                        htmlSanitized?.blockedTrackersCount ?: 0,
                        plainSanitized?.blockedTrackersCount ?: 0
                    )
                    val allImages = (extracted.inlineImageUris + (htmlSanitized?.blockedRemoteImageUrls ?: emptyList()))
                        .distinct()
                    val pgp = com.chicken.mail.data.privacy.OpenPgpHelper.inspectBody(cleaned.chatBody)

                    val isRead = msg.flags.contains(Flags.Flag.SEEN)
                    val isStarred = msg.flags.contains(Flags.Flag.FLAGGED)
                    val timestamp = msg.sentDate?.time ?: msg.receivedDate?.time ?: System.currentTimeMillis()
                    val remoteId = (msg as? MimeMessage)?.messageID ?: "${msg.messageNumber}_$timestamp"
                    val isFromMe = senderEmail.equals(account.emailAddress, ignoreCase = true)

                    val emailMessage = EmailMessage(
                        id = "${account.id}_${remoteId.hashCode().toUInt()}",
                        threadId = threadId,
                        accountId = account.id,
                        remoteMessageId = remoteId,
                        senderName = if (isFromMe) account.displayName else senderName,
                        senderEmail = senderEmail,
                        recipientEmails = toList,
                        subject = rawSubject,
                        bodyPlain = cleaned.chatBody.ifBlank { if (allImages.isNotEmpty()) "" else "(Empty message)" },
                        bodyQuoted = cleaned.quotedSection,
                        timestamp = timestamp,
                        isFromMe = isFromMe,
                        isRead = isRead,
                        attachmentNames = extracted.attachments.joinToString(", "),
                        remoteImageUrls = allImages.joinToString("\n"),
                        trackersBlockedCount = trackersBlocked,
                        isPgpEncrypted = pgp.isEncrypted,
                        isPgpSigned = pgp.isSigned
                    )

                    grouped.getOrPut(threadId) { mutableListOf() }.add(emailMessage)
                    if (!isRead) threadUnread[threadId] = true
                    if (isStarred) threadFlagged[threadId] = true
                    if (extracted.attachments.isNotEmpty()) threadAttachments[threadId] = true
                    threadTrackers[threadId] = (threadTrackers[threadId] ?: 0) + trackersBlocked
                    if (pgp.isEncrypted || pgp.isSigned) threadPgp[threadId] = true
                }

                inbox.close(false)
                store.close()

                val threads = mutableListOf<EmailThread>()
                val allMessages = mutableListOf<EmailMessage>()

                grouped.forEach { (threadId, msgs) ->
                    msgs.sortBy { it.timestamp }
                    val latest = msgs.last()
                    val primaryExternal = msgs.lastOrNull { !it.isFromMe } ?: latest
                    val participants = msgs.map { if (it.isFromMe) "Me" else it.senderName }
                        .distinct()
                        .joinToString(", ")
                    val unsub = threadUnsub[threadId]

                    threads += EmailThread(
                        id = threadId,
                        accountId = account.id,
                        remoteThreadId = latest.remoteMessageId,
                        subject = msgs.first().subject.removePrefix("Re: ").removePrefix("RE: "),
                        snippet = latest.bodyPlain.replace("\n", " ").take(140),
                        primarySenderName = primaryExternal.senderName,
                        primarySenderEmail = primaryExternal.senderEmail,
                        participantsSummary = participants,
                        latestTimestamp = latest.timestamp,
                        isUnread = threadUnread[threadId] == true,
                        isFlagged = threadFlagged[threadId] == true,
                        folder = MailFolder.INBOX,
                        messageCount = msgs.size,
                        hasAttachments = threadAttachments[threadId] == true,
                        unsubscribeUrl = unsub?.httpUrl.orEmpty(),
                        unsubscribeMailto = unsub?.mailtoAddress.orEmpty(),
                        unsubscribeOneClick = unsub?.supportsOneClickPost == true,
                        isNewsletter = unsub?.hasUnsubscribe == true,
                        trackersBlockedCount = threadTrackers[threadId] ?: 0,
                        hasPgpEncryption = threadPgp[threadId] == true
                    )
                    allMessages += msgs
                }

                SyncResult(threads, allMessages)
            } catch (e: Exception) {
                SyncResult(emptyList(), emptyList(), "IMAP sync failed: ${e.localizedMessage}")
            }
        }

    override suspend fun sendReply(
        account: EmailAccount,
        thread: EmailThread,
        toAddress: String,
        body: String
    ): Result<String> = sendSmtp(
        account = account,
        toAddress = toAddress,
        subject = if (thread.subject.startsWith("Re:", ignoreCase = true)) thread.subject else "Re: ${thread.subject}",
        body = body,
        inReplyTo = thread.remoteThreadId.takeIf { it.isNotBlank() }
    )

    override suspend fun sendNewEmail(
        account: EmailAccount,
        toAddress: String,
        subject: String,
        body: String
    ): Result<String> = sendSmtp(account, toAddress, subject, body, null)

    private suspend fun sendSmtp(
        account: EmailAccount,
        toAddress: String,
        subject: String,
        body: String,
        inReplyTo: String?
    ): Result<String> = withContext(Dispatchers.IO) {
        val password = credentialStore.getPassword(account.id)
            ?: return@withContext Result.failure(IllegalStateException("Missing SMTP password"))

        runCatching {
            val props = Properties().apply {
                put("mail.smtp.auth", "true")
                put("mail.smtp.host", account.smtpHost)
                put("mail.smtp.port", account.smtpPort.toString())
                put("mail.smtp.connectiontimeout", "15000")
                put("mail.smtp.timeout", "15000")
                put("mail.smtp.ssl.checkserveridentity", "true")
                put("mail.smtp.ssl.protocols", "TLSv1.2 TLSv1.3")
                if (account.smtpPort == 465 || account.useSsl) {
                    put("mail.smtp.ssl.enable", "true")
                } else {
                    put("mail.smtp.starttls.enable", "true")
                    put("mail.smtp.starttls.required", "true")
                }
            }
            val safeSubject = sanitizeHeaderValue(subject)
            val safeTo = sanitizeHeaderValue(toAddress)
            val session = Session.getInstance(props, object : Authenticator() {
                override fun getPasswordAuthentication(): PasswordAuthentication =
                    PasswordAuthentication(account.emailAddress, password)
            })
            val message = MimeMessage(session).apply {
                setFrom(InternetAddress(account.emailAddress, sanitizeHeaderValue(account.displayName)))
                setRecipients(Message.RecipientType.TO, InternetAddress.parse(safeTo))
                setSubject(safeSubject, "UTF-8")
                setText(body, "UTF-8")
                if (!inReplyTo.isNullOrBlank()) {
                    val safeReplyId = sanitizeHeaderValue(inReplyTo)
                    setHeader("In-Reply-To", safeReplyId)
                    setHeader("References", safeReplyId)
                }
            }
            Transport.send(message)
            message.messageID ?: "smtp_${System.currentTimeMillis()}"
        }
    }

    override suspend fun setRead(account: EmailAccount, thread: EmailThread, isRead: Boolean): Result<Unit> =
        updateImapFlag(account, thread, Flags.Flag.SEEN, isRead)

    override suspend fun setFlagged(account: EmailAccount, thread: EmailThread, isFlagged: Boolean): Result<Unit> =
        updateImapFlag(account, thread, Flags.Flag.FLAGGED, isFlagged)

    override suspend fun moveToTrash(account: EmailAccount, thread: EmailThread): Result<Unit> =
        updateImapFlag(account, thread, Flags.Flag.DELETED, true)

    private suspend fun updateImapFlag(
        account: EmailAccount,
        thread: EmailThread,
        flag: Flags.Flag,
        value: Boolean
    ): Result<Unit> = withContext(Dispatchers.IO) {
        val password = credentialStore.getPassword(account.id) ?: return@withContext Result.success(Unit)
        if (account.imapHost.isBlank()) return@withContext Result.success(Unit)

        runCatching {
            val props = buildImapProps(account.imapHost, account.imapPort, account.useSsl)
            val session = Session.getInstance(props)
            val store = session.getStore(if (account.useSsl) "imaps" else "imap")
            try {
                store.connect(account.imapHost, account.imapPort, account.emailAddress, password)
                val inbox = store.getFolder("INBOX")
                inbox.open(Folder.READ_WRITE)
                val total = inbox.messageCount
                val start = (total - 50 + 1).coerceAtLeast(1)
                val targetKey = normalizeSubjectKey(thread.subject)
                for (msg in inbox.getMessages(start, total)) {
                    if (normalizeSubjectKey(msg.subject.orEmpty()) == targetKey) {
                        msg.setFlag(flag, value)
                    }
                }
                inbox.close(flag == Flags.Flag.DELETED)
            } finally {
                if (store.isConnected) store.close()
            }
        }
    }

    private fun buildImapProps(host: String, port: Int, useSsl: Boolean): Properties = Properties().apply {
        val proto = if (useSsl) "imaps" else "imap"
        put("mail.store.protocol", proto)
        put("mail.$proto.host", host)
        put("mail.$proto.port", port.toString())
        put("mail.$proto.connectiontimeout", "15000")
        put("mail.$proto.timeout", "20000")
        put("mail.$proto.ssl.checkserveridentity", "true")
        put("mail.$proto.ssl.protocols", "TLSv1.2 TLSv1.3")
        if (!useSsl) {
            put("mail.imap.starttls.enable", "true")
            put("mail.imap.starttls.required", "true")
        }
    }

    private data class ExtractedMime(
        val plainText: String,
        val htmlText: String,
        val attachments: List<String>,
        val inlineImageUris: List<String>
    )

    private fun extractContent(part: Part, accountId: String): ExtractedMime {
        var plain = ""
        var html = ""
        val attachments = mutableListOf<String>()
        val inlineImageUris = mutableListOf<String>()

        fun walk(p: Part) {
            val fileName = p.fileName
            val isImagePart = runCatching { p.isMimeType("image/*") }.getOrDefault(false)
            val dir = inlineImageDir
            if (isImagePart && dir != null) {
                runCatching {
                    dir.mkdirs()
                    val bytes = p.inputStream.use { stream ->
                        val out = java.io.ByteArrayOutputStream()
                        val buf = ByteArray(16 * 1024)
                        var total = 0
                        while (true) {
                            val r = stream.read(buf)
                            if (r == -1) break
                            total += r
                            if (total > MAX_INLINE_IMAGE_BYTES) return@use null
                            out.write(buf, 0, r)
                        }
                        out.toByteArray()
                    }
                    if (bytes != null && bytes.isNotEmpty()) {
                        val ext = fileName?.substringAfterLast('.', "img")
                            ?.replace(Regex("[^a-zA-Z0-9]"), "")
                            ?.take(5)
                            ?.ifBlank { "img" } ?: "img"
                        val hash = bytes.contentHashCode().toUInt()
                        val outFile = java.io.File(dir, "${accountId}_$hash.$ext")
                        if (!outFile.exists()) outFile.writeBytes(bytes)
                        inlineImageUris += "file://${outFile.absolutePath}"
                    }
                }
            }
            if (!fileName.isNullOrBlank() && !isImagePart) {
                attachments += fileName
            }

            val content = runCatching { p.content }.getOrNull() ?: return
            when {
                p.isMimeType("text/plain") && plain.isBlank() ->
                    plain = content.toString().take(MAX_BODY_CHARS)
                p.isMimeType("text/html") && html.isBlank() ->
                    html = content.toString().take(MAX_BODY_CHARS)
                content is Multipart -> {
                    for (i in 0 until content.count) {
                        walk(content.getBodyPart(i))
                    }
                }
            }
        }
        walk(part)
        return ExtractedMime(plain, html, attachments, inlineImageUris)
    }

    companion object {
        private const val MAX_BODY_CHARS = 512 * 1024
        private const val MAX_INLINE_IMAGE_BYTES = 4 * 1024 * 1024

        fun sanitizeHeaderValue(value: String): String =
            value.replace(Regex("""[\r\n]+"""), " ").trim()

        fun normalizeSubjectKey(subject: String): String =
            subject.trim()
                .replace(Regex("""^((re|fwd|fw)\s*:\s*)+""", RegexOption.IGNORE_CASE), "")
                .lowercase()
                .ifBlank { "no_subject" }

        /**
         * Google, Yahoo, iCloud, and Fastmail display 16-char App Passwords with spaces
         * (e.g. "abcd efgh ijkl mnop"). Strip whitespace automatically for known app-password hosts.
         */
        fun normalizePassword(password: String, host: String): String {
            val trimmed = password.trim()
            val h = host.lowercase()
            val isAppPasswordHost = h.contains("gmail.com") ||
                h.contains("yahoo.com") ||
                h.contains("me.com") ||
                h.contains("fastmail.com")
            return if (isAppPasswordHost) trimmed.replace(" ", "") else trimmed
        }
    }
}
