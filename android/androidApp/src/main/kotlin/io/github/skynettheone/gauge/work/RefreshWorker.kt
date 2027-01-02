package io.github.skynettheone.gauge.work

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
import io.github.skynettheone.gauge.GaugeApplication
import io.github.skynettheone.gauge.data.RefreshReason
import io.github.skynettheone.gauge.data.RefreshResult
import java.util.concurrent.TimeUnit
import kotlin.time.Clock
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime

/** Fetches usage every 15 minutes, the shortest gap Android allows, and at once after a tap on a widget. */
class RefreshWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val app = applicationContext as GaugeApplication
        app.repository.load()
        // A failed fetch keeps the saved numbers, and the next run is soon enough to try again.
        val tapped = inputData.getBoolean(TAPPED, false)
        val result = try {
            app.repository.refresh().also {
                if (tapped && it == RefreshResult.Ok && app.repository.isPaired()) {
                    restart(app)
                    app.repository.refreshFromLaptop()
                }
            }
        } finally {
            app.updating.value = false
        }
        val reason = if (tapped) RefreshReason.Widget else RefreshReason.Background
        app.log.refreshed(reason, result, app.repository.cached.value?.snapshot)
        app.redrawWidgets()
        // Even when the refresh failed, because a newer version may be what fixes it.
        if (!tapped) app.updates.inBackground(app.settings.load(), Clock.System.now().toLocalDateTime(TimeZone.currentSystemDefault()).time, app.notifier::update)
        return Result.success()
    }

    companion object {
        private const val TAPPED = "tapped"

        private fun every15Minutes() = PeriodicWorkRequestBuilder<RefreshWorker>(15, TimeUnit.MINUTES)
            .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())

        /** Starts the background refresh, or leaves it as it is when it's already on. */
        fun schedule(context: Context) {
            WorkManager.getInstance(context).enqueueUniquePeriodicWork("refresh", ExistingPeriodicWorkPolicy.KEEP, every15Minutes().build())
        }

        /** The numbers are fresh, so the next background refresh is 15 minutes from now. */
        fun restart(context: Context) {
            val work = every15Minutes().setInitialDelay(15, TimeUnit.MINUTES).build()
            WorkManager.getInstance(context).enqueueUniquePeriodicWork("refresh", ExistingPeriodicWorkPolicy.CANCEL_AND_REENQUEUE, work)
        }

        fun now(context: Context) {
            val work = OneTimeWorkRequestBuilder<RefreshWorker>().setInputData(workDataOf(TAPPED to true))
                .setExpedited(OutOfQuotaPolicy.RUN_AS_NON_EXPEDITED_WORK_REQUEST).build()
            WorkManager.getInstance(context).enqueueUniqueWork("tapped", ExistingWorkPolicy.APPEND_OR_REPLACE, work)
        }

        fun cancel(context: Context) {
            WorkManager.getInstance(context).cancelUniqueWork("refresh")
        }
    }
}
