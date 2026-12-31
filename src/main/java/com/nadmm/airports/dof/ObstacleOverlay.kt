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
import android.graphics.Point
import android.location.Location
import android.view.MotionEvent
import androidx.collection.MutableLongList
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.CanvasHolder
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import com.nadmm.airports.ui.map.actionBounds
import com.nadmm.airports.ui.map.mapLabelArea
import com.nadmm.airports.utils.GeoUtils
import com.nadmm.airports.utils.OsmMaps
import kotlin.math.abs
import kotlin.math.hypot
import org.osmdroid.util.GeoPoint
import org.osmdroid.util.PointL
import org.osmdroid.util.TileSystem
import org.osmdroid.views.MapView
import org.osmdroid.views.Projection
import org.osmdroid.views.overlay.Overlay

/**
 * Use osmdroid's projection on every frame. Draw and hit-test in pixels so cached icons land
 * on the projected point even during a zoom. The map can contain tens of thousands of rows.
 */
internal class ObstacleOverlay(
    private val map: MapView,
    private val symbols: ObstacleSymbolRenderer,
    private val text: ObstacleLabelRenderer,
    private val onSelect: (ObstacleRow?) -> Unit,
) : Overlay() {
    private val density = map.resources.displayMetrics.density
    private val canvasDensity = Density(density, map.resources.configuration.fontScale)
    private val holder = CanvasHolder()
    private val scope = CanvasDrawScope()
    private val sprites = ObstacleSymbolCache(symbols)
    private var buttons = Rect.Zero
    private var safe = Rect.Zero
    // Tallest first, so each spot shows its tallest
    private var items: List<ObstacleRow> = emptyList()
    // In the order drawn, and quick to look up while drawing the rest
    private var highlights = ObstacleHighlights()
    // The tallest above ground of those drawn
    private var top: ObstacleRow? = null
    private var selected: ObstacleRow? = null
    var origin: GeoPoint? = null
    private val screen = Point()
    private val pixel = PointL()
    private val labels = ObstacleLabels()
    // Rebuilt each frame: the obstacles drawn, those of them drawn plain, and
    // the grid of screen cells they took
    private val drawn = ArrayList<ObstacleRow>()
    private val plain = ArrayList<ObstacleRow>()
    // Reuse the projected points in reverse order without boxing an Offset for each symbol.
    private val positions = MutableLongList()
    private val grid = ObstacleGrid((CELL_DP * density).toInt().coerceAtLeast(1))

    fun release() {
        sprites.clear()
        symbols.release()
        text.clear()
    }

    /**
     * Replaces the obstacles, which must come tallest first, with those of
     * them to stand out, as [highlights] picks them. The screen selects
     * the same row from a map tap or the list, even in a crowded cell.
     */
    fun setObstacles(obstacles: List<ObstacleRow>, highlights: ObstacleHighlights, selection: ObstacleRow?) {
        if (items === obstacles && this.highlights === highlights && selected === selection) return
        items = obstacles
        this.highlights = highlights
        top = obstacles.firstOrNull()
        selected = selection
        text.update(top, highlights, selection)
    }

    /** Where [row] is on screen, in [screen], which is reused. */
    private fun toScreen(projection: Projection, row: ObstacleRow): Point {
        val projected = row.projected
            ?: projection.toProjectedPixels(row.latitude, row.longitude, PointL()).also { row.projected = it }
        projection.getLongPixelsFromProjected(projected, projection.projectedPowerDifference, true, pixel)
        screen.set(TileSystem.truncateToInt(pixel.x), TileSystem.truncateToInt(pixel.y))
        return screen
    }

    override fun draw(canvas: Canvas, projection: Projection) {
        buttons = map.actionBounds().inflate(3 * density)
        safe = OsmMaps.safeArea(map).mapLabelArea(density)
        val bounds = projection.intrinsicScreenRect
        val margin = (TAP_SLOP_DP * density).toInt()
        // On screen, or near enough that part of its symbol, or its tap target, is
        val minX = bounds.left - margin
        val minY = bounds.top - margin
        val maxX = bounds.right + margin
        val maxY = bounds.bottom + 2 * margin
        grid.reset(maxX - minX, maxY - minY)
        labels.clear()
        drawn.clear()
        plain.clear()
        positions.clear()
        // Tallest first, so each spot shows its tallest
        for (item in items) {
            val point = toScreen(projection, item)
            if (point.x < minX || point.x > maxX || point.y < minY || point.y > maxY) continue
            // These always show, drawn on top below
            if (item === selected || item === top || item in highlights.labeled) {
                drawn.add(item)
                continue
            }
            if (!grid.reserve(point.x - minX, point.y - minY)) continue
            drawn.add(item)
            plain.add(item)
            positions.add(point.offset().packedValue)
        }
        val size = Size(map.width.toFloat(), map.height.toFloat())
        holder.drawInto(canvas) {
            scope.draw(canvasDensity, LayoutDirection.Ltr, this, size) {
                drawObstacles(projection, canvas.isHardwareAccelerated)
            }
        }
    }

    private fun Point.offset() = Offset(x.toFloat(), y.toFloat())

    private fun DrawScope.drawObstacles(projection: Projection, accelerated: Boolean) {
        // Shortest first, so where ordinary symbols overlap, the taller one is on top.
        for (i in plain.indices.reversed()) {
            sprites.draw(this, plain[i], Offset(positions[i]))
        }
        for (item in highlights.labeled) {
            if (item === selected || item === top) continue
            val base = toScreen(projection, item).offset()
            symbols.drawHighlight(this, item, base, item in highlights.near, accelerated)
        }
        top?.let { if (it !== selected) drawEnlarged(projection, it) }

        val reserved = selected?.let { reserveSelection(projection, it) }
        for (item in highlights.labeled) {
            if (item !== top && item !== selected) drawHeightLabel(projection, item, reserved, accelerated)
        }
        origin?.let {
            projection.toPixels(it, screen)
            val point = screen.offset()
            symbols.drawPosition(this, point)
            text.drawReference(this, point, symbols.positionRadius, safe, buttons)
        }
        top?.let { if (it !== selected) drawHeightLabel(projection, it, reserved, accelerated) }
        // A list selection can be inside a dense cluster, behind a taller obstacle.
        selected?.let { item ->
            drawEnlarged(projection, item)
            if (item === top || item in highlights.labeled) drawHeightLabel(projection, item, null, accelerated)
        }
    }

    private fun DrawScope.drawEnlarged(projection: Projection, item: ObstacleRow) {
        val base = toScreen(projection, item).offset()
        symbols.draw(this, symbols.enlarged[item], base, item in highlights.near, item === selected)
    }

    private fun shape(item: ObstacleRow) = when {
        item === top || item === selected -> symbols.enlarged[item]
        item in highlights.labeled -> symbols.highlighted[item]
        else -> symbols.plain[item]
    }

    /** Keep a neighbor's heights from appearing to belong to the selected symbol. */
    private fun reserveSelection(projection: Projection, item: ObstacleRow): Rect {
        val point = toScreen(projection, item).offset()
        val shape = symbols.enlarged[item]
        val label = if (item === top || item in highlights.labeled) {
            text.bounds(item, point, shape, safe, buttons)
        } else null
        return obstacleSelectionBounds(point, shape, 5f * density, label)
    }

    private fun DrawScope.drawHeightLabel(
        projection: Projection, item: ObstacleRow, reserved: Rect?, accelerated: Boolean,
    ) {
        val point = toScreen(projection, item).offset()
        val bounds = text.bounds(item, point, shape(item), safe, buttons) ?: return
        if (!labels.add(item, bounds, reserved)) return
        text.drawHeight(this, item, bounds, accelerated)
    }

    override fun onSingleTapConfirmed(e: MotionEvent, mapView: MapView): Boolean {
        labels.hit(e.x, e.y)?.let {
            onSelect(it)
            return true
        }
        val projection = mapView.projection
        var nearest: ObstacleRow? = null
        var nearestDistance = TAP_SLOP_DP * density
        // Only those drawn: one hidden under a taller symbol shows when zoomed in
        for (item in drawn) {
            val screen = toScreen(projection, item)
            // The middle of the symbol, which stands above the obstacle
            val middle = screen.y - shape(item).height / 2
            val d = hypot(screen.x - e.x, middle - e.y)
            if (d < nearestDistance) {
                nearest = item
                nearestDistance = d
            }
        }
        if (nearest == null && selected == null) return false
        onSelect(nearest)
        return nearest != null
    }

    companion object {
        fun highlights(obstacles: List<ObstacleRow>, reference: Location): ObstacleHighlights {
            val distance = FloatArray(1)
            return ObstacleHighlights(obstacles) { row ->
                withinOneNm(row.latitude - reference.latitude) {
                    Location.distanceBetween(reference.latitude, reference.longitude,
                        row.latitude, row.longitude, distance)
                    distance[0]
                }
            }
        }

        private const val TAP_SLOP_DP = 24f
        // Where symbols are closer than this, only the tallest shows
        private const val CELL_DP = 10f
    }
}

/** Skip the distance calculation for rows already too far north or south. */
internal inline fun withinOneNm(latitudeDelta: Double, distanceMeters: () -> Float) =
    abs(latitudeDelta) * 60 <= 1 && distanceMeters() <= GeoUtils.METERS_PER_NAUTICAL_MILE

/** Rows visit cells tallest first. Clear the occupied cells without allocating a new grid on every pan. */
internal class ObstacleGrid(private val cell: Int) {
    private var columns = 0
    private var occupied = BooleanArray(0)

    fun reset(width: Int, height: Int) {
        columns = width / cell + 1
        val cells = columns * (height / cell + 1)
        if (occupied.size < cells) occupied = BooleanArray(cells) else occupied.fill(false, 0, cells)
    }

    fun reserve(x: Int, y: Int): Boolean {
        val index = (y / cell) * columns + x / cell
        if (occupied[index]) return false
        occupied[index] = true
        return true
    }
}

/** Only visible labels participate in hit testing. Keep their exact drawing bounds in paint order. */
internal class ObstacleLabels {
    private class Label(var item: ObstacleRow, var bounds: Rect)

    private val labels = mutableListOf<Label>()
    private var count = 0

    fun clear() {
        count = 0
    }

    fun add(item: ObstacleRow, bounds: Rect, reserved: Rect? = null): Boolean {
        if (reserved != null && bounds.overlaps(reserved)) return false
        if (count == labels.size) {
            labels.add(Label(item, bounds))
        } else {
            labels[count].item = item
            labels[count].bounds = bounds
        }
        count++
        return true
    }

    fun hit(x: Float, y: Float): ObstacleRow? {
        val point = Offset(x, y)
        for (i in count - 1 downTo 0) {
            val label = labels[i]
            if (point in label.bounds) return label.item
        }
        return null
    }
}
