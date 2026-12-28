package com.chicken.mail.data.privacy

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.FormBody
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.concurrent.TimeUnit

data class UnsubscribeInfo(
    val httpUrl: String = "",
    val mailtoAddress: String = "",
    val supportsOneClickPost: Boolean = false
) {
    val hasUnsubscribe: Boolean get() = httpUrl.isNotBlank() || mailtoAddress.isNotBlank()
}

/**
 * Parses RFC 2369 `List-Unsubscribe` and RFC 8058 `List-Unsubscribe-Post` headers and executes
 * one-tap RFC 8058 POST unsubscribes directly from the device.
 */
object UnsubscribeClient {

    private val BRACKET_URI_REGEX = Regex("""<([^>]+)>""")

    fun parseHeaders(
        listUnsubscribeHeader: String?,
        listUnsubscribePostHeader: String?
    ): UnsubscribeInfo {
        if (listUnsubscribeHeader.isNullOrBlank()) return UnsubscribeInfo()

        val candidates = BRACKET_URI_REGEX.findAll(listUnsubscribeHeader)
            .map { it.groupValues[1].trim() }
            .toList()
            .ifEmpty { listUnsubscribeHeader.split(",").map { it.trim().trim('<', '>') } }

        val httpUrl = candidates.firstOrNull {
            it.startsWith("https://", ignoreCase = true) || it.startsWith("http://", ignoreCase = true)
        }.orEmpty()

        val mailto = candidates.firstOrNull {
            it.startsWith("mailto:", ignoreCase = true)
        }?.removePrefix("mailto:")?.substringBefore("?").orEmpty()

        val oneClick = listUnsubscribePostHeader
            ?.contains("List-Unsubscribe=One-Click", ignoreCase = true) == true &&
            httpUrl.startsWith("https://", ignoreCase = true)

        return UnsubscribeInfo(
            httpUrl = httpUrl,
            mailtoAddress = mailto,
            supportsOneClickPost = oneClick
        )
    }

    suspend fun executeOneClickUnsubscribe(url: String): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            if (!url.startsWith("https://", ignoreCase = true)) {
                error("One-click unsubscribe requires HTTPS")
            }
            val form = FormBody.Builder()
                .add("List-Unsubscribe", "One-Click")
                .build()
            val req = Request.Builder()
                .url(url)
                .post(form)
                .build()
            com.chicken.mail.data.remote.SharedHttpClient.instance.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) {
                    error("Server returned HTTP ${resp.code}")
                }
            }
        }
    }
}
