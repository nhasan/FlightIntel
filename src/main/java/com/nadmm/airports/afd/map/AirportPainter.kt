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

package com.nadmm.airports.afd.map

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.core.graphics.ColorUtils
import androidx.core.graphics.withRotation
import androidx.core.graphics.withTranslation
import com.nadmm.airports.R
import com.nadmm.airports.ui.map.FacilityPainter
import com.nadmm.airports.ui.map.SELECTED_RADIUS
import com.nadmm.airports.ui.map.SYMBOL_HALO
import com.nadmm.airports.ui.map.SectionalText
import com.nadmm.airports.ui.map.layoutSectionalLabels

/** Draw the same north-up symbols on the map and in its legend, in dp. */
internal class AirportPainter(context: Context) : FacilityPainter<AirportMarker> {
    private val towered = context.getColor(R.color.airport_towered)
    private val nonTowered = context.getColor(R.color.airport_non_towered)
    // Darken the same tower colors slightly for small text over the white halo.
    private val toweredText = ColorUtils.blendARGB(towered, INK, .28f)
    private val nonToweredText = ColorUtils.blendARGB(nonTowered, INK, .14f)
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        strokeJoin = Paint.Join.ROUND
        strokeCap = Paint.Cap.ROUND
    }
    private val labels = SectionalText()

    override fun layout(
        visible: List<AirportMarker>, viewport: Rect, zoom: Double, origin: Offset?, selected: String?, card: Rect?,
    ) = layoutSectionalLabels(visible, viewport, origin, selected, zoom, labels.measure, card)

    override fun draw(canvas: Canvas, marker: AirportMarker, selected: Boolean) {
        canvas.withTranslation(marker.center.x, marker.center.y) {
            symbol(this, marker.airport.tower, marker.heading, marker.heliport, marker.closed, selected)
        }
        val color = when (marker.airport.tower) {
            "Y" -> toweredText
            "N" -> nonToweredText
            else -> INK
        }
        labels.draw(canvas, marker, color)
    }

    fun symbol(
        canvas: Canvas, tower: String, heading: Int? = null, heliport: Boolean = false,
        closed: Boolean = false, selected: Boolean = false,
    ) = with(canvas) {
        paint.style = Paint.Style.FILL
        if (selected) {
            paint.color = Color.WHITE
            drawCircle(0f, 0f, SELECTED_RADIUS, paint)
            paint.color = INK
            drawCircle(0f, 0f, 13.5f, paint)
        }
        paint.color = Color.WHITE
        drawCircle(0f, 0f, SYMBOL_HALO, paint)
        paint.color = when (tower) {
            "Y" -> towered
            "N" -> nonTowered
            else -> Color.DKGRAY
        }
        drawCircle(0f, 0f, AIRPORT_RADIUS, paint)
        paint.color = Color.WHITE
        paint.strokeWidth = 2.2f
        when {
            closed -> {
                drawLine(-4f, -4f, 4f, 4f, paint)
                drawLine(-4f, 4f, 4f, -4f, paint)
            }
            heliport -> {
                drawLine(-3.4f, -4.5f, -3.4f, 4.5f, paint)
                drawLine(3.4f, -4.5f, 3.4f, 4.5f, paint)
                drawLine(-3.4f, 0f, 3.4f, 0f, paint)
            }
            heading != null -> withRotation(heading.toFloat()) {
                drawRoundRect(-1.7f, -6.5f, 1.7f, 6.5f, .6f, .6f, paint)
            }
        }
    }

    private companion object {
        const val INK = 0xff17212b.toInt()
    }
}
