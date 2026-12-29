package com.chicken.mail

import com.chicken.mail.data.remote.ImapSmtpClient
import org.junit.Assert.assertEquals
import org.junit.Test

class SyncReliabilityTest {

    @Test
    fun resolveStableRemoteId_prefersTrimmedMessageIdAndMatchesAcrossHeaderOrMime() {
        val fromHeader = ImapSmtpClient.resolveStableRemoteId(
            headerMessageId = "  <abc123@mail.gmail.com> \r\n",
            mimeMessageId = null,
            uid = 42L,
            messageNumber = 10,
            timestamp = 1700000000L
        )
        val fromMime = ImapSmtpClient.resolveStableRemoteId(
            headerMessageId = null,
            mimeMessageId = "<abc123@mail.gmail.com>",
            uid = 42L,
            messageNumber = 9,
            timestamp = 0L
        )
        assertEquals("<abc123@mail.gmail.com>", fromHeader)
        assertEquals(fromHeader, fromMime)
    }

    @Test
    fun resolveStableRemoteId_usesPermanentUidWhenMessageIdMissing_immuneToSeqShift() {
        val beforeDelete = ImapSmtpClient.resolveStableRemoteId(
            headerMessageId = null,
            mimeMessageId = null,
            uid = 98765L,
            messageNumber = 50,
            timestamp = 0L
        )
        val afterOlderMessageDeleted = ImapSmtpClient.resolveStableRemoteId(
            headerMessageId = "   ",
            mimeMessageId = "",
            uid = 98765L,
            messageNumber = 49,
            timestamp = 999999L
        )
        assertEquals("uid_98765", beforeDelete)
        assertEquals(beforeDelete, afterOlderMessageDeleted)
    }

    @Test
    fun normalizeMessageId_stripsAngleBracketsAndWhitespace() {
        assertEquals(
            "msg-42@example.com",
            ImapSmtpClient.normalizeMessageId("  <msg-42@example.com>  ")
        )
        assertEquals(
            "msg-42@example.com",
            ImapSmtpClient.normalizeMessageId("msg-42@example.com")
        )
    }
}
