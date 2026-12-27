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

package com.nadmm.airports.aeronav

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.booleanResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nadmm.airports.R
import com.nadmm.airports.afd.AirportSubscreen
import com.nadmm.airports.afd.AirportToolbar
import com.nadmm.airports.data.DownloadDates
import com.nadmm.airports.ui.DownloadNetwork
import com.nadmm.airports.ui.KeepScreenOn
import com.nadmm.airports.ui.liveTimeMillis
import java.time.Instant

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun InstrumentProcedures(
    model: DtppViewModel, localTime: Boolean, back: () -> Unit, airportSearch: () -> Unit,
    downloads: () -> Unit, read: (String) -> Unit,
) {
    val state by model.state.collectAsStateWithLifecycle()
    val catalog = state.catalog
    val snackbar = remember { SnackbarHostState() }
    val now = liveTimeMillis()
    val dates = remember(now, localTime) { DownloadDates(Instant.ofEpochMilli(now), localTime) }
    var folded by rememberSaveable { mutableStateOf(emptyList<String>()) }
    var query by rememberSaveable { mutableStateOf<String?>(null) }
    var delete by rememberSaveable { mutableStateOf(false) }
    val list = rememberLazyListState()
    val results = rememberLazyListState()
    val finding = query != null && catalog != null
    val navigate: () -> Unit = { if (finding) query = null else back() }
    val find: () -> Unit = {
        query = ""
        results.requestScrollToItem(0)
    }
    BackHandler(finding) { query = null }
    KeepScreenOn(state.downloads.bulk)
    LaunchedEffect(state.message) {
        state.message?.let {
            snackbar.showSnackbar(it)
            model.message(null)
        }
    }

    Scaffold(
        topBar = {
            AirportToolbar(stringResource(R.string.instrument_procedures), null, navigate, airportSearch) {
                if (catalog != null && !finding) {
                    ProcedureMenu(
                        find = find, expand = { folded = emptyList() },
                        collapse = { folded = catalog.groups.map { it.type } },
                        canDelete = !state.busy && !state.storageUnavailable && state.downloads.removable.isNotEmpty(),
                        delete = { delete = true },
                    )
                }
            }
        },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { padding ->
        Box(Modifier.fillMaxSize().padding(padding).consumeWindowInsets(padding).imePadding()) {
            when (val page = state.page) {
                ProcedurePage.Loading -> CircularProgressIndicator(Modifier.align(Alignment.Center))
                is ProcedurePage.Unavailable -> AirportSubscreen(page.airport) {
                    Column(
                        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                    ) {
                        Text(page.reason)
                        Row {
                            TextButton(onClick = model::resume) { Text("Retry") }
                            TextButton(onClick = downloads) { Text("Downloads") }
                        }
                    }
                }
                is ProcedurePage.Ready -> AirportSubscreen(page.catalog.airport) { width ->
                    val wide = booleanResource(R.bool.facility_wide_layout) &&
                        width >= 600.dp * LocalDensity.current.fontScale.coerceAtLeast(1f)
                    val groups = remember(page.catalog.groups, query) {
                        page.catalog.groups.findProcedures(query.orEmpty())
                    }
                    if (finding) {
                        ProcedureSearch(
                            query.orEmpty(), groups.sumOf { it.charts.size },
                            change = { query = it; results.requestScrollToItem(0) }, close = { query = null },
                        )
                    }
                    val batch = state.downloads
                    if (batch.bulk) DownloadProgress(batch.done, batch.total, batch.stopping, model::stop)
                    ProcedureList(
                        page.catalog, state, groups, if (finding) results else list, dates, wide,
                        offline = model.network == DownloadNetwork.OFFLINE, finding = finding, find = find,
                        folded = folded, toggle = { folded = if (it in folded) folded - it else folded + it },
                        downloads = downloads, downloadAll = { model.downloadAll() }, retry = model::resume,
                        open = model::open,
                    )
                }
            }
        }
    }

    if (catalog == null) return
    val airport = catalog.airport.airport.code
    if (state.confirmMetered) {
        Confirm(
            "Download on mobile data?", "${chartCount(state.missing)} to download for $airport.", "Download",
            onConfirm = { model.downloadAll(metered = true) }, onDismiss = model::dismissMetered,
        )
    }
    if (delete) {
        Confirm(
            "Delete downloaded charts?",
            "Remove ${chartCount(state.downloads.removable.size)} for $airport from this device? " +
                "Other airports may use some of these files. Shared legends will be kept.",
            "Delete", onConfirm = model::deleteAll, onDismiss = { delete = false },
        )
    }
    val name = state.downloads.viewer ?: return
    val path = state.downloads.saved[name] ?: return
    var readable by remember(path) { mutableStateOf(false) }
    LaunchedEffect(name, path) { readable = model.canOpen(name, path) }
    if (!readable) return
    val cycle = catalog.cycle
    when (cycle.validity(dates.now)) {
        ProcedureValidity.CURRENT -> LifecycleResumeEffect(name) {
            model.dismissViewer()
            read(path)
            onPauseOrDispose { }
        }
        ProcedureValidity.EXPIRED -> Confirm(
            "This chart has expired",
            "Cycle ${cycle.code} ended ${dates.at(cycle.expires)}. Install the new cycle from Downloads.",
            "Open anyway", onConfirm = { read(path) }, onDismiss = model::dismissViewer,
        )
        ProcedureValidity.UPCOMING -> Confirm(
            "This chart is not yet effective",
            "Cycle ${cycle.code} takes effect ${dates.at(cycle.starts)}.",
            "Open anyway", onConfirm = { read(path) }, onDismiss = model::dismissViewer,
        )
    }
}

@Composable
private fun ProcedureMenu(
    find: () -> Unit, expand: () -> Unit, collapse: () -> Unit, canDelete: Boolean, delete: () -> Unit,
) {
    var more by remember { mutableStateOf(false) }
    Box {
        IconButton(onClick = { more = true }) {
            Icon(painterResource(R.drawable.ic_outline_more_vert_24), "More options")
        }
        DropdownMenu(expanded = more, onDismissRequest = { more = false }) {
            DropdownMenuItem(text = { Text("Find a procedure") }, onClick = { more = false; find() })
            DropdownMenuItem(text = { Text("Expand all") }, onClick = { more = false; expand() })
            DropdownMenuItem(text = { Text("Collapse all") }, onClick = { more = false; collapse() })
            if (canDelete) {
                HorizontalDivider()
                DropdownMenuItem(
                    text = { Text("Delete downloaded charts", color = MaterialTheme.colorScheme.error) },
                    onClick = { more = false; delete() },
                )
            }
        }
    }
}
