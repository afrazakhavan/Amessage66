package com.example

import android.Manifest
import com.example.sms.DefaultSmsHelper
import com.example.sms.PermissionStatusSnapshot
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DefaultSmsHelperTest {

    @Test
    fun `permission snapshot reports core sms and full configuration accurately`() {
        val partial = PermissionStatusSnapshot(
            isDefaultSmsApp = true,
            hasReadSms = true,
            hasReceiveSms = false,
            hasSendSms = true,
            hasReadContacts = true,
            hasNotifications = true
        )
        assertFalse(partial.allCoreSmsGranted)
        assertFalse(partial.isFullyConfigured)

        val missingDefault = PermissionStatusSnapshot(
            isDefaultSmsApp = false,
            hasReadSms = true,
            hasReceiveSms = true,
            hasSendSms = true,
            hasReadContacts = true,
            hasNotifications = true
        )
        assertTrue(missingDefault.allCoreSmsGranted)
        assertFalse(missingDefault.isFullyConfigured)

        val fullCoreOnly = PermissionStatusSnapshot(
            isDefaultSmsApp = true,
            hasReadSms = true,
            hasReceiveSms = true,
            hasSendSms = true,
            hasReadContacts = true,
            hasNotifications = true,
            hasReadPhoneState = false,
            hasReadPhoneNumbers = false,
            canScheduleExactAlarm = true
        )
        assertTrue(fullCoreOnly.allCoreSmsGranted)
        assertTrue(fullCoreOnly.isFullyConfigured)
        assertFalse(fullCoreOnly.allPermissionsGranted)
        assertTrue(fullCoreOnly.missingPermissionsCount == 1)

        val fullAll = PermissionStatusSnapshot(
            isDefaultSmsApp = true,
            hasReadSms = true,
            hasReceiveSms = true,
            hasSendSms = true,
            hasReadContacts = true,
            hasNotifications = true,
            hasReadPhoneState = true,
            hasReadPhoneNumbers = true,
            canScheduleExactAlarm = true
        )
        assertTrue(fullAll.allCoreSmsGranted)
        assertTrue(fullAll.isFullyConfigured)
        assertTrue(fullAll.allPermissionsGranted)
        assertTrue(fullAll.missingPermissionsCount == 0)
    }

    @Test
    fun `required runtime permissions always include core sms and contacts`() {
        val perms = DefaultSmsHelper.requiredRuntimePermissions().toSet()
        assertTrue(perms.contains(Manifest.permission.READ_SMS))
        assertTrue(perms.contains(Manifest.permission.RECEIVE_SMS))
        assertTrue(perms.contains(Manifest.permission.SEND_SMS))
        assertTrue(perms.contains(Manifest.permission.READ_CONTACTS))
    }

    @Test
    fun `restricted settings help triggers only when role request fails on Android 13 plus`() {
        assertTrue(
            DefaultSmsHelper.shouldOfferRestrictedSettingsHelp(
                isDefaultSmsApp = false,
                wasSettingsFallback = false,
                sdkInt = 33
            )
        )
        assertTrue(
            DefaultSmsHelper.shouldOfferRestrictedSettingsHelp(
                isDefaultSmsApp = false,
                wasSettingsFallback = false,
                sdkInt = 35
            )
        )
        assertFalse(
            DefaultSmsHelper.shouldOfferRestrictedSettingsHelp(
                isDefaultSmsApp = true,
                wasSettingsFallback = false,
                sdkInt = 35
            )
        )
        assertFalse(
            DefaultSmsHelper.shouldOfferRestrictedSettingsHelp(
                isDefaultSmsApp = false,
                wasSettingsFallback = true,
                sdkInt = 35
            )
        )
        assertFalse(
            DefaultSmsHelper.shouldOfferRestrictedSettingsHelp(
                isDefaultSmsApp = false,
                wasSettingsFallback = false,
                sdkInt = 32
            )
        )
    }
}
