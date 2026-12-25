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

package com.nadmm.airports.afd.navaid

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.booleanResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.nadmm.airports.R
import com.nadmm.airports.afd.AirportDataFooter
import com.nadmm.airports.afd.AirportSubscreenHeader
import com.nadmm.airports.afd.AirportToolbar
import com.nadmm.airports.afd.navaid.map.NavaidMap
import com.nadmm.airports.ui.FacilityList
import com.nadmm.airports.ui.FacilityPager
import com.nadmm.airports.ui.FacilitySortMenu
import com.nadmm.airports.ui.fragmentInsets
import com.nadmm.airports.ui.map.FacilityMapState

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun NearbyNavaidsScreen(
    page: NavaidPage<NearbyNavaids>, map: FacilityMapState, localTime: Boolean,
    navigate: () -> Unit, search: () -> Unit, retry: () -> Unit, open: (Navaid) -> Unit,
) {
    val data = page.data
    // Reserve Back, Search and Sort on both tabs so a swipe never changes the title.
    val compact = LocalWindowInfo.current.containerDpSize.width < 160.dp + 155.dp * LocalDensity.current.fontScale
    var order by rememberSaveable { mutableStateOf(NavaidOrder.NEAREST) }
    val scroll = rememberLazyListState()
    // On Back the new Compose view gets insets a frame late. Populate them before the first
    // measure so the temporarily taller viewport cannot clamp a restored list near its end.
    val view = LocalView.current
    DisposableEffect(view, WindowInsets.safeDrawing) {
        view.rootWindowInsets?.let(view::dispatchApplyWindowInsets)
        onDispose {}
    }
    FacilityPager(
        nearby = true, choose = null, scroll = scroll, snackbar = remember { SnackbarHostState() },
        toolbar = { list, behavior ->
            AirportToolbar(
                title = if (compact) "Navaids" else "Nearby Navaids",
                subtitle = data?.let { "${it.count} · ${it.origin.radiusNm} NM" },
                navigate = navigate, search = search, behavior = behavior,
            ) {
                if (list && data != null && data.rows.isNotEmpty()) {
                    FacilitySortMenu(
                        NavaidOrder.entries, order, NavaidOrder::label, enabled = { true },
                        select = {
                            if (it != order) {
                                order = it
                                scroll.requestScrollToItem(0)
                            }
                        },
                    ) { expand ->
                        IconButton(
                            onClick = expand, modifier = Modifier.semantics { stateDescription = order.label },
                        ) { Icon(painterResource(R.drawable.ic_outline_sort_24), "Sort navaids") }
                    }
                }
            }
        },
        filters = { if (data != null) AirportSubscreenHeader(data.overview) },
    ) { list, active ->
        when {
            data == null -> NavaidStatus(page.loading, "Nearby navaids unavailable.", retry)
            !list -> NavaidMap(data, map, active, open)
            data.rows.isEmpty() -> NavaidStatus(
                false, "No navaids within ${data.origin.radiusNm} NM of ${data.overview.airport.code}.",
            )
            else -> BoxWithConstraints(Modifier.fillMaxSize().windowInsetsPadding(fragmentInsets)) {
                val rows = remember(data, order) { order.sort(data.rows) }
                val wide = booleanResource(R.bool.facility_wide_layout) &&
                    maxWidth >= 540.dp * LocalDensity.current.fontScale.coerceAtLeast(1f)
                FacilityList(scroll) {
                    items(rows, key = { it.rowId }) { navaid ->
                        Box(Modifier.padding(horizontal = 12.dp).padding(bottom = 8.dp)) {
                            NavaidCard(navaid, wide) { open(navaid) }
                        }
                    }
                    item("dates") { AirportDataFooter(data.overview, localTime) }
                }
            }
        }
    }
}

@Composable
internal fun NavaidStatus(loading: Boolean, message: String, retry: (() -> Unit)? = null) {
    Column(
        Modifier.fillMaxSize().windowInsetsPadding(fragmentInsets).padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center,
    ) {
        if (loading) CircularProgressIndicator()
        else {
            Text(message, textAlign = TextAlign.Center)
            if (retry != null) TextButton(onClick = retry) { Text("Retry") }
        }
    }
}
