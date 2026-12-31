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

import android.graphics.Canvas
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.CanvasHolder
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.unit.LayoutDirection
import com.nadmm.airports.utils.OsmMaps
import org.osmdroid.util.GeoPoint
import org.osmdroid.views.MapView
import org.osmdroid.views.Projection
import org.osmdroid.views.overlay.Overlay

/** The final, passive overlay. Measure the ground distance at the two visible end ticks. */
internal class MapScaleOverlay(private val map: MapView) : Overlay() {
    private val holder = CanvasHolder()
    private val scope = CanvasDrawScope()
    private val start = GeoPoint(0.0, 0.0)
    private val end = GeoPoint(0.0, 0.0)
    var renderer: MapScaleRenderer? = null

    override fun draw(canvas: Canvas, projection: Projection) {
        val scale = renderer ?: return
        val safe = OsmMaps.safeArea(map)
        if (safe.isEmpty) return
        val notice = map.tileProvider.tileSource.copyrightNotice.orEmpty()
        val size = Size(map.width.toFloat(), map.height.toFloat())
        projection.save(canvas, false, true)
        try {
            holder.drawInto(canvas) {
                scope.draw(scale.density, LayoutDirection.Ltr, this, size) {
                    scale.draw(this, safe, notice) { bar ->
                        projection.fromPixels(bar.left, bar.bottom, start)
                        projection.fromPixels(bar.right, bar.bottom, end)
                        start.distanceToAsDouble(end)
                    }
                }
            }
        } finally {
            projection.restore(canvas, true)
        }
    }
}
