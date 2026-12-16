package com.example

import com.example.sms.SimCardHelper
import com.example.sms.SimSlotInfo
import org.junit.Assert.assertEquals
import org.junit.Test

class SimAndCarrierTest {

    @Test
    fun `normalizeCarrierNameFa maps Iranian and raw carrier names cleanly`() {
        assertEquals("ایرانسل", SimCardHelper.normalizeCarrierNameFa("MTN Irancell"))
        assertEquals("ایرانسل", SimCardHelper.normalizeCarrierNameFa("ایرانسل"))
        assertEquals("همراه اول", SimCardHelper.normalizeCarrierNameFa("IR-MCI"))
        assertEquals("همراه اول", SimCardHelper.normalizeCarrierNameFa("MCI"))
        assertEquals("رایتل", SimCardHelper.normalizeCarrierNameFa("RighTel"))
        assertEquals("شاتل موبایل", SimCardHelper.normalizeCarrierNameFa("Shatel Mobile"))
        assertEquals("تالیا", SimCardHelper.normalizeCarrierNameFa("Taliya"))
    }

    @Test
    fun `resolveSimInfoBySubId and carrierOrSlotLabel resolve slot and friendly carrier`() {
        val sims = listOf(
            SimSlotInfo(slotNumber = 1, subscriptionId = 11, displayLabelFa = "همراه اول (سیم ۱)", carrierName = "همراه اول"),
            SimSlotInfo(slotNumber = 2, subscriptionId = 22, displayLabelFa = "ایرانسل (سیم ۲)", carrierName = "ایرانسل")
        )

        assertEquals(1 to "همراه اول", SimCardHelper.resolveSimInfoBySubId(11, sims))
        assertEquals(2 to "ایرانسل", SimCardHelper.resolveSimInfoBySubId(22, sims))
        assertEquals(0 to null, SimCardHelper.resolveSimInfoBySubId(99, sims))

        assertEquals("همراه اول", SimCardHelper.carrierOrSlotLabel(sims, 1))
        assertEquals("ایرانسل", SimCardHelper.carrierOrSlotLabel(sims, 2))
        assertEquals("هر بار پرسیده شود", SimCardHelper.carrierOrSlotLabel(sims, SimCardHelper.SIM_SLOT_ASK_EVERY_TIME))
        assertEquals("پیش‌فرض گوشی", SimCardHelper.carrierOrSlotLabel(sims, SimCardHelper.SIM_SLOT_SYSTEM_DEFAULT))
    }
}
