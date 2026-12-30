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

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.systemGestureExclusion
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.neverEqualPolicy
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke as StrokeStyle
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.input.pointer.PointerInputScope
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.IntSize
import kotlin.math.max

@Composable
internal fun ScratchPadCanvas(
    state: ScratchPadState, style: PadStyle, interactive: Boolean,
    onStart: () -> Unit, onChange: (ScratchPad) -> Unit,
) {
    var pixels by remember { mutableStateOf(IntSize.Zero) }
    val start by rememberUpdatedState(onStart)
    val change by rememberUpdatedState(onChange)
    Box(Modifier.fillMaxSize().clipToBounds().onSizeChanged { pixels = it }) {
        val pad = state.pad ?: return@Box
        if (pixels.width == 0 || pixels.height == 0) return@Box
        val renderer = remember(style, pixels) { ScratchPadRenderer(style, pixels.width, pixels.height) }
        val surface = remember(pad, renderer) {
            val viewport = ScratchPadViewport(pad, pixels, style.density, style.legacySize(pad.legacy?.mask))
            PadSurface(viewport, renderer, Color(style.ink))
        }
        SideEffect { surface.sync() }
        val input = if (interactive) {
            val area = surface.viewport.writingArea(surface.writingLine)
            val tool = state.tool
            Modifier.systemGestureExclusion { area }.pointerInput(surface, tool) {
                handleGestures(surface, tool, { start() }, { change(pad) })
            }
        } else Modifier
        Canvas(
            modifier = Modifier.fillMaxSize().then(input),
            contentDescription = "${pad.template.title} pad. Use two fingers to pan.",
        ) { surface.draw(this) }
    }
}

private suspend fun PointerInputScope.handleGestures(
    surface: PadSurface, tool: PadTool, onStart: () -> Unit, onChange: () -> Unit,
) {
    val gesture = surface.gesture
    awaitEachGesture {
        val down = awaitFirstDown()
        down.consume()
        onStart()
        val revision = surface.viewport.pad.strokes.revision
        try {
            gesture.start(tool, down.position)
            surface.invalidate()
            while (true) {
                val changes = awaitPointerEvent().changes
                if (changes.any { it.isConsumed } || revision != surface.viewport.pad.strokes.revision) break
                val first = changes.first()
                when {
                    changes.size == 2 && changes.all { it.pressed } -> {
                        gesture.pan((first.position + changes[1].position) / 2f)
                    }
                    // Once a finger lifts, wait for all contacts to leave before starting another edit.
                    changes.size != 1 || first.id != down.id || gesture.tool == null -> break
                    first.pressed -> gesture.move(first.position)
                    else -> {
                        first.consume()
                        surface.writingLine = first.position.y
                        if (gesture.finish(first.position)) {
                            surface.committed(tool)
                            onChange()
                        }
                        break
                    }
                }
                changes.forEach { it.consume() }
                surface.invalidate()
            }
        } finally {
            // Includes input cancellation on a tool switch, resize, open menu or entry pause.
            gesture.cancel()
            surface.invalidate()
        }
    }
}

/** Keep pointer updates in the draw phase. Only a completed edit goes to the ViewModel. */
private class PadSurface(
    val viewport: ScratchPadViewport, private val renderer: ScratchPadRenderer, private val ink: Color,
) {
    private val pad = viewport.pad
    private val strokes = pad.strokes
    private val path = Path()
    val gesture = ScratchPadGesture(viewport, path::addPoint)
    var writingLine by mutableFloatStateOf(0f)
    // Points, pan and partial erasures change in place even when the active tool stays the same.
    private var preview by mutableStateOf<PadTool?>(null, neverEqualPolicy())
    private var revision = -1L
    private var cachedCount = -1
    private var cachedOffset = PadOffset()

    fun invalidate() {
        preview = gesture.tool
    }

    /** Undo, Redo and Clear can replace ink even when the number of strokes stays the same. */
    fun sync() {
        if (revision == strokes.revision) return
        gesture.cancel()
        viewport.refresh()
        revision = strokes.revision
        cachedCount = -1
        invalidate()
    }

    fun committed(tool: PadTool) {
        if (tool == PadTool.DRAW && cachedCount == strokes.strokes.size - 1 && cachedOffset == pad.offset) {
            val stroke = strokes.strokes.last()
            renderer.append(stroke, pad.offset)
            viewport.include(stroke)
            cachedCount++
            revision = strokes.revision
        } else sync()
    }

    fun draw(scope: DrawScope) = with(scope) {
        // During an erase the visible list changes before the edit receives a revision.
        if (cachedCount != strokes.strokes.size || cachedOffset != pad.offset) {
            renderer.drawPage(
                pad.template, checkNotNull(pad.size), max(viewport.extent.width, viewport.window.width),
                strokes.strokes, pad.legacy?.mask?.takeIf { strokes.background }, pad.offset,
            )
            cachedCount = strokes.strokes.size
            cachedOffset = pad.offset
        }
        drawImage(renderer.image)
        onPage(viewport.density, pad.offset) {
            when (preview) {
                PadTool.DRAW -> drawInk(path, ink, STROKE_DP)
                PadTool.ERASE -> drawCircle(ink, ERASER_DP, gesture.last, style = StrokeStyle(1f))
                null -> Unit
            }
        }
        scale(viewport.density, pivot = Offset.Zero) {
            val window = viewport.window
            val extent = viewport.extent
            val indicator = ink.copy(alpha = 0x55 / 255f)
            if (extent.height > window.height + 1f) {
                val top = pad.offset.y * window.height / extent.height
                val x = window.width - 3f
                drawLine(
                    indicator, Offset(x, top), Offset(x, top + window.height * window.height / extent.height),
                    strokeWidth = 3f, cap = StrokeCap.Round,
                )
            }
            if (extent.width > window.width + 1f) {
                val left = pad.offset.x * window.width / extent.width
                val y = window.height - 3f
                drawLine(
                    indicator, Offset(left, y), Offset(left + window.width * window.width / extent.width, y),
                    strokeWidth = 3f, cap = StrokeCap.Round,
                )
            }
        }
    }
}
