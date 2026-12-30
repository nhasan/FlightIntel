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

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import com.nadmm.airports.tfr.TfrList.TfrArea
import com.nadmm.airports.tfr.TfrList.TfrShape
import kotlin.math.max
import kotlin.math.min
import kotlin.math.round

/** Different altitude blocks can share exactly the same outline. */
internal val TfrShape.outlineKey get() = latitudes.asList() to longitudes.asList()

/** Keep a footprint or search ring together across the map's wrap seam. */
internal fun wrappedX(x: Float, anchor: Float, worldWidth: Float) =
    x - round((x - anchor) / worldWidth) * worldWidth

/** A ring segment can cross the whole screen with both endpoints offscreen. */
internal fun Rect.mayShowSegment(a: Offset, b: Offset) =
    max(a.x, b.x) >= left && min(a.x, b.x) <= right &&
        max(a.y, b.y) >= top && min(a.y, b.y) <= bottom

/** Screen coordinates shared by drawing and hit testing. The feed's SHAPE
 * outlines already trace cutouts, including exclusions along the perimeter. */
internal class TfrFootprint(val row: TfrRow, val shape: TfrShape) {
    val x = FloatArray(shape.latitudes.size)
    val y = FloatArray(x.size)
    var left = 0f
        private set
    var right = 0f
        private set
    var top = 0f
        private set
    var bottom = 0f
        private set

    val schedules = row.tfr.schedules(shape)
    val centerX get() = (left + right) / 2
    val centerY get() = (top + bottom) / 2

    fun isVisibleAt(now: Long) = schedules.timingAt(now).status != TfrStatus.EXPIRED

    fun useDot(radius: Float) = max(right - left, bottom - top) < 2 * radius

    fun onDot(px: Float, py: Float, radius: Float): Boolean {
        if (!useDot(radius)) return false
        val dx = px - centerX
        val dy = py - centerY
        return dx * dx + dy * dy <= radius * radius
    }

    /** Keep a small polygon together when its vertices straddle the map's wrap seam. */
    fun updateBounds(worldWidth: Float) {
        left = x.first()
        right = left
        top = y.first()
        bottom = top
        for (i in 1 until x.size) {
            x[i] = wrappedX(x[i], x[0], worldWidth)
            left = min(left, x[i])
            right = max(right, x[i])
            top = min(top, y[i])
            bottom = max(bottom, y[i])
        }
    }

    /** Zero inside or on the boundary. Use even-odd winding just like the drawn path. */
    fun distanceSquared(px: Float, py: Float, tolerance: Float): Float {
        if (px < left - tolerance || px > right + tolerance ||
            py < top - tolerance || py > bottom + tolerance) return Float.POSITIVE_INFINITY
        var inside = false
        var best = Float.POSITIVE_INFINITY
        var j = x.lastIndex
        for (i in x.indices) {
            val dx = x[i] - x[j]
            val dy = y[i] - y[j]
            val vx = px - x[j]
            val vy = py - y[j]
            if ((y[i] > py) != (y[j] > py) && vx < vy * dx / dy) inside = !inside
            val length = dx * dx + dy * dy
            val t = if (length == 0f) 0f else ((vx * dx + vy * dy) / length).coerceIn(0f, 1f)
            val ex = vx - dx * t
            val ey = vy - dy * t
            best = min(best, ex * ex + ey * ey)
            j = i
        }
        return if (inside) 0f else best
    }
}

internal class TfrOutline(val area: TfrFootprint, val status: TfrStatus, val focused: Boolean)

/** Detail maps keep expired blocks and never replace a small outline with a dot. */
internal class TfrDetailOutline(val blocks: List<TfrFootprint>, val surface: Boolean) {
    val footprint get() = blocks.first()

    fun style(statuses: Map<TfrShape, TfrStatus>, focused: TfrArea?) = TfrDetailStyle(
        status = blocks.minOf { statuses.getValue(it.shape) },
        surface = surface,
        selected = focused != null && blocks.any { it.shape.area === focused },
    )
}

internal data class TfrDetailStyle(
    val status: TfrStatus, val surface: Boolean = false, val selected: Boolean = false,
) {
    val fillAlpha get() = (if (selected) 0x70 else 0x40) / 255f
}

/** Paint each boundary once and the enclosed surface boundary last. Keep all links for taps. */
internal fun List<TfrFootprint>.detailOutlines(): List<TfrDetailOutline> {
    val surface = filter { it.shape.minAltitude?.feet == 0 }
        .minByOrNull { TfrMapLabels.area(it.shape) }
        ?.takeIf { inner -> any { TfrMapLabels.encloses(it.shape, inner.shape) } }
    return groupBy { it.shape.outlineKey }.values.map { group ->
        TfrDetailOutline(group, surface in group)
    }.sortedBy { it.surface }
}

/** Draw a shared boundary once, with the current sheet page taking priority over status.
 * Keep the full list of footprints for taps across notices and altitude blocks. */
internal fun List<TfrFootprint>.overviewOutlines(selection: TfrHit?, now: Long): List<TfrOutline> =
    mapNotNull { area ->
        val status = area.schedules.timingAt(now).status
        if (status == TfrStatus.EXPIRED) null
        else TfrOutline(area, status, selection?.shapes?.contains(area.shape) == true)
    }.sortedWith(compareByDescending<TfrOutline> { it.focused }.thenBy { it.status })
        .distinctBy { it.area.shape.outlineKey }
        .asReversed()

/** An overlap can include several areas of one notice. Only the areas under
 * the tap contribute to the sheet's status and countdown. */
internal class TfrHit(val row: TfrRow, val shapes: List<TfrShape>) {
    val schedules = row.tfr.schedules(shapes)
    // Even a tap on every outline can omit a schedule without geometry.
    val isPartial = shapes.size < row.tfr.shapes.size || schedules.size < row.tfr.schedules().size

    fun timingAt(now: Long) = schedules.timingAt(now)
}

/** Detail maps also show expired outlines. A direct hit takes priority over an adjacent outline. */
internal fun List<TfrFootprint>.areasAt(x: Float, y: Float, tolerance: Float): List<TfrArea> {
    var nearest = tolerance * tolerance
    val matches = linkedSetOf<TfrArea>()
    for (footprint in this) {
        val distance = footprint.distanceSquared(x, y, tolerance)
        if (distance > nearest) continue
        if (distance < nearest) matches.clear()
        nearest = distance
        footprint.shape.area?.let(matches::add)
    }
    return matches.toList()
}

/** Collect all overlapping notices, once per notice regardless of altitude blocks.
 * A near miss on a small target must not displace a direct hit. */
internal fun List<TfrFootprint>.matchesAt(
    x: Float, y: Float, tolerance: Float, now: Long, dotRadius: Float = 0f,
): List<TfrHit> {
    val hits = mutableListOf<TfrFootprint>()
    val near = mutableListOf<TfrFootprint>()
    var nearest = tolerance * tolerance
    for (area in this) {
        if (!area.isVisibleAt(now)) continue
        val distance = area.distanceSquared(x, y, tolerance)
        if (distance == 0f || area.onDot(x, y, dotRadius)) {
            hits += area
        } else if (distance <= nearest && min(area.right - area.left, area.bottom - area.top) <= 2 * tolerance) {
            if (distance < nearest) near.clear()
            near += area
            nearest = distance
        }
    }
    return hits.ifEmpty { near }
        .groupBy { it.row.tfr.notamId?.ifBlank { null } ?: it.row.tfr }
        .values.map { group -> TfrHit(group.first().row, group.map { it.shape }) }
        .sortedWith(compareBy<TfrHit> { it.timingAt(now).status }.thenBy { it.timingAt(now).start })
}
