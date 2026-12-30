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

package com.nadmm.airports.wx.map

import androidx.collection.LruCache
import androidx.collection.lruCache
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.sp
import com.nadmm.airports.R
import com.nadmm.airports.wx.utils.WindBarbGeometry
import com.nadmm.airports.wx.utils.WindBarbRenderer

/** Resolve only the distinct vectors used in this set of reports, outside the map draw loop. */
@Composable
internal fun rememberStationPlotRenderer(resources: Set<Int>, scale: Float = 1f): StationPlotRenderer {
    val painters = buildMap {
        for (id in resources) put(id, key(id) { painterResource(id) })
    }
    // The map view holds the same painter when a refresh changes the set of symbols.
    val current by rememberUpdatedState(painters)
    val pixelsPerUnit = LocalDensity.current.density * scale
    val text = rememberTextMeasurer(cacheSize = 0)
    return remember(text, pixelsPerUnit) { StationPlotRenderer(text, pixelsPerUnit) { current[it] } }
}

/** All coordinates are relative to the center of the 18 dp sky symbol. */
internal class StationPlotRenderer(
    private val text: TextMeasurer,
    private val pixelsPerUnit: Float,
    private val painter: (Int) -> Painter?,
) {
    private val wind = WindBarbRenderer(WindBarbGeometry.PLOT)
    private val filters = mutableMapOf<Color, ColorFilter>()
    private val textDensity = Density(pixelsPerUnit)
    private val halo = Stroke(3.6f * pixelsPerUnit)

    // Each style has fixed metrics for this map. Reuse completed layouts across pans and zooms.
    private val labels = layouts(13, 256)
    private val badges = layouts(9, 2)
    private val missing = layouts(12, 2)

    private fun layouts(size: Int, capacity: Int): LruCache<String, TextLayoutResult> {
        val style = TextStyle(fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold, fontSize = size.sp)
        return lruCache(capacity, create = { text.measure(it, style, softWrap = false, density = textDensity) })
    }

    fun drawAirport(scope: DrawScope, id: String, box: Rect) = with(scope) {
        val outer = box.inflate(1f)
        drawRoundRect(Color.White, outer.topLeft, outer.size, CornerRadius(6f))
        drawRoundRect(Ink, box.topLeft, box.size, CornerRadius(5f))
        label(id, box.center.x, box.center.y, Color.White, outlined = false)
    }

    fun draw(
        scope: DrawScope, marker: PlotMarker, selected: Boolean = false, center: Offset = marker.center,
    ) = with(scope) {
        translate(center.x, center.y) {
            val plot = marker.plot
            val tint = Color(plot.color)
            val radius = PlotMarker.SKY_RADIUS
            if (selected) {
                drawCircle(Color.White, radius + 6f, Offset.Zero, style = SelectionHalo)
                drawCircle(Ink, radius + 6f, Offset.Zero, style = Ring)
            }
            if (marker.detail != PlotDetail.SYMBOL) {
                plot.barb?.let { barb ->
                    val scale = if (marker.detail == PlotDetail.FULL) 1f else PlotMarker.COMPACT_SCALE
                    scale(scale, Offset.Zero) { wind.draw(this, barb, tint) }
                }
                if (plot.calm || plot.variable) {
                    drawCircle(Color.White, 12f, Offset.Zero, style = CalmHalo)
                    drawCircle(tint, 12f, Offset.Zero, style = CalmRing)
                }
            }
            val outer = PlotMarker.SKY_OUTER_RADIUS
            if (plot.sky == R.drawable.clr) {
                drawRoundRect(Color.White, Offset(-outer, -outer), Size(2 * outer, 2 * outer), CornerRadius(2f))
            } else drawCircle(Color.White, outer, Offset.Zero)
            if (plot.sky == null) {
                drawCircle(Missing, radius - 1f, Offset.Zero, style = Ring)
                label(if (plot.row.report == null) "…" else "–", 0f, 0f, Missing, cache = missing, outlined = false)
            } else icon(plot.sky, tint, radius)

            when (marker.detail) {
                PlotDetail.FULL -> details(marker)
                PlotDetail.IDENTIFIED -> label(plot.id, 0f, marker.idY)
                else -> Unit
            }
            if (plot.stale) badge("!", radius, -radius, Amber)
            if (plot.saved) badge("S", radius, radius, Ink)
        }
    }

    private fun DrawScope.details(marker: PlotMarker) {
        val plot = marker.plot
        plot.temperature?.let { label(it, marker.left, -18f, align = TextAlign.Right) }
        plot.dewPoint?.let { label(it, marker.left, 18f, align = TextAlign.Right) }
        plot.altimeter?.let { label(it, marker.right, -18f, align = TextAlign.Left) }
        plot.ceiling?.let { label(it, marker.right, 0f, align = TextAlign.Left) }
        label(plot.id, marker.right, 18f, align = TextAlign.Left)
        var left = marker.left
        plot.weather?.let {
            translate(left - 9f, 0f) {
                drawCircle(Color.White, 9f, Offset.Zero)
                icon(it, Ink, 8f)
            }
            left -= 20f
        }
        plot.visibility?.let { label(it, left, 0f, align = TextAlign.Right) }
        if (plot.variable) label("VRB", 0f, 33f)
        plot.gust?.let { label(it, marker.right, 33f, align = TextAlign.Left) }
    }

    private fun DrawScope.badge(value: String, x: Float, y: Float, color: Color) {
        drawCircle(Color.White, 6.5f, Offset(x, y))
        drawCircle(color, 5.5f, Offset(x, y))
        label(value, x, y, Color.White, cache = badges, outlined = false)
    }

    // Lay out text and rasterize vectors at display resolution even on the pre-scaled map canvas.
    private inline fun DrawScope.atResolution(x: Float, y: Float, draw: DrawScope.() -> Unit) {
        withTransform({
            translate(x, y)
            scale(1f / pixelsPerUnit, 1f / pixelsPerUnit, Offset.Zero)
        }, draw)
    }

    private fun DrawScope.icon(resource: Int, tint: Color, radius: Float) {
        val icon = painter(resource) ?: return
        val filter = filters.getOrPut(tint) { ColorFilter.tint(tint) }
        val side = radius * 2 * pixelsPerUnit
        atResolution(-radius, -radius) {
            with(icon) { draw(Size(side, side), colorFilter = filter) }
        }
    }

    private fun DrawScope.label(
        value: String, x: Float, y: Float, color: Color = Ink, align: TextAlign = TextAlign.Center,
        cache: LruCache<String, TextLayoutResult> = labels, outlined: Boolean = true,
    ) {
        val layout = checkNotNull(cache[value])
        val left = when (align) {
            TextAlign.Left -> 0f
            TextAlign.Right -> -layout.size.width.toFloat()
            else -> -layout.size.width / 2f
        }
        val topLeft = Offset(left, -layout.size.height / 2f)
        atResolution(x, y) {
            if (outlined) drawText(layout, Color.White, topLeft, drawStyle = halo)
            drawText(layout, color, topLeft, drawStyle = Fill)
        }
    }

    private companion object {
        val Ink = Color(0xff17212b)
        val Missing = Color(0xff65676b)
        val Amber = Color(0xffa75a00)
        val Ring = Stroke(2f)
        val CalmRing = Stroke(1.6f)
        val CalmHalo = Stroke(4f)
        val SelectionHalo = Stroke(5f)
    }
}
