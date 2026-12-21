package com.stockradar.widget.model

import kotlinx.serialization.Serializable

@Serializable
enum class Market(val labelTh: String) {
    ALL("ทั้งหมด"),
    TH("ไทย"),
    US("US"),
    DIV("ปันผล")   // widget view: all stocks sorted by dividend yield (never a stock's market)
}

@Serializable
enum class SignalType(val badge: String) {
    BREAKOUT("BREAKOUT"),
    MOMENTUM("MOMENTUM"),
    VALUE("VALUE DIP"),
    DIVIDEND("DIVIDEND")
}

@Serializable
data class StockPick(
    val ticker: String,          // e.g. "ADVANC.BK" or "NVDA"
    val displaySymbol: String,   // e.g. "ADVANC" or "NVDA"
    val market: Market,          // TH or US
    val price: Double,
    val currency: String,        // "฿" or "$"
    val changePct: Double,
    val score: Int,              // 0..100 Radar Score
    val signal: SignalType,
    val reasonTh: String,
    val rsi14: Double,
    val name: String = "",                  // short company name
    val spark: List<Double> = emptyList(),  // last ~30 closes for the mini chart
    val resistance: Double = 0.0,           // highest close of the previous 20 sessions
    val isBreakout: Boolean = false,        // latest price closed above that resistance
    val dividendYield: Double = 0.0,        // % = dividends of last 12 months / price
    val dividendTtm: Double = 0.0,          // dividends per share paid in last 12 months
    val lastDivDate: Long = 0L,             // latest ex-dividend date (epoch seconds), 0 = none
    val lastDivAmount: Double = 0.0
)

@Serializable
data class WidgetSnapshot(
    val picks: List<StockPick> = emptyList(),
    val updatedAtLabel: String = "--:--",
    val isSampleFallback: Boolean = false,
    val errorMessage: String? = null
)
