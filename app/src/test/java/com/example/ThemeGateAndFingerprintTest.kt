package com.example

import android.app.Application
import android.os.Looper
import android.os.SystemClock
import androidx.test.core.app.ApplicationProvider
import com.example.billing.EntitlementSecurity
import com.example.billing.SignedEntitlementDto
import com.example.data.local.UserPreferencesRepository
import com.example.data.model.AppCornerStyle
import com.example.data.model.AppFontScale
import com.example.data.model.AppThemeSkin
import com.example.data.model.CardVisualStyle
import com.example.data.model.ChatBubbleStyle
import com.example.data.model.ThemeMode
import com.example.data.model.UiDensityMode
import com.example.ui.viewmodel.MainViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ThemeGateAndFingerprintTest {

    private suspend fun pumpMainAndIo(rounds: Int = 8) {
        repeat(rounds) {
            shadowOf(Looper.getMainLooper()).idle()
            withContext(Dispatchers.IO) {
                delay(40)
            }
            shadowOf(Looper.getMainLooper()).idle()
        }
    }

    @Test
    fun `free user can change basic appearance settings while only skins and presets require vip`() = runBlocking {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val prefs = UserPreferencesRepository(app)
        prefs.updateEntitlementCache("", 0L, 0L)

        val vm = MainViewModel(app)
        if (vm.accountState.value.isBackendConfigured) {
            withTimeoutOrNull(4_000L) {
                vm.accountState.first { it.entitlement != null }
            }
            withContext(Dispatchers.IO) { delay(400) }
        }
        pumpMainAndIo()

        assertFalse(vm.accountState.value.isVipActive)

        // Unlocked appearance settings for Free users
        vm.setThemeMode(ThemeMode.DARK)
        vm.setAmoledDarkEnabled(true)
        vm.setFontScale(AppFontScale.LARGE)
        vm.setCornerStyle(AppCornerStyle.ROUNDED)
        vm.setUiDensity(UiDensityMode.COMPACT)
        vm.setCardVisualStyle(CardVisualStyle.ELEVATED)
        vm.setChatBubbleStyle(ChatBubbleStyle.SOFT_PILL)
        vm.setSelectedFontKey("vazirmatn")

        // Locked VIP-only theme settings for Free users
        vm.setThemeSkin(AppThemeSkin.SAPPHIRE)
        vm.applyAppearancePreset(
            presetNameFa = "حالت شب خالص",
            skin = AppThemeSkin.MIDNIGHT_INDIGO,
            themeMode = ThemeMode.DARK,
            amoledDarkEnabled = true,
            cornerStyle = AppCornerStyle.SHARP,
            cardVisualStyle = CardVisualStyle.FLAT_TONAL,
            chatBubbleStyle = ChatBubbleStyle.MINIMAL_OUTLINE,
            fontScale = AppFontScale.SMALL,
            uiDensity = UiDensityMode.SPACIOUS
        )

        pumpMainAndIo(rounds = 12)
        val afterFree = prefs.settingsFlow.first()
        assertEquals(ThemeMode.DARK, afterFree.themeMode)
        assertTrue(afterFree.amoledDarkEnabled)
        assertEquals(AppFontScale.LARGE, afterFree.fontScale)
        assertEquals(AppCornerStyle.ROUNDED, afterFree.cornerStyle)
        assertEquals(UiDensityMode.COMPACT, afterFree.uiDensity)
        assertEquals(CardVisualStyle.ELEVATED, afterFree.cardVisualStyle)
        assertEquals(ChatBubbleStyle.SOFT_PILL, afterFree.chatBubbleStyle)
        assertEquals("vazirmatn", afterFree.selectedFontKey)
        // Skin stayed default EMERALD because Free user cannot change color skins or presets
        assertEquals(AppThemeSkin.EMERALD, afterFree.themeSkin)

        // Grant TRIAL/VIP entitlement -> unlocks color skins and presets immediately
        val deviceHash = EntitlementSecurity.computeDeviceHash(app)
        val nowWall = System.currentTimeMillis()
        val trialEnt = SignedEntitlementDto(
            userId = 10L,
            deviceHash = deviceHash,
            tier = "TRIAL",
            isVip = true,
            planCode = "welcome_trial",
            source = "trial",
            autoRenewing = false,
            expiresAtMs = nowWall + 7L * 86_400_000L,
            remainingDays = 7,
            serverTimeMs = nowWall,
            offlineGraceHours = 72,
            signature = "sig"
        )
        prefs.updateEntitlementCache(
            signedEntitlementJson = EntitlementSecurity.encodeEntitlement(trialEnt),
            syncWallMs = nowWall,
            syncElapsedMs = SystemClock.elapsedRealtime()
        )
        pumpMainAndIo(rounds = 10)
        withTimeoutOrNull(5_000L) {
            vm.accountState.first { it.isVipActive }
        }
        assertTrue(vm.accountState.value.isVipActive)

        vm.setThemeSkin(AppThemeSkin.SAPPHIRE)
        pumpMainAndIo(rounds = 10)
        assertEquals(AppThemeSkin.SAPPHIRE, prefs.settingsFlow.first().themeSkin)
    }

    @Test
    fun `device inbox fingerprint sync cache round-trips synchronously`() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val prefs = UserPreferencesRepository(app)
        val fp = "sms:120:450:1750000000:unread:3:mms:4:12:1749999000"
        prefs.setLastDeviceInboxFingerprintSync(fp)
        assertEquals(fp, prefs.getLastDeviceInboxFingerprintSync())
    }
}
