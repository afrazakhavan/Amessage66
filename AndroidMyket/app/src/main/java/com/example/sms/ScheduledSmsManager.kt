package com.example.sms

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import com.example.data.local.AppDatabase

object ScheduledSmsManager {

    const val EXTRA_SCHEDULED_SMS_ID = "extra_scheduled_sms_id"

    fun canScheduleExactAlarms(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return true
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return false
        return alarmManager.canScheduleExactAlarms()
    }

    fun createExactAlarmSettingsIntent(context: Context): Intent? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return null
        return Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM).apply {
            data = Uri.parse("package:${context.packageName}")
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
    }

    private fun buildPendingIntent(context: Context, scheduledId: Long): PendingIntent {
        val intent = Intent(context, ScheduledSmsReceiver::class.java).apply {
            action = "com.example.ACTION_SEND_SCHEDULED_SMS"
            putExtra(EXTRA_SCHEDULED_SMS_ID, scheduledId)
        }
        val requestCode = 900_000 + ((scheduledId and 0x0FFFFFFFL).toInt())
        return PendingIntent.getBroadcast(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    fun scheduleAlarm(context: Context, scheduledId: Long, triggerAtMillis: Long) {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        val pendingIntent = buildPendingIntent(context, scheduledId)
        val safeTriggerAt = maxOf(triggerAtMillis, System.currentTimeMillis() + 1_200L)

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

    fun cancelAlarm(context: Context, scheduledId: Long) {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        val intent = Intent(context, ScheduledSmsReceiver::class.java).apply {
            action = "com.example.ACTION_SEND_SCHEDULED_SMS"
            putExtra(EXTRA_SCHEDULED_SMS_ID, scheduledId)
        }
        val requestCode = 900_000 + ((scheduledId and 0x0FFFFFFFL).toInt())
        val existing = PendingIntent.getBroadcast(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
        )
        if (existing != null) {
            alarmManager.cancel(existing)
            existing.cancel()
        }
    }

    suspend fun rescheduleAllPending(context: Context) {
        val dao = AppDatabase.getInstance(context).smsDao()
        val pending = dao.getPendingScheduledSmsOnce()
        val now = System.currentTimeMillis()
        pending.forEachIndexed { idx, item ->
            val targetAt = if (item.scheduledAt <= now) now + (idx + 1) * 1_500L else item.scheduledAt
            scheduleAlarm(context, item.id, targetAt)
        }
    }
}
