package com.example

import com.example.data.model.AdvancedSearchFilter
import com.example.data.model.InboxDateFilter
import com.example.data.model.SearchField
import com.example.data.model.SearchScope
import com.example.data.model.SmsCategory
import com.example.sms.SimCardHelper
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SimCarrierAndSearchTest {

    @Test
    fun `resolveCarrierByMccMnc handles Iranian operators including zero-padded MNC`() {
        assertEquals("همراه اول", SimCardHelper.resolveCarrierByMccMnc("432", "11"))
        assertEquals("ایرانسل", SimCardHelper.resolveCarrierByMccMnc("432", "35"))
        assertEquals("ایرانسل", SimCardHelper.resolveCarrierByMccMnc("432", "035"))
        assertEquals("ایرانسل", SimCardHelper.resolveCarrierByMccMnc("432", "19"))
        assertEquals("رایتل", SimCardHelper.resolveCarrierByMccMnc("432", "20"))
        assertEquals("شاتل موبایل", SimCardHelper.resolveCarrierByMccMnc("432", "08"))
        assertEquals("شاتل موبایل", SimCardHelper.resolveCarrierByMccMnc("432", "8"))
        assertEquals("مخابرات", SimCardHelper.resolveCarrierByMccMnc("432", "70"))
        assertEquals("", SimCardHelper.resolveCarrierByMccMnc("310", "260"))
    }

    @Test
    fun `resolveCarrierByOperatorCode parses numeric PLMN codes`() {
        assertEquals("ایرانسل", SimCardHelper.resolveCarrierByOperatorCode("43235"))
        assertEquals("همراه اول", SimCardHelper.resolveCarrierByOperatorCode("43211"))
        assertEquals("رایتل", SimCardHelper.resolveCarrierByOperatorCode("43220"))
        assertEquals("", SimCardHelper.resolveCarrierByOperatorCode("432"))
    }

    @Test
    fun `normalizeCarrierNameFa strips generic placeholder names so fallback MCC-MNC can win`() {
        assertEquals("", SimCardHelper.normalizeCarrierNameFa("SIM 1"))
        assertEquals("", SimCardHelper.normalizeCarrierNameFa("SIM 2"))
        assertEquals("", SimCardHelper.normalizeCarrierNameFa("No service"))
        assertEquals("", SimCardHelper.normalizeCarrierNameFa("Unknown"))
        assertEquals("همراه اول", SimCardHelper.normalizeCarrierNameFa("IR-MCI"))
        assertEquals("ایرانسل", SimCardHelper.normalizeCarrierNameFa("MTN Irancell"))
        assertEquals("رایتل", SimCardHelper.normalizeCarrierNameFa("RighTel"))
    }

    @Test
    fun `AdvancedSearchFilter hasActiveCriteria reflects query and every filter dimension`() {
        val empty = AdvancedSearchFilter()
        assertFalse(empty.hasActiveCriteria)

        assertTrue(empty.copy(query = "بانک").hasActiveCriteria)
        assertTrue(empty.copy(scope = SearchScope.TRASH).hasActiveCriteria)
        assertTrue(empty.copy(field = SearchField.SENDER_ONLY).hasActiveCriteria)
        assertTrue(empty.copy(category = SmsCategory.OTP_SECURITY).hasActiveCriteria)
        assertTrue(empty.copy(dateFilter = InboxDateFilter.THIS_WEEK).hasActiveCriteria)
        assertTrue(empty.copy(onlyUnread = true).hasActiveCriteria)
        assertTrue(empty.copy(onlyUrgent = true).hasActiveCriteria)
        assertTrue(empty.copy(onlyWithNotes = true).hasActiveCriteria)
    }
}
