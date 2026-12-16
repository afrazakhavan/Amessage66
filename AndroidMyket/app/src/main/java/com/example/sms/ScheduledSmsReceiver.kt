package com.example.sms

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import com.example.data.local.AppDatabase
import com.example.data.local.UserPreferencesRepository
import com.example.data.repository.SmsRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class ScheduledSmsReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent?) {
        val scheduledId = intent?.getLongExtra(ScheduledSmsManager.EXTRA_SCHEDULED_SMS_ID, -1L) ?: -1L
        if (scheduledId <= 0L) return

        val pendingResult = goAsync()
        val appContext = context.applicationContext
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                val db = AppDatabase.getInstance(appContext)
                val repository = SmsRepository(
                    smsDao = db.smsDao(),
                    deviceSmsReader = DeviceSmsReader(appContext),
                    contactsResolver = ContactsResolver(appContext),
                    smsSenderManager = SmsSenderManager(appContext),
                    prefsRepo = UserPreferencesRepository(appContext)
                )
                val item = db.smsDao().getScheduledSmsById(scheduledId) ?: return@launch
                val dispatchRes = repository.dispatchScheduledSmsFromAlarm(scheduledId)
                dispatchRes.onSuccess { summaryMsg ->
                    postDispatchNotification(
                        context = appContext,
                        scheduledId = scheduledId,
                        title = "پیامک زمان‌بندی‌شده ارسال شد",
                        body = "${item.displayTitle}: $summaryMsg",
                        normalizedSender = item.normalizedSender,
                        rawSender = item.recipientsList.firstOrNull().orEmpty()
                    )
                }.onFailure { err ->
                    postDispatchNotification(
                        context = appContext,
                        scheduledId = scheduledId,
                        title = "خطا در ارسال پیامک زمان‌بندی‌شده",
                        body = "${item.displayTitle}: ${err.message ?: "ارسال ناموفق بود"}",
                        normalizedSender = item.normalizedSender,
                        rawSender = item.recipientsList.firstOrNull().orEmpty()
                    )
                }
            } finally {
                pendingResult.finish()
            }
        }
    }

    private fun postDispatchNotification(
        context: Context,
        scheduledId: Long,
        title: String,
        body: String,
        normalizedSender: String,
        rawSender: String
    ) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            return
        }

        val channelId = "scheduled_sms_channel"
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                channelId,
                "پیامک‌های زمان‌بندی‌شده",
                NotificationManager.IMPORTANCE_DEFAULT
            ).apply {
                description = "اطلاع‌رسانی نتیجه ارسال پیامک‌های زمان‌بندی‌شده"
            }
            manager.createNotificationChannel(channel)
        }

        val launchIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
            if (normalizedSender.isNotBlank()) {
                putExtra(MainActivity.EXTRA_OPEN_SENDER, normalizedSender)
                putExtra(MainActivity.EXTRA_OPEN_ADDRESS, rawSender)
            }
        }
        val notifId = 85_000 + ((scheduledId and 0x0FFF).toInt())
        val contentIntent = PendingIntent.getActivity(
            context,
            notifId,
            launchIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(context, channelId)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setAutoCancel(true)
            .setContentIntent(contentIntent)
            .build()

        NotificationManagerCompat.from(context).notify(notifId, notification)
    }
}
