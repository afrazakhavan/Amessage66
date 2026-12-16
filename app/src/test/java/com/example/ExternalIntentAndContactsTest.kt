package com.example

import com.example.sms.ContactsResolver
import com.example.sms.DeviceContact
import com.example.sms.ExternalSmsIntentParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ExternalIntentAndContactsTest {

    @Test
    fun parseSmsUriExtractsRecipientAndQueryBodyWithoutAlteringPlus() {
        val parsed = ExternalSmsIntentParser.parseFromRawParts(
            scheme = "smsto",
            rawSchemeSpecificPart = "%2B98%20912-345-6789?body=%D8%B3%D9%84%D8%A7%D9%85%202%2B2",
            extraAddresses = null,
            extraBody = null
        )
        assertNotNull(parsed)
        assertEquals("+989123456789", parsed?.recipient)
        assertEquals("سلام 2+2", parsed?.body)
    }

    @Test
    fun parseSmsUriFallsBackToExtrasAndRejectsNonSmsSchemes() {
        val fromExtras = ExternalSmsIntentParser.parseFromRawParts(
            scheme = "sms",
            rawSchemeSpecificPart = "",
            extraAddresses = "09121112233",
            extraBody = "پیام آماده"
        )
        assertNotNull(fromExtras)
        assertEquals("09121112233", fromExtras?.recipient)
        assertEquals("پیام آماده", fromExtras?.body)

        val nonSms = ExternalSmsIntentParser.parseFromRawParts(
            scheme = "https",
            rawSchemeSpecificPart = "//example.com"
        )
        assertNull(nonSms)
    }

    @Test
    fun contactNameResolutionPrefersStructuredFullNameAndFallsBackToPhoneWhenUnnamed() {
        val fullName = ContactsResolver.formatStructuredFullName(
            givenName = "علی",
            middleName = null,
            familyName = "رضایی",
            displayName = "علی",
            phoneNumber = "09123456789"
        )
        assertEquals("علی رضایی", fullName)

        val unnamedAndroidDefault = ContactsResolver.formatStructuredFullName(
            givenName = null,
            middleName = null,
            familyName = null,
            displayName = "+98 912 345 6789",
            phoneNumber = "09123456789"
        )
        assertEquals("", unnamedAndroidDefault)
        assertFalse(ContactsResolver.hasRealContactName("۰۹۱۲۳۴۵۶۷۸۹", "09123456789"))

        val namedContact = DeviceContact(
            name = fullName,
            phoneNumber = "09123456789",
            normalizedNumber = "09123456789"
        )
        val unnamedContact = DeviceContact(
            name = "",
            phoneNumber = "09129998877",
            normalizedNumber = "09129998877"
        )

        assertTrue(namedContact.hasRealName)
        assertEquals("علی رضایی", namedContact.displayLabel)
        assertFalse(unnamedContact.hasRealName)
        assertEquals("09129998877", unnamedContact.displayLabel)
    }

    @Test
    fun findMatchingContactMatchesNormalizedAndInternationalFormats() {
        val contacts = listOf(
            DeviceContact(name = "سارا احمدی", phoneNumber = "09123456789", normalizedNumber = "09123456789")
        )
        val matched = ContactsResolver.findMatchingContact(contacts, "+98 912-345-6789")
        assertNotNull(matched)
        assertEquals("سارا احمدی", matched?.displayLabel)
    }
}
