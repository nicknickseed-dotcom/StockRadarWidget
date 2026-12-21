package com.stockradar.widget.notify

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.stockradar.widget.MainActivity
import com.stockradar.widget.R
import com.stockradar.widget.model.Market
import com.stockradar.widget.model.SignalType
import com.stockradar.widget.model.StockPick
import java.util.Locale

/**
 * Alerts when a stock's trailing-12-month dividend yield rises to THRESHOLD % or more.
 * A stock alerts again only after its yield has dropped back below the threshold.
 */
object DividendNotifier {

    const val THRESHOLD = 5.0

    private const val CHANNEL_ID = "dividend_alerts"
    private const val PREFS = "dividend_notifier"
    private const val KEY_ENABLED = "enabled"
    private const val KEY_ABOVE = "above"        // tickers currently at/above the threshold
    private const val SUMMARY_ID = 9100

    fun isEnabled(context: Context): Boolean = prefs(context).getBoolean(KEY_ENABLED, true)

    fun setEnabled(context: Context, enabled: Boolean) {
        val edit = prefs(context).edit().putBoolean(KEY_ENABLED, enabled)
        if (!enabled) edit.remove(KEY_ABOVE)
        edit.apply()
    }

    /** Called after every successful price refresh. */
    fun check(context: Context, picks: List<StockPick>) {
        // While off, keep no state, so turning it on alerts for every stock already above.
        if (!isEnabled(context) || !BreakoutNotifier.hasPermission(context)) return
        val above = prefs(context).getStringSet(KEY_ABOVE, emptySet()).orEmpty().toMutableSet()
        val newlyAbove = mutableListOf<StockPick>()

        // Only stocks we actually got data for update their state.
        picks.forEach { p ->
            if (p.dividendYield >= THRESHOLD) {
                if (above.add(p.ticker)) newlyAbove.add(p)
            } else {
                above.remove(p.ticker)
            }
        }
        prefs(context).edit().putStringSet(KEY_ABOVE, above).apply()

        if (newlyAbove.isEmpty()) return
        post(context, newlyAbove.sortedByDescending { it.dividendYield })
    }

    fun sendTest(context: Context) {
        val sample = StockPick(
            ticker = "KBANK.BK", displaySymbol = "KBANK", market = Market.TH,
            price = 245.0, currency = "฿", changePct = -0.81, score = 82,
            signal = SignalType.DIVIDEND, reasonTh = "ปันผลสูง", rsi14 = 48.0, name = "กสิกรไทย",
            dividendYield = 5.71, dividendTtm = 14.0
        )
        post(context, listOf(sample), isTest = true)
    }

    private fun post(context: Context, stocks: List<StockPick>, isTest: Boolean = false) {
        if (!BreakoutNotifier.hasPermission(context)) return
        ensureChannel(context)
        val nm = NotificationManagerCompat.from(context)
        val prefix = if (isTest) "[ทดสอบ] " else ""
        val threshold = String.format(Locale.US, "%.0f%%", THRESHOLD)

        stocks.forEach { s ->
            val n = NotificationCompat.Builder(context, CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_stat_radar)
                .setColor(0xFF38BDF8.toInt())
                .setContentTitle("$prefix💰 ${s.displaySymbol} ปันผลเกิน $threshold • ${pct(s.dividendYield)} ต่อปี")
                .setContentText(
                    "ปันผล 12 เดือน ${money(s, s.dividendTtm)}/หุ้น ที่ราคา ${money(s, s.price)} • ★${s.score}"
                )
                .setStyle(
                    NotificationCompat.BigTextStyle().bigText(
                        "${s.name.ifEmpty { s.displaySymbol }}\n" +
                            "อัตราปันผลย้อนหลัง 12 เดือน ${pct(s.dividendYield)}\n" +
                            "ปันผลรวม ${money(s, s.dividendTtm)}/หุ้น • ราคา ${money(s, s.price)}\n" +
                            "ตัวเลขย้อนหลัง ไม่รับประกันปันผลในอนาคต"
                    )
                )
                .setContentIntent(quoteIntent(context, s))
                .setAutoCancel(true)
                .setGroup(CHANNEL_ID)
                .build()
            try {
                nm.notify(("div" + s.ticker).hashCode(), n)
            } catch (_: SecurityException) {
            }
        }

        if (stocks.size > 1) {
            val inbox = NotificationCompat.InboxStyle()
            stocks.take(6).forEach { inbox.addLine("${it.displaySymbol}  ${pct(it.dividendYield)}  (${money(it, it.dividendTtm)}/หุ้น)") }
            val summary = NotificationCompat.Builder(context, CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_stat_radar)
                .setColor(0xFF38BDF8.toInt())
                .setContentTitle("$prefix💰 ${stocks.size} หุ้นปันผลเกิน $threshold")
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
                NotificationChannel(CHANNEL_ID, "หุ้นปันผลสูง", NotificationManager.IMPORTANCE_DEFAULT).apply {
                    description = "แจ้งเตือนเมื่ออัตราปันผลย้อนหลัง 12 เดือนขึ้นถึง 5% ขึ้นไป"
                }
            )
        }
    }

    private fun quoteIntent(context: Context, s: StockPick): PendingIntent =
        PendingIntent.getActivity(
            context,
            ("div" + s.ticker).hashCode(),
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
    private fun pct(v: Double) = String.format(Locale.US, "%.2f%%", v)
    private fun prefs(context: Context) = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
}
