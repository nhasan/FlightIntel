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

package com.nadmm.airports.wx.map

import android.graphics.Canvas
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.CanvasHolder
import androidx.compose.ui.graphics.GraphicsContext
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.roundToIntSize
import com.nadmm.airports.ui.map.FacilityPainter

/** Adapt the already projected, dp-scaled osmdroid overlay to the renderer used by the legend. */
internal class StationPlotPainter(
    private val renderer: StationPlotRenderer,
    private val airportId: String?,
    private val graphics: GraphicsContext,
) : FacilityPainter<PlotMarker> {
    private class RecordedPlot(val detail: PlotDetail, val layer: GraphicsLayer)

    private val recordings = mutableMapOf<PlotMarker, RecordedPlot>()
    private val visibleMarkers = mutableSetOf<PlotMarker>()
    private val holder = CanvasHolder()
    private val scope = CanvasDrawScope()
    private val density = Density(1f)
    private var size = Size.Zero
    private var airportBounds: Rect? = null

    override fun layout(
        visible: List<PlotMarker>, viewport: Rect, zoom: Double, origin: Offset?, selected: String?, card: Rect?,
    ) {
        size = viewport.size
        val airport = origin.takeIf { airportId != null }
        layoutPlots(visible, viewport, zoom, selected != null, card, airport)
        // A new observation creates a new marker. A zoom or nearby plot can change the detail.
        visibleMarkers.clear()
        visibleMarkers.addAll(visible)
        recordings.entries.removeAll { [marker, recorded] ->
            val expired = marker !in visibleMarkers || marker.detail != recorded.detail
            if (expired) graphics.releaseGraphicsLayer(recorded.layer)
            expired
        }
        airportBounds = if (airport != null && airportId != null) {
            airportLabel(airportId, airport, visible, viewport, selected != null, card)
        } else null
    }

    override fun drawOrigin(canvas: Canvas) {
        val id = airportId ?: return
        val box = airportBounds ?: return
        drawOn(canvas) { renderer.drawAirport(this, id, box) }
    }

    override fun draw(canvas: Canvas, marker: PlotMarker, selected: Boolean) = drawOn(canvas) {
        if (selected || !canvas.isHardwareAccelerated) {
            renderer.draw(this, marker, selected)
        } else {
            // The projected position changes on every pan. Record just the plot at a local origin.
            val recorded = recordings.getOrPut(marker) {
                val center = marker.center - marker.bounds.topLeft
                val layer = graphics.createGraphicsLayer()
                layer.record(size = marker.bounds.size.roundToIntSize()) {
                    renderer.draw(this, marker, center = center)
                }
                RecordedPlot(marker.detail, layer)
            }
            translate(marker.bounds.left, marker.bounds.top) { drawLayer(recorded.layer) }
        }
    }

    fun release() {
        for (recorded in recordings.values) graphics.releaseGraphicsLayer(recorded.layer)
        recordings.clear()
        visibleMarkers.clear()
    }

    private inline fun drawOn(canvas: Canvas, block: DrawScope.() -> Unit) {
        holder.drawInto(canvas) {
            scope.draw(density, LayoutDirection.Ltr, this, size, block)
        }
    }
}
