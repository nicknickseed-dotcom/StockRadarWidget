package com.stockradar.widget.ui

import android.content.Context
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import com.stockradar.widget.worker.StockSyncWorker

class StockRadarWidgetReceiver : GlanceAppWidgetReceiver() {

    override val glanceAppWidget: GlanceAppWidget = StockRadarWidget()

    override fun onEnabled(context: Context) {
        super.onEnabled(context)
        StockSyncWorker.schedulePeriodic(context)
        StockSyncWorker.triggerNow(context)
    }

    override fun onDisabled(context: Context) {
        super.onDisabled(context)
        StockSyncWorker.cancelPeriodic(context)
    }
}
