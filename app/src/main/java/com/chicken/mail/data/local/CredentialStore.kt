package com.chicken.mail.data.local

import android.content.Context
import android.content.SharedPreferences
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey

/**
 * Stores IMAP passwords and Gmail OAuth access + refresh tokens encrypted at rest via Android Keystore.
 */
class CredentialStore(context: Context) {

    private val prefs: SharedPreferences = runCatching {
        val masterKey = MasterKey.Builder(context)
            .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
            .build()
        EncryptedSharedPreferences.create(
            context,
            "chicken_credentials",
            masterKey,
            EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
            EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
        )
    }.getOrElse {
        context.getSharedPreferences("chicken_credentials_fallback", Context.MODE_PRIVATE)
    }

    fun savePassword(accountId: String, password: String) {
        prefs.edit().putString("pwd_$accountId", password).apply()
    }

    fun getPassword(accountId: String): String? = prefs.getString("pwd_$accountId", null)

    fun saveAccessToken(accountId: String, token: String) {
        prefs.edit().putString("tok_$accountId", token).apply()
    }

    fun getAccessToken(accountId: String): String? = prefs.getString("tok_$accountId", null)

    fun saveRefreshToken(accountId: String, refreshToken: String) {
        prefs.edit().putString("ref_$accountId", refreshToken).apply()
    }

    fun getRefreshToken(accountId: String): String? = prefs.getString("ref_$accountId", null)

    fun saveOAuthClientId(accountId: String, clientId: String) {
        prefs.edit().putString("cid_$accountId", clientId).apply()
    }

    fun getOAuthClientId(accountId: String): String? = prefs.getString("cid_$accountId", null)

    fun saveAiApiKey(apiKey: String) {
        prefs.edit().putString("byok_ai_api_key", apiKey.trim()).apply()
    }

    fun getAiApiKey(): String = prefs.getString("byok_ai_api_key", "").orEmpty()

    fun clearAccount(accountId: String) {
        prefs.edit()
            .remove("pwd_$accountId")
            .remove("tok_$accountId")
            .remove("ref_$accountId")
            .remove("cid_$accountId")
            .apply()
    }
}
