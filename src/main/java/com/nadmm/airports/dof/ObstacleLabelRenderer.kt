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

package com.nadmm.airports.dof

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.GraphicsContext
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.sp
import com.nadmm.airports.ui.map.FacilityLayers
import com.nadmm.airports.ui.map.mapLabelLeft
import com.nadmm.airports.ui.map.obstacleLabelLeft
import java.util.Locale

internal fun ObstacleRow.heightText() = String.format(Locale.US, "%,d' (%,d')", mslHeight, aglHeight)

internal fun obstacleHeightBounds(
    base: Offset, shape: ObstacleSymbol, size: Size, gap: Float, safe: Rect, buttons: Rect,
): Rect? {
    val top = base.y - (shape.height + size.height) / 2
    val left = obstacleLabelLeft(
        base.x, shape.halfWidth + gap, size.width, top, top + size.height, safe, buttons,
    ) ?: return null
    return Rect(Offset(left, top), size)
}

internal fun obstacleSelectionBounds(base: Offset, shape: ObstacleSymbol, gap: Float, label: Rect?): Rect {
    val left = base.x - shape.halfWidth - gap
    val right = base.x + shape.halfWidth + gap
    val top = base.y - shape.height - shape.rays - gap
    val bottom = base.y + gap
    return if (label == null) Rect(left, top, right, bottom) else Rect(
        minOf(left, label.left), minOf(top, label.top), maxOf(right, label.right), maxOf(bottom, label.bottom),
    )
}

/** Keep font scaling and measure in the same projected pixels used for placement and taps. */
internal class ObstacleLabelRenderer(
    private val measurer: TextMeasurer, graphics: GraphicsContext, density: Float, placeName: String?,
) {
    private class Height(val layout: TextLayoutResult, val size: Size, val tallest: Boolean, var color: Color)

    private val regular = TextStyle(fontWeight = FontWeight.Bold, fontSize = 12.sp)
    private val large = regular.copy(fontSize = 14.sp)
    private val halo = Stroke(3f * density, join = StrokeJoin.Round)
    private val gap = 2f * density
    private val centerGap = 4f * density
    private val padding = Offset(6f * density, 3f * density)
    private val corner = CornerRadius(6f * density)
    private val reference = placeName?.let { measure(it, regular) }
    private val heights = mutableMapOf<ObstacleRow, Height>()
    private val layers = FacilityLayers(graphics, Height::color) { label, position ->
        if (label.tallest) {
            drawRoundRect(Color(0xe6ffffff), position, label.size, corner)
            drawText(label.layout, label.color, position + padding, drawStyle = Fill)
        } else {
            drawText(label.layout, Color.White, position, drawStyle = halo)
            drawText(label.layout, label.color, position, drawStyle = Fill)
        }
    }

    private fun measure(text: String, style: TextStyle) =
        measurer.measure(text, style, softWrap = false, overflow = TextOverflow.Visible)

    /** A dense city can have hundreds of nearby labels. Keep only the current set, including the tallest. */
    fun update(top: ObstacleRow?, highlights: ObstacleHighlights, selected: ObstacleRow?) {
        heights.keys.removeAll { it !== top && it !in highlights.labeled }
        for (row in highlights.labeled) {
            if (row !== top) prepare(row, false, row in highlights.near, row === selected)
        }
        if (top != null) prepare(top, true, top in highlights.near, top === selected)
        layers.retain(heights.values)
    }

    private fun prepare(row: ObstacleRow, tallest: Boolean, near: Boolean, selected: Boolean) {
        val color = when {
            selected -> SelectedColor
            near -> NearColor
            else -> Color(0xff263238)
        }
        val current = heights[row]
        if (current != null && current.tallest == tallest) {
            current.color = color
        } else {
            val layout = measure(row.heightText(), if (tallest) large else regular)
            val inset = if (tallest) padding else Offset.Zero
            val size = Size(layout.getLineRight(0) + 2 * inset.x, layout.size.height + 2 * inset.y)
            heights[row] = Height(layout, size, tallest, color)
        }
    }

    fun bounds(row: ObstacleRow, base: Offset, shape: ObstacleSymbol, safe: Rect, buttons: Rect): Rect? =
        obstacleHeightBounds(base, shape, heights.getValue(row).size, gap, safe, buttons)

    fun drawHeight(scope: DrawScope, row: ObstacleRow, bounds: Rect, accelerated: Boolean) {
        // Allow space for the white stroke outside the measured text without enlarging the tap target.
        layers.draw(scope, heights.getValue(row), bounds.inflate(gap), bounds.topLeft, accelerated)
    }

    fun drawReference(scope: DrawScope, center: Offset, radius: Float, safe: Rect, buttons: Rect) {
        val layout = reference ?: return
        val bottom = center.y - radius - centerGap
        val top = bottom - layout.size.height
        val left = mapLabelLeft(center.x, layout.getLineRight(0), top, bottom, safe, buttons) ?: return
        val position = Offset(left, top)
        scope.drawText(layout, Color.White, position, drawStyle = halo)
        scope.drawText(layout, SelectedColor, position, drawStyle = Fill)
    }

    fun clear() {
        layers.release()
        heights.clear()
    }
}
