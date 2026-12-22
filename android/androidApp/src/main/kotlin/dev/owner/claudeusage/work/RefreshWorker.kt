package dev.owner.claudeusage.work

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.OutOfQuotaPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import dev.owner.claudeusage.GaugeApplication
import dev.owner.claudeusage.data.RefreshReason
import java.util.concurrent.TimeUnit

/** Fetches usage every 15 minutes, the shortest gap Android allows, and at once after a tap on a widget. */
class RefreshWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val app = applicationContext as GaugeApplication
        app.repository.load()
        // A failed fetch keeps the saved numbers, and the next run is soon enough to try again.
        val result = try {
            app.repository.refresh()
        } finally {
            app.updating.value = false
        }
        val reason = if (inputData.getBoolean(TAPPED, false)) RefreshReason.Widget else RefreshReason.Background
        app.log.refreshed(reason, result, app.repository.cached.value?.snapshot)
        app.redrawWidgets()
        return Result.success()
    }

    companion object {
        private const val TAPPED = "tapped"

        fun schedule(context: Context) {
            val work = PeriodicWorkRequestBuilder<RefreshWorker>(15, TimeUnit.MINUTES)
                .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                .build()
            WorkManager.getInstance(context).enqueueUniquePeriodicWork("refresh", ExistingPeriodicWorkPolicy.KEEP, work)
        }

        fun now(context: Context) {
            val work = OneTimeWorkRequestBuilder<RefreshWorker>().setInputData(workDataOf(TAPPED to true))
                .setExpedited(OutOfQuotaPolicy.RUN_AS_NON_EXPEDITED_WORK_REQUEST).build()
            WorkManager.getInstance(context).enqueueUniqueWork("tapped", ExistingWorkPolicy.KEEP, work)
        }

        fun cancel(context: Context) {
            WorkManager.getInstance(context).cancelUniqueWork("refresh")
        }
    }
}
