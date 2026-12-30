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
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.sp
import com.nadmm.airports.R
import com.nadmm.airports.ui.map.mapLabelLeft

@Composable
internal fun rememberTfrOverviewRenderer(airport: String?): TfrOverviewRenderer {
    val density = LocalDensity.current
    val context = LocalContext.current
    val blue = colorResource(R.color.blue_800)
    val line = colorResource(R.color.dashed_line)
    val measurer = rememberTextMeasurer(cacheSize = 0)
    return remember(airport, density, context, blue, line, measurer) {
        val label = airport?.let {
            measurer.measure(
                it, TextStyle(fontWeight = FontWeight.Bold, fontSize = 14.sp),
                softWrap = false, overflow = TextOverflow.Visible,
            )
        }
        val colors = TfrStatus.entries.associateWith { Color(context.tfrAreaColor(it)) }
        TfrOverviewRenderer(density.density, colors, blue, line, label)
    }
}

/** The overview and its legend share projected pixel sizes, styles and drawing operations. */
internal class TfrOverviewRenderer(
    private val density: Float,
    private val colors: Map<TfrStatus, Color>,
    private val blue: Color,
    private val line: Color,
    private val label: TextLayoutResult?,
) {
    val dotRadius = 4 * density
    private val dotEdge = Stroke(1.5f * density)
    private val outline = Stroke(1.75f * density, join = StrokeJoin.Round)
    private val selected = Stroke(3.5f * density, join = StrokeJoin.Round)
    private val halo = Stroke(6 * density, join = StrokeJoin.Round)
    private val textHalo = Stroke(3 * density, join = StrokeJoin.Round)
    private val dashed = Stroke(
        2 * density, pathEffect = PathEffect.dashPathEffect(floatArrayOf(7 * density, 5 * density)),
    )
    private val path = Path()

    fun drawArea(scope: DrawScope, item: TfrOutline) {
        val area = item.area
        if (area.useDot(dotRadius)) {
            drawDot(scope, Offset(area.centerX, area.centerY), item.status, item.focused)
            return
        }
        path.rewind()
        // Rewinding can reset the fill rule. Match the hit test even for nested exclusions.
        path.fillType = PathFillType.EvenOdd
        path.moveTo(area.x[0], area.y[0])
        for (i in 1 until area.x.size) path.lineTo(area.x[i], area.y[i])
        path.close()
        drawOutline(scope, item.status, item.focused)
    }

    fun drawExample(scope: DrawScope, status: TfrStatus, focused: Boolean = false) {
        path.rewind()
        path.addOval(Rect(scope.center, 10 * density))
        drawOutline(scope, status, focused)
    }

    private fun drawOutline(scope: DrawScope, status: TfrStatus, focused: Boolean) {
        val color = colors.getValue(status)
        scope.drawPath(path, color, alpha = (if (focused) 85 else 30) / 255f)
        if (focused) scope.drawPath(path, Color.White, style = halo)
        scope.drawPath(path, color, style = if (focused) selected else outline)
    }

    fun drawDot(scope: DrawScope, center: Offset, status: TfrStatus, focused: Boolean = false) {
        val radius = if (focused) 6 * density else dotRadius
        scope.drawCircle(colors.getValue(status), radius, center)
        scope.drawCircle(Color.White, radius, center, style = dotEdge)
    }

    fun drawRing(scope: DrawScope, ring: Path) {
        scope.drawPath(ring, line, style = dashed)
    }

    fun drawRingExample(scope: DrawScope) {
        path.rewind()
        path.addOval(Rect(scope.center, 10 * density))
        drawRing(scope, path)
    }

    fun drawAirportPoint(scope: DrawScope, center: Offset) {
        scope.drawCircle(Color.White, 8 * density, center)
        scope.drawCircle(blue, 6 * density, center)
    }

    fun drawAirport(scope: DrawScope, center: Offset, safe: Rect, buttons: Rect) {
        drawAirportPoint(scope, center)
        val text = label ?: return
        // Keep the original baseline at normal scale and clear the marker at larger font sizes.
        val top = center.y + maxOf(23 * density - text.firstBaseline, 9 * density)
        val bottom = top + text.size.height
        val bounds = safe.inflate(-textHalo.width / 2)
        if (top < bounds.top || bottom > bounds.bottom) return
        val left = mapLabelLeft(
            center.x, text.getLineRight(0), top, bottom, bounds, buttons.inflate(textHalo.width),
        ) ?: return
        val at = Offset(left, top)
        scope.drawText(text, Color.White, at, drawStyle = textHalo)
        scope.drawText(text, blue, at, drawStyle = Fill)
    }
}
