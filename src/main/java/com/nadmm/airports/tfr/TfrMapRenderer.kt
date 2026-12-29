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

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.Point
import android.graphics.Typeface
import android.text.Layout
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.StaticLayout
import android.text.TextPaint
import android.text.style.RelativeSizeSpan
import android.text.style.StyleSpan
import android.text.style.UnderlineSpan
import android.util.DisplayMetrics
import android.util.TypedValue
import android.view.MotionEvent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.core.content.ContextCompat
import androidx.core.graphics.withTranslation
import com.nadmm.airports.ActivityBase
import com.nadmm.airports.R
import com.nadmm.airports.tfr.TfrList.Tfr
import com.nadmm.airports.tfr.TfrList.TfrArea
import com.nadmm.airports.tfr.TfrList.TfrShape
import com.nadmm.airports.ui.map.FacilityMapState
import com.nadmm.airports.ui.map.MapCameraController
import com.nadmm.airports.ui.map.actionBounds
import com.nadmm.airports.ui.map.mapBounds
import com.nadmm.airports.ui.map.mapLabelLeft
import com.nadmm.airports.utils.OsmMaps
import com.nadmm.airports.utils.TimeUtils
import java.util.Locale
import kotlin.math.ceil
import kotlin.math.log2
import org.osmdroid.util.GeoPoint
import org.osmdroid.util.TileSystem
import org.osmdroid.util.constants.GeoConstants
import org.osmdroid.views.MapView
import org.osmdroid.views.Projection
import org.osmdroid.views.overlay.Overlay
import org.osmdroid.views.overlay.Polygon
import org.osmdroid.views.overlay.Polyline

internal fun Context.tfrAreaColor(status: TfrStatus): Int = when (status) {
    TfrStatus.ACTIVE -> getColor(R.color.red_700)
    TfrStatus.UPCOMING -> getColor(R.color.tfr_upcoming)
    TfrStatus.CHECK -> getColor(R.color.tfr_check_schedule)
    TfrStatus.EXPIRED -> Color.GRAY
}

/** One renderer for the details tab, the nationwide list and an airport search. */
internal class TfrMapRenderer(private val map: MapView, private val activityBase: ActivityBase) {
    private val metrics = map.resources.displayMetrics
    private val density = metrics.density
    private val blue = ContextCompat.getColor(map.context, R.color.blue_800)
    private var overview: TfrOverviewOverlay? = null
    private var fitRequest = -1
    private var ring = emptyList<GeoPoint>()
    private var detail: DetailLabels? = null
    private var detailCamera: MapCameraController? = null

    fun updateDetail(now: Long, focused: TfrArea?) {
        detail?.update(now, focused)
        detailCamera?.update()
    }

    fun updateOverview(state: TfrMapState, selected: TfrHit?, now: Long) {
        val overlay = overview ?: return
        overlay.update(selected, now)
        if (fitRequest == state.fitRequest) return
        fitRequest = state.fitRequest
        if (map.isLaidOut) position(overlay, state.camera)
    }

    private fun position(overlay: TfrOverviewOverlay, camera: TfrCamera?) {
        if (map.width == 0 || map.height == 0) return
        // Recenter in place. Only gestures should save a manual camera or clear the selection.
        map.removeMapListener(overlay)
        map.minZoomLevel = log2(maxOf(map.width, map.height).toDouble() / TileSystem.getTileSize())
        if (camera != null) {
            map.controller.setZoom(camera.zoom)
            map.controller.setCenter(camera.center)
        } else {
            fit(ring + overlay.visiblePoints())
        }
        map.addMapListener(overlay)
    }

    private fun fit(bounds: List<GeoPoint>) {
        val box = mapBounds(bounds) ?: return
        val margin = minOf((32 * density).toInt(), minOf(map.width, map.height) / 4)
        map.zoomToBoundingBox(box, false, margin)
    }

    fun drawOverview(rows: List<TfrRow>, airport: String?, center: GeoPoint?, state: TfrMapState) {
        if (center != null) ring = radiusRing(center)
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
        map.setVerticalMapRepetitionEnabled(false)
        val tiles = MapView.getTileSystem()
        map.setScrollableAreaLimitLatitude(tiles.maxLatitude, tiles.minLatitude, 0)
        map.addOnLayoutChangeListener { _, left, top, right, bottom, oldLeft, oldTop, oldRight, oldBottom ->
            // The search, filters and offline strip can resize a restored map after its first layout.
            val first = oldRight == oldLeft || oldBottom == oldTop
            val resized = right - left != oldRight - oldLeft || bottom - top != oldBottom - oldTop
            if (first || (resized && state.camera == null)) position(overlay, state.camera)
        }
    }

    fun drawDetail(selected: TfrRow, state: FacilityMapState, onAreas: (List<TfrArea>) -> Unit) {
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
        val labels = DetailLabels(selected, polygons, title, onAreas)
        detail = labels
        map.overlays.add(labels)
        val box = mapBounds(bounds) ?: return
        detailCamera = MapCameraController(map, state) {
            val titleHeight = (title?.height ?: 0) + 2 * TITLE_MARGIN_DP * density
            val margin = maxOf(ZOOM_PADDING_DP * density, titleHeight)
            val padding = minOf(margin.toInt(), minOf(map.width, map.height) / 3)
            val target = labels.focused?.let { area ->
                mapBounds(tfr.shapesFor(area).flatMap { shape ->
                    shape.latitudes.indices.map { GeoPoint(shape.latitudes[it], shape.longitudes[it]) }
                })
            }
            map.zoomToBoundingBox(target ?: box, false, padding)
        }
    }

    /** Keep geometry, label positions and camera intact across time changes. */
    private inner class DetailLabels(
        row: TfrRow,
        private val polygons: Map<List<TfrShape>, Polygon>,
        private val title: MapLabel?,
        private val onAreas: (List<TfrArea>) -> Unit,
    ) : Overlay() {
        private val tfr = row.tfr
        private val footprints = row.shapes.map { TfrFootprint(row, it) }
        private val schedules = polygons.keys.flatten().associateWith { tfr.schedules(it) }
        private val positions = TfrMapLabels.place(schedules.keys.toList())
        private var labels = emptyList<MapLabel>()
        private var visible = emptyList<MapLabel>()
        private var displayedTime: Long? = null
        var focused: TfrArea? = null
            private set

        fun update(now: Long, area: TfrArea?) {
            if (displayedTime == now && focused == area) return
            displayedTime = now
            focused = area
            val statuses = schedules.mapValues { it.value.timingAt(now).status }
            for ([group, polygon] in polygons) {
                val highlight = area != null && group.any { it.area === area }
                val color = map.context.tfrAreaColor(group.minOf { statuses.getValue(it) })
                polygon.outlinePaint.color = color
                // The thicker outline is reserved for the surface area, even during selection.
                polygon.fillPaint.color = color
                polygon.fillPaint.alpha = if (highlight) FOCUSED_ALPHA else FILL_ALPHA
            }
            labels = positions.mapNotNull { label ->
                val text = areaText(label, statuses, area?.label) { shape ->
                    formatAreaTimes(shape, tfr, schedules.getValue(shape), now)
                } ?: return@mapNotNull null
                val color = map.context.tfrAreaColor(label.shapes.minOf { statuses.getValue(it) })
                MapLabel(text, metrics, color, GeoPoint(label.latitude, label.longitude), label.shapes.linkedAreas())
            }
            map.invalidate()
        }

        override fun onSingleTapConfirmed(e: MotionEvent, mapView: MapView): Boolean {
            val point = Offset(e.x, e.y)
            if (point in map.actionBounds() || title?.bounds?.contains(point) == true) return false
            val label = visible.lastOrNull { point in it.bounds }
            val matches = label?.areas ?: run {
                for (area in footprints) area.project(map.projection)
                footprints.areasAt(e.x, e.y, 8 * density)
            }
            if (matches.isEmpty()) return false
            onAreas(matches)
            return true
        }

        override fun draw(canvas: Canvas, projection: Projection) {
            val safe = OsmMaps.safeArea(map)
            val wide = safe.width > safe.height
            val margin = TITLE_MARGIN_DP * density
            val halo = LABEL_HALO_DP * density
            val buttons = map.actionBounds().inflate(halo)
            title?.let {
                val x = safe.left + if (wide && it.width + 2 * margin <= safe.width / 2) margin
                    else (safe.width - it.width) / 2
                it.bounds = Rect(x, margin, x + it.width, margin + it.height)
            }
            for (label in labels) label.project(projection)
            // A focused area can move other anchors outside the viewport. Don't show clipped fragments.
            visible = labels.filter { it.bounds.center in safe }
            val available = Rect(safe.left + margin, margin, safe.right - margin,
                safe.bottom - SCALE_MARGIN_DP * density - halo)
            val boxes = TfrMapLabels.layout(
                visible.map { it.bounds }, safe, available, title?.bounds?.inflate(halo), buttons, halo, margin,
            )
            visible.forEachIndexed { index, label ->
                label.bounds = boxes[index]
                label.drawLeader(canvas)
            }
            title?.draw(canvas)
            for (label in visible) label.draw(canvas)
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
            val baseline = y + 23 * density
            val width = paint.measureText(airport)
            val left = mapLabelLeft(
                x, width, baseline + paint.ascent(), baseline + paint.descent(),
                OsmMaps.safeArea(map), map.actionBounds().inflate(3 * density),
            ) ?: return
            paint.color = Color.WHITE
            paint.style = Paint.Style.STROKE
            paint.strokeWidth = 3 * density
            canvas.drawText(airport, left + width / 2, baseline, paint)
            paint.style = Paint.Style.FILL
            paint.color = blue
            canvas.drawText(airport, left + width / 2, baseline, paint)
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
        private const val FOCUSED_ALPHA = 0x70
        private const val OUTLINE_WIDTH_DP = 2f
        private const val SURFACE_OUTLINE_WIDTH_DP = 4f
        private const val ZOOM_PADDING_DP = 48f
        private const val TITLE_COLOR = Color.BLACK
        private const val LABEL_TEXT_SP = 14f
        private const val LABEL_HALO_DP = 3f
        private const val TITLE_MARGIN_DP = 12f
        private const val SCALE_MARGIN_DP = 36f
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
            selected: String?,
            times: (TfrShape) -> List<String>,
        ): CharSequence? {
            val text = SpannableStringBuilder()
            for (section in label.sections(statuses, times)) {
                section.name?.let {
                    if (it == selected) text.appendLine(it, StyleSpan(Typeface.BOLD), UnderlineSpan())
                    else text.appendLine(it, StyleSpan(Typeface.BOLD))
                }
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
     * when given, so it moves with the map, or else fixed at the top.
     */
    private class MapLabel(
        text: CharSequence,
        private val metrics: DisplayMetrics,
        textColor: Int,
        private val position: GeoPoint? = null,
        val areas: List<TfrArea> = emptyList(),
    ) {
        var bounds = Rect.Zero
        private val fillLayout: StaticLayout
        private val haloLayout: StaticLayout
        private val point = Point()
        private val leader = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = textColor
            strokeWidth = metrics.density * 1.5f
            strokeCap = Paint.Cap.ROUND
        }

        val width get() = fillLayout.width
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
            val width = minOf(maxWidth, ceil(Layout.getDesiredWidth(text, fill)).toInt()).coerceAtLeast(1)
            fillLayout = layout(text, fill, width)
            haloLayout = layout(text, halo, width)
        }

        private fun layout(text: CharSequence, paint: TextPaint, width: Int) =
            StaticLayout.Builder.obtain(text, 0, text.length, paint, width)
                .setAlignment(Layout.Alignment.ALIGN_CENTER)
                .build()

        fun project(projection: Projection) {
            projection.toPixels(checkNotNull(position), point)
            val x = point.x - width / 2f
            val y = point.y - height / 2f
            bounds = Rect(x, y, x + width, y + height)
        }

        // A displaced label can land over a different area. Point back to its own outline.
        fun drawLeader(canvas: Canvas) {
            val x = point.x.toFloat()
            val y = point.y.toFloat()
            if (x in bounds.left..bounds.right && y in bounds.top..bounds.bottom) return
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
