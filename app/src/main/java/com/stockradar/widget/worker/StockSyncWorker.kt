package com.stockradar.widget.worker

import android.content.Context
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.appwidget.state.updateAppWidgetState
import androidx.glance.appwidget.updateAll
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.stockradar.widget.data.StockRepository
import com.stockradar.widget.ui.StockRadarWidget
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.util.concurrent.TimeUnit

class StockSyncWorker(
    private val appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    private val repository = StockRepository()

    override suspend fun doWork(): Result {
        val snapshot = repository.fetchRankedStocks()
        val payload = Json.encodeToString(snapshot)

        val manager = GlanceAppWidgetManager(appContext)
        val glanceIds = manager.getGlanceIds(StockRadarWidget::class.java)

        glanceIds.forEach { glanceId ->
            updateAppWidgetState(appContext, glanceId) { prefs ->
                prefs[KEY_SNAPSHOT_JSON] = payload
            }
        }
        StockRadarWidget().updateAll(appContext)
        return Result.success()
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
            val request = OneTimeWorkRequestBuilder<StockSyncWorker>().build()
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
