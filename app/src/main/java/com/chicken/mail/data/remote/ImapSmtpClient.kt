package com.chicken.mail.data.remote

import com.chicken.mail.data.local.CredentialStore
import com.chicken.mail.data.model.EmailAccount
import com.chicken.mail.data.model.EmailMessage
import com.chicken.mail.data.model.EmailThread
import com.chicken.mail.data.model.MailFolder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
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
            val store = openConnectedStore(imapHost, imapPort, emailAddress.trim(), cleanPassword, useSsl)
            var inbox: Folder? = null
            try {
                inbox = store.getFolder("INBOX")
                inbox.open(Folder.READ_ONLY)
            } finally {
                runCatching { if (inbox?.isOpen == true) inbox.close(false) }
                runCatching { if (store.isConnected) store.close() }
            }
        }
    }

    override suspend fun syncRecentMail(
        account: EmailAccount,
        maxThreads: Int,
        skipMessageIds: Set<String>,
        offsetFromNewest: Int,
        pageToken: String?
    ): SyncResult = withContext(Dispatchers.IO) {
        val password = credentialStore.getPassword(account.id)
            ?: return@withContext SyncResult(
                emptyList(),
                emptyList(),
                "Missing password for ${account.emailAddress}."
            )

        var store: javax.mail.Store? = null
        var inbox: Folder? = null
        try {
            store = openConnectedStore(
                host = account.imapHost,
                port = account.imapPort,
                emailAddress = account.emailAddress,
                password = password,
                useSsl = account.useSsl
            )

            inbox = store.getFolder("INBOX")
            inbox.open(Folder.READ_ONLY)

            val total = inbox.messageCount
            if (total == 0) {
                return@withContext SyncResult(emptyList(), emptyList(), totalServerMessages = 0, hasMoreOnServer = false)
            }

            val end = (total - offsetFromNewest).coerceAtLeast(0)
            if (end < 1) {
                return@withContext SyncResult(emptyList(), emptyList(), totalServerMessages = total, hasMoreOnServer = false)
            }

            val start = (end - maxThreads + 1).coerceAtLeast(1)
            val hasMore = start > 1
            val fetched = inbox.getMessages(start, end)

            // Single IMAP round-trip for envelopes, flags, UIDs, and key headers (no BODYSTRUCTURE overhead yet)
            val uidFolder = inbox as? javax.mail.UIDFolder
            val headerFp = javax.mail.FetchProfile().apply {
                add(javax.mail.FetchProfile.Item.ENVELOPE)
                add(javax.mail.FetchProfile.Item.FLAGS)
                add(javax.mail.UIDFolder.FetchProfileItem.UID)
                add("Message-ID")
                add("List-Unsubscribe")
                add("List-Unsubscribe-Post")
            }
            inbox.fetch(fetched, headerFp)

            val flagUpdates = mutableListOf<MessageFlagUpdate>()
            val missingMessageNumbers = mutableListOf<Int>()
            val missingMessagesOnPrimary = mutableListOf<Message>()

            for (msg in fetched) {
                val rawSubject = msg.subject?.trim().orEmpty().ifBlank { "(No subject)" }
                val normalizedKey = normalizeSubjectKey(rawSubject)
                val threadId = "${account.id}_${normalizedKey.hashCode().toUInt()}"
                val isRead = msg.flags.contains(Flags.Flag.SEEN)
                val isStarred = msg.flags.contains(Flags.Flag.FLAGGED)
                val uid = runCatching { uidFolder?.getUID(msg) ?: 0L }.getOrDefault(0L)
                val timestamp = msg.sentDate?.time ?: msg.receivedDate?.time ?: 0L
                val remoteId = extractStableRemoteId(msg, uid, timestamp)
                val messageId = "${account.id}_${remoteId.hashCode().toUInt()}"

                if (messageId in skipMessageIds) {
                    // Already synced locally — skip slow MIME body download and only refresh flags + UID!
                    flagUpdates += MessageFlagUpdate(
                        threadId = threadId,
                        messageId = messageId,
                        isRead = isRead,
                        isFlagged = isStarred,
                        imapUid = uid
                    )
                } else {
                    missingMessageNumbers += msg.messageNumber
                    missingMessagesOnPrimary += msg
                }
            }

            // Fast path: nothing new to download!
            if (missingMessageNumbers.isEmpty()) {
                return@withContext SyncResult(
                    threads = emptyList(),
                    messages = emptyList(),
                    flagUpdates = flagUpdates,
                    totalServerMessages = total,
                    hasMoreOnServer = hasMore
                )
            }

            val isBulkBackfill = maxThreads >= 80
            val parsedItems: List<ParsedImapMessage> = if (missingMessageNumbers.size >= 40) {
                // Close primary folder and fetch missing bodies across up to 3 parallel IMAP connections
                runCatching { inbox.close(false) }
                inbox = null
                runCatching { store.close() }
                store = null
                fetchMessageBodiesInParallel(
                    account = account,
                    password = password,
                    messageNumbers = missingMessageNumbers,
                    skipDiskImages = isBulkBackfill
                )
            } else {
                // Prefetch CONTENT_INFO only for the uncached messages, then parse on the open connection
                val contentFp = javax.mail.FetchProfile().apply {
                    add(javax.mail.FetchProfile.Item.CONTENT_INFO)
                }
                inbox.fetch(missingMessagesOnPrimary.toTypedArray(), contentFp)
                missingMessagesOnPrimary.mapNotNull { msg ->
                    runCatching { parseImapMessage(msg, account, skipDiskImages = isBulkBackfill) }.getOrNull()
                }
            }

            val (threads, allMessages) = buildThreadsFromParsed(account, parsedItems)
            SyncResult(
                threads = threads,
                messages = allMessages,
                flagUpdates = flagUpdates,
                totalServerMessages = total,
                hasMoreOnServer = hasMore
            )
        } catch (e: Exception) {
            val detail = e.localizedMessage.orEmpty()
            val friendly = if (detail.contains("timeout", ignoreCase = true) || detail.contains("Couldn't connect", ignoreCase = true)) {
                "Couldn't reach ${account.imapHost} — pull down to retry"
            } else {
                "IMAP sync failed: $detail"
            }
            SyncResult(emptyList(), emptyList(), friendly)
        } finally {
            runCatching { if (inbox?.isOpen == true) inbox.close(false) }
            runCatching { if (store?.isConnected == true) store.close() }
        }
    }

    private data class ParsedImapMessage(
        val message: EmailMessage,
        val isStarred: Boolean,
        val hasAttachments: Boolean,
        val unsubInfo: com.chicken.mail.data.privacy.UnsubscribeInfo
    )

    private suspend fun fetchMessageBodiesInParallel(
        account: EmailAccount,
        password: String,
        messageNumbers: List<Int>,
        skipDiskImages: Boolean
    ): List<ParsedImapMessage> = coroutineScope {
        val workerCount = 3
        val chunkSize = ((messageNumbers.size + workerCount - 1) / workerCount).coerceAtLeast(1)
        val chunks = messageNumbers.chunked(chunkSize)
        chunks.map { chunk ->
            async(Dispatchers.IO) {
                val results = mutableListOf<ParsedImapMessage>()
                var store: javax.mail.Store? = null
                var folder: Folder? = null
                try {
                    store = openConnectedStore(
                        host = account.imapHost,
                        port = account.imapPort,
                        emailAddress = account.emailAddress,
                        password = password,
                        useSsl = account.useSsl
                    )
                    folder = store.getFolder("INBOX")
                    folder.open(Folder.READ_ONLY)
                    val msgs = folder.getMessages(chunk.toIntArray())
                    val fp = javax.mail.FetchProfile().apply {
                        add(javax.mail.FetchProfile.Item.ENVELOPE)
                        add(javax.mail.FetchProfile.Item.FLAGS)
                        add(javax.mail.FetchProfile.Item.CONTENT_INFO)
                        add(javax.mail.UIDFolder.FetchProfileItem.UID)
                        add("Message-ID")
                        add("List-Unsubscribe")
                        add("List-Unsubscribe-Post")
                    }
                    folder.fetch(msgs, fp)
                    for (m in msgs) {
                        runCatching { parseImapMessage(m, account, skipDiskImages) }
                            .getOrNull()
                            ?.let { results += it }
                    }
                } finally {
                    runCatching { if (folder?.isOpen == true) folder.close(false) }
                    runCatching { if (store?.isConnected == true) store.close() }
                }
                results
            }
        }.flatMap { it.await() }
    }

    private fun parseImapMessage(
        msg: Message,
        account: EmailAccount,
        skipDiskImages: Boolean
    ): ParsedImapMessage {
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

        val extracted = extractContent(msg, account.id, skipDiskImages = skipDiskImages)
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

        // Preserve sanitized original HTML (resolving small inline cid: images as data URIs)
        var safeOriginalHtml = if (extracted.htmlText.isNotBlank()) {
            com.chicken.mail.data.privacy.EmailPrivacySanitizer.sanitizeHtmlForOriginalView(
                rawHtml = extracted.htmlText,
                stripTrackers = true
            )
        } else ""
        if (safeOriginalHtml.isNotBlank() && extracted.cidDataUris.isNotEmpty()) {
            extracted.cidDataUris.forEach { (cid, dataUri) ->
                safeOriginalHtml = safeOriginalHtml.replace("cid:$cid", dataUri, ignoreCase = true)
            }
        }
        safeOriginalHtml = safeOriginalHtml.take(MAX_STORED_HTML_CHARS)

        val trackersBlocked = maxOf(
            htmlSanitized?.blockedTrackersCount ?: 0,
            plainSanitized?.blockedTrackersCount ?: 0
        )
        val allImages = (extracted.inlineImageUris + (htmlSanitized?.blockedRemoteImageUrls ?: emptyList()))
            .distinct()
        val pgp = com.chicken.mail.data.privacy.OpenPgpHelper.inspectBody(cleaned.chatBody)

        val isRead = msg.flags.contains(Flags.Flag.SEEN)
        val isStarred = msg.flags.contains(Flags.Flag.FLAGGED)
        val uid = runCatching { (msg.folder as? javax.mail.UIDFolder)?.getUID(msg) ?: 0L }.getOrDefault(0L)
        val rawTimestamp = msg.sentDate?.time ?: msg.receivedDate?.time
        val timestamp = rawTimestamp ?: System.currentTimeMillis()
        val remoteId = extractStableRemoteId(msg, uid, rawTimestamp ?: 0L)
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
            bodyHtml = safeOriginalHtml,
            timestamp = timestamp,
            isFromMe = isFromMe,
            isRead = isRead,
            attachmentNames = extracted.attachments.joinToString(", "),
            remoteImageUrls = allImages.joinToString("\n"),
            trackersBlockedCount = trackersBlocked,
            isPgpEncrypted = pgp.isEncrypted,
            isPgpSigned = pgp.isSigned,
            imapUid = uid
        )
        return ParsedImapMessage(
            message = emailMessage,
            isStarred = isStarred,
            hasAttachments = extracted.attachments.isNotEmpty(),
            unsubInfo = unsubInfo
        )
    }

    private fun buildThreadsFromParsed(
        account: EmailAccount,
        parsedItems: List<ParsedImapMessage>
    ): Pair<List<EmailThread>, List<EmailMessage>> {
        val grouped = linkedMapOf<String, MutableList<ParsedImapMessage>>()
        for (item in parsedItems) {
            grouped.getOrPut(item.message.threadId) { mutableListOf() }.add(item)
        }

        val threads = mutableListOf<EmailThread>()
        val allMessages = mutableListOf<EmailMessage>()

        grouped.forEach { (threadId, items) ->
            items.sortBy { it.message.timestamp }
            val msgs = items.map { it.message }
            val latest = msgs.last()
            val primaryExternal = msgs.lastOrNull { !it.isFromMe } ?: latest
            val participants = msgs.map { if (it.isFromMe) "Me" else it.senderName }
                .distinct()
                .joinToString(", ")
            val unsub = items.lastOrNull { it.unsubInfo.hasUnsubscribe }?.unsubInfo

            threads += EmailThread(
                id = threadId,
                accountId = account.id,
                remoteThreadId = latest.remoteMessageId,
                subject = msgs.first().subject.removePrefix("Re: ").removePrefix("RE: "),
                snippet = EmailTextCleaner.formatSnippet(latest.bodyPlain),
                primarySenderName = primaryExternal.senderName,
                primarySenderEmail = primaryExternal.senderEmail,
                participantsSummary = participants,
                latestTimestamp = latest.timestamp,
                isUnread = msgs.any { !it.isRead },
                isFlagged = items.any { it.isStarred },
                folder = MailFolder.INBOX,
                messageCount = msgs.size,
                hasAttachments = items.any { it.hasAttachments },
                unsubscribeUrl = unsub?.httpUrl.orEmpty(),
                unsubscribeMailto = unsub?.mailtoAddress.orEmpty(),
                unsubscribeOneClick = unsub?.supportsOneClickPost == true,
                isNewsletter = unsub?.hasUnsubscribe == true,
                trackersBlockedCount = msgs.sumOf { it.trackersBlockedCount },
                hasPgpEncryption = msgs.any { it.isPgpEncrypted || it.isPgpSigned }
            )
            allMessages += msgs
        }
        return threads to allMessages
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

    override suspend fun setRead(
        account: EmailAccount,
        thread: EmailThread,
        isRead: Boolean,
        threadMessages: List<EmailMessage>
    ): Result<Unit> =
        updateImapFlag(account, thread, threadMessages, Flags.Flag.SEEN, isRead)

    override suspend fun setFlagged(
        account: EmailAccount,
        thread: EmailThread,
        isFlagged: Boolean,
        threadMessages: List<EmailMessage>
    ): Result<Unit> =
        updateImapFlag(account, thread, threadMessages, Flags.Flag.FLAGGED, isFlagged)

    override suspend fun moveToTrash(
        account: EmailAccount,
        thread: EmailThread,
        threadMessages: List<EmailMessage>
    ): Result<Unit> =
        moveOrRemoveFromInbox(
            account = account,
            thread = thread,
            threadMessages = threadMessages,
            candidateTargetFolders = listOf("[Gmail]/Trash", "Trash", "Deleted Items", "Deleted Messages", "INBOX.Trash")
        )

    override suspend fun archiveThread(
        account: EmailAccount,
        thread: EmailThread,
        threadMessages: List<EmailMessage>
    ): Result<Unit> =
        moveOrRemoveFromInbox(
            account = account,
            thread = thread,
            threadMessages = threadMessages,
            // On Gmail IMAP, deleting from INBOX automatically archives into [Gmail]/All Mail
            candidateTargetFolders = if (account.imapHost.contains("gmail.com", ignoreCase = true)) {
                emptyList()
            } else {
                listOf("Archive", "Archives", "INBOX.Archive", "All Mail")
            }
        )

    override suspend fun emptyTrash(account: EmailAccount): Result<Unit> = withContext(Dispatchers.IO) {
        val password = credentialStore.getPassword(account.id) ?: return@withContext Result.success(Unit)
        if (account.imapHost.isBlank()) return@withContext Result.success(Unit)

        runCatching {
            val store = openConnectedStore(account.imapHost, account.imapPort, account.emailAddress, password, account.useSsl)
            var trashFolder: Folder? = null
            try {
                val trashNames = listOf("[Gmail]/Trash", "Trash", "Deleted Items", "Deleted Messages", "INBOX.Trash")
                trashFolder = trashNames.firstNotNullOfOrNull { name ->
                    runCatching {
                        val f = store.getFolder(name)
                        if (f.exists()) f else null
                    }.getOrNull()
                } ?: return@runCatching

                trashFolder.open(Folder.READ_WRITE)
                val count = trashFolder.messageCount
                if (count > 0) {
                    val all = trashFolder.getMessages(1, count)
                    trashFolder.setFlags(all, Flags(Flags.Flag.DELETED), true)
                }
                trashFolder.close(true)
            } finally {
                runCatching { if (trashFolder?.isOpen == true) trashFolder.close(false) }
                runCatching { if (store.isConnected) store.close() }
            }
        }
    }

    private suspend fun moveOrRemoveFromInbox(
        account: EmailAccount,
        thread: EmailThread,
        threadMessages: List<EmailMessage>,
        candidateTargetFolders: List<String>
    ): Result<Unit> = withContext(Dispatchers.IO) {
        val password = credentialStore.getPassword(account.id) ?: return@withContext Result.success(Unit)
        if (account.imapHost.isBlank()) return@withContext Result.success(Unit)

        runCatching {
            val store = openConnectedStore(account.imapHost, account.imapPort, account.emailAddress, password, account.useSsl)
            var inbox: Folder? = null
            try {
                inbox = store.getFolder("INBOX")
                inbox.open(Folder.READ_WRITE)
                val matched = findMatchingMessages(inbox, thread, threadMessages)
                if (matched.isNotEmpty()) {
                    val targetFolder = candidateTargetFolders.firstNotNullOfOrNull { name ->
                        runCatching {
                            val f = store.getFolder(name)
                            if (f.exists()) f else null
                        }.getOrNull()
                    }
                    if (targetFolder != null) {
                        runCatching { inbox.copyMessages(matched, targetFolder) }
                    }
                    inbox.setFlags(matched, Flags(Flags.Flag.DELETED), true)
                }
                inbox.close(true)
            } finally {
                runCatching { if (inbox?.isOpen == true) inbox.close(false) }
                runCatching { if (store.isConnected) store.close() }
            }
        }
    }

    private suspend fun updateImapFlag(
        account: EmailAccount,
        thread: EmailThread,
        threadMessages: List<EmailMessage>,
        flag: Flags.Flag,
        value: Boolean
    ): Result<Unit> = withContext(Dispatchers.IO) {
        val password = credentialStore.getPassword(account.id) ?: return@withContext Result.success(Unit)
        if (account.imapHost.isBlank()) return@withContext Result.success(Unit)

        runCatching {
            val store = openConnectedStore(account.imapHost, account.imapPort, account.emailAddress, password, account.useSsl)
            var inbox: Folder? = null
            try {
                inbox = store.getFolder("INBOX")
                inbox.open(Folder.READ_WRITE)
                val matched = findMatchingMessages(inbox, thread, threadMessages)
                if (matched.isNotEmpty()) {
                    inbox.setFlags(matched, Flags(flag), value)
                }
                inbox.close(flag == Flags.Flag.DELETED)
            } finally {
                runCatching { if (inbox?.isOpen == true) inbox.close(false) }
                runCatching { if (store.isConnected) store.close() }
            }
        }
    }

    /**
     * Finds ALL server messages belonging to [thread] in INBOX:
     * 1. Direct O(1) IMAP UID lookup for every message with a cached [EmailMessage.imapUid].
     * 2. IMAP HEADER Message-ID search across every message in [threadMessages] (plus [EmailThread.remoteThreadId]),
     *    trying both bracketed (`<id>`) and unbracketed (`id`) forms.
     * 3. ASCII-safe Subject search + newest-200 envelope fallback for legacy/non-ASCII threads.
     */
    private fun findMatchingMessages(
        inbox: Folder,
        thread: EmailThread,
        threadMessages: List<EmailMessage>
    ): Array<Message> {
        val matchedBySeq = linkedMapOf<Int, Message>()
        fun collect(msgs: Array<Message>?) {
            msgs?.forEach { m ->
                if (!m.isExpunged && m.messageNumber > 0) {
                    matchedBySeq[m.messageNumber] = m
                }
            }
        }

        // 1. Direct IMAP UID lookup (O(1), immune to subject encoding / missing Message-ID / shifted seq numbers)
        val uids = threadMessages.map { it.imapUid }.filter { it > 0L }.distinct()
        val uidFolder = inbox as? javax.mail.UIDFolder
        if (uidFolder != null && uids.isNotEmpty()) {
            val byUid = runCatching { uidFolder.getMessagesByUID(uids.toLongArray()) }
                .getOrNull()
                ?.filterNotNull()
                ?.toTypedArray()
            collect(byUid)
        }

        // 2. If any message in the thread lacked a UID (or UID lookup missed), search ALL remoteMessageIds
        val allRemoteIds = (threadMessages.map { it.remoteMessageId } + thread.remoteThreadId)
            .map { it.trim() }
            .filter { it.isNotBlank() && it.contains("@") }
            .distinct()

        val expectedCount = maxOf(threadMessages.size, 1)
        if (matchedBySeq.size < expectedCount && allRemoteIds.isNotEmpty()) {
            for (rawId in allRemoteIds) {
                val stripped = normalizeMessageId(rawId)
                val candidates = linkedSetOf(rawId, stripped, "<$stripped>")
                for (candidate in candidates) {
                    val found = runCatching {
                        inbox.search(javax.mail.search.HeaderTerm("Message-ID", candidate))
                    }.getOrNull()
                    if (!found.isNullOrEmpty()) {
                        collect(found)
                        break
                    }
                }
            }
        }

        if (matchedBySeq.isNotEmpty()) return matchedBySeq.values.toTypedArray()

        // 3. Fallback: ASCII-safe SubjectTerm search, then newest-200 envelope scan
        val targetKey = normalizeSubjectKey(thread.subject)
        val cleanSubject = thread.subject.trim()
        val isAsciiSubject = cleanSubject.all { it.code in 0x20..0x7E }
        if (cleanSubject.isNotBlank() && cleanSubject != "(No subject)" && isAsciiSubject) {
            val bySubj = runCatching {
                inbox.search(javax.mail.search.SubjectTerm(cleanSubject))
            }.getOrNull()?.filter { normalizeSubjectKey(it.subject.orEmpty()) == targetKey }
            if (!bySubj.isNullOrEmpty()) {
                collect(bySubj.toTypedArray())
                return matchedBySeq.values.toTypedArray()
            }
        }

        val total = inbox.messageCount
        if (total == 0) return emptyArray()
        val start = (total - 200 + 1).coerceAtLeast(1)
        val recent = inbox.getMessages(start, total)
        val fp = javax.mail.FetchProfile().apply {
            add(javax.mail.FetchProfile.Item.ENVELOPE)
            add("Message-ID")
        }
        inbox.fetch(recent, fp)

        val normalizedTargets = allRemoteIds.map { normalizeMessageId(it) }.toSet()
        val scanned = recent.filter { msg ->
            val msgId = runCatching {
                msg.getHeader("Message-ID")?.firstOrNull() ?: (msg as? MimeMessage)?.messageID
            }.getOrNull()?.let { normalizeMessageId(it) }
            (msgId != null && msgId in normalizedTargets) ||
                normalizeSubjectKey(msg.subject.orEmpty()) == targetKey
        }
        collect(scanned.toTypedArray())
        return matchedBySeq.values.toTypedArray()
    }

    data class PendingImapBatchItem(
        val actionId: String,
        val actionType: com.chicken.mail.data.model.PendingSyncActionType,
        val boolValue: Boolean,
        val thread: EmailThread,
        val threadMessages: List<EmailMessage>
    )

    /**
     * Applies all queued Read/Star/Archive/Trash actions for [account] over ONE single IMAP
     * connection so refreshing never opens N back-to-back connections or stalls on mobile networks.
     * Returns the set of [PendingImapBatchItem.actionId]s confirmed on the server.
     */
    suspend fun applyPendingActionsBatch(
        account: EmailAccount,
        items: List<PendingImapBatchItem>
    ): Set<String> = withContext(Dispatchers.IO) {
        if (items.isEmpty()) return@withContext emptySet()
        val password = credentialStore.getPassword(account.id) ?: return@withContext emptySet()
        if (account.imapHost.isBlank()) return@withContext emptySet()

        val succeeded = mutableSetOf<String>()
        var store: javax.mail.Store? = null
        var inbox: Folder? = null
        try {
            store = openConnectedStore(
                host = account.imapHost,
                port = account.imapPort,
                emailAddress = account.emailAddress,
                password = password,
                useSsl = account.useSsl,
                maxAttempts = 1
            )
            inbox = store.getFolder("INBOX")
            inbox.open(Folder.READ_WRITE)

            val isGmail = account.imapHost.contains("gmail.com", ignoreCase = true)
            var needsExpunge = false
            var cachedTrashFolder: Folder? = null
            var trashLookedUp = false
            var cachedArchiveFolder: Folder? = null
            var archiveLookedUp = false

            for (item in items) {
                val ok = runCatching {
                    val matched = findMatchingMessages(inbox, item.thread, item.threadMessages)
                    if (matched.isNotEmpty()) {
                        when (item.actionType) {
                            com.chicken.mail.data.model.PendingSyncActionType.SET_READ -> {
                                inbox.setFlags(matched, Flags(Flags.Flag.SEEN), item.boolValue)
                            }
                            com.chicken.mail.data.model.PendingSyncActionType.SET_FLAGGED -> {
                                inbox.setFlags(matched, Flags(Flags.Flag.FLAGGED), item.boolValue)
                            }
                            com.chicken.mail.data.model.PendingSyncActionType.MOVE_TRASH -> {
                                if (!trashLookedUp) {
                                    trashLookedUp = true
                                    cachedTrashFolder = listOf(
                                        "[Gmail]/Trash", "Trash", "Deleted Items", "Deleted Messages", "INBOX.Trash"
                                    ).firstNotNullOfOrNull { name ->
                                        runCatching {
                                            val f = store.getFolder(name)
                                            if (f.exists()) f else null
                                        }.getOrNull()
                                    }
                                }
                                if (cachedTrashFolder != null) {
                                    runCatching { inbox.copyMessages(matched, cachedTrashFolder) }
                                }
                                inbox.setFlags(matched, Flags(Flags.Flag.DELETED), true)
                                needsExpunge = true
                            }
                            com.chicken.mail.data.model.PendingSyncActionType.ARCHIVE -> {
                                if (!isGmail && !archiveLookedUp) {
                                    archiveLookedUp = true
                                    cachedArchiveFolder = listOf(
                                        "Archive", "Archives", "INBOX.Archive", "All Mail"
                                    ).firstNotNullOfOrNull { name ->
                                        runCatching {
                                            val f = store.getFolder(name)
                                            if (f.exists()) f else null
                                        }.getOrNull()
                                    }
                                }
                                if (cachedArchiveFolder != null) {
                                    runCatching { inbox.copyMessages(matched, cachedArchiveFolder) }
                                }
                                inbox.setFlags(matched, Flags(Flags.Flag.DELETED), true)
                                needsExpunge = true
                            }
                        }
                    }
                }.isSuccess
                if (ok) succeeded += item.actionId
            }

            if (inbox.isOpen) {
                inbox.close(needsExpunge)
                inbox = null
            }
        } catch (_: Exception) {
            // Abort batch immediately on connection error — remaining items stay queued for next sync
        } finally {
            runCatching { if (inbox?.isOpen == true) inbox.close(false) }
            runCatching { if (store?.isConnected == true) store.close() }
        }
        succeeded
    }

    private suspend fun openConnectedStore(
        host: String,
        port: Int,
        emailAddress: String,
        password: String,
        useSsl: Boolean,
        maxAttempts: Int = 2
    ): javax.mail.Store {
        var lastError: Exception? = null
        val proto = if (useSsl) "imaps" else "imap"
        val attempts = maxAttempts.coerceAtLeast(1)
        for (attempt in 0 until attempts) {
            val connectTimeoutMs = if (attempt == 0) 8_000 else 10_000
            val props = buildImapProps(host, port, useSsl, connectTimeoutMs)
            val session = Session.getInstance(props)
            val store = session.getStore(proto)
            try {
                store.connect(host, port, emailAddress, password)
                return store
            } catch (authErr: javax.mail.AuthenticationFailedException) {
                runCatching { if (store.isConnected) store.close() }
                throw authErr
            } catch (e: Exception) {
                runCatching { if (store.isConnected) store.close() }
                lastError = e
                if (attempt + 1 < attempts) {
                    kotlinx.coroutines.delay(500L)
                }
            }
        }
        throw lastError ?: IllegalStateException("Could not connect to $host:$port")
    }

    private fun buildImapProps(
        host: String,
        port: Int,
        useSsl: Boolean,
        connectTimeoutMs: Int = 8_000
    ): Properties = Properties().apply {
        val proto = if (useSsl) "imaps" else "imap"
        put("mail.store.protocol", proto)
        put("mail.$proto.host", host)
        put("mail.$proto.port", port.toString())
        put("mail.$proto.connectiontimeout", connectTimeoutMs.toString())
        put("mail.$proto.timeout", "15000")
        put("mail.$proto.fetchsize", "1048576")
        put("mail.$proto.partialfetch", "true")
        put("mail.$proto.peek", "true")
        put("mail.$proto.connectionpoolsize", "4")
        put("mail.$proto.connectionpooltimeout", "60000")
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
        val inlineImageUris: List<String>,
        val cidDataUris: Map<String, String>
    )

    private fun extractContent(
        part: Part,
        accountId: String,
        skipDiskImages: Boolean = false
    ): ExtractedMime {
        var plain = ""
        var html = ""
        val attachments = mutableListOf<String>()
        val inlineImageUris = mutableListOf<String>()
        val cidDataUris = mutableMapOf<String, String>()

        fun walk(p: Part) {
            val fileName = p.fileName
            val isImagePart = runCatching { p.isMimeType("image/*") }.getOrDefault(false)
            val dir = inlineImageDir
            if (isImagePart && dir != null && !skipDiskImages) {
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

                        val rawCid = runCatching { p.getHeader("Content-ID")?.firstOrNull() }.getOrNull()
                            ?.trim()?.removePrefix("<")?.removeSuffix(">")
                        if (!rawCid.isNullOrBlank() && bytes.size <= MAX_CID_DATA_URI_BYTES) {
                            val mimeSubtype = runCatching {
                                p.contentType.substringBefore(';').trim().lowercase()
                            }.getOrDefault("image/jpeg")
                            val b64 = android.util.Base64.encodeToString(bytes, android.util.Base64.NO_WRAP)
                            cidDataUris[rawCid] = "data:$mimeSubtype;base64,$b64"
                        }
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
        return ExtractedMime(plain, html, attachments, inlineImageUris, cidDataUris)
    }

    companion object {
        private const val MAX_BODY_CHARS = 512 * 1024
        private const val MAX_STORED_HTML_CHARS = 256 * 1024
        private const val MAX_INLINE_IMAGE_BYTES = 4 * 1024 * 1024
        private const val MAX_CID_DATA_URI_BYTES = 512 * 1024

        fun sanitizeHeaderValue(value: String): String =
            value.replace(Regex("""[\r\n]+"""), " ").trim()

        fun normalizeSubjectKey(subject: String): String =
            subject.trim()
                .replace(Regex("""^((re|fwd|fw)\s*:\s*)+""", RegexOption.IGNORE_CASE), "")
                .lowercase()
                .ifBlank { "no_subject" }

        fun normalizeMessageId(raw: String): String =
            raw.trim().removePrefix("<").removeSuffix(">").trim()

        fun resolveStableRemoteId(
            headerMessageId: String?,
            mimeMessageId: String?,
            uid: Long,
            messageNumber: Int,
            timestamp: Long
        ): String {
            val fromHeader = headerMessageId?.trim()?.takeIf { it.isNotBlank() }
            if (fromHeader != null) return fromHeader
            val fromMime = mimeMessageId?.trim()?.takeIf { it.isNotBlank() }
            if (fromMime != null) return fromMime
            return if (uid > 0L) "uid_$uid" else "${messageNumber}_$timestamp"
        }

        private fun extractStableRemoteId(msg: Message, uid: Long, timestamp: Long): String {
            val headerId = runCatching { msg.getHeader("Message-ID")?.firstOrNull() }.getOrNull()
            val mimeId = runCatching { (msg as? MimeMessage)?.messageID }.getOrNull()
            return resolveStableRemoteId(headerId, mimeId, uid, msg.messageNumber, timestamp)
        }

        /**
         * Interleaves resolved DNS addresses with IPv4 first, then IPv6, so broken/blackholed
         * IPv6 routes on Android mobile/Wi-Fi networks never stall IMAP connections for 10s,
         * while IPv6-only networks still connect cleanly.
         */
        fun orderAddressesForFastFailover(addresses: List<java.net.InetAddress>): List<java.net.InetAddress> {
            val v4 = addresses.filterIsInstance<java.net.Inet4Address>()
            val v6 = addresses.filterIsInstance<java.net.Inet6Address>()
            val ordered = ArrayList<java.net.InetAddress>(addresses.size)
            val maxLen = maxOf(v4.size, v6.size)
            for (i in 0 until maxLen) {
                if (i < v4.size) ordered += v4[i]
                if (i < v6.size) ordered += v6[i]
            }
            return ordered.ifEmpty { addresses }
        }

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
