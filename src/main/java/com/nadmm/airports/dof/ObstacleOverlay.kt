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

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Point
import android.graphics.RectF
import android.graphics.Typeface
import android.location.Location
import android.util.TypedValue
import android.view.MotionEvent
import com.nadmm.airports.utils.GeoUtils
import org.osmdroid.util.GeoPoint
import org.osmdroid.util.PointL
import org.osmdroid.util.TileSystem
import org.osmdroid.views.MapView
import org.osmdroid.views.Projection
import org.osmdroid.views.overlay.Overlay
import java.util.Locale
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.hypot

/**
 * Draws obstacles with the FAA chart's obstacle symbol, a narrow inverted V
 * with a dot at its base on the obstacle: taller for those 1,000 ft AGL or
 * more, with rays at the tip when lighted, and doubled for an entry that
 * stands for a group. The search position shows as a dot. The
 * ten tallest over 100 ft AGL, and any 100 ft AGL or taller within 1 NM of
 * the search position, stand out in red with their heights, MSL with AGL in
 * parentheses as on a sectional chart. The tallest of all stands out most:
 * larger, on a red disc, its heights on a label of their own above the rest.
 * A name for the search position, such as an airport's, can be drawn above
 * it.
 *
 * One overlay draws them all, as there can be tens of thousands in view
 * zoomed out: only those on screen, and where symbols would pile up, only
 * the tallest in each spot, as on a chart, so zooming in shows the rest.
 * Each frame is kept cheap so the map stays smooth as it moves: positions
 * are projected once, not each frame; the spots taken are marked on a grid
 * reused from frame to frame; and the plain symbols are each drawn once, into
 * a bitmap, then stamped where they show. Tapping near a drawn obstacle
 * selects it.
 */
class ObstacleOverlay(
    private val context: Context,
    private val onSelect: (ObstacleRow?) -> Unit
) : Overlay() {
    private val density = context.resources.displayMetrics.density
    // Tallest first, so each spot shows its tallest
    private var items: List<ObstacleRow> = emptyList()
    // In the order drawn, and quick to look up while drawing the rest
    private var highlighted: Set<ObstacleRow> = emptySet()
    // The tallest above ground of those drawn
    private var top: ObstacleRow? = null
    private var selected: ObstacleRow? = null
    var center: GeoPoint? = null
    /** Drawn above the center dot, such as the airport searched around. */
    var centerLabel: String? = null

    private val screen = Point()
    private val pixel = PointL()
    private val path = Path()
    // Rebuilt each frame: the obstacles drawn, those of them drawn plain, and
    // the grid of screen cells they took
    private val drawn = ArrayList<ObstacleRow>()
    private val plain = ArrayList<ObstacleRow>()
    private var occupied = BooleanArray(0)
    // The plain symbols, one for each kind: tall or not, lighted or not, and
    // single or a group
    private class Sprite(val bitmap: Bitmap, val anchorX: Int, val anchorY: Int)
    private val sprites = arrayOfNulls<Sprite>(8)
    private val dotHalo = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeWidth = 2 * (DOT_DP + SYMBOL_HALO_DP) * density
        color = Color.WHITE
    }
    private val dotFill = Paint(dotHalo).apply {
        strokeWidth = 2 * DOT_DP * density
        color = OBSTACLE_COLOR
    }
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val outline = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = OUTLINE_DP * density
        strokeJoin = Paint.Join.ROUND
        color = Color.WHITE
    }
    // The symbol's lines, over a wider white halo so they stand out on the map
    private val symbolLine = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = SYMBOL_LINE_DP * density
        strokeJoin = Paint.Join.ROUND
        strokeCap = Paint.Cap.ROUND
    }
    private val symbolHalo = Paint(symbolLine).apply {
        strokeWidth = (SYMBOL_LINE_DP + 2 * SYMBOL_HALO_DP) * density
        color = Color.WHITE
    }
    private val labelText = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textSize = TypedValue.applyDimension(
            TypedValue.COMPLEX_UNIT_SP, LABEL_SP, context.resources.displayMetrics)
        typeface = Typeface.DEFAULT_BOLD
        color = HIGHLIGHT_COLOR
    }
    private val labelHalo = Paint(labelText).apply {
        style = Paint.Style.STROKE
        strokeWidth = LABEL_HALO_DP * density
        strokeJoin = Paint.Join.ROUND
        color = Color.WHITE
    }
    // The tallest: a disc behind it, and its label larger, on a pale pill
    private val topDisc = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = TOP_DISC_COLOR
    }
    private val topRing = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = TOP_RING_DP * density
        color = TOP_RING_COLOR
    }
    private val topLabelText = Paint(labelText).apply {
        textSize = TypedValue.applyDimension(
            TypedValue.COMPLEX_UNIT_SP, TOP_LABEL_SP, context.resources.displayMetrics)
    }
    private val topLabelBack = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = TOP_LABEL_BACK_COLOR
    }
    private val topLabelRect = RectF()
    private val centerText = Paint(labelText).apply { color = POSITION_LABEL_COLOR }
    private val centerHalo = Paint(labelHalo)

    /**
     * Replaces the obstacles, which must come tallest first, with those of
     * them to stand out, as [highlights] picks them, keeping the selection
     * if it is still among them.
     */
    fun setObstacles(obstacles: List<ObstacleRow>, highlighted: Set<ObstacleRow>) {
        items = obstacles
        this.highlighted = highlighted
        top = obstacles.firstOrNull()
        selected = selected?.let { old -> obstacles.firstOrNull { isSame(it, old) } }
        if (selected == null) onSelect(null)
    }

    /** True when [a] and [b] are the same obstacle, though perhaps loaded again. */
    private fun isSame(a: ObstacleRow, b: ObstacleRow) = a === b ||
        (a.latitude == b.latitude && a.longitude == b.longitude
            && a.aglHeight == b.aglHeight && a.mslHeight == b.mslHeight && a.type == b.type)

    /** Where [row] is on screen, in [screen], which is reused. */
    private fun toScreen(projection: Projection, row: ObstacleRow): Point {
        val projected = row.projected
            ?: projection.toProjectedPixels(row.latitude, row.longitude, PointL()).also { row.projected = it }
        projection.getLongPixelsFromProjected(projected, projection.projectedPowerDifference, true, pixel)
        screen.set(TileSystem.truncateToInt(pixel.x), TileSystem.truncateToInt(pixel.y))
        return screen
    }

    override fun draw(canvas: Canvas, projection: Projection) {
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
        drawn.clear()
        plain.clear()
        // Tallest first, so each spot shows its tallest
        for (item in items) {
            val point = toScreen(projection, item)
            if (point.x < minX || point.x > maxX || point.y < minY || point.y > maxY) continue
            // These always show, drawn on top below
            if (item === selected || item === top || item in highlighted) {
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
        for (item in highlighted) {
            if (item !== selected && item !== top) {
                drawObstacle(canvas, projection, item, HIGHLIGHT_COLOR, HIGHLIGHT_SCALE)
            }
        }
        top?.let {
            drawTopDisc(canvas, projection, it)
            if (it !== selected) drawObstacle(canvas, projection, it, HIGHLIGHT_COLOR, TOP_SCALE)
        }
        selected?.let {
            drawObstacle(canvas, projection, it, SELECTED_COLOR, when {
                it === top -> TOP_SCALE
                it in highlighted -> HIGHLIGHT_SCALE
                else -> SELECTED_SCALE
            })
        }
        for (item in highlighted) {
            if (item !== top) drawHeightLabel(canvas, projection, item)
        }
        center?.let {
            projection.toPixels(it, screen)
            fill.color = POSITION_COLOR
            val r = POSITION_DP * density
            canvas.drawCircle(screen.x.toFloat(), screen.y.toFloat(), r, fill)
            canvas.drawCircle(screen.x.toFloat(), screen.y.toFloat(), r, outline)
            centerLabel?.let { label ->
                val x = screen.x - centerText.measureText(label) / 2
                val y = screen.y - r - CENTER_LABEL_GAP_DP * density - centerText.descent()
                canvas.drawText(label, x, y, centerHalo)
                canvas.drawText(label, x, y, centerText)
            }
        }
        // Last, so nothing covers it, not even the position
        top?.let { drawTopLabel(canvas, projection, it) }
    }

    /** The plain symbol for [item]'s kind, drawn the first time it's needed. */
    private fun sprite(item: ObstacleRow): Sprite {
        val tall = item.aglHeight >= TALL_AGL_FT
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
        val lines = Floats()
        val dots = Floats()
        val height = (if (tall) TALL_HEIGHT_DP else HEIGHT_DP) * density
        val half = height * WIDTH_RATIO
        val gap = RAY_GAP_DP * density
        val ray = RAY_DP * density
        // A group shows as two symbols side by side, as on the chart
        val offsets = if (group) floatArrayOf(-half * 0.9f, half * 0.9f) else floatArrayOf(0f)
        for (cx in offsets) {
            val tipY = -height
            lines.add(cx - half, 0f, cx, tipY)
            lines.add(cx, tipY, cx + half, 0f)
            if (lighted) {
                // Rays from the tip: up, and up to either side
                lines.add(cx, tipY - gap, cx, tipY - gap - ray)
                lines.add(cx - gap, tipY - gap * 0.6f, cx - gap - ray * 0.8f, tipY - gap * 0.6f - ray * 0.6f)
                lines.add(cx + gap, tipY - gap * 0.6f, cx + gap + ray * 0.8f, tipY - gap * 0.6f - ray * 0.6f)
            }
            dots.add(cx, 0f)
        }
        // Room for the widest stroke, the dots' halo, all round, and a pixel to spare
        val pad = maxOf(symbolHalo.strokeWidth, dotHalo.strokeWidth) / 2 + 1
        var minX = 0f
        var maxX = 0f
        var minY = 0f
        for (i in 0 until lines.size step 2) {
            minX = minOf(minX, lines.array[i])
            maxX = maxOf(maxX, lines.array[i])
            minY = minOf(minY, lines.array[i + 1])
        }
        val anchorX = ceil(pad - minX).toInt()
        val anchorY = ceil(pad - minY).toInt()
        val bitmap = Bitmap.createBitmap(anchorX + ceil(maxX + pad).toInt(),
            anchorY + ceil(pad).toInt(), Bitmap.Config.ARGB_8888)
        Canvas(bitmap).apply {
            translate(anchorX.toFloat(), anchorY.toFloat())
            drawLines(lines.array, 0, lines.size, symbolHalo)
            drawPoints(dots.array, 0, dots.size, dotHalo)
            symbolLine.color = OBSTACLE_COLOR
            drawLines(lines.array, 0, lines.size, symbolLine)
            drawPoints(dots.array, 0, dots.size, dotFill)
        }
        return Sprite(bitmap, anchorX, anchorY)
    }

    private fun drawObstacle(canvas: Canvas, projection: Projection, item: ObstacleRow, color: Int, scale: Float) {
        val point = toScreen(projection, item)
        val x = point.x.toFloat()
        val y = point.y.toFloat()
        val height = symbolHeight(item) * scale
        val half = height * WIDTH_RATIO
        path.reset()
        // A group shows as two symbols side by side, as on the chart
        val offsets = if (item.count > 1) listOf(-half * 0.9f, half * 0.9f) else listOf(0f)
        for (dx in offsets) {
            val cx = x + dx
            path.moveTo(cx - half, y)
            path.lineTo(cx, y - height)
            path.lineTo(cx + half, y)
            if (item.isLighted) {
                // Rays from the tip: up, and up to either side
                val tipY = y - height
                val gap = RAY_GAP_DP * density * scale
                val ray = RAY_DP * density * scale
                path.moveTo(cx, tipY - gap)
                path.lineTo(cx, tipY - gap - ray)
                path.moveTo(cx - gap, tipY - gap * 0.6f)
                path.lineTo(cx - gap - ray * 0.8f, tipY - gap * 0.6f - ray * 0.6f)
                path.moveTo(cx + gap, tipY - gap * 0.6f)
                path.lineTo(cx + gap + ray * 0.8f, tipY - gap * 0.6f - ray * 0.6f)
            }
        }
        canvas.drawPath(path, symbolHalo)
        symbolLine.color = color
        canvas.drawPath(path, symbolLine)
        // The dot at the base, on the obstacle itself
        val dot = DOT_DP * density * scale
        for (dx in offsets) {
            fill.color = Color.WHITE
            canvas.drawCircle(x + dx, y, dot + SYMBOL_HALO_DP * density, fill)
            fill.color = color
            canvas.drawCircle(x + dx, y, dot, fill)
        }
    }

    /** A disc around the tallest, wider than its symbol, so it stands out where obstacles crowd. */
    private fun drawTopDisc(canvas: Canvas, projection: Projection, item: ObstacleRow) {
        val screen = toScreen(projection, item)
        val height = symbolHeight(item) * TOP_SCALE
        val cx = screen.x.toFloat()
        val cy = screen.y - height / 2
        val radius = height * TOP_DISC_RATIO
        canvas.drawCircle(cx, cy, radius, topDisc)
        canvas.drawCircle(cx, cy, radius, topRing)
    }

    /** The tallest's heights, larger and on a pale rounded label, to the right of its disc. */
    private fun drawTopLabel(canvas: Canvas, projection: Projection, item: ObstacleRow) {
        val screen = toScreen(projection, item)
        val text = String.format(Locale.US, "%,d' (%,d')", item.mslHeight, item.aglHeight)
        val height = symbolHeight(item) * TOP_SCALE
        val padX = TOP_LABEL_PAD_X_DP * density
        val padY = TOP_LABEL_PAD_Y_DP * density
        val x = screen.x + height * TOP_DISC_RATIO + LABEL_GAP_DP * density + padX
        val middle = screen.y - height / 2
        val y = middle - (topLabelText.ascent() + topLabelText.descent()) / 2
        topLabelRect.set(x - padX, middle + topLabelText.ascent() / 2 - padY,
            x + topLabelText.measureText(text) + padX, middle - topLabelText.ascent() / 2 + padY)
        val corner = TOP_LABEL_CORNER_DP * density
        canvas.drawRoundRect(topLabelRect, corner, corner, topLabelBack)
        canvas.drawText(text, x, y, topLabelText)
    }

    /** MSL with AGL in parentheses, to the right of the symbol, at its middle. */
    private fun drawHeightLabel(canvas: Canvas, projection: Projection, item: ObstacleRow) {
        val screen = toScreen(projection, item)
        val text = String.format(Locale.US, "%,d' (%,d')", item.mslHeight, item.aglHeight)
        val height = symbolHeight(item) * HIGHLIGHT_SCALE
        val groupWidth = if (item.count > 1) height * WIDTH_RATIO * 0.9f else 0f
        val x = screen.x + height * WIDTH_RATIO + groupWidth + LABEL_GAP_DP * density
        val y = screen.y - height / 2 - (labelText.ascent() + labelText.descent()) / 2
        canvas.drawText(text, x, y, labelHalo)
        canvas.drawText(text, x, y, labelText)
    }

    override fun onSingleTapConfirmed(e: MotionEvent, mapView: MapView): Boolean {
        val projection = mapView.projection
        var nearest: ObstacleRow? = null
        var nearestDistance = TAP_SLOP_DP * density
        // Only those drawn: one hidden under a taller symbol shows when zoomed in
        for (item in drawn) {
            val screen = toScreen(projection, item)
            // The middle of the symbol, which stands above the obstacle
            val middle = screen.y - symbolHeight(item) / 2
            val d = hypot(screen.x - e.x, middle - e.y)
            if (d <= nearestDistance) {
                nearest = item
                nearestDistance = d
            }
        }
        if (nearest == null && selected == null) return false
        selected = nearest
        onSelect(nearest)
        mapView.invalidate()
        return nearest != null
    }

    /** The height of [item]'s symbol on screen, before any scaling. */
    private fun symbolHeight(item: ObstacleRow) =
        (if (item.aglHeight >= TALL_AGL_FT) TALL_HEIGHT_DP else HEIGHT_DP) * density

    /** A growing array of floats, reused from frame to frame. */
    private class Floats {
        var array = FloatArray(1024)
            private set
        var size = 0
            private set

        fun clear() {
            size = 0
        }

        // Not vararg, which would make an array for each call, many each frame
        fun add(a: Float, b: Float) {
            ensure(2)
            array[size++] = a
            array[size++] = b
        }

        fun add(a: Float, b: Float, c: Float, d: Float) {
            ensure(4)
            array[size++] = a
            array[size++] = b
            array[size++] = c
            array[size++] = d
        }

        private fun ensure(more: Int) {
            if (size + more > array.size) array = array.copyOf(maxOf(array.size * 2, size + more))
        }
    }

    companion object {
        private const val OBSTACLE_COLOR = 0xFFE65100.toInt()
        private const val HIGHLIGHT_COLOR = 0xFFC62828.toInt()
        private const val SELECTED_COLOR = 0xFF1565C0.toInt()
        private const val POSITION_COLOR = 0xFF1E88E5.toInt()
        private const val POSITION_LABEL_COLOR = 0xFF1565C0.toInt()
        private const val CENTER_LABEL_GAP_DP = 4f
        // The tallest stand out, but only those tall enough to matter
        private const val TALLEST_COUNT = 10
        private const val TALLEST_MIN_AGL_FT = 100
        // So do those close in, where they matter most near an airport
        private const val NEAR_RADIUS_NM = 1f
        private const val NEAR_MIN_AGL_FT = 100

        /**
         * Those of [obstacles], which come tallest first, to stand out: the
         * tallest, and the tall ones close in to [reference], the position
         * searched around, in the order they're drawn. It looks at them all,
         * so it's for away from the main thread.
         */
        fun highlights(obstacles: List<ObstacleRow>, reference: Location): Set<ObstacleRow> {
            val tallest = obstacles.asSequence()
                .filter { it.aglHeight > TALLEST_MIN_AGL_FT }
                .take(TALLEST_COUNT)
            // Only the tall enough can be, and they come first
            val distance = FloatArray(1)
            val near = obstacles.asSequence()
                .takeWhile { it.aglHeight >= NEAR_MIN_AGL_FT }
                .filter { isNear(it, reference, distance) }
            return LinkedHashSet<ObstacleRow>().apply {
                addAll(tallest)
                addAll(near)
            }
        }

        /** True when [row] is within [NEAR_RADIUS_NM] of [reference]. */
        private fun isNear(row: ObstacleRow, reference: Location, distance: FloatArray): Boolean {
            // A degree of latitude is 60 NM: most are too far north or south to need more
            if (abs(row.latitude - reference.latitude) * 60 > NEAR_RADIUS_NM) return false
            Location.distanceBetween(reference.latitude, reference.longitude,
                row.latitude, row.longitude, distance)
            return distance[0] / GeoUtils.METERS_PER_NAUTICAL_MILE <= NEAR_RADIUS_NM
        }
        private const val TALL_AGL_FT = 1000
        // The symbol: height, width as a share of it, and its parts
        private const val HEIGHT_DP = 14f
        private const val TALL_HEIGHT_DP = 20f
        private const val WIDTH_RATIO = 0.3f
        private const val SYMBOL_LINE_DP = 2f
        private const val SYMBOL_HALO_DP = 1.5f
        private const val DOT_DP = 2f
        private const val RAY_DP = 4f
        private const val RAY_GAP_DP = 2.5f
        private const val SELECTED_SCALE = 1.3f
        private const val HIGHLIGHT_SCALE = 1.3f
        // The tallest: its symbol, a disc behind it, and its label
        private const val TOP_SCALE = 1.6f
        private const val TOP_DISC_RATIO = 0.85f
        private const val TOP_DISC_COLOR = 0x33C62828
        private const val TOP_RING_COLOR = 0xB3C62828.toInt()
        private const val TOP_RING_DP = 1.5f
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
