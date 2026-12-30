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

package com.nadmm.airports.tfr

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.sp

@Composable
internal fun rememberTfrDetailRenderer(): TfrDetailRenderer {
    val density = LocalDensity.current
    val colors = rememberTfrColors()
    val measurer = rememberTextMeasurer()
    return remember(density, colors, measurer) {
        TfrDetailRenderer(density.density, colors, measurer)
    }
}

/** Draw in projected pixels. The detail map and its legend use the same fills, strokes and leaders. */
internal class TfrDetailRenderer(
    private val density: Float,
    private val colors: Map<TfrStatus, Color>,
    private val measurer: TextMeasurer,
) {
    private val path = Path()
    private val outline = Stroke(2 * density, join = StrokeJoin.Round)
    private val surface = Stroke(4 * density, join = StrokeJoin.Round)
    private val halo = Stroke(3 * density, join = StrokeJoin.Round)
    val haloWidth get() = halo.width
    private val textStyle = TextStyle(
        fontSize = 14.sp, textAlign = TextAlign.Center,
        platformStyle = PlatformTextStyle(includeFontPadding = true),
    )

    fun measure(text: AnnotatedString, maxWidth: Int) = measurer.measure(
        text, textStyle, constraints = Constraints(maxWidth = maxWidth),
    )

    fun drawArea(scope: DrawScope, area: TfrFootprint, style: TfrDetailStyle) {
        path.trace(area)
        drawOutline(scope, style)
    }

    fun drawExample(scope: DrawScope, style: TfrDetailStyle) {
        path.rewind()
        path.addOval(Rect(scope.center, 10 * density))
        drawOutline(scope, style)
    }

    private fun drawOutline(scope: DrawScope, style: TfrDetailStyle) {
        val color = colors.getValue(style.status)
        scope.drawPath(path, color, alpha = style.fillAlpha)
        scope.drawPath(path, color, style = if (style.surface) surface else outline)
    }

    fun drawLabel(scope: DrawScope, text: TextLayoutResult, topLeft: Offset, status: TfrStatus? = null) {
        val color = status?.let(colors::getValue) ?: Color.Black
        scope.drawText(text, Color.White, topLeft, drawStyle = halo)
        scope.drawText(text, color, topLeft, drawStyle = Fill)
    }

    fun drawLeader(scope: DrawScope, start: Offset, end: Offset, status: TfrStatus) {
        if (start == end) return
        val color = colors.getValue(status)
        scope.drawLine(Color.White, start, end, 3.5f * density, StrokeCap.Round)
        scope.drawCircle(Color.White, 4 * density, start)
        scope.drawLine(color, start, end, 1.5f * density, StrokeCap.Round)
        scope.drawCircle(color, 3 * density, start)
    }
}
