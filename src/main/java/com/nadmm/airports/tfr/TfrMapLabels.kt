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
package com.nadmm.airports.tfr

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import com.nadmm.airports.tfr.TfrList.Altitude
import com.nadmm.airports.tfr.TfrList.AltitudeType
import com.nadmm.airports.tfr.TfrList.TfrArea
import com.nadmm.airports.tfr.TfrList.TfrShape
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/** The leader and the space reserved for it both end at the nearest label edge. */
internal fun Rect.leaderEnd(anchor: Offset): Offset =
    Offset(anchor.x.coerceIn(left, right), anchor.y.coerceIn(top, bottom))

/** Decides where to label the areas of a TFR on a map, and what to write. */
object TfrMapLabels {
    /**
     * A label position. [shapes] are the areas it describes: more than one when
     * areas share an outline and differ only in altitude.
     */
    class Label(val latitude: Double, val longitude: Double, val shapes: List<TfrShape>) {
        /** Stack shared outlines highest first. Even identical limits can have different area times. */
        internal fun sections(
            statuses: Map<TfrShape, TfrStatus>,
            focused: TfrArea? = null,
            times: (TfrShape) -> List<String>,
        ): List<Section> {
            val mixed = shapes.map { statuses.getValue(it) }.distinct().size > 1
            return shapes.sortedWith(compareByDescending<TfrShape> {
                it.maxAltitude?.feet ?: it.minAltitude?.feet ?: 0
            }.thenBy { it.activeTime ?: 0L })
                .groupBy { Triple(it.area, formatAltitudeRange(it), statuses.getValue(it)) }
                .map { [key, group] ->
                    val [area, altitude, status] = key
                    val limits = if (mixed || status == TfrStatus.EXPIRED) {
                        listOfNotNull(status.label, altitude).joinToString(" · ")
                    } else altitude
                    Section(area?.label, listOfNotNull(limits) + group.flatMap(times).distinct(),
                        focused != null && area === focused)
                }
        }
    }

    internal data class Section(val name: String?, val lines: List<String>, val selected: Boolean = false)

    /** Reserve the route to the closest edge of the label, including the line's halo. */
    internal fun leaderBounds(anchor: Offset, label: Rect, gap: Float): Rect {
        val [x, y] = label.leaderEnd(anchor)
        return Rect(min(x, anchor.x), min(y, anchor.y), max(x, anchor.x), max(y, anchor.y)).inflate(gap)
    }

    /**
     * A short map can put several anchors inside the first label. Keep the whole
     * cluster clear by placing two columns outside it, in the anchors' vertical
     * order. Return null when the usual placement is preferable or space runs out.
     */
    internal fun sideLabels(
        desired: List<Rect>, title: Rect?, available: Rect, gap: Float, buttons: Rect? = null,
    ): List<Rect>? {
        if (desired.size < 2 || desired.any { it.center !in available }) return null
        val crowded = desired.indices.any { i ->
            (0 until i).any { j -> desired[i].overlaps(desired[j]) }
        }
        if (!crowded) return null

        val order = desired.indices.sortedBy { desired[it].center.x }
        val split = (order.size + 1) / 2
        val result = desired.toMutableList()
        fun column(indices: List<Int>, preferred: Float, left: Boolean): Boolean {
            val rows = indices.sortedBy { desired[it].center.y }
            val width = rows.maxOf { desired[it].width }
            val height = rows.fold(-gap) { sum, i -> sum + desired[i].height + gap }
            // If a stack cannot fit below the title or above the controls, move it
            // inward just enough to sit beside them. Keep the other column's anchors clear.
            val edge = when {
                left && title != null && preferred > title.left && title.bottom + height > available.bottom ->
                    max(preferred, title.right + width)
                !left && buttons != null && preferred < buttons.right && buttons.top - gap - height < available.top ->
                    min(preferred, buttons.left - width)
                else -> preferred
            }
            if (left && edge > desired[order[split]].center.x) return false
            if (!left && edge < desired[order[split - 1]].center.x) return false
            if (!left && edge < result[order.first()].right + gap) return false
            val start = if (left) edge - width else edge
            if (start < available.left || start + width > available.right) return false
            val top = if (title != null && start < title.right && start + width > title.left) {
                max(available.top, title.bottom)
            } else available.top
            val bottom = if (buttons != null && start < buttons.right && start + width > buttons.left) {
                min(available.bottom, buttons.top - gap)
            } else available.bottom
            val lastTop = bottom - height
            if (lastTop < top) return false
            val center = (desired[rows.first()].center.y + desired[rows.last()].center.y) / 2
            var y = (center - height / 2).coerceIn(top, lastTop)
            for (i in rows) {
                val label = desired[i]
                val x = if (left) edge - label.width else edge
                val box = Rect(x, y, x + label.width, y + label.height)
                if (buttons != null && buttons.overlaps(leaderBounds(label.center, box, gap))) return false
                result[i] = box
                y = box.bottom + gap
            }
            return true
        }
        if (!column(order.take(split), desired[order.first()].center.x - gap, true)) return null
        if (!column(order.drop(split), desired[order.last()].center.x + gap, false)) return null
        return result
    }

    /** Keep the space for a long schedule before filling a short map with smaller labels. */
    internal fun layout(
        desired: List<Rect>, viewport: Rect, available: Rect, title: Rect?, buttons: Rect,
        gap: Float, columnGap: Float,
    ): List<Rect> {
        if (viewport.width > viewport.height) {
            sideLabels(desired, title, available, columnGap, buttons)?.let { return it }
        }
        val occupied = mutableListOf(buttons)
        title?.let(occupied::add)
        val result = desired.toMutableList()
        val order = if (desired.any { it.height > available.height / 2 }) {
            desired.indices.sortedByDescending { desired[it].height }
        } else desired.indices
        for (index in order) {
            val anchor = desired[index].center
            if (anchor !in viewport) continue
            val box = placeLabel(desired[index], occupied, available, gap, viewport)
            result[index] = box
            occupied.add(box.inflate(gap))
            if (anchor !in box) occupied.add(leaderBounds(anchor, box, gap))
        }
        return result
    }

    /** In screen pixels, try the gaps between earlier labels before moving past a whole stack. */
    internal fun placeLabel(
        desired: Rect, occupied: List<Rect>, available: Rect, gap: Float, viewport: Rect = available,
    ): Rect {
        val anchor = desired.center
        // A visible point can be inside the margin reserved for the scale or attribution.
        if (anchor !in viewport) return desired
        val home = if (available.width >= desired.width && available.height >= desired.height) {
            val x = desired.left.coerceIn(available.left, available.right - desired.width)
            val y = desired.top.coerceIn(available.top, available.bottom - desired.height)
            Rect(x, y, x + desired.width, y + desired.height)
        } else desired
        if (occupied.none { it.overlaps(home) }) return home
        var best = home
        var bestRank = Int.MAX_VALUE
        var bestDistance = Float.POSITIVE_INFINITY

        fun consider(x: Float, y: Float) {
            val box = Rect(x, y, x + desired.width, y + desired.height)
            if (occupied.any { it.overlaps(box) }) return
            val route = leaderBounds(anchor, box, gap)
            val rank = when {
                x < available.left || y < available.top || box.right > available.right || box.bottom > available.bottom -> 2
                occupied.any { it.overlaps(route) } -> 1
                else -> 0
            }
            val distance = (box.center - anchor).getDistanceSquared()
            if (rank < bestRank || rank == bestRank && distance < bestDistance) {
                best = box
                bestRank = rank
                bestDistance = distance
            }
        }

        // A label can sit beside one neighbor and just above or below another.
        fun considerColumn(x: Float) {
            consider(x, home.top)
            for (box in occupied) {
                if (x >= box.right || x + desired.width <= box.left) continue
                consider(x, box.top - gap - desired.height)
                consider(x, box.bottom + gap)
            }
        }
        considerColumn(home.left)
        for (box in occupied) {
            considerColumn(box.left - gap - desired.width)
            considerColumn(box.right + gap)
        }
        return best
    }

    private const val GRID_SIZE = 24
    private const val REFINE_STEPS = 3

    fun place(shapes: List<TfrShape>): List<Label> {
        if (shapes.isEmpty()) return emptyList()
        // Small enough areas to treat lat/lon as planar, once longitude is
        // scaled to the same length as latitude
        val scale = cos(shapes.flatMap { it.latitudes.asList() }.average() * PI / 180)
        val origin = shapes.first().longitudes.first()
        val polygons = shapes.map { Polygon(it, scale, origin) }.filter { it.area > 0 }

        // Areas with the same outline share a label
        val groups = ArrayList<MutableList<Polygon>>()
        for (polygon in polygons.sortedByDescending { it.area }) {
            groups.firstOrNull { it[0].sameOutline(polygon) }?.add(polygon)
                ?: groups.add(mutableListOf(polygon))
        }

        return groups.map { group ->
            val outline = group[0]
            // Smaller areas inside this one cover part of it, as with
            // concentric circles, so label the part that is left
            val holes = groups.map { it[0] }.filter { it !== outline && outline.encloses(it) }
            val [x, y] = labelPoint(outline, holes)
            val longitude = x / scale
            Label(y, (longitude + 180).mod(360.0) - 180, group.map { it.shape })
        }
    }

    /** The size of an area, for comparing areas with each other. */
    fun area(shape: TfrShape): Double =
        Polygon(shape, cos(shape.latitudes.average() * PI / 180)).area

    /**
     * True when [inner] lies inside [outer]: smaller, with its center inside.
     * The same test decides which areas a label must keep clear of.
     */
    fun encloses(outer: TfrShape, inner: TfrShape): Boolean {
        if (outer === inner) return false
        val scale = cos((outer.latitudes.average() + inner.latitudes.average()) / 2 * PI / 180)
        val o = Polygon(outer, scale)
        val i = Polygon(inner, scale, outer.longitudes.first())
        return o.encloses(i)
    }

    /**
     * The point of [outline], outside [holes], farthest from any of their edges:
     * the roomiest spot for a label. A coarse grid search, refined around the
     * best point found.
     */
    private fun labelPoint(outline: Polygon, holes: List<Polygon>): Pair<Double, Double> {
        var minX = outline.minX
        var maxX = outline.maxX
        var minY = outline.minY
        var maxY = outline.maxY
        var bestX = outline.centroidX
        var bestY = outline.centroidY
        var bestDistance = -1.0
        repeat(REFINE_STEPS) {
            val stepX = (maxX - minX) / GRID_SIZE
            val stepY = (maxY - minY) / GRID_SIZE
            // North first, so a tie on a ring puts the label at the top
            for (row in GRID_SIZE - 1 downTo 0) {
                val y = minY + (row + 0.5) * stepY
                for (col in 0 until GRID_SIZE) {
                    val x = minX + (col + 0.5) * stepX
                    if (!outline.contains(x, y) || holes.any { it.contains(x, y) }) continue
                    var distance = outline.distance(x, y)
                    for (hole in holes) distance = min(distance, hole.distance(x, y))
                    if (distance > bestDistance) {
                        bestDistance = distance
                        bestX = x
                        bestY = y
                    }
                }
            }
            if (bestDistance < 0) return bestX to bestY
            minX = bestX - stepX
            maxX = bestX + stepX
            minY = bestY - stepY
            maxY = bestY + stepY
        }
        return bestX to bestY
    }

    /**
     * True when the area has effective dates of its own, other than those of
     * the whole TFR, so its label needs to show them.
     */
    fun hasOwnDates(shape: TfrShape, tfr: TfrList.Tfr): Boolean {
        if (shape.activeTime == null && shape.expireTime == null) return false
        val tfrActive = tfr.activeTime.takeIf { it < Long.MAX_VALUE }
        val tfrExpire = tfr.expireTime.takeIf { it < Long.MAX_VALUE }
        return shape.activeTime != tfrActive || shape.expireTime != tfrExpire
    }

    /** The vertical limits of an area, such as "SFC–17,999 ft MSL", or null if unknown. */
    fun formatAltitudeRange(shape: TfrShape): String? {
        var lower = shape.minAltitude?.let { formatAltitude(it, false) }
        val upper = shape.maxAltitude?.let { formatAltitude(it, true) }
        return when {
            lower != null && upper != null -> {
                // "2,100–2,600 ft MSL" rather than "2,100 ft MSL–2,600 ft MSL"
                for (type in AltitudeType.entries) {
                    val suffix = " ft $type"
                    if (lower!!.endsWith(suffix) && upper.endsWith(suffix)) {
                        lower = lower.removeSuffix(suffix)
                    }
                }
                "$lower–$upper"
            }
            upper != null -> "Up to $upper"
            lower != null -> "$lower and above"
            else -> null
        }
    }

    private fun formatAltitude(altitude: Altitude, upper: Boolean): String = when {
        altitude.feet == 0 -> "SFC"
        upper && altitude.feet >= 91000 -> "UNL"
        altitude.type == AltitudeType.MSL && altitude.feet >= 18000 -> "FL${altitude.feet / 100}"
        else -> "%,d ft %s".format(altitude.feet, altitude.type)
    }

    /** An area in planar coordinates: x is scaled longitude, y is latitude. */
    private class Polygon(val shape: TfrShape, scale: Double, origin: Double = shape.longitudes.first()) {
        // Keep nested outlines in one longitude interval, including across the date line.
        val x = DoubleArray(shape.longitudes.size) {
            val longitude = shape.longitudes[it]
            val delta = longitude - origin
            when {
                delta > 180 -> longitude - 360
                delta < -180 -> longitude + 360
                else -> longitude
            } * scale
        }
        val y = shape.latitudes
        val area: Double
        val centroidX: Double
        val centroidY: Double
        val minX = x.min()
        val maxX = x.max()
        val minY = y.min()
        val maxY = y.max()

        init {
            var a = 0.0
            var cx = 0.0
            var cy = 0.0
            for (i in x.indices) {
                val j = (i + 1) % x.size
                val cross = x[i] * y[j] - x[j] * y[i]
                a += cross
                cx += (x[i] + x[j]) * cross
                cy += (y[i] + y[j]) * cross
            }
            a /= 2
            area = abs(a)
            centroidX = if (area > 0) cx / (6 * a) else x.average()
            centroidY = if (area > 0) cy / (6 * a) else y.average()
        }

        fun encloses(other: Polygon) =
            other.area < area && contains(other.centroidX, other.centroidY)

        /** Even-odd ray casting. */
        fun contains(px: Double, py: Double): Boolean {
            var inside = false
            var j = x.size - 1
            for (i in x.indices) {
                if ((y[i] > py) != (y[j] > py)
                    && px < (x[j] - x[i]) * (py - y[i]) / (y[j] - y[i]) + x[i]
                ) {
                    inside = !inside
                }
                j = i
            }
            return inside
        }

        /** Distance from a point to the nearest edge. */
        fun distance(px: Double, py: Double): Double {
            var best = Double.MAX_VALUE
            var j = x.size - 1
            for (i in x.indices) {
                best = min(best, segmentDistance(px, py, x[j], y[j], x[i], y[i]))
                j = i
            }
            return best
        }

        /** Same size and place, within a small tolerance. */
        fun sameOutline(other: Polygon): Boolean {
            val size = sqrt(max(area, other.area))
            return abs(area - other.area) <= 0.01 * max(area, other.area)
                && hypot(centroidX - other.centroidX, centroidY - other.centroidY) <= 0.02 * size
        }

        private fun segmentDistance(
            px: Double, py: Double, ax: Double, ay: Double, bx: Double, by: Double
        ): Double {
            val dx = bx - ax
            val dy = by - ay
            val lengthSquared = dx * dx + dy * dy
            val t = if (lengthSquared == 0.0) 0.0
            else ((px - ax) * dx + (py - ay) * dy) / lengthSquared
            val clamped = t.coerceIn(0.0, 1.0)
            return hypot(px - (ax + clamped * dx), py - (ay + clamped * dy))
        }
    }
}
