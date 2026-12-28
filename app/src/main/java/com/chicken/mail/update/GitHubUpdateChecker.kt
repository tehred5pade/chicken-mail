package com.chicken.mail.update

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit

data class ReleaseInfo(
    val tagName: String,
    val versionName: String,
    val title: String,
    val releaseNotes: String,
    val releasePageUrl: String,
    val apkDownloadUrl: String,
    val apkFileName: String
)

/**
 * Checks GitHub Releases API (`tehred5pade/chicken-mail`) for newer versions of Chicken.
 * Works with both official GitHub Release assets and direct `.apk` links in release notes.
 */
class GitHubUpdateChecker(
    private val repoOwner: String = DEFAULT_OWNER,
    private val repoName: String = DEFAULT_REPO,
    private val httpClient: OkHttpClient = com.chicken.mail.data.remote.SharedHttpClient.instance
) {

    suspend fun checkForUpdate(currentVersion: String): Result<ReleaseInfo?> = withContext(Dispatchers.IO) {
        runCatching {
            val url = "https://api.github.com/repos/$repoOwner/$repoName/releases/latest"
            val req = Request.Builder()
                .url(url)
                .header("Accept", "application/vnd.github+json")
                .header("User-Agent", "Chicken-Android/$currentVersion")
                .get()
                .build()

            httpClient.newCall(req).execute().use { resp ->
                if (resp.code == 404) return@runCatching null
                if (!resp.isSuccessful) error("GitHub API returned HTTP ${resp.code}")
                val json = JSONObject(resp.body?.string().orEmpty())
                val release = parseReleaseJson(json, repoOwner, repoName)
                if (isNewerVersion(release.versionName, currentVersion)) release else null
            }
        }
    }

    companion object {
        const val DEFAULT_OWNER = "tehred5pade"
        const val DEFAULT_REPO = "chicken-mail"

        private val APK_URL_IN_BODY_REGEX = Regex(
            """https://[^\s)\]"']+\.apk""",
            RegexOption.IGNORE_CASE
        )

        fun parseReleaseJson(
            json: JSONObject,
            owner: String = DEFAULT_OWNER,
            repo: String = DEFAULT_REPO
        ): ReleaseInfo {
            val tag = json.optString("tag_name").trim()
            val normalizedVersion = normalizeVersion(tag)
            val title = json.optString("name").ifBlank { "Chicken $tag" }
            val body = json.optString("body").trim()
            val htmlUrl = json.optString("html_url")
                .ifBlank { "https://github.com/$owner/$repo/releases/tag/$tag" }

            // 1. Prefer an attached GitHub Release .apk asset if present
            val assets = json.optJSONArray("assets") ?: JSONArray()
            var assetUrl = ""
            var assetName = ""
            for (i in 0 until assets.length()) {
                val a = assets.getJSONObject(i)
                val name = a.optString("name")
                if (name.endsWith(".apk", ignoreCase = true)) {
                    assetUrl = a.optString("browser_download_url")
                    assetName = name
                    break
                }
            }

            // 2. Otherwise extract direct .apk link from release notes ONLY if hosted on GitHub, or derive apk-releases URL
            val bodyCandidate = APK_URL_IN_BODY_REGEX.find(body)?.value
                ?.takeIf { isTrustedGitHubDownloadUrl(it) }
            val resolvedUrl = when {
                assetUrl.isNotBlank() && isTrustedGitHubDownloadUrl(assetUrl) -> assetUrl
                bodyCandidate != null -> bodyCandidate
                else -> "https://github.com/$owner/$repo/raw/apk-releases/Chicken-$tag.apk"
            }

            val resolvedName = assetName.ifBlank {
                resolvedUrl.substringAfterLast("/").takeIf { it.endsWith(".apk", ignoreCase = true) }
                    ?: "Chicken-$tag.apk"
            }

            return ReleaseInfo(
                tagName = tag,
                versionName = normalizedVersion,
                title = title,
                releaseNotes = body,
                releasePageUrl = htmlUrl,
                apkDownloadUrl = resolvedUrl,
                apkFileName = resolvedName
            )
        }

        fun isTrustedGitHubDownloadUrl(rawUrl: String): Boolean {
            return runCatching {
                val uri = java.net.URI(rawUrl)
                val host = uri.host?.lowercase() ?: return false
                uri.scheme.equals("https", ignoreCase = true) && (
                    host == "github.com" ||
                        host == "objects.githubusercontent.com" ||
                        host == "release-assets.githubusercontent.com"
                    )
            }.getOrDefault(false)
        }

        fun normalizeVersion(raw: String): String =
            raw.trim().removePrefix("v").removePrefix("V").substringBefore("-")

        /**
         * Compares dotted numeric versions (e.g. "0.3" > "0.2", "0.10" > "0.2", "1.0.0" > "0.9.9").
         */
        fun isNewerVersion(candidateRaw: String, currentRaw: String): Boolean {
            val candidateParts = normalizeVersion(candidateRaw)
                .split(".")
                .mapNotNull { it.toIntOrNull() }
            val currentParts = normalizeVersion(currentRaw)
                .split(".")
                .mapNotNull { it.toIntOrNull() }

            if (candidateParts.isEmpty()) return false
            val maxLen = maxOf(candidateParts.size, currentParts.size)
            for (i in 0 until maxLen) {
                val cand = candidateParts.getOrElse(i) { 0 }
                val curr = currentParts.getOrElse(i) { 0 }
                if (cand != curr) return cand > curr
            }
            return false
        }
    }
}
