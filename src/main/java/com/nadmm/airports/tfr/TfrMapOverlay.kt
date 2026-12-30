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

import android.graphics.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.CanvasHolder
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import com.nadmm.airports.R
import org.osmdroid.views.MapView
import org.osmdroid.views.Projection
import org.osmdroid.views.overlay.Overlay

@Composable
internal fun rememberTfrColors(): Map<TfrStatus, Color> {
    val active = colorResource(R.color.red_700)
    val upcoming = colorResource(R.color.tfr_upcoming)
    val check = colorResource(R.color.tfr_check_schedule)
    return remember(active, upcoming, check) {
        mapOf(
            TfrStatus.ACTIVE to active,
            TfrStatus.UPCOMING to upcoming,
            TfrStatus.CHECK to check,
            TfrStatus.EXPIRED to Color.Gray,
        )
    }
}

/** One Compose drawing scope per map, in the same projected pixels used for taps. */
internal abstract class TfrMapOverlay(protected val map: MapView) : Overlay() {
    protected val density = map.resources.displayMetrics.density
    private val canvasDensity = Density(density, map.resources.configuration.fontScale)
    private val holder = CanvasHolder()
    private val scope = CanvasDrawScope()

    final override fun draw(canvas: Canvas, projection: Projection) {
        val size = Size(map.width.toFloat(), map.height.toFloat())
        holder.drawInto(canvas) {
            scope.draw(canvasDensity, LayoutDirection.Ltr, this, size) {
                drawMap(this, projection)
            }
        }
    }

    protected abstract fun drawMap(scope: DrawScope, projection: Projection)
}

internal fun Projection.project(latitude: Double, longitude: Double) = Offset(
    getLongPixelXFromLongitude(longitude, true).toFloat(),
    getLongPixelYFromLatitude(latitude, false).toFloat(),
)

internal fun TfrFootprint.project(projection: Projection) {
    for (i in x.indices) {
        val point = projection.project(shape.latitudes[i], shape.longitudes[i])
        x[i] = point.x
        y[i] = point.y
    }
    updateBounds(projection.worldMapSize.toFloat())
}

/** The feed traces exclusions in the same path. Rewinding can reset the fill rule. */
internal fun Path.trace(area: TfrFootprint) {
    rewind()
    fillType = PathFillType.EvenOdd
    moveTo(area.x[0], area.y[0])
    for (i in 1 until area.x.size) lineTo(area.x[i], area.y[i])
    close()
}
