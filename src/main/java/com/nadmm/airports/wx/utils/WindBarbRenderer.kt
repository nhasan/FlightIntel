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

package com.nadmm.airports.wx.utils

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.drawText
import androidx.compose.ui.unit.dp

private val IconSize = 24.dp

@Composable
internal fun rememberWindBarbRenderer() = remember { WindBarbRenderer() }

/** The adjacent text gives the exact direction and speed. Only the drawing is rounded. */
@Composable
internal fun WindBarbIcon(barb: WindBarb, tint: Color, modifier: Modifier = Modifier) {
    val renderer = rememberWindBarbRenderer()
    Canvas(modifier.size(IconSize)) {
        renderer.drawIcon(this, barb, tint, diameter = size.minDimension)
    }
}

/** Reuse both paths across stations and frames. Icon coordinates span 100 units, plot coordinates use dp. */
internal class WindBarbRenderer {
    private val staff = Path()
    private val flags = Path()
    private var stroke = Stroke()
    private val halo = roundStroke(WindBarbGeometry.PLOT_HALO_WIDTH)
    private val outline = roundStroke(1f)

    /** Draw a reported wind. A calm wind has neither a directional barb nor a label. */
    fun drawSymbol(
        scope: DrawScope, barb: WindBarb?, label: TextLayoutResult?, tint: Color, center: Offset,
    ) = with(scope) {
        when {
            barb != null -> drawIcon(this, barb, tint, center)
            label != null -> drawText(label, tint, center - Offset(label.size.width / 2f, label.size.height / 2f))
            else -> drawCircle(tint, 5.dp.toPx(), center, style = Stroke(1.5.dp.toPx()))
        }
    }

    fun drawIcon(
        scope: DrawScope, barb: WindBarb, tint: Color, center: Offset = scope.center,
        diameter: Float = with(scope) { IconSize.toPx() },
    ) = draw(scope, barb, tint, WindBarbGeometry.ICON, center, diameter / 100f)

    fun drawPlot(scope: DrawScope, barb: WindBarb, tint: Color, scale: Float) =
        draw(scope, barb, tint, WindBarbGeometry.PLOT, Offset.Zero, scale)

    private fun draw(
        scope: DrawScope, barb: WindBarb, tint: Color, geometry: WindBarbGeometry, center: Offset, factor: Float,
    ) {
        staff.rewind()
        flags.rewind()
        geometry.trace(barb, line = { start, end ->
            staff.moveTo(start.x, start.y)
            staff.lineTo(end.x, end.y)
        }, pennant = { top, tip, base ->
            flags.moveTo(top.x, top.y)
            flags.lineTo(tip.x, tip.y)
            flags.lineTo(base.x, base.y)
            flags.close()
        })
        if (staff.isEmpty) return
        val width = geometry.strokeWidth(barb)
        if (width != stroke.width) {
            stroke = if (geometry == WindBarbGeometry.PLOT) roundStroke(width) else Stroke(width)
        }
        scope.withTransform({
            translate(center.x, center.y)
            scale(factor, factor, Offset.Zero)
            rotate(barb.degrees.toFloat(), Offset.Zero)
        }) {
            if (geometry == WindBarbGeometry.PLOT) {
                drawPath(staff, Color.White, style = halo)
                if (!flags.isEmpty) drawPath(flags, Color.White, style = halo)
            } else {
                drawCircle(tint, 7.5f, Offset(0f, 38f), style = stroke)
            }
            drawPath(staff, tint, style = stroke)
            if (!flags.isEmpty) {
                drawPath(flags, tint)
                if (geometry == WindBarbGeometry.PLOT) drawPath(flags, tint, style = outline)
            }
        }
    }

    private fun roundStroke(width: Float) = Stroke(width, cap = StrokeCap.Round, join = StrokeJoin.Round)
}
