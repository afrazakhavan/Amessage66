package com.example.sms

import android.app.AlarmManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.example.data.local.AppDatabase
import com.example.data.local.UserPreferencesRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

class UnreadTickerService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var tickerLoopJob: Job? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        isRunning = true
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        isRunning = true
        cancelQuickSyncAlarm(applicationContext)
        promoteToForegroundWithPlaceholder()
        ensureTickerLoopRunning()
        return START_STICKY
    }

    private fun promoteToForegroundWithPlaceholder() {
        val placeholder = UnreadTickerNotificationManager.buildPlaceholderNotification(applicationContext)
        val fgsType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            ServiceInfo.FOREGROUND_SERVICE_TYPE_REMOTE_MESSAGING
        } else {
            0
        }
        runCatching {
            ServiceCompat.startForeground(
                this,
                UnreadTickerNotificationManager.UNREAD_TICKER_NOTIFICATION_ID,
                placeholder,
                fgsType
            )
        }
    }

    private fun ensureTickerLoopRunning() {
        if (tickerLoopJob?.isActive == true) return
        val appCtx = applicationContext
        val prefsRepo = UserPreferencesRepository(appCtx)
        val dao = AppDatabase.getInstance(appCtx).smsDao()

        tickerLoopJob = serviceScope.launch {
            combine(
                prefsRepo.settingsFlow,
                dao.observeUnreadCleanMessages(50),
                sessionUnlockedFlow
            ) { settings, unread, unlocked ->
                Triple(settings, unread, unlocked)
            }
                .distinctUntilChanged()
                .collectLatest { (settings, unread, unlocked) ->
                    val filtered = UnreadTickerNotificationManager.filterMessages(
                        unreadMessages = unread,
                        mode = settings.unreadNotifFilterMode
                    )
                    if (!UnreadTickerNotificationManager.shouldShow(appCtx, settings) || filtered.isEmpty()) {
                        UnreadTickerNotificationManager.cancel(appCtx)
                        stopSelfSafely()
                        return@collectLatest
                    }

                    val intervalMs = settings.unreadTickerIntervalSeconds.coerceIn(2, 60) * 1000L
                    var forceAdvanceNext = false
                    while (isActive) {
                        val built = UnreadTickerNotificationManager.pickNextAndBuild(
                            context = appCtx,
                            unreadMessages = unread,
                            settings = settings,
                            isAppLocked = settings.appLockEnabled && !unlocked,
                            forceAdvance = forceAdvanceNext
                        )
                        if (built == null) {
                            UnreadTickerNotificationManager.cancel(appCtx)
                            stopSelfSafely()
                            break
                        }
                        if (!isRunning) break
                        NotificationManagerCompat.from(appCtx).notify(
                            UnreadTickerNotificationManager.UNREAD_TICKER_NOTIFICATION_ID,
                            built.second
                        )
                        val manualAdvance = withTimeoutOrNull(intervalMs) {
                            UnreadTickerNotificationManager.manualAdvanceRequests.first()
                        }
                        forceAdvanceNext = manualAdvance == null
                    }
                }
        }
    }

    private fun stopSelfSafely() {
        isRunning = false
        tickerLoopJob?.cancel()
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onTaskRemoved(rootIntent: Intent?) {
        super.onTaskRemoved(rootIntent)
        val appCtx = applicationContext
        serviceScope.launch {
            val settings = runCatching { UserPreferencesRepository(appCtx).settingsFlow.first() }.getOrNull()
            if (settings != null && UnreadTickerNotificationManager.shouldShow(appCtx, settings)) {
                scheduleQuickSyncAlarm(appCtx, delayMs = 1_500L)
            }
        }
    }

    override fun onDestroy() {
        isRunning = false
        tickerLoopJob?.cancel()
        serviceScope.cancel()
        super.onDestroy()
    }

    companion object {
        @Volatile
        var isRunning: Boolean = false
            private set

        private val sessionUnlockedFlow = kotlinx.coroutines.flow.MutableStateFlow(false)

        var isSessionUnlocked: Boolean
            get() = sessionUnlockedFlow.value
            set(value) {
                sessionUnlockedFlow.value = value
            }

        private const val RESTART_ALARM_REQUEST_CODE = 884_299

        fun start(context: Context): Boolean {
            val appCtx = context.applicationContext
            return try {
                ContextCompat.startForegroundService(
                    appCtx,
                    Intent(appCtx, UnreadTickerService::class.java)
                )
                true
            } catch (_: IllegalStateException) {
                false
            } catch (_: SecurityException) {
                false
            }
        }

        fun stop(context: Context) {
            val appCtx = context.applicationContext
            isRunning = false
            cancelQuickSyncAlarm(appCtx)
            runCatching {
                appCtx.stopService(Intent(appCtx, UnreadTickerService::class.java))
            }
            UnreadTickerNotificationManager.cancel(appCtx)
        }

        suspend fun ensureRunningOrFallback(context: Context) {
            val appCtx = context.applicationContext
            val settings = UserPreferencesRepository(appCtx).settingsFlow.first()
            if (!UnreadTickerNotificationManager.shouldShow(appCtx, settings)) {
                stop(appCtx)
                return
            }
            val unread = AppDatabase.getInstance(appCtx).smsDao().getUnreadCleanMessagesOnce(50)
            val filtered = UnreadTickerNotificationManager.filterMessages(
                unreadMessages = unread,
                mode = settings.unreadNotifFilterMode
            )
            if (filtered.isEmpty()) {
                UnreadTickerNotificationManager.resetCycle(appCtx)
                stop(appCtx)
                return
            }

            if (isRunning) return

            val started = start(appCtx)
            if (!started) {
                // Fallback if OEM/Android restricts background FGS start (e.g. from BOOT_COMPLETED)
                UnreadTickerNotificationManager.pickNextAndPost(
                    context = appCtx,
                    unreadMessages = unread,
                    settings = settings,
                    isAppLocked = settings.appLockEnabled && !isSessionUnlocked,
                    forceAdvance = true
                )
                val intervalMs = settings.unreadTickerIntervalSeconds.coerceIn(2, 60) * 1000L
                scheduleQuickSyncAlarm(appCtx, delayMs = intervalMs)
            }
        }

        fun scheduleQuickSyncAlarm(context: Context, delayMs: Long = 1_500L) {
            val appCtx = context.applicationContext
            val alarmManager = appCtx.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
            val intent = Intent(appCtx, SmsNotificationActionReceiver::class.java).apply {
                action = SmsNotificationActionReceiver.ACTION_UNREAD_TICKER_SYNC
            }
            val pending = PendingIntent.getBroadcast(
                appCtx,
                RESTART_ALARM_REQUEST_CODE,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            val triggerAt = System.currentTimeMillis() + delayMs.coerceAtLeast(1_000L)
            try {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && !alarmManager.canScheduleExactAlarms()) {
                    alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pending)
                } else {
                    alarmManager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pending)
                }
            } catch (_: SecurityException) {
                alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pending)
            }
        }

        fun cancelQuickSyncAlarm(context: Context) {
            val appCtx = context.applicationContext
            val alarmManager = appCtx.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
            val intent = Intent(appCtx, SmsNotificationActionReceiver::class.java).apply {
                action = SmsNotificationActionReceiver.ACTION_UNREAD_TICKER_SYNC
            }
            val existing = PendingIntent.getBroadcast(
                appCtx,
                RESTART_ALARM_REQUEST_CODE,
                intent,
                PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
            )
            if (existing != null) {
                alarmManager.cancel(existing)
                existing.cancel()
            }
        }
    }
}
