package com.stockradar.widget.ui.theme

import androidx.compose.ui.graphics.Color
import androidx.glance.color.ColorProvider
import androidx.glance.unit.ColorProvider as GlanceColorProvider

object StockWidgetColors {
    val background: GlanceColorProvider = ColorProvider(
        day = Color(0xFFF8FAFC),
        night = Color(0xFF0B1120)
    )
    val cardSurface: GlanceColorProvider = ColorProvider(
        day = Color(0xFFEFF4F9),
        night = Color(0xFF162033)
    )
    val spotlightBg: GlanceColorProvider = ColorProvider(
        day = Color(0xFFE6F9F1),
        night = Color(0xFF102A2E)
    )
    val textPrimary: GlanceColorProvider = ColorProvider(
        day = Color(0xFF0F172A),
        night = Color(0xFFF8FAFC)
    )
    val textSecondary: GlanceColorProvider = ColorProvider(
        day = Color(0xFF475569),
        night = Color(0xFF94A3B8)
    )
    val tabContainer: GlanceColorProvider = ColorProvider(
        day = Color(0xFFE2E8F0),
        night = Color(0xFF1E293B)
    )
    val emerald: GlanceColorProvider = ColorProvider(
        day = Color(0xFF059669),
        night = Color(0xFF10B981)
    )
    val emeraldSoft: GlanceColorProvider = ColorProvider(
        day = Color(0xFFD1FAE5),
        night = Color(0xFF13382E)
    )
    val amberSoft: GlanceColorProvider = ColorProvider(
        day = Color(0xFFFEF3C7),
        night = Color(0xFF3B2A12)
    )
    val amberText: GlanceColorProvider = ColorProvider(
        day = Color(0xFFB45309),
        night = Color(0xFFFBBF24)
    )
    val skySoft: GlanceColorProvider = ColorProvider(
        day = Color(0xFFE0F2FE),
        night = Color(0xFF102C42)
    )
    val skyText: GlanceColorProvider = ColorProvider(
        day = Color(0xFF0369A1),
        night = Color(0xFF38BDF8)
    )
    val violetSoft: GlanceColorProvider = ColorProvider(
        day = Color(0xFFEDE9FE),
        night = Color(0xFF281B45)
    )
    val violetText: GlanceColorProvider = ColorProvider(
        day = Color(0xFF6D28D9),
        night = Color(0xFFA78BFA)
    )
    val negativeRed: GlanceColorProvider = ColorProvider(
        day = Color(0xFFDC2626),
        night = Color(0xFFF87171)
    )
    val darkOnAccent: GlanceColorProvider = ColorProvider(
        day = Color(0xFF062018),
        night = Color(0xFF062018)
    )
}
