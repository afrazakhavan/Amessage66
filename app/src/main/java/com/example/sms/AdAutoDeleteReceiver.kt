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

class AdAutoDeleteReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent?) {
        val pendingResult = goAsync()
        val appContext = context.applicationContext
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                val deleted = AdAutoDeleteManager.executeAndSchedule(appContext)
                val prefsRepo = UserPreferencesRepository(appContext)
                val prefs = prefsRepo.settingsFlow.first()
                var otpCleaned = 0
                if (prefs.otpAutoExpireHours > 0) {
                    val db = AppDatabase.getInstance(appContext)
                    val repository = SmsRepository(
                        smsDao = db.smsDao(),
                        deviceSmsReader = DeviceSmsReader(appContext),
                        contactsResolver = ContactsResolver(appContext),
                        smsSenderManager = SmsSenderManager(appContext),
                        prefsRepo = prefsRepo
                    )
                    otpCleaned = repository.runExpiredOtpCleanup(prefs.otpAutoExpireHours, prefs.otpExpireAction)
                }
                if (deleted > 0 || otpCleaned > 0) {
                    SepareWidgetProvider.requestUpdate(appContext)
                }
            } finally {
                pendingResult.finish()
            }
        }
    }
}
