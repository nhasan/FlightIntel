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
import androidx.compose.ui.geometry.Size
import com.nadmm.airports.utils.GeoUtils
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.round
import org.osmdroid.util.GeoPoint

internal fun NotamPosition.geoPoint() = GeoPoint(latitude, longitude)

/** Sample each geographic circle once, at the same six-degree bearings used for the original maps. */
private fun NotamShape.Circle.perimeter(): List<GeoPoint> {
    val origin = center.geoPoint()
    val meters = radiusNm * GeoUtils.METERS_PER_NAUTICAL_MILE
    return (0 until 360 step 6).map { bearing ->
        origin.destinationPoint(meters, bearing.toDouble()).apply {
            // A destination east or west of the date line can be outside [-180, 180].
            longitude = (longitude + 180).mod(360.0) - 180
        }
    }
}

/** Keep the exact vertices used for camera fitting. Points are drawn separately above the routes. */
internal class NotamMapGeometry(shapes: List<NotamShape>) {
    val fit: List<GeoPoint>
    val paths: List<NotamMapPath>

    init {
        val bounds = ArrayList<GeoPoint>()
        paths = buildList {
            for (shape in shapes.sortedBy { it is NotamShape.Line }) {
                val vertices = when (shape) {
                    is NotamShape.Circle -> shape.perimeter()
                    is NotamShape.Area -> shape.corners.map { it.geoPoint() }
                    is NotamShape.Line -> shape.points.map { it.geoPoint() }
                    is NotamShape.Point -> {
                        bounds += shape.position.geoPoint()
                        continue
                    }
                }
                bounds += vertices
                val closed = shape !is NotamShape.Line
                val minimum = if (closed) 3 else 2
                if (vertices.size >= minimum) add(NotamMapPath(vertices, closed))
            }
        }
        fit = bounds
    }
}

/** Reuse the same projected vertices and visible world copies for drawing and confirmed taps. */
internal class NotamMapPath(private val vertices: List<GeoPoint>, val closed: Boolean) {
    val x = FloatArray(vertices.size)
    val y = FloatArray(vertices.size)
    private var left = 0f
    private var right = 0f
    private var top = 0f
    private var bottom = 0f
    private var world = 0f
    private var firstCopy = 0
    private var lastCopy = -1

    inline fun project(worldWidth: Float, size: Size, margin: Float, pixel: (GeoPoint) -> Offset) {
        world = worldWidth
        left = Float.POSITIVE_INFINITY
        right = Float.NEGATIVE_INFINITY
        top = Float.POSITIVE_INFINITY
        bottom = Float.NEGATIVE_INFINITY
        for (i in vertices.indices) {
            val point = pixel(vertices[i])
            // osmdroid wraps each vertex independently. Follow the short segment from its predecessor.
            x[i] = if (i == 0) point.x else point.x - round((point.x - x[i - 1]) / world) * world
            y[i] = point.y
            left = minOf(left, x[i])
            right = maxOf(right, x[i])
            top = minOf(top, y[i])
            bottom = maxOf(bottom, y[i])
        }
        // At low zoom the two edges of the map can show parts of the same shape.
        firstCopy = ceil((-margin - right) / world).toInt()
        lastCopy = if (bottom < -margin || top > size.height + margin) firstCopy - 1
        else floor((size.width + margin - left) / world).toInt()
    }

    inline fun forEachVisibleCopy(draw: (Float) -> Unit) {
        for (copy in firstCopy..lastCopy) draw(copy * world)
    }

    fun hit(point: Offset, routeRadius: Float): Boolean {
        val radius = if (closed) 0f else routeRadius
        if (point.y < top - radius || point.y > bottom + radius) return false
        forEachVisibleCopy { shift ->
            val px = point.x - shift
            if (px < left - radius || px > right + radius) return@forEachVisibleCopy
            val match = if (closed) contains(px, point.y) else nearRoute(px, point.y, radius)
            if (match) return true
        }
        return false
    }

    /** Match the even-odd fill. Test the boundary before division can round a point off the edge. */
    private fun contains(px: Float, py: Float): Boolean {
        var inside = false
        var j = x.lastIndex
        for (i in x.indices) {
            val dx = x[i] - x[j]
            val dy = y[i] - y[j]
            val vx = px - x[j]
            val vy = py - y[j]
            if (vx * dy == vy * dx && px in minOf(x[i], x[j])..maxOf(x[i], x[j]) &&
                py in minOf(y[i], y[j])..maxOf(y[i], y[j])) return true
            if ((y[i] > py) != (y[j] > py) && vx < vy * dx / dy) inside = !inside
            j = i
        }
        return inside
    }

    private fun nearRoute(px: Float, py: Float, radius: Float): Boolean {
        for (i in 1 until x.size) {
            val dx = x[i] - x[i - 1]
            val dy = y[i] - y[i - 1]
            val vx = px - x[i - 1]
            val vy = py - y[i - 1]
            val lengthSquared = dx * dx + dy * dy
            val t = if (lengthSquared == 0f) 0f else ((vx * dx + vy * dy) / lengthSquared).coerceIn(0f, 1f)
            val ex = vx - t * dx
            val ey = vy - t * dy
            if (ex * ex + ey * ey <= radius * radius) return true
        }
        return false
    }
}
