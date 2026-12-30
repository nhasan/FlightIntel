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
import androidx.compose.ui.graphics.GraphicsContext
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.unit.roundToIntSize

/** Cache drawing commands in local coordinates. Projection and hit bounds still change every frame. */
internal class FacilityLayers<M : FacilityMarker, D : Any>(
    private val graphics: GraphicsContext,
    private val detail: (M) -> D?,
    private val render: DrawScope.(M, Offset) -> Unit,
) {
    private class Recording<D>(val detail: D, val layer: GraphicsLayer)

    private val recordings = mutableMapOf<M, Recording<D>>()
    private val visibleMarkers = mutableSetOf<M>()

    /** New rows create new markers. A null detail means this part of the marker is hidden. */
    fun retain(visible: List<M>) {
        visibleMarkers.clear()
        visibleMarkers.addAll(visible)
        recordings.entries.removeAll { [marker, recorded] ->
            val expired = marker !in visibleMarkers || detail(marker) != recorded.detail
            if (expired) graphics.releaseGraphicsLayer(recorded.layer)
            expired
        }
    }

    fun draw(scope: DrawScope, marker: M, bounds: Rect, center: Offset, hardwareAccelerated: Boolean) {
        val current = detail(marker) ?: return
        if (!hardwareAccelerated) return scope.render(marker, center)
        val recorded = recordings.getOrPut(marker) {
            val local = center - bounds.topLeft
            val layer = graphics.createGraphicsLayer()
            with(scope) { layer.record(size = bounds.size.roundToIntSize()) { render(marker, local) } }
            Recording(current, layer)
        }
        scope.translate(bounds.left, bounds.top) { drawLayer(recorded.layer) }
    }

    fun release() {
        for (recorded in recordings.values) graphics.releaseGraphicsLayer(recorded.layer)
        recordings.clear()
        visibleMarkers.clear()
    }
}
