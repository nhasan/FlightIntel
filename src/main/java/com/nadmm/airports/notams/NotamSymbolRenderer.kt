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

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import com.nadmm.airports.ui.map.DashedLineColor
import com.nadmm.airports.ui.map.ENLARGED_OBSTACLE_SCALE
import com.nadmm.airports.ui.map.ObstacleMark

/** The map and its legend use the same symbols, line styles and colors in projected pixels. */
internal class NotamSymbolRenderer(density: Float, val notice: Color, val reference: Color) {
    private val areaFill = notice.copy(alpha = 0x40 / 255f)
    private val areaOutline = Stroke(2f * density)
    private val route = Stroke(4f * density)
    private val exampleRadius = 10f * density
    private val radius = 6f * density
    private val ring = Stroke(2f * density)
    private val dash = PathEffect.dashPathEffect(floatArrayOf(8f * density, 6f * density))
    private val connectorWidth = 2f * density

    private val short = ObstacleMark(false, density, ENLARGED_OBSTACLE_SCALE)
    private val tall = ObstacleMark(true, density, ENLARGED_OBSTACLE_SCALE)
    private val path = Path()
    private val line = Stroke(3f * density, cap = StrokeCap.Round, join = StrokeJoin.Round)
    private val halo = Stroke(6f * density, cap = StrokeCap.Round, join = StrokeJoin.Round)
    private val baseRadius = 3f * density
    private val baseHalo = 4.5f * density

    fun obstacle(isTall: Boolean) = if (isTall) tall else short

    fun drawShape(scope: DrawScope, shape: NotamMapPath) {
        shape.forEachVisibleCopy { shift ->
            path.rewind()
            path.moveTo(shape.x[0] + shift, shape.y[0])
            for (i in 1 until shape.x.size) path.lineTo(shape.x[i] + shift, shape.y[i])
            if (shape.closed) {
                path.close()
                drawArea(scope)
            } else {
                drawRoute(scope)
            }
        }
    }

    fun drawAreaExample(scope: DrawScope) {
        path.rewind()
        path.addOval(Rect(scope.center, exampleRadius))
        drawArea(scope)
    }

    fun drawRouteExample(scope: DrawScope) {
        path.rewind()
        path.moveTo(0f, scope.size.height * .8f)
        path.lineTo(scope.size.width, scope.size.height * .2f)
        drawRoute(scope)
    }

    private fun drawArea(scope: DrawScope) {
        path.fillType = PathFillType.EvenOdd
        scope.drawPath(path, areaFill)
        scope.drawPath(path, notice, style = areaOutline)
    }

    private fun drawRoute(scope: DrawScope) {
        scope.drawPath(path, notice, style = route)
    }

    fun drawPoint(scope: DrawScope, point: Offset, color: Color) {
        scope.drawCircle(color, radius, point)
        scope.drawCircle(Color.White, radius, point, style = ring)
    }

    /** A NOTAM can report failed lights. Never imply working lights by adding rays. */
    fun drawObstacle(scope: DrawScope, base: Offset, mark: ObstacleMark) {
        path.rewind()
        mark.addTo(path, base.x, base.y)
        scope.drawPath(path, Color.White, style = halo)
        scope.drawPath(path, notice, style = line)
        scope.drawCircle(Color.White, baseHalo, base)
        scope.drawCircle(notice, baseRadius, base)
    }

    fun drawConnector(scope: DrawScope, from: Offset, to: Offset) {
        scope.drawLine(DashedLineColor, from, to, connectorWidth, pathEffect = dash)
    }

    fun drawObstacleExample(scope: DrawScope) = with(scope) {
        // Center the complete mark, including the round tip and the white outline around the base.
        val height = short.height + halo.width / 2 + baseHalo
        val base = center.copy(y = center.y + height / 2 - baseHalo)
        scale(size.height / height) { drawObstacle(this, base, short) }
    }
}
