package com.stockradar.widget.ui

import android.content.Context
import androidx.glance.GlanceId
import androidx.glance.action.ActionParameters
import androidx.glance.appwidget.action.ActionCallback
import androidx.glance.appwidget.state.updateAppWidgetState
import com.stockradar.widget.model.Market
import com.stockradar.widget.worker.StockSyncWorker

val PARAM_MARKET = ActionParameters.Key<String>("market")

class RefreshStocksAction : ActionCallback {
    override suspend fun onAction(
        context: Context,
        glanceId: GlanceId,
        parameters: ActionParameters
    ) {
        StockSyncWorker.triggerNow(context)
    }
}

class SelectMarketAction : ActionCallback {
    override suspend fun onAction(
        context: Context,
        glanceId: GlanceId,
        parameters: ActionParameters
    ) {
        val chosen = parameters[PARAM_MARKET] ?: Market.ALL.name
        updateAppWidgetState(context, glanceId) { prefs ->
            prefs[StockSyncWorker.KEY_SELECTED_MARKET] = chosen
        }
        StockRadarWidget().update(context, glanceId)
    }
}
