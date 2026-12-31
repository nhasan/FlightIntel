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
import com.nadmm.airports.ui.map.FacilityMarker
import com.nadmm.airports.ui.map.MAP_SCALE_CLEARANCE
import com.nadmm.airports.ui.map.mapActionBounds
import com.nadmm.airports.wx.utils.WindBarbGeometry
import kotlin.math.cos
import kotlin.math.sin

internal enum class PlotDetail { SYMBOL, WIND, IDENTIFIED, FULL }

private val expandedLevels = listOf(PlotDetail.FULL, PlotDetail.IDENTIFIED, PlotDetail.WIND)

/** Measured in dp relative to the sky symbol. Reserve the actual side occupied by the wind staff. */
internal class PlotMarker(val plot: StationPlot) : FacilityMarker {
    override val id get() = plot.id
    override val isSearchOrigin get() = plot.row.station.isSearchOrigin

    private val angle = Math.toRadians((plot.barb?.degrees ?: 0).toDouble())
    private val sinAngle = sin(angle).toFloat()
    private val cosAngle = cos(angle).toFloat()

    // Measure the same pennants, feathers and halo that will be drawn. Only the wind scales.
    private val staff = plot.barb?.let { barb ->
        var left = 0f
        var top = 0f
        var right = 0f
        var bottom = 0f
        fun include(point: Offset) {
            val x = cosAngle * point.x - sinAngle * point.y
            val y = sinAngle * point.x + cosAngle * point.y
            left = minOf(left, x)
            top = minOf(top, y)
            right = maxOf(right, x)
            bottom = maxOf(bottom, y)
        }
        WindBarbGeometry.PLOT.trace(barb, line = { start, end ->
            include(start)
            include(end)
        }, pennant = { start, tip, end ->
            include(start)
            include(tip)
            include(end)
        })
        Rect(left, top, right, bottom).inflate(WindBarbGeometry.PLOT_HALO_WIDTH / 2)
    }

    private fun windBounds(scale: Float): Rect {
        val radius = if (plot.calm || plot.variable) 14f else SKY_OUTER_RADIUS
        val bounds = staff ?: return Rect(Offset.Zero, radius)
        return Rect(
            minOf(-radius, bounds.left * scale), minOf(-radius, bounds.top * scale),
            maxOf(radius, bounds.right * scale), maxOf(radius, bounds.bottom * scale),
        )
    }

    private val wind = windBounds(COMPACT_SCALE)
    private val fullWind = windBounds(1f)
    val idY = if (plot.barb != null && cosAngle < 0f) -21f else 21f
    private val idWidth = plot.id.length * 8f + 4f
    private val identified = Rect(
        minOf(-idWidth / 2, wind.left), minOf(wind.top, idY - 9),
        maxOf(idWidth / 2, wind.right), maxOf(wind.bottom, idY + 9),
    )
    val left = minOf(-16f, fullWind.left - 3)
    val right = maxOf(16f, fullWind.right + 3)
    private val full = Rect(
        left - maxOf(26f, (plot.visibility?.length ?: 0) * 8f + if (plot.weather != null) 20f else 0f),
        minOf(fullWind.top, -28f), right + maxOf(idWidth, 28f),
        maxOf(fullWind.bottom, if (plot.variable || plot.gust != null) 43f else 28f),
    )

    override var center = Offset.Zero
    var detail = PlotDetail.SYMBOL
    override var bounds = Rect.Zero

    fun footprint(detail: PlotDetail) = when (detail) {
        PlotDetail.SYMBOL -> Rect(center, SKY_OUTER_RADIUS)
        PlotDetail.WIND -> wind.translate(center)
        PlotDetail.IDENTIFIED -> identified.translate(center)
        PlotDetail.FULL -> full.translate(center)
    }

    companion object {
        const val SKY_RADIUS = 9f
        const val SKY_OUTER_RADIUS = SKY_RADIUS + 1.5f // Include the white halo in collision checks.
        const val COMPACT_SCALE = .77f
    }
}

/** Reserve all visible station locations before expanding any marker into the space between them. */
internal fun layoutPlots(
    visible: List<PlotMarker>, viewport: Rect, zoom: Double, popup: Boolean = false, card: Rect? = null,
    airport: Offset? = null,
) {
    for (marker in visible) {
        marker.detail = PlotDetail.SYMBOL
        marker.bounds = marker.footprint(PlotDetail.SYMBOL)
    }
    if (zoom < 7) return
    val actions = mapActionBounds(viewport, popup)
    val panel = card?.inflate(4f)
    val dot = airport?.let { Rect(it, 8f) }
    for (marker in visible) {
        for (level in expandedLevels) {
            if (level == PlotDetail.FULL && (zoom < 9.5 || marker.plot.sky == null)) continue
            val rect = marker.footprint(level)
            if (rect.left < viewport.left || rect.right > viewport.right ||
                rect.top < viewport.top || rect.bottom > viewport.bottom - MAP_SCALE_CLEARANCE ||
                rect.overlaps(actions) || panel?.overlaps(rect) == true) continue
            if (visible.any { other -> other !== marker && rect.overlaps(other.bounds) }) continue
            if (dot != null && !marker.bounds.overlaps(dot) && rect.overlaps(dot)) continue
            marker.detail = level
            marker.bounds = rect
            break
        }
    }
}

/** An on-field plot can cover the origin dot. Keep its full-size sky symbol and use its
 * identifier when already visible. Otherwise place the airport ID in a clear neighboring slot. */
internal fun airportLabel(
    id: String, center: Offset, visible: List<PlotMarker>, viewport: Rect, popup: Boolean, card: Rect?,
): Rect? {
    if (center !in viewport) return null
    if (visible.any { it.id == id && it.detail >= PlotDetail.IDENTIFIED &&
            (it.center - center).getDistanceSquared() < 24f * 24f }) return null
    val width = id.length * 8f + 10f
    val actions = mapActionBounds(viewport, popup)
    val panel = card?.inflate(4f)
    fun place(dx: Float, dy: Float): Rect? {
        val x = center.x + dx
        val y = center.y + dy
        val box = Rect(x - width / 2, y - 10f, x + width / 2, y + 10f)
        if (box.left < viewport.left || box.right > viewport.right || box.top < viewport.top ||
            box.bottom > viewport.bottom - MAP_SCALE_CLEARANCE || box.overlaps(actions) || panel?.overlaps(box) == true) return null
        val clearance = box.inflate(if (popup) 6f else 3f)
        return box.takeUnless { visible.any { clearance.overlaps(it.bounds) } }
    }
    val side = width / 2 + 18f
    return place(0f, 28f) ?: place(0f, -28f) ?: place(side, 0f) ?: place(-side, 0f)
}
