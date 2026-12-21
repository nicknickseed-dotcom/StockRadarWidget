package com.stockradar.widget.ui

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.datastore.preferences.core.Preferences
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.LocalSize
import androidx.glance.action.actionParametersOf
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.background
import androidx.glance.currentState
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.width
import androidx.glance.state.PreferencesGlanceStateDefinition
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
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
    }

    override val sizeMode = SizeMode.Responsive(setOf(COMPACT, MEDIUM, EXPANDED))

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        provideContent {
            val prefs = currentState<Preferences>()
            val rawJson = prefs[StockSyncWorker.KEY_SNAPSHOT_JSON]
            val selectedMarketName = prefs[StockSyncWorker.KEY_SELECTED_MARKET] ?: Market.ALL.name
            val selectedMarket = runCatching { Market.valueOf(selectedMarketName) }.getOrDefault(Market.ALL)

            val snapshot = rawJson?.let {
                runCatching { Json.decodeFromString<WidgetSnapshot>(it) }.getOrNull()
            } ?: WidgetSnapshot()

            val filtered = when (selectedMarket) {
                Market.ALL -> snapshot.picks
                else -> snapshot.picks.filter { it.market == selectedMarket }
            }

            val size = LocalSize.current
            when {
                size.width < 220.dp -> CompactLayout(filtered.firstOrNull(), snapshot.updatedAtLabel)
                size.height < 230.dp -> MediumLayout(filtered.take(3), selectedMarket, snapshot.updatedAtLabel, snapshot.errorMessage)
                else -> ExpandedLayout(filtered.take(4), selectedMarket, snapshot.updatedAtLabel, snapshot.isSampleFallback, snapshot.errorMessage)
            }
        }
    }

    @Composable
    private fun CompactLayout(topPick: StockPick?, updatedAt: String) {
        Column(
            modifier = GlanceModifier
                .fillMaxSize()
                .background(StockWidgetColors.background)
                .cornerRadius(24.dp)
                .padding(14.dp)
                .clickable(actionRunCallback<RefreshStocksAction>()),
            verticalAlignment = Alignment.Vertical.CenterVertically
        ) {
            Row(
                modifier = GlanceModifier.fillMaxWidth(),
                verticalAlignment = Alignment.Vertical.CenterVertically
            ) {
                Text(
                    text = "● TOP PICK",
                    style = TextStyle(
                        color = StockWidgetColors.emerald,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold
                    )
                )
                Spacer(GlanceModifier.defaultWeight())
                if (topPick != null) {
                    ScorePill(topPick.score)
                }
            }
            Spacer(GlanceModifier.height(8.dp))
            if (topPick == null) {
                Text(
                    text = "แตะเพื่อโหลดหุ้น",
                    style = TextStyle(color = StockWidgetColors.textSecondary, fontSize = 12.sp)
                )
            } else {
                Text(
                    text = topPick.displaySymbol,
                    style = TextStyle(
                        color = StockWidgetColors.textPrimary,
                        fontSize = 20.sp,
                        fontWeight = FontWeight.Bold
                    )
                )
                Text(
                    text = "${topPick.currency}${format2(topPick.price)} (${formatPct(topPick.changePct)})",
                    style = TextStyle(
                        color = if (topPick.changePct >= 0) StockWidgetColors.emerald else StockWidgetColors.negativeRed,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold
                    )
                )
                Spacer(GlanceModifier.height(6.dp))
                SignalBadge(topPick.signal)
            }
            Spacer(GlanceModifier.defaultWeight())
            Text(
                text = "อัปเดต $updatedAt",
                style = TextStyle(color = StockWidgetColors.textSecondary, fontSize = 10.sp)
            )
        }
    }

    @Composable
    private fun MediumLayout(
        picks: List<StockPick>,
        selectedMarket: Market,
        updatedAt: String,
        error: String?
    ) {
        Column(
            modifier = GlanceModifier
                .fillMaxSize()
                .background(StockWidgetColors.background)
                .cornerRadius(26.dp)
                .padding(12.dp)
        ) {
            HeaderBar(selectedMarket = selectedMarket, subtitle = error?.let { "⚠ $it" })
            Spacer(GlanceModifier.height(8.dp))
            if (picks.isEmpty()) {
                EmptyState()
            } else {
                picks.forEachIndexed { idx, stock ->
                    StockRowItem(stock)
                    if (idx < picks.lastIndex) Spacer(GlanceModifier.height(6.dp))
                }
            }
        }
    }

    @Composable
    private fun ExpandedLayout(
        picks: List<StockPick>,
        selectedMarket: Market,
        updatedAt: String,
        isSample: Boolean,
        error: String?
    ) {
        Column(
            modifier = GlanceModifier
                .fillMaxSize()
                .background(StockWidgetColors.background)
                .cornerRadius(28.dp)
                .padding(14.dp)
        ) {
            HeaderBar(
                selectedMarket = selectedMarket,
                subtitle = when {
                    isSample -> "โหมดตัวอย่าง • ${error ?: updatedAt}"
                    error != null -> "⚠ ราคาเก่า • $error"
                    else -> "อัปเดต $updatedAt"
                }
            )
            Spacer(GlanceModifier.height(10.dp))

            if (picks.isEmpty()) {
                EmptyState()
            } else {
                // #1 Spotlight Pick
                SpotlightCard(picks.first())
                Spacer(GlanceModifier.height(8.dp))
                // Remaining Picks
                picks.drop(1).forEachIndexed { idx, stock ->
                    StockRowItem(stock)
                    if (idx < picks.size - 2) Spacer(GlanceModifier.height(6.dp))
                }
            }
        }
    }

    @Composable
    private fun HeaderBar(selectedMarket: Market, subtitle: String?) {
        Row(
            modifier = GlanceModifier.fillMaxWidth(),
            verticalAlignment = Alignment.Vertical.CenterVertically
        ) {
            Column {
                Text(
                    text = "● STOCK RADAR",
                    style = TextStyle(
                        color = StockWidgetColors.textPrimary,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold
                    )
                )
                if (subtitle != null) {
                    Text(
                        text = subtitle,
                        style = TextStyle(color = StockWidgetColors.textSecondary, fontSize = 10.sp),
                        maxLines = 1
                    )
                }
            }
            Spacer(GlanceModifier.defaultWeight())
            MarketFilterBar(selectedMarket)
            Spacer(GlanceModifier.width(6.dp))
            Box(
                modifier = GlanceModifier
                    .background(StockWidgetColors.tabContainer)
                    .cornerRadius(12.dp)
                    .padding(horizontal = 8.dp, vertical = 4.dp)
                    .clickable(actionRunCallback<RefreshStocksAction>()),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "↻",
                    style = TextStyle(
                        color = StockWidgetColors.textPrimary,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold
                    )
                )
            }
        }
    }

    @Composable
    private fun MarketFilterBar(selected: Market) {
        Row(
            modifier = GlanceModifier
                .background(StockWidgetColors.tabContainer)
                .cornerRadius(14.dp)
                .padding(2.dp)
        ) {
            Market.entries.forEach { market ->
                val active = market == selected
                Box(
                    modifier = GlanceModifier
                        .background(if (active) StockWidgetColors.emerald else StockWidgetColors.tabContainer)
                        .cornerRadius(12.dp)
                        .padding(horizontal = 7.dp, vertical = 3.dp)
                        .clickable(
                            actionRunCallback<SelectMarketAction>(
                                actionParametersOf(PARAM_MARKET to market.name)
                            )
                        )
                ) {
                    Text(
                        text = market.labelTh,
                        style = TextStyle(
                            color = if (active) StockWidgetColors.darkOnAccent else StockWidgetColors.textSecondary,
                            fontSize = 10.sp,
                            fontWeight = if (active) FontWeight.Bold else FontWeight.Medium
                        )
                    )
                }
            }
        }
    }

    @Composable
    private fun SpotlightCard(stock: StockPick) {
        Column(
            modifier = GlanceModifier
                .fillMaxWidth()
                .background(StockWidgetColors.spotlightBg)
                .cornerRadius(18.dp)
                .padding(12.dp)
        ) {
            Row(
                modifier = GlanceModifier.fillMaxWidth(),
                verticalAlignment = Alignment.Vertical.CenterVertically
            ) {
                Box(
                    modifier = GlanceModifier
                        .background(StockWidgetColors.emerald)
                        .cornerRadius(6.dp)
                        .padding(horizontal = 6.dp, vertical = 2.dp)
                ) {
                    Text(
                        text = "#1 เด่นสุด",
                        style = TextStyle(
                            color = StockWidgetColors.darkOnAccent,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold
                        )
                    )
                }
                Spacer(GlanceModifier.width(6.dp))
                Text(
                    text = "${stock.displaySymbol} (${stock.market.name})",
                    style = TextStyle(
                        color = StockWidgetColors.textPrimary,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold
                    )
                )
                Spacer(GlanceModifier.defaultWeight())
                ScorePill(stock.score)
            }
            Spacer(GlanceModifier.height(4.dp))
            Text(
                text = stock.reasonTh,
                style = TextStyle(color = StockWidgetColors.textSecondary, fontSize = 11.sp),
                maxLines = 1
            )
            Spacer(GlanceModifier.height(6.dp))
            Row(
                modifier = GlanceModifier.fillMaxWidth(),
                verticalAlignment = Alignment.Vertical.CenterVertically
            ) {
                Text(
                    text = "${stock.currency}${format2(stock.price)}",
                    style = TextStyle(
                        color = StockWidgetColors.textPrimary,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold
                    )
                )
                Spacer(GlanceModifier.width(8.dp))
                Text(
                    text = formatPct(stock.changePct),
                    style = TextStyle(
                        color = if (stock.changePct >= 0) StockWidgetColors.emerald else StockWidgetColors.negativeRed,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold
                    )
                )
                Spacer(GlanceModifier.defaultWeight())
                SignalBadge(stock.signal)
            }
        }
    }

    @Composable
    private fun StockRowItem(stock: StockPick) {
        Row(
            modifier = GlanceModifier
                .fillMaxWidth()
                .background(StockWidgetColors.cardSurface)
                .cornerRadius(16.dp)
                .padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.Vertical.CenterVertically
        ) {
            Column(modifier = GlanceModifier.defaultWeight()) {
                Row(verticalAlignment = Alignment.Vertical.CenterVertically) {
                    Text(
                        text = stock.displaySymbol,
                        style = TextStyle(
                            color = StockWidgetColors.textPrimary,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold
                        )
                    )
                    Spacer(GlanceModifier.width(5.dp))
                    SignalBadge(stock.signal)
                }
                Text(
                    text = stock.reasonTh,
                    style = TextStyle(color = StockWidgetColors.textSecondary, fontSize = 10.sp),
                    maxLines = 1
                )
            }
            Spacer(GlanceModifier.width(6.dp))
            ScorePill(stock.score)
            Spacer(GlanceModifier.width(8.dp))
            Column(horizontalAlignment = Alignment.Horizontal.End) {
                Text(
                    text = "${stock.currency}${format2(stock.price)}",
                    style = TextStyle(
                        color = StockWidgetColors.textPrimary,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold
                    )
                )
                Text(
                    text = formatPct(stock.changePct),
                    style = TextStyle(
                        color = if (stock.changePct >= 0) StockWidgetColors.emerald else StockWidgetColors.negativeRed,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold
                    )
                )
            }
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
                style = TextStyle(color = fg, fontSize = 9.sp, fontWeight = FontWeight.Bold)
            )
        }
    }

    @Composable
    private fun ScorePill(score: Int) {
        Box(
            modifier = GlanceModifier
                .background(StockWidgetColors.emeraldSoft)
                .cornerRadius(8.dp)
                .padding(horizontal = 6.dp, vertical = 2.dp)
        ) {
            Text(
                text = "★$score",
                style = TextStyle(
                    color = StockWidgetColors.emerald,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold
                )
            )
        }
    }

    @Composable
    private fun EmptyState() {
        Box(
            modifier = GlanceModifier
                .fillMaxSize()
                .clickable(actionRunCallback<RefreshStocksAction>()),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = "แตะเพื่อโหลดรายการหุ้นล่าสุด",
                style = TextStyle(color = StockWidgetColors.textSecondary, fontSize = 12.sp)
            )
        }
    }

    private fun format2(value: Double): String = String.format(Locale.US, "%.2f", value)
    private fun formatPct(value: Double): String =
        (if (value >= 0) "+" else "") + String.format(Locale.US, "%.2f%%", value)
}
