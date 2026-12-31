package com.chicken.mail

import com.chicken.mail.data.local.SettingsRepository
import com.chicken.mail.data.model.NotificationQuickAction
import com.chicken.mail.data.model.RefreshInterval
import com.chicken.mail.data.model.UiStyle
import com.chicken.mail.data.remote.GoogleOAuthPkceClient
import com.chicken.mail.data.remote.ImapSmtpClient
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class NotificationSettingsTest {

    @Test
    fun notificationActionsCapAtThreeAndPreserveUserOrder() {
        val parsed = NotificationQuickAction.fromSerialized("FLAG,DELETE,REPLY,ARCHIVE,MARK_READ")
        assertEquals(
            listOf(
                NotificationQuickAction.FLAG,
                NotificationQuickAction.DELETE,
                NotificationQuickAction.REPLY
            ),
            parsed
        )
    }

    @Test
    fun quickResponsesRoundTripCleanly() {
        val custom = listOf("Be right there!", "Flagged for tomorrow", "Thanks 🙏")
        val encoded = SettingsRepository.serializeQuickResponses(custom)
        assertEquals(custom, SettingsRepository.deserializeQuickResponses(encoded))
    }

    @Test
    fun refreshIntervalDefaultsToInstantPushWhenUnknown() {
        assertEquals(RefreshInterval.INSTANT_PUSH, RefreshInterval.fromName("UNKNOWN"))
        assertEquals(RefreshInterval.EVERY_30_MIN, RefreshInterval.fromName("EVERY_30_MIN"))
        assertTrue(RefreshInterval.INSTANT_PUSH.isPush)
    }

    @Test
    fun uiStyleDefaultsToIosMailAndParsesThunderbird() {
        assertEquals(UiStyle.IOS_MAIL, UiStyle.fromName(null))
        assertEquals(UiStyle.IOS_MAIL, UiStyle.fromName("UNKNOWN_STYLE"))
        assertEquals(UiStyle.IOS_MAIL, UiStyle.fromName("IOS_MAIL"))
        assertEquals(UiStyle.THUNDERBIRD, UiStyle.fromName("THUNDERBIRD"))
    }

    @Test
    fun pkceRedirectUriAndChallengeFollowGoogleAndroidSpec() {
        val uri = GoogleOAuthPkceClient.redirectUriForClientId("123456-abcxyz.apps.googleusercontent.com")
        assertEquals("com.googleusercontent.apps.123456-abcxyz:/oauth2redirect", uri)

        val verifier = GoogleOAuthPkceClient.generateCodeVerifier()
        val challenge = GoogleOAuthPkceClient.computeS256Challenge(verifier)
        assertTrue(verifier.length >= 43)
        assertTrue(challenge.isNotBlank())
        assertNotEquals(verifier, challenge)
    }

    @Test
    fun appPasswordNormalizationStripsSpacesForKnownProviders() {
        assertEquals(
            "abcdefghijklmnop",
            ImapSmtpClient.normalizePassword("abcd efgh ijkl mnop", "imap.gmail.com")
        )
        assertEquals(
            "my pass phrase",
            ImapSmtpClient.normalizePassword("  my pass phrase  ", "mail.customdomain.org")
        )
    }
}
