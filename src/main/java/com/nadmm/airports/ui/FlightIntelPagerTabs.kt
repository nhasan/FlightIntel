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

import androidx.compose.foundation.pager.PagerState
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import kotlinx.coroutines.launch

/** Fixed tabs in page order. The caller owns the pager, scroll gestures and insets. */
@Composable
internal fun FlightIntelPagerTabs(pager: PagerState, labels: List<String>, modifier: Modifier = Modifier) {
    val scope = rememberCoroutineScope()
    val selected = pager.currentPage
    PrimaryTabRow(selectedTabIndex = selected, modifier = modifier) {
        for ([index, label] in labels.withIndex()) {
            Tab(
                selected = selected == index,
                onClick = { scope.launch { pager.animateScrollToPage(index) } },
                text = { Text(label) },
            )
        }
    }
}
