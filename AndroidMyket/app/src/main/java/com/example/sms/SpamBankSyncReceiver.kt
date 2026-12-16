package com.example.sms

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.example.widget.SepareWidgetProvider
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class SpamBankSyncReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent?) {
        val pendingResult = goAsync()
        val appContext = context.applicationContext
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                val res = SpamBankSyncScheduler.executePeriodicSync(appContext, force = false)
                if ((res.getOrNull()?.downloadedNewCount ?: 0) > 0) {
                    SepareWidgetProvider.requestUpdate(appContext)
                }
            } finally {
                pendingResult.finish()
            }
        }
    }
}
