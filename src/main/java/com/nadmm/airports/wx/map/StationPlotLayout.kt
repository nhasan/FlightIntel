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
import kotlin.math.cos
import kotlin.math.sin

internal enum class PlotDetail { SYMBOL, WIND, IDENTIFIED, FULL }

private val expandedLevels = listOf(PlotDetail.FULL, PlotDetail.IDENTIFIED, PlotDetail.WIND)

/** Measured in dp relative to the sky symbol. Reserve the actual side occupied by the wind staff. */
internal class PlotMarker(val plot: StationPlot) {
    private val angle = Math.toRadians((plot.barb?.degrees ?: 0).toDouble())
    private val east = sin(angle).toFloat()
    private val south = -cos(angle).toFloat()
    // Reserve the staff and its feathers on the correct side, not a square around the whole station.
    private fun windBounds(scale: Float): Rect {
        val radius = if (plot.calm || plot.variable) 14f else SKY_OUTER_RADIUS
        if (plot.barb == null) return Rect(Offset.Zero, radius)
        val x = east * STAFF * scale
        val y = south * STAFF * scale
        val featherX = x + (east * 4 - south * 10) * scale
        val featherY = y + (south * 4 + east * 10) * scale
        return Rect(
            minOf(-radius, x - 2, featherX - 2), minOf(-radius, y - 2, featherY - 2),
            maxOf(radius, x + 2, featherX + 2), maxOf(radius, y + 2, featherY + 2),
        )
    }
    private val wind = windBounds(COMPACT_SCALE)
    private val fullWind = windBounds(1f)
    val idY = if (plot.barb != null && south > 0f) -21f else 21f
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

    var center = Offset.Zero
    var detail = PlotDetail.SYMBOL
    var bounds = Rect.Zero

    fun footprint(detail: PlotDetail) = when (detail) {
        PlotDetail.SYMBOL -> Rect(center, SKY_OUTER_RADIUS)
        PlotDetail.WIND -> wind.translate(center)
        PlotDetail.IDENTIFIED -> identified.translate(center)
        PlotDetail.FULL -> full.translate(center)
    }

    companion object {
        const val SKY_RADIUS = 9f
        const val SKY_OUTER_RADIUS = SKY_RADIUS + 1.5f // Include the white halo in collision checks.
        const val STAFF = 32f
        const val COMPACT_SCALE = .77f
    }
}

/** Reserve all visible station locations before expanding any marker into the space between them. */
internal fun layoutPlots(visible: List<PlotMarker>, viewport: Rect, zoom: Double) {
    for (marker in visible) {
        marker.detail = PlotDetail.SYMBOL
        marker.bounds = marker.footprint(PlotDetail.SYMBOL)
    }
    if (zoom < 7) return
    val actions = mapActionBounds(viewport)
    for (marker in visible) {
        for (level in expandedLevels) {
            if (level == PlotDetail.FULL && (zoom < 9.5 || marker.plot.sky == null)) continue
            val rect = marker.footprint(level)
            if (rect.left < viewport.left || rect.right > viewport.right ||
                rect.top < viewport.top || rect.bottom > viewport.bottom || rect.overlaps(actions)) continue
            if (visible.any { other -> other !== marker && rect.overlaps(other.bounds) }) continue
            marker.detail = level
            marker.bounds = rect
            break
        }
    }
}

/** A direct hit on a symbol takes precedence over a nearby label. Repeated taps cycle coincident stations. */
internal fun pickStation(markers: List<PlotMarker>, point: Offset, selected: String?): String? {
    val nearest = markers.minByOrNull { (it.center - point).getDistanceSquared() } ?: return null
    val distance = (nearest.center - point).getDistance()
    if (distance > 12f) {
        markers.firstOrNull { point in it.bounds }?.let { return it.plot.id }
        if (distance > 24f) return null
    }
    val group = markers.filter { (it.center - nearest.center).getDistanceSquared() <= 6f * 6f }
        .sortedWith(compareByDescending<PlotMarker> { it.plot.row.station.isSearchOrigin }.thenBy { it.plot.id })
        .map { it.plot.id }
    return group[(group.indexOf(selected) + 1) % group.size]
}
