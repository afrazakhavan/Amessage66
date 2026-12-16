package com.example.sms

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.core.text.BidiFormatter
import com.example.MainActivity
import java.util.Locale
import com.example.R
import com.example.billing.EntitlementSecurity
import com.example.data.local.SmsEntity
import com.example.data.local.UserSettings
import com.example.data.model.SenderPrivacyMode
import com.example.data.model.SmsCategory
import com.example.data.model.UnreadNotifFilterMode
import com.example.domain.classifier.IranianEntityMetadata
import com.example.security.SecurityLockHelper
import com.example.ui.components.UnreadTickerCycleSelector
import com.example.ui.components.formatRelativeTimeFa
import com.example.ui.components.toPersianDigits
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.asSharedFlow

object UnreadTickerNotificationManager {

    const val UNREAD_TICKER_CHANNEL_ID = "unread_messages_ticker_channel_v1"
    const val UNREAD_TICKER_NOTIFICATION_ID = 884201
    private const val STATE_PREFS_NAME = "separe_unread_ticker_state"
    private const val KEY_SHOWN_IDS = "shown_ids"
    private const val KEY_CURRENT_ID = "current_id"

    private val lock = Any()
    private var stateLoaded = false
    private var shownIdsInCycle: Set<String> = emptySet()
    private var currentMessageId: String? = null

    private val _manualAdvanceRequests = MutableSharedFlow<Unit>(extraBufferCapacity = 4)
    val manualAdvanceRequests = _manualAdvanceRequests.asSharedFlow()

    fun notifyManualAdvanceRequested() {
        _manualAdvanceRequests.tryEmit(Unit)
    }

    private fun ensureStateLoadedLocked(context: Context) {
        if (stateLoaded) return
        val prefs = context.applicationContext.getSharedPreferences(STATE_PREFS_NAME, Context.MODE_PRIVATE)
        shownIdsInCycle = prefs.getStringSet(KEY_SHOWN_IDS, emptySet())?.toSet() ?: emptySet()
        currentMessageId = prefs.getString(KEY_CURRENT_ID, null)
        stateLoaded = true
    }

    private fun persistStateLocked(context: Context) {
        val prefs = context.applicationContext.getSharedPreferences(STATE_PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit()
            .putStringSet(KEY_SHOWN_IDS, shownIdsInCycle.toSet())
            .putString(KEY_CURRENT_ID, currentMessageId)
            .apply()
    }

    fun filterMessages(
        unreadMessages: List<SmsEntity>,
        mode: UnreadNotifFilterMode
    ): List<SmsEntity> {
        return when (mode) {
            UnreadNotifFilterMode.ALL -> unreadMessages
            UnreadNotifFilterMode.IMPORTANT_ONLY -> unreadMessages.filter {
                it.isContact ||
                    it.category == SmsCategory.BANK_IMPORTANT ||
                    it.category == SmsCategory.OTP_SECURITY
            }
            UnreadNotifFilterMode.PERSONAL_CONTACTS -> unreadMessages.filter {
                it.isContact || it.category == SmsCategory.PERSONAL
            }
        }
    }

    fun resetCycle(context: Context? = null) {
        synchronized(lock) {
            shownIdsInCycle = emptySet()
            currentMessageId = null
            stateLoaded = true
            if (context != null) {
                persistStateLocked(context)
            }
        }
    }

    fun buildPlaceholderNotification(context: Context): Notification {
        ensureChannel(context)
        val launchIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
        }
        val contentPendingIntent = PendingIntent.getActivity(
            context,
            UNREAD_TICKER_NOTIFICATION_ID,
            launchIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        return NotificationCompat.Builder(context, UNREAD_TICKER_CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle("پیام‌های خوانده‌نشده شما")
            .setContentText("در حال آماده‌سازی مرور خودکار پیام‌ها...")
            .setCategory(NotificationCompat.CATEGORY_STATUS)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setOngoing(true)
            .setShowWhen(false)
            .setGroup("separe_unread_ticker_group")
            .setContentIntent(contentPendingIntent)
            .build()
    }

    fun pickNextAndPost(
        context: Context,
        unreadMessages: List<SmsEntity>,
        settings: UserSettings,
        isAppLocked: Boolean,
        forceAdvance: Boolean = true
    ): SmsEntity? {
        val result = pickNextAndBuild(
            context = context,
            unreadMessages = unreadMessages,
            settings = settings,
            isAppLocked = isAppLocked,
            forceAdvance = forceAdvance
        ) ?: run {
            cancel(context)
            return null
        }
        NotificationManagerCompat.from(context).notify(UNREAD_TICKER_NOTIFICATION_ID, result.second)
        return result.first
    }

    fun pickNextAndBuild(
        context: Context,
        unreadMessages: List<SmsEntity>,
        settings: UserSettings,
        isAppLocked: Boolean,
        forceAdvance: Boolean = true
    ): Pair<SmsEntity, Notification>? {
        if (!shouldShow(context, settings)) {
            return null
        }
        val filtered = filterMessages(unreadMessages, settings.unreadNotifFilterMode)
        if (filtered.isEmpty()) {
            resetCycle(context)
            return null
        }

        val (selected, positionInCycle) = synchronized(lock) {
            ensureStateLoadedLocked(context)
            val activeIds = filtered.mapTo(HashSet()) { it.id }
            shownIdsInCycle = shownIdsInCycle.filterTo(HashSet()) { it in activeIds }
            val existing = if (!forceAdvance) {
                currentMessageId?.let { prevId -> filtered.firstOrNull { it.id == prevId } }
            } else {
                null
            }
            if (existing != null) {
                persistStateLocked(context)
                existing to shownIdsInCycle.size.coerceAtLeast(1)
            } else {
                val pick = UnreadTickerCycleSelector.pickNext(
                    unreadMessages = filtered,
                    shownIdsInCycle = shownIdsInCycle,
                    currentId = currentMessageId
                )
                shownIdsInCycle = pick.nextShownIds
                currentMessageId = pick.selected?.id
                persistStateLocked(context)
                pick.selected to shownIdsInCycle.size.coerceAtLeast(1)
            }
        }

        if (selected == null) {
            return null
        }

        val notification = buildNotification(
            context = context,
            sms = selected,
            position = positionInCycle,
            totalCount = filtered.size,
            settings = settings,
            isAppLocked = isAppLocked
        )
        return selected to notification
    }

    fun shouldShowForEntitlement(
        settings: UserSettings,
        isVipActive: Boolean,
        hasNotificationPermission: Boolean = true,
        nowMillis: Long = System.currentTimeMillis()
    ): Boolean {
        if (!isVipActive) return false
        if (!settings.unreadNotifTickerEnabled) return false
        if (!hasNotificationPermission) return false
        if (settings.unreadNotifPauseInDnd && settings.dndEnabled) {
            val inQuietHours = SecurityLockHelper.isWithinDndQuietHours(
                nowMillis = nowMillis,
                startHour = settings.dndStartHour,
                startMinute = settings.dndStartMinute,
                endHour = settings.dndEndHour,
                endMinute = settings.dndEndMinute
            )
            if (inQuietHours) return false
        }
        return true
    }

    fun shouldShow(context: Context, settings: UserSettings): Boolean {
        val hasPerm = Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
            PackageManager.PERMISSION_GRANTED
        val isVipActive = EntitlementSecurity.isStoredEntitlementVipActive(context, settings)
        return shouldShowForEntitlement(
            settings = settings,
            isVipActive = isVipActive,
            hasNotificationPermission = hasPerm
        )
    }

    fun cancel(context: Context) {
        NotificationManagerCompat.from(context).cancel(UNREAD_TICKER_NOTIFICATION_ID)
    }

    private fun ensureChannel(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            val channel = NotificationChannel(
                UNREAD_TICKER_CHANNEL_ID,
                "پیام‌های خوانده‌نشده شما (مرورگر خودکار)",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "نمایش گردشی پیام‌های خوانده‌نشده صندوق پیام‌ها بدون صدا و مجزا از اعلان پیام جدید"
                setSound(null, null)
                enableVibration(false)
                enableLights(false)
                setShowBadge(false)
            }
            manager.createNotificationChannel(channel)
        }
    }

    private fun buildPreviewSnippet(body: String): String {
        val compact = body
            .replace("\r", " ")
            .replace("\n", " ")
            .replace(Regex("\\s+"), " ")
            .trim()
        return if (compact.length > 150) compact.take(147) + "..." else compact
    }

    private fun buildNotification(
        context: Context,
        sms: SmsEntity,
        position: Int,
        totalCount: Int,
        settings: UserSettings,
        isAppLocked: Boolean
    ): Notification {
        ensureChannel(context)

        val intervalSec = settings.unreadTickerIntervalSeconds.coerceIn(2, 60)
        val senderPrivacy = settings.senderNotificationPrivacy[sms.normalizedSender] ?: SenderPrivacyMode.DEFAULT
        val hideBodyForPrivacy = isAppLocked ||
            !settings.unreadNotifShowContent ||
            senderPrivacy == SenderPrivacyMode.HIDE_CONTENT

        val bidiFa = BidiFormatter.getInstance(Locale("fa", "IR"))
        val senderDisplay = bidiFa.unicodeWrap(IranianEntityMetadata.formatSenderForRtl(sms.displayTitle))
        val posFa = toPersianDigits(position.toString())
        val totalFa = toPersianDigits(totalCount.toString())
        val intervalFa = toPersianDigits(intervalSec.toString())
        val relTimeFa = formatRelativeTimeFa(sms.timestamp)
        val snippet = bidiFa.unicodeWrap(buildPreviewSnippet(sms.body))

        val title = "\u200Fپیام‌های خوانده‌نشده شما"
        val subText = "\u200Fمرور خودکار • $posFa از $totalFa • هر $intervalFa ثانیه"

        val senderPrefix = if (sms.isContact) "مخاطب" else "فرستنده"
        val collapsedText: String
        val expandedText: String
        if (isAppLocked) {
            collapsedText = "\u200F$totalFa پیام خوانده‌نشده دارید (برنامه قفل است)"
            expandedText = "\u200F📌 مرور پیام‌های خوانده‌نشده (اعلان پیام جدید نیست)\n" +
                "\u200Fتعداد کل پیام‌های خوانده‌نشده: $totalFa\n" +
                "\u200Fبه دلیل فعال بودن قفل امنیتی، متن پیام‌ها مخفی است."
        } else if (hideBodyForPrivacy) {
            collapsedText = "\u200F$senderPrefix: $senderDisplay (${sms.category.shortLabelFa}) • $relTimeFa"
            expandedText = "\u200F📌 مرور خودکار خوانده‌نشده‌ها (متمایز از پیام جدید)\n" +
                "\u200F$senderPrefix: $senderDisplay\n" +
                "\u200Fدسته: ${sms.category.titleFa} • $relTimeFa\n" +
                "\u200Fمتن پیام برای حفظ حریم خصوصی مخفی است."
        } else {
            collapsedText = "\u200F$senderDisplay: $snippet"
            expandedText = "\u200F📌 مرور خودکار خوانده‌نشده‌ها • $relTimeFa\n" +
                "\u200F$senderPrefix: $senderDisplay (${sms.category.titleFa})\n" +
                "\u200F«$snippet»"
        }

        val launchIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
            putExtra(MainActivity.EXTRA_OPEN_SENDER, sms.normalizedSender)
            putExtra(MainActivity.EXTRA_OPEN_ADDRESS, sms.sender)
            putExtra(MainActivity.EXTRA_OPEN_MESSAGE_ID, sms.id)
        }
        val contentPendingIntent = PendingIntent.getActivity(
            context,
            UNREAD_TICKER_NOTIFICATION_ID,
            launchIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val nextIntent = Intent(context, SmsNotificationActionReceiver::class.java).apply {
            action = SmsNotificationActionReceiver.ACTION_UNREAD_TICKER_NEXT
        }
        val nextPending = PendingIntent.getBroadcast(
            context,
            UNREAD_TICKER_NOTIFICATION_ID + 1,
            nextIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val markReadIntent = Intent(context, SmsNotificationActionReceiver::class.java).apply {
            action = SmsNotificationActionReceiver.ACTION_UNREAD_TICKER_MARK_READ
            putExtra(SmsNotificationActionReceiver.EXTRA_MESSAGE_ID, sms.id)
            putExtra(SmsNotificationActionReceiver.EXTRA_NORMALIZED_SENDER, sms.normalizedSender)
            putExtra(SmsNotificationActionReceiver.EXTRA_RAW_SENDER, sms.sender)
        }
        val markReadPending = PendingIntent.getBroadcast(
            context,
            UNREAD_TICKER_NOTIFICATION_ID + 2,
            markReadIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val stopIntent = Intent(context, SmsNotificationActionReceiver::class.java).apply {
            action = SmsNotificationActionReceiver.ACTION_UNREAD_TICKER_STOP
        }
        val stopPending = PendingIntent.getBroadcast(
            context,
            UNREAD_TICKER_NOTIFICATION_ID + 3,
            stopIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val tickerIconRes = when {
            sms.isSuspicious || !sms.scamWarningFa.isNullOrBlank() -> R.drawable.ic_notif_warning
            sms.extractedOtp != null || sms.category == SmsCategory.OTP_SECURITY -> R.drawable.ic_notif_otp
            sms.isContact -> R.drawable.ic_notif_contact
            sms.category == SmsCategory.BANK_IMPORTANT -> R.drawable.ic_notif_bank
            sms.category == SmsCategory.BILLS || sms.category == SmsCategory.SERVICE_BILL -> R.drawable.ic_notif_bill
            else -> R.drawable.ic_notif_sms
        }
        val builder = NotificationCompat.Builder(context, UNREAD_TICKER_CHANNEL_ID)
            .setSmallIcon(tickerIconRes)
            .setContentTitle(title)
            .setContentText(collapsedText)
            .setSubText(subText)
            .setStyle(
                NotificationCompat.BigTextStyle()
                    .setBigContentTitle("$title ($posFa از $totalFa)")
                    .setSummaryText("مرورگر داشبورد • اعلان پیام جدید نیست")
                    .bigText(expandedText)
            )
            .setCategory(NotificationCompat.CATEGORY_STATUS)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setOngoing(settings.unreadNotifOngoing)
            .setAutoCancel(false)
            .setShowWhen(false)
            .setGroup("separe_unread_ticker_group")
            .setContentIntent(contentPendingIntent)
            .addAction(android.R.drawable.ic_media_next, "پیام بعدی", nextPending)
            .addAction(android.R.drawable.ic_menu_view, "خوانده شد", markReadPending)
            .addAction(android.R.drawable.ic_menu_close_clear_cancel, "توقف مرور", stopPending)

        if (isAppLocked) {
            builder.setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
        }

        return builder.build()
    }
}
