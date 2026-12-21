package com.stockradar.widget.notify

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.stockradar.widget.MainActivity
import com.stockradar.widget.R
import com.stockradar.widget.model.StockPick
import java.time.LocalDate
import java.util.Locale

/**
 * Posts a notification when a watched stock closes above its 20-day resistance.
 * Each stock alerts at most once per day.
 */
object BreakoutNotifier {

    private const val CHANNEL_ID = "breakout_alerts"
    private const val PREFS = "breakout_notifier"
    private const val KEY_ENABLED = "enabled"
    private const val KEY_SENT = "sent"          // set of "TICKER|yyyy-MM-dd"
    private const val SUMMARY_ID = 9000

    fun isEnabled(context: Context): Boolean =
        prefs(context).getBoolean(KEY_ENABLED, true)

    fun setEnabled(context: Context, enabled: Boolean) {
        prefs(context).edit().putBoolean(KEY_ENABLED, enabled).apply()
    }

    fun hasPermission(context: Context): Boolean =
        Build.VERSION.SDK_INT < 33 ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
            PackageManager.PERMISSION_GRANTED

    /** Called after every successful price refresh. */
    fun check(context: Context, picks: List<StockPick>) {
        if (!isEnabled(context) || !hasPermission(context)) return
        val today = LocalDate.now().toString()
        val sent = prefs(context).getStringSet(KEY_SENT, emptySet()).orEmpty()
            .filter { it.endsWith("|$today") }          // forget earlier days
            .toMutableSet()

        val fresh = picks.filter { it.isBreakout && "${it.ticker}|$today" !in sent }
        if (fresh.isEmpty()) return

        post(context, fresh.sortedByDescending { it.score })
        fresh.forEach { sent.add("${it.ticker}|$today") }
        prefs(context).edit().putStringSet(KEY_SENT, sent).apply()
    }

    /** Sends a sample alert so the user can see what it looks like. */
    fun sendTest(context: Context, sample: StockPick?) {
        val pick = sample ?: StockPick(
            ticker = "NVDA", displaySymbol = "NVDA", market = com.stockradar.widget.model.Market.US,
            price = 138.40, currency = "$", changePct = 3.42, score = 94,
            signal = com.stockradar.widget.model.SignalType.BREAKOUT,
            reasonTh = "ทะลุแนวต้าน 20 วัน", rsi14 = 62.4, name = "NVIDIA",
            resistance = 135.20, isBreakout = true
        )
        post(context, listOf(pick), isTest = true)
    }

    private fun post(context: Context, stocks: List<StockPick>, isTest: Boolean = false) {
        if (!hasPermission(context)) return
        ensureChannel(context)
        val nm = NotificationManagerCompat.from(context)
        val prefix = if (isTest) "[ทดสอบ] " else ""

        stocks.forEach { s ->
            val n = NotificationCompat.Builder(context, CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_stat_radar)
                .setColor(0xFF10B981.toInt())
                .setContentTitle("$prefix🚀 ${s.displaySymbol} ทะลุแนวต้าน 20 วัน")
                .setContentText(
                    "ราคา ${money(s, s.price)} (${pct(s.changePct)}) เหนือแนวต้าน ${money(s, s.resistance)} • ★${s.score}"
                )
                .setStyle(
                    NotificationCompat.BigTextStyle().bigText(
                        "${s.name.ifEmpty { s.displaySymbol }}\n" +
                            "ราคา ${money(s, s.price)} (${pct(s.changePct)})\n" +
                            "แนวต้าน 20 วัน ${money(s, s.resistance)} • RSI ${s.rsi14} • Radar Score ${s.score}"
                    )
                )
                .setContentIntent(quoteIntent(context, s))
                .setAutoCancel(true)
                .setGroup(CHANNEL_ID)
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .build()
            try {
                nm.notify(s.ticker.hashCode(), n)
            } catch (_: SecurityException) {
            }
        }

        if (stocks.size > 1) {
            val inbox = NotificationCompat.InboxStyle()
            stocks.take(6).forEach { inbox.addLine("${it.displaySymbol}  ${money(it, it.price)}  ${pct(it.changePct)}") }
            val summary = NotificationCompat.Builder(context, CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_stat_radar)
                .setColor(0xFF10B981.toInt())
                .setContentTitle("$prefix🚀 ${stocks.size} หุ้นทะลุแนวต้าน")
                .setContentText(stocks.joinToString(", ") { it.displaySymbol })
                .setStyle(inbox)
                .setContentIntent(appIntent(context))
                .setAutoCancel(true)
                .setGroup(CHANNEL_ID)
                .setGroupSummary(true)
                .build()
            try {
                nm.notify(SUMMARY_ID, summary)
            } catch (_: SecurityException) {
            }
        }
    }

    private fun ensureChannel(context: Context) {
        val nm = context.getSystemService(NotificationManager::class.java)
        if (nm.getNotificationChannel(CHANNEL_ID) == null) {
            nm.createNotificationChannel(
                NotificationChannel(CHANNEL_ID, "หุ้นทะลุแนวต้าน", NotificationManager.IMPORTANCE_HIGH).apply {
                    description = "แจ้งเตือนเมื่อหุ้นในรายการปิดเหนือราคาสูงสุด 20 วันก่อนหน้า"
                }
            )
        }
    }

    private fun quoteIntent(context: Context, s: StockPick): PendingIntent =
        PendingIntent.getActivity(
            context,
            s.ticker.hashCode(),
            Intent(Intent.ACTION_VIEW, Uri.parse("https://finance.yahoo.com/quote/${s.ticker}")),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

    private fun appIntent(context: Context): PendingIntent =
        PendingIntent.getActivity(
            context,
            SUMMARY_ID,
            Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

    private fun money(s: StockPick, v: Double) = s.currency + String.format(Locale.US, "%,.2f", v)
    private fun pct(v: Double) = (if (v >= 0) "+" else "") + String.format(Locale.US, "%.2f%%", v)
    private fun prefs(context: Context) = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
}
