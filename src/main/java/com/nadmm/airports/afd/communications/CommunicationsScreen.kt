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

package com.nadmm.airports.afd.communications

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.rememberNestedScrollInteropConnection
import androidx.compose.ui.res.booleanResource
import androidx.compose.ui.res.dimensionResource
import androidx.compose.ui.unit.dp
import com.nadmm.airports.R
import com.nadmm.airports.afd.AirportDataFooter
import com.nadmm.airports.afd.AirportOverview
import com.nadmm.airports.afd.AirportSummaryCard
import com.nadmm.airports.afd.ExpandableAirportSection
import com.nadmm.airports.afd.altitudeSummary
import com.nadmm.airports.ui.facilityCardColors
import com.nadmm.airports.ui.fragmentInsets
import com.nadmm.airports.ui.liveTimeMillis
import com.nadmm.airports.utils.DataUtils
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun CommunicationsScreen(
    data: Communications, startContacts: Boolean, localTime: Boolean, dial: (String) -> Unit,
) {
    val frequencies = rememberLazyListState()
    val contacts = rememberLazyListState()
    // An inactive pager page and its lazy items may both be disposed when Android saves the view.
    val expanded = rememberSaveable(data.overview.airport.siteNumber) { mutableStateOf(emptySet<String>()) }
    val both = data.hasContacts && data.hasFrequencies
    Column(Modifier.fillMaxSize().windowInsetsPadding(fragmentInsets)) {
        if (both) {
            val pager = rememberPagerState(initialPage = if (startContacts) 1 else 0) { 2 }
            val scope = rememberCoroutineScope()
            PrimaryTabRow(pager.currentPage) {
                for ([index, title] in listOf("Frequencies", "Contacts").withIndex()) {
                    Tab(
                        selected = pager.currentPage == index,
                        onClick = { scope.launch { pager.animateScrollToPage(index) } },
                        text = { Text(title) },
                    )
                }
            }
            HorizontalPager(pager, Modifier.weight(1f)) { page ->
                Page(data, page == 1, if (page == 1) contacts else frequencies, expanded, localTime, dial)
            }
        } else {
            Page(data, data.hasContacts, if (data.hasContacts) contacts else frequencies, expanded, localTime, dial)
        }
    }
}

@Composable
private fun Page(
    data: Communications, contacts: Boolean, scroll: LazyListState,
    expanded: MutableState<Set<String>>, localTime: Boolean, dial: (String) -> Unit,
) {
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val start = dimensionResource(R.dimen.padding_left)
        val end = dimensionResource(R.dimen.padding_right)
        val wide = booleanResource(R.bool.facility_wide_layout) &&
            maxWidth >= 600.dp * LocalDensity.current.fontScale.coerceAtLeast(1f)
        LazyColumn(
            Modifier.fillMaxSize().nestedScroll(rememberNestedScrollInteropConnection()), state = scroll,
            contentPadding = PaddingValues(start = start, end = end, top = 12.dp, bottom = 16.dp),
        ) {
            item("summary") { Summary(data.overview) }
            when {
                contacts -> contactContent(data, wide, expanded, dial)
                data.hasFrequencies -> frequencyContent(data, wide, expanded)
                else -> item("empty") {
                    Text("No communications listed.", Modifier.padding(vertical = 16.dp))
                }
            }
            item("dates") { AirportDataFooter(data.overview, localTime) }
        }
    }
}

@Composable
private fun Summary(overview: AirportOverview) {
    val colors = MaterialTheme.colorScheme
    val type = MaterialTheme.typography
    val now = liveTimeMillis()
    AirportSummaryCard(overview.airport) {
        Column(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            if (overview.location.isNotBlank()) Text(overview.location, style = type.bodyMedium)
            overview.altitudeSummary?.let { Text(it.replace(" ft MSL", "\u00a0ft\u00a0MSL"), style = type.bodyMedium) }
            if (!overview.airport.operational) {
                Text(DataUtils.decodeStatus(overview.airport.status), color = colors.error, style = type.labelLarge)
            }
            if (overview.cycleEnd?.let { now >= it } == true) {
                Text("Airport data expired", color = colors.error, style = type.labelLarge)
            }
        }
    }
}

@Composable
internal fun AdditionalCard(
    title: String, count: Int, open: MutableState<Set<String>>, content: @Composable () -> Unit,
) {
    val expanded = title in open.value
    Card(Modifier.fillMaxWidth().padding(top = 12.dp), colors = facilityCardColors()) {
        ExpandableAirportSection(
            if (expanded) title else "$title · $count", expanded,
            toggle = { open.value = if (expanded) open.value - title else open.value + title },
            content = content,
        )
    }
}
