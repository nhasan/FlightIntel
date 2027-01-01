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

import androidx.compose.foundation.gestures.ScrollableState
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.PullToRefreshDefaults
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp

/** Overlay the content so a refresh never moves the current row, map or chart. */
@Composable
internal fun RefreshProgressBar(modifier: Modifier = Modifier) {
    LinearProgressIndicator(modifier.fillMaxWidth().height(4.dp))
}

@Composable
internal fun BoxScope.LoadingPlaceholder(initial: Boolean, message: String, modifier: Modifier = Modifier) {
    if (initial) CircularProgressIndicator(Modifier.align(Alignment.Center))
    else {
        RefreshProgressBar(modifier.align(Alignment.TopCenter))
        Text(message, Modifier.align(Alignment.Center))
    }
}

/** An empty result or error also ends the first load. Subsequent retries use the refresh bar. */
@Composable
internal fun rememberInitialLoad(waiting: Boolean, request: Any = Unit): Boolean {
    var initial by rememberSaveable(request) { mutableStateOf(waiting) }
    if (initial && !waiting) SideEffect { initial = false }
    return initial && waiting
}

/** A swipe back to the top must end before a new pull can refresh the content. */
internal class RefreshGesture {
    var eligible by mutableStateOf(false)
        private set

    fun begin(scrollState: ScrollableState, enabled: Boolean) {
        eligible = enabled && !scrollState.canScrollBackward
    }

    fun cancel() {
        eligible = false
    }

    // Material can dispatch a release after scrolling has been disabled.
    fun release(enabled: Boolean, onRefresh: () -> Unit) {
        if (!eligible) return
        cancel()
        if (enabled) onRefresh()
    }
}

/** Keep the first touched region in charge even when the drag crosses into another one. */
internal fun Modifier.refreshSource(gesture: RefreshGesture, scrollState: ScrollableState, enabled: Boolean): Modifier =
    pointerInput(gesture, scrollState, enabled) {
        try {
            awaitEachGesture {
                awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                gesture.begin(scrollState, enabled)
            }
        } finally {
            // A responsive layout can replace the scrollable before the finger lifts.
            gesture.cancel()
        }
    }

@Composable
internal fun FlightIntelPullToRefreshBox(
    scrollState: ScrollableState,
    isRefreshing: Boolean,
    onRefresh: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    hasContent: Boolean = true,
    indicatorModifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit,
) {
    // During the first load the screen shows its own progress and still blocks new pulls.
    val available = enabled && !isRefreshing
    val gesture = remember(scrollState, available) { RefreshGesture() }
    FlightIntelPullToRefreshBox(
        gesture, isRefreshing && hasContent, onRefresh, enabled = available,
        modifier = modifier.refreshSource(gesture, scrollState, available),
        indicatorModifier = indicatorModifier, content = content,
    )
}

/** Share one Material indicator across independently scrolling regions of the same page. */
@Composable
internal fun FlightIntelPullToRefreshBox(
    gesture: RefreshGesture,
    isRefreshing: Boolean,
    onRefresh: () -> Unit,
    enabled: Boolean,
    modifier: Modifier = Modifier,
    indicatorModifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit,
) {
    val state = rememberPullToRefreshState()
    PullToRefreshBox(
        // Let the pull arrow retract on release, including when the request finishes quickly.
        isRefreshing = false,
        onRefresh = { gesture.release(enabled, onRefresh) },
        enabled = enabled && gesture.eligible,
        state = state,
        modifier = modifier.fillMaxSize(),
        indicator = {
            val anchor = indicatorModifier.align(Alignment.TopCenter)
            if (isRefreshing) RefreshProgressBar(anchor)
            else if (enabled) PullToRefreshDefaults.Indicator(modifier = anchor, isRefreshing = false, state = state)
        },
        content = content,
    )
}
