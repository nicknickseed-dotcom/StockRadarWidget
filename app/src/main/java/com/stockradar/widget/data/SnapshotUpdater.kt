package com.stockradar.widget.data

import android.content.Context
import androidx.datastore.preferences.core.Preferences
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.appwidget.state.getAppWidgetState
import androidx.glance.appwidget.state.updateAppWidgetState
import androidx.glance.appwidget.updateAll
import androidx.glance.state.PreferencesGlanceStateDefinition
import com.stockradar.widget.model.WidgetSnapshot
import com.stockradar.widget.notify.BreakoutNotifier
import com.stockradar.widget.notify.DividendNotifier
import com.stockradar.widget.ui.StockRadarWidget
import com.stockradar.widget.worker.StockSyncWorker
import kotlinx.serialization.json.Json

/**
 * Fetches prices and writes them to every placed widget.
 * Used by both the background worker and the in-app refresh button.
 */
object SnapshotUpdater {

    private val json = Json { ignoreUnknownKeys = true }

    suspend fun refresh(context: Context): WidgetSnapshot {
        val appContext = context.applicationContext
        val fresh = StockRepository().fetchRankedStocks()

        val manager = GlanceAppWidgetManager(appContext)
        val glanceIds = manager.getGlanceIds(StockRadarWidget::class.java)

        glanceIds.forEach { glanceId ->
            val toStore = if (fresh.isSampleFallback) {
                // Fetch failed: keep the last real prices if we have them, and just show the error.
                val prefs = getAppWidgetState<Preferences>(appContext, PreferencesGlanceStateDefinition, glanceId)
                val previous = prefs[StockSyncWorker.KEY_SNAPSHOT_JSON]?.let {
                    runCatching { json.decodeFromString(WidgetSnapshot.serializer(), it) }.getOrNull()
                }
                if (previous != null && !previous.isSampleFallback && previous.picks.isNotEmpty()) {
                    previous.copy(errorMessage = fresh.errorMessage)
                } else {
                    fresh
                }
            } else {
                fresh
            }
            val payload = json.encodeToString(WidgetSnapshot.serializer(), toStore)
            updateAppWidgetState(appContext, glanceId) { prefs ->
                prefs[StockSyncWorker.KEY_SNAPSHOT_JSON] = payload
            }
        }
        StockRadarWidget().updateAll(appContext)
        if (!fresh.isSampleFallback) {
            runCatching { BreakoutNotifier.check(appContext, fresh.picks) }
            runCatching { DividendNotifier.check(appContext, fresh.picks) }
        }
        return fresh
    }
}
