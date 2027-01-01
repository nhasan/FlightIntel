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

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.GraphicsContext
import androidx.compose.ui.graphics.drawscope.DrawScope
import com.nadmm.airports.ui.map.FacilityLayers
import com.nadmm.airports.ui.map.FacilityPainter

/** Adapt the already projected, dp-scaled osmdroid overlay to the renderer used by the legend. */
internal class StationPlotPainter(
    private val renderer: StationPlotRenderer,
    private val airportId: String?,
    graphics: GraphicsContext,
) : FacilityPainter<PlotMarker> {
    private val plots = FacilityLayers(graphics, PlotMarker::detail) { marker, center ->
        renderer.draw(this, marker, center = center)
    }
    private var airportBounds: Rect? = null

    override fun layout(
        visible: List<PlotMarker>, viewport: Rect, zoom: Double, origin: Offset?, selected: String?, card: Rect?,
    ) {
        val airport = origin.takeIf { airportId != null }
        layoutPlots(visible, viewport, zoom, selected != null, card, airport)
        plots.retain(visible)
        airportBounds = if (airport != null && airportId != null) {
            airportLabel(airportId, airport, visible, viewport, selected != null, card)
        } else null
    }

    override fun drawOrigin(scope: DrawScope) {
        val id = airportId ?: return
        val box = airportBounds ?: return
        renderer.drawAirport(scope, id, box)
    }

    override fun draw(
        scope: DrawScope, marker: PlotMarker, selected: Boolean, hardwareAccelerated: Boolean,
    ) {
        if (selected) renderer.draw(scope, marker, selected = true)
        else plots.draw(scope, marker, marker.bounds, marker.center, hardwareAccelerated)
    }

    override fun release() = plots.release()
}
