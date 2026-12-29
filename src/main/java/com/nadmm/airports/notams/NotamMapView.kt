/*
 * FlightIntel for Pilots
 *
 * Copyright 2011-2026 Nadeem Hasan <nhasan@nadmm.com>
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

package com.nadmm.airports.notams

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.Point
import android.graphics.Typeface
import android.location.Location
import android.util.TypedValue
import android.view.MotionEvent
import androidx.compose.ui.geometry.Rect
import androidx.core.content.ContextCompat
import com.nadmm.airports.R
import com.nadmm.airports.ui.map.FacilityMapState
import com.nadmm.airports.ui.map.MapCameraController
import com.nadmm.airports.ui.map.MapContainer
import com.nadmm.airports.ui.map.actionBounds
import com.nadmm.airports.ui.map.mapLabelLeft
import com.nadmm.airports.ui.map.obstacleLabelLeft
import com.nadmm.airports.utils.GeoUtils
import com.nadmm.airports.utils.OsmMaps
import java.util.Locale
import kotlin.math.cos
import org.osmdroid.util.BoundingBox
import org.osmdroid.util.GeoPoint
import org.osmdroid.views.MapView
import org.osmdroid.views.Projection
import org.osmdroid.views.overlay.Overlay
import org.osmdroid.views.overlay.Polygon
import org.osmdroid.views.overlay.Polyline

/** The map owns its overlays. Recomposition, opening a sheet and the live clock leave them alone. */
@SuppressLint("ViewConstructor") // AndroidView supplies the selected notice and camera.
internal class NotamMapView(
    context: Context,
    state: FacilityMapState,
    private val item: NotamItem,
    private val airport: NotamReference?,
    private val stated: StatedReference?,
    private val showNotice: () -> Unit,
) : MapContainer(context) {
    private val notamColor = ContextCompat.getColor(context, R.color.red_700)
    private val fit = ArrayList<GeoPoint>()
    private val occupied = ArrayList<Rect>()
    private var references = emptyList<GeoPoint>()
    private val referencesAt: Int
    private var referencesDrawn = false
    private val camera = MapCameraController(map, state) { zoomTo(map, fit) }

    init {
        map.setVerticalMapRepetitionEnabled(false)
        // Reserve the blue dots before placing the obstacle height. The reference labels
        // then fit around both, with the distance last. Positions change on every pan.
        map.overlays.add(object : Overlay() {
            private val point = Point()
            private val gap = 9 * resources.displayMetrics.density
            override fun draw(canvas: Canvas, projection: Projection) {
                occupied.clear()
                for (reference in references) {
                    projection.toPixels(reference, point)
                    occupied += Rect(point.x - gap, point.y - gap, point.x + gap, point.y + gap)
                }
            }
        })
        drawNotice()
        referencesAt = map.overlays.size
    }

    fun show(resolved: Boolean, named: NotamReference?) {
        val addReferences = resolved && !referencesDrawn
        if (addReferences) {
            referencesDrawn = true
            references = drawReferences(map, referencesAt, item.shapes, airport, named, stated)
            fit += references
            map.invalidate()
        }
        camera.update(boundsChanged = addReferences)
    }

    private fun drawNotice() {
        val shapes = item.shapes
        val obstacle = item.subject == NotamSubject.OBSTACLES
        val height = if (obstacle && shapes.size == 1) NotamGeometry.obstacleHeights(item.text) else null
        val heights = height?.let { [msl, agl] -> String.format(Locale.US, "%,d' (%,d')", msl, agl) }
        val tall = (height?.second ?: 0) >= TALL_AGL_FT
        val metrics = resources.displayMetrics
        val density = metrics.density

        // What the map fits, the NOTAM's outline or points
        // Areas first, so lines and points show over them
        for (shape in shapes.sortedBy { it is NotamShape.Line || it is NotamShape.Point }) when (shape) {
            is NotamShape.Circle -> {
                val outline = Polygon.pointsAsCircle(shape.center.geoPoint(), shape.radiusNm * METERS_PER_NM)
                map.overlays.add(area(map, outline))
                fit += outline
            }
            is NotamShape.Area -> {
                val corners = shape.corners.map { it.geoPoint() }
                map.overlays.add(area(map, corners))
                fit += corners
            }
            is NotamShape.Line -> {
                val points = shape.points.map { it.geoPoint() }
                map.overlays.add(Polyline(map).apply {
                    setPoints(points)
                    outlinePaint.color = notamColor
                    outlinePaint.strokeWidth = LINE_WIDTH_DP * density
                    // osmdroid multiplies the stroke width by both density and this factor.
                    setDensityMultiplier(NOTAM_TAP_RADIUS_DP / outlinePaint.strokeWidth)
                    setOnClickListener { _, _, _ -> openNotice() }
                    infoWindow = null
                })
                fit += points
            }
            is NotamShape.Point -> {
                val point = shape.position.geoPoint()
                map.overlays.add(
                    if (obstacle) ObstacleSymbolOverlay(map, point, notamColor, heights, tall, density,
                        metrics.scaledDensity(), occupied, showNotice)
                    else PointOverlay(map, point, notamColor, null, density, metrics.scaledDensity(), occupied, showNotice)
                )
                fit += point
            }
        }
    }

    /**
     * Draws the airport, when it's near, and how far and which way the NOTAM
     * is from what it's measured from: the point it [named], at the
     * [stated] position, else the airport, with a dashed line under the rest.
     * Returns the points drawn, for the map to fit.
     */
    private fun drawReferences(
        map: MapView, at: Int, shapes: List<NotamShape>, airport: NotamReference?, named: NotamReference?,
        stated: StatedReference?,
    ): List<GeoPoint> {
        val metrics = resources.displayMetrics
        val density = metrics.density
        val referenceColor = ContextCompat.getColor(context, R.color.blue_800)
        var index = at
        var distance: TextOverlay? = null
        val drawn = ArrayList<GeoPoint>()
        val nearAirport = airport?.takeIf { NotamGeometry.near(it.position, shapes) }
        val from = named ?: nearAirport
        val target = if (named != null) stated?.position else NotamGeometry.middle(shapes)
        if (from != null && target != null) {
            val nm = NotamGeometry.distanceNm(from.position, target)
            if (nm >= MIN_OFFSET_NM) {
                val location = Location("").apply {
                    latitude = from.position.latitude
                    longitude = from.position.longitude
                }
                val heading = GeoUtils.applyDeclination(
                    NotamGeometry.bearing(from.position, target), GeoUtils.getMagneticDeclination(location).toDouble(),
                )
                val short = String.format(Locale.US, "%.1f NM %s", nm, GeoUtils.getCardinalDirection(heading.toFloat()))
                map.overlays.add(0, Polyline(map).apply {
                    setPoints(listOf(from.position.geoPoint(), target.geoPoint()))
                    // Lighter than the airport and the label, so the line stays in the background
                    outlinePaint.color = ContextCompat.getColor(context, R.color.dashed_line)
                    outlinePaint.strokeWidth = OFFSET_LINE_DP * density
                    outlinePaint.pathEffect = DashPathEffect(floatArrayOf(8 * density, 6 * density), 0f)
                    infoWindow = null
                })
                index++
                val halfway = GeoPoint((from.position.latitude + target.latitude) / 2,
                    NotamGeometry.meanLongitude(listOf(from.position.longitude, target.longitude)))
                distance = TextOverlay(map, halfway, short, referenceColor, density, metrics.scaledDensity(), occupied)
            }
        }
        // The navaid or other airport it's measured from, and the airport asked about
        for (reference in listOfNotNull(from, nearAirport).distinctBy { it.position }) {
            map.overlays.add(index++, PointOverlay(
                map, reference.position.geoPoint(), referenceColor, reference.name, density, metrics.scaledDensity(), occupied,
            ))
            drawn += reference.position.geoPoint()
        }
        distance?.let { map.overlays.add(index, it) }
        return drawn
    }

    /** Fit the NOTAM and the reference points actually drawn on the map. */
    private fun zoomTo(map: MapView, fit: List<GeoPoint>) {
        if (fit.isEmpty()) return
        val north = fit.maxOf { it.latitude }
        val south = fit.minOf { it.latitude }
        val center = (north + south) / 2
        val minDegrees = MIN_SPAN_NM / 60
        val halfLat = maxOf(north - south, minDegrees) / 2
        val scale = cos(Math.toRadians(center)).coerceAtLeast(0.01)
        val [west, east] = NotamGeometry.mapLongitudes(fit.map { it.longitude }, minDegrees / scale)
        val box = BoundingBox(center + halfLat, east, center - halfLat, west).increaseByScale(1 + 2 * MARGIN)
        val padding = minOf((ZOOM_PADDING_DP * resources.displayMetrics.density).toInt(), minOf(map.width, map.height) / 4)
        map.zoomToBoundingBox(box, false, padding)
    }

    private fun area(map: MapView, points: List<GeoPoint>) = Polygon(map).apply {
        setPoints(points)
        outlinePaint.color = notamColor
        outlinePaint.strokeWidth = OUTLINE_WIDTH_DP * resources.displayMetrics.density
        fillPaint.color = Color.argb(FILL_ALPHA, Color.red(notamColor), Color.green(notamColor), Color.blue(notamColor))
        setOnClickListener { _, _, _ -> openNotice() }
        infoWindow = null
    }

    private fun openNotice(): Boolean {
        showNotice()
        return true
    }

    /** [text] centered on [position], with a halo for contrast with the tiles */
    private class TextOverlay(
        private val map: MapView,
        private val position: GeoPoint,
        private val text: String,
        color: Int,
        density: Float,
        scaledDensity: Float,
        private val occupied: MutableList<Rect>,
    ) : Overlay() {
        private val point = Point()
        private val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            this.color = color
            textSize = LABEL_SP * scaledDensity
            textAlign = Paint.Align.CENTER
            typeface = Typeface.DEFAULT_BOLD
        }
        private val halo = Paint(fill).apply {
            this.color = Color.WHITE
            style = Paint.Style.STROKE
            strokeJoin = Paint.Join.ROUND
            strokeWidth = HALO_DP * density
        }

        override fun draw(canvas: Canvas, projection: Projection) {
            projection.toPixels(position, point)
            map.drawReference(canvas, point, text, fill, halo, occupied, centered = true)
        }

        private companion object {
            const val LABEL_SP = 13f
            const val HALO_DP = 3f
        }
    }

    /** A dot at [position], with [label] above it when given */
    private class PointOverlay(
        private val map: MapView,
        private val position: GeoPoint,
        color: Int,
        private val label: String?,
        private val density: Float,
        scaledDensity: Float,
        private val occupied: MutableList<Rect>,
        showNotice: (() -> Unit)? = null,
    ) : Overlay() {
        // The same overlay draws blue reference points, which have no action.
        private val target = showNotice?.let { NotamSymbolTarget(density, it) }
        private val point = Point()
        private val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = color }
        private val ring = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            this.color = Color.WHITE
            style = Paint.Style.STROKE
            strokeWidth = RING_DP * density
        }
        private val text = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            this.color = color
            textSize = LABEL_SP * scaledDensity
            textAlign = Paint.Align.CENTER
            typeface = Typeface.DEFAULT_BOLD
        }
        private val halo = Paint(text).apply {
            this.color = Color.WHITE
            style = Paint.Style.STROKE
            strokeJoin = Paint.Join.ROUND
            strokeWidth = RING_DP * density
        }

        override fun draw(canvas: Canvas, projection: Projection) {
            projection.toPixels(position, point)
            val x = point.x.toFloat()
            val y = point.y.toFloat()
            target?.place(x, y)
            val radius = DOT_DP * density
            canvas.drawCircle(x, y, radius, fill)
            canvas.drawCircle(x, y, radius, ring)
            if (label != null) {
                map.drawReference(canvas, point, label, text, halo, occupied, centered = false)
            } else {
                occupied += Rect(x - radius, y - radius, x + radius, y + radius).inflate(3f * density)
            }
        }

        override fun onSingleTapConfirmed(e: MotionEvent, mapView: MapView): Boolean =
            target?.tap(e.x, e.y) == true

        private companion object {
            const val DOT_DP = 6f
            const val RING_DP = 2f
            const val LABEL_SP = 13f
        }
    }

    /**
     * The FAA chart's obstacle symbol, a narrow inverted V with a dot at its
     * base on [position], taller when [tall], 1,000 ft AGL or more; with
     * [heights] to its right, MSL with AGL in parentheses, 1,126' (999'),
     * as the obstacles screen gives them.
     * No rays for lights: obstacle NOTAMs are mostly about lights that are out.
     */
    private class ObstacleSymbolOverlay(
        private val map: MapView,
        private val position: GeoPoint,
        // Not "color": in a Paint().apply { }, that would be the paint's own
        private val symbolColor: Int,
        private val heights: String?,
        private val tall: Boolean,
        private val density: Float,
        scaledDensity: Float,
        private val occupied: MutableList<Rect>,
        showNotice: () -> Unit,
    ) : Overlay() {
        private val target = NotamSymbolTarget(density, showNotice)
        private val point = Point()
        private val path = android.graphics.Path()
        private val line = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = symbolColor
            style = Paint.Style.STROKE
            strokeWidth = LINE_DP * density
            strokeJoin = Paint.Join.ROUND
            strokeCap = Paint.Cap.ROUND
        }
        private val halo = Paint(line).apply {
            color = Color.WHITE
            strokeWidth = (LINE_DP + 2 * HALO_DP) * density
        }
        private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
        private val text = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = symbolColor
            textSize = LABEL_SP * scaledDensity
            typeface = Typeface.DEFAULT_BOLD
        }
        private val textHalo = Paint(text).apply {
            color = Color.WHITE
            style = Paint.Style.STROKE
            strokeJoin = Paint.Join.ROUND
            strokeWidth = 2 * HALO_DP * density
        }

        override fun draw(canvas: Canvas, projection: Projection) {
            projection.toPixels(position, point)
            val x = point.x.toFloat()
            val y = point.y.toFloat()
            val height = (if (tall) TALL_HEIGHT_DP else HEIGHT_DP) * density
            val half = height * WIDTH_RATIO
            path.reset()
            path.moveTo(x - half, y)
            path.lineTo(x, y - height)
            path.lineTo(x + half, y)
            canvas.drawPath(path, halo)
            canvas.drawPath(path, line)
            val dot = DOT_DP * density
            fill.color = Color.WHITE
            canvas.drawCircle(x, y, dot + HALO_DP * density, fill)
            fill.color = symbolColor
            canvas.drawCircle(x, y, dot, fill)
            val middle = y - height / 2
            occupied += Rect(x - half, y - height, x + half, y + dot).inflate(3f * density)
            if (heights == null) {
                target.place(x, middle)
            } else {
                val gap = LABEL_GAP_DP * density
                val width = text.measureText(heights)
                val baseline = middle - (text.ascent() + text.descent()) / 2
                val left = obstacleLabelLeft(x, half + gap, width, baseline + text.ascent(), baseline + text.descent(),
                    OsmMaps.safeArea(map), map.actionBounds().inflate(gap), occupied)
                if (left == null) {
                    target.place(x, middle)
                    return
                }
                target.place(x, middle, left, width)
                occupied += Rect(left, baseline + text.ascent(), left + width, baseline + text.descent()).inflate(3f * density)
                canvas.drawText(heights, left, baseline, textHalo)
                canvas.drawText(heights, left, baseline, text)
            }
        }

        override fun onSingleTapConfirmed(e: MotionEvent, mapView: MapView): Boolean = target.tap(e.x, e.y)

        private companion object {
            // The nearby obstacles map's symbol, at the size it gives the tallest
            const val HEIGHT_DP = 14f * 1.6f
            const val TALL_HEIGHT_DP = 20f * 1.6f
            const val WIDTH_RATIO = 0.3f
            const val LINE_DP = 3f
            const val HALO_DP = 1.5f
            const val DOT_DP = 3f
            const val LABEL_SP = 14f
            const val LABEL_GAP_DP = 6f
        }
    }

    private companion object {
        /** Closer than this, the NOTAM is at the airport: no distance or direction */
        const val MIN_OFFSET_NM = 0.5
        const val OFFSET_LINE_DP = 2f

        /** As on the chart, a taller symbol from this height AGL, in feet */
        const val TALL_AGL_FT = 1000

        const val METERS_PER_NM = 1852.0
        // At least this much around a lone point, so the map doesn't zoom all the way in
        const val MIN_SPAN_NM = 2.0
        // Each side, as a share of what the map fits
        const val MARGIN = 0.15f
        const val FILL_ALPHA = 0x40
        const val OUTLINE_WIDTH_DP = 2f
        const val LINE_WIDTH_DP = 4f
        const val ZOOM_PADDING_DP = 48f

        fun MapView.drawReference(
            canvas: Canvas, point: Point, text: String, paint: Paint, halo: Paint,
            occupied: MutableList<Rect>, centered: Boolean,
        ) {
            val density = resources.displayMetrics.density
            val bounds = notamReferenceLabel(
                point.x.toFloat(), point.y.toFloat(), paint.measureText(text), paint.descent() - paint.ascent(),
                density, centered, OsmMaps.safeArea(this), actionBounds().inflate(3 * density), occupied,
            ) ?: return
            occupied += bounds.inflate(3 * density)
            val baseline = bounds.top - paint.ascent()
            canvas.drawText(text, bounds.center.x, baseline, halo)
            canvas.drawText(text, bounds.center.x, baseline, paint)
        }

        fun NotamPosition.geoPoint() = GeoPoint(latitude, longitude)

        fun android.util.DisplayMetrics.scaledDensity() =
            TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, 1f, this)
    }
}

internal const val NOTAM_TAP_RADIUS_DP = 24f

/** Give the airport name and distance distinct lines when a short offset puts them on top of each other. */
internal fun notamReferenceLabel(
    x: Float, y: Float, width: Float, height: Float, density: Float, centered: Boolean,
    safe: Rect, buttons: Rect, occupied: List<Rect>,
): Rect? {
    fun candidate(top: Float): Rect? {
        if (top < safe.top || top + height > safe.bottom) return null
        val left = mapLabelLeft(x, width, top, top + height, safe, buttons) ?: return null
        val bounds = Rect(left, top, left + width, top + height)
        return bounds.takeUnless { occupied.any(it::overlaps) }
    }
    val gap = 10 * density
    return if (centered) candidate(y - height / 2) ?: candidate(y + gap) ?: candidate(y - gap - height)
        ?: candidate(y + gap + height / 2)
    else candidate(y - gap - height) ?: candidate(y + gap)
}

/** A 48 dp target around the drawn symbol, extended to the label on whichever side it fits. */
internal class NotamSymbolTarget(density: Float, private val showNotice: () -> Unit) {
    private val radius = NOTAM_TAP_RADIUS_DP * density
    private var left = Float.NaN
    private var right = Float.NaN
    private var centerY = Float.NaN

    fun place(x: Float, y: Float, labelLeft: Float = x, labelWidth: Float = 0f) {
        left = minOf(x - radius, labelLeft)
        right = maxOf(x + radius, labelLeft + labelWidth)
        centerY = y
    }

    fun tap(x: Float, y: Float): Boolean {
        if (x !in left..right || y !in centerY - radius..centerY + radius) return false
        showNotice()
        return true
    }
}
