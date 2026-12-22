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
package com.nadmm.airports.scratchpad

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Typeface
import android.util.AttributeSet
import android.view.MotionEvent
import android.view.View
import androidx.core.content.withStyledAttributes
import androidx.core.graphics.ColorUtils
import androidx.core.graphics.createBitmap
import androidx.preference.PreferenceManager
import com.nadmm.airports.R
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.sqrt

/**
 * A pad to write on with a finger. What's written is kept as strokes, in
 * [strokes], so it's drawn in the theme's pen and paper colours, the eraser
 * takes whole strokes away, and each change can be undone. A pad saved as an
 * image before strokes is shown, as ink, behind them, and a [template], a
 * form to write into, is drawn faintly behind it all.
 */
class FreeHandDrawView(context: Context, attrs: AttributeSet?) : View(context, attrs) {
    interface EventListener {
        /** A finger went down, to draw or erase */
        fun actionDown()
        /** The strokes changed, so undo may now be possible or not */
        fun changed()
    }

    enum class Mode { DRAW, ERASE }

    /** What's written on the pad shown; each template has its own */
    var strokes = ScratchPadStrokes()
        set(value) {
            field = value
            redraw()
        }

    var template = ScratchPadTemplate.BLANK
        set(value) {
            field = value
            layoutTemplate()
        }
    private var boxes = emptyList<ScratchPadTemplate.Box>()

    var mode = Mode.DRAW

    private val penColor: Int
    private val paperColor: Int
    private val density = resources.displayMetrics.density

    // What's drawn so far, kept to draw quickly; rebuilt when strokes go
    private var cache: Bitmap? = null
    private var cacheCanvas: Canvas? = null

    /** The image saved before strokes, as ink: an alpha mask, drawn in the pen colour */
    var backgroundInk: Bitmap? = null
        set(value) {
            field = value
            redraw()
        }

    private val inkPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.DITHER_FLAG).apply {
        style = Paint.Style.STROKE
        strokeJoin = Paint.Join.ROUND
        strokeCap = Paint.Cap.ROUND
    }
    private val dotPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val maskPaint = Paint(Paint.FILTER_BITMAP_FLAG)
    private val eraserPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = density
    }

    // The stroke being drawn, in px
    private val points = ArrayList<Float>()
    private val path = Path()
    private var lastX = 0f
    private var lastY = 0f
    // Where the eraser is, while it's down
    private var eraserX = -1f
    private var eraserY = -1f

    private val lineColor: Int
    private val linePaint = Paint().apply { strokeWidth = density }
    private val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textSize = 12 * resources.displayMetrics.scaledDensity
    }
    private val letterPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textSize = 32 * resources.displayMetrics.scaledDensity
        typeface = Typeface.DEFAULT_BOLD
        textAlign = Paint.Align.CENTER
    }

    private var listener: EventListener? = null

    fun setEventListener(listener: EventListener?) {
        this.listener = listener
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        cache?.recycle()
        if (w > 0 && h > 0) {
            cache = createBitmap(w, h).also { cacheCanvas = Canvas(it) }
            measurePage(w, h)
        }
        redraw()
    }

    override fun onDetachedFromWindow() {
        super.onDetachedFromWindow()
        cache?.recycle()
        cache = null
        cacheCanvas = null
    }

    override fun onDraw(canvas: Canvas) {
        canvas.drawColor(paperColor)
        drawTemplate(canvas)
        cache?.let { canvas.drawBitmap(it, 0f, 0f, null) }
        if (mode == Mode.DRAW) {
            canvas.drawPath(path, inkPaint.withWidth(STROKE_DP))
        } else if (eraserX >= 0) {
            canvas.drawCircle(eraserX, eraserY, ERASER_DP * density, eraserPaint)
        }
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (!isEnabled) return false
        val x = event.x
        val y = event.y
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                listener?.actionDown()
                if (mode == Mode.DRAW) startStroke(x, y) else startErase(x, y)
            }
            MotionEvent.ACTION_MOVE -> if (mode == Mode.DRAW) moveStroke(x, y) else moveErase(x, y)
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                if (mode == Mode.DRAW) endStroke() else endErase()
            }
        }
        invalidate()
        return true
    }

    private fun startStroke(x: Float, y: Float) {
        points.clear()
        points += x
        points += y
        path.reset()
        path.moveTo(x, y)
        lastX = x
        lastY = y
    }

    private fun moveStroke(x: Float, y: Float) {
        // Only so far apart, as before, so the line is smooth
        val step = STROKE_DP * density
        if (abs(x - lastX) < step && abs(y - lastY) < step) return
        path.quadTo(lastX, lastY, (x + lastX) / 2, (y + lastY) / 2)
        points += x
        points += y
        lastX = x
        lastY = y
    }

    private fun endStroke() {
        path.reset()
        if (points.isEmpty()) return
        val stroke = Stroke(FloatArray(points.size) { points[it] / density }, STROKE_DP)
        points.clear()
        strokes.add(stroke)
        cacheCanvas?.let { drawStroke(it, stroke) }
        listener?.changed()
    }

    private fun startErase(x: Float, y: Float) {
        strokes.startErase()
        moveErase(x, y)
    }

    private fun moveErase(x: Float, y: Float) {
        eraserX = x
        eraserY = y
        if (strokes.eraseAt(x / density, y / density, ERASER_DP)) redraw()
    }

    private fun endErase() {
        eraserX = -1f
        strokes.endErase()
        listener?.changed()
    }

    /** Undoes the last change: a stroke, an erase or a clear */
    fun undo() {
        if (strokes.undo()) {
            redraw()
            listener?.changed()
        }
    }

    /** Takes everything away; undoable */
    fun clear() {
        strokes.clear()
        redraw()
        listener?.changed()
    }

    /** Draws everything again, as after strokes were taken away or put back */
    fun redraw() {
        val canvas = cacheCanvas ?: return
        cache?.eraseColor(Color.TRANSPARENT)
        if (strokes.background) backgroundInk?.let { canvas.drawBitmap(it, 0f, 0f, maskPaint.apply { color = penColor }) }
        strokes.strokes.forEach { drawStroke(canvas, it) }
        invalidate()
    }

    /** The pad as an image, on its paper, to share */
    fun render(): Bitmap {
        val bitmap = createBitmap(max(width, 1), max(height, 1))
        val canvas = Canvas(bitmap)
        canvas.drawColor(paperColor)
        drawTemplate(canvas)
        cache?.let { canvas.drawBitmap(it, 0f, 0f, null) }
        return bitmap
    }

    // The page the template is laid out on, in dp: the pad as it is upright
    private var pageWidth = 0f
    private var pageHeight = 0f

    /**
     * The page is the pad's size upright, kept from when it was last seen
     * so, so that turned on its side, the template stays where the ink in
     * it was written; it's estimated if the pad hasn't been seen upright.
     */
    private fun measurePage(w: Int, h: Int) {
        val prefs = PreferenceManager.getDefaultSharedPreferences(context)
        if (h >= w) {
            pageWidth = w / density
            pageHeight = h / density
            prefs.edit().putString(PAGE_KEY, "$pageWidth,$pageHeight").apply()
        } else {
            val saved = prefs.getString(PAGE_KEY, null)?.split(',')?.mapNotNull { it.toFloatOrNull() }
            if (saved?.size == 2) {
                pageWidth = saved[0]
                pageHeight = saved[1]
            } else {
                // Upright, the pad is as wide as the screen is high, and the
                // bars above it take as much of the screen's height as now
                val dm = resources.displayMetrics
                pageWidth = dm.heightPixels / density
                pageHeight = (dm.widthPixels - (dm.heightPixels - h)) / density
            }
        }
        layoutTemplate()
    }

    private fun layoutTemplate() {
        boxes = template.layout(pageWidth, pageHeight, 0f)
        invalidate()
    }

    /** The template, faintly: its boxes' lines, their labels, and the rows' letters */
    private fun drawTemplate(canvas: Canvas) {
        val pad = 6 * density
        for (box in boxes) {
            val left = box.left * density
            val top = box.top * density
            canvas.drawLine(0f, top, max(box.right * density, width.toFloat()), top, linePaint)
            if (box.left > 0 && box.letter == null) {
                canvas.drawLine(left, top, left, box.bottom * density, linePaint)
            }
            canvas.drawText(box.label, left + pad, top + pad - labelPaint.ascent(), labelPaint)
            box.letter?.let {
                canvas.drawText(it, ScratchPadTemplate.LETTER_MARGIN * density / 2,
                    top + pad - letterPaint.ascent(), letterPaint)
            }
        }
    }

    private fun drawStroke(canvas: Canvas, stroke: Stroke) {
        val pts = stroke.points
        if (stroke.size == 1) {
            dotPaint.color = penColor
            canvas.drawCircle(pts[0] * density, pts[1] * density, stroke.width * density / 2, dotPaint)
            return
        }
        // As it was drawn: halfway points joined by curves
        val p = Path()
        p.moveTo(pts[0] * density, pts[1] * density)
        for (i in 1 until stroke.size) {
            val px = pts[2 * i - 2] * density
            val py = pts[2 * i - 1] * density
            val x = pts[2 * i] * density
            val y = pts[2 * i + 1] * density
            p.quadTo(px, py, (x + px) / 2, (y + py) / 2)
        }
        p.lineTo(pts[pts.size - 2] * density, pts[pts.size - 1] * density)
        canvas.drawPath(p, inkPaint.withWidth(stroke.width))
    }

    private fun Paint.withWidth(dp: Float) = apply {
        color = penColor
        strokeWidth = dp * density
    }

    init {
        var pen = Color.WHITE
        var paper = Color.DKGRAY
        context.withStyledAttributes(attrs, R.styleable.FreeHandDrawView) {
            pen = getColor(R.styleable.FreeHandDrawView_penColor, pen)
            paper = getColor(R.styleable.FreeHandDrawView_paperColor, paper)
        }
        penColor = pen
        paperColor = paper
        eraserPaint.color = pen
        // Faint, so it doesn't compete with what's written
        lineColor = ColorUtils.setAlphaComponent(pen, 0x40)
        linePaint.color = lineColor
        labelPaint.color = ColorUtils.setAlphaComponent(pen, 0x99)
        letterPaint.color = ColorUtils.setAlphaComponent(pen, 0x33)
    }

    companion object {
        /** A stroke's width, as before */
        const val STROKE_DP = 2f
        /** How far the eraser reaches from the finger, as the old eraser's 20 dp width */
        const val ERASER_DP = 10f
        private const val PAGE_KEY = "scratchpad_page"

        /**
         * A pad saved as an image before strokes, as ink alone: an alpha mask
         * where it differs from its paper, the colour in its top left corner,
         * so it can be drawn in the theme's pen colour on its paper.
         */
        fun inkOf(image: Bitmap): Bitmap {
            val w = image.width
            val h = image.height
            val paper = image.getPixel(0, 0)
            val pr = Color.red(paper)
            val pg = Color.green(paper)
            val pb = Color.blue(paper)
            val ink = createBitmap(w, h, Bitmap.Config.ALPHA_8)
            val row = IntArray(w)
            val alpha = IntArray(w)
            for (y in 0 until h) {
                image.getPixels(row, 0, w, 0, y, w, 1)
                for (x in 0 until w) {
                    val c = row[x]
                    val dr = Color.red(c) - pr
                    val dg = Color.green(c) - pg
                    val db = Color.blue(c) - pb
                    // How far from the paper, as a share of the furthest a colour can be
                    val d = sqrt((dr * dr + dg * dg + db * db).toFloat()) / 441.7f
                    alpha[x] = Color.argb(((d * 2f).coerceAtMost(1f) * 255).toInt(), 0, 0, 0)
                }
                ink.setPixels(alpha, 0, w, 0, y, w, 1)
            }
            return ink
        }
    }
}
