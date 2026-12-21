package com.stockradar.widget.worker

import android.content.Context
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.stockradar.widget.data.SnapshotUpdater
import java.util.concurrent.TimeUnit

class StockSyncWorker(
    private val appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val snapshot = SnapshotUpdater.refresh(appContext)
        // Network may be blocked right after boot / in battery saver: let WorkManager retry a few times.
        return if (snapshot.isSampleFallback && runAttemptCount < 3) Result.retry() else Result.success()
    }

    companion object {
        val KEY_SNAPSHOT_JSON = stringPreferencesKey("stock_radar_snapshot_json")
        val KEY_SELECTED_MARKET = stringPreferencesKey("stock_radar_market_filter")

        private const val PERIODIC_WORK_NAME = "stock_radar_periodic_sync"
        private const val IMMEDIATE_WORK_NAME = "stock_radar_immediate_sync"

        fun schedulePeriodic(context: Context) {
            val constraints = Constraints.Builder()
                .setRequiredNetworkType(NetworkType.CONNECTED)
                .build()

            val request = PeriodicWorkRequestBuilder<StockSyncWorker>(30, TimeUnit.MINUTES)
                .setConstraints(constraints)
                .build()

            WorkManager.getInstance(context).enqueueUniquePeriodicWork(
                PERIODIC_WORK_NAME,
                ExistingPeriodicWorkPolicy.KEEP,
                request
            )
        }

        fun triggerNow(context: Context) {
            val request = OneTimeWorkRequestBuilder<StockSyncWorker>()
                .setConstraints(
                    Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()
                )
                .build()
            WorkManager.getInstance(context).enqueueUniqueWork(
                IMMEDIATE_WORK_NAME,
                ExistingWorkPolicy.REPLACE,
                request
            )
        }

        fun cancelPeriodic(context: Context) {
            WorkManager.getInstance(context).cancelUniqueWork(PERIODIC_WORK_NAME)
        }
    }
}
