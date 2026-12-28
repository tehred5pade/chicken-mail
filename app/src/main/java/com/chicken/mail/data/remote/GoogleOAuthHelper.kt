package com.chicken.mail.data.remote

import android.accounts.Account
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import com.google.android.gms.auth.api.identity.AuthorizationRequest
import com.google.android.gms.auth.api.identity.Identity
import com.google.android.gms.common.api.Scope
import kotlinx.coroutines.tasks.await
import java.security.MessageDigest

/**
 * Modern Google Identity Services (AuthorizationClient) helper supporting multiple Gmail accounts,
 * background silent token refresh, and dynamic runtime APK SHA-1 inspection.
 */
object GoogleOAuthHelper {

    val GMAIL_SCOPES: List<Scope> = listOf(
        Scope("https://www.googleapis.com/auth/gmail.modify"),
        Scope("https://www.googleapis.com/auth/gmail.send")
    )

    fun buildAuthorizationRequest(accountEmail: String? = null): AuthorizationRequest {
        val builder = AuthorizationRequest.builder()
            .setRequestedScopes(GMAIL_SCOPES)
        if (!accountEmail.isNullOrBlank()) {
            builder.setAccount(Account(accountEmail, "com.google"))
        }
        return builder.build()
    }

    /**
     * Silently requests a fresh Gmail OAuth2 access token for an already-authorized Google account
     * when the cached 1-hour token expires (HTTP 401). Returns null if user interaction is required.
     */
    suspend fun refreshAccessTokenSilently(context: Context, accountEmail: String): String? {
        return runCatching {
            val request = buildAuthorizationRequest(accountEmail)
            val result = Identity.getAuthorizationClient(context).authorize(request).await()
            if (!result.hasResolution()) {
                result.accessToken
            } else {
                null
            }
        }.getOrNull()
    }

    /**
     * Computes the colon-separated SHA-1 fingerprint of the currently installed APK signing key
     * so users can copy the exact value needed in Google Cloud Console.
     */
    @Suppress("DEPRECATION")
    fun getSigningCertSha1(context: Context): String {
        return runCatching {
            val signatures = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                val info = context.packageManager.getPackageInfo(
                    context.packageName,
                    PackageManager.GET_SIGNING_CERTIFICATES
                )
                val signingInfo = info.signingInfo ?: return@runCatching "Unavailable"
                if (signingInfo.hasMultipleSigners()) {
                    signingInfo.apkContentsSigners
                } else {
                    signingInfo.signingCertificateHistory
                }
            } else {
                val info = context.packageManager.getPackageInfo(
                    context.packageName,
                    PackageManager.GET_SIGNATURES
                )
                info.signatures
            }
            val certBytes = signatures?.firstOrNull()?.toByteArray() ?: return@runCatching "Unavailable"
            val digest = MessageDigest.getInstance("SHA-1").digest(certBytes)
            digest.joinToString(":") { "%02X".format(it) }
        }.getOrElse { "Unavailable" }
    }
}
