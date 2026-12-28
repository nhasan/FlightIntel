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

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect

internal abstract class SectionalMarker(override val id: String, code: String) : FacilityMarker {
    override var center = Offset.Zero
    override var bounds = Rect.Zero
    val identifier = SectionalBlock(listOf(code))
    abstract val details: List<SectionalBlock>
    var block = identifier
    var symbol = Rect.Zero
}

internal const val SYMBOL_HALO = 10.5f
internal const val SELECTED_RADIUS = 15f
private const val FIELD_LINE_HEIGHT = 14f

internal class SectionalBlock(val lines: List<String>, val minZoom: Double = 0.0) {
    private var width = 0f
    val halfHeight = lines.size * FIELD_LINE_HEIGHT / 2 + 2f

    fun halfWidth(measure: (List<String>) -> Float): Float {
        if (width == 0f) width = measure(lines) / 2 + 3f
        return width
    }
}

/** Reserve symbols and identifiers first. Never take a neighbor's code away to fit a larger data block. */
internal fun layoutSectionalLabels(
    visible: List<SectionalMarker>, viewport: Rect, origin: Offset?, selected: String?, zoom: Double,
    measure: (List<String>) -> Float, card: Rect? = null,
) {
    val popup = card?.inflate(4f)
    val actions = mapActionBounds(viewport, popup = selected != null)
    val location = origin?.let { Rect(it, 8f) }
    for (marker in visible) {
        marker.bounds = Rect.Zero
        marker.block = marker.identifier
        marker.symbol = Rect(marker.center, if (marker.id == selected) SELECTED_RADIUS else SYMBOL_HALO)
    }

    fun place(marker: SectionalMarker, block: SectionalBlock): Boolean {
        val width = block.halfWidth(measure)
        val height = block.halfHeight
        fun fits(x: Float, y: Float): Boolean {
            val rect = Rect(x - width, y - height, x + width, y + height)
            if (rect.left < viewport.left || rect.right > viewport.right ||
                rect.top < viewport.top || rect.bottom > viewport.bottom - 26f ||
                rect.overlaps(actions) || (location != null && rect.overlaps(location)) ||
                (popup != null && rect.overlaps(popup))) return false
            if (visible.any { it !== marker && (rect.overlaps(it.symbol) || rect.overlaps(it.bounds)) }) return false
            marker.bounds = rect
            marker.block = block
            return true
        }

        val x = marker.center.x
        val y = marker.center.y
        val dx = marker.symbol.width / 2 + width + 2f
        val dy = marker.symbol.height / 2 + height + 2f
        return fits(x, y + dy) || fits(x, y - dy)
            || fits(x + dx, y) || fits(x - dx, y)
            || fits(x + width, y + dy) || fits(x - width, y + dy)
            || fits(x + width, y - dy) || fits(x - width, y - dy)
    }

    for (marker in visible) {
        if (popup != null && popup.overlaps(marker.symbol)) continue
        if (marker.identifier.lines.first().isNotBlank()) place(marker, marker.identifier)
    }
    for (marker in visible) {
        if (marker.bounds.isEmpty) continue
        for (block in marker.details) {
            if (zoom >= block.minZoom && place(marker, block)) break
        }
    }
}

internal class SectionalText {
    private val text = Paint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG).apply {
        typeface = Typeface.create("sans-serif-condensed", Typeface.BOLD)
        textAlign = Paint.Align.CENTER
        strokeJoin = Paint.Join.ROUND
        textSize = 12.5f
        strokeWidth = 3.5f
    }
    private val title = Paint(text).apply { textSize = 13.5f }
    private val baseline = -(text.ascent() + text.descent()) / 2
    val measure: (List<String>) -> Float = { lines ->
        lines.indices.maxOf { index -> linePaint(index).measureText(lines[index]) }
    }

    private fun linePaint(index: Int) = if (index == 0) title else text

    fun draw(canvas: Canvas, marker: SectionalMarker, color: Int) {
        if (marker.bounds.isEmpty) return
        val center = marker.bounds.center
        val lines = marker.block.lines
        val first = center.y + baseline - (lines.size - 1) * FIELD_LINE_HEIGHT / 2
        for (i in lines.indices) {
            val font = linePaint(i)
            val y = first + i * FIELD_LINE_HEIGHT
            font.style = Paint.Style.STROKE
            font.color = Color.WHITE
            canvas.drawText(lines[i], center.x, y, font)
            font.style = Paint.Style.FILL
            font.color = color
            canvas.drawText(lines[i], center.x, y, font)
        }
    }
}
