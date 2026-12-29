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

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Typeface
import android.graphics.drawable.Drawable
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.core.content.ContextCompat
import androidx.core.graphics.withRotation
import androidx.core.graphics.withScale
import androidx.core.graphics.withTranslation
import com.nadmm.airports.R
import com.nadmm.airports.ui.map.FacilityPainter
import com.nadmm.airports.wx.utils.WindBarb

/** Draw in dp, with a light halo so roads and terrain don't obscure the station model. */
internal class StationPlotPainter(
    private val context: Context, private val airportId: String? = null,
) : FacilityPainter<PlotMarker> {
    private val icons = mutableMapOf<Long, Drawable>()
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
        typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
        textAlign = Paint.Align.CENTER
    }
    private val staff = Path()
    private val flags = Path()
    private var airportBounds: Rect? = null

    override fun layout(
        visible: List<PlotMarker>, viewport: Rect, zoom: Double, origin: Offset?, selected: String?, card: Rect?,
    ) {
        val airport = origin.takeIf { airportId != null }
        layoutPlots(visible, viewport, zoom, selected != null, card, airport)
        airportBounds = if (airport != null && airportId != null) {
            airportLabel(airportId, airport, visible, viewport, selected != null, card)
        } else null
    }

    override fun drawOrigin(canvas: Canvas) {
        val id = airportId ?: return
        val box = airportBounds ?: return
        paint.style = Paint.Style.FILL
        paint.color = Color.WHITE
        canvas.drawRoundRect(box.left - 1, box.top - 1, box.right + 1, box.bottom + 1, 6f, 6f, paint)
        paint.color = INK
        canvas.drawRoundRect(box.left, box.top, box.right, box.bottom, 5f, 5f, paint)
        canvas.label(id, box.center.x, box.center.y, Color.WHITE, halo = false)
    }

    override fun draw(canvas: Canvas, marker: PlotMarker, selected: Boolean) = canvas.withTranslation(
        marker.center.x, marker.center.y,
    ) {
        val plot = marker.plot
        val radius = PlotMarker.SKY_RADIUS
        if (selected) {
            circle(0f, 0f, radius + 6f, Color.WHITE, 5f)
            circle(0f, 0f, radius + 6f, INK, 2f)
        }
        if (marker.detail != PlotDetail.SYMBOL) {
            plot.barb?.let { barb ->
                val scale = if (marker.detail == PlotDetail.FULL) 1f else PlotMarker.COMPACT_SCALE
                withScale(scale, scale) { wind(barb, plot.color) }
            }
            if (plot.calm || plot.variable) {
                circle(0f, 0f, 12f, Color.WHITE, 4f)
                circle(0f, 0f, 12f, plot.color, 1.6f)
            }
        }
        val outer = PlotMarker.SKY_OUTER_RADIUS
        if (plot.sky == R.drawable.clr) {
            paint.style = Paint.Style.FILL
            paint.color = Color.WHITE
            drawRoundRect(-outer, -outer, outer, outer, 2f, 2f, paint)
        } else circle(0f, 0f, outer, Color.WHITE)
        if (plot.sky == null) {
            circle(0f, 0f, radius - 1f, MISSING, 2f)
            label(if (plot.row.report == null) "…" else "–", 0f, 0f, MISSING, size = 12f, halo = false)
        } else icon(plot.sky, plot.color, radius.toInt())

        if (marker.detail == PlotDetail.FULL) details(marker)
        else if (marker.detail == PlotDetail.IDENTIFIED) label(plot.id, 0f, marker.idY)
        if (plot.stale) badge("!", radius, -radius, AMBER)
        if (plot.saved) badge("S", radius, radius, INK)
    }

    private fun Canvas.details(marker: PlotMarker) {
        val plot = marker.plot
        val start = Paint.Align.LEFT
        val end = Paint.Align.RIGHT
        plot.temperature?.let { label(it, marker.left, -18f, align = end) }
        plot.dewPoint?.let { label(it, marker.left, 18f, align = end) }
        plot.altimeter?.let { label(it, marker.right, -18f, align = start) }
        plot.ceiling?.let { label(it, marker.right, 0f, align = start) }
        label(plot.id, marker.right, 18f, align = start)
        var left = marker.left
        plot.weather?.let {
            withTranslation(left - 9f, 0f) {
                circle(0f, 0f, 9f, Color.WHITE)
                icon(it, INK, 8)
            }
            left -= 20f
        }
        plot.visibility?.let { label(it, left, 0f, align = end) }
        if (plot.variable) label("VRB", 0f, 33f)
        plot.gust?.let { label(it, marker.right, 33f, align = start) }
    }

    private fun Canvas.wind(barb: WindBarb, color: Int) = withRotation(barb.degrees.toFloat()) {
        val count = barb.fullBarbs + if (barb.halfBarb) 1 else 0
        val step = 21f / maxOf(5f, barb.pennants * 1.5f + count)
        if (step < 1f) return@withRotation
        staff.rewind()
        flags.rewind()
        var y = -PlotMarker.STAFF
        staff.moveTo(0f, 0f)
        staff.lineTo(0f, y)
        repeat(barb.pennants) {
            flags.moveTo(0f, y)
            flags.lineTo(10f, y)
            flags.lineTo(0f, y + step * 1.25f)
            flags.close()
            y += step * 1.5f
        }
        if (barb.pennants == 0 && barb.fullBarbs == 0) y += step
        repeat(count) { index ->
            val fraction = if (index == barb.fullBarbs) .5f else 1f
            staff.moveTo(0f, y)
            staff.lineTo(10f * fraction, y - step * fraction)
            y += step
        }
        paint.style = Paint.Style.STROKE
        paint.color = Color.WHITE
        paint.strokeWidth = 4.8f
        drawPath(staff, paint)
        drawPath(flags, paint)
        paint.color = color
        paint.strokeWidth = 2.2f
        drawPath(staff, paint)
        paint.style = Paint.Style.FILL_AND_STROKE
        paint.strokeWidth = 1f
        drawPath(flags, paint)
    }

    private fun Canvas.icon(resource: Int, tint: Int, radius: Int) {
        val key = (resource.toLong() shl 32) or (tint.toLong() and 0xffffffffL)
        val icon = icons.getOrPut(key) {
            checkNotNull(ContextCompat.getDrawable(context, resource)).mutate().apply { setTint(tint) }
        }
        icon.setBounds(-radius, -radius, radius, radius)
        icon.draw(this)
    }

    private fun Canvas.circle(x: Float, y: Float, radius: Float, color: Int, stroke: Float = 0f) {
        paint.style = if (stroke > 0) Paint.Style.STROKE else Paint.Style.FILL
        paint.strokeWidth = stroke
        paint.color = color
        drawCircle(x, y, radius, paint)
    }

    private fun Canvas.badge(value: String, x: Float, y: Float, color: Int) {
        circle(x, y, 6.5f, Color.WHITE)
        circle(x, y, 5.5f, color)
        label(value, x, y, Color.WHITE, size = 9f, halo = false)
    }

    private fun Canvas.label(
        value: String, x: Float, y: Float, color: Int = INK, align: Paint.Align = Paint.Align.CENTER,
        size: Float = 13f, halo: Boolean = true,
    ) {
        paint.textAlign = align
        paint.textSize = size
        val baseline = y - (paint.ascent() + paint.descent()) / 2
        if (halo) {
            paint.color = Color.WHITE
            paint.style = Paint.Style.STROKE
            paint.strokeWidth = 3.6f
            drawText(value, x, baseline, paint)
        }
        paint.style = Paint.Style.FILL
        paint.color = color
        drawText(value, x, baseline, paint)
    }

    private companion object {
        const val INK = 0xff17212b.toInt()
        const val MISSING = 0xff65676b.toInt()
        const val AMBER = 0xffa75a00.toInt()
    }
}
