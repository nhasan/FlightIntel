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
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nadmm.airports.R
import com.nadmm.airports.afd.AirportPicker
import com.nadmm.airports.data.DownloadDates
import com.nadmm.airports.data.formatBytes
import com.nadmm.airports.ui.KeepScreenOn
import com.nadmm.airports.ui.liveTimeMillis
import java.time.Instant

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ChartDownloads(
    model: ChartsViewModel, localTime: Boolean, openDrawer: () -> Unit, settings: () -> Unit, downloads: () -> Unit,
) {
    val state by model.state.collectAsStateWithLifecycle()
    val catalog = state.catalog
    val snackbar = remember { SnackbarHostState() }
    val grid = rememberLazyGridState()
    val toolbar = TopAppBarDefaults.pinnedScrollBehavior()
    var searching by rememberSaveable { mutableStateOf(false) }
    var selected by rememberSaveable(catalog?.cycle?.code) { mutableStateOf<String?>(null) }
    var identifier by rememberSaveable { mutableStateOf("") }
    var pending by rememberSaveable(catalog?.cycle?.code) { mutableStateOf<String?>(null) }
    var deleting by rememberSaveable { mutableStateOf(false) }
    val now = liveTimeMillis()
    val dates = remember(now, localTime) { DownloadDates(Instant.ofEpochMilli(now), localTime) }

    KeepScreenOn(state.progress != null)
    LaunchedEffect(state.message) {
        state.message?.let {
            snackbar.showSnackbar(it)
            model.message(null)
        }
    }
    val progress: @Composable () -> Unit = {
        state.progress?.let { batch ->
            Surface(color = MaterialTheme.colorScheme.surfaceContainer) {
                Box(Modifier.windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal))) {
                    DownloadProgress(
                        batch.done, batch.total, batch.stopping, model::stop, catalog?.volume(batch.code)?.title,
                    )
                }
            }
        }
    }
    BackHandler(searching) { searching = false }
    if (searching && catalog != null) {
        AirportPicker(
            hint = "Find a chart volume by airport", back = { searching = false }, snackbar = snackbar,
            pinned = progress,
            trailing = { airport ->
                Text(
                    catalog.byAirport[airport.faa] ?: "No charts", Modifier.padding(end = 12.dp),
                    style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            },
        ) { airport ->
            val code = catalog.byAirport[airport.faa]
            if (code == null) {
                model.message("No instrument procedures are listed for ${airport.code}.")
            } else {
                identifier = airport.code
                selected = code
                searching = false
                // A single full-width header precedes the volumes in either grid layout.
                grid.requestScrollToItem(1 + catalog.volumes.indexOfFirst { it.code == code })
            }
        }
        return
    }

    Scaffold(
        modifier = Modifier.nestedScroll(toolbar.nestedScrollConnection),
        contentWindowInsets = WindowInsets.safeDrawing,
        topBar = {
            Column {
                TopAppBar(
                    title = { Text(stringResource(R.string.charts_download)) },
                    navigationIcon = {
                        IconButton(onClick = openDrawer) {
                            Icon(painterResource(R.drawable.ic_outline_menu_24), stringResource(R.string.drawer_open))
                        }
                    },
                    actions = {
                        if (catalog != null) IconButton(onClick = { searching = true }) {
                            Icon(painterResource(R.drawable.ic_outline_search_24), "Find volume by airport")
                        }
                    },
                    scrollBehavior = toolbar,
                )
                progress()
            }
        },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { padding ->
        Box(Modifier.fillMaxSize().padding(padding).consumeWindowInsets(padding)) {
            when {
                state.unavailable -> Column(
                    Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center,
                ) {
                    Text("The instrument procedures database is missing or unreadable.")
                    Row {
                        TextButton(onClick = model::refresh) { Text("Retry") }
                        TextButton(onClick = downloads) { Text("Downloads") }
                    }
                }
                catalog == null -> CircularProgressIndicator(Modifier.align(Alignment.Center))
                else -> VolumeList(
                    catalog, state, dates, model.network, grid, selected, identifier, downloads, settings,
                    retry = model::refresh,
                    choose = { code, delete -> pending = code; deleting = delete },
                )
            }
        }
    }

    val code = pending ?: return
    if (state.loading) return
    val volume = catalog?.volume(code) ?: return
    val saved = state.saved[code] ?: return
    val missing = volume.total - saved.count
    if (deleting && saved.count > 0) {
        Confirm(
            "Delete $code charts?",
            "Remove ${chartCount(saved.count)} (${formatBytes(saved.bytes)}) from this device? " +
                "This includes charts saved from individual airports. Shared legends will be kept.",
            "Delete", onConfirm = { model.confirm(catalog.cycle, code, delete = true) }, onDismiss = { pending = null },
        )
    } else if (!deleting && missing > 0) {
        Confirm(
            "Download $code?",
            "${chartCount(missing)} to download. The screen stays on during the download. " +
                "Leaving Chart Downloads stops the transfer and keeps saved charts.",
            "Download", onConfirm = { model.confirm(catalog.cycle, code, delete = false) },
            onDismiss = { pending = null },
        )
    }
}
