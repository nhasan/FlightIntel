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
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Rect
import android.view.MotionEvent
import android.view.View
import androidx.core.graphics.ColorUtils
import androidx.core.graphics.createBitmap
import androidx.core.graphics.withSave
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.roundToInt

internal enum class PadTool { DRAW, ERASE }

/**
 * Cache just the visible window. Pointer motion and unfinished ink stay in the View, so Compose
 * only needs an update for a completed edit. Drawing and erasing use the same page coordinates.
 */
@SuppressLint("ViewConstructor") // Constructed only by AndroidView with the current theme.
internal class FreeHandDrawView(context: Context, private val colors: PadStyle) : View(context) {
    private val renderer = ScratchPadRenderer(colors)
    private val pxPerDp = colors.density
    private var cache: Bitmap? = null
    private var cacheCanvas: Canvas? = null
    private var pad: ScratchPad? = null
    private var tool = PadTool.DRAW
    private var renderedRevision = -1L
    private var window = PadSize(0f, 0f)
    private var extent = window
    private var writingLine = 0f

    private val points = ArrayList<Float>()
    private val path = Path()
    private var lastX = 0f
    private var lastY = 0f
    private var writing = false
    private var panning = false
    private val eraser = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = colors.ink
        style = Paint.Style.STROKE
        strokeWidth = 1f
    }
    private val indicator = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = ColorUtils.setAlphaComponent(colors.ink, 0x55)
        strokeWidth = 3f
        strokeCap = Paint.Cap.ROUND
    }

    var onStart: () -> Unit = {}
    var onChange: (ScratchPad) -> Unit = {}

    fun bind(page: ScratchPad?, mode: PadTool, interactive: Boolean) {
        val changed = pad !== page || page?.strokes?.revision != renderedRevision
        val enabled = page != null && interactive
        if (changed || mode != tool || !enabled) cancelGesture()
        if (pad !== page) writingLine = 0f
        if (pad !== page || isEnabled != enabled) {
            isEnabled = enabled
            protectWritingArea(writingLine)
        }
        pad = page
        tool = mode
        if (changed) redraw()
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        cancelGesture()
        window = PadSize(w / pxPerDp, h / pxPerDp)
        protectWritingArea(0f)
        resetCache()
    }

    /** Let a new line start at the edge near the last writing position. Leave Back available elsewhere. */
    private fun protectWritingArea(y: Float) {
        writingLine = y
        if (!isEnabled) {
            systemGestureExclusionRects = emptyList()
            return
        }
        if (width == 0 || height == 0) return
        val band = minOf(height, (200 * pxPerDp).roundToInt())
        val top = (y.roundToInt() - band / 2).coerceIn(0, height - band)
        systemGestureExclusionRects = listOf(Rect(0, top, width, top + band))
    }

    private fun resetCache() {
        cache?.recycle()
        cache = if (width > 0 && height > 0) createBitmap(width, height) else null
        cacheCanvas = cache?.let(::Canvas)
        redraw()
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        if (cache == null && width > 0) resetCache()
    }

    override fun onDetachedFromWindow() {
        cancelGesture()
        cache?.recycle()
        cache = null
        cacheCanvas = null
        super.onDetachedFromWindow()
    }

    private inline fun Canvas.onPage(page: ScratchPad, draw: Canvas.() -> Unit) = withSave {
        scale(pxPerDp, pxPerDp)
        translate(-page.offset.x, -page.offset.y)
        draw()
    }

    private fun redraw() {
        val canvas = cacheCanvas ?: return
        val page = pad
        if (page == null) {
            canvas.drawColor(colors.paper)
        } else {
            val strokes = page.strokes
            if (page.size == null || (strokes.isEmpty && !strokes.canUndo && !strokes.canRedo)) page.size = window
            val form = requireNotNull(page.size)
            val legacy = page.legacy?.mask?.takeIf { strokes.background }
            extent = form.including(strokes.strokes, colors.legacySize(legacy))
            // Keep the window still while the eraser is over the last stroke near an edge.
            if (!writing) page.offset = page.offset.clamped(extent, window)
            canvas.onPage(page) {
                renderer.drawPage(this, page.template, form, max(extent.width, window.width), strokes.strokes, legacy)
            }
            renderedRevision = strokes.revision
        }
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        cache?.let { canvas.drawBitmap(it, 0f, 0f, null) }
        val page = pad ?: return
        if (writing) canvas.onPage(page) {
            if (tool == PadTool.DRAW) renderer.drawPath(this, path, STROKE_DP)
            else drawCircle(lastX, lastY, ERASER_DP, eraser)
        }
        // Small edge indicators show which way the rest of the page extends. Never included in a share.
        canvas.withSave {
            scale(pxPerDp, pxPerDp)
            if (extent.height > window.height + 1f) {
                val top = page.offset.y * window.height / extent.height
                val x = window.width - 3f
                drawLine(x, top, x, top + window.height * window.height / extent.height, indicator)
            }
            if (extent.width > window.width + 1f) {
                val left = page.offset.x * window.width / extent.width
                val y = window.height - 3f
                drawLine(left, y, left + window.width * window.width / extent.width, y, indicator)
            }
        }
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (!isEnabled) return false
        val page = pad ?: return false
        val x = event.x.coerceIn(0f, width.toFloat()) / pxPerDp + page.offset.x
        val y = event.y.coerceIn(0f, height.toFloat()) / pxPerDp + page.offset.y
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                parent?.requestDisallowInterceptTouchEvent(true)
                onStart()
                writing = true
                if (tool == PadTool.DRAW) startStroke(x, y) else {
                    page.strokes.startErase()
                    erase(page, x, y)
                }
            }
            MotionEvent.ACTION_POINTER_DOWN -> {
                cancelGesture()
                panning = true
                lastX = (event.x + event.getX(1)) / 2
                lastY = (event.y + event.getY(1)) / 2
            }
            MotionEvent.ACTION_MOVE -> when {
                panning && event.pointerCount == 2 -> pan(page, event)
                writing && tool == PadTool.DRAW -> moveStroke(x, y)
                writing -> erase(page, x, y)
            }
            MotionEvent.ACTION_POINTER_UP -> panning = false
            MotionEvent.ACTION_UP -> {
                if (writing) {
                    writing = false
                    protectWritingArea(event.y)
                    if (tool == PadTool.DRAW) {
                        moveStroke(x, y)
                        endStroke(page)
                    } else if (page.strokes.endErase()) {
                        redraw()
                        onChange(page)
                    }
                }
                panning = false
            }
            MotionEvent.ACTION_CANCEL -> cancelGesture()
        }
        invalidate()
        return true
    }

    private fun cancelGesture() {
        panning = false
        if (!writing) return
        writing = false
        if (tool == PadTool.ERASE) {
            pad?.strokes?.cancelErase()
            redraw()
        }
        path.rewind()
        points.clear()
        invalidate()
    }

    private fun pan(page: ScratchPad, event: MotionEvent) {
        val x = (event.x + event.getX(1)) / 2
        val y = (event.y + event.getY(1)) / 2
        val next = PadOffset(
            page.offset.x + (lastX - x) / pxPerDp, page.offset.y + (lastY - y) / pxPerDp,
        ).clamped(extent, window)
        lastX = x
        lastY = y
        if (next != page.offset) {
            page.offset = next
            redraw()
        }
    }

    private fun startStroke(x: Float, y: Float) {
        points.clear()
        points += x
        points += y
        path.rewind()
        path.moveTo(x, y)
        lastX = x
        lastY = y
    }

    private fun moveStroke(x: Float, y: Float) {
        if (abs(x - lastX) < STROKE_DP && abs(y - lastY) < STROKE_DP) return
        path.quadTo(lastX, lastY, (x + lastX) / 2, (y + lastY) / 2)
        points += x
        points += y
        lastX = x
        lastY = y
    }

    private fun endStroke(page: ScratchPad) {
        val stroke = Stroke(points.toFloatArray(), STROKE_DP)
        page.strokes.add(stroke)
        renderedRevision = page.strokes.revision
        extent = PadSize(max(extent.width, stroke.right), max(extent.height, stroke.bottom))
        cacheCanvas?.onPage(page) { renderer.drawStroke(this, stroke) }
        points.clear()
        path.rewind()
        onChange(page)
    }

    private fun erase(page: ScratchPad, x: Float, y: Float) {
        lastX = x
        lastY = y
        if (page.strokes.eraseAt(x, y, ERASER_DP)) redraw()
    }

    companion object {
        private const val STROKE_DP = 2f
        private const val ERASER_DP = 10f
    }
}
