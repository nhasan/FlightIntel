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

package com.nadmm.airports.afd.map

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathOperation
import androidx.compose.ui.graphics.PathSegment
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import com.nadmm.airports.afd.AirportBaseColors
import com.nadmm.airports.afd.AirportColors
import com.nadmm.airports.ui.map.SectionalInk
import com.nadmm.airports.ui.map.SectionalSymbols

/** North-up airport symbols in dp about the origin, shared by the map and its legend. */
internal object AirportSymbolRenderer : SectionalSymbols<AirportMarker> {
    private const val DISK_RUNWAY_WIDTH = 2f
    private const val CENTERLINE_WIDTH = .7f
    private const val OUTLINE_WIDTH = (DIAGRAM_RUNWAY_WIDTH - CENTERLINE_WIDTH) / 2f

    private val labelColors = AirportColors(
        towered = SectionalInk.copy(alpha = .28f).compositeOver(AirportBaseColors.towered),
        nonTowered = SectionalInk.copy(alpha = .14f).compositeOver(AirportBaseColors.nonTowered),
    )

    override fun labelColor(marker: AirportMarker) = labelColors.forTower(marker.airport.tower, SectionalInk)

    override fun draw(scope: DrawScope, marker: AirportMarker) = draw(scope, marker.airport.tower, marker.icon)

    fun draw(scope: DrawScope, tower: String, icon: AirportSymbol) = with(scope) {
        val color = if (icon.shape == AirportShape.FOREIGN) Color.DarkGray
            else AirportBaseColors.forTower(tower, Color.DarkGray)
        when (icon.shape) {
            AirportShape.DIAGRAM -> {
                // Paint each pass across all runways so the white centers meet at intersections.
                for (line in icon.runways) runway(line, Color.White, DIAGRAM_RUNWAY_WIDTH + 2f, 1f)
                if (icon.contours.isEmpty()) {
                    for (line in icon.runways) runway(line, color, DIAGRAM_RUNWAY_WIDTH)
                } else {
                    for (contour in icon.contours) drawPath(contour, color)
                }
                for (line in icon.runways) {
                    runway(line, Color.White, CENTERLINE_WIDTH, -minOf(OUTLINE_WIDTH, line.halfLength * .3f))
                }
            }
            AirportShape.SEAPLANE -> {
                if (icon.fuel) circle(color, icon)
                scale(if (icon.fuel) .78f else 1.3f, Offset.Zero) { anchor(color) }
            }
            else -> circle(color, icon)
        }
        if (icon.waterway) translate(8f, 6f) {
            rotate(-35f, Offset.Zero) { scale(.63f, Offset.Zero) { anchor(color) } }
        }
        if (icon.beacon) translate(icon.beaconX, -BEACON_OFFSET) {
            drawPath(star, Color.White, style = Stroke(1.5f, join = StrokeJoin.Round))
            drawPath(star, color)
            scale(.43f, Offset.Zero) { drawPath(star, Color.White) }
        }
    }

    private fun DrawScope.runway(line: RunwayStroke, color: Color, width: Float, extension: Float = 0f) {
        val end = line.direction * (line.halfLength + extension)
        drawLine(color, line.center - end, line.center + end, width)
    }

    private fun DrawScope.circle(color: Color, icon: AirportSymbol) {
        val solid = icon.shape == AirportShape.HARD
        val radius = if (solid) 7.6f else 6.8f
        if (icon.fuel) ticks(radius, Color.White, 4.5f, 1.2f)
        drawCircle(Color.White, radius + 1.2f, Offset.Zero)
        if (icon.fuel) ticks(radius, color, 2.25f, 0f)
        drawCircle(color, radius, Offset.Zero)
        if (!solid) drawCircle(Color.White, radius - 1.55f, Offset.Zero)
        when (icon.shape) {
            AirportShape.HARD -> for (line in icon.runways) runway(line, Color.White, DISK_RUNWAY_WIDTH)
            AirportShape.MILITARY -> drawCircle(color, 3.5f, Offset.Zero, style = Stroke(1.3f))
            AirportShape.HELIPORT -> {
                drawLine(color, Offset(-2.1f, -3.6f), Offset(-2.1f, 3.6f), 1.45f)
                drawLine(color, Offset(2.1f, -3.6f), Offset(2.1f, 3.6f), 1.45f)
                drawLine(color, Offset(-2.1f, 0f), Offset(2.1f, 0f), 1.45f)
            }
            AirportShape.ULTRALIGHT -> {
                drawLine(color, Offset(-1.5f, -3.6f), Offset(-1.5f, 3.6f), 1.45f)
                drawLine(color, Offset(-1.5f, -2.9f), Offset(2.3f, -2.9f), 1.45f)
                drawLine(color, Offset(-1.5f, 0f), Offset(1.6f, 0f), 1.45f)
            }
            AirportShape.PRIVATE -> drawPath(restricted, color, style = Stroke(1.4f))
            AirportShape.CLOSED -> {
                drawLine(color, Offset(-5.6f, -5.6f), Offset(5.6f, 5.6f), 1.45f)
                drawLine(color, Offset(-5.6f, 5.6f), Offset(5.6f, -5.6f), 1.45f)
            }
            else -> Unit
        }
    }

    private fun DrawScope.ticks(radius: Float, color: Color, width: Float, extra: Float) {
        val end = radius + 2.6f + extra
        drawLine(color, Offset(-end, 0f), Offset(end, 0f), width)
        drawLine(color, Offset(0f, -end), Offset(0f, end), width)
    }

    private fun DrawScope.anchor(color: Color) {
        drawPath(anchor, Color.White, style = Stroke(3.6f, join = StrokeJoin.Round))
        drawCircle(Color.White, 2.7f, Offset(0f, -4f))
        drawPath(anchor, color, style = Stroke(1.8f))
        drawCircle(color, 1.5f, Offset(0f, -4f), style = Stroke(1.65f))
    }

    private val anchor by lazy {
        Path().apply {
            moveTo(0f, -2.6f)
            lineTo(0f, 5f)
            moveTo(-2.5f, -1f)
            lineTo(2.5f, -1f)
            moveTo(-4.8f, 1f)
            lineTo(-4.8f, 3f)
            lineTo(0f, 5f)
            lineTo(4.8f, 3f)
            lineTo(4.8f, 1f)
        }
    }

    private val star by lazy {
        Path().apply {
            moveTo(0f, -3.6f)
            lineTo(.85f, -1.1f)
            lineTo(3.55f, -1.1f)
            lineTo(1.4f, .55f)
            lineTo(2.2f, 3.1f)
            lineTo(0f, 1.55f)
            lineTo(-2.2f, 3.1f)
            lineTo(-1.4f, .55f)
            lineTo(-3.55f, -1.1f)
            lineTo(-.85f, -1.1f)
            close()
        }
    }

    private val restricted by lazy {
        Path().apply {
            moveTo(-1.8f, 3.6f)
            lineTo(-1.8f, -2.9f)
            lineTo(.4f, -2.9f)
            cubicTo(3f, -2.9f, 3f, .35f, .4f, .35f)
            lineTo(-1.8f, .35f)
            moveTo(.3f, .35f)
            lineTo(2.4f, 3.6f)
        }
    }
}

/** Fill each boundary independently so interior rings cannot cut holes in the airport color.
 *  Open gaps and disconnected runway groups retain their original outlines. */
internal fun runwayContours(lines: List<RunwayStroke>): List<Path> {
    // Fewer than three rectangles cannot enclose an area.
    if (lines.size < 3) return emptyList()
    val union = Path()
    for (line in lines) {
        val strip = Path().apply {
            for ([index, point] in line.corners().withIndex()) {
                if (index == 0) moveTo(point.x, point.y) else lineTo(point.x, point.y)
            }
            close()
        }
        if (!union.op(union, strip, PathOperation.Union)) return emptyList()
    }
    val contours = mutableListOf<Path>()
    for (segment in union) {
        val points = segment.points
        when (segment.type) {
            PathSegment.Type.Move -> contours.add(Path().apply { moveTo(points[0], points[1]) })
            PathSegment.Type.Line -> contours.last().lineTo(points[2], points[3])
            PathSegment.Type.Close -> contours.last().close()
            PathSegment.Type.Done -> break
            else -> return emptyList() // Only straight edges are expected.
        }
    }
    return contours
}
