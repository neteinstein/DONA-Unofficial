package com.neteinstein.donaclone.core.automation.wifi

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import org.koin.core.component.KoinComponent
import org.koin.core.component.inject
import java.util.concurrent.TimeUnit

/** A Wi-Fi check run by WorkManager: every 15 minutes as a backstop (Android only wakes the app
 * when a network appears, not when one goes), and once to confirm a disconnect. */
class WifiCheckWorker(
    context: Context,
    params: WorkerParameters,
) : CoroutineWorker(context, params),
    KoinComponent {
    private val tracker: WifiStateTracker by inject()

    override suspend fun doWork(): Result {
        tracker.check()
        return Result.success()
    }

    companion object {
        private const val PERIODIC_WORK = "app-automation-wifi-periodic"
        private const val CONFIRMATION_WORK = "app-automation-wifi-confirm"

        fun schedulePeriodic(context: Context) {
            WorkManager.getInstance(context).enqueueUniquePeriodicWork(
                PERIODIC_WORK,
                ExistingPeriodicWorkPolicy.KEEP,
                PeriodicWorkRequestBuilder<WifiCheckWorker>(15, TimeUnit.MINUTES).build(),
            )
        }

        fun cancelPeriodic(context: Context) {
            WorkManager.getInstance(context).cancelUniqueWork(PERIODIC_WORK)
        }

        fun scheduleConfirmation(
            context: Context,
            delayMillis: Long,
        ) {
            WorkManager.getInstance(context).enqueueUniqueWork(
                CONFIRMATION_WORK,
                ExistingWorkPolicy.REPLACE,
                OneTimeWorkRequestBuilder<WifiCheckWorker>().setInitialDelay(delayMillis, TimeUnit.MILLISECONDS).build(),
            )
        }
    }
}
