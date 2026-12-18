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
import android.graphics.DashPathEffect
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Point
import android.graphics.Typeface
import android.location.Location
import android.database.sqlite.SQLiteDatabase
import android.os.Bundle
import android.util.TypedValue
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.core.content.ContextCompat
import androidx.core.os.BundleCompat
import androidx.lifecycle.lifecycleScope
import com.nadmm.airports.FragmentBase
import com.nadmm.airports.R
import com.nadmm.airports.data.DatabaseManager
import com.nadmm.airports.data.DatabaseManager.Airports
import com.nadmm.airports.data.DatabaseManager.Nav1
import com.nadmm.airports.utils.GeoUtils
import com.nadmm.airports.utils.OsmMaps
import org.osmdroid.util.BoundingBox
import org.osmdroid.util.GeoPoint
import org.osmdroid.views.MapView
import org.osmdroid.views.Projection
import org.osmdroid.views.overlay.Overlay
import org.osmdroid.views.overlay.Polygon
import org.osmdroid.views.overlay.Polyline
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.cos

/**
 * Draws where a NOTAM is on an OpenStreetMap map: its circle, area or
 * points, and the location it was asked about, when that's near.
 */
class NotamMapFragment : FragmentBase() {
    private var mapView: MapView? = null
    // What the NOTAM covers
    private val notamColor by lazy { ContextCompat.getColor(requireContext(), R.color.red_700) }
    private var title: String? = null
    // The title bar's second line: the airport's name, such as Helena Rgnl, else its ident
    private var subtitle: String? = null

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
        subtitle = args.getString(EXTRA_LOCATION_NAME)?.takeIf { it.isNotBlank() } ?: args.getString(EXTRA_LOCATION)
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
                    outlinePaint.color = notamColor
                    outlinePaint.strokeWidth = LINE_WIDTH_DP * density
                    infoWindow = null
                })
                fit += points
            }
            is NotamShape.Point -> {
                val point = shape.position.geoPoint()
                map.overlays.add(
                    if (obstacle) ObstacleSymbolOverlay(point, notamColor, heights, (agl ?: 0) >= TALL_AGL_FT, density,
                        metrics.scaledDensity())
                    else PointOverlay(point, notamColor, null, density, metrics.scaledDensity())
                )
                fit += point
            }
        }

        // The airport, and what the NOTAM is measured from, are drawn once
        // the point the NOTAM names is looked up, under the scale bar
        val airport = BundleCompat.getSerializable(args, EXTRA_REFERENCE, NotamPosition::class.java)?.let {
            NotamReference(args.getString(EXTRA_REFERENCE_NAME).orEmpty(), it, airport = true)
        }
        val stated = BundleCompat.getSerializable(args, EXTRA_STATED, StatedReference::class.java)
        val referencesAt = map.overlays.size
        // The title bar names the NOTAM and its location
        OsmMaps.addScaleAndAttribution(map)
        OsmMaps.runUnderSystemBars(map)
        OsmMaps.showWhenOffline(map, viewLifecycleOwner)

        setFragmentContentShown(true)
        val db = if (stated != null) getDatabase(DatabaseManager.DB_FADDS) else null
        viewLifecycleOwner.lifecycleScope.launch {
            val candidates = if (stated == null || db == null) emptyList()
            else withContext(Dispatchers.IO) { referencesNamed(db, stated.ident) }
            val named = stated?.let { NotamGeometry.matchReference(it, candidates) }
            fit += drawReferences(map, referencesAt, shapes, airport, named, stated)
            zoomTo(map, fit)
            map.invalidate()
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
        val referenceColor = ContextCompat.getColor(requireContext(), R.color.blue_800)
        var index = at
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
                    outlinePaint.color = ContextCompat.getColor(requireContext(), R.color.dashed_line)
                    outlinePaint.strokeWidth = OFFSET_LINE_DP * density
                    outlinePaint.pathEffect = DashPathEffect(floatArrayOf(8 * density, 6 * density), 0f)
                    infoWindow = null
                })
                index++
                val halfway = GeoPoint((from.position.latitude + target.latitude) / 2,
                    (from.position.longitude + target.longitude) / 2)
                map.overlays.add(index++, TextOverlay(halfway, short, referenceColor, density, metrics.scaledDensity()))
            }
        }
        // The navaid or other airport it's measured from, and the airport asked about
        for (reference in listOfNotNull(from, nearAirport).distinctBy { it.position }) {
            map.overlays.add(index++, PointOverlay(reference.position.geoPoint(), referenceColor, reference.name, density,
                metrics.scaledDensity()))
            drawn += reference.position.geoPoint()
        }
        return drawn
    }

    /** The airports and navaids called [ident], as points a NOTAM may be measured from */
    private fun referencesNamed(db: SQLiteDatabase, ident: String): List<NotamReference> {
        val found = ArrayList<NotamReference>()
        db.query(Airports.TABLE_NAME, arrayOf(Airports.REF_LATTITUDE_DEGREES, Airports.REF_LONGITUDE_DEGREES),
            "${Airports.FAA_CODE} = ?", arrayOf(ident), null, null, null).use { c ->
            while (c.moveToNext()) {
                if (!c.isNull(0) && !c.isNull(1)) found += NotamReference(ident, NotamPosition(c.getDouble(0), c.getDouble(1)), true)
            }
        }
        db.query(Nav1.TABLE_NAME, arrayOf(Nav1.NAVAID_TYPE, Nav1.REF_LATTITUDE_DEGREES, Nav1.REF_LONGITUDE_DEGREES),
            "${Nav1.NAVAID_ID} = ?", arrayOf(ident), null, null, null).use { c ->
            while (c.moveToNext()) {
                if (c.isNull(1) || c.isNull(2)) continue
                // Such as HLN VORTAC
                val name = listOfNotNull(ident, c.getString(0)?.trim()?.ifEmpty { null }).joinToString(" ")
                found += NotamReference(name, NotamPosition(c.getDouble(1), c.getDouble(2)), false)
            }
        }
        return found
    }

    /** Fits the map to [fit], with room about it, once it has its size */
    private fun zoomTo(map: MapView, fit: List<GeoPoint>) {
        if (fit.isEmpty()) return
        val box = atLeast(BoundingBox.fromGeoPointsSafe(fit), MIN_SPAN_NM).let {
            // Room about it, clear of the scale bar and the system bars the map runs under
            it.increaseByScale(1 + 2 * MARGIN)
        }
        val padding = (ZOOM_PADDING_DP * resources.displayMetrics.density).toInt()
        // Zooming needs the map's size, which is known only after layout
        if (map.width > 0 && map.height > 0) map.zoomToBoundingBox(box, false, padding)
        else map.addOnFirstLayoutListener { _, _, _, _, _ -> map.zoomToBoundingBox(box, false, padding) }
    }

    private fun area(map: MapView, points: List<GeoPoint>) = Polygon(map).apply {
        setPoints(points)
        outlinePaint.color = notamColor
        outlinePaint.strokeWidth = OUTLINE_WIDTH_DP * resources.displayMetrics.density
        fillPaint.color = Color.argb(FILL_ALPHA, Color.red(notamColor), Color.green(notamColor), Color.blue(notamColor))
        infoWindow = null
    }

    override fun onResume() {
        super.onResume()
        mapView?.onResume()
        title?.let { setActionBarTitle(it, subtitle.orEmpty()) }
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

    /** [text] centered on [position], with a halo for contrast with the tiles */
    private class TextOverlay(
        private val position: GeoPoint,
        private val text: String,
        color: Int,
        density: Float,
        scaledDensity: Float,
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
            val baseline = point.y - (fill.ascent() + fill.descent()) / 2
            canvas.drawText(text, point.x.toFloat(), baseline, halo)
            canvas.drawText(text, point.x.toFloat(), baseline, fill)
        }

        private companion object {
            const val LABEL_SP = 13f
            const val HALO_DP = 3f
        }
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
        // Not "color": in a Paint().apply { }, that would be the paint's own
        private val symbolColor: Int,
        private val heights: String?,
        private val tall: Boolean,
        private val density: Float,
        scaledDensity: Float,
    ) : Overlay() {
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
        const val EXTRA_LOCATION_NAME = "NOTAM_LOCATION_NAME"
        const val EXTRA_SHAPES = "NOTAM_SHAPES"
        const val EXTRA_REFERENCE = "NOTAM_REFERENCE"
        const val EXTRA_REFERENCE_NAME = "NOTAM_REFERENCE_NAME"
        const val EXTRA_STATED = "NOTAM_STATED"
        const val EXTRA_OBSTACLE = "NOTAM_OBSTACLE"
        const val EXTRA_HEIGHT_MSL = "NOTAM_HEIGHT_MSL"
        const val EXTRA_HEIGHT_AGL = "NOTAM_HEIGHT_AGL"

        /** Closer than this, the NOTAM is at the airport: no distance or direction */
        private const val MIN_OFFSET_NM = 0.5
        private const val OFFSET_LINE_DP = 2f

        /** As on the chart, a taller symbol from this height AGL, in feet */
        private const val TALL_AGL_FT = 1000

        private const val METERS_PER_NM = 1852.0
        // At least this much around a lone point, so the map doesn't zoom all the way in
        private const val MIN_SPAN_NM = 2.0
        // Each side, as a share of what the map fits
        private const val MARGIN = 0.15f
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
