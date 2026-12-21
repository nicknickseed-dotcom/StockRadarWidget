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
import kotlinx.serialization.json.longOrNull
import kotlin.math.roundToInt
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
    val name: String,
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
            WatchlistEntry("ADVANC.BK", Market.TH, "AIS", highDividendHint = true),
            WatchlistEntry("BDMS.BK", Market.TH, "กรุงเทพดุสิตเวชการ"),
            WatchlistEntry("BH.BK", Market.TH, "บำรุงราษฎร์"),
            WatchlistEntry("PTT.BK", Market.TH, "ปตท.", highDividendHint = true),
            WatchlistEntry("GULF.BK", Market.TH, "กัลฟ์ ดีเวลลอปเมนท์"),
            WatchlistEntry("CPALL.BK", Market.TH, "ซีพี ออลล์"),
            WatchlistEntry("CPN.BK", Market.TH, "เซ็นทรัลพัฒนา"),
            WatchlistEntry("CRC.BK", Market.TH, "เซ็นทรัล รีเทล"),
            WatchlistEntry("KBANK.BK", Market.TH, "กสิกรไทย", highDividendHint = true),
            WatchlistEntry("SCB.BK", Market.TH, "เอสซีบี เอกซ์", highDividendHint = true),
            WatchlistEntry("BBL.BK", Market.TH, "ธนาคารกรุงเทพ", highDividendHint = true),
            WatchlistEntry("KTB.BK", Market.TH, "กรุงไทย", highDividendHint = true),
            WatchlistEntry("TISCO.BK", Market.TH, "ทิสโก้", highDividendHint = true),
            WatchlistEntry("DELTA.BK", Market.TH, "เดลต้า อีเลคโทรนิคส์"),
            WatchlistEntry("AOT.BK", Market.TH, "ท่าอากาศยานไทย"),
            WatchlistEntry("SCC.BK", Market.TH, "ปูนซิเมนต์ไทย", highDividendHint = true),
            WatchlistEntry("TRUE.BK", Market.TH, "ทรู คอร์ปอเรชั่น"),
            WatchlistEntry("MINT.BK", Market.TH, "ไมเนอร์ อินเตอร์"),
            // หุ้นสหรัฐฯ (US)
            WatchlistEntry("NVDA", Market.US, "NVIDIA"),
            WatchlistEntry("MSFT", Market.US, "Microsoft"),
            WatchlistEntry("AAPL", Market.US, "Apple"),
            WatchlistEntry("GOOGL", Market.US, "Alphabet"),
            WatchlistEntry("AMZN", Market.US, "Amazon"),
            WatchlistEntry("META", Market.US, "Meta"),
            WatchlistEntry("AVGO", Market.US, "Broadcom"),
            WatchlistEntry("TSM", Market.US, "TSMC"),
            WatchlistEntry("AMD", Market.US, "AMD"),
            WatchlistEntry("TSLA", Market.US, "Tesla"),
            WatchlistEntry("PLTR", Market.US, "Palantir"),
            WatchlistEntry("NFLX", Market.US, "Netflix"),
            WatchlistEntry("LLY", Market.US, "Eli Lilly"),
            WatchlistEntry("COST", Market.US, "Costco"),
            WatchlistEntry("JPM", Market.US, "JPMorgan"),
            WatchlistEntry("V", Market.US, "Visa")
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
        val url = "https://$host/v8/finance/chart/${entry.ticker}?range=1y&interval=1d&events=div"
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

            // Dividends paid (by ex-date) during the last 12 months.
            val nowSec = System.currentTimeMillis() / 1000
            val dividends = result["events"]?.jsonObject
                ?.get("dividends")?.jsonObject
                ?.values
                ?.mapNotNull { ev ->
                    val o = ev.jsonObject
                    val amount = o["amount"]?.jsonPrimitive?.doubleOrNull
                    val date = o["date"]?.jsonPrimitive?.longOrNull
                    if (amount != null && date != null) date to amount else null
                }
                ?.sortedBy { it.first }
                .orEmpty()
            val ttm = dividends.filter { nowSec - it.first <= 365L * 86400 }.sumOf { it.second }
            val price = closes.lastOrNull() ?: return null
            val yieldPct = if (price > 0) ttm / price * 100.0 else 0.0
            val last = dividends.lastOrNull()

            val pick = StockScreener.evaluate(
                ticker = entry.ticker,
                market = entry.market,
                closes = closes,
                highDividendHint = entry.highDividendHint,
                name = entry.name,
                dividendYield = yieldPct
            ) ?: return null
            return pick.copy(
                dividendYield = (yieldPct * 100.0).roundToInt() / 100.0,
                dividendTtm = (ttm * 100.0).roundToInt() / 100.0,
                lastDivDate = last?.first ?: 0L,
                lastDivAmount = last?.second ?: 0.0
            )
        }
    }

    private fun sampleFallback(): List<StockPick> = listOf(
        StockPick("NVDA", "NVDA", Market.US, 138.40, "$", 3.42, 94, SignalType.BREAKOUT, "ทะลุแนวต้าน 20 วัน • โมเมนตัมเด่น", 62.4, "NVIDIA"),
        StockPick("ADVANC.BK", "ADVANC", Market.TH, 288.00, "฿", 1.77, 91, SignalType.MOMENTUM, "แนวโน้มขาขึ้น • ยืนเหนือ MA20/MA50", 58.1, "AIS"),
        StockPick("MSFT", "MSFT", Market.US, 428.15, "$", 1.18, 88, SignalType.VALUE, "ย่อแตะแนวรับ • RSI โซนน่าสะสม", 46.8, "Microsoft"),
        StockPick("BDMS.BK", "BDMS", Market.TH, 26.25, "฿", 2.94, 86, SignalType.VALUE, "ย่อแตะแนวรับ • RSI โซนน่าสะสม", 44.2, "กรุงเทพดุสิตเวชการ"),
        StockPick("PTT.BK", "PTT", Market.TH, 33.75, "฿", 0.75, 83, SignalType.DIVIDEND, "หุ้นปันผลเด่น • ราคาทรงตัวแข็งแกร่ง", 49.5, "ปตท.")
    )
}
