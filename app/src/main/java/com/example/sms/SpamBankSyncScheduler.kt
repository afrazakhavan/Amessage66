package com.example.sms

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.SystemClock
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import com.example.billing.AppMarketHelper
import com.example.billing.EntitlementSecurity
import com.example.data.local.AppDatabase
import com.example.data.local.UserPreferencesRepository
import com.example.data.remote.SepareBackendClient
import com.example.data.repository.SmsRepository
import com.example.data.repository.TwoWaySpamSyncResult
import kotlinx.coroutines.flow.first
import java.util.concurrent.TimeUnit

/** Keeps the shared spam, advertising, and fraud bank fresh once every 24 hours. */
object SpamBankSyncScheduler {

    private const val ACTION_PERIODIC_SPAM_SYNC = "com.example.ACTION_PERIODIC_SPAM_BANK_SYNC"
    private const val LEGACY_REQUEST_CODE = 910_002
    const val DAILY_INTERVAL_HOURS = 24
    private const val DAILY_SYNC_INTERVAL_MS = DAILY_INTERVAL_HOURS * 60L * 60L * 1_000L
    private const val MIN_SCHEDULE_DELAY_MS = 15L * 60L * 1_000L
    private const val UNIQUE_WORK_NAME = "daily_spam_ads_fraud_bank_sync"
    private const val FOREGROUND_SYNC_WORK_NAME = "foreground_spam_ads_fraud_bank_sync"

    fun enqueueImmediateBackgroundSync(context: Context) {
        val appContext = context.applicationContext
        val constraints = Constraints.Builder()
            .setRequiredNetworkType(NetworkType.CONNECTED)
            .build()
        val request = OneTimeWorkRequestBuilder<SpamBankSyncWorker>()
            .setInitialDelay(3, TimeUnit.SECONDS)
            .setConstraints(constraints)
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 10, TimeUnit.MINUTES)
            .addTag(UNIQUE_WORK_NAME)
            .build()
        WorkManager.getInstance(appContext).enqueueUniqueWork(
            FOREGROUND_SYNC_WORK_NAME,
            ExistingWorkPolicy.KEEP,
            request
        )
    }

    fun isDueForSync(
        lastSyncAtMs: Long,
        @Suppress("UNUSED_PARAMETER") intervalHours: Int,
        nowMs: Long = System.currentTimeMillis()
    ): Boolean {
        if (lastSyncAtMs <= 0L || lastSyncAtMs > nowMs) return true
        return (nowMs - lastSyncAtMs) >= DAILY_SYNC_INTERVAL_MS
    }

    /**
     * Enqueues a persistent, network-constrained one-time worker for the next daily run.
     * Existing work is replaced after a foreground/manual sync so the next check is anchored
     * to that successful sync. A worker appends its successor to avoid cancelling itself.
     */
    fun scheduleNextSync(
        context: Context,
        @Suppress("UNUSED_PARAMETER") intervalHours: Int = DAILY_INTERVAL_HOURS,
        lastSyncAtMs: Long = 0L,
        afterCurrentWork: Boolean = false
    ) {
        val appContext = context.applicationContext
        cancelLegacyAlarm(appContext)

        val now = System.currentTimeMillis()
        val nextDueAt = when {
            lastSyncAtMs > now -> now
            lastSyncAtMs > 0L -> lastSyncAtMs + DAILY_SYNC_INTERVAL_MS
            else -> now + DAILY_SYNC_INTERVAL_MS
        }
        val delayMs = (nextDueAt - now).coerceAtLeast(MIN_SCHEDULE_DELAY_MS)
        val constraints = Constraints.Builder()
            .setRequiredNetworkType(NetworkType.CONNECTED)
            .build()
        val request = OneTimeWorkRequestBuilder<SpamBankSyncWorker>()
            .setInitialDelay(delayMs, TimeUnit.MILLISECONDS)
            .setConstraints(constraints)
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 10, TimeUnit.MINUTES)
            .addTag(UNIQUE_WORK_NAME)
            .build()
        val policy = if (afterCurrentWork) {
            ExistingWorkPolicy.APPEND_OR_REPLACE
        } else {
            ExistingWorkPolicy.REPLACE
        }
        WorkManager.getInstance(appContext).enqueueUniqueWork(UNIQUE_WORK_NAME, policy, request)
    }

    private fun cancelLegacyAlarm(context: Context) {
        val intent = Intent(context, SpamBankSyncReceiver::class.java).apply {
            action = ACTION_PERIODIC_SPAM_SYNC
        }
        val existing = PendingIntent.getBroadcast(
            context,
            LEGACY_REQUEST_CODE,
            intent,
            PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
        ) ?: return
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager
        alarmManager?.cancel(existing)
        existing.cancel()
    }

    fun cancelSync(context: Context) {
        val appContext = context.applicationContext
        WorkManager.getInstance(appContext).cancelUniqueWork(UNIQUE_WORK_NAME)
        cancelLegacyAlarm(appContext)
    }

    suspend fun rescheduleFromPrefs(context: Context) {
        val appCtx = context.applicationContext
        val prefs = UserPreferencesRepository(appCtx).settingsFlow.first()
        if (!prefs.spamBankAutoSyncEnabled) {
            cancelSync(appCtx)
            return
        }
        scheduleNextSync(
            context = appCtx,
            lastSyncAtMs = prefs.lastPeriodicSpamSyncAt
        )
    }

    suspend fun executePeriodicSync(
        context: Context,
        force: Boolean = false,
        scheduleNextAfterExecution: Boolean = true
    ): Result<TwoWaySpamSyncResult?> {
        val appCtx = context.applicationContext
        val prefsRepo = UserPreferencesRepository(appCtx)
        val prefs = prefsRepo.settingsFlow.first()
        if (!force && !prefs.spamBankAutoSyncEnabled) {
            return Result.success(null)
        }
        if (!force &&
            !prefs.isAccountLoggedIn &&
            !prefs.guestSimRegistered &&
            prefs.guestUserId <= 0L &&
            !DefaultSmsHelper.getPermissionSnapshot(appCtx).hasSimReadPermissions
        ) {
            return Result.success(null)
        }
        if (!force && !isDueForSync(prefs.lastPeriodicSpamSyncAt, DAILY_INTERVAL_HOURS)) {
            if (scheduleNextAfterExecution) {
                scheduleNextSync(appCtx, lastSyncAtMs = prefs.lastPeriodicSpamSyncAt)
            }
            return Result.success(null)
        }

        val db = AppDatabase.getInstance(appCtx)
        val repository = SmsRepository(
            smsDao = db.smsDao(),
            deviceSmsReader = DeviceSmsReader(appCtx),
            contactsResolver = ContactsResolver(appCtx),
            smsSenderManager = SmsSenderManager(appCtx),
            prefsRepo = prefsRepo
        )
        val deviceHash = EntitlementSecurity.computeDeviceHash(appCtx)
        val persistentHardwareId = EntitlementSecurity.computePersistentHardwareId(appCtx)
        val authToken = prefs.backendAuthToken.takeIf { it.isNotBlank() }
        val backendClient = SepareBackendClient()
        if (backendClient.isConfigured()) {
            runCatching {
                backendClient.fetchSubscriptionStatus(
                    deviceHash = deviceHash,
                    hardwareId = persistentHardwareId,
                    authToken = authToken,
                    guestCode = prefs.guestCode,
                    appMarket = AppMarketHelper.detectAppMarket(appCtx)
                ).onSuccess { subStatus ->
                    prefsRepo.updateEntitlementCache(
                        signedEntitlementJson = EntitlementSecurity.encodeEntitlement(subStatus.entitlement),
                        syncWallMs = System.currentTimeMillis(),
                        syncElapsedMs = SystemClock.elapsedRealtime()
                    )
                }
            }
        }
        val res = repository.syncPeriodicSpamBankTwoWay(
            authToken = authToken,
            deviceHash = deviceHash,
            forceDownloadFull = false
        )
        val latest = prefsRepo.settingsFlow.first()
        if (scheduleNextAfterExecution) {
            scheduleNextSync(
                context = appCtx,
                lastSyncAtMs = latest.lastPeriodicSpamSyncAt
            )
        }
        return res.map { it }
    }
}
