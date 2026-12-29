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

package com.nadmm.airports.afd

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.booleanResource
import androidx.compose.ui.res.dimensionResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nadmm.airports.R
import com.nadmm.airports.aeronav.PublicationRows
import com.nadmm.airports.aeronav.PublicationViewModel
import com.nadmm.airports.datis.DatisReports
import com.nadmm.airports.datis.DatisState
import com.nadmm.airports.datis.DatisType
import com.nadmm.airports.tfr.NearbyTfrSummary
import com.nadmm.airports.ui.ExpandableSection
import com.nadmm.airports.ui.Feedback
import com.nadmm.airports.ui.FeedbackHost
import com.nadmm.airports.ui.liveTimeMillis
import com.nadmm.airports.ui.screenInsets
import com.nadmm.airports.utils.TimeUtils
import kotlinx.coroutines.launch

// Stable sections keep the chart target and scroll position independent of feed updates and column count.
private enum class Section { HEADER, COMMUNICATIONS, OVERVIEW, CHARTS }

@Composable
internal fun AirportDetailsScreen(
    data: AirportDetailsData, favorite: Boolean, tfrs: NearbyTfrSummary?, tfrWarning: String?,
    notams: KeyNotams?, weather: AirportObservations, refreshing: Boolean,
    datis: DatisState, localTime: Boolean, actions: AirportOverviewActions, feedback: Feedback,
    publications: PublicationViewModel, downloads: () -> Unit, list: LazyListState,
) {
    // After process death the short placeholder can clamp the saved offset inside this item.
    // Wait for its local file scan only when restoring here. A fresh visit never waits for it.
    if (remember(list) { list.firstVisibleItemIndex == Section.CHARTS.ordinal }) {
        val files by publications.state.collectAsStateWithLifecycle()
        if (!files.loaded) {
            AirportProgress()
            return
        }
    }
    val scope = rememberCoroutineScope()
    val now = liveTimeMillis()
    val overview = data.overview
    val sun = rememberSunDisplay(data, now, localTime)
    val site = overview.airport.siteNumber
    var expanded by rememberSaveable(site) { mutableStateOf(emptySet<AirportGroup>()) }
    var remarkQuery by rememberSaveable(site) { mutableStateOf<String?>(null) }
    val remarksOpen = AirportGroup.ADDITIONAL_REMARKS in expanded
    val matches = remember(data.additionalRemarks, remarksOpen, remarkQuery) {
        if (remarksOpen) matchingRemarks(data.additionalRemarks, remarkQuery) else emptyList()
    }
    // Leave room for matches above the keyboard. Only explicit taps should move the list.
    fun revealRemarks() {
        val heading = list.layoutInfo.visibleItemsInfo.firstOrNull { it.key == AirportGroup.ADDITIONAL_REMARKS }
        if (heading != null) scope.launch { list.animateScrollToItem(heading.index) }
    }
    var fssExpanded by rememberSaveable(site) { mutableStateOf(false) }
    // Lazy items that are offscreen when Android saves the page can lose their local state.
    var rawReports by rememberSaveable(site) { mutableStateOf(emptySet<DatisType>()) }
    var radio by rememberSaveable(site) { mutableStateOf<String?>(null) }
    val selectRadio = { service: String? -> radio = service }
    var pullFromTop by remember { mutableStateOf(true) }

    PullToRefreshBox(
        isRefreshing = refreshing, onRefresh = actions.refresh, enabled = pullFromTop,
        modifier = Modifier.fillMaxSize().windowInsetsPadding(screenInsets)
            .pointerInput(list) {
                // Scrolling back to the top must never turn into a refresh in the same gesture.
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                    pullFromTop = !list.canScrollBackward
                }
            },
    ) {
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val wide = booleanResource(R.bool.facility_wide_layout) &&
                maxWidth >= 600.dp * LocalDensity.current.fontScale.coerceAtLeast(1f)
            // Long reports need the full width. Keep the usual paired layout at other airports.
            val pairedRadios = wide && overview.datis == null
            LazyColumn(
                Modifier.fillMaxSize(), state = list,
                contentPadding = PaddingValues(
                    start = dimensionResource(R.dimen.padding_left), end = dimensionResource(R.dimen.padding_right),
                    bottom = 12.dp,
                ),
            ) {
                items(Section.entries, key = { it.name }) { section ->
                    when (section) {
                        Section.HEADER -> AirportHeader(
                            overview, favorite, overview.cycleEnd?.let { now >= it } == true,
                            tfrs, tfrWarning, refreshing, actions,
                        ) {
                            scope.launch { list.animateScrollToItem(Section.CHARTS.ordinal) }
                        }
                        Section.COMMUNICATIONS -> if (!pairedRadios) {
                            AirportCommunications(overview, actions, radio, selectRadio) {
                                overview.datis?.let { code ->
                                    DatisSection(
                                        code, datis, localTime, wide, list.canScrollBackward, actions, feedback, rawReports,
                                    ) { type ->
                                        rawReports = if (type in rawReports) rawReports - type else rawReports + type
                                    }
                                }
                            }
                        }
                        Section.OVERVIEW -> SectionPair(wide, first = {
                            if (pairedRadios) AirportCommunications(overview, actions, radio, selectRadio)
                            AirportFlightDetails(data, now, notams, weather, refreshing, actions)
                        }) {
                            AirportWeatherSection(data, now, weather, refreshing, actions)
                            AirportRemarks(data.remarks)
                        }
                        Section.CHARTS -> SectionPair(wide, first = {
                            AirportLinkCard(stringResource(R.string.charts_publications)) {
                                PublicationRows(publications, now, localTime, downloads) { procedures ->
                                    LinkRows(overview.airport.chartLinks(procedures, data.sectional), actions.open)
                                }
                            }
                        }) {
                            AirportLinkCard(stringResource(R.string.nearby_facilities)) {
                                LinkRows(nearbyFacilities, actions.open)
                                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                                FssOutletsSection(
                                    data.fssOutlets, data.radius, fssExpanded, { fssExpanded = !fssExpanded }, actions.open,
                                )
                            }
                            if (wide) HomeAirportCard(data.home, actions.open)
                        }
                    }
                }
                airportInformation(data, wide, expanded, actions, sun, matches, remarkQuery, onQuery = {
                    if (remarkQuery == null && it != null) revealRemarks()
                    remarkQuery = it
                }) { group ->
                    if (group == AirportGroup.ADDITIONAL_REMARKS) {
                        if (!remarksOpen) revealRemarks()
                        remarkQuery = null
                    }
                    expanded = if (group in expanded) expanded - group else expanded + group
                }
                if (!wide) item("home") { HomeAirportCard(data.home, actions.open) }
                item("dates") { AirportDataFooter(overview, localTime) }
            }
        }
        FeedbackHost(feedback, Modifier.align(Alignment.BottomCenter))
    }
}

@Composable
internal fun AirportDataFooter(overview: AirportOverview, localTime: Boolean) {
    val start = overview.cycleStart ?: return
    val end = overview.cycleEnd ?: return
    val context = LocalContext.current
    val dates = remember(context, start, end, localTime) {
        if (localTime) TimeUtils.formatDateRangeLocal(context, start, end)
        else TimeUtils.formatDateRangeUTC(context, start, end)
    }
    Text(
        "Airport data · $dates", Modifier.fillMaxWidth().padding(top = 16.dp),
        textAlign = TextAlign.Center, style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

@Composable
private fun DatisSection(
    code: String, state: DatisState, localTime: Boolean, wide: Boolean, scrolled: Boolean,
    actions: AirportOverviewActions, feedback: Feedback, raw: Set<DatisType>, toggleRaw: (DatisType) -> Unit,
) {
    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
    ExpandableSection(
        stringResource(R.string.datis), state.expanded, actions.toggleDatis,
        // Keep a pull from the top available when a cached report opens.
        revealOnExpand = scrolled,
    ) {
        DatisReports(
            code, state, localTime, wide, raw, feedback, toggleRaw,
            refresh = { actions.retry(AirportFeed.DATIS) },
        )
    }
}

@Composable
internal fun SectionPair(wide: Boolean, first: @Composable () -> Unit, second: @Composable () -> Unit) {
    if (wide) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            Column(Modifier.weight(1f)) { first() }
            Column(Modifier.weight(1f)) { second() }
        }
    } else {
        Column(Modifier.fillMaxWidth()) {
            first()
            second()
        }
    }
}
