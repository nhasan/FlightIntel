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

package com.nadmm.airports.ui.navigation

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.systemGestures
import androidx.compose.foundation.layout.union
import androidx.compose.material3.DrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalViewConfiguration
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import kotlin.math.abs

/** Observe the start edge after the page has handled its own map, pager and scroll gestures. */
@Composable
internal fun Modifier.drawerEdge(drawer: DrawerState, open: () -> Unit): Modifier {
    val insets = WindowInsets.systemGestures.union(WindowInsets.displayCutout)
    val direction = LocalLayoutDirection.current
    val rtl = direction == LayoutDirection.Rtl
    val width = with(LocalDensity.current) { 24.dp.toPx() }
    val slop = LocalViewConfiguration.current.touchSlop
    val swipe = remember(width, slop) { DrawerEdgeSwipe(width, slop) }
    return nestedScroll(swipe).pointerInput(drawer, swipe, rtl, insets) {
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false)
            if (!drawer.isClosed || drawer.isAnimationRunning) return@awaitEachGesture
            val inset = if (rtl) insets.getRight(this, direction) else insets.getLeft(this, direction)
            val start = if (rtl) size.width - down.position.x else down.position.x
            swipe.begin(start - inset)
            while (swipe.tracking) {
                val change = awaitPointerEvent().changes.singleOrNull() ?: break
                if (!change.pressed) break
                val delta = change.position - down.position
                if (swipe.move(if (rtl) -delta.x else delta.x, delta.y, change.isConsumed)) {
                    change.consume()
                    open()
                }
            }
        }
    }
}

internal class DrawerEdgeSwipe(private val width: Float, private val slop: Float) : NestedScrollConnection {
    var tracking = false
        private set
    private var claimed = false
    private var atBoundary = false

    fun begin(distanceFromInset: Float) {
        tracking = distanceFromInset in 0f..width
        claimed = false
        atBoundary = false
    }

    /** A pager can claim a drag on the first page without actually scrolling it. */
    override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
        if (tracking && source == NestedScrollSource.UserInput) {
            if (consumed != Offset.Zero) tracking = false
            if (available.x != 0f) atBoundary = true
        }
        return Offset.Zero
    }

    fun move(inward: Float, vertical: Float, consumed: Boolean): Boolean {
        if (inward < -slop || abs(vertical) > maxOf(slop, inward)) tracking = false
        claimed = claimed || consumed
        if (!tracking || (claimed && !atBoundary) || inward < maxOf(2 * slop, width)) return false
        tracking = false
        return true
    }
}
