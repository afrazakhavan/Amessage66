package com.example

import com.example.billing.AccountSessionUiState
import com.example.billing.AccountSubscriptionCoordinator
import com.example.billing.MyketBillingManager
import com.example.data.remote.BackendApiException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BazaarBillingDiagnosticsTest {

    @Test
    fun normalizeRsaPublicKey_stripsPemHeadersAndWhitespace() {
        val raw = """
            -----BEGIN PUBLIC KEY-----
            MIHNMA0GCSqGSIb3DQEB
            AQUAA4G7ADCBtw==
            -----END PUBLIC KEY-----
        """.trimIndent()
        assertEquals("MIHNMA0GCSqGSIb3DQEBAQUAA4G7ADCBtw==", MyketBillingManager.normalizeRsaPublicKey(raw))
    }

    @Test
    fun sanitizeUserFacingError_hidesAdminPanelAndSecurityTerms() {
        val leakedAdmin = "لطفاً در پنل مدیریت بخش خریدهای کافه‌بازار دکمه رفع مسدودی را بزنید و کلید API پیشخان و OAuth2 را بررسی کنید."
        val sanitizedAdmin = AccountSubscriptionCoordinator.sanitizeUserFacingError(leakedAdmin)
        assertFalse(sanitizedAdmin.contains("پنل"))
        assertFalse(sanitizedAdmin.contains("پیشخان"))
        assertFalse(sanitizedAdmin.contains("OAuth", ignoreCase = true))

        val leakedCrypto = "خطای امضای HMAC یا RSA در IabHelper با MYKET_RSA_PUBLIC_KEY"
        val sanitizedCrypto = AccountSubscriptionCoordinator.sanitizeUserFacingError(leakedCrypto)
        assertFalse(sanitizedCrypto.contains("HMAC", ignoreCase = true))
        assertFalse(sanitizedCrypto.contains("RSA", ignoreCase = true))
        assertFalse(sanitizedCrypto.contains("IabHelper", ignoreCase = true))

        val safeMsg = "اتصال اینترنت خود را بررسی کنید و دوباره تلاش کنید."
        assertEquals(safeMsg, AccountSubscriptionCoordinator.sanitizeUserFacingError(safeMsg))
    }

    @Test
    fun formatBazaarVerifyErrorMessage_neverExposesInternalInstructions() {
        val forbidden = BackendApiException(
            httpCode = 422,
            errorCode = "BAZAAR_FORBIDDEN",
            message = "دسترسی سرور به سرویس تایید خرید رد شد (کد 403). لطفاً در پنل مدیریت ← پلن‌ها، کلید API پیشخان را ثبت کنید."
        )
        val formattedForbidden = AccountSubscriptionCoordinator.formatBazaarVerifyErrorMessage(forbidden)
        assertFalse(formattedForbidden.contains("پنل"))
        assertFalse(formattedForbidden.contains("پیشخان"))
        assertFalse(formattedForbidden.contains("403"))
        assertTrue(formattedForbidden.contains("تلاش مجدد تایید"))

        val replay = BackendApiException(
            httpCode = 409,
            errorCode = "PURCHASE_TOKEN_REPLAY_BLOCKED",
            message = "blocked in panel"
        )
        val formattedReplay = AccountSubscriptionCoordinator.formatBazaarVerifyErrorMessage(replay)
        assertFalse(formattedReplay.contains("panel", ignoreCase = true))
        assertTrue(formattedReplay.contains("لغو یا بازپرداخت"))

        val myketForbidden = BackendApiException(
            httpCode = 422,
            errorCode = "MYKET_FORBIDDEN",
            message = "دسترسی سرور به مایکت رد شد (کد 403)."
        )
        assertTrue(AccountSubscriptionCoordinator.isBazaarAuthOrConfigFailure(myketForbidden))
        val formattedMyketForbidden = AccountSubscriptionCoordinator.formatBazaarVerifyErrorMessage(myketForbidden)
        assertTrue(formattedMyketForbidden.contains("تلاش مجدد تایید"))

        val myketInvalid = BackendApiException(
            httpCode = 422,
            errorCode = "MYKET_INVALID_PURCHASE",
            message = "لغو شده"
        )
        assertFalse(AccountSubscriptionCoordinator.isBazaarAuthOrConfigFailure(myketInvalid))
        assertEquals(
            "اطلاعات این خرید در مایکت معتبر شناخته نشد.",
            AccountSubscriptionCoordinator.formatBazaarVerifyErrorMessage(myketInvalid)
        )
    }

    @Test
    fun accountSessionUiState_hasSafeDefaults() {
        val state = AccountSessionUiState()
        assertFalse(state.isVipActive)
        assertFalse(state.isSubscriptionBusy)
        assertEquals("myket", state.appMarket)
    }
}
