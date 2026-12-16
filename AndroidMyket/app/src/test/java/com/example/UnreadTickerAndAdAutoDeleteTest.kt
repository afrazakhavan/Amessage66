package com.example

import com.example.data.local.SmsEntity
import com.example.data.local.UserPreferencesRepository
import com.example.data.local.UserSettings
import com.example.data.model.SmsCategory
import com.example.data.model.UnreadNotifFilterMode
import com.example.sms.UnreadTickerNotificationManager
import com.example.ui.components.UnreadTickerCycleSelector
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class UnreadTickerAndAdAutoDeleteTest {

    private fun sampleSms(
        id: String,
        category: SmsCategory = SmsCategory.PERSONAL,
        isContact: Boolean = false
    ): SmsEntity = SmsEntity(
        id = id,
        deviceSmsId = null,
        sender = "0912000000$id",
        normalizedSender = "0912000000$id",
        isContact = isContact,
        body = "پیام نمونه $id",
        timestamp = 1_700_000_000_000L,
        isAd = false,
        categoryName = category.name,
        confidence = 90,
        adScore = 0,
        sourceName = "OFFLINE_HEURISTIC",
        triggersJoined = "",
        reasonFa = "",
        extractedOtp = null,
        needsAiReview = false,
        isRead = false,
        isOutgoing = false
    )

    @Test
    fun unreadTicker_visitsEveryUnreadMessageOncePerCycleBeforeRepeating() {
        val messages = (1..5).map { sampleSms("m$it") }
        val rng = Random(42)
        var shown = emptySet<String>()
        var currentId: String? = null
        val firstCycle = mutableListOf<String>()

        repeat(messages.size) {
            val pick = UnreadTickerCycleSelector.pickNext(
                unreadMessages = messages,
                shownIdsInCycle = shown,
                currentId = currentId,
                random = rng
            )
            val selected = pick.selected!!
            firstCycle.add(selected.id)
            shown = pick.nextShownIds
            currentId = selected.id
        }

        assertEquals(5, firstCycle.toSet().size)
        assertEquals(messages.map { it.id }.toSet(), shown)

        // Start of second cycle should not immediately repeat the last item of cycle 1
        val nextCyclePick = UnreadTickerCycleSelector.pickNext(
            unreadMessages = messages,
            shownIdsInCycle = shown,
            currentId = currentId,
            random = rng
        )
        val firstOfSecondCycle = nextCyclePick.selected!!
        assertNotEquals(currentId, firstOfSecondCycle.id)
        assertEquals(setOf(firstOfSecondCycle.id), nextCyclePick.nextShownIds)
    }

    @Test
    fun unreadTicker_handlesRemovedAndSingleAndEmptyItems() {
        val m1 = sampleSms("a")
        val m2 = sampleSms("b")
        val m3 = sampleSms("c")

        // m1 was already shown, then m2 was read/removed, only m1 and m3 remain
        val pick = UnreadTickerCycleSelector.pickNext(
            unreadMessages = listOf(m1, m3),
            shownIdsInCycle = setOf("a", "b"),
            currentId = "a",
            random = Random(7)
        )
        assertEquals("c", pick.selected?.id)
        assertEquals(setOf("a", "c"), pick.nextShownIds)

        // Single unread item keeps repeating safely
        val singlePick = UnreadTickerCycleSelector.pickNext(
            unreadMessages = listOf(m1),
            shownIdsInCycle = setOf("a"),
            currentId = "a",
            random = Random(7)
        )
        assertEquals("a", singlePick.selected?.id)
        assertEquals(setOf("a"), singlePick.nextShownIds)

        // Empty list returns null
        val emptyPick = UnreadTickerCycleSelector.pickNext(
            unreadMessages = emptyList(),
            shownIdsInCycle = setOf("a"),
            currentId = "a"
        )
        assertNull(emptyPick.selected)
        assertTrue(emptyPick.nextShownIds.isEmpty())
    }

    @Test
    fun unreadTickerDefaultsAndFilterModes_workAsExpected() {
        assertEquals(5, UserPreferencesRepository.DEFAULT_UNREAD_TICKER_INTERVAL_SECONDS)
        assertTrue(5 in UserPreferencesRepository.UNREAD_TICKER_INTERVAL_OPTIONS)
        val defaults = UserSettings()
        assertEquals(false, defaults.unreadNotifTickerEnabled)
        assertEquals(true, defaults.keepScreenOn)
        assertEquals(false, defaults.permissionsGuideShownAfterDefaultSms)

        val contactMsg = sampleSms("1", category = SmsCategory.PERSONAL, isContact = true)
        val bankMsg = sampleSms("2", category = SmsCategory.BANK_IMPORTANT, isContact = false)
        val otpMsg = sampleSms("3", category = SmsCategory.OTP_SECURITY, isContact = false)
        val billMsg = sampleSms("4", category = SmsCategory.BILLS, isContact = false)
        val all = listOf(contactMsg, bankMsg, otpMsg, billMsg)

        assertEquals(4, UnreadTickerNotificationManager.filterMessages(all, UnreadNotifFilterMode.ALL).size)
        assertEquals(
            listOf("1", "2", "3"),
            UnreadTickerNotificationManager.filterMessages(all, UnreadNotifFilterMode.IMPORTANT_ONLY).map { it.id }
        )
        assertEquals(
            listOf("1"),
            UnreadTickerNotificationManager.filterMessages(all, UnreadNotifFilterMode.PERSONAL_CONTACTS).map { it.id }
        )
    }

    @Test
    fun adAutoDeleteOptions_includeAllTenRequiredDurationsAndLabels() {
        val expectedMinutes = listOf(
            1,
            60,
            24 * 60,
            3 * 24 * 60,
            7 * 24 * 60,
            17 * 24 * 60,
            30 * 24 * 60,
            60 * 24 * 60,
            90 * 24 * 60,
            180 * 24 * 60
        )
        val actualMinutes = UserPreferencesRepository.AD_AUTO_DELETE_OPTIONS.map { it.minutes }
        assertEquals(expectedMinutes, actualMinutes)

        assertEquals("۱ دقیقه", UserPreferencesRepository.formatAdAutoDeleteDurationFa(1))
        assertEquals("۱ ساعت", UserPreferencesRepository.formatAdAutoDeleteDurationFa(60))
        assertEquals("۲۴ ساعت", UserPreferencesRepository.formatAdAutoDeleteDurationFa(1440))
        assertEquals("۳ روز", UserPreferencesRepository.formatAdAutoDeleteDurationFa(4320))
        assertEquals("۷ روز", UserPreferencesRepository.formatAdAutoDeleteDurationFa(10080))
        assertEquals("۱۷ روز", UserPreferencesRepository.formatAdAutoDeleteDurationFa(24480))
        assertEquals("۱ ماه", UserPreferencesRepository.formatAdAutoDeleteDurationFa(43200))
        assertEquals("۲ ماه", UserPreferencesRepository.formatAdAutoDeleteDurationFa(86400))
        assertEquals("۳ ماه", UserPreferencesRepository.formatAdAutoDeleteDurationFa(129600))
        assertEquals("۶ ماه", UserPreferencesRepository.formatAdAutoDeleteDurationFa(259200))
    }

    @Test
    fun unreadTickerNotification_requiresActiveVipEntitlement() {
        val enabledSettings = UserSettings(
            unreadNotifTickerEnabled = true,
            unreadNotifPauseInDnd = false
        )
        assertFalse(
            UnreadTickerNotificationManager.shouldShowForEntitlement(
                settings = enabledSettings,
                isVipActive = false,
                hasNotificationPermission = true
            )
        )
        assertTrue(
            UnreadTickerNotificationManager.shouldShowForEntitlement(
                settings = enabledSettings,
                isVipActive = true,
                hasNotificationPermission = true
            )
        )
        assertFalse(
            UnreadTickerNotificationManager.shouldShowForEntitlement(
                settings = enabledSettings.copy(unreadNotifTickerEnabled = false),
                isVipActive = true,
                hasNotificationPermission = true
            )
        )
    }

    @Test
    fun smsNotificationId_neverReturnsZeroOrCollidesWithUnreadTicker() {
        val idForNormalized = com.example.sms.SmsBroadcastReceiver.resolveNotificationId("+989120000000", "09120000000")
        val idForBlankNormalized = com.example.sms.SmsBroadcastReceiver.resolveNotificationId("", "50001000")
        val idForBothBlank = com.example.sms.SmsBroadcastReceiver.resolveNotificationId("", "")

        assertNotEquals(0, idForNormalized)
        assertNotEquals(0, idForBlankNormalized)
        assertEquals(7001, idForBothBlank)
        assertNotEquals(
            UnreadTickerNotificationManager.UNREAD_TICKER_NOTIFICATION_ID,
            idForNormalized
        )
        assertNotEquals(
            UnreadTickerNotificationManager.UNREAD_TICKER_NOTIFICATION_ID,
            idForBlankNormalized
        )
        assertNotEquals(
            UnreadTickerNotificationManager.UNREAD_TICKER_NOTIFICATION_ID,
            idForBothBlank
        )
    }
}
