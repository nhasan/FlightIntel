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

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.view.MotionEvent
import com.nadmm.airports.utils.OsmMaps
import org.osmdroid.events.MapListener
import org.osmdroid.events.ScrollEvent
import org.osmdroid.events.ZoomEvent
import org.osmdroid.util.GeoPoint
import org.osmdroid.views.MapView
import org.osmdroid.views.Projection
import org.osmdroid.views.overlay.Overlay

/** The browsing layer draws all notices, then handles a tap across all of them.
 * Independent polygon click listeners would consume the first overlapping hit. */
internal class TfrOverviewOverlay(
    private val map: MapView,
    rows: List<TfrRow>,
    private val state: TfrMapState,
) : Overlay(), MapListener {
    private val density = map.resources.displayMetrics.density
    private val dotRadius = 4 * density
    private val colors = TfrStatus.entries.associateWith(map.context::tfrAreaColor)
    private val areas = rows.flatMap { row -> row.shapes.map { TfrFootprint(row, it) } }
    private val path = Path().apply { fillType = Path.FillType.EVEN_ODD }
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { strokeJoin = Paint.Join.ROUND }

    private class Outline(val area: TfrFootprint, val status: TfrStatus, val focused: Boolean)

    private var selected: TfrHit? = null
    private var now: Long = 0
    private var outlines = emptyList<Outline>()

    fun update(selection: TfrHit?, time: Long) {
        if (time == now && selected == selection) return
        selected = selection
        now = time
        // Paint identical outlines only once, even when multiple notices or
        // altitude blocks share them. Keep every notice available for taps.
        outlines = areas.mapNotNull { area ->
            val status = area.schedules.timingAt(now).status
            if (status == TfrStatus.EXPIRED) null
            else Outline(area, status, selection?.shapes?.contains(area.shape) == true)
        }.sortedWith(compareByDescending<Outline> { it.focused }.thenBy { it.status })
            .distinctBy { it.area.shape.outlineKey }
            .asReversed()
        map.invalidate()
    }

    /** Fit the same unexpired, deduplicated outlines the pilot sees. */
    fun visiblePoints(): List<GeoPoint> = buildList {
        for (outline in outlines) {
            val shape = outline.area.shape
            for (i in shape.latitudes.indices) add(GeoPoint(shape.latitudes[i], shape.longitudes[i]))
        }
    }

    override fun draw(canvas: Canvas, projection: Projection) {
        for (outline in outlines) {
            val area = outline.area
            project(area, projection)
            if (area.right < 0 || area.left > projection.width ||
                area.bottom < 0 || area.top > projection.height) continue
            drawArea(canvas, area, colors.getValue(outline.status), outline.focused)
        }
    }

    private fun project(area: TfrFootprint, projection: Projection) {
        for (i in area.x.indices) {
            area.x[i] = projection.getLongPixelXFromLongitude(area.shape.longitudes[i], true).toFloat()
            area.y[i] = projection.getLongPixelYFromLatitude(area.shape.latitudes[i], false).toFloat()
        }
        area.updateBounds(projection.worldMapSize.toFloat())
    }

    private fun drawArea(canvas: Canvas, area: TfrFootprint, color: Int, focused: Boolean) {
        path.rewind()
        // At overview zoom a restriction can occupy less than a pixel.
        val small = area.useDot(dotRadius)
        if (small) {
            path.addCircle((area.left + area.right) / 2, (area.top + area.bottom) / 2,
                if (focused) 6 * density else dotRadius, Path.Direction.CW)
        } else {
            path.moveTo(area.x[0], area.y[0])
            for (i in 1 until area.x.size) path.lineTo(area.x[i], area.y[i])
            path.close()
        }
        paint.style = Paint.Style.FILL
        paint.color = color
        paint.alpha = when {
            small -> 255
            focused -> 85
            else -> 30
        }
        canvas.drawPath(path, paint)
        paint.style = Paint.Style.STROKE
        if (small || focused) {
            paint.color = Color.WHITE
            paint.strokeWidth = (if (small) 1.5f else 6f) * density
            canvas.drawPath(path, paint)
        }
        if (!small) {
            paint.color = color
            paint.strokeWidth = (if (focused) 3.5f else 1.75f) * density
            canvas.drawPath(path, paint)
        }
    }

    override fun onSingleTapConfirmed(e: MotionEvent, mapView: MapView): Boolean {
        val projection = mapView.projection
        for (area in areas) project(area, projection)
        val matches = areas.matchesAt(e.x, e.y, 12 * density, now, dotRadius)
        val safe = OsmMaps.safeArea(mapView)
        state.pick = if (matches.isEmpty() || safe.isEmpty) null else {
            TfrPick(matches, (e.x - safe.left) / safe.width, (e.y - safe.top) / safe.height)
        }
        return true
    }

    override fun onScroll(event: ScrollEvent?) = moved()
    override fun onZoom(event: ZoomEvent?) = moved()

    private fun moved(): Boolean {
        state.pick = null
        state.camera = TfrCamera(GeoPoint(map.mapCenter), map.zoomLevelDouble)
        return false
    }
}
