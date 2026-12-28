package com.chicken.mail.update

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream
import java.util.concurrent.TimeUnit

data class DownloadProgress(
    val bytesRead: Long,
    val totalBytes: Long
) {
    val fraction: Float
        get() = if (totalBytes > 0L) (bytesRead.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f) else -1f
}

/**
 * Downloads the latest Chicken APK directly into app cache and launches Android's native
 * package installer via FileProvider.
 */
class ApkUpdateInstaller(
    private val context: Context,
    private val httpClient: OkHttpClient = com.chicken.mail.data.remote.SharedHttpClient.instance
) {

    fun canRequestPackageInstalls(): Boolean = context.packageManager.canRequestPackageInstalls()

    fun buildUnknownSourcesSettingsIntent(): Intent = Intent(
        Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
        Uri.parse("package:${context.packageName}")
    ).apply {
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }

    suspend fun downloadApk(
        release: ReleaseInfo,
        onProgress: (DownloadProgress) -> Unit
    ): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            if (!GitHubUpdateChecker.isTrustedGitHubDownloadUrl(release.apkDownloadUrl)) {
                error("Blocked untrusted APK download host")
            }
            val updatesDir = File(context.cacheDir, "updates").apply { mkdirs() }
            // Clean up older cached APKs
            updatesDir.listFiles()?.forEach { it.delete() }

            val safeFileName = release.apkFileName
                .substringAfterLast('/')
                .substringAfterLast('\\')
                .ifBlank { "Chicken-${release.tagName}.apk" }
            val targetFile = File(updatesDir, safeFileName)
            val req = Request.Builder()
                .url(release.apkDownloadUrl)
                .header("User-Agent", "Chicken-Android-Updater")
                .get()
                .build()

            httpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) error("Download failed (HTTP ${resp.code})")
                val body = resp.body ?: error("Empty APK response")
                val total = body.contentLength()
                var downloaded = 0L
                val buffer = ByteArray(16 * 1024)

                body.byteStream().use { input ->
                    FileOutputStream(targetFile).use { output ->
                        while (true) {
                            val read = input.read(buffer)
                            if (read == -1) break
                            output.write(buffer, 0, read)
                            downloaded += read
                            onProgress(DownloadProgress(downloaded, total))
                        }
                    }
                }
            }

            if (targetFile.length() < 100_000L) {
                targetFile.delete()
                error("Downloaded file is not a valid APK")
            }
            targetFile
        }
    }

    fun buildInstallIntent(apkFile: File): Intent {
        val contentUri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            apkFile
        )
        return Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(contentUri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
    }
}
