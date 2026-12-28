package com.chicken.mail.data.privacy

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri

data class PgpInspection(
    val isEncrypted: Boolean,
    val isSigned: Boolean,
    val armoredBlock: String?
)

/**
 * OpenPGP detection and OpenKeychain integration for end-to-end encrypted email messaging.
 */
object OpenPgpHelper {

    const val OPENKEYCHAIN_PACKAGE = "org.sufficientlysecure.keychain"

    private const val PGP_MSG_BEGIN = "-----BEGIN PGP MESSAGE-----"
    private const val PGP_MSG_END = "-----END PGP MESSAGE-----"
    private const val PGP_SIGNED_BEGIN = "-----BEGIN PGP SIGNED MESSAGE-----"
    private const val PGP_SIG_END = "-----END PGP SIGNATURE-----"

    fun inspectBody(body: String): PgpInspection {
        val encStart = body.indexOf(PGP_MSG_BEGIN)
        val encEnd = body.indexOf(PGP_MSG_END)
        if (encStart >= 0 && encEnd > encStart) {
            val block = body.substring(encStart, encEnd + PGP_MSG_END.length)
            return PgpInspection(isEncrypted = true, isSigned = false, armoredBlock = block)
        }

        val sigStart = body.indexOf(PGP_SIGNED_BEGIN)
        val sigEnd = body.indexOf(PGP_SIG_END)
        if (sigStart >= 0 && sigEnd > sigStart) {
            val block = body.substring(sigStart, sigEnd + PGP_SIG_END.length)
            return PgpInspection(isEncrypted = false, isSigned = true, armoredBlock = block)
        }

        return PgpInspection(isEncrypted = false, isSigned = false, armoredBlock = null)
    }

    fun isOpenKeychainInstalled(context: Context): Boolean {
        return runCatching {
            context.packageManager.getPackageInfo(OPENKEYCHAIN_PACKAGE, PackageManager.GET_ACTIVITIES)
            true
        }.getOrDefault(false)
    }

    fun buildDecryptIntent(armoredText: String): Intent = Intent().apply {
        action = "org.sufficientlysecure.keychain.action.DECRYPT_DATA"
        setPackage(OPENKEYCHAIN_PACKAGE)
        type = "text/plain"
        putExtra(Intent.EXTRA_TEXT, armoredText)
    }

    fun buildEncryptIntent(plainText: String, recipientEmail: String): Intent = Intent().apply {
        action = "org.sufficientlysecure.keychain.action.ENCRYPT_TEXT"
        setPackage(OPENKEYCHAIN_PACKAGE)
        type = "text/plain"
        putExtra(Intent.EXTRA_TEXT, plainText)
        putExtra("org.sufficientlysecure.keychain.EXTRA_USER_IDS", arrayOf(recipientEmail))
    }

    fun buildInstallOpenKeychainIntent(): Intent = Intent(
        Intent.ACTION_VIEW,
        Uri.parse("https://www.openkeychain.org/")
    )
}
