package com.stockradar.widget.ui.theme

import androidx.compose.ui.graphics.Color
import androidx.glance.color.ColorProvider
import androidx.glance.unit.ColorProvider as GlanceColorProvider

object StockWidgetColors {
    // Surfaces
    val background: GlanceColorProvider = ColorProvider(day = Color(0xFFF6F8FB), night = Color(0xFF0A0F1C))
    val cardSurface: GlanceColorProvider = ColorProvider(day = Color(0xFFFFFFFF), night = Color(0xFF141B2D))
    val spotlightBg: GlanceColorProvider = ColorProvider(day = Color(0xFFE9FBF3), night = Color(0xFF0F2A26))
    val tabContainer: GlanceColorProvider = ColorProvider(day = Color(0xFFE6EBF2), night = Color(0xFF1A2236))
    val divider: GlanceColorProvider = ColorProvider(day = Color(0xFFE2E8F0), night = Color(0xFF1F2940))

    // Text
    val textPrimary: GlanceColorProvider = ColorProvider(day = Color(0xFF0B1220), night = Color(0xFFF5F7FB))
    val textSecondary: GlanceColorProvider = ColorProvider(day = Color(0xFF5B6678), night = Color(0xFF8A96AD))
    val textMuted: GlanceColorProvider = ColorProvider(day = Color(0xFF8A94A6), night = Color(0xFF5E6A82))

    // Accents
    val emerald: GlanceColorProvider = ColorProvider(day = Color(0xFF059669), night = Color(0xFF34D399))
    val emeraldSoft: GlanceColorProvider = ColorProvider(day = Color(0xFFD1FAE5), night = Color(0xFF103A2F))
    val negativeRed: GlanceColorProvider = ColorProvider(day = Color(0xFFDC2626), night = Color(0xFFF87171))
    val redSoft: GlanceColorProvider = ColorProvider(day = Color(0xFFFEE2E2), night = Color(0xFF3A1619))
    val amberSoft: GlanceColorProvider = ColorProvider(day = Color(0xFFFEF3C7), night = Color(0xFF3A2C10))
    val amberText: GlanceColorProvider = ColorProvider(day = Color(0xFFB45309), night = Color(0xFFFBBF24))
    val skySoft: GlanceColorProvider = ColorProvider(day = Color(0xFFE0F2FE), night = Color(0xFF0F2A40))
    val skyText: GlanceColorProvider = ColorProvider(day = Color(0xFF0369A1), night = Color(0xFF38BDF8))
    val violetSoft: GlanceColorProvider = ColorProvider(day = Color(0xFFEDE9FE), night = Color(0xFF261A45))
    val violetText: GlanceColorProvider = ColorProvider(day = Color(0xFF6D28D9), night = Color(0xFFA78BFA))
    val darkOnAccent: GlanceColorProvider = ColorProvider(day = Color(0xFFFFFFFF), night = Color(0xFF04140F))

    // Raw colors for the sparkline bitmaps (readable on both light and dark)
    const val SPARK_UP: Int = 0xFF10B981.toInt()
    const val SPARK_DOWN: Int = 0xFFEF4444.toInt()
}
