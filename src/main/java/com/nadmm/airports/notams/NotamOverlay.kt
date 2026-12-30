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

import android.graphics.Canvas
import android.location.Location
import android.view.MotionEvent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.CanvasHolder
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import com.nadmm.airports.ui.map.actionBounds
import com.nadmm.airports.utils.GeoUtils
import com.nadmm.airports.utils.OsmMaps
import org.osmdroid.views.MapView
import org.osmdroid.views.Projection
import org.osmdroid.views.overlay.Overlay

/** One drawing pass in osmdroid's projected pixels, from the connector up to the labels. */
internal class NotamOverlay(
    private val map: MapView, item: NotamItem, private val symbols: NotamSymbolRenderer,
    private val labels: NotamLabelRenderer, private val showNotice: () -> Unit,
) : Overlay() {
    private class Point(val position: NotamPosition, val target: NotamSymbolTarget)
    private class Reference(val position: NotamPosition, val label: NotamLabel) {
        var center = Offset.Zero
    }
    private class Distance(val measure: NotamDistance, val label: NotamLabel)

    val geometry = NotamMapGeometry(item.shapes)
    private val density = map.resources.displayMetrics.density
    private val canvasDensity = Density(density, map.resources.configuration.fontScale)
    private val holder = CanvasHolder()
    private val scope = CanvasDrawScope()
    private val layout = NotamMapLayout(density)
    private val points = item.shapes.filterIsInstance<NotamShape.Point>().map {
        Point(it.position, NotamSymbolTarget(density, showNotice))
    }
    private val obstacle = item.mapObstacle()
    private val mark = obstacle?.let { symbols.obstacle(it.tall) }
    private val height = obstacle?.label?.let(labels::height)
    private var references = emptyList<Reference>()
    private var distance: Distance? = null

    fun setReferences(resolved: NotamMapReferences) {
        references = resolved.points.map { Reference(it.position, labels.name(it.name)) }
        distance = resolved.distance?.let { measure ->
            val location = Location("").apply {
                latitude = measure.from.latitude
                longitude = measure.from.longitude
            }
            val text = measure.label(GeoUtils.getMagneticDeclination(location).toDouble())
            Distance(measure, labels.distance(text))
        }
    }

    private fun Projection.project(position: NotamPosition) = project(position.latitude, position.longitude)

    private fun Projection.project(latitude: Double, longitude: Double) = Offset(
        getLongPixelXFromLongitude(longitude, false).toFloat(),
        getLongPixelYFromLatitude(latitude, false).toFloat(),
    )

    private inline fun drawInPixels(canvas: Canvas, block: DrawScope.() -> Unit) {
        val size = Size(map.width.toFloat(), map.height.toFloat())
        holder.drawInto(canvas) {
            scope.draw(canvasDensity, LayoutDirection.Ltr, this, size, block)
        }
    }

    override fun draw(canvas: Canvas, projection: Projection) {
        layout.reset(OsmMaps.safeArea(map), map.actionBounds())
        // Give both blue dots priority over the height, then place names and finally the distance.
        for (reference in references) {
            reference.center = projection.project(reference.position)
            layout.reservePoint(reference.center)
        }
        drawInPixels(canvas) {
            val world = projection.worldMapSize.toFloat()
            distance?.measure?.let { measure ->
                notamConnector(projection.project(measure.from), projection.project(measure.to), world) { start, end ->
                    symbols.drawConnector(this, start, end)
                }
            }
            for (shape in geometry.paths) {
                shape.project(world, size, 2 * density) { projection.project(it.latitude, it.longitude) }
                symbols.drawShape(this, shape)
            }
            for (point in points) drawPoint(projection.project(point.position), point.target)
            for (reference in references) {
                symbols.drawPoint(this, reference.center, symbols.reference)
                layout.reference(reference.center, reference.label.size)?.let { reference.label.draw(this, it) }
            }
            distance?.let { offset ->
                val center = projection.project(offset.measure.midpoint)
                layout.reference(center, offset.label.size, centered = true)?.let { offset.label.draw(this, it) }
            }
        }
    }

    private fun DrawScope.drawPoint(base: Offset, target: NotamSymbolTarget) {
        if (mark == null) {
            symbols.drawPoint(this, base, symbols.notice)
            layout.reservePoint(base)
            target.place(base.x, base.y)
        } else {
            symbols.drawObstacle(this, base, mark)
            val bounds = layout.obstacle(base, mark, height?.size)
            if (bounds != null) height?.draw(this, bounds)
            target.place(base.x, base.y - mark.height / 2, bounds)
        }
    }

    override fun onSingleTapConfirmed(e: MotionEvent, mapView: MapView): Boolean {
        val point = Offset(e.x, e.y)
        if (!layout.acceptsTap(point)) return false
        if (points.any { it.target.tap(point.x, point.y) }) return true
        if (geometry.paths.none { it.hit(point, NOTAM_TAP_RADIUS_DP * density) }) return false
        showNotice()
        return true
    }
}
