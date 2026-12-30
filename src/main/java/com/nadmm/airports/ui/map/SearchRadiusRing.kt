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

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import com.nadmm.airports.utils.GeoUtils
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.round
import org.osmdroid.util.GeoPoint
import org.osmdroid.views.Projection

/** The query origin and the perimeter used for both fitting and drawing change together. */
internal class FacilitySearchArea(val origin: MapOrigin) {
    val center = GeoPoint(origin.latitude, origin.longitude)
    val ring = center.searchRadiusPoints(origin.radiusNm * GeoUtils.METERS_PER_NAUTICAL_MILE.toDouble())
}

/** Keep the caller's distance conversion. The TFR search uses its own spherical earth radius. */
internal fun GeoPoint.searchRadiusPoints(meters: Double): List<GeoPoint> =
    (0..360 step 3).map { bearing ->
        destinationPoint(meters, bearing.toDouble()).apply {
            // destinationPoint can return longitudes beyond the date line.
            longitude = (longitude + 180).mod(360.0) - 180
        }
    }

/** Keep a footprint or search ring together across the map's wrap seam. */
internal fun wrappedX(x: Float, anchor: Float, worldWidth: Float) =
    x - round((x - anchor) / worldWidth) * worldWidth

/** A ring segment can cross the whole screen with both endpoints offscreen. */
internal fun Rect.mayShowSegment(a: Offset, b: Offset) =
    max(a.x, b.x) >= left && min(a.x, b.x) <= right &&
        max(a.y, b.y) >= top && min(a.y, b.y) <= bottom

/** Skip offscreen arcs before applying the dash effect, which can span millions of pixels at high zoom. */
internal inline fun traceSearchRadius(
    points: List<GeoPoint>, anchor: Float, world: Float, viewport: Rect,
    project: (GeoPoint) -> Offset, draw: (point: Offset, connected: Boolean) -> Unit,
) {
    // At minimum zoom the same ring can be visible at both edges of a wide map.
    val first = ceil((viewport.left - anchor) / world - .5f).toInt()
    val last = floor((viewport.right - anchor) / world + .5f).toInt()
    for (copy in first..last) {
        val shift = copy * world
        var previous = Offset.Zero
        var drawing = false
        for (i in points.indices) {
            val point = project(points[i])
            val current = Offset(wrappedX(point.x, anchor, world) + shift, point.y)
            val visible = i > 0 && viewport.mayShowSegment(previous, current)
            if (visible) {
                if (!drawing) draw(previous, false)
                draw(current, true)
            }
            drawing = visible
            previous = current
        }
    }
}

/** Facility maps draw in dp and TFRs in projected pixels. Both use the same stroke as their legend. */
internal class SearchRadiusRenderer(private val color: Color, private val unitsPerDp: Float) {
    private val path = Path()
    private val dashed = Stroke(
        2 * unitsPerDp, pathEffect = PathEffect.dashPathEffect(floatArrayOf(7 * unitsPerDp, 5 * unitsPerDp)),
    )

    fun draw(
        scope: DrawScope, projection: Projection, points: List<GeoPoint>, centerX: Float, pixelsPerUnit: Float = 1f,
    ) {
        val pad = dashed.width
        val viewport = Rect(-pad, -pad, projection.width / pixelsPerUnit + pad, projection.height / pixelsPerUnit + pad)
        val world = projection.worldMapSize.toFloat() / pixelsPerUnit
        path.rewind()
        traceSearchRadius(points, centerX, world, viewport, project = {
            Offset(
                projection.getLongPixelXFromLongitude(it.longitude, true) / pixelsPerUnit,
                projection.getLongPixelYFromLatitude(it.latitude, false) / pixelsPerUnit,
            )
        }) { point, connected ->
            if (connected) path.lineTo(point.x, point.y) else path.moveTo(point.x, point.y)
        }
        if (!path.isEmpty) scope.drawPath(path, color, style = dashed)
    }

    fun drawExample(scope: DrawScope) {
        path.rewind()
        path.addOval(Rect(scope.center, 10 * unitsPerDp))
        // The legend has a regular Compose density, even when the map uses a dp-scaled canvas.
        scope.scale(scope.density / unitsPerDp) { drawPath(path, color, style = dashed) }
    }
}
