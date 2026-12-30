/*
 * FlightIntel for Pilots
 *
 * Copyright 2012-2026 Nadeem Hasan <nhasan@nadmm.com>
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
import android.view.MotionEvent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.CanvasHolder
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import com.nadmm.airports.ui.map.actionBounds
import com.nadmm.airports.utils.OsmMaps
import org.osmdroid.events.MapListener
import org.osmdroid.events.ScrollEvent
import org.osmdroid.events.ZoomEvent
import org.osmdroid.util.GeoPoint
import org.osmdroid.util.constants.GeoConstants
import org.osmdroid.views.MapView
import org.osmdroid.views.Projection
import org.osmdroid.views.overlay.Overlay

/** The browsing layer draws all notices, then handles a tap across all of them.
 * Independent polygon click listeners would consume the first overlapping hit. */
internal class TfrOverviewOverlay(
    private val map: MapView,
    rows: List<TfrRow>,
    private val center: GeoPoint?,
    private val state: TfrMapState,
    private val symbols: TfrOverviewRenderer,
) : Overlay(), MapListener {
    private val density = map.resources.displayMetrics.density
    private val canvasDensity = Density(density, map.resources.configuration.fontScale)
    private val holder = CanvasHolder()
    private val scope = CanvasDrawScope()
    private val areas = rows.flatMap { row -> row.shapes.map { TfrFootprint(row, it) } }
    private val ring = center?.tfrRadiusRing().orEmpty()
    private val ringPath = Path()

    private var selected: TfrHit? = null
    private var now: Long = 0
    private var outlines = emptyList<TfrOutline>()

    fun update(selection: TfrHit?, time: Long) {
        if (time == now && selected == selection) return
        selected = selection
        now = time
        outlines = areas.overviewOutlines(selection, now)
        map.invalidate()
    }

    /** Fit the same unexpired, deduplicated outlines the pilot sees. */
    fun visiblePoints(): List<GeoPoint> = buildList {
        addAll(ring)
        for (outline in outlines) {
            val shape = outline.area.shape
            for (i in shape.latitudes.indices) add(GeoPoint(shape.latitudes[i], shape.longitudes[i]))
        }
    }

    override fun draw(canvas: Canvas, projection: Projection) {
        val size = Size(map.width.toFloat(), map.height.toFloat())
        holder.drawInto(canvas) {
            scope.draw(canvasDensity, LayoutDirection.Ltr, this, size) {
                drawOverview(this, projection)
            }
        }
    }

    private fun drawOverview(scope: DrawScope, projection: Projection) {
        val airport = center?.let { projection.project(it) }
        if (airport != null) {
            projectRing(projection, airport.x)
            symbols.drawRing(scope, ringPath)
        }
        for (outline in outlines) {
            val area = outline.area
            area.project(projection)
            if (area.right < 0 || area.left > projection.width ||
                area.bottom < 0 || area.top > projection.height) continue
            symbols.drawArea(scope, outline)
        }
        if (airport != null) {
            symbols.drawAirport(scope, airport, OsmMaps.safeArea(map), map.actionBounds())
        }
    }

    private fun Projection.project(point: GeoPoint) = Offset(
        getLongPixelXFromLongitude(point.longitude, true).toFloat(),
        getLongPixelYFromLatitude(point.latitude, false).toFloat(),
    )

    private fun projectRing(projection: Projection, anchor: Float) {
        val world = projection.worldMapSize.toFloat()
        // At high zoom the dash effect can otherwise process millions of offscreen pixels.
        val pad = 2 * density
        val viewport = Rect(-pad, -pad, projection.width + pad, projection.height + pad)
        var previous = Offset.Zero
        ringPath.rewind()
        for (i in ring.indices) {
            val point = projection.project(ring[i])
            val current = Offset(wrappedX(point.x, anchor, world), point.y)
            if (i == 0 || !viewport.mayShowSegment(previous, current)) {
                ringPath.moveTo(current.x, current.y)
            } else {
                ringPath.lineTo(current.x, current.y)
            }
            previous = current
        }
    }

    override fun onSingleTapConfirmed(e: MotionEvent, mapView: MapView): Boolean {
        val projection = mapView.projection
        for (area in areas) area.project(projection)
        val matches = areas.matchesAt(e.x, e.y, 12 * density, now, symbols.dotRadius)
        state.pick = matches.takeIf { it.isNotEmpty() }?.let(::TfrPick)
        return true
    }

    override fun onScroll(event: ScrollEvent?) = moved()
    override fun onZoom(event: ZoomEvent?) = moved()

    private fun moved(): Boolean {
        state.pick = null
        state.camera = TfrCamera(GeoPoint(map.mapCenter), map.zoomLevelDouble)
        return false
    }
}

/** Draw and fit the nearby map with the same geodesic samples. */
internal fun GeoPoint.tfrRadiusRing(): List<GeoPoint> {
    val radius = TFR_RADIUS_NM / EARTH_RADIUS_NM * GeoConstants.RADIUS_EARTH_METERS
    return (0..360 step 3).map { bearing ->
        destinationPoint(radius, bearing.toDouble()).apply {
            // destinationPoint can return longitudes beyond the date line.
            longitude = (longitude + 180).mod(360.0) - 180
        }
    }
}

internal fun TfrFootprint.project(projection: Projection) {
    for (i in x.indices) {
        x[i] = projection.getLongPixelXFromLongitude(shape.longitudes[i], true).toFloat()
        y[i] = projection.getLongPixelYFromLatitude(shape.latitudes[i], false).toFloat()
    }
    updateBounds(projection.worldMapSize.toFloat())
}
