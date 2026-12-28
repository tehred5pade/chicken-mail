package com.chicken.mail.data.remote

import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import java.security.MessageDigest

/**
 * Helper for runtime APK signing certificate inspection and optional flavor-specific
 * silent OAuth token refresh (no-op in pure FOSS F-Droid builds).
 */
object GoogleOAuthHelper {

    suspend fun refreshAccessTokenSilently(context: Context, accountEmail: String): String? =
        PlayServicesAuthBridge.refreshAccessTokenSilently(context, accountEmail)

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
