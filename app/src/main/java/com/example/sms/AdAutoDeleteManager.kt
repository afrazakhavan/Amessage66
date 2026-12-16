package com.example.sms

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import com.example.billing.EntitlementSecurity
import com.example.data.local.AppDatabase
import com.example.data.local.UserPreferencesRepository
import com.example.data.repository.SmsRepository
import kotlinx.coroutines.flow.first

object AdAutoDeleteManager {

    private const val ACTION_CLEANUP_OLD_ADS = "com.example.ACTION_AUTO_DELETE_OLD_ADS"
    private const val REQUEST_CODE = 910_001

    private fun buildPendingIntent(context: Context): PendingIntent {
        val intent = Intent(context, AdAutoDeleteReceiver::class.java).apply {
            action = ACTION_CLEANUP_OLD_ADS
        }
        return PendingIntent.getBroadcast(
            context,
            REQUEST_CODE,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    fun cancelCleanup(context: Context) {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        val intent = Intent(context, AdAutoDeleteReceiver::class.java).apply {
            action = ACTION_CLEANUP_OLD_ADS
        }
        val existing = PendingIntent.getBroadcast(
            context,
            REQUEST_CODE,
            intent,
            PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
        )
        if (existing != null) {
            alarmManager.cancel(existing)
            existing.cancel()
        }
    }

    private fun scheduleAlarmAt(context: Context, triggerAtMillis: Long) {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        val pendingIntent = buildPendingIntent(context)
        val safeTriggerAt = maxOf(triggerAtMillis, System.currentTimeMillis() + 2_000L)

        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                if (alarmManager.canScheduleExactAlarms()) {
                    alarmManager.setExactAndAllowWhileIdle(
                        AlarmManager.RTC_WAKEUP,
                        safeTriggerAt,
                        pendingIntent
                    )
                } else {
                    alarmManager.setAndAllowWhileIdle(
                        AlarmManager.RTC_WAKEUP,
                        safeTriggerAt,
                        pendingIntent
                    )
                }
            } else {
                alarmManager.setExactAndAllowWhileIdle(
                    AlarmManager.RTC_WAKEUP,
                    safeTriggerAt,
                    pendingIntent
                )
            }
        } catch (_: SecurityException) {
            alarmManager.setAndAllowWhileIdle(
                AlarmManager.RTC_WAKEUP,
                safeTriggerAt,
                pendingIntent
            )
        }
    }

    suspend fun executeAndSchedule(context: Context): Int {
        val appCtx = context.applicationContext
        val prefsRepo = UserPreferencesRepository(appCtx)
        val prefs = prefsRepo.settingsFlow.first()
        val isVip = EntitlementSecurity.isStoredEntitlementVipActive(appCtx, prefs)
        if (!isVip || !prefs.adAutoDeleteEnabled || prefs.adAutoDeleteMinutes <= 0) {
            cancelCleanup(appCtx)
            return 0
        }

        val db = AppDatabase.getInstance(appCtx)
        val repository = SmsRepository(
            smsDao = db.smsDao(),
            deviceSmsReader = DeviceSmsReader(appCtx),
            contactsResolver = ContactsResolver(appCtx),
            smsSenderManager = SmsSenderManager(appCtx),
            prefsRepo = prefsRepo
        )
        val deleted = repository.cleanupOldBlockedAdsByMinutes(prefs.adAutoDeleteMinutes)
        val nextOldestTimestamp = db.smsDao().getOldestActiveAdTimestamp()
        if (nextOldestTimestamp != null) {
            val nextExpireAt = nextOldestTimestamp + prefs.adAutoDeleteMinutes.toLong() * 60_000L
            scheduleAlarmAt(appCtx, nextExpireAt)
        } else {
            cancelCleanup(appCtx)
        }
        return deleted
    }

    suspend fun scheduleNextCleanup(context: Context) {
        val appCtx = context.applicationContext
        val prefsRepo = UserPreferencesRepository(appCtx)
        val prefs = prefsRepo.settingsFlow.first()
        val isVip = EntitlementSecurity.isStoredEntitlementVipActive(appCtx, prefs)
        if (!isVip || !prefs.adAutoDeleteEnabled || prefs.adAutoDeleteMinutes <= 0) {
            cancelCleanup(appCtx)
            return
        }

        val oldestTimestamp = AppDatabase.getInstance(appCtx).smsDao().getOldestActiveAdTimestamp()
        if (oldestTimestamp == null) {
            cancelCleanup(appCtx)
            return
        }

        val expireAt = oldestTimestamp + prefs.adAutoDeleteMinutes.toLong() * 60_000L
        if (expireAt <= System.currentTimeMillis()) {
            executeAndSchedule(appCtx)
        } else {
            scheduleAlarmAt(appCtx, expireAt)
        }
    }
}
