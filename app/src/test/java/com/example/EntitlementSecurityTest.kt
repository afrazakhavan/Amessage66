package com.example

import com.example.billing.EntitlementSecurity
import com.example.billing.SignedEntitlementDto
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class EntitlementSecurityTest {

    private fun sampleEntitlement(
        isVip: Boolean = true,
        expiresAtMs: Long = 2_000_000_000_000L,
        serverTimeMs: Long = 1_750_000_000_000L,
        deviceHash: String = "device_abc_123"
    ) = SignedEntitlementDto(
        userId = 42L,
        deviceHash = deviceHash,
        tier = if (isVip) "VIP" else "FREE",
        isVip = isVip,
        planCode = if (isVip) "sub_3m" else "free",
        source = if (isVip) "bazaar" else "none",
        autoRenewing = true,
        expiresAtMs = expiresAtMs,
        remainingDays = 89,
        serverTimeMs = serverTimeMs,
        offlineGraceHours = 72,
        signature = "test_sig_placeholder"
    )

    @Test
    fun activeVipWithinOfflineGraceIsTrusted() {
        val nowWall = 1_750_010_000_000L
        val res = EntitlementSecurity.evaluateEntitlementTrust(
            entitlement = sampleEntitlement(),
            currentDeviceHash = "device_abc_123",
            lastSyncWallMs = 1_750_000_000_000L,
            lastSyncElapsedMs = 100_000L,
            nowWallMs = nowWall,
            nowElapsedMs = 10_100_000L
        )
        assertTrue(res.isVipActive)
        assertFalse(res.clockTamperDetected)
        assertTrue(res.remainingDays >= 1)
    }

    @Test
    fun mismatchedDeviceHashRejectsEntitlement() {
        val res = EntitlementSecurity.evaluateEntitlementTrust(
            entitlement = sampleEntitlement(deviceHash = "other_device"),
            currentDeviceHash = "device_abc_123",
            lastSyncWallMs = 1_750_000_000_000L,
            lastSyncElapsedMs = 100_000L,
            nowWallMs = 1_750_001_000_000L,
            nowElapsedMs = 1_100_000L
        )
        assertFalse(res.isVipActive)
        assertFalse(res.clockTamperDetected)
    }

    @Test
    fun backwardsClockRollbackTriggersTamperProtection() {
        val res = EntitlementSecurity.evaluateEntitlementTrust(
            entitlement = sampleEntitlement(serverTimeMs = 1_750_000_000_000L),
            currentDeviceHash = "device_abc_123",
            lastSyncWallMs = 1_750_000_000_000L,
            lastSyncElapsedMs = 100_000L,
            nowWallMs = 1_749_000_000_000L,
            nowElapsedMs = 200_000L
        )
        assertFalse(res.isVipActive)
        assertTrue(res.clockTamperDetected)
    }

    @Test
    fun expiredOfflineGraceSuspendsVipUntilRevalidation() {
        val eightyHoursMs = 80L * 3_600_000L
        val lastSync = 1_750_000_000_000L
        val res = EntitlementSecurity.evaluateEntitlementTrust(
            entitlement = sampleEntitlement(),
            currentDeviceHash = "device_abc_123",
            lastSyncWallMs = lastSync,
            lastSyncElapsedMs = 100_000L,
            nowWallMs = lastSync + eightyHoursMs,
            nowElapsedMs = 100_000L + eightyHoursMs
        )
        assertFalse(res.isVipActive)
        assertFalse(res.clockTamperDetected)
    }

    @Test
    fun plansJsonRoundTripPreservesFourBazaarPlans() {
        val original = com.example.billing.DEFAULT_SUBSCRIPTION_PLANS
        val encoded = EntitlementSecurity.encodePlans(original)
        val decoded = EntitlementSecurity.decodePlans(encoded)
        assertEquals(4, decoded.size)
        assertEquals("sub_1m", decoded[0].code)
        assertEquals("sub_1y", decoded[3].code)
    }

    @Test
    fun entitlementRoundTripAndCanonicalHmacMatch() {
        val sample = sampleEntitlement()
        val encoded = EntitlementSecurity.encodeEntitlement(sample)
        val decoded = EntitlementSecurity.decodeEntitlement(encoded)
        assertEquals(sample, decoded)

        val canonical = EntitlementSecurity.canonicalEntitlementJson(sample)
        assertTrue(canonical.startsWith("""{"auto_renewing":true,"device_hash":"device_abc_123""""))
        val sig1 = EntitlementSecurity.computeHmacSha256Hex(canonical, "secret_key_123456")
        val sig2 = EntitlementSecurity.computeHmacSha256Hex(canonical, "secret_key_123456")
        assertEquals(64, sig1.length)
        assertEquals(sig1, sig2)
    }

    @Test
    fun deviceOnlyEntitlementWithZeroUserIdIsTrustedWithoutLogin() {
        val deviceOnly = sampleEntitlement().copy(userId = 0L)
        val res = EntitlementSecurity.evaluateEntitlementTrust(
            entitlement = deviceOnly,
            currentDeviceHash = "device_abc_123",
            lastSyncWallMs = 1_750_000_000_000L,
            lastSyncElapsedMs = 100_000L,
            nowWallMs = 1_750_005_000_000L,
            nowElapsedMs = 5_100_000L
        )
        assertTrue(res.isVipActive)
        assertTrue(res.remainingDays >= 1)
    }

    @Test
    fun welcomeTrialSourceIsTrustedAndExpiredTrialIsRejected() {
        val trial = sampleEntitlement(
            isVip = true,
            expiresAtMs = 1_750_604_800_000L, // +7 days
            serverTimeMs = 1_750_000_000_000L
        ).copy(source = "welcome_trial", planCode = "welcome_trial")

        val activeRes = EntitlementSecurity.evaluateEntitlementTrust(
            entitlement = trial,
            currentDeviceHash = "device_abc_123",
            lastSyncWallMs = 1_750_000_000_000L,
            lastSyncElapsedMs = 100_000L,
            nowWallMs = 1_750_086_400_000L, // +1 day
            nowElapsedMs = 86_500_000L
        )
        assertTrue(activeRes.isVipActive)

        val expiredRes = EntitlementSecurity.evaluateEntitlementTrust(
            entitlement = trial.copy(serverTimeMs = 1_750_650_000_000L),
            currentDeviceHash = "device_abc_123",
            lastSyncWallMs = 1_750_650_000_000L,
            lastSyncElapsedMs = 700_000_000L,
            nowWallMs = 1_750_700_000_000L,
            nowElapsedMs = 750_000_000L
        )
        assertFalse(expiredRes.isVipActive)
        assertFalse(EntitlementSecurity.evaluateEntitlementTrust(
            entitlement = sampleEntitlement(isVip = false),
            currentDeviceHash = "device_abc_123",
            lastSyncWallMs = 1_750_000_000_000L,
            lastSyncElapsedMs = 100_000L,
            nowWallMs = 1_750_001_000_000L,
            nowElapsedMs = 1_100_000L
        ).isVipActive)
        assertEquals(3, com.example.data.repository.SmsRepository.MAX_FREE_FAVORITES)
    }

    @Test
    fun guestCodeIsDeterministicUniqueImmutableAndHandlesSimNumbers() {
        val codeNoSim = EntitlementSecurity.computeDeterministicGuestCodeFromInputs(
            deviceHash = "abcdef1234567890abcdef1234567890",
            simPhones = emptyList()
        )
        assertTrue(EntitlementSecurity.isValidGuestCode(codeNoSim))
        assertTrue(codeNoSim.startsWith("GST-"))

        val codeNoSimAgain = EntitlementSecurity.computeDeterministicGuestCodeFromInputs(
            deviceHash = "ABCDEF1234567890ABCDEF1234567890",
            simPhones = emptyList()
        )
        assertEquals(codeNoSim, codeNoSimAgain)

        val codeDualSim = EntitlementSecurity.computeDeterministicGuestCodeFromInputs(
            deviceHash = "abcdef1234567890abcdef1234567890",
            simPhones = listOf("09123456789", "09351112233")
        )
        val codeDualSimReversed = EntitlementSecurity.computeDeterministicGuestCodeFromInputs(
            deviceHash = "abcdef1234567890abcdef1234567890",
            simPhones = listOf("09351112233", "09123456789", "09123456789")
        )
        assertTrue(EntitlementSecurity.isValidGuestCode(codeDualSim))
        assertEquals(codeDualSim, codeDualSimReversed)
        assertFalse(codeDualSim == codeNoSim)

        val otherDevice = EntitlementSecurity.computeDeterministicGuestCodeFromInputs(
            deviceHash = "ffffffff1234567890abcdef12345678",
            simPhones = listOf("09123456789", "09351112233")
        )
        assertFalse(codeDualSim == otherDevice)

        assertEquals(codeDualSim, EntitlementSecurity.normalizeGuestCodeCandidate("  ${codeDualSim.lowercase()}  "))
        assertEquals("", EntitlementSecurity.normalizeGuestCodeCandidate("INVALID-123"))
        assertFalse(EntitlementSecurity.isValidGuestCode("GST-0000-0000-0000"))
    }

    @Test
    fun guestCodeFromSimAndFullNameIsDeterministicAndNormalizesPersianAndArabicInput() {
        val codeStandard = EntitlementSecurity.computeDeterministicGuestCodeFromIdentity(
            sim1Phone = "09123456789",
            sim2Phone = "09351112233",
            fullName = "علی کریمی"
        )
        assertTrue(EntitlementSecurity.isValidGuestCode(codeStandard))

        val codeWithPersianDigitsAndArabicChars = EntitlementSecurity.computeDeterministicGuestCodeFromIdentity(
            sim1Phone = "+98۹۱۲۳۴۵۶۷۸۹",
            sim2Phone = "00989351112233",
            fullName = "  علي   كريمي  "
        )
        assertEquals(codeStandard, codeWithPersianDigitsAndArabicChars)

        val codeDifferentName = EntitlementSecurity.computeDeterministicGuestCodeFromIdentity(
            sim1Phone = "09123456789",
            sim2Phone = "09351112233",
            fullName = "رضا کریمی"
        )
        assertFalse(codeStandard == codeDifferentName)

        val codeSwappedSims = EntitlementSecurity.computeDeterministicGuestCodeFromIdentity(
            sim1Phone = "09351112233",
            sim2Phone = "09123456789",
            fullName = "علی کریمی"
        )
        assertFalse(codeStandard == codeSwappedSims)
    }

    @Test
    fun drmHardwareIdPreservesWidevineFormatAndRejectsZeroOrUniformStubs() {
        val sampleDrmBytes = byteArrayOf(
            0x12, 0x34, 0x56, 0x78, 0x9A.toByte(), 0xBC.toByte(), 0xDE.toByte(), 0xF0.toByte(),
            0x11, 0x22, 0x33, 0x44, 0x55, 0x66, 0x77, 0x88.toByte()
        )
        assertEquals(
            sampleDrmBytes.joinToString("") { "%02x".format(it) },
            EntitlementSecurity.toLowerHex(sampleDrmBytes)
        )

        val wvId1 = EntitlementSecurity.computeDrmHardwareId("com.AMessage.apktak", "WIDEVINE", sampleDrmBytes)
        val wvId2 = EntitlementSecurity.computeDrmHardwareId("com.AMessage.apktak", "WIDEVINE", sampleDrmBytes)
        assertTrue(wvId1 != null && wvId1.startsWith("hw_") && wvId1.length == 35)
        assertEquals(wvId1, wvId2)

        val wisePlayId = EntitlementSecurity.computeDrmHardwareId("com.AMessage.apktak", "WISEPLAY", sampleDrmBytes)
        assertTrue(wisePlayId != null && wisePlayId.startsWith("hw_") && wisePlayId != wvId1)

        assertEquals(null, EntitlementSecurity.computeDrmHardwareId("com.AMessage.apktak", "WIDEVINE", ByteArray(32)))
        assertEquals(null, EntitlementSecurity.computeDrmHardwareId("com.AMessage.apktak", "WIDEVINE", ByteArray(16) { 0xFF.toByte() }))
        assertEquals(null, EntitlementSecurity.computeDrmHardwareId("com.AMessage.apktak", "WIDEVINE", byteArrayOf(1, 2, 3)))
    }

    @Test
    fun androidIdFallbackRejectsBrokenEmulatorIdAndZeros() {
        assertFalse(EntitlementSecurity.isUsableAndroidId(null))
        assertFalse(EntitlementSecurity.isUsableAndroidId(""))
        assertFalse(EntitlementSecurity.isUsableAndroidId("9774d56d682e549c"))
        assertFalse(EntitlementSecurity.isUsableAndroidId("0000000000000000"))
        assertTrue(EntitlementSecurity.isUsableAndroidId("a1b2c3d4e5f60708"))

        assertEquals(
            null,
            EntitlementSecurity.computeAndroidIdFallbackHardwareId(
                packageName = "com.AMessage.apktak",
                androidId = "9774d56d682e549c",
                board = "goldfish",
                brand = "google",
                device = "generic",
                hardware = "ranchu",
                model = "sdk"
            )
        )

        val validAid = EntitlementSecurity.computeAndroidIdFallbackHardwareId(
            packageName = "com.AMessage.apktak",
            androidId = "a1b2c3d4e5f60708",
            board = "exynos",
            brand = "samsung",
            device = "a54x",
            hardware = "s5e8835",
            model = "SM-A546E"
        )
        assertTrue(validAid != null && validAid.startsWith("aid_") && validAid.length == 36)
    }

    @Test
    fun emulatorDetectionIdentifiesEmulatorsAndPreservesPhysicalDevices() {
        assertTrue(
            EntitlementSecurity.isProbablyEmulator(
                fingerprint = "google/sdk_gphone64_x86_64/emu64xa:14/UE1A.230829.036.A4/12096271:userdebug/dev-keys",
                model = "sdk_gphone64_x86_64",
                manufacturer = "Google",
                brand = "google",
                device = "emu64xa",
                hardware = "ranchu",
                product = "sdk_gphone64_x86_64",
                board = "goldfish_x86_64"
            )
        )
        assertTrue(
            EntitlementSecurity.isProbablyEmulator(
                fingerprint = "google/aosp_cf_x86_64_phone/vsoc_x86_64:14/AP2A:userdebug/test-keys",
                model = "Cuttlefish x86_64 phone",
                manufacturer = "Google",
                brand = "Android",
                device = "vsoc_x86_64",
                hardware = "cutf_cvm",
                product = "aosp_cf_x86_64_phone",
                board = "cutf"
            )
        )
        assertFalse(
            EntitlementSecurity.isProbablyEmulator(
                fingerprint = "samsung/a54xnsxx/a54x:14/UP1A.231005.007/A546EXXU8CXH1:user/release-keys",
                model = "SM-A546E",
                manufacturer = "samsung",
                brand = "samsung",
                device = "a54x",
                hardware = "s5e8835",
                product = "a54xnsxx",
                board = "s5e8835"
            )
        )
        assertFalse(
            EntitlementSecurity.isProbablyEmulator(
                fingerprint = "google/panther/panther:14/AP2A.240805.005/12025142:user/release-keys",
                model = "Pixel 7",
                manufacturer = "Google",
                brand = "google",
                device = "panther",
                hardware = "panther",
                product = "panther",
                board = "panther"
            )
        )
    }
}
