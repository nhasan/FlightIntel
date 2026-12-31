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

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import com.nadmm.airports.ui.map.ObstacleMark
import com.nadmm.airports.ui.map.mapLabelArea
import com.nadmm.airports.ui.map.mapLabelLeft
import com.nadmm.airports.ui.map.obstacleLabelLeft

/** Rebuild reservations in projected pixels on every frame, including during a pan or zoom. */
internal class NotamMapLayout(private val density: Float) {
    private val occupied = ArrayList<Rect>()
    private val margin = 3f * density
    private val gap = 6f * density
    private var viewport = Rect.Zero
    private var safe = Rect.Zero
    private var buttons = Rect.Zero

    fun reset(safe: Rect, buttons: Rect) {
        viewport = safe
        this.safe = safe.mapLabelArea(density)
        this.buttons = buttons
        occupied.clear()
    }

    fun acceptsTap(point: Offset) = point in viewport && point !in buttons

    fun reservePoint(center: Offset) {
        val radius = 9f * density
        occupied += Rect(center.x - radius, center.y - radius, center.x + radius, center.y + radius)
    }

    /** Reserve the symbol even when the notice has no heights or neither side has room. */
    fun obstacle(base: Offset, mark: ObstacleMark, label: Size?): Rect? {
        occupied += Rect(base.x - mark.half, base.y - mark.height, base.x + mark.half, base.y + margin).inflate(margin)
        if (label == null) return null
        val top = base.y - (mark.height + label.height) / 2
        if (top < safe.top || top + label.height > safe.bottom) return null
        val left = obstacleLabelLeft(
            base.x, mark.half + gap, label.width, top, top + label.height, safe, buttons.inflate(gap), occupied,
        ) ?: return null
        return reserve(Rect(Offset(left, top), label))
    }

    fun reference(point: Offset, size: Size, centered: Boolean = false): Rect? {
        val bounds = notamReferenceLabel(
            point.x, point.y, size.width, size.height, density, centered, safe, buttons.inflate(margin), occupied,
        ) ?: return null
        return reserve(bounds)
    }

    private fun reserve(bounds: Rect): Rect {
        occupied += bounds.inflate(margin)
        return bounds
    }
}

/** osmdroid projects each endpoint to its nearest world copy. Never connect across the long way. */
internal inline fun notamConnector(
    from: Offset, to: Offset, world: Float, draw: (Offset, Offset) -> Unit,
) {
    val shift = when {
        to.x - from.x > world / 2 -> -world
        from.x - to.x > world / 2 -> world
        else -> return draw(from, to)
    }
    // At low zoom either edge of the map can show a piece of the same short segment.
    draw(from, to.copy(x = to.x + shift))
    draw(from.copy(x = from.x - shift), to)
}

internal const val NOTAM_TAP_RADIUS_DP = 24f

/** Give the airport name and distance distinct lines when a short offset puts them on top of each other. */
internal fun notamReferenceLabel(
    x: Float, y: Float, width: Float, height: Float, density: Float, centered: Boolean,
    safe: Rect, buttons: Rect, occupied: List<Rect>,
): Rect? {
    fun candidate(top: Float): Rect? {
        if (top < safe.top || top + height > safe.bottom) return null
        val left = mapLabelLeft(x, width, top, top + height, safe, buttons) ?: return null
        val bounds = Rect(left, top, left + width, top + height)
        return bounds.takeUnless { occupied.any(it::overlaps) }
    }
    val gap = 10 * density
    return if (centered) candidate(y - height / 2) ?: candidate(y + gap) ?: candidate(y - gap - height)
        ?: candidate(y + gap + height / 2)
    else candidate(y - gap - height) ?: candidate(y + gap)
}

/** A 48 dp target around the drawn symbol, extended to the label on whichever side it fits. */
internal class NotamSymbolTarget(density: Float, private val showNotice: () -> Unit) {
    private val radius = NOTAM_TAP_RADIUS_DP * density
    private var left = Float.NaN
    private var right = Float.NaN
    private var centerY = Float.NaN

    fun place(x: Float, y: Float, label: Rect? = null) {
        left = minOf(x - radius, label?.left ?: x)
        right = maxOf(x + radius, label?.right ?: x)
        centerY = y
    }

    fun tap(x: Float, y: Float): Boolean {
        if (x !in left..right || y !in centerY - radius..centerY + radius) return false
        showNotice()
        return true
    }
}
