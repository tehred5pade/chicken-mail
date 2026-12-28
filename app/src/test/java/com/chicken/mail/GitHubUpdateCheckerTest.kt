package com.chicken.mail

import com.chicken.mail.data.remote.ImapSmtpClient
import com.chicken.mail.update.GitHubUpdateChecker
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class GitHubUpdateCheckerTest {

    @Test
    fun comparesSemanticVersionsAccurately() {
        assertTrue(GitHubUpdateChecker.isNewerVersion("v0.3.1", "0.3"))
        assertTrue(GitHubUpdateChecker.isNewerVersion("v0.10", "0.2"))
        assertTrue(GitHubUpdateChecker.isNewerVersion("1.0.0", "0.9.9"))
        assertTrue(GitHubUpdateChecker.isNewerVersion("0.3.1", "0.3.0"))

        assertFalse(GitHubUpdateChecker.isNewerVersion("v0.3.1", "0.3.1"))
        assertFalse(GitHubUpdateChecker.isNewerVersion("0.3", "0.3.1"))
        assertFalse(GitHubUpdateChecker.isNewerVersion("v0.2.9", "0.3"))
    }

    @Test
    fun normalizesVersionTagPrefixesAndSuffixes() {
        assertEquals("0.3.1", GitHubUpdateChecker.normalizeVersion("v0.3.1"))
        assertEquals("1.2.0", GitHubUpdateChecker.normalizeVersion("V1.2.0-beta1"))
    }

    @Test
    fun pinsApkDownloadsStrictlyToTrustedGitHubHttpsHosts() {
        assertTrue(
            GitHubUpdateChecker.isTrustedGitHubDownloadUrl(
                "https://github.com/tehred5pade/chicken-mail/raw/apk-releases/Chicken-v0.3.1.apk"
            )
        )
        assertTrue(
            GitHubUpdateChecker.isTrustedGitHubDownloadUrl(
                "https://objects.githubusercontent.com/github-production-release-asset/Chicken.apk"
            )
        )
        assertFalse(
            GitHubUpdateChecker.isTrustedGitHubDownloadUrl(
                "http://github.com/tehred5pade/chicken-mail/raw/apk-releases/Chicken-v0.3.1.apk"
            )
        )
        assertFalse(
            GitHubUpdateChecker.isTrustedGitHubDownloadUrl(
                "https://evil.example.com/Chicken-v0.3.1.apk"
            )
        )
    }

    @Test
    fun sanitizesMimeHeadersAgainstCrlfInjection() {
        val malicious = "Hello\r\nBcc: attacker@evil.com\nX-Injected: yes"
        val cleaned = ImapSmtpClient.sanitizeHeaderValue(malicious)
        assertFalse(cleaned.contains("\r"))
        assertFalse(cleaned.contains("\n"))
        assertEquals("Hello Bcc: attacker@evil.com X-Injected: yes", cleaned)
    }
}
