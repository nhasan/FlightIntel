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

package com.nadmm.airports.afd.navaid.map

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.unit.dp
import com.nadmm.airports.ui.map.SYMBOL_HALO
import com.nadmm.airports.ui.map.SectionalInk
import com.nadmm.airports.ui.map.SectionalSymbols
import kotlin.math.cos
import kotlin.math.sin

/** Cards, details and the legend use a larger symbol without the map's white background. */
@Composable
internal fun NavaidIcon(kind: NavaidSymbol, modifier: Modifier = Modifier) {
    val color = if (isSystemInDarkTheme()) Color.White.copy(alpha = .52f).compositeOver(kind.color) else kind.color
    Canvas(modifier.size(28.dp)) {
        translate(center.x, center.y) {
            scale(size.minDimension / 22f, Offset.Zero) { NavaidSymbolRenderer.draw(this, kind, color) }
        }
    }
}

private val NavaidSymbol.color: Color
    get() = when (this) {
        NavaidSymbol.NDB, NavaidSymbol.NDB_DME, NavaidSymbol.MARKER -> Color(0xff9a287d)
        NavaidSymbol.OTHER -> SectionalInk
        else -> Color(0xff135caa)
    }

/** FAA Chart Users' Guide, Radio Aids to Navigation. Coordinates in dp about the station center. */
internal object NavaidSymbolRenderer : SectionalSymbols<NavaidMarker> {
    private val pen = Stroke(1.6f, join = StrokeJoin.Round)
    private val combined = Stroke(1.3f, join = StrokeJoin.Round)
    private val beacon = Stroke(1.25f, join = StrokeJoin.Round)
    private val hexagon = Path().apply {
        moveTo(-8f, 0f)
        lineTo(-4f, -6.9f)
        lineTo(4f, -6.9f)
        lineTo(8f, 0f)
        lineTo(4f, 6.9f)
        lineTo(-4f, 6.9f)
        close()
    }
    private val tacan = Path().apply {
        moveTo(-3.5f, -4.4f)
        lineTo(-5.5f, -5.6f)
        lineTo(-7.7f, -1.8f)
        lineTo(-5.6f, -.6f)
        lineTo(-2.2f, 5.2f)
        lineTo(-2.2f, 8f)
        lineTo(2.2f, 8f)
        lineTo(2.2f, 5.2f)
        lineTo(5.6f, -.6f)
        lineTo(7.7f, -1.8f)
        lineTo(5.5f, -5.6f)
        lineTo(3.5f, -4.4f)
        close()
    }
    private val dots = Path().apply {
        for (ring in 2..3) {
            val count = ring * 7
            for (i in 0..<count) {
                val angle = (i + .5) * 2 * Math.PI / count
                val center = Offset((ring * 3 * cos(angle)).toFloat(), (ring * 3 * sin(angle)).toFloat())
                addOval(Rect(center, .82f))
            }
        }
    }

    override fun labelColor(marker: NavaidMarker) = marker.kind.color

    override fun draw(scope: DrawScope, marker: NavaidMarker) {
        scope.drawCircle(Color.White, SYMBOL_HALO, Offset.Zero)
        draw(scope, marker.kind, marker.kind.color)
    }

    fun draw(scope: DrawScope, kind: NavaidSymbol, color: Color) = with(scope) {
        when (kind) {
            NavaidSymbol.VOR, NavaidSymbol.VOR_DME, NavaidSymbol.VORTAC -> {
                if (kind == NavaidSymbol.VOR_DME) {
                    drawRect(color, Offset(-7.8f, -6.8f), Size(15.6f, 13.6f), style = combined)
                    drawPath(hexagon, color, style = combined)
                } else if (kind == NavaidSymbol.VORTAC) {
                    scale(.79f, Offset.Zero) { drawPath(hexagon, color, style = pen) }
                    for (angle in 0..<360 step 120) rotate(angle.toFloat(), Offset.Zero) {
                        drawRect(color, Offset(-3.1f, 5f), Size(6.2f, 3.6f))
                    }
                } else drawPath(hexagon, color, style = pen)
                drawCircle(color, 1.55f, Offset.Zero)
            }
            NavaidSymbol.TACAN -> drawPath(tacan, color, style = pen)
            NavaidSymbol.DME -> drawRect(color, Offset(-6.5f, -6.5f), Size(13f, 13f), style = pen)
            NavaidSymbol.NDB, NavaidSymbol.NDB_DME -> {
                drawPath(dots, color)
                if (kind == NavaidSymbol.NDB_DME) {
                    drawRect(color, Offset(-3.9f, -3.9f), Size(7.8f, 7.8f), style = beacon)
                }
                drawCircle(color, 2.1f, Offset.Zero, style = beacon)
            }
            NavaidSymbol.VOT -> {
                drawCircle(color, 8f, Offset.Zero, style = pen)
                drawLine(color, Offset(-4f, -3.5f), Offset(4f, -3.5f), pen.width)
                drawLine(color, Offset(0f, -3.5f), Offset(0f, 4f), pen.width)
            }
            NavaidSymbol.MARKER -> {
                drawOval(color, Offset(-8.5f, -4.5f), Size(17f, 9f), style = pen)
                drawLine(color, Offset(-1f, -4.5f), Offset(-5f, 3.5f), pen.width)
                drawLine(color, Offset(5f, -3.5f), Offset(1f, 4.5f), pen.width)
            }
            NavaidSymbol.OTHER -> drawCircle(color, 6f, Offset.Zero, style = pen)
        }
    }
}
