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
import android.os.Bundle
import android.text.Layout
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.StaticLayout
import android.text.TextPaint
import android.text.style.RelativeSizeSpan
import android.text.style.StyleSpan
import android.util.DisplayMetrics
import android.util.TypedValue
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.core.graphics.withTranslation
import androidx.core.content.ContextCompat
import androidx.core.os.BundleCompat
import com.nadmm.airports.ActivityBase
import com.nadmm.airports.FragmentBase
import com.nadmm.airports.R
import com.nadmm.airports.tfr.TfrList.Tfr
import com.nadmm.airports.tfr.TfrList.TfrShape
import com.nadmm.airports.utils.OsmMaps
import com.nadmm.airports.utils.TimeUtils
import org.osmdroid.util.BoundingBox
import org.osmdroid.util.GeoPoint
import org.osmdroid.util.constants.GeoConstants
import org.osmdroid.views.MapView
import org.osmdroid.views.Projection
import org.osmdroid.views.overlay.Overlay
import org.osmdroid.views.overlay.Polygon
import org.osmdroid.views.overlay.Polyline
import java.util.Locale
import kotlin.math.ceil

/** Draws the areas of a TFR on an OpenStreetMap map. */
class TfrMapFragment : FragmentBase() {
    private var mapView: MapView? = null
    private var tfr: Tfr? = null

    override fun onCreateView(
        inflater: LayoutInflater, container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View? {
        OsmMaps.configure(requireContext())
        val view = inflater.inflate(R.layout.tfr_map_view, container, false)
        mapView = view.findViewById<MapView>(R.id.tfr_map).also { OsmMaps.setUp(it) }
        return createContentView(view)
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        val map = mapView ?: return
        val tfr = BundleCompat.getSerializable(
            requireArguments(), TfrListActivity.EXTRA_TFR, Tfr::class.java
        )
        this.tfr = tfr

        if (tfr != null) TfrMapRenderer(map, activityBase).draw(TfrRow(tfr))
        OsmMaps.runUnderSystemBars(map)
        OsmMaps.showWhenOffline(map, viewLifecycleOwner)
        setFragmentContentShown(true)
    }

    override fun onResume() {
        super.onResume()
        mapView?.onResume()
        // The name is on the map, so the action bar shows where the TFR is
        tfr?.let { setActionBarSubtitle(it.formatLocation()) }
    }

    override fun onPause() {
        mapView?.onPause()
        super.onPause()
    }

    // The map takes every drag, so it never scrolls the toolbar away
    override val scrollsAppBar: Boolean
        get() = false

    override fun onDestroyView() {
        mapView?.onDetach()
        mapView = null
        super.onDestroyView()
    }
}

/** One renderer for the details tab, the nationwide list and an airport search. */
internal class TfrMapRenderer(private val map: MapView, private val activityBase: ActivityBase) {
    private val metrics = map.resources.displayMetrics
    private val density = metrics.density
    private val red = ContextCompat.getColor(map.context, R.color.red_700)
    private val blue = ContextCompat.getColor(map.context, R.color.blue_800)

    fun draw(
        selected: TfrRow,
        rows: List<TfrRow> = listOf(selected),
        airport: String? = null,
        center: GeoPoint? = null,
    ) {
        val bounds = mutableListOf<GeoPoint>()
        if (center != null) bounds.addAll(radiusRing(center))
        // Draw the selection last so coincident areas never obscure its outline.
        for (row in rows.sortedBy { it == selected }) {
            val shapes = row.shapes
            val focused = row == selected
            val surface = if (focused) shapes
                .filter { it.minAltitude?.feet == 0 }
                .minByOrNull(TfrMapLabels::area)
                ?.takeIf { inner -> shapes.any { TfrMapLabels.encloses(it, inner) } }
            else null
            for (shape in shapes.sortedBy { it === surface }) {
                val points = shape.latitudes.indices.map { GeoPoint(shape.latitudes[it], shape.longitudes[it]) }
                if (center != null || focused) bounds.addAll(points)
                val polygon = Polygon(map).apply {
                    setPoints(points)
                    outlinePaint.color = red
                    outlinePaint.strokeWidth = density * when {
                        shape === surface -> SURFACE_OUTLINE_WIDTH_DP
                        focused -> OUTLINE_WIDTH_DP
                        else -> 1f
                    }
                    fillPaint.color = if (focused) Color.argb(FILL_ALPHA, Color.red(red),
                        Color.green(red), Color.blue(red)) else Color.TRANSPARENT
                    infoWindow = null
                }
                map.overlays.add(polygon)
            }
        }
        val tfr = selected.tfr
        val title = titleText(tfr, tfr.formatTimeRange(activityBase))
            ?.let { MapLabel(it, metrics, TITLE_COLOR) }
        val labels = TfrMapLabels.place(selected.shapes).mapNotNull { label ->
            val text = areaText(label) { formatAreaTimes(it, tfr) } ?: return@mapNotNull null
            MapLabel(text, metrics, LABEL_COLOR, GeoPoint(label.latitude, label.longitude))
        }
        val marker = if (center != null && airport != null) AirportMarker(center, airport) else null
        map.overlays.add(object : Overlay() {
            private val occupied = mutableListOf<RectF>()

            override fun draw(canvas: Canvas, projection: Projection) {
                occupied.clear()
                marker?.let { occupied.add(it.draw(canvas, projection)) }
                title?.let { occupied.add(it.draw(canvas, projection, emptyList())) }
                for (label in labels) occupied.add(label.draw(canvas, projection, occupied))
            }
        })
        OsmMaps.addScaleAndAttribution(map)
        if (bounds.isEmpty()) return
        val box = BoundingBox.fromGeoPointsSafe(bounds)
        map.addOnFirstLayoutListener { _, _, _, _, _ ->
            val titleHeight = (title?.height ?: 0) + 2 * TITLE_MARGIN_DP * density
            val margin = if (center == null) maxOf(ZOOM_PADDING_DP * density, titleHeight) else 32 * density
            val padding = minOf(margin.toInt(), minOf(map.width, map.height) / 3)
            map.zoomToBoundingBox(box, false, padding)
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
        private val bounds = RectF()
        private val point = Point()
        private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textAlign = Paint.Align.CENTER
            textSize = 14 * density
            isFakeBoldText = true
        }

        fun draw(canvas: Canvas, projection: Projection): RectF {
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
            val halfWidth = paint.measureText(airport) / 2 + 3 * density
            bounds.set(x - halfWidth, y - 10 * density, x + halfWidth, y + 28 * density)
            return bounds
        }
    }

    /**
     * An area's effective dates when they differ from the TFR's, which the
     * title already shows, plus its daily window if it has one.
     */
    private fun formatAreaTimes(shape: TfrShape, tfr: Tfr): List<String> {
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
        TfrMapLabels.dailyWindow(shape)?.let { (start, end) ->
            lines.add("Daily " + TfrAreaFormat.formatTimeOfDayRange(activity, start, end))
        }
        return lines
    }

    companion object {
        private const val FILL_ALPHA = 0x40
        private const val OUTLINE_WIDTH_DP = 2f
        private const val SURFACE_OUTLINE_WIDTH_DP = 4f
        private const val ZOOM_PADDING_DP = 48f
        private val LABEL_COLOR = Color.rgb(0xB7, 0x1C, 0x1C)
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

        /**
         * The altitudes of the areas under a label, each followed by the times
         * [times] gives for its areas. Areas sharing an outline are stacked, so
         * the highest come first, and areas at the same altitudes but different
         * times share the altitude line.
         */
        private fun areaText(
            label: TfrMapLabels.Label, times: (TfrShape) -> List<String>
        ): CharSequence? {
            val text = SpannableStringBuilder()
            label.shapes
                .sortedWith(compareByDescending<TfrShape> {
                    it.maxAltitude?.feet ?: it.minAltitude?.feet ?: 0
                }.thenBy { it.activeTime ?: 0L })
                .groupBy { TfrMapLabels.formatAltitudeRange(it) }
                .forEach { (altitude, shapes) ->
                    altitude?.let { text.appendLine(it, RelativeSizeSpan(SMALL_SCALE)) }
                    shapes.flatMap(times).distinct().forEach {
                        text.appendLine(it, RelativeSizeSpan(SMALL_SCALE))
                    }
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

        fun draw(canvas: Canvas, projection: Projection, occupied: List<RectF>): RectF {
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
            // Keep the label at its anchor unless it covers the airport or another label.
            val gap = LABEL_HALO_DP * metrics.density
            bounds.set(x, y, x + fillLayout.width, y + height)
            if (occupied.any { RectF.intersects(it, bounds) }) {
                var above = y
                var below = y
                // Each pass clears at least one more obstruction in either direction.
                repeat(occupied.size) {
                    for (box in occupied) {
                        if (box.right <= bounds.left || box.left >= bounds.right) continue
                        if (above < box.bottom && above + height > box.top) above = box.top - height - gap
                        if (below < box.bottom && below + height > box.top) below = box.bottom + gap
                    }
                }
                bounds.offsetTo(x, if (above >= 0 && y - above <= below - y) above else below)
            }
            canvas.withTranslation(bounds.left, bounds.top) {
                haloLayout.draw(this)
                fillLayout.draw(this)
            }
            return bounds
        }
    }
}
