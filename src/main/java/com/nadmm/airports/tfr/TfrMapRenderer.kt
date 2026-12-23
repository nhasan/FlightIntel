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

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.Point
import android.graphics.RectF
import android.graphics.Typeface
import android.text.Layout
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.StaticLayout
import android.text.TextPaint
import android.text.style.RelativeSizeSpan
import android.text.style.StyleSpan
import android.util.DisplayMetrics
import android.util.TypedValue
import androidx.core.graphics.withTranslation
import androidx.core.content.ContextCompat
import com.nadmm.airports.ActivityBase
import com.nadmm.airports.R
import com.nadmm.airports.tfr.TfrList.Tfr
import com.nadmm.airports.tfr.TfrList.TfrShape
import com.nadmm.airports.utils.OsmMaps
import com.nadmm.airports.utils.TimeUtils
import org.osmdroid.util.BoundingBox
import org.osmdroid.util.GeoPoint
import org.osmdroid.util.TileSystem
import org.osmdroid.util.constants.GeoConstants
import org.osmdroid.views.MapView
import org.osmdroid.views.Projection
import org.osmdroid.views.overlay.Overlay
import org.osmdroid.views.overlay.Polygon
import org.osmdroid.views.overlay.Polyline
import java.util.Locale
import kotlin.math.ceil
import kotlin.math.log2

internal fun MapView.areaColor(status: TfrStatus): Int = when (status) {
    TfrStatus.ACTIVE -> context.getColor(R.color.red_700)
    TfrStatus.UPCOMING -> context.getColor(R.color.tfr_upcoming)
    TfrStatus.CHECK -> context.getColor(R.color.tfr_check_schedule)
    TfrStatus.EXPIRED -> Color.GRAY
}

/** One renderer for the details tab, the nationwide list and an airport search. */
internal class TfrMapRenderer(private val map: MapView, private val activityBase: ActivityBase) {
    private val metrics = map.resources.displayMetrics
    private val density = metrics.density
    private val blue = ContextCompat.getColor(map.context, R.color.blue_800)
    private var overview: TfrOverviewOverlay? = null

    private var detail: DetailLabels? = null

    fun updateDetail(now: Long) {
        detail?.update(now)
    }

    fun updateOverview(selected: TfrHit?, now: Long) {
        overview?.update(selected, now)
    }

    fun drawOverview(
        rows: List<TfrRow>,
        airport: String?,
        center: GeoPoint?,
        state: TfrMapState,
        now: Long,
    ) {
        val bounds = mutableListOf<GeoPoint>()
        if (center != null) bounds.addAll(radiusRing(center))
        for (row in rows) for (shape in row.shapes) {
            if (row.tfr.schedules(shape).timingAt(now).status != TfrStatus.EXPIRED) {
                for (i in shape.latitudes.indices) bounds.add(GeoPoint(shape.latitudes[i], shape.longitudes[i]))
            }
        }
        val overlay = TfrOverviewOverlay(map, rows, state)
        overview = overlay
        map.overlays.add(overlay)
        if (center != null && airport != null) {
            val marker = AirportMarker(center, airport)
            map.overlays.add(object : Overlay() {
                override fun draw(canvas: Canvas, projection: Projection) {
                    marker.draw(canvas, projection)
                }
            })
        }
        OsmMaps.addScaleAndAttribution(map)
        map.setVerticalMapRepetitionEnabled(false)
        val tiles = MapView.getTileSystem()
        map.setScrollableAreaLimitLatitude(tiles.maxLatitude, tiles.minLatitude, 0)
        map.addOnFirstLayoutListener { _, _, _, _, _ ->
            if (bounds.isEmpty()) return@addOnFirstLayoutListener
            map.minZoomLevel = log2(maxOf(map.width, map.height).toDouble() / TileSystem.getTileSize())
            val camera = state.camera
            if (camera == null) {
                // A nationwide search can span both sides of the date line.
                val [west, east] = longitudeBounds(bounds.map { it.longitude })
                val box = BoundingBox(bounds.maxOf { it.latitude }, east, bounds.minOf { it.latitude }, west)
                val margin = minOf((32 * density).toInt(), minOf(map.width, map.height) / 4)
                map.zoomToBoundingBox(box, false, margin)
            } else {
                map.controller.setZoom(camera.zoom)
                map.controller.setCenter(camera.center)
            }
            // Initial fitting and restoring the camera are not user gestures.
            map.addMapListener(overlay)
        }
    }

    fun drawDetail(selected: TfrRow) {
        val bounds = mutableListOf<GeoPoint>()
        val shapes = selected.shapes
        val surface = shapes.filter { it.minAltitude?.feet == 0 }
            .minByOrNull(TfrMapLabels::area)
            ?.takeIf { inner -> shapes.any { TfrMapLabels.encloses(it, inner) } }
        val outlines = shapes.groupBy { it.outlineKey }.values.sortedBy { surface in it }
        val polygons = outlines.associateWith { group ->
            val shape = group.first()
            val points = shape.latitudes.indices.map { GeoPoint(shape.latitudes[it], shape.longitudes[it]) }
            bounds.addAll(points)
            Polygon(map).apply {
                setPoints(points)
                outlinePaint.strokeWidth = density * if (surface in group) SURFACE_OUTLINE_WIDTH_DP else OUTLINE_WIDTH_DP
                infoWindow = null
                map.overlays.add(this)
            }
        }
        val tfr = selected.tfr
        val title = titleText(tfr, tfr.formatTimeRange(activityBase))
            ?.let { MapLabel(it, metrics, TITLE_COLOR) }
        detail = DetailLabels(tfr, polygons, title).also { map.overlays.add(it) }
        OsmMaps.addScaleAndAttribution(map)
        if (bounds.isEmpty()) return
        val box = BoundingBox.fromGeoPointsSafe(bounds)
        map.addOnFirstLayoutListener { _, _, _, _, _ ->
            val titleHeight = (title?.height ?: 0) + 2 * TITLE_MARGIN_DP * density
            val margin = maxOf(ZOOM_PADDING_DP * density, titleHeight)
            val padding = minOf(margin.toInt(), minOf(map.width, map.height) / 3)
            map.zoomToBoundingBox(box, false, padding)
        }
    }

    /** Keep geometry, label positions and camera intact across time changes. */
    private inner class DetailLabels(
        private val tfr: Tfr,
        private val polygons: Map<List<TfrShape>, Polygon>,
        private val title: MapLabel?,
    ) : Overlay() {
        private val schedules = polygons.keys.flatten().associateWith { tfr.schedules(it) }
        private val positions = TfrMapLabels.place(schedules.keys.toList())
        private val occupied = mutableListOf<RectF>()
        private var labels = emptyList<MapLabel>()

        fun update(now: Long) {
            val statuses = schedules.mapValues { it.value.timingAt(now).status }
            for ([group, polygon] in polygons) {
                val color = map.areaColor(group.minOf { statuses.getValue(it) })
                polygon.outlinePaint.color = color
                polygon.fillPaint.color = color
                polygon.fillPaint.alpha = FILL_ALPHA
            }
            labels = positions.mapNotNull { label ->
                val text = areaText(label, statuses) { shape ->
                    formatAreaTimes(shape, tfr, schedules.getValue(shape), now)
                } ?: return@mapNotNull null
                val color = map.areaColor(label.shapes.minOf { statuses.getValue(it) })
                MapLabel(text, metrics, color, GeoPoint(label.latitude, label.longitude))
            }
            map.invalidate()
        }

        override fun draw(canvas: Canvas, projection: Projection) {
            occupied.clear()
            title?.let { occupied.add(it.place(projection, emptyList())) }
            for (label in labels) {
                occupied.add(label.place(projection, occupied))
                label.drawLeader(canvas)
            }
            title?.draw(canvas)
            for (label in labels) label.draw(canvas)
        }
    }

    private fun radiusRing(center: GeoPoint): List<GeoPoint> {
        val radius = TFR_RADIUS_NM / EARTH_RADIUS_NM * GeoConstants.RADIUS_EARTH_METERS
        val ring = (0..360 step 3).map { center.destinationPoint(radius, it.toDouble()) }
        map.overlays.add(Polyline(map).apply {
            setPoints(ring)
            outlinePaint.color = ContextCompat.getColor(map.context, R.color.dashed_line)
            outlinePaint.strokeWidth = 2 * density
            outlinePaint.pathEffect = DashPathEffect(floatArrayOf(7 * density, 5 * density), 0f)
            infoWindow = null
        })
        return ring
    }

    private inner class AirportMarker(val center: GeoPoint, val airport: String) {
        private val point = Point()
        private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textAlign = Paint.Align.CENTER
            textSize = 14 * density
            isFakeBoldText = true
        }

        fun draw(canvas: Canvas, projection: Projection) {
            projection.toPixels(center, point)
            val x = point.x.toFloat()
            val y = point.y.toFloat()
            paint.color = Color.WHITE
            canvas.drawCircle(x, y, 8 * density, paint)
            paint.color = blue
            canvas.drawCircle(x, y, 6 * density, paint)
            paint.color = Color.WHITE
            paint.style = Paint.Style.STROKE
            paint.strokeWidth = 3 * density
            canvas.drawText(airport, x, y + 23 * density, paint)
            paint.style = Paint.Style.FILL
            paint.color = blue
            canvas.drawText(airport, x, y + 23 * density, paint)
        }
    }

    /**
     * An area's effective dates when they differ from the TFR's, which the
     * title already shows, plus its daily window if it has one.
     */
    private fun formatAreaTimes(shape: TfrShape, tfr: Tfr, schedules: List<TfrSchedule>, now: Long): List<String> {
        if (schedules.size > 1) return schedules.flatMap { it.description(activityBase, now) }
        val activity = activityBase
        val active = shape.activeTime
        val expire = shape.expireTime
        val lines = ArrayList<String>()
        if (TfrMapLabels.hasOwnDates(shape, tfr)) when {
            active != null && expire != null ->
                lines.add(TimeUtils.formatDateRange(activity, active, expire))
            active != null -> lines.add("From " + TimeUtils.formatDateTimeYear(activity, active))
            expire != null -> lines.add("Until " + TimeUtils.formatDateTimeYear(activity, expire))
        }
        schedules.label(activity, now)?.let(lines::add)
        return lines
    }

    companion object {
        private const val FILL_ALPHA = 0x40
        private const val OUTLINE_WIDTH_DP = 2f
        private const val SURFACE_OUTLINE_WIDTH_DP = 4f
        private const val ZOOM_PADDING_DP = 48f
        private const val TITLE_COLOR = Color.BLACK
        private const val LABEL_TEXT_SP = 14f
        private const val LABEL_HALO_DP = 3f
        private const val TITLE_MARGIN_DP = 12f
        // Name, type, altitudes and times, smaller than the NOTAM id
        private const val SMALL_SCALE = 0.85f

        private fun titleText(tfr: Tfr, time: String): CharSequence? {
            val id = tfr.notamId.orEmpty().trim()
            val name = tfr.name.orEmpty().trim()
            val text = SpannableStringBuilder()
            if (id.isNotEmpty()) text.appendLine(id, StyleSpan(Typeface.BOLD))
            if (name.isNotEmpty() && !name.equals(id, ignoreCase = true)) {
                text.appendLine(name, RelativeSizeSpan(SMALL_SCALE))
            }
            val type = titleCase(tfr.type.orEmpty().trim())
            if (type.isNotEmpty() && !type.equals(name, ignoreCase = true)) {
                text.appendLine(type, RelativeSizeSpan(SMALL_SCALE))
            }
            if (time.isNotEmpty()) text.appendLine(time, RelativeSizeSpan(SMALL_SCALE))
            return text.takeIf { it.isNotEmpty() }
        }

        private fun areaText(
            label: TfrMapLabels.Label,
            statuses: Map<TfrShape, TfrStatus>,
            times: (TfrShape) -> List<String>,
        ): CharSequence? {
            val text = SpannableStringBuilder()
            for (section in label.sections(statuses, times)) {
                section.name?.let { text.appendLine(it, StyleSpan(Typeface.BOLD)) }
                for (line in section.lines) text.appendLine(line, RelativeSizeSpan(SMALL_SCALE))
            }
            return text.takeIf { it.isNotEmpty() }
        }

        // Kept in capitals when title casing a TFR type
        private val ACRONYMS = setOf("VIP", "UAS")

        /** "SPACE OPERATIONS" as "Space Operations", keeping acronyms such as VIP. */
        private fun titleCase(text: String): String =
            text.split(Regex("(?<=[\\s/-])")).joinToString("") { word ->
                if (word.trim(' ', '/', '-').uppercase() in ACRONYMS) word.uppercase()
                else word.lowercase().replaceFirstChar { it.titlecase(Locale.US) }
            }

        private fun SpannableStringBuilder.appendLine(line: String, vararg spans: Any) {
            if (isNotEmpty()) append("\n")
            val start = length
            append(line)
            for (span in spans) setSpan(span, start, length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        }
    }

    /**
     * Draws text with a halo for contrast with the tiles: centered on [position]
     * when given, so it moves with the map, or else fixed at the top center.
     */
    private class MapLabel(
        text: CharSequence,
        private val metrics: DisplayMetrics,
        textColor: Int,
        private val position: GeoPoint? = null
    ) {
        private val bounds = RectF()
        private val fillLayout: StaticLayout
        private val haloLayout: StaticLayout
        private val point = Point()
        private val leader = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = textColor
            strokeWidth = metrics.density * 1.5f
            strokeCap = Paint.Cap.ROUND
        }

        val height get() = fillLayout.height

        init {
            val fill = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = textColor
                textSize = TypedValue.applyDimension(
                    TypedValue.COMPLEX_UNIT_SP, LABEL_TEXT_SP, metrics)
            }
            val halo = TextPaint(fill).apply {
                color = Color.WHITE
                style = Paint.Style.STROKE
                strokeJoin = Paint.Join.ROUND
                strokeWidth = LABEL_HALO_DP * metrics.density
            }
            // As wide as the screen allows inside the zoom padding, so text
            // wraps only when it must
            val maxWidth = metrics.widthPixels - (2 * ZOOM_PADDING_DP * metrics.density).toInt()
            val width = minOf(maxWidth, ceil(Layout.getDesiredWidth(text, fill)).toInt())
            fillLayout = layout(text, fill, width)
            haloLayout = layout(text, halo, width)
        }

        private fun layout(text: CharSequence, paint: TextPaint, width: Int) =
            StaticLayout.Builder.obtain(text, 0, text.length, paint, width)
                .setAlignment(Layout.Alignment.ALIGN_CENTER)
                .build()

        fun place(projection: Projection, occupied: List<RectF>): RectF {
            val x: Float
            val y: Float
            if (position != null) {
                projection.toPixels(position, point)
                x = point.x - fillLayout.width / 2f
                y = point.y - fillLayout.height / 2f
            } else {
                x = (projection.width - fillLayout.width) / 2f
                y = TITLE_MARGIN_DP * metrics.density
            }
            // Keep the label at its anchor unless it covers another label.
            val gap = LABEL_HALO_DP * metrics.density
            bounds.set(x, y, x + fillLayout.width, y + height)
            if (occupied.any { RectF.intersects(it, bounds) }) {
                var above = y
                var below = y
                var left = x
                var right = x
                val width = bounds.width()
                // Each pass clears at least one more obstruction in each direction.
                repeat(occupied.size) {
                    for (box in occupied) {
                        if (box.right > bounds.left && box.left < bounds.right) {
                            if (above < box.bottom && above + height > box.top) above = box.top - height - gap
                            if (below < box.bottom && below + height > box.top) below = box.bottom + gap
                        }
                        if (box.bottom > bounds.top && box.top < bounds.bottom) {
                            if (left < box.right && left + width > box.left) left = box.left - width - gap
                            if (right < box.right && right + width > box.left) right = box.right + gap
                        }
                    }
                }
                val top = if (above >= 0 && (y - above <= below - y || below + height > projection.height)) above else below
                val side = if (left >= 0 && (x - left <= right - x || right + width > projection.width)) left else right
                if (side >= 0 && side + width <= projection.width &&
                    kotlin.math.abs(x - side) - width / 2 < kotlin.math.abs(y - top) - height / 2f) {
                    bounds.offsetTo(side, y)
                } else {
                    bounds.offsetTo(x, top)
                }
            }
            return bounds
        }

        // A displaced label can land over a different area. Point back to its own outline.
        fun drawLeader(canvas: Canvas) {
            val x = point.x.toFloat()
            val y = point.y.toFloat()
            if (bounds.contains(x, y)) return
            val endX = x.coerceIn(bounds.left, bounds.right)
            val endY = y.coerceIn(bounds.top, bounds.bottom)
            val color = leader.color
            leader.color = Color.WHITE
            leader.strokeWidth = 3.5f * metrics.density
            canvas.drawLine(x, y, endX, endY, leader)
            canvas.drawCircle(x, y, 4f * metrics.density, leader)
            leader.color = color
            leader.strokeWidth = 1.5f * metrics.density
            canvas.drawLine(x, y, endX, endY, leader)
            canvas.drawCircle(x, y, 3f * metrics.density, leader)
        }

        fun draw(canvas: Canvas) {
            canvas.withTranslation(bounds.left, bounds.top) {
                haloLayout.draw(this)
                fillLayout.draw(this)
            }
        }
    }
}
