package com.example.data.remote

import com.example.BuildConfig
import com.example.billing.AccountUserDto
import com.example.billing.AppNotificationDto
import com.example.billing.BackendBootstrapDto
import com.example.billing.ConnectedDeviceDto
import com.example.billing.RemoteDialogDto
import com.example.billing.SignedEntitlementDto
import com.example.billing.SubscriptionHistoryDto
import com.example.billing.SubscriptionPlanDto
import com.example.data.local.SpamReportEntity
import com.example.data.model.SenderRuleType
import com.example.domain.classifier.UserRuleInput
import com.example.security.SecurityLockHelper
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

data class SubscriptionStatusPayload(
    val entitlement: SignedEntitlementDto,
    val history: List<SubscriptionHistoryDto>
)

data class AccountStatusPayload(
    val user: AccountUserDto,
    val devices: List<ConnectedDeviceDto>
)

data class WelcomeTrialResult(
    val granted: Boolean,
    val days: Int,
    val reason: String? = null,
    val isFirstOnDevice: Boolean = true
)

data class PhoneAuthResult(
    val token: String,
    val user: AccountUserDto,
    val devices: List<ConnectedDeviceDto>,
    val trial: WelcomeTrialResult? = null,
    val entitlement: SignedEntitlementDto? = null,
    val isFirstOnDevice: Boolean = true,
    val deviceAccountsCount: Int = 1
)

data class PromoRedeemResult(
    val codeType: String = "gift_days",
    val bonusDays: Int = 0,
    val discountPercent: Int = 0,
    val discountPlanCode: String? = null,
    val message: String,
    val plans: List<SubscriptionPlanDto> = emptyList(),
    val entitlement: SignedEntitlementDto? = null
)

data class AdSenderBatchItem(
    val sender: String,
    val normalizedSender: String,
    val originalCategory: String = "",
    val reportReasonFa: String = "گزارش سرشماره تبلیغاتی",
    val reportKind: String = "ad_spam",
    val sampleBody: String = ""
)

data class AdSenderBatchSyncResult(
    val total: Int,
    val insertedCount: Int,
    val alreadyCount: Int,
    val bankedCount: Int,
    val blocklistVersion: Int,
    val message: String
)

data class ServerSpamRuleMeta(
    val id: Long,
    val value: String,
    val type: SenderRuleType,
    val reportKind: String = "ad_spam"
)

data class VipBlocklistFetchResult(
    val version: Int,
    val upToDate: Boolean,
    val rules: List<UserRuleInput>,
    val syncIntervalHours: Int = 24,
    val hasMore: Boolean = false,
    val page: Int = 1,
    val totalPages: Int = 1,
    val suspiciousSenders: Set<String> = emptySet(),
    val suspiciousPrefixes: Set<String> = emptySet(),
    val suspiciousKeywords: Set<String> = emptySet(),
    // پیش‌شماره → دسته‌بندی (تعریف مدیر): مثل «9876» → BANK_IMPORTANT
    val categoryPrefixes: Map<String, String> = emptyMap(),
    val ruleMetas: List<ServerSpamRuleMeta> = emptyList(),
    val truncated: Boolean = false
)

class BackendApiException(
    val httpCode: Int,
    val errorCode: String?,
    message: String
) : IllegalStateException(message)

class SepareBackendClient {

    companion object {
        private const val PLACEHOLDER_HOST = "api.example.com"
        private const val DEFAULT_BACKEND_BASE_URL = "https://apktak.ir/APIS/AmessageSms/api/v1"
        private const val MAX_JSON_BYTES = 1_048_576L

        // اشتراک یک OkHttpClient بین همه نمونه‌ها: ساخت کلاینت جدید به‌ازای هر پیامک،
        // هر بار استخر ارتباطات/ترد جدید می‌ساخت و در دریافت پیام در پی (burst) به
        // مصرف حافظه و کندی دامن می‌زد.
        private val sharedOkHttp: OkHttpClient by lazy {
            OkHttpClient.Builder()
                .connectTimeout(10, TimeUnit.SECONDS)
                .readTimeout(15, TimeUnit.SECONDS)
                .writeTimeout(12, TimeUnit.SECONDS)
                .followRedirects(true)
                .followSslRedirects(true)
                .addNetworkInterceptor { chain ->
                    val req = chain.request()
                    if (!req.url.isHttps) {
                        throw IOException("Insecure redirect blocked")
                    }
                    chain.proceed(req)
                }
                .build()
        }
    }

    private val okHttp: OkHttpClient get() = sharedOkHttp

    private fun effectiveBaseUrl(): String {
        val raw = BuildConfig.BACKEND_BASE_URL.trim().trimEnd('/')
        return if (raw.isBlank() || raw.contains(PLACEHOLDER_HOST, ignoreCase = true)) {
            DEFAULT_BACKEND_BASE_URL
        } else {
            raw
        }
    }

    fun isConfigured(): Boolean {
        val raw = effectiveBaseUrl()
        if (raw.isBlank()) return false
        return SecurityLockHelper.validateHttpsEndpointUrl(raw).isSuccess
    }

    private fun resolveEndpoint(route: String, query: Map<String, String> = emptyMap()): Result<String> {
        val base = effectiveBaseUrl()
        if (base.isBlank()) {
            return Result.failure(IllegalStateException("در حال حاضر امکان برقراری ارتباط با سرویس وجود ندارد. لطفاً دقایقی دیگر دوباره تلاش کنید."))
        }
        val cleanBase = SecurityLockHelper.validateHttpsEndpointUrl(base).getOrElse { err ->
            return Result.failure(err)
        }
        val queryStr = if (query.isEmpty()) {
            ""
        } else {
            query.entries.joinToString("&", prefix = "?") { (k, v) ->
                "${URLEncoder.encode(k, "UTF-8")}=${URLEncoder.encode(v, "UTF-8")}"
            }
        }
        return Result.success("$cleanBase/${route.trimStart('/')}$queryStr")
    }

    suspend fun fetchBootstrap(
        versionCode: Int,
        blocklistVersion: Int,
        authToken: String?,
        deviceHash: String,
        hardwareId: String = "",
        guestCode: String = "",
        simPhones: List<String> = emptyList(),
        fullName: String = "",
        sim1Phone: String = "",
        sim2Phone: String = "",
        appMarket: String = "bazaar"
    ): Result<BackendBootstrapDto> = withContext(Dispatchers.IO) {
        val query = linkedMapOf(
            "versionCode" to versionCode.toString(),
            "blocklistVersion" to blocklistVersion.toString(),
            "deviceHash" to deviceHash
        )
        if (hardwareId.isNotBlank()) {
            query["hardwareId"] = hardwareId.trim()
        }
        if (appMarket.isNotBlank()) {
            query["appMarket"] = appMarket.trim().lowercase()
        }
        if (guestCode.isNotBlank()) {
            query["guestCode"] = guestCode.trim().uppercase()
        }
        val cleanSims = simPhones.map { it.trim() }.filter { it.isNotBlank() }.distinct()
        if (cleanSims.isNotEmpty()) {
            query["simPhones"] = cleanSims.joinToString(",")
        }
        if (fullName.isNotBlank()) {
            query["fullName"] = fullName.trim()
        }
        if (sim1Phone.isNotBlank()) {
            query["sim1Phone"] = sim1Phone.trim()
        }
        if (sim2Phone.isNotBlank()) {
            query["sim2Phone"] = sim2Phone.trim()
        }
        val url = resolveEndpoint(
            route = "bootstrap",
            query = query
        ).getOrElse { return@withContext Result.failure(it) }

        executeGet(url, authToken).mapCatching { root ->
            parseBootstrapPayload(root)
        }
    }

    internal fun parseBootstrapPayload(root: JSONObject): BackendBootstrapDto {
        val cfg = root.optJSONObject("config") ?: JSONObject()
        val plansArr = root.optJSONArray("plans") ?: JSONArray()
        val plans = parsePlans(plansArr)
        val dialogObj = root.optJSONObject("remote_dialog")
        val dialog = dialogObj?.let(::parseDialog)
        val entObj = root.optJSONObject("entitlement")
        val entitlement = entObj?.let(::parseEntitlement)
        val notificationsArr = root.optJSONArray("notifications") ?: JSONArray()
        val notifications = parseNotifications(notificationsArr)
        val userObj = root.optJSONObject("user")
        val user = userObj?.let(::parseUser)

        return BackendBootstrapDto(
            serverTimeMs = root.optLong("server_time_ms", System.currentTimeMillis()),
            authState = root.optString("auth_state", "none").ifBlank { "none" },
            authError = root.optString("auth_error").takeIf { it.isNotBlank() && it != "null" },
            welcomeTrialDays = cfg.optInt("welcome_trial_days", 7),
            supportEmail = cfg.optString("support_email", "afrazdeveloper@gmail.com"),
            blocklistVersion = cfg.optInt("blocklist_version", 1),
            blocklistHasUpdate = cfg.optBoolean("blocklist_has_update", false),
            spamSyncIntervalHours = cfg.optInt("spam_sync_interval_hours", 24).coerceIn(1, 720),
            plans = plans,
            remoteDialog = dialog,
            entitlement = entitlement,
            notifications = notifications,
            user = user
        )
    }

    suspend fun registerOrSyncGuest(
        deviceHash: String,
        hardwareId: String = "",
        guestCode: String = "",
        simPhones: List<String> = emptyList(),
        fullName: String = "",
        sim1Phone: String = "",
        sim2Phone: String = "",
        deviceName: String,
        appVersion: String,
        authToken: String? = null,
        appMarket: String = "bazaar"
    ): Result<AccountUserDto> = withContext(Dispatchers.IO) {
        val url = resolveEndpoint("auth/guest").getOrElse { return@withContext Result.failure(it) }
        val payload = JSONObject().apply {
            put("device_hash", deviceHash)
            if (hardwareId.isNotBlank()) put("hardware_id", hardwareId.trim())
            if (appMarket.isNotBlank()) put("app_market", appMarket.trim().lowercase())
            if (guestCode.isNotBlank()) put("guest_code", guestCode.trim().uppercase())
            if (fullName.isNotBlank()) put("full_name", fullName.trim())
            if (sim1Phone.isNotBlank()) put("sim1_phone", sim1Phone.trim())
            if (sim2Phone.isNotBlank()) put("sim2_phone", sim2Phone.trim())
            val mergedSims = (listOf(sim1Phone, sim2Phone) + simPhones)
                .map { it.trim() }
                .filter { it.isNotBlank() }
                .distinct()
            put("sim_phones", JSONArray(mergedSims))
            put("device_name", deviceName)
            put("app_version", appVersion)
        }
        executePost(url, payload, authToken).mapCatching { root ->
            parseUser(root.getJSONObject("user"))
        }
    }

    suspend fun logout(authToken: String): Result<Unit> = withContext(Dispatchers.IO) {
        val url = resolveEndpoint("auth/logout").getOrElse { return@withContext Result.failure(it) }
        executePost(url, JSONObject(), authToken).map { }
    }

    suspend fun loginWithPhone(
        phone: String,
        fullName: String,
        password: String,
        mode: String = "register",
        deviceHash: String,
        hardwareId: String = "",
        appMarket: String = "bazaar",
        deviceName: String,
        appVersion: String,
        guestCode: String = "",
        simPhones: List<String> = emptyList(),
        sim1Phone: String = "",
        sim2Phone: String = ""
    ): Result<PhoneAuthResult> = withContext(Dispatchers.IO) {
        val url = resolveEndpoint("auth/phone").getOrElse { return@withContext Result.failure(it) }
        val payload = JSONObject().apply {
            put("phone", phone.trim())
            if (fullName.isNotBlank()) put("full_name", fullName.trim())
            put("password", password)
            put("mode", mode)
            put("device_hash", deviceHash)
            if (hardwareId.isNotBlank()) put("hardware_id", hardwareId.trim())
            if (appMarket.isNotBlank()) put("app_market", appMarket.trim().lowercase())
            put("device_name", deviceName)
            put("app_version", appVersion)
            if (guestCode.isNotBlank()) put("guest_code", guestCode.trim().uppercase())
            if (sim1Phone.isNotBlank()) put("sim1_phone", sim1Phone.trim())
            if (sim2Phone.isNotBlank()) put("sim2_phone", sim2Phone.trim())
            val cleanSims = (listOf(sim1Phone, sim2Phone) + simPhones)
                .map { it.trim() }
                .filter { it.isNotBlank() }
                .distinct()
            if (cleanSims.isNotEmpty()) put("sim_phones", JSONArray(cleanSims))
        }
        executePost(url, payload, null).mapCatching { root ->
            val token = root.getString("token")
            val user = parseUser(root.getJSONObject("user"))
            val devices = parseDevices(root.optJSONArray("devices"))
            val trialObj = root.optJSONObject("trial")
            val isFirstOnDevice = root.optFlexBool("is_first_on_device", true)
            val deviceAccountsCount = root.optInt("device_accounts_count", 1)
            val trial = trialObj?.let { t ->
                WelcomeTrialResult(
                    granted = t.optBoolean("granted", false),
                    days = t.optInt("days", 0),
                    reason = t.optString("reason").takeIf { it.isNotBlank() && it != "null" },
                    isFirstOnDevice = t.optFlexBool("is_first_on_device", isFirstOnDevice)
                )
            }
            val entitlement = root.optJSONObject("entitlement")?.let(::parseEntitlement)
            PhoneAuthResult(
                token = token,
                user = user,
                devices = devices,
                trial = trial,
                entitlement = entitlement,
                isFirstOnDevice = isFirstOnDevice,
                deviceAccountsCount = deviceAccountsCount
            )
        }
    }

    suspend fun fetchAccountStatus(
        authToken: String,
        deviceHash: String
    ): Result<AccountStatusPayload> = withContext(Dispatchers.IO) {
        val url = resolveEndpoint("account/status", mapOf("deviceHash" to deviceHash))
            .getOrElse { return@withContext Result.failure(it) }
        executeGet(url, authToken).mapCatching { root ->
            val user = parseUser(root.getJSONObject("user"))
            val devices = parseDevices(root.optJSONArray("devices"))
            AccountStatusPayload(user = user, devices = devices)
        }
    }

    suspend fun updateAccountProfile(
        authToken: String,
        fullName: String,
        phone: String,
        email: String = "",
        currentPassword: String = "",
        newPassword: String = ""
    ): Result<AccountUserDto> = withContext(Dispatchers.IO) {
        val url = resolveEndpoint("account/profile").getOrElse { return@withContext Result.failure(it) }
        val payload = JSONObject().apply {
            put("full_name", fullName.trim())
            if (phone.isNotBlank()) put("phone", phone.trim())
            if (email.isNotBlank()) put("email", email.trim())
            if (newPassword.isNotEmpty()) {
                if (currentPassword.isNotEmpty()) put("current_password", currentPassword)
                put("new_password", newPassword)
            }
        }
        executePost(url, payload, authToken).mapCatching { root ->
            parseUser(root.getJSONObject("user"))
        }
    }

    suspend fun fetchSubscriptionStatus(
        deviceHash: String,
        hardwareId: String = "",
        authToken: String? = null,
        guestCode: String = "",
        appMarket: String = "bazaar"
    ): Result<SubscriptionStatusPayload> = withContext(Dispatchers.IO) {
        val query = linkedMapOf("deviceHash" to deviceHash)
        if (hardwareId.isNotBlank()) {
            query["hardwareId"] = hardwareId.trim()
        }
        if (appMarket.isNotBlank()) {
            query["appMarket"] = appMarket.trim().lowercase()
        }
        if (guestCode.isNotBlank()) {
            query["guestCode"] = guestCode.trim().uppercase()
        }
        val url = resolveEndpoint("subscription/status", query)
            .getOrElse { return@withContext Result.failure(it) }
        executeGet(url, authToken).mapCatching { root ->
            val ent = parseEntitlement(root.getJSONObject("entitlement"))
            val histArr = root.optJSONArray("history") ?: JSONArray()
            val history = buildList {
                for (i in 0 until histArr.length()) {
                    val o = histArr.optJSONObject(i) ?: continue
                    add(
                        SubscriptionHistoryDto(
                            id = o.optLong("id", 0L),
                            planCode = o.optString("plan_code"),
                            source = o.optString("source"),
                            status = o.optString("status"),
                            autoRenewing = o.optInt("auto_renewing", 0) == 1 || o.optBoolean("auto_renewing", false),
                            startsAt = o.optString("starts_at"),
                            expiresAt = o.optString("expires_at")
                        )
                    )
                }
            }
            SubscriptionStatusPayload(entitlement = ent, history = history)
        }
    }

    suspend fun revokeDevice(authToken: String, deviceId: Long): Result<Unit> = withContext(Dispatchers.IO) {
        val url = resolveEndpoint("devices/revoke").getOrElse { return@withContext Result.failure(it) }
        executePost(url, JSONObject().put("device_id", deviceId), authToken).map { }
    }

    suspend fun verifyBazaarPurchase(
        authToken: String?,
        planCode: String,
        bazaarSku: String,
        purchaseToken: String,
        orderId: String,
        deviceHash: String,
        hardwareId: String = "",
        developerPayload: String = "",
        appMarket: String = "bazaar"
    ): Result<SignedEntitlementDto> = withContext(Dispatchers.IO) {
        val url = resolveEndpoint("subscription/verify-bazaar").getOrElse { return@withContext Result.failure(it) }
        val payload = JSONObject().apply {
            put("plan_code", planCode)
            put("bazaar_sku", bazaarSku)
            put("purchase_token", purchaseToken)
            put("order_id", orderId)
            put("device_hash", deviceHash)
            if (hardwareId.isNotBlank()) put("hardware_id", hardwareId.trim())
            if (appMarket.isNotBlank()) put("app_market", appMarket.trim().lowercase())
            if (developerPayload.isNotBlank()) put("developer_payload", developerPayload.take(250))
        }
        executePost(url, payload, authToken).mapCatching { root ->
            if (root.optBoolean("owned_by_other_account", false)) {
                val msg = root.optString("message").takeIf { it.isNotBlank() && it != "null" }
                    ?: "این خرید متعلق به حساب کاربری دیگری است و روی این حساب اعمال نمی‌شود."
                throw BackendApiException(
                    httpCode = 409,
                    errorCode = "OWNED_BY_OTHER_ACCOUNT",
                    message = msg
                )
            }
            parseEntitlement(root.getJSONObject("entitlement"))
        }
    }

    suspend fun reportBazaarPurchaseAttempt(
        authToken: String?,
        planCode: String,
        bazaarSku: String,
        attemptStatus: String,
        errorMessage: String = "",
        deviceHash: String = "",
        hardwareId: String = "",
        appMarket: String = "bazaar"
    ): Result<Unit> = withContext(Dispatchers.IO) {
        val url = resolveEndpoint("subscription/report-bazaar-attempt")
            .getOrElse { return@withContext Result.failure(it) }
        val payload = JSONObject().apply {
            put("plan_code", planCode)
            put("bazaar_sku", bazaarSku)
            put("attempt_status", attemptStatus)
            if (errorMessage.isNotBlank()) put("error_message", errorMessage.take(300))
            if (deviceHash.isNotBlank()) put("device_hash", deviceHash)
            if (hardwareId.isNotBlank()) put("hardware_id", hardwareId.trim())
            if (appMarket.isNotBlank()) put("app_market", appMarket.trim().lowercase())
        }
        executePost(url, payload, authToken).map { }
    }

    /**
     * دریافت توکن «تخفیف پویا» برای یک پلن تخفیف‌دار:
     * سرور (با کلید امضای بازار) یک JWT یک‌بارمصرف کوتاه‌عمر می‌سازد که در درگاه
     * پرداخت کافه‌بازار، قیمت واقعی پرداختی را به قیمت تخفیف‌خوردهٔ پنل کاهش می‌دهد.
     * نتیجه: null یعنی «بدون تخفیف پویا» (خرید با قیمت عادی ادامه می‌یابد).
     */
    suspend fun fetchDynamicDiscountToken(
        authToken: String?,
        planCode: String,
        bazaarSku: String,
        deviceHash: String,
        hardwareId: String = "",
        appMarket: String = "bazaar"
    ): Result<String?> = withContext(Dispatchers.IO) {
        val url = resolveEndpoint("subscription/dynamic-discount")
            .getOrElse { return@withContext Result.failure(it) }
        val payload = JSONObject().apply {
            if (planCode.isNotBlank()) put("plan_code", planCode)
            if (bazaarSku.isNotBlank()) put("bazaar_sku", bazaarSku)
            put("device_hash", deviceHash)
            if (hardwareId.isNotBlank()) put("hardware_id", hardwareId.trim())
            if (appMarket.isNotBlank()) put("app_market", appMarket.trim().lowercase())
        }
        executePost(url, payload, authToken).mapCatching { root ->
            if (root.optBoolean("has_discount", false)) {
                root.optString("token").takeIf { it.isNotBlank() && it != "null" }
            } else {
                null
            }
        }
    }

    suspend fun redeemPromoCode(
        authToken: String?,
        promoCode: String,
        deviceHash: String,
        hardwareId: String = "",
        guestCode: String = "",
        appMarket: String = "bazaar"
    ): Result<PromoRedeemResult> = withContext(Dispatchers.IO) {
        val url = resolveEndpoint("subscription/redeem-promo").getOrElse { return@withContext Result.failure(it) }
        val payload = JSONObject().apply {
            put("promo_code", promoCode.trim())
            put("device_hash", deviceHash)
            if (hardwareId.isNotBlank()) put("hardware_id", hardwareId.trim())
            if (appMarket.isNotBlank()) put("app_market", appMarket.trim().lowercase())
            if (guestCode.isNotBlank()) put("guest_code", guestCode.trim().uppercase())
        }
        executePost(url, payload, authToken).mapCatching { root ->
            PromoRedeemResult(
                codeType = root.optString("code_type", "gift_days").ifBlank { "gift_days" },
                bonusDays = root.optInt("bonus_days", 0),
                discountPercent = root.optInt("discount_percent", 0),
                discountPlanCode = root.optString("discount_plan_code").takeIf { it.isNotBlank() && it != "null" },
                message = root.optString("message", "کد با موفقیت اعمال شد."),
                plans = root.optJSONArray("plans")?.let(::parsePlans).orEmpty(),
                entitlement = root.optJSONObject("entitlement")?.let(::parseEntitlement)
            )
        }
    }

    suspend fun submitSpamReport(
        authToken: String?,
        report: SpamReportEntity,
        deviceHash: String = "",
        appMarket: String = "bazaar",
        reportKind: String = ""
    ): SpamReportUploadResult = withContext(Dispatchers.IO) {
        val url = resolveEndpoint("spam/report").getOrElse {
            return@withContext SpamReportUploadResult.EndpointNotConfigured
        }
        val resolvedKind = reportKind.trim().lowercase().takeIf { it == "ad_spam" || it == "suspicious_fraud" }
            ?: if (
                report.originalCategory.equals("SUSPICIOUS", ignoreCase = true) ||
                report.originalCategory.equals("SUSPICIOUS_FRAUD", ignoreCase = true)
            ) {
                "suspicious_fraud"
            } else {
                "ad_spam"
            }
        val payload = JSONObject().apply {
            put("sender", report.sender)
            put("normalizedSender", report.normalizedSender)
            put("sampleBody", report.sampleBody.trim().take(600))
            put("originalCategory", report.originalCategory)
            put("reportReasonFa", report.reportReasonFa)
            put("report_kind", resolvedKind)
            put("reportedAtEpochMs", report.createdAt)
            put("appVersion", BuildConfig.VERSION_NAME)
            if (appMarket.isNotBlank()) put("app_market", appMarket.trim().lowercase())
            if (deviceHash.isNotBlank()) put("device_hash", deviceHash)
        }
        try {
            val req = Request.Builder()
                .url(url)
                .header("Accept", "application/json")
                .apply {
                    if (!authToken.isNullOrBlank()) {
                        header("Authorization", "Bearer $authToken")
                    }
                }
                .post(payload.toString().toRequestBody("application/json; charset=utf-8".toMediaType()))
                .build()
            okHttp.newCall(req).execute().use { resp ->
                val rawResp = resp.body?.string().orEmpty()
                if (resp.isSuccessful) {
                    val (alreadyRegistered, serverMessage) =
                        SpamReportRemoteClient.parseSpamReportServerResponse(rawResp)
                    SpamReportUploadResult.Uploaded(
                        httpCode = resp.code,
                        alreadyRegistered = alreadyRegistered,
                        serverMessage = serverMessage
                    )
                } else {
                    val errMsg = runCatching {
                        JSONObject(rawResp).optString("error")
                            .takeIf { it.isNotBlank() && it != "null" }
                    }.getOrNull() ?: "خطای سرور (${resp.code})"
                    SpamReportUploadResult.Failed(resp.code, errMsg)
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: IOException) {
            SpamReportUploadResult.Failed(null, "عدم اتصال به سرور گزارش اسپم")
        } catch (e: Exception) {
            SpamReportUploadResult.Failed(null, e.localizedMessage ?: "خطا در ارسال گزارش")
        }
    }

    suspend fun submitSpamSendersBatch(
        authToken: String?,
        senders: List<AdSenderBatchItem>,
        deviceHash: String = "",
        appMarket: String = "bazaar"
    ): Result<AdSenderBatchSyncResult> = withContext(Dispatchers.IO) {
        if (senders.isEmpty()) {
            return@withContext Result.success(
                AdSenderBatchSyncResult(
                    total = 0,
                    insertedCount = 0,
                    alreadyCount = 0,
                    bankedCount = 0,
                    blocklistVersion = 1,
                    message = ""
                )
            )
        }
        val url = resolveEndpoint("spam/report-senders").getOrElse {
            return@withContext Result.failure(it)
        }
        val sendersArr = JSONArray().apply {
            senders.take(50).forEach { item ->
                val resolvedKind = if (
                    item.reportKind.equals("suspicious_fraud", ignoreCase = true) ||
                    item.originalCategory.equals("SUSPICIOUS", ignoreCase = true) ||
                    item.originalCategory.equals("SUSPICIOUS_FRAUD", ignoreCase = true)
                ) {
                    "suspicious_fraud"
                } else {
                    "ad_spam"
                }
                put(
                    JSONObject().apply {
                        put("sender", item.sender)
                        put("normalizedSender", item.normalizedSender)
                        if (item.originalCategory.isNotBlank()) {
                            put("originalCategory", item.originalCategory)
                        }
                        if (item.reportReasonFa.isNotBlank()) {
                            put("reportReasonFa", item.reportReasonFa)
                        }
                        if (item.sampleBody.isNotBlank()) {
                            put("sampleBody", item.sampleBody.trim().take(600))
                        }
                        put("report_kind", resolvedKind)
                        put("appVersion", BuildConfig.VERSION_NAME)
                    }
                )
            }
        }
        val payload = JSONObject().apply {
            put("senders", sendersArr)
            if (appMarket.isNotBlank()) put("app_market", appMarket.trim().lowercase())
            if (deviceHash.isNotBlank()) put("device_hash", deviceHash)
        }
        executePost(url, payload, authToken).mapCatching { root ->
            AdSenderBatchSyncResult(
                total = root.optInt("total", senders.size),
                insertedCount = root.optInt("inserted_count", 0),
                alreadyCount = root.optInt("already_count", 0),
                bankedCount = root.optInt("banked_count", 0),
                blocklistVersion = root.optInt("blocklist_version", 1),
                message = root.optString("message", "")
            )
        }
    }

    suspend fun fetchVipBlocklist(
        authToken: String?,
        deviceHash: String,
        sinceVersion: Int
    ): Result<VipBlocklistFetchResult> = withContext(Dispatchers.IO) {
        val allRules = mutableListOf<UserRuleInput>()
        val allRuleMetas = mutableListOf<ServerSpamRuleMeta>()
        val suspiciousSenders = linkedSetOf<String>()
        val suspiciousPrefixes = linkedSetOf<String>()
        val categoryPrefixes = linkedMapOf<String, String>()
        val suspiciousKeywords = linkedSetOf<String>()
        var latestVersion = 1
        var isUpToDate = false
        var intervalHours = 24
        var currentPage = 1
        var totalPages = 1
        var hasMore: Boolean
        var hitPageCap = false

        do {
            val url = resolveEndpoint(
                route = "spam/blocklist",
                query = mapOf(
                    "deviceHash" to deviceHash,
                    "since_version" to sinceVersion.toString(),
                    "page" to currentPage.toString(),
                    "per_page" to "50"
                )
            ).getOrElse { return@withContext Result.failure(it) }

            val root = executeGet(url, authToken).getOrElse {
                return@withContext Result.failure(it)
            }

            latestVersion = root.optInt("version", 1)
            isUpToDate = root.optBoolean("up_to_date", false)
            intervalHours = root.optInt("sync_interval_hours", 24).coerceIn(1, 720)
            totalPages = root.optInt("total_pages", 1).coerceAtLeast(1)
            hasMore = root.optBoolean("has_more", false)

            val rulesMetaArr = root.optJSONArray("rules_meta")
            if (rulesMetaArr != null) {
                for (i in 0 until rulesMetaArr.length()) {
                    val entry = rulesMetaArr.optJSONObject(i) ?: continue
                    val id = entry.optLong("id", 0L)
                    val v = entry.optString("value").trim()
                    if (v.isEmpty()) continue
                    val rawType = entry.optString("rule_type").trim().uppercase()
                    val ruleType = when (rawType) {
                        "PREFIX_BLOCK" -> SenderRuleType.PREFIX_BLOCK
                        "KEYWORD_BLOCK" -> SenderRuleType.KEYWORD_BLOCK
                        else -> SenderRuleType.BLACKLIST
                    }
                    val reportKind = entry.optString("report_kind", "ad_spam").trim().lowercase()
                        .takeIf { it == "suspicious_fraud" } ?: "ad_spam"
                    allRuleMetas.add(
                        ServerSpamRuleMeta(
                            id = id,
                            value = v,
                            type = ruleType,
                            reportKind = reportKind
                        )
                    )
                }
            }

            val senders = root.optJSONArray("senders")
            if (senders != null) {
                for (i in 0 until senders.length()) {
                    val v = senders.optString(i).trim()
                    if (v.isNotEmpty()) allRules.add(UserRuleInput(v, SenderRuleType.BLACKLIST))
                }
            }
            val prefixes = root.optJSONArray("prefixes")
            if (prefixes != null) {
                for (i in 0 until prefixes.length()) {
                    val v = prefixes.optString(i).trim()
                    if (v.isNotEmpty()) allRules.add(UserRuleInput(v, SenderRuleType.PREFIX_BLOCK))
                }
            }
            val keywords = root.optJSONArray("keywords")
            if (keywords != null) {
                for (i in 0 until keywords.length()) {
                    val v = keywords.optString(i).trim()
                    if (v.isNotEmpty()) allRules.add(UserRuleInput(v, SenderRuleType.KEYWORD_BLOCK))
                }
            }

            val suspSenders = root.optJSONArray("suspicious_senders")
            if (suspSenders != null) {
                for (i in 0 until suspSenders.length()) {
                    val v = suspSenders.optString(i).trim()
                    if (v.isNotEmpty()) suspiciousSenders.add(v)
                }
            }
            val suspPrefixes = root.optJSONArray("suspicious_prefixes")
            if (suspPrefixes != null) {
                for (i in 0 until suspPrefixes.length()) {
                    val v = suspPrefixes.optString(i).trim()
                    if (v.isNotEmpty()) suspiciousPrefixes.add(v)
                }
            }
            val suspKeywords = root.optJSONArray("suspicious_keywords")
            if (suspKeywords != null) {
                for (i in 0 until suspKeywords.length()) {
                    val v = suspKeywords.optString(i).trim()
                    if (v.isNotEmpty()) suspiciousKeywords.add(v)
                }
            }
            val catRules = root.optJSONArray("category_rules")
            if (catRules != null) {
                for (i in 0 until catRules.length()) {
                    val entry = catRules.optJSONObject(i) ?: continue
                    val prefix = entry.optString("prefix").trim()
                    val category = entry.optString("category").trim().uppercase()
                    if (prefix.isNotEmpty() && category.isNotEmpty()) {
                        categoryPrefixes[prefix] = category
                    }
                }
            }

            if (isUpToDate || !hasMore || currentPage >= totalPages) {
                break
            }
            if (currentPage >= 200) {
                hitPageCap = true
                break
            }
            currentPage++
        } while (true)

        Result.success(
            VipBlocklistFetchResult(
                version = latestVersion,
                upToDate = isUpToDate,
                rules = allRules,
                syncIntervalHours = intervalHours,
                hasMore = false,
                page = currentPage,
                totalPages = totalPages,
                suspiciousSenders = suspiciousSenders,
                suspiciousPrefixes = suspiciousPrefixes,
                suspiciousKeywords = suspiciousKeywords,
                categoryPrefixes = categoryPrefixes,
                ruleMetas = allRuleMetas,
                truncated = hitPageCap
            )
        )
    }

    suspend fun ackRemoteDialog(dialogId: Long, deviceHash: String = "") {
        withContext(Dispatchers.IO) {
            val url = resolveEndpoint("dialog/ack").getOrNull() ?: return@withContext
            runCatching {
                val payload = JSONObject().apply {
                    put("dialog_id", dialogId)
                    if (deviceHash.isNotBlank()) put("device_hash", deviceHash)
                }
                executePost(url, payload, null)
            }
        }
    }

    suspend fun ackNotifications(
        authToken: String?,
        deviceHash: String,
        deliveredIds: List<Long>,
        readIds: List<Long>
    ): Result<Unit> = withContext(Dispatchers.IO) {
        if (deviceHash.isBlank() || (deliveredIds.isEmpty() && readIds.isEmpty())) {
            return@withContext Result.success(Unit)
        }
        val url = resolveEndpoint("notifications/ack").getOrElse { return@withContext Result.failure(it) }
        val payload = JSONObject().apply {
            put("device_hash", deviceHash)
            put("delivered_ids", JSONArray(deliveredIds.filter { it > 0L }.distinct().take(50)))
            put("read_ids", JSONArray(readIds.filter { it > 0L }.distinct().take(50)))
        }
        executePost(url, payload, authToken).map { }
    }

    private fun executeGet(url: String, authToken: String?): Result<JSONObject> {
        val req = Request.Builder()
            .url(url)
            .header("Accept", "application/json")
            .apply {
                if (!authToken.isNullOrBlank()) header("Authorization", "Bearer $authToken")
            }
            .get()
            .build()
        return executeCall(req)
    }

    private fun executePost(url: String, body: JSONObject, authToken: String?): Result<JSONObject> {
        val req = Request.Builder()
            .url(url)
            .header("Accept", "application/json")
            .apply {
                if (!authToken.isNullOrBlank()) header("Authorization", "Bearer $authToken")
            }
            .post(body.toString().toRequestBody("application/json; charset=utf-8".toMediaType()))
            .build()
        return executeCall(req)
    }

    private fun executeCall(req: Request): Result<JSONObject> {
        return try {
            okHttp.newCall(req).execute().use { resp ->
                val body = resp.body ?: return Result.failure(IllegalStateException("پاسخ سرور خالی است."))
                val source = body.source()
                source.request(MAX_JSON_BYTES + 1)
                if (source.buffer.size > MAX_JSON_BYTES) {
                    return Result.failure(IllegalStateException("حجم پاسخ سرور غیرمجاز است."))
                }
                val raw = body.string()
                val json = runCatching { JSONObject(raw) }.getOrNull()
                    ?: return Result.failure(IllegalStateException("در حال حاضر امکان برقراری ارتباط با سرویس وجود ندارد. لطفاً دوباره تلاش کنید."))
                if (!resp.isSuccessful || !json.optBoolean("ok", resp.isSuccessful)) {
                    val errMsg = json.optString("error").takeIf { it.isNotBlank() && it != "null" }
                        ?: "خطا در برقراری ارتباط با سرویس. لطفاً دقایقی دیگر دوباره تلاش کنید."
                    val errCode = json.optString("code").takeIf { it.isNotBlank() && it != "null" }
                    return Result.failure(BackendApiException(resp.code, errCode, errMsg))
                }
                Result.success(json)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: IOException) {
            Result.failure(IllegalStateException("خطا در برقراری ارتباط با سرویس. اتصال اینترنت را بررسی کنید."))
        } catch (_: Exception) {
            Result.failure(IllegalStateException("خطای غیرمنتظره در ارتباط با سرویس. لطفاً دوباره تلاش کنید."))
        }
    }

    private fun parseUser(o: JSONObject): AccountUserDto = AccountUserDto(
        id = o.optLong("id", 0L),
        email = o.optString("email").takeIf { it.isNotBlank() && it != "null" },
        phone = o.optString("phone").takeIf { it.isNotBlank() && it != "null" },
        fullName = o.optString("full_name").takeIf { it.isNotBlank() && it != "null" },
        avatarUrl = o.optString("avatar_url").takeIf { it.isNotBlank() && it != "null" },
        authProvider = o.optString("auth_provider", "phone").ifBlank { "phone" },
        isGuest = o.optInt("is_guest", 0) == 1 || o.optBoolean("is_guest", false),
        guestCode = o.optString("guest_code").takeIf { it.isNotBlank() && it != "null" },
        upgradedAt = o.optString("upgraded_at").takeIf { it.isNotBlank() && it != "null" },
        sim1Phone = o.optString("sim1_phone").takeIf { it.isNotBlank() && it != "null" },
        sim2Phone = o.optString("sim2_phone").takeIf { it.isNotBlank() && it != "null" },
        appMarket = o.optString("app_market", "bazaar").ifBlank { "bazaar" }
    )

    private fun parseDevices(devArr: JSONArray?): List<ConnectedDeviceDto> = buildList {
        if (devArr == null) return@buildList
        for (i in 0 until devArr.length()) {
            val o = devArr.optJSONObject(i) ?: continue
            add(
                ConnectedDeviceDto(
                    id = o.optLong("id", 0L),
                    deviceName = o.optString("device_name", "Android"),
                    appVersion = o.optString("app_version", "1.0"),
                    lastSeenAt = o.optString("last_seen_at"),
                    isCurrent = o.optInt("is_current", 0) == 1 || o.optBoolean("is_current", false),
                    appMarket = o.optString("app_market", "bazaar").ifBlank { "bazaar" }
                )
            )
        }
    }

    private fun parseEntitlement(o: JSONObject): SignedEntitlementDto = SignedEntitlementDto(
        userId = o.optLong("user_id", 0L),
        deviceHash = o.optString("device_hash"),
        tier = o.optString("tier", "FREE"),
        isVip = o.optBoolean("is_vip", false),
        planCode = o.optString("plan_code", "free"),
        source = o.optString("source", "none"),
        autoRenewing = o.optBoolean("auto_renewing", false),
        expiresAtMs = o.optLong("expires_at_ms", 0L),
        remainingDays = o.optInt("remaining_days", 0),
        serverTimeMs = o.optLong("server_time_ms", 0L),
        offlineGraceHours = o.optInt("offline_grace_hours", 72),
        signature = o.optString("signature"),
        // v1.9.19: تفکیک «روز خریداری‌شده + روز هدیه» — فیلدهای غیرامضاشده برای نمایش؛
        // سرورهای قدیمی‌تر این کلیدها را نمی‌فرستند → صفر → همان نمایش قبلی
        giftDays = o.optInt("gift_days", 0),
        paidDays = o.optInt("paid_days", 0)
    )

    private fun parsePlans(arr: JSONArray): List<SubscriptionPlanDto> = buildList {
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            val featArr = o.optJSONArray("features")
            val features = buildList {
                if (featArr != null) {
                    for (j in 0 until featArr.length()) {
                        val f = featArr.optString(j).trim()
                        if (f.isNotEmpty()) add(f)
                    }
                }
            }
            add(
                SubscriptionPlanDto(
                    code = o.optString("code"),
                    titleFa = o.optString("title_fa"),
                    subtitleFa = o.optString("subtitle_fa"),
                    durationDays = o.optInt("duration_days", 30),
                    bazaarSku = o.optString("bazaar_sku"),
                    basePriceToman = o.optLong("base_price_toman", 0L),
                    discountPercent = o.optInt("discount_percent", 0),
                    finalPriceToman = o.optLong("final_price_toman", 0L),
                    badgeText = o.optString("badge_text").takeIf { it.isNotBlank() && it != "null" },
                    features = features,
                    isFeatured = o.optBoolean("is_featured", false)
                )
            )
        }
    }

    private fun parseDialog(o: JSONObject): RemoteDialogDto = RemoteDialogDto(
        id = o.optLong("id", 0L),
        title = o.optString("title"),
        body = o.optString("body"),
        dialogType = o.optString("dialog_type", "info"),
        isMandatory = o.optBoolean("is_mandatory", false),
        dismissible = o.optBoolean("dismissible", true),
        ctaText = o.optString("cta_text").takeIf { it.isNotBlank() && it != "null" },
        ctaUrl = o.optString("cta_url").takeIf { it.isNotBlank() && it != "null" },
        promoCode = o.optString("promo_code").takeIf { it.isNotBlank() && it != "null" }
    )

    internal fun parseNotifications(arr: JSONArray): List<AppNotificationDto> = buildList {
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            val id = o.optLong("id", 0L)
            val title = o.optString("title").trim()
            val body = o.optString("body").trim()
            if (id <= 0L || title.isEmpty() || body.isEmpty()) continue
            val channelRaw = o.optString("delivery_channel", "both").trim().ifBlank { "both" }
            val channel = if (channelRaw in setOf("push", "in_app", "both")) channelRaw else "both"
            val showPush = o.optFlexBool("show_push", channel != "in_app")
            val showDashboard = o.optFlexBool("show_dashboard", channel != "push")
            val showInApp = o.optFlexBool("show_in_app", channel != "push")
            val resolvedChannel = when {
                showPush && (showDashboard || showInApp) -> "both"
                showPush -> "push"
                else -> "in_app"
            }
            val prioRaw = o.optString("priority", "high").trim().ifBlank { "high" }
            val priority = if (prioRaw == "normal") "normal" else "high"
            val bannerRaw = o.optString("banner_style", "card").trim().ifBlank { "card" }
            val bannerStyle = if (bannerRaw in setOf("card", "highlight", "minimal")) bannerRaw else "card"
            val soundEnabled = o.optFlexBool("sound_enabled", true)
            val dismissible = o.optFlexBool("dismissible", true)
            add(
                AppNotificationDto(
                    id = id,
                    title = title,
                    body = body,
                    notifType = o.optString("notif_type", "info").ifBlank { "info" },
                    deliveryChannel = resolvedChannel,
                    showPush = showPush,
                    showDashboard = showDashboard,
                    showInApp = showInApp,
                    priority = priority,
                    soundEnabled = soundEnabled,
                    bannerStyle = bannerStyle,
                    dismissible = dismissible,
                    actionText = o.optString("action_text").takeIf { it.isNotBlank() && it != "null" },
                    actionUrl = o.optString("action_url").takeIf { it.isNotBlank() && it != "null" },
                    promoCode = o.optString("promo_code").takeIf { it.isNotBlank() && it != "null" },
                    createdAt = o.optString("created_at"),
                    isRead = o.optFlexBool("is_read", false)
                )
            )
        }
    }

    private fun JSONObject.optFlexBool(key: String, default: Boolean): Boolean {
        val v = opt(key) ?: return default
        return when (v) {
            is Boolean -> v
            is Number -> v.toInt() != 0
            is String -> v.trim().let {
                when {
                    it == "1" || it.equals("true", ignoreCase = true) -> true
                    it == "0" || it.equals("false", ignoreCase = true) -> false
                    else -> default
                }
            }
            else -> default
        }
    }
}
