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
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Scaffold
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.compose.currentStateAsState
import com.nadmm.airports.R
import com.nadmm.airports.afd.AirportSubscreenHeader
import com.nadmm.airports.afd.AirportToolbar
import com.nadmm.airports.data.DownloadDates
import com.nadmm.airports.ui.ActionMenu
import com.nadmm.airports.ui.DownloadNetwork
import com.nadmm.airports.ui.FeedbackHost
import com.nadmm.airports.ui.FlightIntelConfirmationDialog
import com.nadmm.airports.ui.MenuAction
import com.nadmm.airports.ui.PdfViewer
import com.nadmm.airports.ui.SearchLayout
import com.nadmm.airports.ui.TooltipIconButton
import com.nadmm.airports.ui.keepScreenOnIf
import com.nadmm.airports.ui.liveTimeMillis
import com.nadmm.airports.ui.rememberFeedback
import com.nadmm.airports.ui.rememberSearchField
import com.nadmm.airports.ui.screenLayout
import kotlinx.coroutines.delay
import java.time.Instant

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun InstrumentProcedures(
    model: DtppViewModel, localTime: Boolean, back: () -> Unit, airportSearch: () -> Unit,
    downloads: (String?) -> Unit,
) {
    val state by model.state.collectAsStateWithLifecycle()
    val lifecycle by LocalLifecycleOwner.current.lifecycle.currentStateAsState()
    val resumed = lifecycle == Lifecycle.State.RESUMED
    val catalog = state.catalog
    val openDownloads = { downloads(state.page.airport?.airport?.code) }
    val feedback = rememberFeedback()
    val now = liveTimeMillis()
    val dates = remember(now, localTime) { DownloadDates(Instant.ofEpochMilli(now), localTime) }
    var folded by rememberSaveable { mutableStateOf(emptyList<String>()) }
    val search = rememberSearchField()
    var deleteCycle by rememberSaveable { mutableStateOf<String?>(null) }
    var focusSearch by remember { mutableStateOf(false) }
    var opened by rememberSaveable { mutableStateOf<Long?>(null) }
    var highlighted by rememberSaveable { mutableStateOf<Long?>(null) }
    val list = rememberLazyListState()
    val results = rememberLazyListState()
    val index = rememberLazyListState()
    val resultIndex = rememberLazyListState()
    val finding = search.open && catalog != null
    val canDelete = !state.busy && !state.storageUnavailable && state.downloads.removable.isNotEmpty()
    val navigate: () -> Unit = { if (finding) search.close() else back() }
    val resetResults = {
        results.requestScrollToItem(0)
        resultIndex.requestScrollToItem(0)
    }
    val find: () -> Unit = {
        focusSearch = true
        search.open()
        resetResults()
    }
    search.OnQueryChange { if (finding) resetResults() }
    BackHandler(finding && resumed) { search.close() }
    // A cancelled predictive Back can compose this page without ever returning to it.
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        model.resume()
        opened?.let {
            highlighted = it
            opened = null
        }
    }
    LaunchedEffect(highlighted, resumed, catalog != null) {
        if (highlighted != null && resumed && catalog != null) {
            delay(2000)
            highlighted = null
        }
    }
    LaunchedEffect(state.message, resumed) {
        if (!resumed) return@LaunchedEffect
        state.message?.let {
            feedback.show(it)
            model.message(null)
        }
    }

    val query = search.query.orEmpty()
    val terms = remember(query) { procedureTerms(query) }
    val groups = remember(catalog?.groups, terms) { catalog?.groups.orEmpty().findProcedures(terms) }
    BoxWithConstraints(Modifier.fillMaxSize().imePadding().keepScreenOnIf(resumed && state.downloads.bulk)) {
        val layout = screenLayout
        val compact = maxWidth < 164.dp + 234.dp * layout.fontScale
        // Some landscape keyboards leave barely enough room for the field and airport on the left.
        val short = finding && maxHeight < 260.dp
        Scaffold(
            contentWindowInsets = WindowInsets.safeDrawing,
            topBar = {
                if (short) return@Scaffold
                val title = if (compact) "Procedures" else stringResource(R.string.instrument_procedures)
                AirportToolbar(title, null, navigate, airportSearch, switchAirport = true) {
                    if (catalog != null && !finding) {
                        ProcedureMenu(
                            expand = { folded = emptyList() },
                            collapse = { folded = catalog.groups.map { it.type } },
                            canDelete = canDelete,
                            delete = { deleteCycle = catalog.cycle.code },
                        )
                    }
                }
            },
            snackbarHost = { FeedbackHost(feedback) },
        ) { padding ->
            SearchLayout(
                modifier = Modifier.fillMaxSize().padding(padding).consumeWindowInsets(padding),
                splitWhenShort = finding,
                controls = {
                    Column(Modifier.verticalScroll(rememberScrollState(), reverseScrolling = true)) {
                        state.page.airport?.let { AirportSubscreenHeader(it, showUseBadges = true) }
                        if (finding) {
                            ProcedureSearch(
                                search.field, groups.sumOf { it.charts.size }, close = search::close,
                                focus = focusSearch, focused = { focusSearch = false },
                            )
                        }
                    }
                },
            ) {
                when (val page = state.page) {
                    is ProcedurePage.Loading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator()
                    }
                    is ProcedurePage.Empty -> ProcedureMessage("No instrument procedures are listed for this airport.") {
                        TextButton(onClick = airportSearch) { Text("Switch airport") }
                    }
                    is ProcedurePage.Unavailable -> ProcedureMessage(page.reason) {
                        Row {
                            TextButton(onClick = model::resume) { Text("Retry") }
                            TextButton(onClick = openDownloads) { Text("Downloads") }
                        }
                    }
                    is ProcedurePage.Ready -> Column {
                        val batch = state.downloads
                        if (batch.bulk) DownloadProgress(batch.done, batch.total, batch.stopping, model::stop)
                        ProcedureList(
                            page.catalog, state, groups, if (finding) results else list,
                            if (finding) resultIndex else index, dates,
                            offline = model.network == DownloadNetwork.OFFLINE, finding = finding, find = find,
                            folded = folded, toggle = { folded = if (it in folded) folded - it else folded + it },
                            downloads = openDownloads, downloadAll = { model.downloadAll() }, retry = model::resume,
                            terms = terms, highlighted = highlighted, open = model::open,
                        )
                    }
                }
            }
        }
    }

    if (catalog == null || !resumed) return
    val airport = catalog.airport.airport.code
    if (state.confirmMetered) {
        FlightIntelConfirmationDialog(
            title = "Download on mobile data?",
            message = "${chartCount(state.missing)} to download for $airport.",
            confirmLabel = "Download",
            onConfirm = {
                model.dismissMetered()
                model.downloadAll(metered = true)
            },
            onDismiss = model::dismissMetered,
        )
    }
    if (deleteCycle == catalog.cycle.code && canDelete) {
        FlightIntelConfirmationDialog(
            title = "Delete downloaded charts?",
            message = "Remove ${chartCount(state.downloads.removable.size)} for $airport from this device? " +
                "Other airports may use some of these files. Shared legends will be kept.",
            confirmLabel = "Delete",
            destructive = true,
            onConfirm = {
                deleteCycle = null
                model.deleteAll()
            },
            onDismiss = { deleteCycle = null },
        )
    }
    ProcedureViewer(model, state.downloads, catalog.cycle, dates) { opened = it }
}

/** A file may finish downloading outside the list or during an airport switch. Only open on resume. */
@Composable
private fun ProcedureViewer(
    model: DtppViewModel, files: ProcedureDownloads, cycle: ProcedureCycle, dates: DownloadDates, opened: (Long) -> Unit,
) {
    val chart = files.viewer
    val validity = cycle.validity(dates.now)
    var confirmed by remember(chart, cycle, validity) { mutableStateOf(false) }
    val allowed = validity == ProcedureValidity.CURRENT || confirmed
    PdfViewer(
        requested = if (allowed && chart != null) files.saved[chart.pdfName] else null,
        requestId = chart?.id, consume = { path -> chart != null && model.consume(chart, path) },
        onMissing = model::missingFile, onOpened = { chart?.let { opened(it.id) } },
    )
    if (chart == null || allowed) return
    val expired = validity == ProcedureValidity.EXPIRED
    FlightIntelConfirmationDialog(
        title = if (expired) "This chart has expired" else "This chart is not yet effective",
        message = if (expired) {
            "Cycle ${cycle.code} ended ${dates.at(cycle.expires)}. Install the new cycle from Downloads."
        } else {
            "Cycle ${cycle.code} takes effect ${dates.at(cycle.starts)}."
        },
        confirmLabel = "Open anyway",
        onConfirm = { confirmed = true },
        onDismiss = model::dismissViewer,
    )
}

@Composable
private fun ProcedureMessage(message: String, actions: @Composable () -> Unit) {
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Text(message, textAlign = TextAlign.Center)
        actions()
    }
}

@Composable
private fun ProcedureMenu(
    expand: () -> Unit, collapse: () -> Unit, canDelete: Boolean, delete: () -> Unit,
) {
    var more by remember { mutableStateOf(false) }
    Box {
        TooltipIconButton(R.drawable.ic_outline_more_vert_24, "More options") { more = true }
        ActionMenu(more, { more = false }) {
            buildList {
                add(MenuAction("Expand all", onClick = expand))
                add(MenuAction("Collapse all", onClick = collapse))
                if (canDelete) add(MenuAction("Delete downloaded charts", destructive = true, onClick = delete))
            }
        }
    }
}
