package com.stockradar.widget.data

import com.stockradar.widget.model.Market
import com.stockradar.widget.model.SignalType
import com.stockradar.widget.model.StockPick
import kotlin.math.roundToInt

/**
 * Technical screening engine that scores each stock (0..100) from daily closing prices.
 * Uses RSI-14, SMA-20, SMA-50, and 20-day Breakout / Pullback checks.
 */
object StockScreener {

    fun evaluate(
        ticker: String,
        market: Market,
        closes: List<Double>,
        highDividendHint: Boolean = false,
        name: String = "",
        dividendYield: Double = 0.0
    ): StockPick? {
        if (closes.size < 21) return null

        val current = closes.last()
        val prev = closes[closes.size - 2]
        val changePct = if (prev > 0.0) ((current - prev) / prev) * 100.0 else 0.0

        val sma20 = closes.takeLast(20).average()
        val sma50 = if (closes.size >= 50) closes.takeLast(50).average() else sma20
        val high20Prev = closes.dropLast(1).takeLast(20).maxOrNull() ?: current
        val rsi14 = computeRsi14(closes)

        var score = 50
        if (current > sma20) score += 14
        if (sma20 > sma50) score += 12
        if (current >= high20Prev * 0.995) score += 12
        if (rsi14 in 45.0..68.0) score += 10
        if (rsi14 in 30.0..44.9 && current >= sma50 * 0.97) score += 12
        if (changePct > 0.5) score += 5
        if (rsi14 > 76.0) score -= 12 // Overbought penalty
        if (dividendYield >= 4.0) score += 4 // Steady dividend payer bonus

        val clampedScore = score.coerceIn(40, 99)

        val (signal, reasonTh) = when {
            current >= high20Prev * 0.995 && rsi14 in 52.0..74.0 ->
                SignalType.BREAKOUT to "ทะลุแนวต้าน 20 วัน • โมเมนตัมเด่น"
            rsi14 < 46.0 && current >= sma50 * 0.95 ->
                SignalType.VALUE to "ย่อแตะแนวรับ • RSI โซนน่าสะสม"
            (dividendYield >= 4.0 || (highDividendHint && dividendYield == 0.0)) && rsi14 in 40.0..60.0 ->
                SignalType.DIVIDEND to (
                    if (dividendYield > 0) "ปันผล ${"%.1f".format(dividendYield)}% ต่อปี • ราคาทรงตัว"
                    else "หุ้นปันผลเด่น • ราคาทรงตัวแข็งแกร่ง"
                )
            current > sma20 && sma20 >= sma50 ->
                SignalType.MOMENTUM to "แนวโน้มขาขึ้น • ยืนเหนือ MA20/MA50"
            else ->
                SignalType.VALUE to "จับตาสัญญาณกลับตัวใกล้แนวรับ"
        }

        return StockPick(
            ticker = ticker,
            displaySymbol = ticker.removeSuffix(".BK"),
            market = market,
            price = (current * 100.0).roundToInt() / 100.0,
            currency = if (market == Market.TH) "฿" else "$",
            changePct = (changePct * 100.0).roundToInt() / 100.0,
            score = clampedScore,
            signal = signal,
            reasonTh = reasonTh,
            rsi14 = (rsi14 * 10.0).roundToInt() / 10.0,
            name = name,
            spark = closes.takeLast(30),
            resistance = (high20Prev * 100.0).roundToInt() / 100.0,
            isBreakout = current > high20Prev
        )
    }

    private fun computeRsi14(closes: List<Double>): Double {
        if (closes.size < 15) return 50.0
        val recent = closes.takeLast(15)
        var gains = 0.0
        var losses = 0.0
        for (i in 1 until recent.size) {
            val diff = recent[i] - recent[i - 1]
            if (diff > 0) gains += diff else losses += -diff
        }
        val avgGain = gains / 14.0
        val avgLoss = losses / 14.0
        if (avgLoss == 0.0) return 100.0
        val rs = avgGain / avgLoss
        return 100.0 - (100.0 / (1.0 + rs))
    }
}
