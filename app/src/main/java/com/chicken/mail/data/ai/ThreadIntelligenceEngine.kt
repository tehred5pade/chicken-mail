package com.chicken.mail.data.ai

import com.chicken.mail.data.model.AiProvider
import com.chicken.mail.data.model.EmailMessage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit

data class ThreadInsights(
    val summaryBullets: List<String>,
    val actionItems: List<String>,
    val detectedAmounts: List<String>,
    val detectedDatesOrCodes: List<String>,
    val engineLabel: String
)

/**
 * Subscription-free thread intelligence:
 * - Always provides a fast, zero-cost, offline On-Device Extractor (summaries, next steps,
 *   bill amounts, booking dates & confirmation codes).
 * - Optionally calls the user's own BYOK API key (Gemini, OpenAI, Claude) or a local Ollama
 *   server directly from the device with zero middleman cloud.
 */
class ThreadIntelligenceEngine(
    private val httpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(35, TimeUnit.SECONDS)
        .build()
) {

    private val jsonType = "application/json; charset=utf-8".toMediaType()

    suspend fun analyzeThread(
        subject: String,
        messages: List<EmailMessage>,
        provider: AiProvider,
        apiKey: String,
        customModel: String,
        customBaseUrl: String
    ): ThreadInsights {
        val localBaseline = analyzeOnDevice(subject, messages)

        if (provider == AiProvider.ON_DEVICE_ONLY) return localBaseline
        if (provider.requiresApiKey && apiKey.isBlank()) return localBaseline

        val model = customModel.ifBlank { provider.defaultModel }
        val baseUrl = customBaseUrl.ifBlank { provider.defaultEndpoint }.trimEnd('/')
        val transcript = buildTranscript(subject, messages)

        val remoteResult = runCatching {
            when (provider) {
                AiProvider.GEMINI -> callGemini(baseUrl, model, apiKey, transcript)
                AiProvider.OPENAI, AiProvider.LOCAL_OLLAMA -> callOpenAiCompatible(baseUrl, model, apiKey, transcript, provider.label)
                AiProvider.ANTHROPIC -> callAnthropic(baseUrl, model, apiKey, transcript)
                AiProvider.ON_DEVICE_ONLY -> localBaseline
            }
        }

        return remoteResult.getOrElse { err ->
            localBaseline.copy(
                engineLabel = "On-Device Fallback (${err.localizedMessage?.take(48) ?: "API unavailable"})"
            )
        }
    }

    /**
     * Pure on-device heuristic extractor: zero network, zero API key, instant results.
     */
    fun analyzeOnDevice(subject: String, messages: List<EmailMessage>): ThreadInsights {
        val allText = messages.joinToString("\n") { it.bodyPlain }

        val amounts = AMOUNT_REGEX.findAll(allText)
            .map { it.value.trim() }
            .distinct()
            .take(5)
            .toList()

        val datesAndCodes = linkedSetOf<String>()
        DATE_REGEX.findAll(allText).forEach { datesAndCodes += it.value.trim() }
        CONFIRMATION_REGEX.findAll(allText).forEach { datesAndCodes += it.value.trim() }

        val actionItems = linkedSetOf<String>()
        messages.forEach { msg ->
            msg.bodyPlain.split(Regex("""(?<=[.!?])\s+|\n+"""))
                .map { it.trim() }
                .filter { it.length in 10..180 }
                .forEach { sentence ->
                    val lower = sentence.lowercase()
                    val looksActionable = sentence.endsWith("?") ||
                        ACTION_VERBS.any { lower.contains(it) }
                    if (looksActionable) {
                        actionItems += "${msg.senderName}: $sentence"
                    }
                }
        }

        val bullets = messages.takeLast(4).map { msg ->
            val firstSentence = msg.bodyPlain
                .replace("\n", " ")
                .trim()
                .take(125)
                .let { if (it.length == 125) "$it…" else it }
            "${if (msg.isFromMe) "You" else msg.senderName}: $firstSentence"
        }

        return ThreadInsights(
            summaryBullets = bullets.ifEmpty { listOf("Subject: $subject") },
            actionItems = actionItems.take(4).toList(),
            detectedAmounts = amounts,
            detectedDatesOrCodes = datesAndCodes.take(5).toList(),
            engineLabel = "On-Device (Offline · Free)"
        )
    }

    private suspend fun callGemini(
        baseUrl: String,
        model: String,
        apiKey: String,
        transcript: String
    ): ThreadInsights = withContext(Dispatchers.IO) {
        val url = "$baseUrl/models/$model:generateContent?key=$apiKey"
        val payload = JSONObject().apply {
            put("contents", JSONArray().put(
                JSONObject().put("parts", JSONArray().put(
                    JSONObject().put("text", "$SYSTEM_PROMPT\n\n$transcript")
                ))
            ))
            put("generationConfig", JSONObject().put("responseMimeType", "application/json"))
        }
        val req = Request.Builder()
            .url(url)
            .post(payload.toString().toRequestBody(jsonType))
            .build()

        httpClient.newCall(req).execute().use { resp ->
            val raw = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) error("Gemini HTTP ${resp.code}")
            val text = JSONObject(raw)
                .getJSONArray("candidates")
                .getJSONObject(0)
                .getJSONObject("content")
                .getJSONArray("parts")
                .getJSONObject(0)
                .getString("text")
            parseInsightsJson(text, "Gemini ($model)")
        }
    }

    private suspend fun callOpenAiCompatible(
        baseUrl: String,
        model: String,
        apiKey: String,
        transcript: String,
        providerLabel: String
    ): ThreadInsights = withContext(Dispatchers.IO) {
        val payload = JSONObject().apply {
            put("model", model)
            put("messages", JSONArray()
                .put(JSONObject().put("role", "system").put("content", SYSTEM_PROMPT))
                .put(JSONObject().put("role", "user").put("content", transcript))
            )
            put("temperature", 0.2)
        }
        val builder = Request.Builder()
            .url("$baseUrl/chat/completions")
            .post(payload.toString().toRequestBody(jsonType))
        if (apiKey.isNotBlank()) {
            builder.header("Authorization", "Bearer $apiKey")
        }
        httpClient.newCall(builder.build()).execute().use { resp ->
            val raw = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) error("HTTP ${resp.code}")
            val text = JSONObject(raw)
                .getJSONArray("choices")
                .getJSONObject(0)
                .getJSONObject("message")
                .getString("content")
            parseInsightsJson(text, "$providerLabel ($model)")
        }
    }

    private suspend fun callAnthropic(
        baseUrl: String,
        model: String,
        apiKey: String,
        transcript: String
    ): ThreadInsights = withContext(Dispatchers.IO) {
        val payload = JSONObject().apply {
            put("model", model)
            put("max_tokens", 512)
            put("system", SYSTEM_PROMPT)
            put("messages", JSONArray().put(
                JSONObject().put("role", "user").put("content", transcript)
            ))
        }
        val req = Request.Builder()
            .url("$baseUrl/messages")
            .header("x-api-key", apiKey)
            .header("anthropic-version", "2023-06-01")
            .post(payload.toString().toRequestBody(jsonType))
            .build()

        httpClient.newCall(req).execute().use { resp ->
            val raw = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) error("Claude HTTP ${resp.code}")
            val text = JSONObject(raw)
                .getJSONArray("content")
                .getJSONObject(0)
                .getString("text")
            parseInsightsJson(text, "Claude ($model)")
        }
    }

    private fun parseInsightsJson(rawText: String, engineLabel: String): ThreadInsights {
        val cleaned = rawText.trim()
            .removePrefix("```json")
            .removePrefix("```")
            .removeSuffix("```")
            .trim()
        val json = JSONObject(cleaned)
        return ThreadInsights(
            summaryBullets = json.optJSONArray("summary").toStringList(),
            actionItems = json.optJSONArray("actions").toStringList(),
            detectedAmounts = json.optJSONArray("amounts").toStringList(),
            detectedDatesOrCodes = json.optJSONArray("dates_and_codes").toStringList(),
            engineLabel = engineLabel
        )
    }

    private fun buildTranscript(subject: String, messages: List<EmailMessage>): String = buildString {
        appendLine("Subject: $subject")
        messages.takeLast(10).forEach { msg ->
            appendLine("${msg.senderName} (${if (msg.isFromMe) "Me" else msg.senderEmail}): ${msg.bodyPlain.take(600)}")
        }
    }

    private fun JSONArray?.toStringList(): List<String> {
        if (this == null) return emptyList()
        return List(length()) { optString(it) }.filter { it.isNotBlank() }
    }

    companion object {
        private const val SYSTEM_PROMPT =
            """Analyze this email thread and return ONLY valid JSON with keys:
{"summary":["2-4 concise bullet points"],"actions":["concrete next steps"],"amounts":["any dollar/currency amounts"],"dates_and_codes":["booking dates, deadlines, or confirmation codes"]}"""

        private val AMOUNT_REGEX = Regex("""([$€£¥]\s?\d[\d,]*(\.\d{2})?|\b\d[\d,]*(\.\d{2})?\s?(USD|EUR|GBP)\b)""")
        private val DATE_REGEX = Regex(
            """\b((Jan|Feb|Mar|Apr|May|Jun|Jul|Aug|Sep|Oct|Nov|Dec)[a-z]*\s+\d{1,2}(,\s*\d{4})?|\d{1,2}/\d{1,2}/\d{2,4}|\b(Monday|Tuesday|Wednesday|Thursday|Friday|Saturday|Sunday|Tomorrow)\b(\s+at\s+\d{1,2}(:\d{2})?\s?(AM|PM)?)?)\b""",
            RegexOption.IGNORE_CASE
        )
        private val CONFIRMATION_REGEX = Regex("""(Confirmation|Order|Booking|Ref|Invoice)\s*(#|No\.?:?)?\s*[A-Z0-9-]{4,14}""", RegexOption.IGNORE_CASE)
        private val ACTION_VERBS = listOf(
            "please ", "can you", "could you", "let me know", "rsvp", "confirm", "due ",
            "deadline", "pay ", "review", "sign ", "reply", "send ", "schedule", "pick up"
        )
    }
}
