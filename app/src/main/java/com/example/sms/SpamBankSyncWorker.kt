package com.example.sms

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.example.data.local.UserPreferencesRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.first

class SpamBankSyncWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        return try {
            val syncResult = SpamBankSyncScheduler.executePeriodicSync(
                context = applicationContext,
                force = false,
                scheduleNextAfterExecution = false
            )
            if (syncResult.isFailure) {
                return Result.retry()
            }

            val latest = UserPreferencesRepository(applicationContext).settingsFlow.first()
            val lastSyncAt = if (syncResult.getOrNull() == null) {
                // Not eligible yet (or a concurrent sync already refreshed the bank); avoid an
                // immediate loop and check again in 24 hours.
                System.currentTimeMillis()
            } else {
                latest.lastPeriodicSpamSyncAt
            }
            SpamBankSyncScheduler.scheduleNextSync(
                context = applicationContext,
                lastSyncAtMs = lastSyncAt,
                afterCurrentWork = true
            )
            Result.success()
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            Result.retry()
        }
    }
}
