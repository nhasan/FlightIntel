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

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Point
import android.graphics.RectF
import android.graphics.Typeface
import android.location.Location
import android.util.TypedValue
import android.view.MotionEvent
import androidx.compose.ui.geometry.MutableRect
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.core.graphics.createBitmap
import com.nadmm.airports.dof.ObstacleSymbols.Companion.NEAR_COLOR
import com.nadmm.airports.dof.ObstacleSymbols.Companion.POSITION_COLOR
import com.nadmm.airports.dof.ObstacleSymbols.Companion.SELECTED_COLOR
import com.nadmm.airports.ui.map.actionBounds
import com.nadmm.airports.ui.map.mapLabelLeft
import com.nadmm.airports.ui.map.obstacleLabelLeft
import com.nadmm.airports.utils.GeoUtils
import com.nadmm.airports.utils.OsmMaps
import java.util.Locale
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.hypot
import org.osmdroid.util.GeoPoint
import org.osmdroid.util.PointL
import org.osmdroid.util.TileSystem
import org.osmdroid.views.MapView
import org.osmdroid.views.Projection
import org.osmdroid.views.overlay.Overlay

/**
 * Draws obstacles with the FAA chart's obstacle symbol, a narrow inverted V
 * with a dot at its base on the obstacle: taller for those 1,000 ft AGL or
 * more, with rays at the tip when lighted, and doubled for an entry that
 * stands for a group. The search position shows as a dot. The
 * ten tallest over 100 ft AGL have height labels, MSL with AGL in
 * parentheses as on a sectional chart. Only obstacles at least 100 ft AGL
 * within 1 NM of the search position show in red. The tallest stands out most:
 * larger, its heights on a label of their own above the rest.
 * A name for the search position, such as an airport's, can be drawn above
 * it.
 *
 * One overlay draws them all, as there can be tens of thousands in view
 * zoomed out: only those on screen, and where symbols would pile up, only
 * the tallest in each spot, as on a chart, so zooming in shows the rest.
 * Each frame is kept cheap so the map stays smooth as it moves: positions
 * are projected once, not each frame; the spots taken are marked on a grid
 * reused from frame to frame; and the plain symbols are each drawn once, into
 * a bitmap, then stamped where they show. A tap checks the visible height
 * labels in reverse draw order before looking for the closest drawn symbol.
 */
internal class ObstacleOverlay(
    private val map: MapView,
    private val onSelect: (ObstacleRow?) -> Unit
) : Overlay() {
    private val context = map.context
    private val density = context.resources.displayMetrics.density
    private var buttons = Rect.Zero
    private var safe = Rect.Zero
    // Tallest first, so each spot shows its tallest
    private var items: List<ObstacleRow> = emptyList()
    // In the order drawn, and quick to look up while drawing the rest
    private var highlights = ObstacleHighlights()
    // The tallest above ground of those drawn
    private var top: ObstacleRow? = null
    private var selected: ObstacleRow? = null
    var center: GeoPoint? = null
    /** Drawn above the center dot, such as the airport searched around. */
    var centerLabel: String? = null

    private val screen = Point()
    private val pixel = PointL()
    private val symbols = ObstacleSymbols(density)
    private val labels = ObstacleLabels()
    // Rebuilt each frame: the obstacles drawn, those of them drawn plain, and
    // the grid of screen cells they took
    private val drawn = ArrayList<ObstacleRow>()
    private val plain = ArrayList<ObstacleRow>()
    private var occupied = BooleanArray(0)
    // The plain symbols, one for each kind: tall or not, lighted or not, and
    // single or a group
    private class Sprite(val bitmap: Bitmap, val anchorX: Int, val anchorY: Int)
    private val sprites = arrayOfNulls<Sprite>(8)
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val outline = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = OUTLINE_DP * density
        strokeJoin = Paint.Join.ROUND
        color = Color.WHITE
    }
    private val labelText = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textSize = TypedValue.applyDimension(
            TypedValue.COMPLEX_UNIT_SP, LABEL_SP, context.resources.displayMetrics)
        typeface = Typeface.DEFAULT_BOLD
        color = LABEL_COLOR
    }
    private val labelHalo = Paint(labelText).apply {
        style = Paint.Style.STROKE
        strokeWidth = LABEL_HALO_DP * density
        strokeJoin = Paint.Join.ROUND
        color = Color.WHITE
    }
    // The tallest: its label larger, on a pale pill
    private val topLabelText = Paint(labelText).apply {
        textSize = TypedValue.applyDimension(
            TypedValue.COMPLEX_UNIT_SP, TOP_LABEL_SP, context.resources.displayMetrics)
    }
    private val topLabelBack = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = TOP_LABEL_BACK_COLOR
    }
    private val labelRect = RectF()
    private val selectionRect = RectF()
    private val centerText = Paint(labelText).apply { color = POSITION_LABEL_COLOR }
    private val centerHalo = Paint(labelHalo)

    /**
     * Replaces the obstacles, which must come tallest first, with those of
     * them to stand out, as [highlights] picks them. The screen selects
     * the same row from a map tap or the list, even in a crowded cell.
     */
    fun setObstacles(obstacles: List<ObstacleRow>, highlights: ObstacleHighlights, selection: ObstacleRow?) {
        items = obstacles
        this.highlights = highlights
        top = obstacles.firstOrNull()
        selected = selection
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
        safe = OsmMaps.safeArea(map)
        val bounds = projection.intrinsicScreenRect
        val margin = (TAP_SLOP_DP * density).toInt()
        // On screen, or near enough that part of its symbol, or its tap target, is
        val minX = bounds.left - margin
        val minY = bounds.top - margin
        val maxX = bounds.right + margin
        val maxY = bounds.bottom + 2 * margin
        // A grid of the spots symbols take, cleared for this frame
        val cell = (CELL_DP * density).toInt().coerceAtLeast(1)
        val columns = (maxX - minX) / cell + 1
        val cells = columns * ((maxY - minY) / cell + 1)
        if (occupied.size < cells) occupied = BooleanArray(cells) else occupied.fill(false, 0, cells)
        labels.clear()
        drawn.clear()
        plain.clear()
        // Tallest first, so each spot shows its tallest
        for (item in items) {
            val point = toScreen(projection, item)
            if (point.x < minX || point.x > maxX || point.y < minY || point.y > maxY) continue
            // These always show, drawn on top below
            if (item === selected || item === top || item in highlights.labeled) {
                drawn.add(item)
                continue
            }
            val spot = (point.y - minY) / cell * columns + (point.x - minX) / cell
            if (occupied[spot]) continue
            occupied[spot] = true
            drawn.add(item)
            plain.add(item)
        }
        // Shortest first, so where symbols overlap the taller one is on top
        for (i in plain.indices.reversed()) {
            val item = plain[i]
            val point = toScreen(projection, item)
            val sprite = sprite(item)
            canvas.drawBitmap(sprite.bitmap, (point.x - sprite.anchorX).toFloat(),
                (point.y - sprite.anchorY).toFloat(), null)
        }
        // The highlighted ones and the selection on top, so they stay visible where
        // obstacles crowd
        for (item in highlights.labeled) {
            if (item !== selected && item !== top) {
                drawObstacle(canvas, projection, item, HIGHLIGHT_SCALE)
            }
        }
        top?.let {
            if (it !== selected) drawObstacle(canvas, projection, it, TOP_SCALE)
        }
        selected?.let { reserveSelection(projection, it) }
        for (item in highlights.labeled) {
            if (item !== top && item !== selected) drawHeightLabel(canvas, projection, item)
        }
        center?.let {
            projection.toPixels(it, screen)
            fill.color = POSITION_COLOR
            val r = POSITION_DP * density
            canvas.drawCircle(screen.x.toFloat(), screen.y.toFloat(), r, fill)
            canvas.drawCircle(screen.x.toFloat(), screen.y.toFloat(), r, outline)
            centerLabel?.let drawLabel@{ label ->
                val y = screen.y - r - CENTER_LABEL_GAP_DP * density - centerText.descent()
                val x = mapLabelLeft(screen.x.toFloat(), centerText.measureText(label), y + centerText.ascent(),
                    y + centerText.descent(), safe, buttons) ?: return@drawLabel
                canvas.drawText(label, x, y, centerHalo)
                canvas.drawText(label, x, y, centerText)
            }
        }
        top?.let { if (it !== selected) drawHeightLabel(canvas, projection, it) }
        // A list selection may be in a dense cluster, even behind another height label.
        selected?.let { item ->
            drawObstacle(canvas, projection, item, TOP_SCALE)
            if (item === top || item in highlights.labeled) drawHeightLabel(canvas, projection, item)
        }
    }

    /** The plain symbol for [item]'s kind, drawn the first time it's needed. */
    private fun sprite(item: ObstacleRow): Sprite {
        val tall = item.tall
        val group = item.count > 1
        val kind = (if (tall) 1 else 0) or (if (item.isLighted) 2 else 0) or (if (group) 4 else 0)
        return sprites[kind] ?: makeSprite(tall, item.isLighted, group).also { sprites[kind] = it }
    }

    /**
     * Draws a plain symbol into a bitmap of its own, its halo and all, with
     * the obstacle at the anchor. Stamping one bitmap thousands of times is
     * far quicker for the GPU than drawing as many thick, smooth lines.
     */
    private fun makeSprite(tall: Boolean, lighted: Boolean, group: Boolean): Sprite {
        val height = symbols.height(tall)
        val rays = symbols.rays(lighted)
        val pad = symbols.padding
        val anchorX = ceil(symbols.halfWidth(height, group) + rays + pad).toInt()
        val anchorY = ceil(height + rays + pad).toInt()
        val bitmap = createBitmap(2 * anchorX, anchorY + ceil(pad).toInt())
        symbols.draw(Canvas(bitmap), anchorX.toFloat(), anchorY.toFloat(), tall, lighted, group)
        return Sprite(bitmap, anchorX, anchorY)
    }

    private fun drawObstacle(canvas: Canvas, projection: Projection, item: ObstacleRow, scale: Float) {
        val point = toScreen(projection, item)
        symbols.draw(
            canvas, point.x.toFloat(), point.y.toFloat(), item.tall, item.isLighted, item.count > 1,
            near = item in highlights.near, selected = item === selected, scale = scale,
        )
    }

    private fun labelColor(item: ObstacleRow) = when {
        item === selected -> SELECTED_COLOR
        item in highlights.near -> NEAR_COLOR
        else -> LABEL_COLOR
    }

    private fun heightText(item: ObstacleRow) =
        String.format(Locale.US, "%,d' (%,d')", item.mslHeight, item.aglHeight)

    /** Keep a neighbor's heights from appearing to belong to the selected symbol. */
    private fun reserveSelection(projection: Projection, item: ObstacleRow) {
        val point = toScreen(projection, item)
        val height = symbols.height(item.tall) * TOP_SCALE
        val half = symbols.halfWidth(height, item.count > 1)
        val rays = symbols.rays(item.isLighted) * TOP_SCALE
        val gap = 5f * density
        selectionRect.set(point.x - half - gap, point.y - height - rays - gap, point.x + half + gap, point.y + gap)
        if ((item === top || item in highlights.labeled) && placeLabel(point, item, heightText(item))) {
            selectionRect.union(labelRect)
        }
    }

    private fun placeLabel(point: Point, item: ObstacleRow, text: String): Boolean {
        val tallest = item === top
        val paint = if (tallest) topLabelText else labelText
        val height = symbols.height(item.tall) * if (tallest || item === selected) TOP_SCALE else HIGHLIGHT_SCALE
        val padX = if (tallest) TOP_LABEL_PAD_X_DP * density else 0f
        val padY = if (tallest) TOP_LABEL_PAD_Y_DP * density else 0f
        val middle = point.y - height / 2
        val half = symbols.halfWidth(height, item.count > 1) + LABEL_GAP_DP * density
        val width = paint.measureText(text) + 2 * padX
        val halfHeight = (paint.descent() - paint.ascent()) / 2 + padY
        val left = obstacleLabelLeft(point.x.toFloat(), half, width, middle - halfHeight, middle + halfHeight,
            safe, buttons) ?: return false
        labelRect.set(left, middle - halfHeight, left + width, middle + halfHeight)
        return true
    }

    /** MSL with AGL in parentheses. Give the tallest a larger label with a pale background. */
    private fun drawHeightLabel(canvas: Canvas, projection: Projection, item: ObstacleRow) {
        val text = heightText(item)
        if (!placeLabel(toScreen(projection, item), item, text)) return
        val tallest = item === top
        val paint = if (tallest) topLabelText else labelText
        val x = labelRect.left + if (tallest) TOP_LABEL_PAD_X_DP * density else 0f
        val y = labelRect.centerY() - (paint.ascent() + paint.descent()) / 2
        if (selected != null && item !== selected && RectF.intersects(labelRect, selectionRect)) return
        labels.add(item, labelRect.left, labelRect.top, labelRect.right, labelRect.bottom)
        if (tallest) {
            val corner = TOP_LABEL_CORNER_DP * density
            canvas.drawRoundRect(labelRect, corner, corner, topLabelBack)
        } else {
            canvas.drawText(text, x, y, labelHalo)
        }
        paint.color = labelColor(item)
        canvas.drawText(text, x, y, paint)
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
            val scale = when {
                item === top || item === selected -> TOP_SCALE
                item in highlights.labeled -> HIGHLIGHT_SCALE
                else -> 1f
            }
            val middle = screen.y - symbols.height(item.tall) * scale / 2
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
        private const val LABEL_COLOR = 0xFF263238.toInt()
        private const val POSITION_LABEL_COLOR = 0xFF1565C0.toInt()
        private const val CENTER_LABEL_GAP_DP = 4f
        private const val NEAR_RADIUS_NM = 1f

        fun highlights(obstacles: List<ObstacleRow>, reference: Location): ObstacleHighlights {
            val distance = FloatArray(1)
            return ObstacleHighlights(obstacles) { isNear(it, reference, distance) }
        }

        /** True when [row] is within [NEAR_RADIUS_NM] of [reference]. */
        private fun isNear(row: ObstacleRow, reference: Location, distance: FloatArray): Boolean {
            // A degree of latitude is 60 NM: most are too far north or south to need more
            if (abs(row.latitude - reference.latitude) * 60 > NEAR_RADIUS_NM) return false
            Location.distanceBetween(reference.latitude, reference.longitude,
                row.latitude, row.longitude, distance)
            return distance[0] / GeoUtils.METERS_PER_NAUTICAL_MILE <= NEAR_RADIUS_NM
        }

        private const val HIGHLIGHT_SCALE = 1.3f
        // The tallest: its symbol, and its label
        private const val TOP_SCALE = 1.6f
        private const val TOP_LABEL_SP = 14f
        private const val TOP_LABEL_BACK_COLOR = 0xE6FFFFFF.toInt()
        private const val TOP_LABEL_PAD_X_DP = 6f
        private const val TOP_LABEL_PAD_Y_DP = 3f
        private const val TOP_LABEL_CORNER_DP = 6f
        private const val OUTLINE_DP = 1.5f
        private const val POSITION_DP = 6f
        private const val TAP_SLOP_DP = 24f
        // Where symbols are closer than this, only the tallest shows
        private const val CELL_DP = 10f
        private const val LABEL_SP = 12f
        private const val LABEL_HALO_DP = 3f
        private const val LABEL_GAP_DP = 2f
    }
}

/** Only visible labels participate in hit testing. Reuse their bounds on every pan and zoom. */
internal class ObstacleLabels {
    private class Label(var item: ObstacleRow, val bounds: MutableRect = MutableRect(0f, 0f, 0f, 0f))

    private val labels = mutableListOf<Label>()
    private var count = 0

    fun clear() {
        count = 0
    }

    fun add(item: ObstacleRow, left: Float, top: Float, right: Float, bottom: Float) {
        if (count == labels.size) labels.add(Label(item))
        val label = labels[count++]
        label.item = item
        label.bounds.set(left, top, right, bottom)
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
