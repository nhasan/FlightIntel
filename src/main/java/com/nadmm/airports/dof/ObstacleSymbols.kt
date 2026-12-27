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

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path

internal val ObstacleRow.tall get() = aglHeight >= 1000

/** Shared by the cached plain symbols, highlighted obstacles and map legend. */
internal class ObstacleSymbols(private val density: Float) {
    private val path = Path()
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    // The symbol's lines, over a wider white halo so they stand out on the map
    private val symbolLine = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = SYMBOL_LINE_DP * density
        strokeJoin = Paint.Join.ROUND
        strokeCap = Paint.Cap.ROUND
    }
    private val symbolHalo = Paint(symbolLine).apply {
        strokeWidth = (SYMBOL_LINE_DP + 2 * SYMBOL_HALO_DP) * density
        color = Color.WHITE
    }
    private val selectedLine = Paint(symbolLine).apply {
        strokeWidth = 2.8f * density
        color = SELECTED_COLOR
    }
    private val selectedHalo = Paint(symbolHalo).apply {
        strokeWidth = selectedLine.strokeWidth + 2 * SYMBOL_HALO_DP * density
    }

    val padding = (DOT_DP + SYMBOL_HALO_DP) * density + 1

    fun height(tall: Boolean) = (if (tall) TALL_HEIGHT_DP else HEIGHT_DP) * density
    fun rays(lighted: Boolean) = if (lighted) (RAY_GAP_DP + RAY_DP) * density else 0f
    fun halfWidth(height: Float, group: Boolean) = height * WIDTH_RATIO * if (group) 1.9f else 1f

    fun draw(
        canvas: Canvas, x: Float, y: Float, tall: Boolean, lighted: Boolean, group: Boolean,
        near: Boolean = false, selected: Boolean = false, scale: Float = 1f,
    ) {
        val height = height(tall) * scale
        val half = height * WIDTH_RATIO
        path.reset()
        // A group shows as two symbols side by side, as on the chart
        val offset = if (group) half * 0.9f else 0f
        val count = if (group) 2 else 1
        repeat(count) { index ->
            val cx = if (index == 0) x - offset else x + offset
            path.moveTo(cx - half, y)
            path.lineTo(cx, y - height)
            path.lineTo(cx + half, y)
            if (lighted) {
                // Rays from the tip: up, and up to either side
                val tipY = y - height
                val gap = RAY_GAP_DP * density * scale
                val ray = RAY_DP * density * scale
                path.moveTo(cx, tipY - gap)
                path.lineTo(cx, tipY - gap - ray)
                path.moveTo(cx - gap, tipY - gap * 0.6f)
                path.lineTo(cx - gap - ray * 0.8f, tipY - gap * 0.6f - ray * 0.6f)
                path.moveTo(cx + gap, tipY - gap * 0.6f)
                path.lineTo(cx + gap + ray * 0.8f, tipY - gap * 0.6f - ray * 0.6f)
            }
        }
        val line = if (selected) selectedLine else symbolLine.apply {
            color = if (near) NEAR_COLOR else OBSTACLE_COLOR
        }
        canvas.drawPath(path, if (selected) selectedHalo else symbolHalo)
        canvas.drawPath(path, line)
        // The dot at the base, on the obstacle itself
        val dot = DOT_DP * density * scale
        repeat(count) { index ->
            val cx = if (index == 0) x - offset else x + offset
            fill.color = Color.WHITE
            canvas.drawCircle(cx, y, dot + SYMBOL_HALO_DP * density, fill)
            fill.color = line.color
            canvas.drawCircle(cx, y, dot, fill)
        }
    }

    companion object {
        private const val OBSTACLE_COLOR = 0xFFE65100.toInt()
        const val NEAR_COLOR = 0xFFC62828.toInt()
        const val SELECTED_COLOR = 0xFF1565C0.toInt()
        const val POSITION_COLOR = 0xFF1E88E5.toInt()
        private const val HEIGHT_DP = 14f
        private const val TALL_HEIGHT_DP = 20f
        private const val WIDTH_RATIO = 0.3f
        private const val SYMBOL_LINE_DP = 2f
        private const val SYMBOL_HALO_DP = 1.5f
        private const val DOT_DP = 2f
        private const val RAY_DP = 4f
        private const val RAY_GAP_DP = 2.5f
    }
}
