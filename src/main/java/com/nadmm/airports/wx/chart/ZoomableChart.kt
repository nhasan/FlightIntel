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

package com.nadmm.airports.wx.chart

import android.graphics.Bitmap
import androidx.compose.animation.core.AnimationState
import androidx.compose.animation.core.DecayAnimationSpec
import androidx.compose.animation.core.VectorConverter
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.animateDecay
import androidx.compose.animation.core.tween
import androidx.compose.animation.rememberSplineBasedDecay
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.center
import androidx.compose.ui.geometry.isSpecified
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.input.pointer.PointerInputScope
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.input.pointer.util.addPointerInputChange
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.toSize
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewmodel.compose.SavedStateHandleSaveableApi
import androidx.lifecycle.viewmodel.compose.saveable
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

private val viewportSaver = Saver<ChartViewport, FloatArray>(
    save = { floatArrayOf(it.image.width.toFloat(), it.image.height.toFloat(), it.zoom, it.center.x, it.center.y) },
    restore = { ChartViewport(IntSize(it[0].toInt(), it[1].toInt()), it[2], Offset(it[3], it[4])) },
)

/** Save the position with the chart, independent of the station entry and the full-screen dialog. */
@OptIn(SavedStateHandleSaveableApi::class)
internal fun SavedStateHandle.chartViewport(): MutableState<ChartViewport> =
    saveable("viewport", stateSaver = viewportSaver) { mutableStateOf(ChartViewport()) }

@Composable
internal fun rememberChartZoom(
    state: ChartState<Bitmap>, saved: MutableState<ChartViewport>,
): ChartZoom = key(state.chart.zoomKey) {
    val scope = rememberCoroutineScope()
    val zoom = remember(scope, saved) { ChartZoom(saved, scope) }
    state.image?.let { image ->
        SideEffect { zoom.showImage(IntSize(image.width, image.height)) }
    }
    zoom
}

@Stable
internal class ChartZoom(saved: MutableState<ChartViewport>, private val scope: CoroutineScope) {
    private var viewport by saved
    private var window = Size.Zero
    private var motion: Job? = null
    val canZoomIn by derivedStateOf { viewport.zoom < ChartViewport.MAX_ZOOM }
    val canZoomOut by derivedStateOf { viewport.zoom > ChartViewport.FIT }

    fun showImage(size: IntSize) {
        val next = viewport.forImage(size)
        if (next == viewport) return
        stop()
        viewport = next
    }

    fun resize(size: IntSize) {
        stop()
        window = size.toSize()
    }

    fun bounds(size: Size) = viewport.bounds(size)

    fun stop() {
        motion?.cancel()
        motion = null
    }

    fun move(factor: Float, focus: Offset, pan: Offset) {
        viewport = viewport.transform(window, viewport.zoom * factor, focus, pan)
    }

    fun zoomIn() = zoomTo(viewport.zoom * 2)
    fun zoomOut() = zoomTo(viewport.zoom / 2)
    fun fit() = zoomTo(ChartViewport.FIT)

    fun doubleTap(point: Offset) {
        if (canZoomOut) fit() else zoomTo(ChartViewport.DOUBLE_TAP_ZOOM, point)
    }

    private fun zoomTo(target: Float, focus: Offset = window.center) {
        stop()
        val start = viewport
        val end = target.coerceIn(ChartViewport.FIT, ChartViewport.MAX_ZOOM)
        motion = scope.launch {
            animate(start.zoom, end, animationSpec = tween(250)) { value, _ ->
                viewport = start.transform(window, value, focus)
            }
        }
    }

    fun fling(velocity: Offset, decay: DecayAnimationSpec<Offset>) {
        if (!canZoomOut) return
        stop()
        val start = viewport
        motion = scope.launch {
            AnimationState(Offset.VectorConverter, Offset.Zero, velocity).animateDecay(decay) {
                val next = start.transform(window, pan = value)
                if (value != Offset.Zero && next == viewport) cancelAnimation()
                viewport = next
            }
        }
    }
}

@Composable
internal fun ZoomableChart(image: Bitmap, description: String, zoom: ChartZoom, modifier: Modifier) {
    val bitmap = remember(image) { image.asImageBitmap() }
    val decay = rememberSplineBasedDecay<Offset>()
    DisposableEffect(zoom, image) { onDispose { zoom.stop() } }
    Canvas(
        modifier.clipToBounds().onSizeChanged(zoom::resize)
            .semantics { role = Role.Image }
            .pointerInput(zoom, image) { detectTapGestures(onDoubleTap = zoom::doubleTap) }
            .pointerInput(zoom, image, decay) { trackChart(zoom, decay) },
        contentDescription = description,
    ) {
        // Read the moving position only during drawing. Always sample the original bitmap.
        val bounds = zoom.bounds(size)
        val scale = bounds.width / bitmap.width
        withTransform({
            translate(bounds.left, bounds.top)
            scale(scale, scale, Offset.Zero)
        }) {
            drawImage(bitmap)
        }
    }
}

private suspend fun PointerInputScope.trackChart(zoom: ChartZoom, decay: DecayAnimationSpec<Offset>) {
    val tracker = VelocityTracker()
    val maximum = viewConfiguration.maximumFlingVelocity
    awaitEachGesture {
        val down = awaitFirstDown(requireUnconsumed = false)
        zoom.stop()
        tracker.resetTracking()
        tracker.addPointerInputChange(down)
        var dragging = false
        var multiple = false
        do {
            val event = awaitPointerEvent()
            val first = event.changes.first()
            if (event.changes.any { it.isConsumed }) return@awaitEachGesture
            if (event.changes.size > 1) multiple = true
            if (!multiple) tracker.addPointerInputChange(first)
            if (!dragging && (multiple || (first.position - down.position).getDistance() > viewConfiguration.touchSlop)) {
                dragging = true
            }
            if (dragging) {
                val focus = event.calculateCentroid(useCurrent = false)
                if (focus.isSpecified) zoom.move(event.calculateZoom(), focus, event.calculatePan())
                event.changes.forEach { it.consume() }
            }
        } while (event.changes.any { it.pressed })

        // Lifting a finger after a pinch must not launch a fling.
        if (dragging && !multiple) {
            val velocity = tracker.calculateVelocity(Velocity(maximum, maximum))
            val speed = Offset(velocity.x, velocity.y)
            if (speed.getDistance() >= viewConfiguration.minimumFlingVelocity) zoom.fling(speed, decay)
        }
    }
}
