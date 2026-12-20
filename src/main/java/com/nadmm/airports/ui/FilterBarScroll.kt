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

package com.nadmm.airports.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp

/** Observe actual list travel without consuming any of it or counting overscroll. */
internal class FilterBarScroll(
    private val revealPx: Float,
    private val hidePx: Float,
) : NestedScrollConnection {
    var revealed by mutableStateOf(false)
        private set
    private var travel = 0f

    override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
        // Measure from the furthest point reached. Small reversals cancel out.
        val towardToggle = if (revealed) -consumed.y else consumed.y
        travel = (travel + towardToggle).coerceAtLeast(0f)
        val threshold = if (revealed) hidePx else revealPx
        if (travel >= threshold) {
            revealed = !revealed
            travel = 0f
        }
        return Offset.Zero
    }

    fun resetAtTop() {
        // At the top the header is already visible and should move with the list.
        revealed = false
        travel = 0f
    }
}

@Composable
internal fun FilterBarScroll.revealFraction(keepVisible: Boolean = false) = animateFloatAsState(
    targetValue = if (revealed || keepVisible) 1f else 0f,
    animationSpec = tween(150),
    label = "Reveal filters",
)

/** Follow the list for the first bar height. A reversal can reveal it over any row. */
internal fun LazyListState.filterBarOffset(height: Float, reveal: Float, index: Int = 0): Float {
    val distance = when {
        firstVisibleItemIndex < index -> 0f
        firstVisibleItemIndex == index -> firstVisibleItemScrollOffset.toFloat()
        else -> height
    }
    return -minOf(distance, height * (1f - reveal))
}

@Composable
internal fun rememberFilterBarScroll(
    listState: LazyListState,
    onScrolledDown: (Boolean) -> Unit = {},
): FilterBarScroll {
    val onScroll by rememberUpdatedState(onScrolledDown)
    val density = LocalDensity.current
    val filterScroll = remember(density) {
        with(density) { FilterBarScroll(revealPx = 24.dp.toPx(), hidePx = 36.dp.toPx()) }
    }
    LaunchedEffect(listState, filterScroll) {
        snapshotFlow { listState.canScrollBackward }.collect { scrolled ->
            if (!scrolled) filterScroll.resetAtTop()
            onScroll(scrolled)
        }
    }
    return filterScroll
}

internal fun LazyListScope.scrollingFilterBar(
    listState: LazyListState,
    filterScroll: FilterBarScroll,
    controls: @Composable () -> Unit,
) {
    stickyHeader(key = "controls") { index ->
        val reveal by filterScroll.revealFraction()
        Surface(
            Modifier.fillMaxWidth().graphicsLayer {
                translationY = listState.filterBarOffset(size.height, reveal, index)
            },
        ) {
            Column { controls() }
        }
    }
}
