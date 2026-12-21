package com.stockradar.widget.data

import com.stockradar.widget.model.Market
import com.stockradar.widget.model.SignalType
import com.stockradar.widget.model.StockPick
import com.stockradar.widget.model.WidgetSnapshot
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.OkHttpClient
import okhttp3.Request
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.util.concurrent.TimeUnit

data class WatchlistEntry(
    val ticker: String,
    val market: Market,
    val highDividendHint: Boolean = false
)

class StockRepository {

    private val client = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(10, TimeUnit.SECONDS)
        .build()

    private val json = Json { ignoreUnknownKeys = true }

    companion object {
        private val HOSTS = listOf("query1.finance.yahoo.com", "query2.finance.yahoo.com")
        private const val USER_AGENT =
            "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0 Mobile Safari/537.36"

        // ปรับเพิ่ม/ลดรายชื่อหุ้นไทย (.BK) และหุ้นสหรัฐฯ ได้ตรงนี้
        val DEFAULT_WATCHLIST = listOf(
            // หุ้นไทย (SET)
            WatchlistEntry("ADVANC.BK", Market.TH, highDividendHint = true),
            WatchlistEntry("BDMS.BK", Market.TH),
            WatchlistEntry("PTT.BK", Market.TH, highDividendHint = true),
            WatchlistEntry("CPALL.BK", Market.TH),
            WatchlistEntry("KBANK.BK", Market.TH, highDividendHint = true),
            WatchlistEntry("DELTA.BK", Market.TH),
            // หุ้นสหรัฐฯ (US)
            WatchlistEntry("NVDA", Market.US),
            WatchlistEntry("MSFT", Market.US),
            WatchlistEntry("AAPL", Market.US),
            WatchlistEntry("AVGO", Market.US),
            WatchlistEntry("AMZN", Market.US),
            WatchlistEntry("GOOGL", Market.US)
        )
    }

    suspend fun fetchRankedStocks(): WidgetSnapshot = coroutineScope {
        val limiter = Semaphore(4)
        val errors = java.util.concurrent.ConcurrentLinkedQueue<String>()
        val results = DEFAULT_WATCHLIST.map { entry ->
            async(Dispatchers.IO) {
                limiter.withPermit {
                    fetchWithFallback(entry) { errors.add(it) }
                }
            }
        }.awaitAll().filterNotNull()

        val timeLabel = LocalTime.now().format(DateTimeFormatter.ofPattern("HH:mm")) + " น."

        if (results.isEmpty()) {
            WidgetSnapshot(
                picks = sampleFallback(),
                updatedAtLabel = timeLabel,
                isSampleFallback = true,
                errorMessage = errors.firstOrNull() ?: "ไม่ทราบสาเหตุ"
            )
        } else {
            WidgetSnapshot(
                picks = results.sortedByDescending { it.score },
                updatedAtLabel = timeLabel,
                isSampleFallback = false
            )
        }
    }

    private fun fetchWithFallback(entry: WatchlistEntry, onError: (String) -> Unit): StockPick? {
        for (host in HOSTS) {
            try {
                val pick = fetchSingleStock(host, entry)
                if (pick != null) return pick
                onError("ข้อมูล ${entry.ticker} ไม่ครบ")
            } catch (e: HttpStatusException) {
                onError("HTTP ${e.code}")
            } catch (e: Exception) {
                onError(e.javaClass.simpleName + (e.message?.let { ": " + it.take(60) } ?: ""))
            }
        }
        return null
    }

    private class HttpStatusException(val code: Int) : Exception("HTTP $code")

    private fun fetchSingleStock(host: String, entry: WatchlistEntry): StockPick? {
        val url = "https://$host/v8/finance/chart/${entry.ticker}?range=3mo&interval=1d"
        val req = Request.Builder()
            .url(url)
            .header("User-Agent", USER_AGENT)
            .header("Accept", "application/json")
            .build()

        client.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) throw HttpStatusException(resp.code)
            val body = resp.body?.string() ?: return null
            val root = json.parseToJsonElement(body).jsonObject
            val result = root["chart"]?.jsonObject
                ?.get("result")?.jsonArray
                ?.firstOrNull()?.jsonObject ?: return null

            val quoteObj = result["indicators"]?.jsonObject
                ?.get("quote")?.jsonArray
                ?.firstOrNull()?.jsonObject ?: return null

            val closes = quoteObj["close"]?.jsonArray
                ?.mapNotNull { it.jsonPrimitive.doubleOrNull }
                ?: return null

            return StockScreener.evaluate(
                ticker = entry.ticker,
                market = entry.market,
                closes = closes,
                highDividendHint = entry.highDividendHint
            )
        }
    }

    private fun sampleFallback(): List<StockPick> = listOf(
        StockPick("NVDA", "NVDA", Market.US, 138.40, "$", 3.42, 94, SignalType.BREAKOUT, "ทะลุแนวต้าน 20 วัน • โมเมนตัมเด่น", 62.4),
        StockPick("ADVANC.BK", "ADVANC", Market.TH, 288.00, "฿", 1.77, 91, SignalType.MOMENTUM, "แนวโน้มขาขึ้น • ยืนเหนือ MA20/MA50", 58.1),
        StockPick("MSFT", "MSFT", Market.US, 428.15, "$", 1.18, 88, SignalType.VALUE, "ย่อแตะแนวรับ • RSI โซนน่าสะสม", 46.8),
        StockPick("BDMS.BK", "BDMS", Market.TH, 26.25, "฿", 2.94, 86, SignalType.VALUE, "ย่อแตะแนวรับ • RSI โซนน่าสะสม", 44.2),
        StockPick("PTT.BK", "PTT", Market.TH, 33.75, "฿", 0.75, 83, SignalType.DIVIDEND, "หุ้นปันผลเด่น • ราคาทรงตัวแข็งแกร่ง", 49.5)
    )
}
