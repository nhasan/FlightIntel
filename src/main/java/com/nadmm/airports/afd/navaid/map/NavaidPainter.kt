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

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.unit.dp
import androidx.core.graphics.ColorUtils
import androidx.core.graphics.withRotation
import androidx.core.graphics.withScale
import androidx.core.graphics.withTranslation
import com.nadmm.airports.ui.map.FacilityPainter
import com.nadmm.airports.ui.map.SELECTED_RADIUS
import com.nadmm.airports.ui.map.SYMBOL_HALO
import com.nadmm.airports.ui.map.SectionalText
import com.nadmm.airports.ui.map.layoutSectionalLabels
import kotlin.math.cos
import kotlin.math.sin

/** Reuse the plotted shapes in cards and in the legend. Only map tiles need the opaque white halo. */
@Composable
internal fun NavaidIcon(kind: NavaidSymbol, modifier: Modifier = Modifier) {
    val symbols = remember { Symbols() }
    val dark = isSystemInDarkTheme()
    Canvas(modifier.size(28.dp)) {
        val scale = size.minDimension / 22f
        drawContext.canvas.nativeCanvas.withTranslation(center.x, center.y) {
            withScale(scale, scale) { symbols.draw(this, kind, dark) }
        }
    }
}

internal class NavaidPainter : FacilityPainter<NavaidMarker> {
    private val labels = SectionalText()
    private val symbols = Symbols()
    private val halo = Paint(Paint.ANTI_ALIAS_FLAG)

    override fun layout(
        visible: List<NavaidMarker>, viewport: Rect, zoom: Double, origin: Offset?, selected: String?, card: Rect?,
    ) = layoutSectionalLabels(visible, viewport, origin, selected, zoom, labels.measure, card)

    override fun draw(canvas: Canvas, marker: NavaidMarker, selected: Boolean) {
        canvas.withTranslation(marker.center.x, marker.center.y) {
            if (selected) {
                halo.color = Color.WHITE
                drawCircle(0f, 0f, SELECTED_RADIUS, halo)
                halo.color = INK
                drawCircle(0f, 0f, 13.5f, halo)
            }
            halo.color = Color.WHITE
            drawCircle(0f, 0f, SYMBOL_HALO, halo)
            symbols.draw(this, marker.kind)
        }
        labels.draw(canvas, marker, marker.kind.color())
    }
}

private const val INK = 0xff17212b.toInt()

private fun NavaidSymbol.color() = when (this) {
    NavaidSymbol.NDB, NavaidSymbol.NDB_DME, NavaidSymbol.MARKER -> 0xff9a287d.toInt()
    NavaidSymbol.OTHER -> INK
    else -> 0xff135caa.toInt()
}

/** FAA Chart Users' Guide, Radio Aids to Navigation. Coordinates in dp about the station center. */
private class Symbols {
    private val pen = Paint(Paint.ANTI_ALIAS_FLAG).apply { strokeJoin = Paint.Join.ROUND }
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
                addCircle((ring * 3 * cos(angle)).toFloat(), (ring * 3 * sin(angle)).toFloat(), .82f, Path.Direction.CW)
            }
        }
    }

    fun draw(canvas: Canvas, kind: NavaidSymbol, dark: Boolean = false) = with(canvas) {
        pen.color = if (dark) ColorUtils.blendARGB(kind.color(), Color.WHITE, .52f) else kind.color()
        pen.style = Paint.Style.STROKE
        pen.strokeWidth = 1.6f
        when (kind) {
            NavaidSymbol.VOR, NavaidSymbol.VOR_DME, NavaidSymbol.VORTAC -> {
                if (kind == NavaidSymbol.VOR_DME) {
                    pen.strokeWidth = 1.3f
                    drawRect(-7.8f, -6.8f, 7.8f, 6.8f, pen)
                }
                if (kind == NavaidSymbol.VORTAC) {
                    withScale(.79f, .79f) { drawPath(hexagon, pen) }
                    pen.style = Paint.Style.FILL
                    for (angle in 0..<360 step 120) withRotation(angle.toFloat()) {
                        drawRect(-3.1f, 5f, 3.1f, 8.6f, pen)
                    }
                } else drawPath(hexagon, pen)
                pen.style = Paint.Style.FILL
                drawCircle(0f, 0f, 1.55f, pen)
            }
            NavaidSymbol.TACAN -> drawPath(tacan, pen)
            NavaidSymbol.DME -> drawRect(-6.5f, -6.5f, 6.5f, 6.5f, pen)
            NavaidSymbol.NDB, NavaidSymbol.NDB_DME -> {
                pen.style = Paint.Style.FILL
                drawPath(dots, pen)
                pen.style = Paint.Style.STROKE
                pen.strokeWidth = 1.25f
                if (kind == NavaidSymbol.NDB_DME) drawRect(-3.9f, -3.9f, 3.9f, 3.9f, pen)
                drawCircle(0f, 0f, 2.1f, pen)
            }
            NavaidSymbol.VOT -> {
                drawCircle(0f, 0f, 8f, pen)
                drawLine(-4f, -3.5f, 4f, -3.5f, pen)
                drawLine(0f, -3.5f, 0f, 4f, pen)
            }
            NavaidSymbol.MARKER -> {
                drawOval(-8.5f, -4.5f, 8.5f, 4.5f, pen)
                drawLine(-1f, -4.5f, -5f, 3.5f, pen)
                drawLine(5f, -3.5f, 1f, 4.5f, pen)
            }
            NavaidSymbol.OTHER -> drawCircle(0f, 0f, 6f, pen)
        }
    }
}
