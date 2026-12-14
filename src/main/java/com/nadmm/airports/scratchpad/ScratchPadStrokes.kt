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

package com.nadmm.airports.scratchpad

import java.util.Locale
import kotlin.math.hypot

/** A line drawn on the scratch pad: its points, x and y in turn, and its width, all in dp */
class Stroke(val points: FloatArray, val width: Float) {
    val size get() = points.size / 2

    /** Whether it passes within [radius] of ([x], [y]), counting its width */
    fun touches(x: Float, y: Float, radius: Float): Boolean {
        val reach = radius + width / 2
        if (size == 1) return hypot(points[0] - x, points[1] - y) <= reach
        for (i in 0 until size - 1) {
            if (distanceToSegment(x, y, points[2 * i], points[2 * i + 1], points[2 * i + 2], points[2 * i + 3]) <= reach) {
                return true
            }
        }
        return false
    }

    private fun distanceToSegment(px: Float, py: Float, ax: Float, ay: Float, bx: Float, by: Float): Float {
        val dx = bx - ax
        val dy = by - ay
        val lengthSquared = dx * dx + dy * dy
        if (lengthSquared == 0f) return hypot(px - ax, py - ay)
        val t = (((px - ax) * dx + (py - ay) * dy) / lengthSquared).coerceIn(0f, 1f)
        return hypot(px - (ax + t * dx), py - (ay + t * dy))
    }
}

/**
 * What's drawn on the scratch pad, as strokes rather than pixels, so it's
 * drawn in the colours of the theme in use, and the eraser takes strokes
 * away. Each change can be undone: a stroke drawn, an erase, a clear. A pad
 * saved as an image, before strokes, is kept as [background] until cleared.
 */
class ScratchPadStrokes {
    private val _strokes = ArrayList<Stroke>()
    val strokes: List<Stroke> get() = _strokes

    /** A pad drawn before strokes, as an image; true while it's shown */
    var background = false
        private set

    private sealed interface Change {
        class Drawn(val stroke: Stroke) : Change
        /** What one erase took away, by where each was */
        class Erased(val removed: List<Pair<Int, Stroke>>) : Change
        class Cleared(val strokes: List<Stroke>, val background: Boolean) : Change
    }

    private val history = ArrayList<Change>()
    // What the erase under way has taken away so far
    private var erasing: MutableList<Pair<Int, Stroke>>? = null

    val canUndo get() = history.isNotEmpty()
    val isEmpty get() = _strokes.isEmpty() && !background

    /** The pad as it was saved: [strokes], and whether there's an image from before strokes */
    fun load(strokes: List<Stroke>, background: Boolean) {
        _strokes.clear()
        _strokes += strokes
        this.background = background
        history.clear()
    }

    fun add(stroke: Stroke) {
        _strokes += stroke
        history += Change.Drawn(stroke)
    }

    fun startErase() {
        erasing = ArrayList()
    }

    /** Takes away the strokes within [radius] of ([x], [y]); whether it took any */
    fun eraseAt(x: Float, y: Float, radius: Float): Boolean {
        val taken = erasing ?: return false
        var any = false
        for (i in _strokes.indices.reversed()) {
            val stroke = _strokes[i]
            if (stroke.touches(x, y, radius)) {
                // Where it was among those left, to put it back there
                taken += i to stroke
                _strokes.removeAt(i)
                any = true
            }
        }
        return any
    }

    /** Ends the erase: all it took away is undone at once */
    fun endErase() {
        val taken = erasing ?: return
        erasing = null
        if (taken.isNotEmpty()) history += Change.Erased(taken.toList())
    }

    /** Takes everything away, the image from before strokes too; undoable */
    fun clear() {
        if (isEmpty) return
        history += Change.Cleared(_strokes.toList(), background)
        _strokes.clear()
        background = false
    }

    /** Undoes the last change; whether there was one */
    fun undo(): Boolean {
        val change = history.removeLastOrNull() ?: return false
        when (change) {
            is Change.Drawn -> _strokes.remove(change.stroke)
            // Back where each was, the last taken first
            is Change.Erased -> change.removed.asReversed().forEach { (i, s) -> _strokes.add(i.coerceAtMost(_strokes.size), s) }
            is Change.Cleared -> {
                _strokes += change.strokes
                background = change.background
            }
        }
        return true
    }

    /** The strokes as text, a line each: its width, then its points */
    fun save(): String = buildString {
        appendLine(VERSION)
        for (stroke in _strokes) {
            append(format(stroke.width))
            stroke.points.forEach { append(' ').append(format(it)) }
            appendLine()
        }
    }

    companion object {
        private const val VERSION = "strokes 1"

        private fun format(value: Float) = String.format(Locale.US, "%.1f", value)

        /** Strokes saved by [save]; none from text it can't read */
        fun parse(text: String): List<Stroke> {
            val lines = text.lines()
            if (lines.firstOrNull() != VERSION) return emptyList()
            return lines.drop(1).mapNotNull { line ->
                val values = line.trim().split(' ').filter { it.isNotEmpty() }.map { it.toFloatOrNull() ?: return@mapNotNull null }
                if (values.size < 3 || values.size % 2 == 0) return@mapNotNull null
                Stroke(values.drop(1).toFloatArray(), values[0])
            }
        }
    }
}
