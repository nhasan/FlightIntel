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
    internal val right = (0 until size).maxOf { points[it * 2] } + width / 2
    internal val bottom = (0 until size).maxOf { points[it * 2 + 1] } + width / 2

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

    private val history = ArrayDeque<Change>()
    private val undone = ArrayDeque<Change>()
    var revision = 0L
        private set
    // What the erase under way has taken away so far
    private var erasing: MutableList<Pair<Int, Stroke>>? = null

    val canUndo get() = history.isNotEmpty()
    val canRedo get() = undone.isNotEmpty()
    val isEmpty get() = _strokes.isEmpty() && !background

    /** The pad as it was saved: [strokes], and whether there's an image from before strokes */
    fun load(strokes: List<Stroke>, background: Boolean) {
        _strokes.clear()
        _strokes += strokes
        this.background = background
        history.clear()
        undone.clear()
        erasing = null
        revision = 0
    }

    private fun record(change: Change) {
        history.addLast(change)
        undone.clear()
        revision++
    }

    fun add(stroke: Stroke) {
        cancelErase()
        _strokes += stroke
        record(Change.Drawn(stroke))
    }

    fun startErase() {
        cancelErase()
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
    fun endErase(): Boolean {
        val taken = erasing ?: return false
        erasing = null
        if (taken.isEmpty()) return false
        record(Change.Erased(taken))
        return true
    }

    /** A second finger turns the gesture into a pan, even if the first one touched ink. */
    fun cancelErase() {
        erasing?.let { _strokes.restore(it) }
        erasing = null
    }

    private fun MutableList<Stroke>.restore(removed: List<Pair<Int, Stroke>>) {
        for ([index, stroke] in removed.asReversed()) add(index, stroke)
    }

    /** Takes everything away, the image from before strokes too; undoable */
    fun clear() {
        cancelErase()
        if (isEmpty) return
        record(Change.Cleared(_strokes.toList(), background))
        _strokes.clear()
        background = false
    }

    /** Undoes the last change; whether there was one */
    fun undo(): Boolean {
        cancelErase()
        val change = history.removeLastOrNull() ?: return false
        when (change) {
            is Change.Drawn -> _strokes.removeAt(_strokes.lastIndex)
            is Change.Erased -> _strokes.restore(change.removed)
            is Change.Cleared -> {
                _strokes += change.strokes
                background = change.background
            }
        }
        undone.addLast(change)
        revision++
        return true
    }

    fun redo(): Boolean {
        cancelErase()
        val change = undone.removeLastOrNull() ?: return false
        when (change) {
            is Change.Drawn -> _strokes.add(change.stroke)
            // Replay the removals in the original order. Each index is relative to the previous removal.
            is Change.Erased -> for ([index, _] in change.removed) _strokes.removeAt(index)
            is Change.Cleared -> {
                _strokes.clear()
                background = false
            }
        }
        history.addLast(change)
        revision++
        return true
    }

    /** Completed strokes never change. A shallow copy keeps saves and shares independent of the next gesture. */
    internal fun snapshot(): StrokeSnapshot {
        val pending = erasing
        val committed = if (pending.isNullOrEmpty()) _strokes.toList() else _strokes.toMutableList().apply { restore(pending) }
        return StrokeSnapshot(committed, background)
    }

    fun save(): String = snapshot().encode()

    companion object {
        /** Decode old files a line at a time. An autosaving caller must reject any malformed record. */
        internal inline fun parse(text: String, onInvalid: () -> Unit = {}): List<Stroke> {
            val lines = text.lineSequence().iterator()
            if (!lines.hasNext() || lines.next() != VERSION) {
                onInvalid()
                return emptyList()
            }
            return buildList {
                for (line in lines) {
                    if (line.isBlank()) continue
                    val stroke = parseStroke(line)
                    if (stroke == null) onInvalid() else add(stroke)
                }
            }
        }

        private fun parseStroke(line: String): Stroke? {
            val values = line.split(' ').filter { it.isNotEmpty() }.map { it.toFloatOrNull() ?: return null }
            if (values.size < 3 || values.size % 2 == 0 || values.first() <= 0 || values.any { !it.isFinite() }) {
                return null
            }
            return Stroke(values.drop(1).toFloatArray(), values.first())
        }
    }
}

private const val VERSION = "strokes 1"

internal data class StrokeSnapshot(val strokes: List<Stroke>, val background: Boolean) {
    /** Keep the original one-decimal format for installed pads and older builds. */
    fun encode(): String = buildString {
        appendLine(VERSION)
        for (stroke in strokes) {
            append(format(stroke.width))
            stroke.points.forEach { append(' ').append(format(it)) }
            appendLine()
        }
    }

    private fun format(value: Float) = String.format(Locale.US, "%.1f", value)
}
