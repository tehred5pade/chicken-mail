package com.chicken.mail

import com.chicken.mail.data.remote.EmailTextCleaner
import com.chicken.mail.data.remote.ImapSmtpClient
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class EmailTextCleanerTest {

    @Test
    fun stripsQuotedOnWroteHistoryIntoExpandableSection() {
        val raw = """
            Sounds good, see you at 7:15!

            On Fri, Dec 27, 2026 at 4:00 PM Maya Lin <maya@gmail.com> wrote:
            > Are we still on for ramen tonight?
            > Let me know!
        """.trimIndent()

        val result = EmailTextCleaner.cleanForChat(raw, isHtml = false)
        assertEquals("Sounds good, see you at 7:15!", result.chatBody)
        assertTrue(result.quotedSection.contains("Maya Lin"))
        assertTrue(result.quotedSection.contains("Are we still on for ramen"))
    }

    @Test
    fun stripsHtmlAndSignaturesForChatBubbles() {
        val html = "<p>Hey Alex!</p><p>The silkie chicks are ready.</p><div>--</div><div>Sent from my iPhone</div>"
        val result = EmailTextCleaner.cleanForChat(html, isHtml = true)
        assertEquals("Hey Alex!\n\nThe silkie chicks are ready.", result.chatBody)
        assertTrue(result.quotedSection.contains("Sent from my iPhone"))
    }

    @Test
    fun normalizesReplyAndForwardPrefixesForThreadGrouping() {
        assertEquals("friday ramen", ImapSmtpClient.normalizeSubjectKey("Re: RE: Fwd: Friday Ramen"))
        assertEquals("no_subject", ImapSmtpClient.normalizeSubjectKey("   "))
    }
}
