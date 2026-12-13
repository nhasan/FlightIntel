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

package com.nadmm.airports.notams

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Point
import android.graphics.Typeface
import android.os.Bundle
import android.util.TypedValue
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.core.os.BundleCompat
import com.nadmm.airports.FragmentBase
import com.nadmm.airports.R
import com.nadmm.airports.utils.OsmMaps
import org.osmdroid.util.BoundingBox
import org.osmdroid.util.GeoPoint
import org.osmdroid.views.MapView
import org.osmdroid.views.Projection
import org.osmdroid.views.overlay.Overlay
import org.osmdroid.views.overlay.Polygon
import org.osmdroid.views.overlay.Polyline
import java.util.Locale
import kotlin.math.cos

/**
 * Draws where a NOTAM is on an OpenStreetMap map: its circle, area or
 * points, and the location it was asked about, when that's near.
 */
class NotamMapFragment : FragmentBase() {
    private var mapView: MapView? = null
    private var title: String? = null
    private var location: String? = null

    override fun onCreateView(
        inflater: LayoutInflater, container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View? {
        OsmMaps.configure(requireContext())
        val view = inflater.inflate(R.layout.notam_map_view, container, false)
        mapView = view.findViewById<MapView>(R.id.notam_map).also { OsmMaps.setUp(it) }
        return createContentView(view)
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        val map = mapView ?: return
        val args = requireArguments()
        val shapes = BundleCompat.getSerializable(args, EXTRA_SHAPES, ArrayList::class.java)
            .orEmpty().filterIsInstance<NotamShape>()
        val number = args.getString(EXTRA_NUMBER).orEmpty()
        location = args.getString(EXTRA_LOCATION)
        val obstacle = args.getBoolean(EXTRA_OBSTACLE)
        val agl = args.getInt(EXTRA_HEIGHT_AGL, -1).takeIf { it >= 0 }
        // Heights belong to the one obstacle a NOTAM names
        val heights = agl?.takeIf { shapes.size == 1 }?.let {
            // As the obstacles screen gives them
            String.format(Locale.US, "%,d' (%,d')", args.getInt(EXTRA_HEIGHT_MSL), it)
        }
        title = "NOTAM $number"
        val metrics = resources.displayMetrics
        val density = metrics.density

        // What the map fits, the NOTAM's outline or points
        val fit = ArrayList<GeoPoint>()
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
                    outlinePaint.color = NOTAM_COLOR
                    outlinePaint.strokeWidth = LINE_WIDTH_DP * density
                    infoWindow = null
                })
                fit += points
            }
            is NotamShape.Point -> {
                val point = shape.position.geoPoint()
                map.overlays.add(
                    if (obstacle) ObstacleSymbolOverlay(point, heights, (agl ?: 0) >= TALL_AGL_FT, density,
                        metrics.scaledDensity())
                    else PointOverlay(point, NOTAM_COLOR, null, density, metrics.scaledDensity())
                )
                fit += point
            }
        }

        // The airport, to see where the NOTAM is from it, when it's near
        val reference = BundleCompat.getSerializable(args, EXTRA_REFERENCE, NotamPosition::class.java)
        if (reference != null && NotamGeometry.near(reference, shapes)) {
            val point = reference.geoPoint()
            map.overlays.add(PointOverlay(point, REFERENCE_COLOR, args.getString(EXTRA_REFERENCE_NAME), density,
                metrics.scaledDensity()))
            fit += point
        }

        // The title bar names the NOTAM and its location
        OsmMaps.addScaleAndAttribution(map)
        OsmMaps.runUnderSystemBars(map)
        OsmMaps.showWhenOffline(map, viewLifecycleOwner)

        if (fit.isNotEmpty()) {
            val box = atLeast(BoundingBox.fromGeoPointsSafe(fit), MIN_SPAN_NM).let {
                // Room about it, clear of the scale bar and the system bars the map runs under
                it.increaseByScale(1 + 2 * MARGIN)
            }
            val padding = (ZOOM_PADDING_DP * density).toInt()
            // Zooming needs the map's size, which is known only after layout
            map.addOnFirstLayoutListener { _, _, _, _, _ ->
                map.zoomToBoundingBox(box, false, padding)
            }
        }
        setFragmentContentShown(true)
    }

    private fun area(map: MapView, points: List<GeoPoint>) = Polygon(map).apply {
        setPoints(points)
        outlinePaint.color = NOTAM_COLOR
        outlinePaint.strokeWidth = OUTLINE_WIDTH_DP * resources.displayMetrics.density
        fillPaint.color = Color.argb(FILL_ALPHA, Color.red(NOTAM_COLOR), Color.green(NOTAM_COLOR),
            Color.blue(NOTAM_COLOR))
        infoWindow = null
    }

    override fun onResume() {
        super.onResume()
        mapView?.onResume()
        title?.let { setActionBarTitle(it, location.orEmpty()) }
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

    /** A dot at [position], with [label] above it when given */
    private class PointOverlay(
        private val position: GeoPoint,
        color: Int,
        private val label: String?,
        private val density: Float,
        scaledDensity: Float,
    ) : Overlay() {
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
            val radius = DOT_DP * density
            canvas.drawCircle(x, y, radius, fill)
            canvas.drawCircle(x, y, radius, ring)
            label?.let {
                val baseline = y - radius - LABEL_GAP_DP * density
                canvas.drawText(it, x, baseline, halo)
                canvas.drawText(it, x, baseline, text)
            }
        }

        private companion object {
            const val DOT_DP = 6f
            const val RING_DP = 2f
            const val LABEL_SP = 13f
            const val LABEL_GAP_DP = 4f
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
        private val position: GeoPoint,
        private val heights: String?,
        private val tall: Boolean,
        private val density: Float,
        scaledDensity: Float,
    ) : Overlay() {
        private val point = Point()
        private val path = android.graphics.Path()
        private val line = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = NOTAM_COLOR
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
            color = NOTAM_COLOR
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
            fill.color = NOTAM_COLOR
            canvas.drawCircle(x, y, dot, fill)
            heights?.let {
                // To the right, or the left when it wouldn't fit there
                val gap = LABEL_GAP_DP * density
                val width = text.measureText(it)
                val right = x + half + gap
                val left = if (right + width + gap <= projection.width) right else x - half - gap - width
                val baseline = y - height / 2 - (text.ascent() + text.descent()) / 2
                canvas.drawText(it, left, baseline, textHalo)
                canvas.drawText(it, left, baseline, text)
            }
        }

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

    companion object {
        const val EXTRA_NUMBER = "NOTAM_NUMBER"
        const val EXTRA_LOCATION = "NOTAM_LOCATION"
        const val EXTRA_SHAPES = "NOTAM_SHAPES"
        const val EXTRA_REFERENCE = "NOTAM_REFERENCE"
        const val EXTRA_REFERENCE_NAME = "NOTAM_REFERENCE_NAME"
        const val EXTRA_OBSTACLE = "NOTAM_OBSTACLE"
        const val EXTRA_HEIGHT_MSL = "NOTAM_HEIGHT_MSL"
        const val EXTRA_HEIGHT_AGL = "NOTAM_HEIGHT_AGL"

        /** As on the chart, a taller symbol from this height AGL, in feet */
        private const val TALL_AGL_FT = 1000

        private const val METERS_PER_NM = 1852.0
        // At least this much around a lone point, so the map doesn't zoom all the way in
        private const val MIN_SPAN_NM = 2.0
        // Each side, as a share of what the map fits
        private const val MARGIN = 0.15f
        private val NOTAM_COLOR = Color.rgb(0xD3, 0x2F, 0x2F)
        private val REFERENCE_COLOR = Color.rgb(0x15, 0x65, 0xC0)
        private const val FILL_ALPHA = 0x40
        private const val OUTLINE_WIDTH_DP = 2f
        private const val LINE_WIDTH_DP = 4f
        private const val ZOOM_PADDING_DP = 48f

        private fun NotamPosition.geoPoint() = GeoPoint(latitude, longitude)

        /** [box], grown about its center to span at least [nm] each way */
        private fun atLeast(box: BoundingBox, nm: Double): BoundingBox {
            val halfLat = maxOf(box.latitudeSpan, nm / 60) / 2
            val lonScale = cos(Math.toRadians(box.centerLatitude)).coerceAtLeast(0.01)
            val halfLon = maxOf(box.longitudeSpanWithDateLine, nm / 60 / lonScale) / 2
            return BoundingBox(
                box.centerLatitude + halfLat, box.centerLongitude + halfLon,
                box.centerLatitude - halfLat, box.centerLongitude - halfLon,
            )
        }

        private fun android.util.DisplayMetrics.scaledDensity() =
            TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, 1f, this)
    }
}
