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

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.PullToRefreshDefaults
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import com.nadmm.airports.R

/** Lists support pull-to-refresh. Maps use the toolbar so panning never refreshes the feed. */
@Composable
internal fun NoticeActions(
    searchOpen: Boolean, toggleSearch: () -> Unit, refresh: (() -> Unit)? = null, refreshEnabled: Boolean = true,
) {
    TooltipIconButton(
        R.drawable.ic_outline_search_24, if (searchOpen) "Close search" else stringResource(R.string.search),
        onClick = toggleSearch,
    )
    if (refresh != null) {
        TooltipIconButton(
            R.drawable.ic_outline_refresh_24, stringResource(R.string.refresh), enabled = refreshEnabled, onClick = refresh,
        )
    }
}

/** Keep focus independent of where a responsive toolbar places its search field. */
@Composable
internal fun rememberNoticeSearchFocus(open: Boolean): FocusRequester {
    val requester = remember { FocusRequester() }
    // Open the keyboard only after a tap on Search, never when restoring a query.
    var wasOpen by remember { mutableStateOf(open) }
    LaunchedEffect(open) {
        if (open && !wasOpen) requester.requestFocus()
        wasOpen = open
    }
    return requester
}

@Composable
internal fun NoticeSearchField(
    label: String,
    field: TextFieldState,
    requester: FocusRequester,
    onClose: () -> Unit,
) {
    OutlinedTextField(
        state = field,
        modifier = Modifier.fillMaxWidth()
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal))
            .padding(horizontal = ScreenPadding)
            .focusRequester(requester),
        label = { Text(label) },
        trailingIcon = {
            IconButton(onClick = onClose) {
                Icon(painterResource(R.drawable.ic_cancel_24), contentDescription = "Close search")
            }
        },
        lineLimits = TextFieldLineLimits.SingleLine,
    )
}

/** A swipe back up the list must not turn into a refresh when it reaches the top. */
@Composable
internal fun NoticeRefreshBox(
    list: LazyListState, refreshing: Boolean, onRefresh: () -> Unit,
    modifier: Modifier = Modifier, indicatorModifier: Modifier = Modifier, content: @Composable BoxScope.() -> Unit,
) {
    var pullFromTop by remember(list) { mutableStateOf(true) }
    val state = rememberPullToRefreshState()
    PullToRefreshBox(
        isRefreshing = refreshing, onRefresh = onRefresh, enabled = pullFromTop, state = state,
        indicator = {
            PullToRefreshDefaults.Indicator(
                modifier = indicatorModifier.align(Alignment.TopCenter), isRefreshing = refreshing, state = state,
            )
        },
        modifier = modifier.fillMaxSize().pointerInput(list) {
            awaitEachGesture {
                awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                pullFromTop = !list.canScrollBackward
            }
        },
        content = content,
    )
}
