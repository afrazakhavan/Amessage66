package com.example

import com.example.data.model.InboxFilterTab
import com.example.data.model.MoveThreadTarget
import com.example.data.model.SmsCategory
import com.example.data.model.SmsSortOrder
import com.example.data.model.SmsThreadSummary
import com.example.data.repository.SmsRepository
import com.example.ui.components.resolveThreadMetaBadge
import com.example.ui.viewmodel.BulkOperationUiState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class InboxSortingAndBulkProgressTest {

    @Test
    fun sortOrders_mapToExpectedSqlSortModes() {
        assertEquals(0, SmsSortOrder.NEWEST.sortModeInt)
        assertEquals(1, SmsSortOrder.OLDEST.sortModeInt)
        assertEquals(0, SmsSortOrder.THIS_WEEK.sortModeInt)
        assertEquals(0, SmsSortOrder.THIS_MONTH.sortModeInt)
        assertEquals(2, SmsSortOrder.UNREAD_FIRST.sortModeInt)
    }

    @Test
    fun bulkOperationRunning_computesFractionAndPercentSafely() {
        val zeroTotal = BulkOperationUiState.Running("در حال حذف...", processed = 0, total = 0)
        assertEquals(0f, zeroTotal.fraction, 0.0001f)
        assertEquals(0, zeroTotal.percent)

        val partial = BulkOperationUiState.Running("در حال حذف...", processed = 1500, total = 5000)
        assertEquals(0.30f, partial.fraction, 0.0001f)
        assertEquals(30, partial.percent)

        val overflow = BulkOperationUiState.Running("در حال حذف...", processed = 5200, total = 5000)
        assertEquals(1.0f, overflow.fraction, 0.0001f)
        assertEquals(100, overflow.percent)
    }

    @Test
    fun moveThreadTarget_coversAllTabsAndAdsWithCaseInsensitiveParsing() {
        val names = MoveThreadTarget.entries.map { it.name }.toSet()
        assertTrue(names.contains("CONTACTS"))
        assertTrue(names.contains("NON_CONTACTS"))
        assertTrue(names.contains("BANK_IMPORTANT"))
        assertTrue(names.contains("OTP_SECURITY"))
        assertTrue(names.contains("BILLS"))
        assertTrue(names.contains("SERVICE_BILL"))
        assertTrue(names.contains("SUSPICIOUS"))
        assertTrue(names.contains("AD_SPAM"))
        assertEquals(MoveThreadTarget.AD_SPAM, MoveThreadTarget.fromNameOrNull("ad_spam"))
        assertEquals(MoveThreadTarget.BANK_IMPORTANT, MoveThreadTarget.fromNameOrNull("BANK_IMPORTANT"))
        assertNull(MoveThreadTarget.fromNameOrNull("UNKNOWN_TAB"))
        assertNull(MoveThreadTarget.fromNameOrNull(null))
    }

    @Test
    fun resolveThreadMetaBadge_hidesRedundantCategoryAndSingleMessageNoise() {
        val personalThread = SmsThreadSummary(
            normalizedSender = "09120000000",
            displayTitle = "علی",
            senderAddress = "09120000000",
            isContact = true,
            latestBody = "سلام",
            latestTimestamp = 1000L,
            messageCount = 1,
            unreadCount = 0,
            category = SmsCategory.PERSONAL,
            extractedOtp = null,
            isLatestOutgoing = false,
            isPinned = false,
            allMessageIds = listOf("1")
        )
        // In ALL & FAVORITES, shows category label without "۱ پیام" noise
        val inAll = resolveThreadMetaBadge(personalThread, InboxFilterTab.ALL)
        assertEquals("شخصی" to true, inAll)

        // In CONTACTS tab, 1 personal message omits redundant pill completely
        assertNull(resolveThreadMetaBadge(personalThread, InboxFilterTab.CONTACTS))

        // Multi-message personal contact in CONTACTS tab shows count only as neutral badge
        val multiPersonal = personalThread.copy(messageCount = 4)
        val multiInContacts = resolveThreadMetaBadge(multiPersonal, InboxFilterTab.CONTACTS)
        assertEquals("۴ پیام", multiInContacts?.first)
        assertFalse(multiInContacts!!.second)

        // Specific bank name still displays usefully inside BANK_IMPORTANT tab
        val bankThread = personalThread.copy(
            isContact = false,
            category = SmsCategory.BANK_IMPORTANT,
            bankNameFa = "بانک ملت",
            messageCount = 3
        )
        val bankBadge = resolveThreadMetaBadge(bankThread, InboxFilterTab.BANK_IMPORTANT)
        assertEquals("بانک ملت • ۳ پیام" to true, bankBadge)

        // Generic OTP single message inside OTP_SECURITY tab omits redundant pill
        val genericOtp = personalThread.copy(
            isContact = false,
            category = SmsCategory.OTP_SECURITY,
            messageCount = 1
        )
        assertNull(resolveThreadMetaBadge(genericOtp, InboxFilterTab.OTP_SECURITY))
    }

    @Test
    fun pinLimits_areOneForFreeAndTenForVip() {
        assertEquals(1, SmsRepository.MAX_PINNED_FREE)
        assertEquals(10, SmsRepository.MAX_PINNED_VIP)
        assertEquals(1, SmsRepository.maxPinnedPerTab(isVipActive = false))
        assertEquals(10, SmsRepository.maxPinnedPerTab(isVipActive = true))
        assertEquals(1, SmsRepository.maxPinnedPerChat(isVipActive = false))
        assertEquals(10, SmsRepository.maxPinnedPerChat(isVipActive = true))
    }
}
