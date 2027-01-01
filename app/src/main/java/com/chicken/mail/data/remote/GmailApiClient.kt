package com.chicken.mail.data.remote

import android.util.Base64
import com.chicken.mail.data.local.CredentialStore
import com.chicken.mail.data.model.EmailAccount
import com.chicken.mail.data.model.EmailMessage
import com.chicken.mail.data.model.EmailThread
import com.chicken.mail.data.model.MailFolder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit

/**
 * Real Gmail REST API v1 client using OAuth2 Bearer tokens stored in [CredentialStore].
 * Automatically refreshes expired 1-hour tokens via [tokenRefresher] on HTTP 401 responses.
 */
class GmailApiClient(
    private val credentialStore: CredentialStore,
    private val tokenRefresher: suspend (emailAddress: String) -> String? = { null },
    private val httpClient: OkHttpClient = SharedHttpClient.instance
) : EmailProviderClient {

    private val baseUrl = "https://gmail.googleapis.com/gmail/v1/users/me"
    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()

    /**
     * Resolves the authoritative Gmail address for a freshly issued OAuth2 access token.
     */
    suspend fun fetchProfileEmail(accessToken: String): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val req = Request.Builder()
                .url("$baseUrl/profile")
                .header("Authorization", "Bearer $accessToken")
                .get()
                .build()
            httpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) {
                    error("Gmail profile lookup failed (${resp.code}): ${resp.message}")
                }
                val json = JSONObject(resp.body?.string().orEmpty())
                val email = json.optString("emailAddress")
                if (email.isBlank()) error("Gmail profile did not return an email address")
                email
            }
        }
    }

    /**
     * Executes an authenticated Gmail API request, transparently refreshing the OAuth token once
     * if Gmail responds with HTTP 401 Unauthorized.
     */
    internal suspend fun executeWithAuthRetry(
        account: EmailAccount,
        requestBuilder: (token: String) -> Request
    ): Result<String> {
        var token = credentialStore.getAccessToken(account.id)
            ?: tokenRefresher(account.emailAddress)?.also {
                credentialStore.saveAccessToken(account.id, it)
            }
            ?: return Result.failure(
                IllegalStateException("Missing Gmail OAuth token. Re-sign in to ${account.emailAddress}.")
            )

        var response: Response = httpClient.newCall(requestBuilder(token)).execute()
        if (response.code == 401) {
            response.close()
            val refreshed = tokenRefresher(account.emailAddress)
                ?: return Result.failure(
                    IllegalStateException("Gmail session expired for ${account.emailAddress}. Please sign in again.")
                )
            credentialStore.saveAccessToken(account.id, refreshed)
            token = refreshed
            response = httpClient.newCall(requestBuilder(token)).execute()
        }

        return response.use { resp ->
            val bodyStr = resp.body?.string().orEmpty()
            if (resp.isSuccessful) {
                Result.success(bodyStr)
            } else {
                Result.failure(IllegalStateException("Gmail API error (${resp.code}): ${resp.message}"))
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
        try {
            val threadIds = mutableListOf<String>()
            var currentPageToken = pageToken
            var remaining = maxThreads.coerceAtLeast(1)

            while (remaining > 0) {
                val pageSize = remaining.coerceAtMost(100)
                val tokenParam = if (!currentPageToken.isNullOrBlank()) {
                    "&pageToken=${java.net.URLEncoder.encode(currentPageToken, "UTF-8")}"
                } else ""
                val listBody = executeWithAuthRetry(account) { token ->
                    Request.Builder()
                        .url("$baseUrl/threads?maxResults=$pageSize&labelIds=INBOX$tokenParam")
                        .header("Authorization", "Bearer $token")
                        .get()
                        .build()
                }.getOrElse { err ->
                    return@withContext SyncResult(emptyList(), emptyList(), err.localizedMessage)
                }

                val root = JSONObject(listBody)
                val refs = root.optJSONArray("threads") ?: JSONArray()
                for (i in 0 until refs.length()) {
                    threadIds += refs.getJSONObject(i).getString("id")
                }
                remaining -= refs.length()
                currentPageToken = root.optString("nextPageToken").takeIf { it.isNotBlank() }
                if (currentPageToken == null || refs.length() == 0) break
            }

            // Skip already-loaded threads when backfilling older pages
            val idsToFetch = if (offsetFromNewest > 0 && skipMessageIds.isNotEmpty()) {
                threadIds.filter { tid -> "${account.id}_$tid" !in skipMessageIds }
            } else {
                threadIds
            }

            val semaphore = kotlinx.coroutines.sync.Semaphore(8)
            val results: List<Pair<EmailThread, List<EmailMessage>>> = coroutineScope {
                idsToFetch.map { remoteThreadId ->
                    async(Dispatchers.IO) {
                        semaphore.acquire()
                        try {
                            fetchAndParseThread(account, remoteThreadId)
                        } finally {
                            semaphore.release()
                        }
                    }
                }.mapNotNull { it.await() }
            }

            val parsedThreads = results.map { it.first }
            val parsedMessages = results.flatMap { it.second }

            SyncResult(
                threads = parsedThreads,
                messages = parsedMessages,
                nextPageToken = currentPageToken,
                hasMoreOnServer = currentPageToken != null
            )
        } catch (e: Exception) {
            SyncResult(emptyList(), emptyList(), "Gmail sync failed: ${e.localizedMessage}")
        }
    }

    private suspend fun fetchAndParseThread(
        account: EmailAccount,
        remoteThreadId: String
    ): Pair<EmailThread, List<EmailMessage>>? {
        val detailBody = executeWithAuthRetry(account) { token ->
            Request.Builder()
                .url("$baseUrl/threads/$remoteThreadId?format=full")
                .header("Authorization", "Bearer $token")
                .get()
                .build()
        }.getOrNull() ?: return null

        val detailJson = JSONObject(detailBody)
        val msgsJson = detailJson.optJSONArray("messages") ?: return null
        if (msgsJson.length() == 0) return null

        val localThreadId = "${account.id}_$remoteThreadId"
        val threadMessages = mutableListOf<EmailMessage>()
        var isUnread = false
        var isFlagged = false
        var hasAttachments = false
        var threadSubject = "(No subject)"
        var threadUnsub = com.chicken.mail.data.privacy.UnsubscribeInfo()
        var threadTrackers = 0
        var threadHasPgp = false

        for (m in 0 until msgsJson.length()) {
            val msgObj = msgsJson.getJSONObject(m)
            val remoteMsgId = msgObj.getString("id")
            val internalDate = msgObj.optString("internalDate").toLongOrNull()
                ?: System.currentTimeMillis()
            val labelIds = msgObj.optJSONArray("labelIds").toStringList()
            if (labelIds.contains("UNREAD")) isUnread = true
            if (labelIds.contains("STARRED")) isFlagged = true

            val payload = msgObj.optJSONObject("payload") ?: JSONObject()
            val headers = extractHeaders(payload.optJSONArray("headers"))
            val subject = headers["subject"].orEmpty().ifBlank { threadSubject }
            if (m == 0) threadSubject = subject

            val unsub = com.chicken.mail.data.privacy.UnsubscribeClient.parseHeaders(
                headers["list-unsubscribe"],
                headers["list-unsubscribe-post"]
            )
            if (unsub.hasUnsubscribe) threadUnsub = unsub

            val fromRaw = headers["from"].orEmpty()
            val (senderName, senderEmail) = parseEmailAddress(fromRaw)
            val toRaw = headers["to"].orEmpty()

            val (plainText, htmlText, attachments) = extractBodyAndAttachments(payload)
            if (attachments.isNotEmpty()) hasAttachments = true
            val htmlSanitized = if (htmlText.isNotBlank()) {
                com.chicken.mail.data.privacy.EmailPrivacySanitizer.sanitizeHtmlAndText(
                    rawBody = htmlText,
                    isHtml = true,
                    stripTrackers = true
                )
            } else null
            val plainSanitized = if (plainText.isNotBlank()) {
                com.chicken.mail.data.privacy.EmailPrivacySanitizer.sanitizeHtmlAndText(
                    rawBody = plainText,
                    isHtml = false,
                    stripTrackers = true
                )
            } else null
            val cleaned = if (plainSanitized != null) {
                EmailTextCleaner.cleanForChat(plainSanitized.sanitizedText, isHtml = false)
            } else {
                EmailTextCleaner.cleanForChat(
                    htmlSanitized?.sanitizedText.orEmpty().ifBlank { msgObj.optString("snippet") },
                    isHtml = htmlSanitized != null
                )
            }
            val safeOriginalHtml = if (htmlText.isNotBlank()) {
                com.chicken.mail.data.privacy.EmailPrivacySanitizer.sanitizeHtmlForOriginalView(
                    rawHtml = htmlText,
                    stripTrackers = true
                ).take(256 * 1024)
            } else ""
            val trackersBlocked = maxOf(
                htmlSanitized?.blockedTrackersCount ?: 0,
                plainSanitized?.blockedTrackersCount ?: 0
            )
            val imageUrls = htmlSanitized?.blockedRemoteImageUrls ?: emptyList()
            val pgp = com.chicken.mail.data.privacy.OpenPgpHelper.inspectBody(cleaned.chatBody)
            threadTrackers += trackersBlocked
            if (pgp.isEncrypted || pgp.isSigned) threadHasPgp = true

            val isFromMe = senderEmail.equals(account.emailAddress, ignoreCase = true) ||
                labelIds.contains("SENT")

            threadMessages += EmailMessage(
                id = "${account.id}_$remoteMsgId",
                threadId = localThreadId,
                accountId = account.id,
                remoteMessageId = remoteMsgId,
                senderName = if (isFromMe) account.displayName else senderName,
                senderEmail = senderEmail.ifBlank { account.emailAddress },
                recipientEmails = toRaw,
                subject = subject,
                bodyPlain = cleaned.chatBody,
                bodyQuoted = cleaned.quotedSection,
                bodyHtml = safeOriginalHtml,
                timestamp = internalDate,
                isFromMe = isFromMe,
                isRead = !labelIds.contains("UNREAD"),
                attachmentNames = attachments.joinToString(", "),
                remoteImageUrls = imageUrls.joinToString("\n"),
                trackersBlockedCount = trackersBlocked,
                isPgpEncrypted = pgp.isEncrypted,
                isPgpSigned = pgp.isSigned
            )
        }

        threadMessages.sortBy { it.timestamp }
        val latest = threadMessages.last()
        val firstExternal = threadMessages.lastOrNull { !it.isFromMe } ?: latest
        val participants = threadMessages.map { if (it.isFromMe) "Me" else it.senderName }
            .distinct()
            .joinToString(", ")

        val thread = EmailThread(
            id = localThreadId,
            accountId = account.id,
            remoteThreadId = remoteThreadId,
            subject = threadSubject,
            snippet = EmailTextCleaner.formatSnippet(latest.bodyPlain),
            primarySenderName = firstExternal.senderName,
            primarySenderEmail = firstExternal.senderEmail,
            participantsSummary = participants,
            latestTimestamp = latest.timestamp,
            isUnread = isUnread,
            isFlagged = isFlagged,
            folder = MailFolder.INBOX,
            messageCount = threadMessages.size,
            hasAttachments = hasAttachments,
            unsubscribeUrl = threadUnsub.httpUrl,
            unsubscribeMailto = threadUnsub.mailtoAddress,
            unsubscribeOneClick = threadUnsub.supportsOneClickPost,
            isNewsletter = threadUnsub.hasUnsubscribe,
            trackersBlockedCount = threadTrackers,
            hasPgpEncryption = threadHasPgp
        )
        return thread to threadMessages
    }

    override suspend fun sendReply(
        account: EmailAccount,
        thread: EmailThread,
        toAddress: String,
        body: String
    ): Result<String> = sendRawMime(
        account = account,
        toAddress = toAddress,
        subject = if (thread.subject.startsWith("Re:", ignoreCase = true)) thread.subject else "Re: ${thread.subject}",
        body = body,
        remoteThreadId = thread.remoteThreadId.ifBlank { null }
    )

    override suspend fun sendNewEmail(
        account: EmailAccount,
        toAddress: String,
        subject: String,
        body: String
    ): Result<String> = sendRawMime(
        account = account,
        toAddress = toAddress,
        subject = subject,
        body = body,
        remoteThreadId = null
    )

    private suspend fun sendRawMime(
        account: EmailAccount,
        toAddress: String,
        subject: String,
        body: String,
        remoteThreadId: String?
    ): Result<String> = withContext(Dispatchers.IO) {
        val safeName = ImapSmtpClient.sanitizeHeaderValue(account.displayName)
        val safeTo = ImapSmtpClient.sanitizeHeaderValue(toAddress)
        val safeSubject = ImapSmtpClient.sanitizeHeaderValue(subject)
        val mime = buildString {
            append("From: $safeName <${account.emailAddress}>\r\n")
            append("To: $safeTo\r\n")
            append("Subject: $safeSubject\r\n")
            append("Content-Type: text/plain; charset=utf-8\r\n\r\n")
            append(body)
        }
        val encoded = Base64.encodeToString(
            mime.toByteArray(Charsets.UTF_8),
            Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING
        )
        val payload = JSONObject().apply {
            put("raw", encoded)
            if (!remoteThreadId.isNullOrBlank()) put("threadId", remoteThreadId)
        }

        executeWithAuthRetry(account) { token ->
            Request.Builder()
                .url("$baseUrl/messages/send")
                .header("Authorization", "Bearer $token")
                .post(payload.toString().toRequestBody(jsonMediaType))
                .build()
        }.map { respStr ->
            JSONObject(respStr).optString("id", "sent_${System.currentTimeMillis()}")
        }
    }

    override suspend fun setRead(
        account: EmailAccount,
        thread: EmailThread,
        isRead: Boolean,
        threadMessages: List<EmailMessage>
    ): Result<Unit> =
        modifyThreadLabels(
            account = account,
            remoteThreadId = thread.remoteThreadId,
            addLabels = if (isRead) emptyList() else listOf("UNREAD"),
            removeLabels = if (isRead) listOf("UNREAD") else emptyList()
        )

    override suspend fun setFlagged(
        account: EmailAccount,
        thread: EmailThread,
        isFlagged: Boolean,
        threadMessages: List<EmailMessage>
    ): Result<Unit> =
        modifyThreadLabels(
            account = account,
            remoteThreadId = thread.remoteThreadId,
            addLabels = if (isFlagged) listOf("STARRED") else emptyList(),
            removeLabels = if (isFlagged) emptyList() else listOf("STARRED")
        )

    override suspend fun moveToTrash(
        account: EmailAccount,
        thread: EmailThread,
        threadMessages: List<EmailMessage>
    ): Result<Unit> =
        withContext(Dispatchers.IO) {
            if (thread.remoteThreadId.isBlank()) return@withContext Result.success(Unit)
            executeWithAuthRetry(account) { token ->
                Request.Builder()
                    .url("$baseUrl/threads/${thread.remoteThreadId}/trash")
                    .header("Authorization", "Bearer $token")
                    .post("{}".toRequestBody(jsonMediaType))
                    .build()
            }.map { Unit }
        }

    override suspend fun archiveThread(
        account: EmailAccount,
        thread: EmailThread,
        threadMessages: List<EmailMessage>
    ): Result<Unit> =
        modifyThreadLabels(
            account = account,
            remoteThreadId = thread.remoteThreadId,
            addLabels = emptyList(),
            removeLabels = listOf("INBOX")
        )

    override suspend fun emptyTrash(account: EmailAccount): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val listBody = executeWithAuthRetry(account) { token ->
                Request.Builder()
                    .url("$baseUrl/threads?maxResults=100&labelIds=TRASH")
                    .header("Authorization", "Bearer $token")
                    .get()
                    .build()
            }.getOrNull() ?: return@runCatching
            val refs = JSONObject(listBody).optJSONArray("threads") ?: return@runCatching
            for (i in 0 until refs.length()) {
                val tid = refs.getJSONObject(i).optString("id")
                if (tid.isBlank()) continue
                executeWithAuthRetry(account) { token ->
                    Request.Builder()
                        .url("$baseUrl/threads/$tid")
                        .header("Authorization", "Bearer $token")
                        .delete()
                        .build()
                }
            }
        }
    }

    private suspend fun modifyThreadLabels(
        account: EmailAccount,
        remoteThreadId: String,
        addLabels: List<String>,
        removeLabels: List<String>
    ): Result<Unit> = withContext(Dispatchers.IO) {
        if (remoteThreadId.isBlank()) return@withContext Result.success(Unit)
        val body = JSONObject().apply {
            put("addLabelIds", JSONArray(addLabels))
            put("removeLabelIds", JSONArray(removeLabels))
        }
        executeWithAuthRetry(account) { token ->
            Request.Builder()
                .url("$baseUrl/threads/$remoteThreadId/modify")
                .header("Authorization", "Bearer $token")
                .post(body.toString().toRequestBody(jsonMediaType))
                .build()
        }.map { Unit }
    }

    private fun extractHeaders(headers: JSONArray?): Map<String, String> {
        if (headers == null) return emptyMap()
        val map = mutableMapOf<String, String>()
        for (i in 0 until headers.length()) {
            val h = headers.getJSONObject(i)
            map[h.optString("name").lowercase()] = h.optString("value")
        }
        return map
    }

    private fun extractBodyAndAttachments(payload: JSONObject): Triple<String, String, List<String>> {
        var plainText = ""
        var htmlText = ""
        val attachments = mutableListOf<String>()

        fun walk(part: JSONObject) {
            val mimeType = part.optString("mimeType").lowercase()
            val filename = part.optString("filename")
            if (filename.isNotBlank()) attachments += filename

            val bodyData = part.optJSONObject("body")?.optString("data").orEmpty()
            if (bodyData.isNotBlank()) {
                val decoded = runCatching {
                    String(Base64.decode(bodyData, Base64.URL_SAFE), Charsets.UTF_8)
                }.getOrDefault("")
                if (mimeType == "text/plain" && plainText.isBlank()) {
                    plainText = decoded
                } else if (mimeType == "text/html" && htmlText.isBlank()) {
                    htmlText = decoded
                }
            }

            val parts = part.optJSONArray("parts")
            if (parts != null) {
                for (i in 0 until parts.length()) {
                    walk(parts.getJSONObject(i))
                }
            }
        }

        walk(payload)
        return Triple(plainText, htmlText, attachments)
    }

    private fun parseEmailAddress(raw: String): Pair<String, String> {
        val trimmed = raw.trim()
        val match = Regex("""^(.*)<([^>]+)>$""").find(trimmed)
        return if (match != null) {
            val name = match.groupValues[1].trim().trim('"').ifBlank { match.groupValues[2].substringBefore("@") }
            name to match.groupValues[2].trim()
        } else {
            trimmed.substringBefore("@") to trimmed
        }
    }

    private fun JSONArray?.toStringList(): List<String> {
        if (this == null) return emptyList()
        return List(length()) { optString(it) }
    }
}
