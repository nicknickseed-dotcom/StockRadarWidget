package com.stockradar.widget.ui

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.datastore.preferences.core.Preferences
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.LocalContext
import androidx.glance.LocalSize
import androidx.glance.action.actionParametersOf
import androidx.glance.action.actionStartActivity
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.lazy.LazyColumn
import androidx.glance.appwidget.lazy.itemsIndexed
import androidx.glance.appwidget.provideContent
import androidx.glance.background
import androidx.glance.currentState
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.ContentScale
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.layout.width
import androidx.glance.state.PreferencesGlanceStateDefinition
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import com.stockradar.widget.MainActivity
import com.stockradar.widget.model.Market
import com.stockradar.widget.model.SignalType
import com.stockradar.widget.model.StockPick
import com.stockradar.widget.model.WidgetSnapshot
import com.stockradar.widget.ui.theme.StockWidgetColors
import com.stockradar.widget.worker.StockSyncWorker
import kotlinx.serialization.json.Json
import java.util.Locale

class StockRadarWidget : GlanceAppWidget() {

    override val stateDefinition = PreferencesGlanceStateDefinition

    companion object {
        private val COMPACT = DpSize(140.dp, 140.dp)
        private val MEDIUM = DpSize(270.dp, 150.dp)
        private val EXPANDED = DpSize(270.dp, 280.dp)
        private val json = Json { ignoreUnknownKeys = true }
    }

    override val sizeMode = SizeMode.Responsive(setOf(COMPACT, MEDIUM, EXPANDED))

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        provideContent {
            val prefs = currentState<Preferences>()
            val rawJson = prefs[StockSyncWorker.KEY_SNAPSHOT_JSON]
            val selectedMarketName = prefs[StockSyncWorker.KEY_SELECTED_MARKET] ?: Market.ALL.name
            val selectedMarket = runCatching { Market.valueOf(selectedMarketName) }.getOrDefault(Market.ALL)

            val snapshot = rawJson?.let {
                runCatching { json.decodeFromString(WidgetSnapshot.serializer(), it) }.getOrNull()
            } ?: WidgetSnapshot()

            val filtered = when (selectedMarket) {
                Market.ALL -> snapshot.picks
                Market.DIV -> snapshot.picks.filter { it.dividendYield > 0.0 }.sortedByDescending { it.dividendYield }
                else -> snapshot.picks.filter { it.market == selectedMarket }
            }

            val size = LocalSize.current
            when {
                size.width < 220.dp -> CompactLayout(filtered.take(3), snapshot, size)
                else -> ListLayout(
                    picks = filtered,
                    selectedMarket = selectedMarket,
                    snapshot = snapshot,
                    showSpotlight = size.height >= 230.dp,
                    widgetWidth = size.width
                )
            }
        }
    }

    // ---------------------------------------------------------------- layouts

    @Composable
    private fun CompactLayout(top3: List<StockPick>, snapshot: WidgetSnapshot, widgetSize: DpSize) {
        val showSpark = widgetSize.width >= 175.dp
        val showStatus = widgetSize.height >= 165.dp
        Column(
            modifier = GlanceModifier
                .fillMaxSize()
                .background(StockWidgetColors.background)
                .cornerRadius(24.dp)
                .padding(horizontal = 10.dp, vertical = 10.dp)
                .clickable(actionStartActivity<MainActivity>())
        ) {
            Row(
                modifier = GlanceModifier.fillMaxWidth().padding(horizontal = 2.dp),
                verticalAlignment = Alignment.Vertical.CenterVertically
            ) {
                Text(
                    text = "◉ TOP 3",
                    style = TextStyle(color = StockWidgetColors.emerald, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                )
                Spacer(GlanceModifier.defaultWeight())
                Text(
                    text = snapshot.updatedAtLabel,
                    style = TextStyle(color = StockWidgetColors.textMuted, fontSize = 9.sp)
                )
            }
            Spacer(GlanceModifier.height(5.dp))
            if (top3.isEmpty()) {
                Text(
                    text = "แตะเพื่อเปิดแอปและโหลดราคา",
                    style = TextStyle(color = StockWidgetColors.textSecondary, fontSize = 12.sp)
                )
            } else {
                top3.forEachIndexed { idx, stock ->
                    MiniRow(stock, showSpark)
                    if (idx < top3.lastIndex) Spacer(GlanceModifier.height(4.dp))
                }
            }
            if (showStatus) {
                Spacer(GlanceModifier.defaultWeight())
                Text(
                    text = statusLine(snapshot),
                    style = TextStyle(color = StockWidgetColors.textMuted, fontSize = 9.sp),
                    maxLines = 1
                )
            }
        }
    }

    @Composable
    private fun MiniRow(stock: StockPick, showSpark: Boolean) {
        val (bg, fg) = scoreColors(stock.score)
        val up = stock.changePct >= 0
        Row(
            modifier = GlanceModifier
                .fillMaxWidth()
                .background(StockWidgetColors.cardSurface)
                .cornerRadius(12.dp)
                .padding(horizontal = 6.dp, vertical = 4.dp)
                .clickable(actionStartActivity(quoteIntent(stock))),
            verticalAlignment = Alignment.Vertical.CenterVertically
        ) {
            Box(
                modifier = GlanceModifier.size(24.dp).background(bg).cornerRadius(8.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "${stock.score}",
                    style = TextStyle(color = fg, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                )
            }
            Spacer(GlanceModifier.width(6.dp))
            Column(modifier = GlanceModifier.defaultWeight()) {
                Text(
                    text = stock.displaySymbol + " " + flag(stock.market),
                    style = TextStyle(color = StockWidgetColors.textPrimary, fontSize = 12.sp, fontWeight = FontWeight.Bold),
                    maxLines = 1
                )
                Text(
                    text = (if (up) "▲ " else "▼ ") + String.format(Locale.US, "%.2f%%", kotlin.math.abs(stock.changePct)) +
                        (if (stock.dividendYield >= 1.0) String.format(Locale.US, "  💰%.1f%%", stock.dividendYield) else ""),
                    style = TextStyle(
                        color = if (up) StockWidgetColors.emerald else StockWidgetColors.negativeRed,
                        fontSize = 9.sp,
                        fontWeight = FontWeight.Bold
                    ),
                    maxLines = 1
                )
            }
            if (showSpark) {
                Spacer(GlanceModifier.width(4.dp))
                SparkImage(stock.spark, 34.dp, 16.dp)
            }
        }
    }

    @Composable
    private fun ListLayout(
        picks: List<StockPick>,
        selectedMarket: Market,
        snapshot: WidgetSnapshot,
        showSpotlight: Boolean,
        widgetWidth: Dp
    ) {
        Column(
            modifier = GlanceModifier
                .fillMaxSize()
                .background(StockWidgetColors.background)
                .cornerRadius(28.dp)
                .padding(start = 12.dp, end = 12.dp, top = 12.dp, bottom = 4.dp)
        ) {
            HeaderBar(statusLine(snapshot), picks.size)
            Spacer(GlanceModifier.height(8.dp))
            MarketTabs(selectedMarket)
            Spacer(GlanceModifier.height(8.dp))

            if (picks.isEmpty()) {
                EmptyState()
            } else {
                val rest = if (showSpotlight) picks.drop(1) else picks
                LazyColumn(modifier = GlanceModifier.fillMaxWidth().defaultWeight()) {
                    if (showSpotlight) {
                        item(itemId = -1L) {
                            Column(modifier = GlanceModifier.fillMaxWidth()) {
                                SpotlightCard(picks.first(), widgetWidth - 24.dp - 24.dp)
                                Spacer(GlanceModifier.height(6.dp))
                            }
                        }
                    }
                    itemsIndexed(rest, itemId = { _, s -> s.ticker.hashCode().toLong() }) { idx, stock ->
                        Column(modifier = GlanceModifier.fillMaxWidth()) {
                            StockRow(stock, rank = idx + if (showSpotlight) 2 else 1)
                            Spacer(GlanceModifier.height(6.dp))
                        }
                    }
                }
            }
        }
    }

    // ---------------------------------------------------------------- pieces

    @Composable
    private fun HeaderBar(subtitle: String, count: Int) {
        Row(
            modifier = GlanceModifier.fillMaxWidth(),
            verticalAlignment = Alignment.Vertical.CenterVertically
        ) {
            Column(
                modifier = GlanceModifier.defaultWeight().clickable(actionStartActivity<MainActivity>())
            ) {
                Row(verticalAlignment = Alignment.Vertical.CenterVertically) {
                    Text(
                        text = "◉",
                        style = TextStyle(color = StockWidgetColors.emerald, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    )
                    Spacer(GlanceModifier.width(5.dp))
                    Text(
                        text = "Stock Radar",
                        style = TextStyle(color = StockWidgetColors.textPrimary, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                    )
                    Spacer(GlanceModifier.width(6.dp))
                    Text(
                        text = "$count หุ้น",
                        style = TextStyle(color = StockWidgetColors.textMuted, fontSize = 10.sp)
                    )
                }
                Text(
                    text = subtitle,
                    style = TextStyle(color = StockWidgetColors.textSecondary, fontSize = 10.sp),
                    maxLines = 1
                )
            }
            Box(
                modifier = GlanceModifier
                    .size(32.dp)
                    .background(StockWidgetColors.tabContainer)
                    .cornerRadius(16.dp)
                    .clickable(actionRunCallback<RefreshStocksAction>()),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "↻",
                    style = TextStyle(color = StockWidgetColors.textPrimary, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                )
            }
        }
    }

    @Composable
    private fun MarketTabs(selected: Market) {
        Row(
            modifier = GlanceModifier
                .fillMaxWidth()
                .background(StockWidgetColors.tabContainer)
                .cornerRadius(14.dp)
                .padding(3.dp)
        ) {
            Market.entries.forEach { market ->
                val active = market == selected
                Box(
                    modifier = GlanceModifier
                        .defaultWeight()
                        .background(if (active) StockWidgetColors.emerald else StockWidgetColors.tabContainer)
                        .cornerRadius(11.dp)
                        .padding(vertical = 5.dp)
                        .clickable(
                            actionRunCallback<SelectMarketAction>(
                                actionParametersOf(PARAM_MARKET to market.name)
                            )
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = when (market) {
                            Market.ALL -> "ทั้งหมด"
                            Market.TH -> "🇹🇭 ไทย"
                            Market.US -> "🇺🇸 US"
                            Market.DIV -> "💰 ปันผล"
                        },
                        style = TextStyle(
                            color = if (active) StockWidgetColors.darkOnAccent else StockWidgetColors.textSecondary,
                            fontSize = 11.sp,
                            fontWeight = if (active) FontWeight.Bold else FontWeight.Medium
                        )
                    )
                }
            }
        }
    }

    @Composable
    private fun SpotlightCard(stock: StockPick, chartWidth: Dp) {
        Column(
            modifier = GlanceModifier
                .fillMaxWidth()
                .background(StockWidgetColors.spotlightBg)
                .cornerRadius(20.dp)
                .padding(12.dp)
                .clickable(actionStartActivity(quoteIntent(stock)))
        ) {
            Row(
                modifier = GlanceModifier.fillMaxWidth(),
                verticalAlignment = Alignment.Vertical.CenterVertically
            ) {
                Box(
                    modifier = GlanceModifier
                        .background(StockWidgetColors.emerald)
                        .cornerRadius(8.dp)
                        .padding(horizontal = 7.dp, vertical = 2.dp)
                ) {
                    Text(
                        text = "#1 เด่นสุด",
                        style = TextStyle(color = StockWidgetColors.darkOnAccent, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                    )
                }
                Spacer(GlanceModifier.width(6.dp))
                SignalBadge(stock.signal)
                Spacer(GlanceModifier.defaultWeight())
                ScorePill(stock.score)
            }
            Spacer(GlanceModifier.height(8.dp))
            Row(
                modifier = GlanceModifier.fillMaxWidth(),
                verticalAlignment = Alignment.Vertical.CenterVertically
            ) {
                Column(modifier = GlanceModifier.defaultWeight()) {
                    Row(verticalAlignment = Alignment.Vertical.CenterVertically) {
                        Text(
                            text = stock.displaySymbol,
                            style = TextStyle(color = StockWidgetColors.textPrimary, fontSize = 22.sp, fontWeight = FontWeight.Bold)
                        )
                        Spacer(GlanceModifier.width(5.dp))
                        Text(text = flag(stock.market), style = TextStyle(fontSize = 12.sp))
                    }
                    Text(
                        text = stock.name,
                        style = TextStyle(color = StockWidgetColors.textSecondary, fontSize = 11.sp),
                        maxLines = 1
                    )
                }
                Column(horizontalAlignment = Alignment.Horizontal.End) {
                    Text(
                        text = price(stock),
                        style = TextStyle(color = StockWidgetColors.textPrimary, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                    )
                    Spacer(GlanceModifier.height(2.dp))
                    ChangePill(stock.changePct)
                }
            }
            Spacer(GlanceModifier.height(8.dp))
            SparkImage(stock.spark, chartWidth, 42.dp)
            Spacer(GlanceModifier.height(6.dp))
            Text(
                text = stock.reasonTh,
                style = TextStyle(color = StockWidgetColors.textSecondary, fontSize = 11.sp),
                maxLines = 1
            )
            if (stock.dividendYield > 0.0) {
                Spacer(GlanceModifier.height(3.dp))
                Text(
                    text = dividendLine(stock),
                    style = TextStyle(color = StockWidgetColors.skyText, fontSize = 11.sp, fontWeight = FontWeight.Medium),
                    maxLines = 1
                )
            }
        }
    }

    @Composable
    private fun DividendChip(yieldPct: Double) {
        Box(
            modifier = GlanceModifier
                .background(StockWidgetColors.skySoft)
                .cornerRadius(6.dp)
                .padding(horizontal = 5.dp, vertical = 1.dp)
        ) {
            Text(
                text = "💰" + String.format(Locale.US, "%.1f%%", yieldPct),
                style = TextStyle(color = StockWidgetColors.skyText, fontSize = 8.sp, fontWeight = FontWeight.Bold)
            )
        }
    }

    @Composable
    private fun StockRow(stock: StockPick, rank: Int) {
        Row(
            modifier = GlanceModifier
                .fillMaxWidth()
                .background(StockWidgetColors.cardSurface)
                .cornerRadius(16.dp)
                .padding(horizontal = 10.dp, vertical = 8.dp)
                .clickable(actionStartActivity(quoteIntent(stock))),
            verticalAlignment = Alignment.Vertical.CenterVertically
        ) {
            ScoreTile(stock.score)
            Spacer(GlanceModifier.width(9.dp))
            Column(modifier = GlanceModifier.defaultWeight()) {
                Row(verticalAlignment = Alignment.Vertical.CenterVertically) {
                    Text(
                        text = stock.displaySymbol,
                        style = TextStyle(color = StockWidgetColors.textPrimary, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                    )
                    Spacer(GlanceModifier.width(4.dp))
                    Text(text = flag(stock.market), style = TextStyle(fontSize = 10.sp))
                    Spacer(GlanceModifier.width(4.dp))
                    Text(
                        text = "#$rank",
                        style = TextStyle(color = StockWidgetColors.textMuted, fontSize = 9.sp)
                    )
                }
                Row(verticalAlignment = Alignment.Vertical.CenterVertically) {
                    SignalBadge(stock.signal)
                    if (stock.dividendYield >= 0.1) {
                        Spacer(GlanceModifier.width(3.dp))
                        DividendChip(stock.dividendYield)
                    }
                    Spacer(GlanceModifier.width(4.dp))
                    Text(
                        text = stock.name,
                        style = TextStyle(color = StockWidgetColors.textSecondary, fontSize = 10.sp),
                        maxLines = 1
                    )
                }
            }
            Spacer(GlanceModifier.width(6.dp))
            SparkImage(stock.spark, 52.dp, 24.dp)
            Spacer(GlanceModifier.width(8.dp))
            Column(horizontalAlignment = Alignment.Horizontal.End) {
                Text(
                    text = price(stock),
                    style = TextStyle(color = StockWidgetColors.textPrimary, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                )
                Spacer(GlanceModifier.height(2.dp))
                ChangePill(stock.changePct)
            }
        }
    }

    @Composable
    private fun SparkImage(values: List<Double>, width: Dp, height: Dp) {
        if (values.size < 2 || width < 8.dp) {
            Spacer(GlanceModifier.size(if (width < 0.dp) 0.dp else width, height))
            return
        }
        val density = LocalContext.current.resources.displayMetrics.density
        val up = values.last() >= values.first()
        val bitmap = Sparkline.render(
            values = values,
            widthPx = (width.value * density).toInt(),
            heightPx = (height.value * density).toInt(),
            color = if (up) StockWidgetColors.SPARK_UP else StockWidgetColors.SPARK_DOWN
        )
        Image(
            provider = ImageProvider(bitmap),
            contentDescription = if (up) "แนวโน้ม 30 วันขึ้น" else "แนวโน้ม 30 วันลง",
            modifier = GlanceModifier.size(width, height),
            contentScale = ContentScale.FillBounds
        )
    }

    @Composable
    private fun ScoreTile(score: Int) {
        val (bg, fg) = scoreColors(score)
        Box(
            modifier = GlanceModifier
                .size(36.dp)
                .background(bg)
                .cornerRadius(12.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = "$score",
                style = TextStyle(color = fg, fontSize = 14.sp, fontWeight = FontWeight.Bold)
            )
        }
    }

    @Composable
    private fun ScorePill(score: Int) {
        val (bg, fg) = scoreColors(score)
        Box(
            modifier = GlanceModifier
                .background(bg)
                .cornerRadius(8.dp)
                .padding(horizontal = 7.dp, vertical = 2.dp)
        ) {
            Text(
                text = "★ $score",
                style = TextStyle(color = fg, fontSize = 10.sp, fontWeight = FontWeight.Bold)
            )
        }
    }

    @Composable
    private fun ChangePill(changePct: Double) {
        val up = changePct >= 0
        Box(
            modifier = GlanceModifier
                .background(if (up) StockWidgetColors.emeraldSoft else StockWidgetColors.redSoft)
                .cornerRadius(7.dp)
                .padding(horizontal = 6.dp, vertical = 1.dp)
        ) {
            Text(
                text = (if (up) "▲ " else "▼ ") + String.format(Locale.US, "%.2f%%", kotlin.math.abs(changePct)),
                style = TextStyle(
                    color = if (up) StockWidgetColors.emerald else StockWidgetColors.negativeRed,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold
                )
            )
        }
    }

    @Composable
    private fun SignalBadge(signal: SignalType) {
        val (bg, fg) = when (signal) {
            SignalType.BREAKOUT -> StockWidgetColors.emeraldSoft to StockWidgetColors.emerald
            SignalType.MOMENTUM -> StockWidgetColors.violetSoft to StockWidgetColors.violetText
            SignalType.VALUE -> StockWidgetColors.amberSoft to StockWidgetColors.amberText
            SignalType.DIVIDEND -> StockWidgetColors.skySoft to StockWidgetColors.skyText
        }
        Box(
            modifier = GlanceModifier
                .background(bg)
                .cornerRadius(6.dp)
                .padding(horizontal = 5.dp, vertical = 1.dp)
        ) {
            Text(
                text = signal.badge,
                style = TextStyle(color = fg, fontSize = 8.sp, fontWeight = FontWeight.Bold)
            )
        }
    }

    @Composable
    private fun EmptyState() {
        Box(
            modifier = GlanceModifier
                .fillMaxSize()
                .clickable(actionStartActivity<MainActivity>()),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = "แตะเพื่อเปิดแอปและโหลดราคาล่าสุด",
                style = TextStyle(color = StockWidgetColors.textSecondary, fontSize = 12.sp)
            )
        }
    }

    // ---------------------------------------------------------------- helpers

    private fun scoreColors(score: Int): Pair<ColorProvider, ColorProvider> = when {
        score >= 85 -> StockWidgetColors.emeraldSoft to StockWidgetColors.emerald
        score >= 70 -> StockWidgetColors.skySoft to StockWidgetColors.skyText
        else -> StockWidgetColors.amberSoft to StockWidgetColors.amberText
    }

    private fun statusLine(snapshot: WidgetSnapshot): String = when {
        snapshot.isSampleFallback -> "โหมดตัวอย่าง • ${snapshot.errorMessage ?: snapshot.updatedAtLabel}"
        snapshot.errorMessage != null -> "⚠ ราคาล่าสุด ${snapshot.updatedAtLabel} • ${snapshot.errorMessage}"
        else -> "อัปเดต ${snapshot.updatedAtLabel}"
    }

    private fun dividendLine(stock: StockPick): String {
        val base = "💰 ปันผล 12 เดือน " + String.format(Locale.US, "%.2f%%", stock.dividendYield) +
            " (" + stock.currency + String.format(Locale.US, "%,.2f", stock.dividendTtm) + "/หุ้น)"
        if (stock.lastDivDate <= 0L) return base
        val date = java.time.Instant.ofEpochSecond(stock.lastDivDate)
            .atZone(java.time.ZoneId.systemDefault())
            .format(java.time.format.DateTimeFormatter.ofPattern("d MMM", Locale("th", "TH")))
        return "$base • XD ล่าสุด $date"
    }

    private fun flag(market: Market): String = if (market == Market.TH) "🇹🇭" else "🇺🇸"

    private fun price(stock: StockPick): String =
        stock.currency + String.format(Locale.US, "%,.2f", stock.price)

    private fun quoteIntent(stock: StockPick): Intent =
        Intent(Intent.ACTION_VIEW, Uri.parse("https://finance.yahoo.com/quote/${stock.ticker}"))
}
