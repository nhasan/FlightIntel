/*
 * FlightIntel for Pilots
 *
 * Copyright 2026 Nadeem Hasan <nhasan@nadmm.com>
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program.  If not, see <http://www.gnu.org/licenses/>.
 */

package com.nadmm.airports.ui.map

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.em
import com.nadmm.airports.utils.GeoUtils
import java.util.Locale
import kotlin.math.ceil
import kotlin.math.roundToInt

@Composable
internal fun rememberMapScaleRenderer(): MapScaleRenderer {
    val density = LocalDensity.current
    val xdpi = LocalResources.current.displayMetrics.xdpi
    val locale = LocalConfiguration.current.locales[0]
    val measurer = rememberTextMeasurer(cacheSize = 0)
    val ink = MaterialTheme.colorScheme.onSurface
    val outline = MaterialTheme.colorScheme.surface
    val credit = MaterialTheme.typography.bodySmall.copy(lineHeight = 1.17.em)
    val label = MaterialTheme.typography.labelSmall.copy(lineHeight = 1.18.em)
    return remember(density, xdpi, locale, measurer, ink, outline, credit, label) {
        MapScaleRenderer(density, xdpi, locale, measurer, ink, outline, credit, label)
    }
}

internal fun mapScaleLabel(meters: Double, locale: Locale): String? {
    if (!meters.isFinite() || meters <= 0.0) return null
    // Compare in meters so exactly 185.2 m does not divide to just below 0.1 NM.
    return when {
        meters < 0.3048 -> String.format(locale, "<%d ft", 1)
        meters < GeoUtils.METERS_PER_NAUTICAL_MILE / 10.0 -> String.format(locale, "%.0f ft", meters / 0.3048)
        else -> String.format(locale, "%.1f nm", meters / GeoUtils.METERS_PER_NAUTICAL_MILE)
    }
}

private const val GAP = 10f
private const val MIN_BAR = 64f

/** Keep the full tile credit. On narrow maps wrap it and shorten the bar before sampling distance. */
internal fun mapCreditWidth(width: Int, density: Float): Int {
    val available = width - (MIN_BAR * density).roundToInt() - (GAP * density).roundToInt()
    return if (available >= 100 * density) available else width
}

/** Screen pixels shared by the projection and the stroke, with a nominal length of one inch. */
internal fun mapScaleBar(area: IntRect, creditWidth: Int, density: Float, xdpi: Float): IntRect? {
    val length = if (xdpi.isFinite() && xdpi > 0) xdpi else 160 * density
    val available = area.width - creditWidth - if (creditWidth > 0) (GAP * density).roundToInt() else 0
    val width = minOf(length.roundToInt(), available)
    val minHeight = (16 * density).roundToInt()
    if (width < (MIN_BAR * density).roundToInt() || area.height < minHeight) return null
    val bottom = maxOf(area.top + minHeight, area.bottom - (8 * density).roundToInt())
    return IntRect(area.right - width, bottom - (8 * density).roundToInt(), area.right, bottom)
}

/** Only the current path and text layouts live with the map. A pan can change the scale without a zoom. */
internal class MapScaleRenderer(
    val density: Density, private val xdpi: Float, private val locale: Locale,
    private val measurer: TextMeasurer, private val ink: Color, private val outline: Color,
    private val creditStyle: TextStyle, private val labelStyle: TextStyle,
) {
    private val dp = density.density
    private val halo = Stroke(3 * dp, join = StrokeJoin.Round)
    private val border = Stroke(5 * dp, join = StrokeJoin.Round)
    private val stroke = Stroke(2 * dp)
    private val path = Path()
    private var area = IntRect.Zero
    private var credit: TextLayoutResult? = null
    private var creditScale = 1f
    private var ticks: IntRect? = null
    private var meters = Double.NaN
    private var label: TextLayoutResult? = null

    private fun measureCredit(notice: String, width: Int): TextLayoutResult {
        val line = measurer.measure(notice, creditStyle, softWrap = false)
        if (line.size.width <= width || area.height < 24 * dp) return line
        // Wrap at the size that two lines will actually occupy, even with large system fonts.
        val twoLines = 2 * line.size.height
        val wrap = maxOf(width, width * twoLines / area.height)
        return measurer.measure(notice, creditStyle, constraints = Constraints(maxWidth = wrap))
    }

    private fun layout(bounds: IntRect, notice: String) {
        if (bounds == area && notice == credit?.layoutInput?.text?.text.orEmpty()) return
        area = bounds
        val width = mapCreditWidth(area.width, dp)
        credit = if (notice.isEmpty()) null else measureCredit(notice, width)
        val occupied = credit?.let {
            creditScale = it.fit(width, area.height)
            // Multi-line layouts report the whole constraint width, including empty space.
            ceil((0 until it.lineCount).maxOf(it::getLineRight) * creditScale).toInt()
        } ?: 0
        ticks = mapScaleBar(area, occupied, dp, xdpi)
        val bar = ticks ?: return
        path.rewind()
        path.moveTo(bar.left.toFloat(), bar.top.toFloat())
        path.lineTo(bar.left.toFloat(), bar.bottom.toFloat())
        path.lineTo(bar.right.toFloat(), bar.bottom.toFloat())
        path.lineTo(bar.right.toFloat(), bar.top.toFloat())
    }

    fun draw(scope: DrawScope, safe: Rect, notice: String, distance: (IntRect) -> Double) {
        val bounds = mapScaleBounds(safe, dp)
        if (bounds.isEmpty) return
        layout(bounds, notice)
        credit?.let { scope.drawCaption(it, area.left.toFloat(), area.bottom.toFloat(), creditScale) }
        val bar = ticks ?: return
        val current = distance(bar)
        if (current != meters) {
            meters = current
            val text = mapScaleLabel(current, locale)
            if (text == null) {
                label = null
                return
            }
            if (label?.layoutInput?.text?.text != text) label = measurer.measure(text, labelStyle, softWrap = false)
        }
        val caption = label ?: return
        scope.drawPath(path, outline, style = border)
        scope.drawPath(path, ink, style = stroke)
        val bottom = bar.bottom - 2 * dp
        val factor = caption.fit(bar.width - (10 * dp).roundToInt(), (bottom - area.top).roundToInt())
        val left = (bar.left + bar.right - caption.size.width * factor) / 2
        scope.drawCaption(caption, left, bottom, factor)
    }

    private fun TextLayoutResult.fit(width: Int, height: Int) =
        minOf(1f, width.toFloat() / size.width, height.toFloat() / size.height)

    private fun DrawScope.drawCaption(layout: TextLayoutResult, left: Float, bottom: Float, factor: Float) {
        val origin = Offset(left, bottom - layout.size.height * factor)
        scale(factor, origin) {
            drawText(layout, outline, origin, drawStyle = halo)
            drawText(layout, ink, origin, drawStyle = Fill)
        }
    }
}
