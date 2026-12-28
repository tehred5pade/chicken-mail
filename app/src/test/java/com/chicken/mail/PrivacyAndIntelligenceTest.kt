package com.chicken.mail

import com.chicken.mail.data.ai.ThreadIntelligenceEngine
import com.chicken.mail.data.model.EmailMessage
import com.chicken.mail.data.privacy.EmailPrivacySanitizer
import com.chicken.mail.data.privacy.OpenPgpHelper
import com.chicken.mail.data.privacy.UnsubscribeClient
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PrivacyAndIntelligenceTest {

    @Test
    fun stripsSpyPixelsTrackingParamsAndCollectsRemoteImages() {
        val html = """
            <p>Check out this article: https://example.com/news?id=42&utm_source=newsletter&fbclid=xyz123</p>
            <img src="https://list-manage.com/track/open?u=123" width="1" height="1" />
            <img src="https://cdn.example.com/photo.jpg?utm_campaign=fall" width="600" height="400" />
        """.trimIndent()

        val result = EmailPrivacySanitizer.sanitizeHtmlAndText(html, isHtml = true, stripTrackers = true)

        assertTrue(result.blockedTrackersCount >= 3) // 1 spy pixel + 2 URL params
        assertTrue(result.sanitizedText.contains("https://example.com/news?id=42"))
        assertFalse(result.sanitizedText.contains("utm_source"))
        assertFalse(result.sanitizedText.contains("fbclid"))
        assertEquals(listOf("https://cdn.example.com/photo.jpg"), result.blockedRemoteImageUrls)
    }

    @Test
    fun parsesRfc8058OneClickListUnsubscribeHeaders() {
        val info = UnsubscribeClient.parseHeaders(
            listUnsubscribeHeader = "<mailto:unsub@newsletter.io?subject=unsubscribe>, <https://newsletter.io/unsub/abc>",
            listUnsubscribePostHeader = "List-Unsubscribe=One-Click"
        )
        assertTrue(info.hasUnsubscribe)
        assertTrue(info.supportsOneClickPost)
        assertEquals("https://newsletter.io/unsub/abc", info.httpUrl)
        assertEquals("unsub@newsletter.io", info.mailtoAddress)
    }

    @Test
    fun detectsArmoredOpenPgpEncryptedAndSignedMessages() {
        val encrypted = "-----BEGIN PGP MESSAGE-----\nwcBMA12345\n-----END PGP MESSAGE-----"
        val encResult = OpenPgpHelper.inspectBody(encrypted)
        assertTrue(encResult.isEncrypted)
        assertFalse(encResult.isSigned)

        val signed = "-----BEGIN PGP SIGNED MESSAGE-----\nHello\n-----BEGIN PGP SIGNATURE-----\nabc\n-----END PGP SIGNATURE-----"
        val sigResult = OpenPgpHelper.inspectBody(signed)
        assertFalse(sigResult.isEncrypted)
        assertTrue(sigResult.isSigned)
    }

    @Test
    fun onDeviceExtractorFindsAmountsConfirmationsAndActionItems() {
        val engine = ThreadIntelligenceEngine()
        val msgs = listOf(
            EmailMessage(
                id = "m1",
                threadId = "t1",
                accountId = "a1",
                senderName = "Pacific Air",
                senderEmail = "air@example.com",
                recipientEmails = "me@example.com",
                subject = "Flight Confirmation",
                bodyPlain = "Your total invoice is \$249.50. Confirmation #CHKN88 for Friday at 8:00 AM. Please confirm your seat selection before departure?",
                timestamp = 1_700_000_000_000L
            )
        )
        val insights = engine.analyzeOnDevice("Flight Confirmation", msgs)
        assertTrue(insights.detectedAmounts.any { it.contains("249.50") })
        assertTrue(insights.detectedDatesOrCodes.any { it.contains("CHKN88") })
        assertTrue(insights.actionItems.isNotEmpty())
        assertTrue(insights.summaryBullets.isNotEmpty())
    }

    @Test
    fun decodesHtmlEntitiesProtocolRelativeAndDataImageUrlsWithoutBlockingCdnPhotos() {
        val html = """
            <div>
              <img
                alt="Signed CDN Photo"
                src="https://d3k81ch9hvuctc.cloudfront.net/company/abc/images/photo.jpg?sig=1&amp;size=large&amp;utm_source=email"
                width="600"
              />
              <img src="//cdn.example.org/banner.png?v=2&#38;w=800" />
              <img src="data:image/png;base64,iVBORw0KGgo=" />
              <img src="https://sendgrid.net/wf/open?upn=secret" />
            </div>
        """.trimIndent()

        val result = EmailPrivacySanitizer.sanitizeHtmlAndText(html, isHtml = true, stripTrackers = true)

        assertEquals(
            listOf(
                "https://d3k81ch9hvuctc.cloudfront.net/company/abc/images/photo.jpg?sig=1&size=large",
                "https://cdn.example.org/banner.png?v=2&w=800",
                "data:image/png;base64,iVBORw0KGgo="
            ),
            result.blockedRemoteImageUrls
        )
        assertTrue(result.blockedTrackersCount >= 1)
    }

    @Test
    fun originalViewHtmlSanitizerStripsScriptsAndTrackersWhilePreservingLayoutAndPhotos() {
        val rawHtml = """
            <html><body>
              <script>alert('xss')</script>
              <iframe src="https://evil.example/frame"></iframe>
              <table onclick="steal()">
                <tr><td>
                  <a href="javascript:alert(1)">Bad</a>
                  <img src="https://list-manage.com/track/open?u=9" width="1" height="1" />
                  <img src="//cdn.example.com/hero.jpg" width="600" />
                </td></tr>
              </table>
            </body></html>
        """.trimIndent()

        val safeHtml = EmailPrivacySanitizer.sanitizeHtmlForOriginalView(rawHtml, stripTrackers = true)

        assertFalse(safeHtml.contains("<script", ignoreCase = true))
        assertFalse(safeHtml.contains("<iframe", ignoreCase = true))
        assertFalse(safeHtml.contains("onclick=", ignoreCase = true))
        assertFalse(safeHtml.contains("javascript:", ignoreCase = true))
        assertFalse(safeHtml.contains("list-manage.com/track/open"))
        assertTrue(safeHtml.contains("<table"))
        assertTrue(safeHtml.contains("https://cdn.example.com/hero.jpg"))
    }
}
