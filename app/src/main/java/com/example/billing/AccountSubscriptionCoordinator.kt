package com.example.billing

import android.Manifest
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.SystemClock
import androidx.core.app.NotificationChannelCompat
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import androidx.activity.result.ActivityResultRegistry
import com.example.BuildConfig
import com.example.data.local.UserPreferencesRepository
import com.example.data.local.UserSettings
import com.example.data.remote.BackendApiException
import com.example.data.remote.SepareBackendClient
import com.example.data.repository.SmsRepository
import com.example.sms.AdAutoDeleteManager
import com.example.sms.AppRemoteNotificationManager
import com.example.sms.DefaultSmsHelper
import com.example.sms.PermissionStatusSnapshot
import com.example.sms.SimCardHelper
import com.example.sms.SpamBankSyncScheduler
import ir.cafebazaar.poolakey.entity.PurchaseInfo
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicReference
import kotlin.coroutines.resume

data class CloudSpamBankSyncUiState(
    val isRunning: Boolean = false,
    val stageFa: String = "",
    val progress: Float = 0f
)

internal fun cloudSpamBankSyncProgressForStage(stageFa: String): Float {
    return when {
        stageFa.contains("دریافت تازه‌ترین بانک") -> 0.12f
        stageFa.contains("افزودن قوانین تازه") -> 0.30f
        stageFa.contains("بررسی گزارش‌های") -> 0.48f
        stageFa.contains("ارسال گزارش‌های تازه") -> 0.64f
        stageFa.contains("همگام‌سازی سرشماره‌ها") -> {
            val counts = Regex("""\((\d+)\s*/\s*(\d+)\)""").find(stageFa)
            val done = counts?.groupValues?.getOrNull(1)?.toFloatOrNull()
            val total = counts?.groupValues?.getOrNull(2)?.toFloatOrNull()
            if (done != null && total != null && total > 0f) {
                0.68f + (done / total).coerceIn(0f, 1f) * 0.26f
            } else {
                0.78f
            }
        }
        stageFa.contains("نهایی‌سازی") -> 0.96f
        stageFa.contains("کامل شد") || stageFa.contains("تکمیل شد") -> 1f
        else -> 0.04f
    }
}

class AccountSubscriptionCoordinator(
    private val context: Context,
    private val scope: CoroutineScope,
    private val prefsRepo: UserPreferencesRepository,
    private val repository: SmsRepository,
    private val backendClient: SepareBackendClient = SepareBackendClient(),
    private val billingManager: BazaarBillingManager = BazaarBillingManager(context),
    private val onNotify: suspend (String) -> Unit
) {
    private val deviceHash: String by lazy { EntitlementSecurity.computeDeviceHash(context) }
    private val persistentHardwareId: String by lazy { EntitlementSecurity.computePersistentHardwareId(context) }
    private val appMarket: String by lazy { AppMarketHelper.detectAppMarket(context) }
    private val isBootstrapping = AtomicBoolean(false)
    private val isRegisteringGuest = AtomicBoolean(false)
    private val isRestoringPurchases = AtomicBoolean(false)
    private val pendingForcedSubscriptionRefresh = AtomicBoolean(false)
    private val cloudSpamBankSyncMutex = Mutex()
    @Volatile
    private var lastBootstrapSuccessElapsedMs: Long = 0L
    @Volatile
    private var attemptedStartupAutoRestore: Boolean = false
    /** SKU جریان خریدی که هنوز نتیجهٔ درگاه را نگرفته‌ایم (برای بازیابی در foreground). */
    @Volatile
    private var awaitingBazaarOutcomeSku: String? = null
    @Volatile
    private var awaitingBazaarOutcomeAtMs: Long = 0L

    fun hasCompletedInitialGuestGate(
        s: UserSettings,
        snap: PermissionStatusSnapshot = DefaultSmsHelper.getPermissionSnapshot(context)
    ): Boolean {
        if (s.isAccountLoggedIn) return true
        if (!s.onboardingCompleted) return false
        if (s.guestUserId > 0L || s.guestSimRegistered) return true
        return snap.hasSimReadPermissions
    }

    companion object {
        private const val BOOTSTRAP_COOLDOWN_MS = 5L * 60_000L
        private val TERMINAL_BAZAAR_VERIFY_CODES = setOf(
            "SKU_MISMATCH",
            "BAZAAR_INVALID_PURCHASE",
            "PURCHASE_TOKEN_REPLAY_BLOCKED",
            "SUBSCRIPTION_EXPIRED",
            "OWNED_BY_OTHER_ACCOUNT"
        )
        private val NON_TERMINAL_BAZAAR_AUTH_CODES = setOf(
            "BAZAAR_FORBIDDEN",
            "BAZAAR_AUTH_FAILED",
            "BAZAAR_NOT_CONFIGURED",
            "BAZAAR_NETWORK_ERROR",
            "BAZAAR_UPSTREAM_ERROR"
        )

        private val LEAKED_INTERNAL_TERMS = listOf(
            "پنل",
            "پیشخان",
            "oauth",
            "refresh token",
            "client id",
            "client secret",
            "package name",
            "sku",
            "hmac",
            "rsa",
            "poolakey",
            "رفع مسدودی",
            "خریدهای کافه‌بازار",
            "exception",
            "stacktrace",
            "curl",
            "http "
        )

        internal fun containsInternalOrAdminDetails(text: String): Boolean {
            if (text.isBlank()) return false
            val lower = text.lowercase()
            return LEAKED_INTERNAL_TERMS.any { lower.contains(it) }
        }

        internal fun sanitizeUserFacingError(
            raw: String?,
            fallback: String = "خطا در برقراری ارتباط با سرویس. لطفاً دقایقی دیگر دوباره تلاش کنید."
        ): String {
            val clean = raw?.trim().orEmpty()
            if (clean.isEmpty() || containsInternalOrAdminDetails(clean)) {
                return fallback
            }
            return clean
        }

        internal fun isBazaarAuthOrConfigFailure(err: Throwable?): Boolean {
            val apiErr = err as? BackendApiException ?: return false
            if (apiErr.httpCode == 403 || apiErr.httpCode == 401) return true
            if (apiErr.errorCode in NON_TERMINAL_BAZAAR_AUTH_CODES) return true
            val msg = apiErr.message.orEmpty()
            return msg.contains("(کد 403") || msg.contains("(403)") || msg.contains("403")
        }

        internal fun formatBazaarVerifyErrorMessage(err: Throwable?): String {
            val apiErr = err as? BackendApiException
            if (apiErr != null) {
                return when (apiErr.errorCode) {
                    "PURCHASE_TOKEN_REPLAY_BLOCKED" ->
                        "این خرید قبلاً لغو یا بازپرداخت شده است و امکان بازیابی آن وجود ندارد."
                    "ACCOUNT_BANNED", "DEVICE_REVOKED" ->
                        "امکان استفاده از این حساب یا دستگاه وجود ندارد. لطفاً با پشتیبانی تماس بگیرید."
                    "OWNED_BY_OTHER_ACCOUNT" ->
                        sanitizeUserFacingError(
                            apiErr.message,
                            "این اشتراک به حساب کاربری دیگری متصل است. لطفاً با همان حساب وارد شوید."
                        )
                    "SUBSCRIPTION_EXPIRED" ->
                        "مهلت این اشتراک به پایان رسیده است."
                    "BAZAAR_INVALID_PURCHASE", "BAZAAR_NOT_FOUND", "SKU_MISMATCH" ->
                        if (isBazaarAuthOrConfigFailure(err)) {
                            "رسید خرید شما ثبت شد، اما تایید نهایی در حال حاضر با اختلال موقت روبه‌رو شده است. لطفاً دقایقی دیگر دوباره «تلاش مجدد تایید» را بزنید."
                        } else {
                            "اطلاعات این خرید در کافه‌بازار معتبر شناخته نشد."
                        }
                    else -> if (isBazaarAuthOrConfigFailure(err)) {
                        "رسید خرید شما ثبت شد، اما تایید نهایی در حال حاضر با اختلال موقت روبه‌رو شده است. لطفاً دقایقی دیگر دوباره «تلاش مجدد تایید» را بزنید."
                    } else {
                        sanitizeUserFacingError(
                            apiErr.message,
                            "در حال حاضر امکان تایید خرید وجود ندارد. لطفاً دقایقی دیگر دوباره تلاش کنید."
                        )
                    }
                }
            }
            return sanitizeUserFacingError(
                err?.message,
                "خطا در تایید خرید. لطفاً اتصال اینترنت را بررسی کرده و دوباره تلاش کنید."
            )
        }
    }

    @Volatile
    private var bazaarInstalledCached: Boolean? = null

    private val entitlementDecodeLock = Any()
    @Volatile
    private var lastEncodedEntitlementJson: String? = null
    @Volatile
    private var lastDecodedEntitlementDto: SignedEntitlementDto? = null
    @Volatile
    private var lastEncodedPlansJson: String? = null
    @Volatile
    private var lastDecodedPlansDto: List<SubscriptionPlanDto> = emptyList()

    private fun decodeEntitlementMemoized(rawJson: String): SignedEntitlementDto? {
        if (rawJson.isBlank()) return null
        if (rawJson == lastEncodedEntitlementJson) {
            return lastDecodedEntitlementDto
        }
        return synchronized(entitlementDecodeLock) {
            if (rawJson == lastEncodedEntitlementJson) {
                lastDecodedEntitlementDto
            } else {
                EntitlementSecurity.decodeEntitlement(rawJson).also { decoded ->
                    lastDecodedEntitlementDto = decoded
                    lastEncodedEntitlementJson = rawJson
                }
            }
        }
    }

    private fun decodePlansMemoized(rawJson: String): List<SubscriptionPlanDto> {
        if (rawJson.isBlank()) return emptyList()
        if (rawJson == lastEncodedPlansJson) {
            return lastDecodedPlansDto
        }
        return synchronized(entitlementDecodeLock) {
            if (rawJson == lastEncodedPlansJson) {
                lastDecodedPlansDto
            } else {
                EntitlementSecurity.decodePlans(rawJson).also { decoded ->
                    lastDecodedPlansDto = decoded
                    lastEncodedPlansJson = rawJson
                }
            }
        }
    }

    private val _state = MutableStateFlow(
        AccountSessionUiState(
            isBackendConfigured = backendClient.isConfigured(),
            isBazaarInstalled = false,
            appMarket = AppMarketHelper.defaultMarket()
        )
    )
    val state: StateFlow<AccountSessionUiState> = _state.asStateFlow()

    private val _cloudSpamBankSyncState = MutableStateFlow(CloudSpamBankSyncUiState())
    val cloudSpamBankSyncState: StateFlow<CloudSpamBankSyncUiState> = _cloudSpamBankSyncState.asStateFlow()

    init {
        scope.launch(Dispatchers.Default) {
            bazaarInstalledCached = BazaarBillingManager.isBazaarInstalled(context)
            prefsRepo.settingsFlow.collect { s ->
                recomputeFromSettings(s)
            }
        }
    }

    private fun existingGuestCodeOrNull(existingSettings: UserSettings? = null): String {
        return existingSettings?.guestCode?.takeIf { EntitlementSecurity.isValidGuestCode(it) }
            ?: prefsRepo.getGuestCodeSync().takeIf { EntitlementSecurity.isValidGuestCode(it) }
            ?: ""
    }

    private fun evaluateCurrentEntitlement(s: UserSettings): EntitlementEvaluation {
        val cachedEntitlement = decodeEntitlementMemoized(s.signedEntitlementJson)
        return EntitlementSecurity.evaluateEntitlementTrust(
            entitlement = cachedEntitlement,
            currentDeviceHash = deviceHash,
            lastSyncWallMs = s.lastEntitlementSyncWallMs,
            lastSyncElapsedMs = s.lastEntitlementSyncElapsedMs
        )
    }

    private suspend fun onVipStateSynced(isVip: Boolean) {
        if (isVip) {
            runCatching { AdAutoDeleteManager.scheduleNextCleanup(context) }
        }
    }

    private fun recomputeFromSettings(s: UserSettings) {
        val cachedEntitlement = decodeEntitlementMemoized(s.signedEntitlementJson)
        val eval = EntitlementSecurity.evaluateEntitlementTrust(
            entitlement = cachedEntitlement,
            currentDeviceHash = deviceHash,
            lastSyncWallMs = s.lastEntitlementSyncWallMs,
            lastSyncElapsedMs = s.lastEntitlementSyncElapsedMs
        )
        val cachedPlans = decodePlansMemoized(s.cachedPlansJson)
        val loggedUser = if (s.isAccountLoggedIn) {
            AccountUserDto(
                id = s.accountUserId,
                email = s.accountEmail.takeIf { it.isNotBlank() },
                phone = s.accountPhone.takeIf { it.isNotBlank() },
                fullName = s.accountFullName.takeIf { it.isNotBlank() },
                avatarUrl = s.accountAvatarUrl.takeIf { it.isNotBlank() },
                authProvider = s.accountAuthProvider.ifBlank { "phone" },
                isGuest = false,
                guestCode = s.guestCode.takeIf { it.isNotBlank() },
                upgradedAt = s.accountUpgradedAt.takeIf { it.isNotBlank() },
                appMarket = s.accountAppMarket.ifBlank { appMarket }
            )
        } else {
            null
        }
        val effectiveGuestCode = s.guestCode
            .takeIf { EntitlementSecurity.isValidGuestCode(it) }
            ?: prefsRepo.getGuestCodeSync().takeIf { EntitlementSecurity.isValidGuestCode(it) }
            ?: ""

        val bazaarInstalled = bazaarInstalledCached ?: BazaarBillingManager.isBazaarInstalled(context).also {
            bazaarInstalledCached = it
        }
        _state.update { curr ->
            val filteredDialog = curr.activeRemoteDialog?.takeIf { d ->
                d.isMandatory || d.id !in s.dismissedDialogIds
            }
            curr.copy(
                isBackendConfigured = backendClient.isConfigured(),
                isBazaarInstalled = bazaarInstalled,
                appMarket = appMarket,
                isLoggedIn = s.isAccountLoggedIn,
                isGuestUser = !s.isAccountLoggedIn,
                guestUserId = s.guestUserId,
                guestSim1 = s.guestSim1,
                guestSim2 = s.guestSim2,
                guestCode = effectiveGuestCode.ifBlank { curr.guestCode },
                user = loggedUser,
                entitlement = cachedEntitlement,
                isVipActive = eval.isVipActive,
                vipRemainingDays = eval.remainingDays,
                vipGiftDays = cachedEntitlement?.giftDays ?: 0,
                vipPaidDays = cachedEntitlement?.paidDays ?: 0,
                isOfflineGraceActive = eval.isOfflineGraceActive,
                clockTamperDetected = eval.clockTamperDetected,
                entitlementStatusReason = eval.reasonFa,
                welcomeTrialDays = s.welcomeTrialDays,
                spamSyncIntervalHours = s.spamSyncIntervalHours,
                plans = cachedPlans,
                hasPendingBazaarVerification = s.pendingBazaarPurchaseJson.isNotBlank(),
                activeRemoteDialog = filteredDialog
            )
        }

        // تشخیص پایان اشتراک: با فعال‌بودن اشتراک قبلی و تمام‌شدن مهلت، یک‌باره اعلان داده
        // می‌شود؛ امکانات پولی با isVipActive=false خودکار قفل می‌شوند.
        if (cachedEntitlement != null && cachedEntitlement.isVip && !eval.isVipActive) {
            notifyVipExpiryOnce(cachedEntitlement)
        } else if (eval.isVipActive) {
            resetVipExpiryNotifyMarker()
        }
    }

    private val expiryNotifyPrefs by lazy {
        context.getSharedPreferences("separe_vip_expiry_notify", Context.MODE_PRIVATE)
    }

    /**
     * اعلان یک‌باره‌ی پایان اشتراک ویژه: روزهای اشتراک هر روز کم می‌شوند و با رسیدن به
     * انتهای مهلت، این اعلان فقط یک بار نمایش داده می‌شود و امکانات پولی قفل می‌شوند
     * (isVipActive = false). با فعال‌شدن دوباره اشتراک، نشانگر ریست می‌شود.
     */
    private fun notifyVipExpiryOnce(entitlement: SignedEntitlementDto) {
        if (entitlement.expiresAtMs <= 0L) return
        if (System.currentTimeMillis() < entitlement.expiresAtMs) return
        val marker = expiryNotifyPrefs.getString("notified_expires_at_ms", null)
        if (marker == entitlement.expiresAtMs.toString()) return
        expiryNotifyPrefs.edit()
            .putString("notified_expires_at_ms", entitlement.expiresAtMs.toString())
            .apply()
        val notifId = 40_217
        val notificationManager = NotificationManagerCompat.from(context)
        val channelId = "vip_expiry"
        notificationManager.createNotificationChannel(
            NotificationChannelCompat.Builder(channelId, NotificationManagerCompat.IMPORTANCE_DEFAULT)
                .setName("پایان اشتراک ویژه")
                .build()
        )
        val tapIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(MainActivity.EXTRA_OPEN_SUBSCRIPTION, true)
        }
        val contentIntent = PendingIntent.getActivity(
            context,
            notifId,
            tapIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val body = "مهلت اشتراک ویژه شما به پایان رسید؛ امکانات ویژه موقتاً قفل شد. برای ادامه استفاده، اشتراک خود را تمدید کنید."
        val builder = NotificationCompat.Builder(context, channelId)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle("اشتراک ویژه به پایان رسید")
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setAutoCancel(true)
            .setContentIntent(contentIntent)
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
            PackageManager.PERMISSION_GRANTED || android.os.Build.VERSION.SDK_INT < 33
        ) {
            runCatching { notificationManager.notify(notifId, builder.build()) }
        }
    }

    private fun resetVipExpiryNotifyMarker() {
        if (expiryNotifyPrefs.contains("notified_expires_at_ms")) {
            expiryNotifyPrefs.edit().remove("notified_expires_at_ms").apply()
        }
    }

    fun refreshSubscriptionScreenData() {
        if (awaitingBazaarOutcomeSku == null && !isRestoringPurchases.get()) {
            _state.update {
                it.copy(
                    subscriptionStatusMessage = null,
                    subscriptionErrorMessage = null
                )
            }
        }
        bootstrapAndSync(
            force = true,
            showSubscriptionBusy = true,
            syncSpamBankIfNeeded = false
        )
    }

    fun bootstrapAndSync(
        force: Boolean = false,
        showSubscriptionBusy: Boolean = false,
        syncSpamBankIfNeeded: Boolean = false
    ) {
        val nowElapsed = SystemClock.elapsedRealtime()
        if (!force && awaitingBazaarOutcomeSku == null && lastBootstrapSuccessElapsedMs > 0L && (nowElapsed - lastBootstrapSuccessElapsedMs) < BOOTSTRAP_COOLDOWN_MS) {
            return
        }
        if (!isBootstrapping.compareAndSet(false, true)) {
            if (showSubscriptionBusy) {
                pendingForcedSubscriptionRefresh.set(true)
                _state.update { it.copy(isSubscriptionBusy = true, subscriptionErrorMessage = null) }
            }
            return
        }
        if (showSubscriptionBusy) {
            _state.update { it.copy(isSubscriptionBusy = true, subscriptionErrorMessage = null) }
        }
        scope.launch(Dispatchers.IO) {
            try {
                bazaarInstalledCached = BazaarBillingManager.isBazaarInstalled(context)
                val s = prefsRepo.settingsFlow.first()
                val snap = DefaultSmsHelper.getPermissionSnapshot(context)
                if (!force && !hasCompletedInitialGuestGate(s, snap)) {
                    recomputeFromSettings(s)
                    return@launch
                }
                val dualSim = if (snap.hasSimReadPermissions) {
                    SimCardHelper.extractDualSimNumbers(context)
                } else {
                    com.example.sms.DualSimNumbers()
                }
                val simPhones = dualSim.asNormalizedList()
                val effectiveSim1 = s.guestSim1.ifBlank { dualSim.sim1.orEmpty() }
                val effectiveSim2 = s.guestSim2.ifBlank { dualSim.sim2.orEmpty() }
                val localGuestCode = existingGuestCodeOrNull(s)
                if (!backendClient.isConfigured()) {
                    recomputeFromSettings(s)
                    return@launch
                }

                val res = backendClient.fetchBootstrap(
                    versionCode = BuildConfig.VERSION_CODE,
                    blocklistVersion = s.lastVipBlocklistVersion,
                    authToken = s.backendAuthToken.takeIf { it.isNotBlank() },
                    deviceHash = deviceHash,
                    hardwareId = persistentHardwareId,
                    guestCode = localGuestCode,
                    simPhones = simPhones,
                    fullName = s.guestFullName,
                    sim1Phone = effectiveSim1,
                    sim2Phone = effectiveSim2,
                    appMarket = appMarket
                )

                res.onFailure { err ->
                    if (showSubscriptionBusy) {
                        _state.update {
                            it.copy(
                                subscriptionErrorMessage = err.message
                                    ?: "خطا در دریافت اطلاعات جدید اشتراک از سرور."
                            )
                        }
                    }
                }

                res.onSuccess { boot ->
                    lastBootstrapSuccessElapsedMs = SystemClock.elapsedRealtime()
                    val resolvedPlans = boot.plans.ifEmpty { DEFAULT_SUBSCRIPTION_PLANS }
                    val serverUser = boot.user?.takeIf { it.id > 0L }
                    val syncedEntitlement = boot.entitlement
                    prefsRepo.applyBootstrapSyncResult(
                        plansJson = EntitlementSecurity.encodePlans(resolvedPlans),
                        welcomeTrialDays = boot.welcomeTrialDays,
                        spamSyncIntervalHours = boot.spamSyncIntervalHours,
                        guestUserId = serverUser?.id,
                        guestSim1 = serverUser?.sim1Phone ?: s.guestSim1,
                        guestSim2 = serverUser?.sim2Phone ?: s.guestSim2,
                        markGuestRegistered = serverUser != null,
                        signedEntitlementJson = syncedEntitlement
                            ?.let(EntitlementSecurity::encodeEntitlement)
                            .orEmpty(),
                        syncWallMs = System.currentTimeMillis(),
                        syncElapsedMs = SystemClock.elapsedRealtime()
                    )

                    // Handle account auth state independently from VIP entitlements
                    val blockedStates = setOf("banned", "revoked")
                    if (s.isAccountLoggedIn && boot.authState in blockedStates) {
                        prefsRepo.clearAccountSession()
                        val blockedMsg = boot.authError ?: if (boot.authState == "banned") {
                            "شما توسط مدیر مسدود شدید. لطفاً جهت بررسی و رفع مسدودی با پشتیبانی در ارتباط باشید."
                        } else {
                            "دسترسی این دستگاه از حساب کاربری لغو شده است. برای رفع مشکل با پشتیبانی در ارتباط باشید."
                        }
                        _state.update { curr ->
                            curr.copy(
                                devices = emptyList(),
                                accountBlockedMessage = blockedMsg,
                                accountErrorMessage = blockedMsg
                            )
                        }
                    } else if (s.isAccountLoggedIn && boot.authState == "expired") {
                        prefsRepo.clearAccountSession()
                        _state.update { curr ->
                            curr.copy(
                                devices = emptyList(),
                                accountStatusMessage = boot.authError ?: "نشست حساب کاربری منقضی شده است؛ در صورت نیاز دوباره وارد شوید."
                            )
                        }
                    }

                    recomputeFromSettings(prefsRepo.settingsFlow.first())
                    syncedEntitlement?.let { ent ->
                        onVipStateSynced(ent.isVip)
                    }

                    val incomingNotifications = boot.notifications.map { n ->
                        n.copy(isRead = n.isRead || n.id in s.readServerNotifIds)
                    }
                    val incomingIds = incomingNotifications.map { it.id }.toSet()

                    val dialogToShow = boot.remoteDialog?.takeIf { d ->
                        d.isMandatory || d.id !in s.dismissedDialogIds
                    }

                    _state.update { curr ->
                        val existingById = curr.serverNotifications.associateBy { it.id }
                        val incomingMerged = incomingNotifications.map { n ->
                            val prevRead = existingById[n.id]?.isRead == true
                            if (prevRead && !n.isRead) n.copy(isRead = true) else n
                        }
                        val mergedNotifications = (incomingMerged + curr.serverNotifications
                            .filter { it.id !in incomingIds }
                            .map { n ->
                                if (n.id in s.readServerNotifIds && !n.isRead) n.copy(isRead = true) else n
                            })
                            .take(50)
                        curr.copy(
                            plans = resolvedPlans,
                            welcomeTrialDays = boot.welcomeTrialDays,
                            spamSyncIntervalHours = boot.spamSyncIntervalHours,
                            activeRemoteDialog = dialogToShow,
                            serverNotifications = mergedNotifications,
                            unreadNotificationCount = mergedNotifications.count { !it.isRead && it.showInApp }
                        )
                    }

                    val latest = prefsRepo.settingsFlow.first()

                    coroutineScope {
                        if (dialogToShow != null) {
                            launch { backendClient.ackRemoteDialog(dialogToShow.id, deviceHash) }
                        }

                        val newToShow = incomingNotifications
                            .filter { !it.isRead && it.id !in s.shownServerNotifIds }
                            .take(5)
                        if (newToShow.isNotEmpty()) {
                            launch {
                                val pushCandidates = newToShow.filter { it.showPush }.take(3)
                                val shownIds = pushCandidates.filter { notif ->
                                    AppRemoteNotificationManager.showNotification(context, notif)
                                }.map { it.id }
                                val nonPushVisibleIds = newToShow
                                    .filter { !it.showPush && (it.showDashboard || it.showInApp) }
                                    .map { it.id }
                                val deliveredIds = (shownIds + nonPushVisibleIds).distinct()
                                if (deliveredIds.isNotEmpty()) {
                                    prefsRepo.markServerNotificationsShown(deliveredIds)
                                }
                                backendClient.ackNotifications(
                                    authToken = if (boot.authState == "ok") s.backendAuthToken else null,
                                    deviceHash = deviceHash,
                                    deliveredIds = newToShow.map { it.id },
                                    readIds = emptyList()
                                )
                            }
                        }

                        val pendingVerifiedVip = if (latest.pendingBazaarPurchaseJson.isNotBlank()) {
                            verifyPendingBazaarPurchaseInternal(silent = true)
                        } else {
                            false
                        }

                        if (latest.spamBankAutoSyncEnabled) {
                            SpamBankSyncScheduler.scheduleNextSync(
                                context = context,
                                intervalHours = boot.spamSyncIntervalHours,
                                lastSyncAtMs = latest.lastPeriodicSpamSyncAt
                            )
                        } else {
                            SpamBankSyncScheduler.cancelSync(context)
                        }

                        if (syncSpamBankIfNeeded) {
                            val freshSettings = prefsRepo.settingsFlow.first()
                            if (freshSettings.spamBankAutoSyncEnabled &&
                                !cloudSpamBankSyncMutex.isLocked &&
                                !_cloudSpamBankSyncState.value.isRunning &&
                                (boot.blocklistHasUpdate || freshSettings.lastVipBlocklistVersion == 0)
                            ) {
                                scope.launch(Dispatchers.IO) {
                                    syncCloudSpamBankSuspend(
                                        showUiProgress = false,
                                        emitNotificationToast = false
                                    )
                                }
                            }
                        }

                        // Refresh subscription details sequentially after any pending verification so a stale
                        // subscription/status response cannot overwrite a newly activated VIP entitlement.
                        if (!pendingVerifiedVip) {
                            launch { refreshSubscriptionStatusInternal() }
                        }
                        if (latest.isAccountLoggedIn && boot.authState == "ok") {
                            launch { refreshAccountStatusInternal(latest.backendAuthToken) }
                        } else if (!latest.isAccountLoggedIn &&
                            latest.onboardingCompleted &&
                            snap.hasSimReadPermissions &&
                            (!latest.guestSimRegistered || latest.guestUserId <= 0L)
                        ) {
                            launch { registerGuestFromSimAfterPermissionsInternal() }
                        }
                    }

                    // Silent uninstall/reinstall subscription auto-recovery via Cafe Bazaar
                    val afterSyncEval = evaluateCurrentEntitlement(prefsRepo.settingsFlow.first())
                    if (!afterSyncEval.isVipActive &&
                        !attemptedStartupAutoRestore &&
                        BazaarBillingManager.isBazaarInstalled(context)
                    ) {
                        attemptedStartupAutoRestore = true
                        autoRestoreBazaarPurchasesSilently()
                    }

                    // بازیابی خریدی که کال‌بک درگاهش گم شده است: اگر به‌تازگی خریدی شروع شده
                    // و هنوز نتیجه‌ای نگرفته‌ایم (مثلاً بازار برگشته ولی کال‌بک Poolakey نرسیده)،
                    // یک‌بار در foreground خریدهای همین SKU را می‌پرسیم و به تایید سرور می‌فرستیم.
                    val awaitingSku = awaitingBazaarOutcomeSku
                    if (awaitingSku != null) {
                        val ageMs = System.currentTimeMillis() - awaitingBazaarOutcomeAtMs
                        if (ageMs in 0..10 * 60_000L) {
                            launch {
                                val purchases = queryActiveBazaarPurchasesSuspend().getOrNull().orEmpty()
                                val match = purchases.firstOrNull { it.productId == awaitingSku }
                                if (match != null) {
                                    val (ok, _) = verifyPurchaseListSequentially(listOf(match), silent = true)
                                    if (ok) {
                                        awaitingBazaarOutcomeSku = null
                                        _state.update {
                                            it.copy(
                                                isSubscriptionBusy = false,
                                                subscriptionErrorMessage = null,
                                                subscriptionStatusMessage = "خرید شما در کافه‌بازار پیدا و تایید شد؛ اشتراک فعال است."
                                            )
                                        }
                                    }
                                }
                            }
                        } else if (ageMs > 10 * 60_000L) {
                            awaitingBazaarOutcomeSku = null
                        }
                    }
                }
            } finally {
                isBootstrapping.set(false)
                if (pendingForcedSubscriptionRefresh.compareAndSet(true, false)) {
                    bootstrapAndSync(
                        force = true,
                        showSubscriptionBusy = true,
                        syncSpamBankIfNeeded = false
                    )
                } else if (showSubscriptionBusy && !isRestoringPurchases.get()) {
                    _state.update { it.copy(isSubscriptionBusy = false) }
                }
            }
        }
    }

    private suspend fun handleAccountAuthErrorIfNeeded(err: Throwable): Boolean {
        if (err is BackendApiException && err.errorCode in setOf("ACCOUNT_BANNED", "DEVICE_REVOKED", "TOKEN_EXPIRED")) {
            prefsRepo.clearAccountSession()
            val isBlocked = err.errorCode in setOf("ACCOUNT_BANNED", "DEVICE_REVOKED")
            if (isBlocked) {
                // کاربر مسدود یا دستگاهِ لغوشده باید همان لحظه VIP را از دست بدهد؛
                // کش امضاشده‌ی قبلی اگر بماند، تا پایان اعتبارش امکانات باز می‌ماند.
                prefsRepo.updateEntitlementCache(
                    signedEntitlementJson = "",
                    syncWallMs = System.currentTimeMillis(),
                    syncElapsedMs = SystemClock.elapsedRealtime()
                )
            }
            _state.update { curr ->
                curr.copy(
                    isAccountBusy = false,
                    devices = emptyList(),
                    accountBlockedMessage = if (isBlocked) err.message else curr.accountBlockedMessage,
                    accountErrorMessage = err.message
                )
            }
            return true
        }
        return false
    }

    private suspend fun refreshAccountStatusInternal(authToken: String) {
        if (authToken.isBlank() || !backendClient.isConfigured()) return
        backendClient.fetchAccountStatus(authToken, deviceHash).onSuccess { accountStatus ->
            prefsRepo.saveAccountSession(
                authToken = authToken,
                userId = accountStatus.user.id,
                email = accountStatus.user.email,
                phone = accountStatus.user.phone,
                fullName = accountStatus.user.fullName,
                avatarUrl = accountStatus.user.avatarUrl,
                authProvider = accountStatus.user.authProvider,
                guestCode = accountStatus.user.guestCode,
                upgradedAt = accountStatus.user.upgradedAt,
                appMarket = accountStatus.user.appMarket.ifBlank { appMarket }
            )
            _state.update { curr ->
                curr.copy(
                    devices = accountStatus.devices,
                    guestCode = accountStatus.user.guestCode?.takeIf { it.isNotBlank() } ?: curr.guestCode
                )
            }
        }.onFailure { err ->
            handleAccountAuthErrorIfNeeded(err)
        }
    }

    fun registerGuestFromSimAfterPermissionsIfNeeded() {
        if (!isRegisteringGuest.compareAndSet(false, true)) return
        scope.launch(Dispatchers.IO) {
            try {
                registerGuestFromSimAfterPermissionsInternal()
            } finally {
                isRegisteringGuest.set(false)
            }
        }
    }

    private suspend fun registerGuestFromSimAfterPermissionsInternal() {
        val s = prefsRepo.settingsFlow.first()
        if (!s.onboardingCompleted) return
        val snap = DefaultSmsHelper.getPermissionSnapshot(context)
        if (!snap.hasSimReadPermissions) return

        val dualSim = SimCardHelper.extractDualSimNumbers(context)
        val sim1 = dualSim.sim1.orEmpty()
        val sim2 = dualSim.sim2.orEmpty()
        val simList = dualSim.asNormalizedList()

        val hasNewSim1 = sim1.isNotBlank() && sim1 != s.guestSim1
        val hasNewSim2 = sim2.isNotBlank() && sim2 != s.guestSim2
        if (s.isAccountLoggedIn) {
            if (!hasNewSim1 && !hasNewSim2) return
        } else if (s.guestSimRegistered && s.guestUserId > 0L && !hasNewSim1 && !hasNewSim2) {
            return
        }

        if (!backendClient.isConfigured()) {
            prefsRepo.markGuestRegistered(
                userId = s.guestUserId,
                sim1Phone = sim1.ifBlank { s.guestSim1 },
                sim2Phone = sim2.ifBlank { s.guestSim2 }
            )
            return
        }

        // کد یکتا: کد ذخیره‌شده قبلی ارسال می‌شود؛ در نبود آن، کد قطعی همین دستگاه ساخته و ارسال می‌شود
        // (پایدار حتی پس از حذف/نصب مجدد برنامه و بازگشت گوشی به کارخانه)
        val candidateGuestCode = existingGuestCodeOrNull(s).ifBlank {
            if (sim1.isNotBlank() || sim2.isNotBlank()) {
                EntitlementSecurity.computeDeterministicGuestCodeFromIdentity(sim1, sim2, s.guestFullName)
            } else {
                EntitlementSecurity.computeDeterministicGuestCode(context, simList)
            }
        }

        backendClient.registerOrSyncGuest(
            deviceHash = deviceHash,
            hardwareId = persistentHardwareId,
            guestCode = candidateGuestCode,
            simPhones = simList,
            fullName = s.guestFullName,
            sim1Phone = sim1,
            sim2Phone = sim2,
            deviceName = EntitlementSecurity.getDeviceDisplayName(),
            appVersion = BuildConfig.VERSION_NAME,
            authToken = s.backendAuthToken.takeIf { it.isNotBlank() },
            appMarket = appMarket
        ).onSuccess { guestUser ->
            val resolvedSim1 = guestUser.sim1Phone?.takeIf { it.isNotBlank() } ?: sim1.ifBlank { s.guestSim1 }
            val resolvedSim2 = guestUser.sim2Phone?.takeIf { it.isNotBlank() } ?: sim2.ifBlank { s.guestSim2 }
            // کد یکتای نهایی سرور همیشه به‌صورت تغییرناپذیر ذخیره می‌شود تا برای همیشه ثابت بماند
            guestUser.guestCode?.takeIf { EntitlementSecurity.isValidGuestCode(it) }?.let { serverCode ->
                prefsRepo.saveImmutableGuestCode(code = serverCode, userId = guestUser.id, allowCanonicalServerSync = true)
            }
            prefsRepo.markGuestRegistered(
                userId = guestUser.id,
                sim1Phone = resolvedSim1,
                sim2Phone = resolvedSim2
            )
            _state.update { curr ->
                curr.copy(
                    guestUserId = guestUser.id,
                    guestSim1 = resolvedSim1,
                    guestSim2 = resolvedSim2
                )
            }
            if (!s.isAccountLoggedIn) {
                bootstrapAndSync(force = true)
            }
        }.onFailure { err ->
            // کاربر مسدودشده/دستگاه باطل‌شده باید دیالوگ مسدودی ببیند، نه خطای بی‌صدا
            handleAccountAuthErrorIfNeeded(err)
        }
    }

    private suspend fun refreshSubscriptionStatusInternal() {
        if (!backendClient.isConfigured()) return
        val s = prefsRepo.settingsFlow.first()
        val token = s.backendAuthToken.takeIf { it.isNotBlank() }
        backendClient.fetchSubscriptionStatus(
            deviceHash = deviceHash,
            hardwareId = persistentHardwareId,
            authToken = token,
            guestCode = s.guestCode,
            appMarket = appMarket
        ).onSuccess { subStatus ->
            val syncWall = System.currentTimeMillis()
            val syncElapsed = SystemClock.elapsedRealtime()
            prefsRepo.updateEntitlementCache(
                signedEntitlementJson = EntitlementSecurity.encodeEntitlement(subStatus.entitlement),
                syncWallMs = syncWall,
                syncElapsedMs = syncElapsed
            )
            recomputeFromSettings(prefsRepo.settingsFlow.first())
            onVipStateSynced(subStatus.entitlement.isVip)
            _state.update { curr ->
                curr.copy(history = subStatus.history)
            }
        }
    }

    private fun normalizeIranianMobile(raw: String): String {
        val ascii = buildString(raw.length) {
            for (ch in raw) {
                when (ch) {
                    in '۰'..'۹' -> append(('0'.code + (ch.code - '۰'.code)).toChar())
                    in '٠'..'٩' -> append(('0'.code + (ch.code - '٠'.code)).toChar())
                    in '0'..'9', '+' -> append(ch)
                }
            }
        }
        return when {
            ascii.startsWith("+989") && ascii.length == 13 -> "0" + ascii.substring(3)
            ascii.startsWith("00989") && ascii.length == 14 -> "0" + ascii.substring(4)
            ascii.startsWith("989") && ascii.length == 12 -> "0" + ascii.substring(2)
            ascii.startsWith("9") && ascii.length == 10 -> "0$ascii"
            else -> ascii
        }
    }

    fun signInWithPhone(
        phone: String,
        password: String,
        fullName: String = "",
        isRegisterMode: Boolean = false
    ) {
        val cleanName = fullName.trim().replace(Regex("\\s+"), " ")
        val normalizedPhone = normalizeIranianMobile(phone)
        if (!normalizedPhone.matches(Regex("^09\\d{9}$"))) {
            _state.update {
                it.copy(accountErrorMessage = "شماره موبایل معتبر نیست. لطفاً شماره ۱۱ رقمی با شروع 09 وارد کنید.")
            }
            return
        }
        if (isRegisterMode && cleanName.length < 2) {
            _state.update {
                it.copy(accountErrorMessage = "لطفاً نام و نام خانوادگی خود را به‌صورت کامل وارد کنید.")
            }
            return
        }
        if (password.length < 6) {
            _state.update {
                it.copy(accountErrorMessage = "رمز عبور باید حداقل ۶ کاراکتر باشد.")
            }
            return
        }
        scope.launch {
            if (!backendClient.isConfigured()) {
                _state.update {
                    it.copy(accountErrorMessage = "در حال حاضر امکان برقراری ارتباط با سرویس وجود ندارد. لطفاً دقایقی دیگر دوباره تلاش کنید.")
                }
                return@launch
            }
            _state.update {
                it.copy(
                    isAccountBusy = true,
                    accountErrorMessage = null,
                    accountStatusMessage = null
                )
            }

            val snap = DefaultSmsHelper.getPermissionSnapshot(context)
            val dualSim = if (snap.hasSimReadPermissions) {
                SimCardHelper.extractDualSimNumbers(context)
            } else {
                com.example.sms.DualSimNumbers()
            }
            val sim1 = dualSim.sim1.orEmpty()
            val sim2 = dualSim.sim2.orEmpty()
            val simPhones = dualSim.asNormalizedList()
            val currentSettings = prefsRepo.settingsFlow.first()

            val res = backendClient.loginWithPhone(
                phone = normalizedPhone,
                fullName = if (isRegisterMode) cleanName else "",
                password = password,
                mode = if (isRegisterMode) "register" else "login",
                deviceHash = deviceHash,
                hardwareId = persistentHardwareId,
                appMarket = appMarket,
                deviceName = EntitlementSecurity.getDeviceDisplayName(),
                appVersion = BuildConfig.VERSION_NAME,
                guestCode = existingGuestCodeOrNull(currentSettings),
                simPhones = simPhones,
                sim1Phone = sim1,
                sim2Phone = sim2
            )
            res.onSuccess { login ->
                prefsRepo.saveAccountSession(
                    authToken = login.token,
                    userId = login.user.id,
                    email = login.user.email,
                    phone = login.user.phone ?: normalizedPhone,
                    fullName = login.user.fullName ?: cleanName.ifBlank { null },
                    avatarUrl = login.user.avatarUrl,
                    authProvider = login.user.authProvider.ifBlank { "phone" },
                    guestCode = login.user.guestCode,
                    upgradedAt = login.user.upgradedAt,
                    appMarket = login.user.appMarket.ifBlank { appMarket }
                )
                login.entitlement?.let { ent ->
                    prefsRepo.updateEntitlementCache(
                        signedEntitlementJson = EntitlementSecurity.encodeEntitlement(ent),
                        syncWallMs = System.currentTimeMillis(),
                        syncElapsedMs = SystemClock.elapsedRealtime()
                    )
                    onVipStateSynced(ent.isVip)
                }
                refreshSubscriptionStatusInternal()
                val displayName = login.user.fullName ?: login.user.phone ?: normalizedPhone
                val trialGranted = login.trial?.granted == true && login.trial.days > 0
                val deviceAlreadyClaimedGift = login.trial?.reason == "device_already_claimed" || !login.isFirstOnDevice
                val msg = when {
                    trialGranted -> {
                        "حساب کاربری شما ($displayName) ثبت شد و ${login.trial.days} روز اشتراک هدیه VIP فعال گردید!"
                    }
                    isRegisterMode && deviceAlreadyClaimedGift -> {
                        "حساب جدید ($displayName) ثبت شد. چون هدیه خوش‌آمدگویی قبلاً برای اولین شماره روی این دستگاه فعال شده است، هدیه مجدد برای شماره جدید اعمال نشد."
                    }
                    !isRegisterMode -> {
                        "خوش آمدید $displayName! ورود به حساب با موفقیت انجام شد."
                    }
                    else -> {
                        "حساب کاربری شما ($displayName) با موفقیت متصل شد."
                    }
                }
                _state.update {
                    it.copy(
                        isAccountBusy = false,
                        isGuestUser = false,
                        devices = login.devices,
                        accountStatusMessage = msg,
                        accountErrorMessage = null
                    )
                }
                onNotify(msg)
            }.onFailure { err ->
                _state.update {
                    it.copy(
                        isAccountBusy = false,
                        accountErrorMessage = sanitizeUserFacingError(
                            err.message,
                            "خطا در ثبت‌نام یا ورود به حساب کاربری. لطفاً دوباره تلاش کنید."
                        )
                    )
                }
            }
        }
    }

    fun saveAccountProfile(
        fullName: String,
        phone: String,
        currentPassword: String = "",
        newPassword: String = ""
    ) {
        val cleanName = fullName.trim().replace(Regex("\\s+"), " ")
        if (cleanName.isBlank()) {
            _state.update { it.copy(accountErrorMessage = "لطفاً نام و نام خانوادگی خود را وارد کنید.") }
            return
        }
        val cleanPhone = if (phone.isNotBlank()) {
            val normalized = normalizeIranianMobile(phone)
            if (!normalized.matches(Regex("^09\\d{9}$"))) {
                _state.update { it.copy(accountErrorMessage = "شماره موبایل معتبر نیست. مثال: 09123456789") }
                return
            }
            normalized
        } else {
            ""
        }
        if (newPassword.isNotEmpty() && newPassword.length < 6) {
            _state.update { it.copy(accountErrorMessage = "رمز عبور جدید باید حداقل ۶ کاراکتر باشد.") }
            return
        }
        scope.launch {
            val token = prefsRepo.settingsFlow.first().backendAuthToken
            if (token.isBlank()) {
                _state.update { it.copy(accountErrorMessage = "ابتدا با شماره موبایل وارد حساب کاربری شوید.") }
                return@launch
            }
            _state.update { it.copy(isAccountBusy = true, accountErrorMessage = null, accountStatusMessage = null) }
            val currentEmail = prefsRepo.settingsFlow.first().accountEmail
            val res = backendClient.updateAccountProfile(
                authToken = token,
                fullName = cleanName,
                phone = cleanPhone,
                email = currentEmail,
                currentPassword = currentPassword,
                newPassword = newPassword
            )
            res.onSuccess { updatedUser ->
                prefsRepo.updateAccountProfile(
                    email = updatedUser.email,
                    phone = updatedUser.phone,
                    fullName = updatedUser.fullName
                )
                val msg = if (newPassword.isNotEmpty()) {
                    "مشخصات و رمز عبور حساب کاربری با موفقیت ذخیره شد."
                } else {
                    "مشخصات حساب کاربری روی سرور ذخیره شد."
                }
                _state.update {
                    it.copy(
                        isAccountBusy = false,
                        accountStatusMessage = msg
                    )
                }
                onNotify(msg)
            }.onFailure { err ->
                if (!handleAccountAuthErrorIfNeeded(err)) {
                    _state.update {
                        it.copy(
                            isAccountBusy = false,
                            accountErrorMessage = sanitizeUserFacingError(
                                err.message,
                                "خطا در به‌روزرسانی مشخصات حساب. لطفاً دوباره تلاش کنید."
                            )
                        )
                    }
                }
            }
        }
    }

    fun revokeDevice(deviceId: Long) {
        scope.launch {
            val token = prefsRepo.settingsFlow.first().backendAuthToken
            if (token.isBlank()) return@launch
            _state.update { it.copy(isAccountBusy = true, accountErrorMessage = null) }
            backendClient.revokeDevice(token, deviceId).onSuccess {
                refreshAccountStatusInternal(token)
                _state.update { it.copy(isAccountBusy = false, accountStatusMessage = "دستگاه با موفقیت قطع دسترسی شد.") }
            }.onFailure { err ->
                if (!handleAccountAuthErrorIfNeeded(err)) {
                    _state.update {
                        it.copy(
                            isAccountBusy = false,
                            accountErrorMessage = sanitizeUserFacingError(
                                err.message,
                                "خطا در لغو دسترسی دستگاه. لطفاً دوباره تلاش کنید."
                            )
                        )
                    }
                }
            }
        }
    }

    fun logout() {
        scope.launch {
            val token = prefsRepo.settingsFlow.first().backendAuthToken
            if (token.isNotBlank() && backendClient.isConfigured()) {
                backendClient.logout(token)
            }
            // Clears session keys; keeps immutable guestCode, hardware binding & pending Bazaar purchase intact
            prefsRepo.clearAccountSession()

            // هدیه ورود (اشتراک Trial) فقط در حالت ورود به حساب معتبر است؛
            // با خروج از حساب، کش محلی entitlement پاک می‌شود تا اشتراک هدیه فوراً غیرفعال شود.
            // اشتراک‌های خریداری‌شده/دستگاه‌محور دست‌نخورده باقی می‌مانند.
            val currentSource = EntitlementSecurity.decodeEntitlement(
                prefsRepo.settingsFlow.first().signedEntitlementJson
            )?.source
            if (currentSource == "trial") {
                prefsRepo.clearEntitlementCache()
            }

            _state.update {
                it.copy(
                    devices = emptyList(),
                    isAccountBusy = false,
                    isGuestUser = true,
                    accountErrorMessage = null,
                    accountStatusMessage = "از حساب کاربری خارج شدید؛ وضعیت کاربر مهمان فعال ماند."
                )
            }
            bootstrapAndSync(force = true)
            onNotify("از حساب کاربری خارج شدید؛ وضعیت کاربر مهمان فعال ماند.")
        }
    }

    private suspend fun queryActiveBazaarPurchasesSuspend(): Result<List<PurchaseInfo>> {
        // تا ۲۵ ثانیه: در بدترین حالت چهار پرس‌وجوی پشت‌سرهم (اشتراک + درون‌برنامه‌ای،
        // با و بدون امضای محلی) روی اتصال‌های جداگانه انجام می‌شود.
        val outcome = withTimeoutOrNull(25_000L) {
            suspendCancellableCoroutine { cont ->
                billingManager.queryAllBazaarPurchases(
                    onSuccess = { list ->
                        if (cont.isActive) cont.resume(Result.success(list))
                    },
                    onFailure = { msg ->
                        if (cont.isActive) cont.resume(Result.failure(IllegalStateException(msg)))
                    }
                )
                cont.invokeOnCancellation {
                    billingManager.disconnect()
                }
            }
        }
        if (outcome == null) {
            billingManager.disconnect()
            return Result.failure(IllegalStateException("زمان ارتباط با سرویس کافه‌بازار به پایان رسید. لطفاً دوباره تلاش کنید."))
        }
        return outcome
    }

    private suspend fun autoRestoreBazaarPurchasesSilently() {
        val list = queryActiveBazaarPurchasesSuspend().getOrNull().orEmpty()
        if (list.isNotEmpty()) {
            verifyPurchaseListSequentially(list, silent = true)
        }
    }

    fun subscribeWithBazaar(
        registry: ActivityResultRegistry,
        plan: SubscriptionPlanDto
    ) {
        scope.launch {
            if (!backendClient.isConfigured()) {
                _state.update {
                    it.copy(subscriptionErrorMessage = "در حال حاضر امکان برقراری ارتباط با سرویس وجود ندارد. لطفاً دقایقی دیگر دوباره تلاش کنید.")
                }
                return@launch
            }
            _state.update {
                it.copy(
                    isSubscriptionBusy = true,
                    subscriptionErrorMessage = null,
                    subscriptionStatusMessage = "در حال بررسی وضعیت اشتراک فعلی..."
                )
            }

            // 1. Local active subscription guard
            val localEval = evaluateCurrentEntitlement(prefsRepo.settingsFlow.first())
            if (localEval.isVipActive) {
                val msg = "شما در حال حاضر اشتراک فعال دارید و امکان خرید هم‌زمان اشتراک جدید وجود ندارد."
                _state.update {
                    it.copy(
                        isSubscriptionBusy = false,
                        subscriptionErrorMessage = null,
                        subscriptionStatusMessage = msg
                    )
                }
                onNotify(msg)
                return@launch
            }

            // 2. Server-side active subscription guard (e.g. trial or admin grant or device-bound VIP)
            refreshSubscriptionStatusInternal()
            val serverEval = evaluateCurrentEntitlement(prefsRepo.settingsFlow.first())
            if (serverEval.isVipActive) {
                val msg = "شما در حال حاضر اشتراک فعال دارید و امکان خرید هم‌زمان اشتراک جدید وجود ندارد."
                _state.update {
                    it.copy(
                        isSubscriptionBusy = false,
                        subscriptionErrorMessage = null,
                        subscriptionStatusMessage = msg
                    )
                }
                onNotify(msg)
                return@launch
            }

            // 3. Cafe Bazaar active subscription guard (prevents duplicate purchase after uninstall/reinstall)
            if (BazaarBillingManager.isBazaarInstalled(context)) {
                val bazaarPurchases = queryActiveBazaarPurchasesSuspend().getOrNull().orEmpty()
                if (bazaarPurchases.isNotEmpty()) {
                    val (recovered, _) = verifyPurchaseListSequentially(bazaarPurchases, silent = true)
                    if (recovered) {
                        val msg = "شما از قبل اشتراک فعال در کافه‌بازار دارید و روی این دستگاه بازیابی شد؛ نیازی به خرید مجدد نیست."
                        _state.update {
                            it.copy(
                                isSubscriptionBusy = false,
                                subscriptionErrorMessage = null,
                                subscriptionStatusMessage = msg
                            )
                        }
                        onNotify(msg)
                        return@launch
                    }
                }
            }

            val devPayload = "d=$deviceHash&p=${plan.code}"
            // تخفیف پویا: اگر پلن تخفیف دارد، پیش از بازکردن درگاه، توکن قیمت امضاشده از سرور گرفته می‌شود
            // تا قیمتِ واقعی پرداختی در کافه‌بازار هم همان قیمت تخفیف‌خوردهٔ پنل باشد (best-effort).
            var dynamicPriceToken: String? = null
            if (plan.basePriceToman > plan.finalPriceToman && plan.finalPriceToman > 0) {
                _state.update {
                    it.copy(subscriptionStatusMessage = "در حال آماده‌سازی قیمت ویژه شما...")
                }
                val authTokenForDiscount = prefsRepo.settingsFlow.first().backendAuthToken.takeIf { it.isNotBlank() }
                dynamicPriceToken = runCatching {
                    withTimeoutOrNull(5_000L) {
                        backendClient.fetchDynamicDiscountToken(
                            authToken = authTokenForDiscount,
                            planCode = plan.code,
                            bazaarSku = plan.bazaarSku,
                            deviceHash = deviceHash,
                            hardwareId = persistentHardwareId,
                            appMarket = appMarket
                        ).getOrNull()
                    }
                }.getOrNull()
                _state.update {
                    it.copy(subscriptionStatusMessage = "در حال اتصال به درگاه پرداخت کافه‌بازار...")
                }
            }
            awaitingBazaarOutcomeSku = plan.bazaarSku
            awaitingBazaarOutcomeAtMs = System.currentTimeMillis()
            billingManager.subscribe(
                registry = registry,
                sku = plan.bazaarSku,
                developerPayload = devPayload,
                onOutcome = { outcome -> handleSubscribeOutcome(outcome, plan, devPayload, registry, dynamicPriceToken) },
                dynamicPriceToken = dynamicPriceToken
            )
        }
    }

    /** نتیجهٔ درگاه پرداخت کافه‌بازار: موفق → تایید سرور، لغو/خطا → پیام + گزارش تلاش به پنل */
    private fun handleSubscribeOutcome(
        outcome: BazaarSubscribeOutcome,
        plan: SubscriptionPlanDto,
        devPayload: String,
        registry: ActivityResultRegistry? = null,
        usedDynamicPriceToken: String? = null
    ) {
        // اگر کال‌بک درگاه رسید، دیگر نیازی به بازیابی foreground نیست.
        awaitingBazaarOutcomeSku = null
        when (outcome) {
            is BazaarSubscribeOutcome.Success -> {
                val pending = PendingBazaarPurchaseDto(
                    planCode = plan.code,
                    bazaarSku = outcome.purchaseInfo.productId.ifBlank { plan.bazaarSku },
                    purchaseToken = outcome.purchaseInfo.purchaseToken,
                    orderId = outcome.purchaseInfo.orderId,
                    developerPayload = outcome.purchaseInfo.payload.ifBlank { devPayload },
                    createdAtMs = System.currentTimeMillis()
                )
                scope.launch {
                    prefsRepo.savePendingBazaarPurchaseJson(
                        EntitlementSecurity.encodePendingPurchase(pending)
                    )
                    verifyBazaarPurchaseOnServer(pending, silent = false)
                }
            }
            BazaarSubscribeOutcome.Canceled -> {
                _state.update {
                    it.copy(
                        isSubscriptionBusy = false,
                        subscriptionStatusMessage = "فرآیند پرداخت در کافه‌بازار لغو شد."
                    )
                }
                // گزارش تلاش لغوشده به پنل (آماری — تا در دفتر خریدها با وضعیت «لغوشده» دیده شود)
                scope.launch { reportBazaarPurchaseAttemptSafely(plan, "canceled", null) }
            }
            is BazaarSubscribeOutcome.BazaarMissing -> {
                _state.update {
                    it.copy(
                        isSubscriptionBusy = false,
                        subscriptionErrorMessage = outcome.message
                    )
                }
                scope.launch { onNotify(outcome.message) }
            }
            is BazaarSubscribeOutcome.Error -> {
                if (usedDynamicPriceToken != null && registry != null && outcome.retryWithoutDiscount) {
                    // قیمتِ امضاشدهٔ تخفیف با قیمت ثبت‌شدهٔ پیشخان نمی‌خواند (مثلاً قیمت کنسول پایین‌تر است)
                    // → یک بار بدون توکن تخفیف دوباره درگاه باز می‌شود تا خرید کاربر بی‌نتیجه نماند؛
                    // بازپرداختی در کار نیست چون purchaseFailed یعنی هیچ مبلغی کسر نشده است.
                    _state.update {
                        it.copy(
                            isSubscriptionBusy = true,
                            subscriptionErrorMessage = null,
                            subscriptionStatusMessage = "در حال تلاش مجدد خرید با قیمت عادی..."
                        )
                    }
                    scope.launch {
                        awaitingBazaarOutcomeSku = plan.bazaarSku
                        awaitingBazaarOutcomeAtMs = System.currentTimeMillis()
                        billingManager.subscribe(
                            registry = registry,
                            sku = plan.bazaarSku,
                            developerPayload = devPayload,
                            onOutcome = { retryOutcome ->
                                handleSubscribeOutcome(retryOutcome, plan, devPayload, registry, null)
                            }
                        )
                    }
                    return
                }
                _state.update {
                    it.copy(
                        isSubscriptionBusy = false,
                        subscriptionErrorMessage = outcome.message
                    )
                }
                // گزارش تلاش ناموفق به پنل — چون API عمومی بازار فهرست کامل پرداخت‌ها را
                // نمی‌دهد، تنها راه دیده‌شدن خریدهای ناموفق در پنل، گزارش خود اپ است.
                scope.launch { reportBazaarPurchaseAttemptSafely(plan, "failed", outcome.message) }
            }
        }
    }

    fun retryPendingBazaarVerification() {
        scope.launch {
            val raw = prefsRepo.settingsFlow.first().pendingBazaarPurchaseJson
            val pending = EntitlementSecurity.decodePendingPurchase(raw)
            if (pending == null) {
                restoreBazaarPurchases()
                return@launch
            }
            verifyBazaarPurchaseOnServer(pending, silent = false)
        }
    }

    /**
     * گزارش best-effort تلاش ناموفق/لغوشدهٔ خرید به پنل — هیچ‌وقت خطا نمی‌دهد و تجربهٔ
     * کاربر را مختل نمی‌کند؛ سرور با ضدانگل و کلید یکتا (دستگاه+SKU+وضعیت+ساعت)
     * از ثبت تکراری جلوگیری می‌کند.
     */
    private suspend fun reportBazaarPurchaseAttemptSafely(
        plan: SubscriptionPlanDto,
        attemptStatus: String,
        errorMessage: String?
    ) {
        if (!backendClient.isConfigured()) return
        runCatching {
            val token = prefsRepo.settingsFlow.first().backendAuthToken.takeIf { it.isNotBlank() }
            backendClient.reportBazaarPurchaseAttempt(
                authToken = token,
                planCode = plan.code,
                bazaarSku = plan.bazaarSku,
                attemptStatus = attemptStatus,
                errorMessage = errorMessage ?: "",
                deviceHash = deviceHash,
                hardwareId = persistentHardwareId,
                appMarket = appMarket
            )
        }
    }

    private suspend fun verifyPendingBazaarPurchaseInternal(silent: Boolean): Boolean {
        val raw = prefsRepo.settingsFlow.first().pendingBazaarPurchaseJson
        val pending = EntitlementSecurity.decodePendingPurchase(raw)
        if (pending == null) {
            if (raw.isNotBlank()) {
                prefsRepo.clearPendingBazaarPurchase()
            }
            return false
        }
        return verifyBazaarPurchaseOnServer(pending, silent = silent)
    }

    private suspend fun verifyBazaarPurchaseOnServer(
        purchase: PendingBazaarPurchaseDto,
        silent: Boolean
    ): Boolean = verifyBazaarPurchaseOnServerWithDetail(purchase, silent).first

    private suspend fun verifyBazaarPurchaseOnServerWithDetail(
        purchase: PendingBazaarPurchaseDto,
        silent: Boolean
    ): Pair<Boolean, String?> {
        if (!silent) {
            _state.update {
                it.copy(
                    isSubscriptionBusy = true,
                    subscriptionErrorMessage = null,
                    subscriptionStatusMessage = "در حال تایید خرید..."
                )
            }
        }
        val token = prefsRepo.settingsFlow.first().backendAuthToken.takeIf { it.isNotBlank() }
        val res = backendClient.verifyBazaarPurchase(
            authToken = token,
            planCode = purchase.planCode,
            bazaarSku = purchase.bazaarSku,
            purchaseToken = purchase.purchaseToken,
            orderId = purchase.orderId,
            deviceHash = deviceHash,
            hardwareId = persistentHardwareId,
            developerPayload = purchase.developerPayload,
            appMarket = appMarket
        )
        var verifiedVip = false
        var failureMessage: String? = null
        res.onSuccess { signedEnt ->
            prefsRepo.clearPendingBazaarPurchase()
            val syncWall = System.currentTimeMillis()
            val syncElapsed = SystemClock.elapsedRealtime()
            prefsRepo.updateEntitlementCache(
                signedEntitlementJson = EntitlementSecurity.encodeEntitlement(signedEnt),
                syncWallMs = syncWall,
                syncElapsedMs = syncElapsed
            )
            val trustEval = EntitlementSecurity.evaluateEntitlementTrust(
                entitlement = signedEnt,
                currentDeviceHash = deviceHash,
                lastSyncWallMs = syncWall,
                lastSyncElapsedMs = syncElapsed
            )
            onVipStateSynced(trustEval.isVipActive)
            refreshSubscriptionStatusInternal()
            if (signedEnt.isVip && !trustEval.isVipActive) {
                val trustMsg = sanitizeUserFacingError(
                    trustEval.reasonFa,
                    "در حال حاضر امکان فعال‌سازی نهایی اشتراک وجود ندارد. لطفاً با پشتیبانی تماس بگیرید."
                )
                failureMessage = trustMsg
                verifiedVip = false
                if (!silent) {
                    _state.update {
                        it.copy(
                            isSubscriptionBusy = false,
                            subscriptionStatusMessage = null,
                            subscriptionErrorMessage = trustMsg
                        )
                    }
                }
            } else {
                verifiedVip = signedEnt.isVip
                if (!silent) {
                    _state.update {
                        it.copy(
                            isSubscriptionBusy = false,
                            subscriptionErrorMessage = null,
                            subscriptionStatusMessage = "اشتراک ویژه شما با موفقیت تایید و فعال شد!"
                        )
                    }
                    onNotify("اشتراک ویژه کافه‌بازار با موفقیت تایید و فعال شد.")
                }
                if (signedEnt.isVip) {
                    repository.syncVipCloudBlocklist(token, deviceHash)
                }
            }
        }.onFailure { err ->
            val apiErr = err as? BackendApiException
            val isAuthFailure = isBazaarAuthOrConfigFailure(err)
            if (apiErr != null && !isAuthFailure && apiErr.errorCode in TERMINAL_BAZAAR_VERIFY_CODES) {
                prefsRepo.clearPendingBazaarPurchase()
            }
            val displayMsg = formatBazaarVerifyErrorMessage(err)
            failureMessage = displayMsg
            if (!silent) {
                _state.update {
                    it.copy(
                        isSubscriptionBusy = false,
                        subscriptionErrorMessage = displayMsg
                    )
                }
            }
        }
        return verifiedVip to failureMessage
    }

    private suspend fun verifyPurchaseListSequentially(
        purchases: List<PurchaseInfo>,
        silent: Boolean
    ): Pair<Boolean, String?> {
        var lastError: String? = null
        var authOrConfigError: String? = null
        var lastNonTerminalPendingJson: String? = null
        for (item in purchases.asReversed()) {
            val matchedPlan = _state.value.plans.firstOrNull { it.bazaarSku == item.productId }
            val restored = PendingBazaarPurchaseDto(
                planCode = matchedPlan?.code ?: item.productId,
                bazaarSku = item.productId,
                purchaseToken = item.purchaseToken,
                orderId = item.orderId,
                developerPayload = item.payload.ifBlank { "d=$deviceHash&p=${matchedPlan?.code ?: item.productId}" },
                createdAtMs = System.currentTimeMillis()
            )
            val encoded = EntitlementSecurity.encodePendingPurchase(restored)
            prefsRepo.savePendingBazaarPurchaseJson(encoded)
            val (isVipNow, errMsg) = verifyBazaarPurchaseOnServerWithDetail(restored, silent = silent)
            if (isVipNow) {
                return true to null
            }
            if (prefsRepo.settingsFlow.first().pendingBazaarPurchaseJson.isNotBlank()) {
                lastNonTerminalPendingJson = encoded
            }
            if (!errMsg.isNullOrBlank()) {
                if (errMsg.contains("اختلال موقت")) {
                    authOrConfigError = authOrConfigError ?: errMsg
                }
                lastError = errMsg
            }
        }
        if (lastNonTerminalPendingJson != null &&
            prefsRepo.settingsFlow.first().pendingBazaarPurchaseJson.isBlank()
        ) {
            prefsRepo.savePendingBazaarPurchaseJson(lastNonTerminalPendingJson)
        }
        return false to (authOrConfigError ?: lastError)
    }

    fun restoreBazaarPurchases() {
        if (!isRestoringPurchases.compareAndSet(false, true)) return
        scope.launch {
            try {
                if (!backendClient.isConfigured()) {
                    _state.update {
                        it.copy(
                            isSubscriptionBusy = false,
                            subscriptionErrorMessage = "در حال حاضر امکان برقراری ارتباط با سرویس وجود ندارد. لطفاً دقایقی دیگر دوباره تلاش کنید."
                        )
                    }
                    return@launch
                }
                _state.update {
                    it.copy(
                        isSubscriptionBusy = true,
                        subscriptionErrorMessage = null,
                        subscriptionStatusMessage = "در حال بررسی سوابق اشتراک کافه‌بازار..."
                    )
                }

                val s = prefsRepo.settingsFlow.first()
                // ۱) اگر رسید در انتظار تایید از خرید قبلی روی دستگاه ذخیره است، اول آن را مستقیماً تایید می‌کنیم
                val savedPending = EntitlementSecurity.decodePendingPurchase(s.pendingBazaarPurchaseJson)
                var pendingError: String? = null
                if (savedPending != null) {
                    val (pendingVip, errMsg) = verifyBazaarPurchaseOnServerWithDetail(
                        savedPending,
                        silent = true
                    )
                    if (pendingVip) {
                        val msg = "اشتراک ویژه خریداری‌شده شما با موفقیت تایید و فعال شد!"
                        _state.update {
                            it.copy(
                                isSubscriptionBusy = false,
                                subscriptionErrorMessage = null,
                                subscriptionStatusMessage = msg
                            )
                        }
                        onNotify(msg)
                        return@launch
                    }
                    pendingError = errMsg
                }

                val queryRes = queryActiveBazaarPurchasesSuspend()
                queryRes.onSuccess { purchases ->
                    if (purchases.isEmpty()) {
                        refreshSubscriptionStatusInternal()
                        val serverEval = evaluateCurrentEntitlement(prefsRepo.settingsFlow.first())
                        if (serverEval.isVipActive) {
                            val msg = "اشتراک فعال شما روی این دستگاه بازیابی شد!"
                            _state.update {
                                it.copy(
                                    isSubscriptionBusy = false,
                                    subscriptionErrorMessage = null,
                                    subscriptionStatusMessage = msg
                                )
                            }
                            onNotify(msg)
                        } else if (!pendingError.isNullOrBlank()) {
                            _state.update {
                                it.copy(
                                    isSubscriptionBusy = false,
                                    subscriptionStatusMessage = null,
                                    subscriptionErrorMessage = pendingError
                                )
                            }
                        } else if (BazaarBillingManager.isBazaarInstalled(context)) {
                            // بازار هیچ خریدی برنگرداند و رسید در انتظاری هم نیست — صفحهٔ حساب کافه‌بازار باز می‌شود
                            // تا اگر کاربر وارد نشده یا حساب دیگری فعال است، بررسی کند.
                            val autoMsg = "هیچ خرید فعالی در حساب کافه‌بازار این دستگاه یافت نشد. صفحهٔ حساب کافه‌بازار باز شد؛ با همان حسابی که خرید را انجام داده‌اید وارد شوید و سپس دوباره «بازیابی خرید» را بزنید."
                            BazaarBillingManager.openBazaarAccountPage(context)
                            _state.update {
                                it.copy(
                                    isSubscriptionBusy = false,
                                    subscriptionStatusMessage = autoMsg
                                )
                            }
                        } else {
                            _state.update {
                                it.copy(
                                    isSubscriptionBusy = false,
                                    subscriptionStatusMessage = null,
                                    subscriptionErrorMessage = "کافه‌بازار روی این دستگاه نصب نیست؛ برای بازیابی خرید ابتدا کافه‌بازار را نصب کنید."
                                )
                            }
                        }
                    } else {
                        val (activated, verifyError) = verifyPurchaseListSequentially(
                            purchases = purchases,
                            silent = true
                        )
                        if (activated) {
                            val msg = "اشتراک ویژه خریداری‌شده شما با موفقیت بازیابی و فعال شد!"
                            _state.update {
                                it.copy(
                                    isSubscriptionBusy = false,
                                    subscriptionErrorMessage = null,
                                    subscriptionStatusMessage = msg
                                )
                            }
                            onNotify(msg)
                        } else {
                            refreshSubscriptionStatusInternal()
                            val serverEval = evaluateCurrentEntitlement(prefsRepo.settingsFlow.first())
                            if (serverEval.isVipActive) {
                                val msg = "اشتراک فعال شما روی این دستگاه بازیابی شد!"
                                _state.update {
                                    it.copy(
                                        isSubscriptionBusy = false,
                                        subscriptionErrorMessage = null,
                                        subscriptionStatusMessage = msg
                                    )
                                }
                                onNotify(msg)
                            } else {
                                val baseMsg = sanitizeUserFacingError(
                                    verifyError ?: pendingError,
                                    "اشتراک فعالی تایید نشد (ممکن است مهلت آن به پایان رسیده باشد)."
                                )
                                _state.update {
                                    it.copy(
                                        isSubscriptionBusy = false,
                                        subscriptionStatusMessage = null,
                                        subscriptionErrorMessage = baseMsg
                                    )
                                }
                            }
                        }
                    }
                }.onFailure { err ->
                    refreshSubscriptionStatusInternal()
                    val serverEval = evaluateCurrentEntitlement(prefsRepo.settingsFlow.first())
                    if (serverEval.isVipActive) {
                        val msg = "اشتراک فعال شما بازیابی شد!"
                        _state.update {
                            it.copy(
                                isSubscriptionBusy = false,
                                subscriptionErrorMessage = null,
                                subscriptionStatusMessage = msg
                            )
                        }
                        onNotify(msg)
                    } else if (!pendingError.isNullOrBlank()) {
                        _state.update {
                            it.copy(
                                isSubscriptionBusy = false,
                                subscriptionStatusMessage = null,
                                subscriptionErrorMessage = pendingError
                            )
                        }
                    } else if (BazaarBillingManager.isBazaarInstalled(context)) {
                        BazaarBillingManager.openBazaarAccountPage(context)
                        _state.update {
                            it.copy(
                                isSubscriptionBusy = false,
                                subscriptionErrorMessage = null,
                                subscriptionStatusMessage = "صفحه حساب کافه‌بازار باز شد؛ با حسابی که خرید را انجام داده‌اید وارد شوید و سپس دوباره «بازیابی اشتراک خریداری‌شده قبلی» را بزنید."
                            )
                        }
                    } else {
                        val finalErr = sanitizeUserFacingError(
                            err.message,
                            "خطا در ارتباط با کافه‌بازار. لطفاً دوباره تلاش کنید."
                        )
                        _state.update {
                            it.copy(
                                isSubscriptionBusy = false,
                                subscriptionStatusMessage = null,
                                subscriptionErrorMessage = finalErr
                            )
                        }
                    }
                }
            } finally {
                isRestoringPurchases.set(false)
            }
        }
    }

    /** پاک‌کردن پیام‌های کد هدیه — هنگام بازشدن دیالوگ صدا زده می‌شود تا خطای قدیمی دیده نشود. */
    fun clearPromoMessages() {
        _state.update {
            if (it.promoErrorMessage == null && it.promoStatusMessage == null) {
                it
            } else {
                it.copy(promoErrorMessage = null, promoStatusMessage = null)
            }
        }
    }

    fun redeemPromoCode(promoCode: String) {
        val clean = promoCode.trim()
        if (clean.isBlank()) {
            _state.update { it.copy(promoErrorMessage = "لطفاً کد هدیه یا تخفیف را وارد کنید.") }
            return
        }
        scope.launch {
            if (!backendClient.isConfigured()) {
                _state.update { it.copy(promoErrorMessage = "در حال حاضر امکان برقراری ارتباط با سرویس وجود ندارد. لطفاً دقایقی دیگر دوباره تلاش کنید.") }
                return@launch
            }
            _state.update {
                it.copy(
                    isSubscriptionBusy = true,
                    promoErrorMessage = null,
                    promoStatusMessage = null
                )
            }
            val currentSettings = prefsRepo.settingsFlow.first()
            val token = currentSettings.backendAuthToken.takeIf { it.isNotBlank() }
            val res = backendClient.redeemPromoCode(
                authToken = token,
                promoCode = clean,
                deviceHash = deviceHash,
                hardwareId = persistentHardwareId,
                guestCode = currentSettings.guestCode,
                appMarket = appMarket
            )
            res.onSuccess { promo ->
                val resolvedPlans = promo.plans.ifEmpty { _state.value.plans }
                if (promo.plans.isNotEmpty()) {
                    prefsRepo.updateBootstrapCache(
                        plansJson = EntitlementSecurity.encodePlans(resolvedPlans),
                        welcomeTrialDays = _state.value.welcomeTrialDays
                    )
                }
                promo.entitlement?.let { ent ->
                    prefsRepo.updateEntitlementCache(
                        signedEntitlementJson = EntitlementSecurity.encodeEntitlement(ent),
                        syncWallMs = System.currentTimeMillis(),
                        syncElapsedMs = SystemClock.elapsedRealtime()
                    )
                    onVipStateSynced(ent.isVip)
                }
                if (promo.entitlement == null && promo.codeType != "discount_percent") {
                    refreshSubscriptionStatusInternal()
                }
                _state.update {
                    it.copy(
                        plans = resolvedPlans,
                        isSubscriptionBusy = false,
                        promoErrorMessage = null,
                        promoStatusMessage = promo.message
                    )
                }
                if (promo.codeType == "discount_percent" && promo.plans.isEmpty()) {
                    bootstrapAndSync(force = true, showSubscriptionBusy = false)
                }
                onNotify(promo.message)
            }.onFailure { err ->
                val errMsg = sanitizeUserFacingError(
                    err.message,
                    "کد واردشده نامعتبر یا منقضی شده است."
                )
                _state.update {
                    it.copy(
                        isSubscriptionBusy = false,
                        promoErrorMessage = errMsg,
                        promoStatusMessage = null
                    )
                }
                onNotify(errMsg)
            }
        }
    }

    suspend fun syncCloudSpamBankSuspend(
        showUiProgress: Boolean = true,
        emitNotificationToast: Boolean = true,
        reclassifyAfterSync: Boolean = true
    ): Result<com.example.data.repository.TwoWaySpamSyncResult> = withContext(Dispatchers.IO) {
        cloudSpamBankSyncMutex.withLock {
            val desiredStageFa = AtomicReference("در حال آماده‌سازی به‌روزرسانی بانک ابری…")
            val minFloorProgress = AtomicReference(0.04f)
            val stageAutoCeiling = AtomicReference(0.27f)
            var progressTickerJob: Job? = null

            if (showUiProgress) {
                _cloudSpamBankSyncState.value = CloudSpamBankSyncUiState(
                    isRunning = true,
                    stageFa = desiredStageFa.get(),
                    progress = 0.04f
                )
                progressTickerJob = launch {
                    while (isActive) {
                        delay(65L)
                        val stageSnapshot = desiredStageFa.get()
                        val targetFloor = minFloorProgress.get().coerceIn(0f, 0.98f)
                        val targetCeiling = stageAutoCeiling.get().coerceIn(targetFloor, 0.99f)
                        _cloudSpamBankSyncState.update { current ->
                            if (!current.isRunning) {
                                current
                            } else {
                                val nextProgress = when {
                                    current.progress < targetFloor -> {
                                        val gap = targetFloor - current.progress
                                        val catchUpStep = maxOf(0.014f, gap * 0.34f).coerceAtMost(0.045f)
                                        (current.progress + catchUpStep).coerceAtMost(targetFloor)
                                    }
                                    current.progress < targetCeiling - 0.002f -> {
                                        val gap = targetCeiling - current.progress
                                        val gentleStep = (gap * 0.11f).coerceIn(0.004f, 0.013f)
                                        (current.progress + gentleStep).coerceAtMost(targetCeiling)
                                    }
                                    else -> current.progress
                                }
                                current.copy(
                                    stageFa = stageSnapshot,
                                    progress = maxOf(current.progress, nextProgress)
                                )
                            }
                        }
                    }
                }
            }
            try {
                val s = prefsRepo.settingsFlow.first()
                if (showUiProgress) {
                    desiredStageFa.set("در حال دریافت تازه‌ترین بانک اسپم، تبلیغات و کلاهبرداری…")
                    minFloorProgress.updateAndGet { maxOf(it, 0.10f) }
                    stageAutoCeiling.updateAndGet { maxOf(it, 0.27f) }
                }
                val res = repository.syncPeriodicSpamBankTwoWay(
                    authToken = s.backendAuthToken.takeIf { it.isNotBlank() },
                    deviceHash = deviceHash,
                    forceDownloadFull = true,
                    reclassifyAfterSync = reclassifyAfterSync,
                    onProgressDetail = { stageProgress, stage ->
                        if (showUiProgress) {
                            val resolved = maxOf(stageProgress, cloudSpamBankSyncProgressForStage(stage))
                            desiredStageFa.set(stage)
                            minFloorProgress.updateAndGet { maxOf(it, resolved.coerceAtMost(0.95f)) }
                            val nextCeiling = when {
                                resolved < 0.27f -> 0.27f
                                resolved < 0.38f -> 0.38f
                                resolved < 0.48f -> 0.47f
                                resolved < 0.64f -> 0.63f
                                resolved < 0.95f -> (resolved + 0.06f).coerceAtMost(0.95f)
                                else -> 0.98f
                            }
                            stageAutoCeiling.updateAndGet { maxOf(it, nextCeiling) }
                        }
                    }
                )
                if (res.isSuccess) {
                    val summary = res.getOrThrow()
                    val latest = prefsRepo.settingsFlow.first()
                    if (latest.spamBankAutoSyncEnabled) {
                        SpamBankSyncScheduler.scheduleNextSync(
                            context = context,
                            lastSyncAtMs = latest.lastPeriodicSpamSyncAt
                        )
                    }
                    if (showUiProgress) {
                        desiredStageFa.set("در حال نهایی‌سازی و ذخیره زمان همگام‌سازی روزانه…")
                        minFloorProgress.set(0.96f)
                        stageAutoCeiling.set(0.99f)
                        val startWait = SystemClock.elapsedRealtime()
                        while (_cloudSpamBankSyncState.value.progress < 0.955f &&
                            (SystemClock.elapsedRealtime() - startWait) < 950L
                        ) {
                            delay(45L)
                        }
                        progressTickerJob?.cancel()
                        _cloudSpamBankSyncState.update { current ->
                            if (current.isRunning) {
                                current.copy(
                                    stageFa = "به‌روزرسانی بانک اسپم، تبلیغات و کلاهبرداری کامل شد.",
                                    progress = 1f
                                )
                            } else {
                                current
                            }
                        }
                    }
                    val msg = buildString {
                        if (summary.uploadedNewCount > 0) {
                            append("بانک ضد تبلیغات بروز شد • ${summary.uploadedNewCount} سرشماره تبلیغاتی یا کلاهبرداری همگام‌سازی شد")
                        } else {
                            append("بانک ضد تبلیغات بروز شد.")
                        }
                    }
                    _state.update {
                        it.copy(
                            spamSyncIntervalHours = SpamBankSyncScheduler.DAILY_INTERVAL_HOURS
                        )
                    }
                    if (showUiProgress) {
                        delay(420L)
                    }
                    if (emitNotificationToast) {
                        onNotify(msg)
                    }
                } else {
                    progressTickerJob?.cancel()
                    val err = res.exceptionOrNull()
                    val message = sanitizeUserFacingError(
                        err?.message,
                        "خطا در دریافت بانک ابری اسپم، تبلیغات و کلاهبرداری."
                    )
                    if (emitNotificationToast) {
                        onNotify(message)
                    }
                }
                res
            } catch (cancelled: kotlinx.coroutines.CancellationException) {
                throw cancelled
            } catch (err: Throwable) {
                val message = sanitizeUserFacingError(
                    err.message,
                    "خطا در همگام‌سازی بانک ابری اسپم، تبلیغات و کلاهبرداری."
                )
                if (emitNotificationToast) {
                    onNotify(message)
                }
                Result.failure(err)
            } finally {
                progressTickerJob?.cancel()
                if (showUiProgress) {
                    _cloudSpamBankSyncState.value = CloudSpamBankSyncUiState()
                }
            }
        }
    }

    fun syncVipCloudBlocklistNow(
        onNeedVip: () -> Unit = {},
        onCompleted: (() -> Unit)? = null
    ) {
        if (_cloudSpamBankSyncState.value.isRunning) {
            onCompleted?.let { callback ->
                scope.launch(Dispatchers.Main) { callback() }
            }
            return
        }
        scope.launch(Dispatchers.IO) {
            try {
                syncCloudSpamBankSuspend(
                    showUiProgress = true,
                    emitNotificationToast = true
                )
            } finally {
                onCompleted?.let { callback ->
                    launch(Dispatchers.Main) { callback() }
                }
            }
        }
    }

    fun markServerNotificationsRead() {
        val currentList = _state.value.serverNotifications
        val unreadIds = currentList.filter { !it.isRead && it.showInApp }.map { it.id }.toSet()
        if (unreadIds.isEmpty()) return

        _state.update { curr ->
            val updated = curr.serverNotifications.map { n ->
                if (n.id in unreadIds) n.copy(isRead = true) else n
            }
            curr.copy(
                serverNotifications = updated,
                unreadNotificationCount = updated.count { !it.isRead && it.showInApp }
            )
        }
        scope.launch {
            prefsRepo.markServerNotificationsRead(unreadIds)
            val s = prefsRepo.settingsFlow.first()
            if (backendClient.isConfigured()) {
                backendClient.ackNotifications(
                    authToken = s.backendAuthToken.takeIf { it.isNotBlank() },
                    deviceHash = deviceHash,
                    deliveredIds = emptyList(),
                    readIds = unreadIds.toList()
                )
            }
        }
    }

    fun markServerNotificationRead(notificationId: Long) {
        if (notificationId <= 0L) return
        _state.update { curr ->
            val updated = curr.serverNotifications.map { n ->
                if (n.id == notificationId) n.copy(isRead = true) else n
            }
            curr.copy(
                serverNotifications = updated,
                unreadNotificationCount = updated.count { !it.isRead && it.showInApp }
            )
        }
        scope.launch {
            prefsRepo.markServerNotificationsRead(listOf(notificationId))
            val s = prefsRepo.settingsFlow.first()
            if (backendClient.isConfigured()) {
                backendClient.ackNotifications(
                    authToken = s.backendAuthToken.takeIf { it.isNotBlank() },
                    deviceHash = deviceHash,
                    deliveredIds = emptyList(),
                    readIds = listOf(notificationId)
                )
            }
        }
    }

    fun dismissAccountBlockedMessage() {
        _state.update { it.copy(accountBlockedMessage = null) }
    }

    fun dismissRemoteDialog(dialog: RemoteDialogDto) {
        if (dialog.isMandatory) return
        scope.launch {
            prefsRepo.markDialogDismissed(dialog.id)
            _state.update { it.copy(activeRemoteDialog = null) }
        }
    }

    fun clearAccountFeedback() {
        _state.update { it.copy(accountErrorMessage = null, accountStatusMessage = null) }
    }

    fun clearSubscriptionFeedback() {
        _state.update { it.copy(subscriptionErrorMessage = null, subscriptionStatusMessage = null) }
    }

    fun clearTransientFeedback() {
        _state.update {
            it.copy(
                accountErrorMessage = null,
                accountStatusMessage = null,
                subscriptionErrorMessage = null,
                subscriptionStatusMessage = null
            )
        }
    }

    fun clear() {
        billingManager.disconnect()
    }
}
