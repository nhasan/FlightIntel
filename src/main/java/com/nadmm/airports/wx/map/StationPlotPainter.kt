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
import androidx.compose.ui.graphics.Canvas as ComposeCanvas
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import com.nadmm.airports.ui.map.FacilityPainter

/** Adapt the already projected, dp-scaled osmdroid overlay to the renderer used by the legend. */
internal class StationPlotPainter(
    private val renderer: StationPlotRenderer,
    private val airportId: String?,
) : FacilityPainter<PlotMarker> {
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
        airportBounds = if (airport != null && airportId != null) {
            airportLabel(airportId, airport, visible, viewport, selected != null, card)
        } else null
    }

    override fun drawOrigin(canvas: Canvas) {
        val id = airportId ?: return
        val box = airportBounds ?: return
        drawOn(canvas) { renderer.drawAirport(this, id, box) }
    }

    override fun draw(canvas: Canvas, marker: PlotMarker, selected: Boolean) =
        drawOn(canvas) { renderer.draw(this, marker, selected) }

    private inline fun drawOn(canvas: Canvas, block: DrawScope.() -> Unit) {
        scope.draw(density, LayoutDirection.Ltr, ComposeCanvas(canvas), size, block)
    }
}
