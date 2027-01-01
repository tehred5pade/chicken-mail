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

    @Test
    fun stripsOutlookMsoCommentsPreheaderSpacersAndBlankSpaceLines() {
        val html = """
            <html>
            <head>
                <title>Beckley Market Update</title>
                <!--[if gte mso 9]>
                <xml><o:OfficeDocumentSettings><o:PixelsPerInch>96</o:PixelsPerInch></o:OfficeDocumentSettings></xml>
                <![endif]-->
            </head>
            <body>
                <div>&#847;&zwnj;&nbsp;&#847;&zwnj;&nbsp;&#8199;&#x200c;   </div>
                <div>   </div>
                <div>   </div>
                <h1>Beckley Weekender</h1>
                <p>Stay up to date on listings, open houses, and trends.</p>
            </body>
            </html>
        """.trimIndent()

        val cleaned = EmailTextCleaner.stripHtml(html)
        assertTrue("Should not leak Outlook PixelsPerInch 96", !cleaned.contains("96"))
        assertTrue("Should not contain 3+ consecutive newlines", !cleaned.contains("\n\n\n"))
        assertEquals(
            "Beckley Weekender\n\nStay up to date on listings, open houses, and trends.",
            cleaned
        )
    }

    @Test
    fun formatsNotificationPreviewWithoutHugeBlankSpaces() {
        val messy = "Beckley Weekender\n   \n\u034F\u200C\u00A0\n\n\n\nStay up to date on listings.\n\nNew Homes"
        val preview = EmailTextCleaner.formatForNotification(messy, fallback = "Beckley Market Update")
        assertEquals("Beckley Weekender Stay up to date on listings. New Homes", preview)

        val onlyInvisible = "\u034F\u200B\u200C\u00A0 \n   \n"
        assertEquals(
            "Beckley Market Update",
            EmailTextCleaner.formatForNotification(onlyInvisible, fallback = "Beckley Market Update")
        )
    }
}
