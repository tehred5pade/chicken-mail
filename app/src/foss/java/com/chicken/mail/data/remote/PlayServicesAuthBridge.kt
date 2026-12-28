package com.chicken.mail.data.remote

import android.content.Context
import androidx.activity.ComponentActivity

/**
 * Pure FOSS implementation for F-Droid builds: contains zero proprietary Google Play Services code.
 * Gmail works via standard IMAPS/SMTPS App Password or Thunderbird-style browser OAuth 2.0 PKCE.
 */
object PlayServicesAuthBridge {

    suspend fun refreshAccessTokenSilently(context: Context, accountEmail: String): String? = null

    fun createController(
        activity: ComponentActivity,
        onAuthorizingChange: (Boolean) -> Unit,
        onError: (String?) -> Unit,
        onAuthorized: (accessToken: String, fallbackEmail: String?) -> Unit
    ): PlayAuthController = object : PlayAuthController {
        override fun launch() {
            onAuthorizingChange(false)
            onError(
                "This F-Droid FOSS build does not include proprietary Google Play Services. " +
                    "Use Gmail (App Password) on the previous screen—it works with zero Google setup."
            )
        }
    }
}

interface PlayAuthController {
    fun launch()
}
