package com.chicken.mail

import com.chicken.mail.update.GitHubUpdateChecker
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class GitHubUpdateCheckerTest {

    @Test
    fun comparesSemanticVersionsAccurately() {
        assertTrue(GitHubUpdateChecker.isNewerVersion("v0.3", "0.2"))
        assertTrue(GitHubUpdateChecker.isNewerVersion("v0.10", "0.2"))
        assertTrue(GitHubUpdateChecker.isNewerVersion("1.0.0", "0.9.9"))
        assertTrue(GitHubUpdateChecker.isNewerVersion("0.3.1", "0.3"))

        assertFalse(GitHubUpdateChecker.isNewerVersion("v0.3", "0.3"))
        assertFalse(GitHubUpdateChecker.isNewerVersion("0.2", "0.3"))
        assertFalse(GitHubUpdateChecker.isNewerVersion("v0.2.9", "0.3"))
    }

    @Test
    fun normalizesVersionTagPrefixesAndSuffixes() {
        assertEquals("0.3", GitHubUpdateChecker.normalizeVersion("v0.3"))
        assertEquals("1.2.0", GitHubUpdateChecker.normalizeVersion("V1.2.0-beta1"))
    }
}
