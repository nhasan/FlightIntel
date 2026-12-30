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

package com.nadmm.airports.notams

import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.sp

/** One layout per annotation, kept with its projected marker for the lifetime of this notice. */
internal class NotamLabel(
    private val layout: TextLayoutResult, private val color: Color, private val halo: Stroke,
) {
    val size = Size(layout.getLineRight(0), layout.size.height.toFloat())

    fun draw(scope: DrawScope, bounds: Rect) {
        scope.drawText(layout, Color.White, bounds.topLeft, drawStyle = halo)
        scope.drawText(layout, color, bounds.topLeft, drawStyle = Fill)
    }
}

internal class NotamLabelRenderer(
    private val measurer: TextMeasurer, private val symbols: NotamSymbolRenderer, density: Float,
) {
    private val regular = TextStyle(fontWeight = FontWeight.Bold, fontSize = 13.sp)
    private val large = regular.copy(fontSize = 14.sp)
    private val halo = Stroke(3f * density, join = StrokeJoin.Round)
    private val nameHalo = Stroke(2f * density, join = StrokeJoin.Round)

    private fun measure(text: String, style: TextStyle) =
        measurer.measure(text, style, softWrap = false, overflow = TextOverflow.Visible)

    fun height(text: String) = NotamLabel(measure(text, large), symbols.notice, halo)
    fun name(text: String) = NotamLabel(measure(text, regular), symbols.reference, nameHalo)
    fun distance(text: String) = NotamLabel(measure(text, regular), symbols.reference, halo)
}
