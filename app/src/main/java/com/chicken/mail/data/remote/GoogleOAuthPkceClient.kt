package com.chicken.mail.data.remote

import android.net.Uri
import android.util.Base64
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.FormBody
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.concurrent.TimeUnit

data class PkceSession(
    val clientId: String,
    val redirectUri: String,
    val codeVerifier: String,
    val state: String,
    val authorizationUrl: Uri
)

data class OAuthTokenResponse(
    val accessToken: String,
    val refreshToken: String?,
    val expiresInSeconds: Long
)

/**
 * Thunderbird-style OAuth 2.0 Authorization Code + PKCE (RFC 7636 / RFC 8252) client for Gmail.
 * Works on every Android device via Chrome Custom Tabs / browser without Play Services DEVELOPER_ERROR,
 * and issues real long-lived refresh_tokens for seamless background sync.
 */
class GoogleOAuthPkceClient(
    private val httpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .build()
) {

    fun createPkceSession(clientId: String): PkceSession {
        val cleanClientId = clientId.trim()
        val redirectUri = redirectUriForClientId(cleanClientId)
        val verifier = generateCodeVerifier()
        val challenge = computeS256Challenge(verifier)
        val state = generateRandomUrlSafe(24)

        val authUri = Uri.parse(AUTH_ENDPOINT).buildUpon()
            .appendQueryParameter("client_id", cleanClientId)
            .appendQueryParameter("redirect_uri", redirectUri)
            .appendQueryParameter("response_type", "code")
            .appendQueryParameter("scope", SCOPES)
            .appendQueryParameter("code_challenge", challenge)
            .appendQueryParameter("code_challenge_method", "S256")
            .appendQueryParameter("access_type", "offline")
            .appendQueryParameter("prompt", "select_account consent")
            .appendQueryParameter("state", state)
            .build()

        return PkceSession(
            clientId = cleanClientId,
            redirectUri = redirectUri,
            codeVerifier = verifier,
            state = state,
            authorizationUrl = authUri
        )
    }

    suspend fun exchangeCodeForTokens(
        session: PkceSession,
        authorizationCode: String
    ): Result<OAuthTokenResponse> = withContext(Dispatchers.IO) {
        runCatching {
            val form = FormBody.Builder()
                .add("grant_type", "authorization_code")
                .add("code", authorizationCode)
                .add("client_id", session.clientId)
                .add("redirect_uri", session.redirectUri)
                .add("code_verifier", session.codeVerifier)
                .build()

            val req = Request.Builder()
                .url(TOKEN_ENDPOINT)
                .post(form)
                .build()

            httpClient.newCall(req).execute().use { resp ->
                val body = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) {
                    val errDetail = runCatching {
                        val j = JSONObject(body)
                        "${j.optString("error")}: ${j.optString("error_description")}"
                    }.getOrDefault("HTTP ${resp.code}")
                    error("Token exchange failed ($errDetail)")
                }
                val json = JSONObject(body)
                val accessToken = json.optString("access_token")
                if (accessToken.isBlank()) error("Google token endpoint did not return an access_token")
                OAuthTokenResponse(
                    accessToken = accessToken,
                    refreshToken = json.optString("refresh_token").takeIf { it.isNotBlank() },
                    expiresInSeconds = json.optLong("expires_in", 3600L)
                )
            }
        }
    }

    suspend fun refreshAccessToken(
        clientId: String,
        refreshToken: String
    ): Result<OAuthTokenResponse> = withContext(Dispatchers.IO) {
        runCatching {
            val form = FormBody.Builder()
                .add("grant_type", "refresh_token")
                .add("client_id", clientId)
                .add("refresh_token", refreshToken)
                .build()

            val req = Request.Builder()
                .url(TOKEN_ENDPOINT)
                .post(form)
                .build()

            httpClient.newCall(req).execute().use { resp ->
                val body = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) {
                    error("OAuth refresh failed (${resp.code})")
                }
                val json = JSONObject(body)
                val accessToken = json.optString("access_token")
                if (accessToken.isBlank()) error("Missing access_token in refresh response")
                OAuthTokenResponse(
                    accessToken = accessToken,
                    refreshToken = json.optString("refresh_token").takeIf { it.isNotBlank() } ?: refreshToken,
                    expiresInSeconds = json.optLong("expires_in", 3600L)
                )
            }
        }
    }

    companion object {
        private const val AUTH_ENDPOINT = "https://accounts.google.com/o/oauth2/v2/auth"
        private const val TOKEN_ENDPOINT = "https://oauth2.googleapis.com/token"
        private const val SCOPES =
            "https://www.googleapis.com/auth/gmail.modify https://www.googleapis.com/auth/gmail.send email profile"

        fun redirectUriForClientId(clientId: String): String {
            val clean = clientId.trim()
            return if (clean.endsWith(".apps.googleusercontent.com")) {
                val prefix = clean.removeSuffix(".apps.googleusercontent.com")
                "com.googleusercontent.apps.$prefix:/oauth2redirect"
            } else {
                "com.chicken.mail:/oauth2redirect"
            }
        }

        fun generateCodeVerifier(): String = generateRandomUrlSafe(64)

        fun computeS256Challenge(verifier: String): String {
            val digest = MessageDigest.getInstance("SHA-256")
                .digest(verifier.toByteArray(Charsets.US_ASCII))
            return encodeBase64Url(digest)
        }

        private fun generateRandomUrlSafe(byteCount: Int): String {
            val bytes = ByteArray(byteCount)
            SecureRandom().nextBytes(bytes)
            return encodeBase64Url(bytes)
        }

        private fun encodeBase64Url(bytes: ByteArray): String {
            return runCatching {
                Base64.encodeToString(bytes, Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING)
            }.getOrElse {
                // Pure-JVM fallback for local JUnit tests outside Android runtime
                java.util.Base64.getUrlEncoder().withoutPadding().encodeToString(bytes)
            }
        }
    }
}
