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
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSerializable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.compose.currentStateAsState
import com.nadmm.airports.R
import com.nadmm.airports.afd.AirportPicker
import com.nadmm.airports.data.DownloadDates
import com.nadmm.airports.data.formatBytes
import com.nadmm.airports.ui.CatalogUnavailable
import com.nadmm.airports.ui.FeedbackHost
import com.nadmm.airports.ui.FlightIntelConfirmationDialog
import com.nadmm.airports.ui.ToolbarNavigationIcon
import com.nadmm.airports.ui.TooltipIconButton
import com.nadmm.airports.ui.keepScreenOnIf
import com.nadmm.airports.ui.liveTimeMillis
import com.nadmm.airports.ui.navigation.LocalDrawerOpen
import com.nadmm.airports.ui.rememberFeedback
import java.time.Instant

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ChartDownloads(
    model: ChartsViewModel, localTime: Boolean, openDrawer: () -> Unit, settings: () -> Unit, downloads: () -> Unit,
) {
    val state by model.state.collectAsStateWithLifecycle()
    val catalog = state.catalog
    val feedback = rememberFeedback()
    val list = rememberLazyListState()
    val regionIndex = rememberLazyListState()
    var reveal by remember(catalog?.cycle?.code) { mutableStateOf<String?>(null) }
    val toolbar = TopAppBarDefaults.pinnedScrollBehavior()
    var searching by rememberSaveable { mutableStateOf(false) }
    var selection by rememberSerializable { mutableStateOf(ChartSelection()) }
    val lifecycle by LocalLifecycleOwner.current.lifecycle.currentStateAsState()
    val resumed = lifecycle == Lifecycle.State.RESUMED
    val active = resumed && !LocalDrawerOpen.current
    val choices = remember(catalog, selection) { catalog?.let(selection::inCatalog) }
    LaunchedEffect(catalog, state.unavailable) {
        if (choices != null) selection = choices
        if (state.unavailable) {
            selection = ChartSelection()
            searching = false
        }
    }
    val now = liveTimeMillis()
    val dates = remember(now, localTime) { DownloadDates(Instant.ofEpochMilli(now), localTime) }

    LaunchedEffect(active, model) {
        if (active) model.messages.collect(feedback::show)
    }
    // The volume list and the airport picker both show the active batch.
    val progress: @Composable () -> Unit = {
        state.progress?.let { batch ->
            Surface(modifier = Modifier.keepScreenOnIf(resumed), color = MaterialTheme.colorScheme.surfaceContainer) {
                Box(Modifier.windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal))) {
                    DownloadProgress(
                        batch.done, batch.total, batch.stopping, model::stop, catalog?.volume(batch.code)?.title,
                    )
                }
            }
        }
    }
    BackHandler(active && searching && catalog != null) { searching = false }
    if (searching && catalog != null && choices != null) {
        AirportPicker(
            hint = "Find a chart volume by airport", back = { searching = false }, feedback = feedback,
            pinned = progress,
            trailing = { airport ->
                Text(
                    catalog.byAirport[airport.faa] ?: "No charts", Modifier.padding(end = 12.dp),
                    style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            },
        ) { airport ->
            val volume = catalog.byAirport[airport.faa]?.let(catalog::volume)
            if (volume == null) {
                feedback.show("No instrument procedures are listed for ${airport.code}.")
            } else {
                selection = choices.select(airport.faa, airport.code, volume)
                searching = false
                // Reveal the region first so the exact row can request its place in a tall group.
                list.requestScrollToItem(catalog.regionListIndex(volume.regionCode))
                reveal = volume.code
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
                        ToolbarNavigationIcon(drawer = true, onClick = openDrawer)
                    },
                    actions = {
                        if (catalog != null) {
                            TooltipIconButton(R.drawable.ic_outline_search_24, "Find volume by airport") {
                                searching = true
                            }
                        }
                    },
                    scrollBehavior = toolbar,
                )
                progress()
            }
        },
        snackbarHost = { FeedbackHost(feedback) },
    ) { padding ->
        Box(Modifier.fillMaxSize().padding(padding).consumeWindowInsets(padding)) {
            when {
                state.unavailable -> CatalogUnavailable(
                    "Chart volumes unavailable", "Install or repair Instrument Procedures in Downloads.",
                    model::refresh, downloads,
                )
                catalog == null || choices == null -> CircularProgressIndicator(Modifier.align(Alignment.Center))
                else -> VolumeList(
                    catalog, state, dates, model.network, list, regionIndex, choices, downloads, settings, retry = model::refresh,
                    reveal = reveal, revealed = { reveal = null },
                    setExpanded = { region, expanded -> selection = choices.setExpanded(region, expanded) },
                    choose = { code, delete ->
                        if (active) selection = selection.copy(pending = ChartSelection.Action(code, delete))
                    },
                )
            }
        }
    }

    val action = choices?.pending ?: return
    if (catalog == null || !active || state.busy) return
    val code = action.volume
    val volume = catalog.volume(code) ?: return
    val saved = state.saved[code] ?: return
    val missing = volume.total - saved.count
    val dismiss = { selection = selection.copy(pending = null) }
    val confirm = {
        dismiss()
        model.confirm(catalog.cycle, code, delete = action.delete)
    }
    if (action.delete && saved.count > 0) {
        FlightIntelConfirmationDialog(
            title = "Delete $code charts?",
            message = "Remove ${chartCount(saved.count)} (${formatBytes(saved.bytes)}) from this device? " +
                "This includes charts saved from individual airports. Shared legends will be kept.",
            confirmLabel = "Delete",
            destructive = true,
            onConfirm = confirm,
            onDismiss = dismiss,
        )
    } else if (!action.delete && missing > 0 && catalog.cycle.validity(dates.now) != ProcedureValidity.EXPIRED) {
        FlightIntelConfirmationDialog(
            title = "Download $code?",
            message = "${chartCount(missing)} to download. The screen stays on during the download. " +
                "Leaving Chart Downloads stops the transfer and keeps saved charts.",
            confirmLabel = "Download",
            onConfirm = confirm,
            onDismiss = dismiss,
        )
    } else {
        LaunchedEffect(action) { dismiss() }
    }
}
