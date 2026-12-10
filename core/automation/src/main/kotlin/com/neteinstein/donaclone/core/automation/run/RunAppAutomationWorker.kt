package com.neteinstein.donaclone.core.automation.run

import android.content.Context
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.ForegroundInfo
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.OutOfQuotaPolicy
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.neteinstein.donaclone.core.common.DonaFailure
import com.neteinstein.donaclone.core.common.DonaResult
import com.neteinstein.donaclone.core.domain.usecase.AppAutomationOutcome
import com.neteinstein.donaclone.core.domain.usecase.GetAppAutomationUseCase
import com.neteinstein.donaclone.core.domain.usecase.RunAppAutomationUseCase
import org.koin.core.component.KoinComponent
import org.koin.core.component.inject
import timber.log.Timber
import java.util.concurrent.TimeUnit

/**
 * Runs one app automation once its trigger fired: checks its conditions, then sends its
 * actions, or, for an automation that asks first, puts the question to the user and leaves it
 * there; their yes queues a second, confirmed run that only sends. Goes through WorkManager rather than straight from the broadcast because a run means
 * signing in to the hub, which can take longer than a broadcast may, and because it can wait for
 * a network and retry when the hub can't be reached (the phone is often between networks right
 * when you arrive or leave).
 */
class RunAppAutomationWorker(
    context: Context,
    params: WorkerParameters,
) : CoroutineWorker(context, params),
    KoinComponent {
    private val getAppAutomation: GetAppAutomationUseCase by inject()
    private val runAppAutomation: RunAppAutomationUseCase by inject()
    private val notifications: AppAutomationNotifications by inject()

    override suspend fun doWork(): Result {
        val automation = getAppAutomation(inputData.getLong(KEY_AUTOMATION_ID, -1))
        // Deleted or switched off since the trigger fired.
        if (automation == null || !automation.enabled) return Result.success()

        val confirmed = inputData.getBoolean(KEY_CONFIRMED, false)
        return when (val result = runAppAutomation(automation, requestedByUser = confirmed)) {
            is DonaResult.Success -> {
                when (val outcome = result.data) {
                    is AppAutomationOutcome.Ran -> notifications.showResult(automation, failureMessage = null)
                    is AppAutomationOutcome.NeedsConfirmation ->
                        if (!notifications.ask(automation)) {
                            Timber.w("App automation %d couldn't ask: its notifications are turned off", automation.id)
                        }
                    // Not worth a notification: "it's not dark yet" is the automation doing its job.
                    is AppAutomationOutcome.Skipped ->
                        Timber.i("App automation %d skipped: %s doesn't hold", automation.id, outcome.unmet)
                }
                Result.success()
            }
            is DonaResult.Error -> {
                val failure = result.failure
                Timber.w("App automation %d failed (attempt %d): %s", automation.id, runAttemptCount + 1, failure)
                if (failure is DonaFailure.Unreachable && runAttemptCount < MAX_ATTEMPTS - 1) {
                    Result.retry()
                } else {
                    notifications.showResult(automation, failure.message ?: "Something went wrong talking to the hub")
                    Result.failure()
                }
            }
        }
    }

    override suspend fun getForegroundInfo(): ForegroundInfo = notifications.foregroundInfo()

    companion object {
        private const val KEY_AUTOMATION_ID = "automationId"
        private const val KEY_CONFIRMED = "confirmed"
        private const val MAX_ATTEMPTS = 3

        /**
         * Queues a run. A run already queued or under way for the same automation wins, so a
         * trigger that fires twice in quick succession doesn't send everything twice.
         * [confirmed] is for the user's yes to the automation's question: that run sends the
         * actions without checking or asking again, and is queued apart from triggered ones.
         */
        fun enqueue(
            context: Context,
            automationId: Long,
            confirmed: Boolean = false,
        ) {
            val request =
                OneTimeWorkRequestBuilder<RunAppAutomationWorker>()
                    .setInputData(workDataOf(KEY_AUTOMATION_ID to automationId, KEY_CONFIRMED to confirmed))
                    .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                    .setExpedited(OutOfQuotaPolicy.RUN_AS_NON_EXPEDITED_WORK_REQUEST)
                    .setBackoffCriteria(BackoffPolicy.LINEAR, 30, TimeUnit.SECONDS)
                    .build()
            WorkManager
                .getInstance(context)
                .enqueueUniqueWork("app-automation-${if (confirmed) "confirmed" else "run"}-$automationId", ExistingWorkPolicy.KEEP, request)
        }
    }
}
