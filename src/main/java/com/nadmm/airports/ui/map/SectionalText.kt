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

import androidx.collection.LruCache
import androidx.collection.lruCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.DeviceFontFamilyName
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.sp

/** Measure and draw the same lines in map units. Pixel rounding at display density can displace a neighbor. */
internal class SectionalText(private val measurer: TextMeasurer) {
    private val family = FontFamily(Font(DeviceFontFamilyName("sans-serif-condensed"), FontWeight.Bold))
    private val halo = Stroke(3.5f, join = StrokeJoin.Round)
    private val titles = layouts(13.5f, 128)
    private val body = layouts(12.5f, 256)
    // Align titles and lines containing fallback glyphs to the same body font baseline.
    private val baseline = checkNotNull(body["0"]).let { it.firstBaseline - it.size.height / 2f }

    private val widths = lruCache<List<String>, Float>(512, create = { lines ->
        lines.indices.maxOf { i -> line(lines[i], i).getLineRight(0) }
    })
    val measure: (List<String>) -> Float = { lines -> checkNotNull(widths[lines]) }

    private fun layouts(size: Float, capacity: Int): LruCache<String, TextLayoutResult> {
        val style = TextStyle(fontFamily = family, fontWeight = FontWeight.Bold, fontSize = size.sp)
        return lruCache(capacity, create = { value ->
            measurer.measure(
                value, style, softWrap = false, overflow = TextOverflow.Visible,
                density = FacilityMapDensity, layoutDirection = LayoutDirection.Ltr,
            )
        })
    }

    private fun line(value: String, index: Int) = checkNotNull(if (index == 0) titles[value] else body[value])

    fun draw(scope: DrawScope, block: SectionalBlock, center: Offset, color: Color) = with(scope) {
        val lines = block.lines
        val first = center.y + baseline - (lines.size - 1) * FIELD_LINE_HEIGHT / 2
        for (i in lines.indices) {
            val layout = line(lines[i], i)
            val y = first + i * FIELD_LINE_HEIGHT - layout.firstBaseline
            val topLeft = Offset(center.x - layout.getLineRight(0) / 2, y)
            drawText(layout, Color.White, topLeft, drawStyle = halo)
            drawText(layout, color, topLeft, drawStyle = Fill)
        }
    }
}
