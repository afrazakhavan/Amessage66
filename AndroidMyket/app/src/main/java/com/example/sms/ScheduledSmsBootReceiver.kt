package com.example.sms

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.example.data.local.AppDatabase
import com.example.data.local.UserPreferencesRepository
import com.example.data.repository.SmsRepository
import com.example.widget.SepareWidgetProvider
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

class ScheduledSmsBootReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent?) {
        val action = intent?.action ?: return
        val supportedActions = setOf(
            Intent.ACTION_BOOT_COMPLETED,
            Intent.ACTION_MY_PACKAGE_REPLACED,
            Intent.ACTION_TIME_CHANGED,
            Intent.ACTION_TIMEZONE_CHANGED,
            "android.intent.action.QUICKBOOT_POWERON",
            "com.htc.intent.action.QUICKBOOT_POWERON"
        )
        if (action !in supportedActions) return

        val pendingResult = goAsync()
        val appContext = context.applicationContext
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                ScheduledSmsManager.rescheduleAllPending(appContext)
                AdAutoDeleteManager.scheduleNextCleanup(appContext)
                SpamBankSyncScheduler.rescheduleFromPrefs(appContext)

                val prefsRepo = UserPreferencesRepository(appContext)
                val prefs = prefsRepo.settingsFlow.first()
                if (prefs.otpAutoExpireHours > 0) {
                    val db = AppDatabase.getInstance(appContext)
                    val repository = SmsRepository(
                        smsDao = db.smsDao(),
                        deviceSmsReader = DeviceSmsReader(appContext),
                        contactsResolver = ContactsResolver(appContext),
                        smsSenderManager = SmsSenderManager(appContext),
                        prefsRepo = prefsRepo
                    )
                    repository.runExpiredOtpCleanup(prefs.otpAutoExpireHours, prefs.otpExpireAction)
                }

                SepareWidgetProvider.requestUpdate(appContext)
                UnreadTickerService.ensureRunningOrFallback(appContext)
            } finally {
                pendingResult.finish()
            }
        }
    }
}
