package com.chicken.mail.data.remote

import android.accounts.Account
import android.accounts.AccountManager
import android.app.Activity
import android.content.Context
import androidx.activity.ComponentActivity
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import com.google.android.gms.auth.api.identity.AuthorizationRequest
import com.google.android.gms.auth.api.identity.AuthorizationResult
import com.google.android.gms.auth.api.identity.Identity
import com.google.android.gms.common.api.ApiException
import com.google.android.gms.common.api.Scope
import kotlinx.coroutines.tasks.await

/**
 * Optional Google Play Services Identity AuthorizationClient bridge, compiled ONLY into the
 * `github` flavor so the `foss` (F-Droid) flavor remains 100% free of proprietary GMS libraries.
 */
object PlayServicesAuthBridge {

    private val GMAIL_SCOPES: List<Scope> = listOf(
        Scope("https://www.googleapis.com/auth/gmail.modify"),
        Scope("https://www.googleapis.com/auth/gmail.send")
    )

    private fun buildAuthorizationRequest(accountEmail: String? = null): AuthorizationRequest {
        val builder = AuthorizationRequest.builder()
            .setRequestedScopes(GMAIL_SCOPES)
        if (!accountEmail.isNullOrBlank()) {
            builder.setAccount(Account(accountEmail, "com.google"))
        }
        return builder.build()
    }

    suspend fun refreshAccessTokenSilently(context: Context, accountEmail: String): String? {
        return runCatching {
            val request = buildAuthorizationRequest(accountEmail)
            val result = Identity.getAuthorizationClient(context).authorize(request).await()
            if (!result.hasResolution()) result.accessToken else null
        }.getOrNull()
    }

    fun createController(
        activity: ComponentActivity,
        onAuthorizingChange: (Boolean) -> Unit,
        onError: (String?) -> Unit,
        onAuthorized: (accessToken: String, fallbackEmail: String?) -> Unit
    ): PlayAuthController {
        return object : PlayAuthController {
            private var pendingAccountEmail: String? = null

            private val accountPickerLauncher = activity.registerForActivityResult(
                ActivityResultContracts.StartActivityForResult()
            ) { result ->
                if (result.resultCode == Activity.RESULT_OK) {
                    val chosen = result.data?.getStringExtra(AccountManager.KEY_ACCOUNT_NAME)
                    pendingAccountEmail = chosen
                    authorize(chosen)
                } else {
                    onAuthorizingChange(false)
                }
            }

            private val resolutionLauncher = activity.registerForActivityResult(
                ActivityResultContracts.StartIntentSenderForResult()
            ) { result ->
                if (result.resultCode != Activity.RESULT_OK || result.data == null) {
                    onAuthorizingChange(false)
                    return@registerForActivityResult
                }
                try {
                    val authResult = Identity.getAuthorizationClient(activity)
                        .getAuthorizationResultFromIntent(result.data)
                    complete(authResult)
                } catch (e: ApiException) {
                    handleFailure(e)
                }
            }

            override fun launch() {
                onAuthorizingChange(true)
                val pickerIntent = AccountManager.newChooseAccountIntent(
                    null, null, arrayOf("com.google"), null, null, null, null
                )
                runCatching {
                    accountPickerLauncher.launch(pickerIntent)
                }.onFailure {
                    pendingAccountEmail = null
                    authorize(null)
                }
            }

            private fun authorize(accountEmail: String?) {
                val request = buildAuthorizationRequest(accountEmail)
                Identity.getAuthorizationClient(activity)
                    .authorize(request)
                    .addOnSuccessListener { authResult ->
                        if (authResult.hasResolution()) {
                            val intentSender = authResult.pendingIntent?.intentSender
                            if (intentSender != null) {
                                resolutionLauncher.launch(
                                    IntentSenderRequest.Builder(intentSender).build()
                                )
                            } else {
                                onAuthorizingChange(false)
                                onError("Google authorization required consent, but no prompt was returned.")
                            }
                        } else {
                            complete(authResult)
                        }
                    }
                    .addOnFailureListener { exc -> handleFailure(exc) }
            }

            private fun complete(authResult: AuthorizationResult) {
                val token = authResult.accessToken
                if (token.isNullOrBlank()) {
                    onAuthorizingChange(false)
                    onError("Google did not return an OAuth access token. Ensure the Gmail API is enabled and your account is listed as a Test User.")
                    return
                }
                onAuthorized(token, pendingAccountEmail)
            }

            private fun handleFailure(exc: Exception) {
                val statusCode = (exc as? ApiException)?.statusCode
                val detail = when (statusCode) {
                    10 -> "No Google Cloud OAuth 2.0 Android Client ID is baked into this APK yet (code 10). Use Gmail (App Password) or bake an Android OAuth Client ID."
                    16 -> null
                    else -> "Google authorization failed${statusCode?.let { " (code $it)" } ?: ""}: ${exc.localizedMessage ?: "Unknown error"}"
                }
                onAuthorizingChange(false)
                onError(detail)
            }
        }
    }
}

interface PlayAuthController {
    fun launch()
}
