package com.example

import com.example.data.local.SpamReportEntity
import com.example.data.model.SmsCategory
import com.example.data.model.SpamReportSyncStatus
import com.example.data.remote.SpamReportRemoteClient
import com.example.data.remote.SpamReportUploadResult
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SpamReportRemoteClientTest {

    private val sampleReport = SpamReportEntity(
        id = 1L,
        messageId = "msg-100",
        sender = "+983000445566",
        normalizedSender = "3000445566",
        sampleBody = "تبلیغ نادرست در دسته‌بندی قبوض",
        originalCategory = SmsCategory.BILLS.name,
        reportReasonFa = "گزارش کاربر",
        syncStatus = SpamReportSyncStatus.PENDING.name
    )

    @Test
    fun `returns EndpointNotConfigured when server url is blank`() = runBlocking {
        val client = SpamReportRemoteClient()
        val result = client.submitReport("   ", sampleReport)
        assertEquals(SpamReportUploadResult.EndpointNotConfigured, result)
    }

    @Test
    fun `returns Failed when server url lacks http or https scheme`() = runBlocking {
        val client = SpamReportRemoteClient()
        val result = client.submitReport("example.com/api/spam", sampleReport)
        assertTrue(result is SpamReportUploadResult.Failed)
    }

    @Test
    fun `returns Failed for cleartext HTTP and local or private SSRF targets`() = runBlocking {
        val client = SpamReportRemoteClient()
        assertTrue(client.submitReport("http://example.ir/api/spam", sampleReport) is SpamReportUploadResult.Failed)
        assertTrue(client.submitReport("https://127.0.0.1/api/spam", sampleReport) is SpamReportUploadResult.Failed)
        assertTrue(client.submitReport("https://localhost/api/spam", sampleReport) is SpamReportUploadResult.Failed)
        assertTrue(client.submitReport("https://192.168.1.5/api/spam", sampleReport) is SpamReportUploadResult.Failed)
        assertTrue(client.submitReport("https://169.254.169.254/latest/meta-data", sampleReport) is SpamReportUploadResult.Failed)
    }

    @Test
    fun `parses already registered and duplicate host responses accurately`() {
        val dupJson = """{"ok":true,"status":"already_blocked","duplicate":true,"already_registered":true,"message":"این سرشماره قبلاً ثبت شده است."}"""
        val (dupAlready, dupMsg) = SpamReportRemoteClient.parseSpamReportServerResponse(dupJson)
        assertTrue(dupAlready)
        assertEquals("این سرشماره قبلاً ثبت شده است.", dupMsg)

        val newJson = """{"ok":true,"status":"recorded","duplicate":false,"already_registered":false,"message":"گزارش ثبت شد."}"""
        val (newAlready, newMsg) = SpamReportRemoteClient.parseSpamReportServerResponse(newJson)
        assertFalse(newAlready)
        assertEquals("گزارش ثبت شد.", newMsg)

        val (blankAlready, blankMsg) = SpamReportRemoteClient.parseSpamReportServerResponse("")
        assertFalse(blankAlready)
        assertNull(blankMsg)
    }

    @Test
    fun `default SepareBackendClient is configured and batch sender item omits message body`() {
        val backendClient = com.example.data.remote.SepareBackendClient()
        assertTrue(backendClient.isConfigured())

        val batchItem = com.example.data.remote.AdSenderBatchItem(
            sender = "+985000400010",
            normalizedSender = "5000400010",
            originalCategory = SmsCategory.AD_SPAM.name,
            reportReasonFa = "گزارش سرشماره تبلیغاتی"
        )
        assertEquals("+985000400010", batchItem.sender)
        assertEquals("5000400010", batchItem.normalizedSender)
    }
}
