package com.stockradar.widget.ui

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.glance.appwidget.updateAll
import com.stockradar.widget.worker.StockSyncWorker
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/** After the app is updated, redraw placed widgets with the new layout and fetch fresh prices. */
class AppUpdatedReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_MY_PACKAGE_REPLACED) return
        val appContext = context.applicationContext
        val pending = goAsync()
        CoroutineScope(Dispatchers.Default).launch {
            try {
                StockRadarWidget().updateAll(appContext)
                StockSyncWorker.schedulePeriodic(appContext)
                StockSyncWorker.triggerNow(appContext)
            } finally {
                pending.finish()
            }
        }
    }
}
