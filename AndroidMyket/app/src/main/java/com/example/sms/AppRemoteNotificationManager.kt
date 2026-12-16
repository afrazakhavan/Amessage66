package com.example.sms

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import com.example.billing.AppNotificationDto
import com.example.ui.RemoteActionLinkResolver

object AppRemoteNotificationManager {

    private const val CHANNEL_ID = "app_announcements_channel_v1"
    private const val CHANNEL_NAME_FA = "اطلاعیه‌ها و تخفیف‌های سپر پیامک"
    private const val SILENT_CHANNEL_ID = "app_announcements_silent_v1"
    private const val SILENT_CHANNEL_NAME_FA = "اطلاعیه‌های بی‌صدا و معمولی"
    private const val BASE_NOTIF_ID = 42_000

    fun ensureChannel(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
            if (manager.getNotificationChannel(CHANNEL_ID) == null) {
                val channel = NotificationChannel(
                    CHANNEL_ID,
                    CHANNEL_NAME_FA,
                    NotificationManager.IMPORTANCE_HIGH
                ).apply {
                    description = "پیام‌های مدیریت، تخفیف‌ها و اطلاعیه‌های اشتراک ویژه سپر پیامک"
                    enableVibration(true)
                }
                manager.createNotificationChannel(channel)
            }
            if (manager.getNotificationChannel(SILENT_CHANNEL_ID) == null) {
                val silentChannel = NotificationChannel(
                    SILENT_CHANNEL_ID,
                    SILENT_CHANNEL_NAME_FA,
                    NotificationManager.IMPORTANCE_LOW
                ).apply {
                    description = "اطلاعیه‌های بی‌صدای مدیریت"
                    setSound(null, null)
                    enableVibration(false)
                }
                manager.createNotificationChannel(silentChannel)
            }
        }
    }

    fun hasNotificationPermission(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            NotificationManagerCompat.from(context).areNotificationsEnabled()
        }
    }

    fun showNotification(context: Context, notif: AppNotificationDto): Boolean {
        if (!notif.showPush) {
            return false
        }
        ensureChannel(context)
        if (!hasNotificationPermission(context)) {
            return false
        }

        val promo = notif.promoCode?.trim()?.takeIf { it.isNotBlank() }
        val resolvedActionUrl = RemoteActionLinkResolver.withPromoCode(notif.actionUrl, promo)
        val notifId = BASE_NOTIF_ID + ((notif.id % 10_000L).toInt().coerceAtLeast(1))

        val tapIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
            data = Uri.parse("separe://notif/${notif.id}")
            putExtra(MainActivity.EXTRA_OPEN_SUBSCRIPTION, true)
            if (!resolvedActionUrl.isNullOrBlank()) {
                putExtra(MainActivity.EXTRA_OPEN_NOTIF_ACTION, resolvedActionUrl)
            }
        }

        val pendingIntent = PendingIntent.getActivity(
            context,
            notifId,
            tapIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val displayBody = if (promo != null) {
            "${notif.body}\nکد هدیه/تخفیف: \u2066$promo\u2069"
        } else {
            notif.body
        }

        val useSilentChannel = !notif.soundEnabled
        val targetChannel = if (useSilentChannel) SILENT_CHANNEL_ID else CHANNEL_ID
        val compatPriority = when {
            useSilentChannel -> NotificationCompat.PRIORITY_LOW
            notif.priority == "normal" -> NotificationCompat.PRIORITY_DEFAULT
            else -> NotificationCompat.PRIORITY_HIGH
        }

        val builder = NotificationCompat.Builder(context, targetChannel)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle(notif.title)
            .setContentText(displayBody)
            .setStyle(NotificationCompat.BigTextStyle().bigText(displayBody))
            .setPriority(compatPriority)
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)

        if (useSilentChannel) {
            builder.setSilent(true)
        }

        if (promo != null) {
            val copyIntent = Intent(context, SmsNotificationActionReceiver::class.java).apply {
                action = SmsNotificationActionReceiver.ACTION_COPY_PROMO_CODE
                data = Uri.parse("separe://promo/${notif.id}")
                putExtra(SmsNotificationActionReceiver.EXTRA_PROMO_CODE, promo)
                putExtra(SmsNotificationActionReceiver.EXTRA_NOTIFICATION_ID, notifId)
            }
            val copyPendingIntent = PendingIntent.getBroadcast(
                context,
                notifId + 20_000,
                copyIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            builder.addAction(0, "کپی کد", copyPendingIntent)
        }

        return runCatching {
            NotificationManagerCompat.from(context).notify(notifId, builder.build())
            true
        }.getOrDefault(false)
    }
}
