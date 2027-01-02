/*
 * FlightIntel for Pilots
 *
 * Copyright 2027 Nadeem Hasan <nhasan@nadmm.com>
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

package com.nadmm.airports.notams

import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.unit.dp
import com.nadmm.airports.ui.FlightIntelPullToRefreshBox
import com.nadmm.airports.ui.RefreshGesture
import com.nadmm.airports.ui.SectionIndexHeading
import com.nadmm.airports.ui.SectionIndexRow
import com.nadmm.airports.ui.refreshSource
import com.nadmm.airports.ui.rememberFilterBarScroll
import com.nadmm.airports.ui.screenContentPadding
import com.nadmm.airports.ui.screenInsets
import com.nadmm.airports.ui.screenLayout
import com.nadmm.airports.ui.scrollingFilterBar
import com.nadmm.airports.ui.sectionIndexWidth

@Composable
internal fun NotamListPanes(
    results: NotamResults, list: LazyListState, showFilters: Boolean, refreshing: Boolean, refresh: () -> Unit,
    controls: @Composable (inPane: Boolean) -> Unit, jump: (NotamSubject) -> Unit, rows: LazyListScope.() -> Unit,
) {
    val subjects = rememberLazyListState()
    val filterScroll = rememberFilterBarScroll(list)
    val enabled = !refreshing
    val gesture = remember(enabled) { RefreshGesture() }
    BoxWithConstraints(Modifier.fillMaxSize().windowInsetsPadding(screenInsets)) {
        // Leave room for all four preview choices, including Custom, in portrait.
        val indexWidth = if (showFilters) screenLayout.sectionIndexWidth(maxWidth, minWidth = 360.dp) else 0.dp
        val indexed = indexWidth > 0.dp
        FlightIntelPullToRefreshBox(gesture, refreshing, refresh, enabled) {
            Row(Modifier.fillMaxSize()) {
                if (indexed) {
                    LazyColumn(
                        Modifier.width(indexWidth).fillMaxHeight().refreshSource(gesture, subjects, enabled),
                        state = subjects, contentPadding = screenContentPadding(top = 8.dp),
                    ) {
                        item("filters") { Column { controls(true) } }
                        if (results.groups.isNotEmpty()) {
                            item("heading") { SectionIndexHeading("Jump to subject", "NOTAMs") }
                        }
                        for ((val subject = key, val notices = value) in results.groups) {
                            item(subject.name) {
                                val count = notices.size
                                SectionIndexRow(
                                    title = subject.title, count = count.toString(),
                                    countDescription = if (count == 1) "1 NOTAM" else "$count NOTAMs",
                                    onClickLabel = "Jump to ${subject.title}",
                                ) { jump(subject) }
                            }
                        }
                    }
                    VerticalDivider()
                }
                val scrolling = if (indexed) Modifier else Modifier.nestedScroll(filterScroll)
                LazyColumn(
                    Modifier.weight(1f).fillMaxHeight().refreshSource(gesture, list, enabled).then(scrolling), state = list,
                ) {
                    // Keep the same item indices through pane changes. A zero-height first
                    // item makes LazyColumn report it can scroll back, blocking pull-to-refresh.
                    if (indexed) item("controls") { Spacer(Modifier.height(8.dp)) }
                    else if (showFilters) scrollingFilterBar(list, filterScroll) { controls(false) }
                    rows()
                }
            }
        }
    }
}
