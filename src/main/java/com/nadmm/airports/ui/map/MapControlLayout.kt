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

import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.unit.IntRect
import com.nadmm.airports.utils.OsmMaps
import kotlin.math.roundToInt
import org.osmdroid.views.MapView

internal const val MAP_ACTION_SIZE = 48f
internal const val MAP_GROUP_GAP = 8f
internal const val MAP_SCALE_CLEARANCE = 38f
private const val EDGE = 12f
private const val PAIR = 2 * MAP_ACTION_SIZE
private const val BOTH = 2 * PAIR + MAP_GROUP_GAP
// A compressed scale fits in 24 dp below a horizontal row. Otherwise it goes beside it.
private const val MIN_STACK_HEIGHT = MAP_ACTION_SIZE + 24f
private const val CREDIT_SPACE = 120f

/** Coordinates are dp in the safe area, shared with the map's symbol and label renderers. */
internal data class MapControlLayout(val bounds: Rect, val horizontal: Boolean, val showZoom: Boolean)

internal fun mapControlLayout(viewport: Rect, popup: Boolean = false): MapControlLayout {
    val wide = viewport.width >= BOTH + 2 * EDGE &&
        (viewport.height >= MIN_STACK_HEIGHT || viewport.width >= BOTH + 2 * EDGE + CREDIT_SPACE)
    val short = viewport.height < BOTH + MAP_SCALE_CLEARANCE
    // Keep space for a full-width phone card. A tablet can fit the card beside the controls.
    val zoom = (!popup || viewport.width >= 600f && viewport.height >= 360f) &&
        (wide || viewport.height >= PAIR + MAP_GROUP_GAP + MAP_SCALE_CLEARANCE)
    val horizontal = if (zoom) {
        short || viewport.width > viewport.height && viewport.height < 360f
    } else viewport.height < PAIR + MAP_SCALE_CLEARANCE
    // In narrow split screen two horizontal pairs can also stack.
    val width = when {
        !horizontal -> MAP_ACTION_SIZE
        zoom && wide -> BOTH
        else -> PAIR
    }
    val height = when {
        horizontal && zoom && !wide -> PAIR + MAP_GROUP_GAP
        horizontal -> MAP_ACTION_SIZE
        zoom -> BOTH
        else -> PAIR
    }
    val right = viewport.right - EDGE
    val top = maxOf(viewport.top, viewport.bottom - MAP_SCALE_CLEARANCE - height)
    return MapControlLayout(Rect(right - width, top, right, top + height), horizontal, zoom)
}

internal fun mapActionBounds(viewport: Rect, popup: Boolean = false) = mapControlLayout(viewport, popup).bounds

/** Place a snackbar beside the buttons, or above a horizontal row that leaves too little width. */
internal fun mapFeedbackBounds(viewport: Rect): Rect {
    val actions = mapActionBounds(viewport)
    return if (actions.left - viewport.left < 240f && actions.top - viewport.top >= 96f) {
        viewport.copy(bottom = actions.top)
    } else {
        viewport.copy(
            right = actions.left.coerceAtLeast(viewport.left),
            bottom = (viewport.bottom - MAP_SCALE_CLEARANCE).coerceAtLeast(viewport.top),
        )
    }
}

/** A very short landscape map can fit the scale beside the buttons instead of beneath them. */
internal fun mapScaleShift(width: Float, height: Float): Float {
    if (height >= MAP_ACTION_SIZE + MAP_SCALE_CLEARANCE || height >= MIN_STACK_HEIGHT && width < 500f) return 0f
    return mapActionBounds(Rect(0f, 0f, width, height)).width + EDGE
}

/** Safe pixels inside the shared bottom strip, clear of controls and system bars. */
internal fun mapScaleBounds(safe: Rect, density: Float): IntRect {
    val shift = mapScaleShift(safe.width / density, safe.height / density)
    val padding = 4 * density
    val top = if (shift > 0) safe.top else safe.top + MAP_ACTION_SIZE * density
    return IntRect(
        (safe.left + padding).roundToInt(),
        (maxOf(top, safe.bottom - MAP_SCALE_CLEARANCE * density) + padding).roundToInt(),
        (safe.right - (EDGE + shift) * density).roundToInt(),
        (safe.bottom - padding).roundToInt(),
    )
}

/** Reserve space for text only. Symbols and their touch targets still use the whole map. */
internal fun Rect.mapLabelArea(density: Float = 1f) =
    copy(bottom = (bottom - MAP_SCALE_CLEARANCE * density).coerceAtLeast(top))

/** osmdroid overlays draw in pixels and include the space behind system bars. */
internal fun MapView.actionBounds(): Rect {
    val density = resources.displayMetrics.density
    val safe = OsmMaps.safeArea(this)
    val area = mapActionBounds(Rect(safe.left / density, 0f, safe.right / density, safe.bottom / density))
    return Rect(area.left * density, area.top * density, area.right * density, area.bottom * density)
}

/** Keep a reference label aligned with its point, shifting it just enough to clear the controls. */
internal fun mapLabelLeft(
    x: Float, width: Float, top: Float, bottom: Float, safe: Rect, buttons: Rect,
): Float? {
    if (top < safe.top || bottom > safe.bottom) return null
    val right = if (bottom > buttons.top && top < buttons.bottom) buttons.left else safe.right
    if (x !in safe.left..right || right - safe.left < width) return null
    return (x - width / 2).coerceIn(safe.left, right - width)
}

/** Prefer the right of an obstacle, then try its left. Never leave an invisible tap target. */
internal fun obstacleLabelLeft(
    x: Float, halfSymbol: Float, width: Float, top: Float, bottom: Float, safe: Rect, buttons: Rect,
    occupied: List<Rect> = emptyList(),
): Float? {
    if (top < safe.top || bottom > safe.bottom) return null
    fun fits(left: Float) = left >= safe.left && left + width <= safe.right &&
        (bottom <= buttons.top || top >= buttons.bottom || left + width <= buttons.left || left >= buttons.right) &&
        occupied.none { it.overlaps(Rect(left, top, left + width, bottom)) }

    val right = x + halfSymbol
    if (fits(right)) return right
    val left = x - halfSymbol - width
    return left.takeIf { fits(it) }
}
