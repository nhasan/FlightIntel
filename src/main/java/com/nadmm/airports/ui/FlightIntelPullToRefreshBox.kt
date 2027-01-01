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
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.PullToRefreshDefaults
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput

/** A swipe back to the top must end before a new pull can refresh the content. */
internal class RefreshGesture(private val scrollState: ScrollableState) {
    var eligible by mutableStateOf(false)
        private set

    fun begin(enabled: Boolean) {
        eligible = enabled && !scrollState.canScrollBackward
    }

    // Material can dispatch a release after scrolling has been disabled.
    fun release(enabled: Boolean, onRefresh: () -> Unit) {
        if (!eligible) return
        eligible = false
        if (enabled) onRefresh()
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
    val showRefresh = isRefreshing && hasContent
    val gesture = remember(scrollState, available) { RefreshGesture(scrollState) }
    val state = rememberPullToRefreshState()
    PullToRefreshBox(
        isRefreshing = showRefresh,
        onRefresh = { gesture.release(available, onRefresh) },
        enabled = available && gesture.eligible,
        state = state,
        modifier = modifier.fillMaxSize().pointerInput(gesture) {
            awaitEachGesture {
                awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                gesture.begin(available)
            }
        },
        indicator = {
            PullToRefreshDefaults.Indicator(
                modifier = indicatorModifier.align(Alignment.TopCenter), isRefreshing = showRefresh, state = state,
            )
        },
        content = content,
    )
}
