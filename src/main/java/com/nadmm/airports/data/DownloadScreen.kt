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

package com.nadmm.airports.data

import android.text.format.Formatter
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.TopAppBarScrollBehavior
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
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
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLocale
import androidx.compose.ui.res.booleanResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.compose.currentStateAsState
import com.nadmm.airports.R
import com.nadmm.airports.ui.DownloadNetwork
import com.nadmm.airports.ui.KeepScreenOn
import com.nadmm.airports.ui.liveTimeMillis
import java.time.Instant

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun DownloadScreen(
    model: DownloadViewModel, setup: Boolean, localTime: Boolean, back: () -> Unit, onContinue: () -> Unit = {},
    target: DatabaseType? = null, airport: String? = null, recovery: (() -> Unit)? = null,
) {
    val state by model.state.collectAsStateWithLifecycle()
    val lifecycle by LocalLifecycleOwner.current.lifecycle.currentStateAsState()
    val resumed = lifecycle == Lifecycle.State.RESUMED
    val now = liveTimeMillis()
    val dates = remember(now, localTime) { DownloadDates(Instant.ofEpochMilli(now), localTime) }
    val inventory = remember(state.installed, state.manifest, now) { state.inventory(dates.now) }
    val view = DownloadDisplay(state, inventory, model.network == DownloadNetwork.OFFLINE, setup, target)
    var wasOffline by remember { mutableStateOf(view.offline) }
    LaunchedEffect(view.offline, resumed) {
        if (!resumed) return@LaunchedEffect
        if (wasOffline && !view.offline) model.reconnected()
        if (view.offline) model.dismissMetered()
        wasOffline = view.offline
    }
    val behavior = TopAppBarDefaults.pinnedScrollBehavior()
    var delete by rememberSaveable { mutableStateOf(false) }
    var leave by rememberSaveable { mutableStateOf(false) }
    var leaving by rememberSaveable { mutableStateOf(false) }
    val scroll = rememberScrollState()
    var previousTransfer by rememberSaveable { mutableStateOf(view.transferring) }
    LaunchedEffect(view.transferring) {
        if (!view.transferring) leave = false
        if (view.transferring && !previousTransfer) scroll.scrollTo(0)
        previousTransfer = view.transferring
    }
    var expansions by rememberSaveable { mutableStateOf(emptyMap<String, Boolean>()) }
    val toggle: (String, Boolean) -> Unit = { id, open -> expansions = expansions + (id to open) }
    val exit = view.exit(requiresData = recovery != null)
    val navigate: () -> Unit = {
        if (resumed) when (exit) {
            DownloadExit.BACK -> back()
            DownloadExit.RECOVERY -> recovery?.invoke()
            DownloadExit.CONFIRM_STOP -> leave = true
            DownloadExit.WAIT -> leaving = true
        }
    }
    // Reopen partial installs before the caller inspects its catalog. Never reveal stale rows after deletion.
    val empty = exit == DownloadExit.RECOVERY && state.canRead && !state.busy && inventory.needsSetup &&
        state.problem == null
    LaunchedEffect(resumed, exit, leaving, empty) {
        if (empty || leaving && (exit == DownloadExit.BACK || exit == DownloadExit.RECOVERY)) navigate()
    }

    KeepScreenOn(view.transferring && resumed)
    BackHandler(enabled = resumed && (exit != DownloadExit.BACK || leaving), onBack = navigate)
    Scaffold(
        topBar = { DownloadsBar(view, behavior, navigate, model::refresh) { delete = true } },
        contentWindowInsets = WindowInsets.safeDrawing,
        modifier = Modifier.nestedScroll(behavior.nestedScrollConnection),
    ) { padding ->
        var pullFromTop by remember { mutableStateOf(true) }
        PullToRefreshBox(
            isRefreshing = view.checking && state.installed != null,
            onRefresh = model::refresh,
            enabled = pullFromTop && !state.busy,
            modifier = Modifier.fillMaxSize().padding(padding).consumeWindowInsets(padding)
                .pointerInput(scroll) {
                    awaitEachGesture {
                        awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                        pullFromTop = !scroll.canScrollBackward
                    }
                },
        ) {
            if (state.installed == null && view.checking) {
                CircularProgressIndicator(Modifier.align(Alignment.Center))
            } else BoxWithConstraints(Modifier.fillMaxSize()) {
                val wide = booleanResource(R.bool.facility_wide_layout) &&
                    maxWidth >= 600.dp * LocalDensity.current.fontScale.coerceAtLeast(1f)
                Column(
                    Modifier.fillMaxSize().verticalScroll(scroll).padding(horizontal = 16.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    DownloadNotice(view, model::refresh, { model.download(view.retry) }) { delete = true }
                    if (state.canRead) {
                        if (view.focus != null && (view.checking || !state.busy)) {
                            RequestedDatabase(view.focus, airport, view, dates, model::download)
                        }
                        if (view.showSummary) {
                            DownloadSummary(view, dates, wide, { model.download(view.files) }, model::stop, onContinue)
                        }
                        if (wide && !view.focusedOnly && view.available.isNotEmpty() && view.installed.isNotEmpty()) {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                                Column(Modifier.weight(1f)) { AvailableFiles(view, dates, model::download) }
                                Column(Modifier.weight(1f)) { InstalledFiles(view, dates, expansions, toggle) }
                            }
                        } else {
                            AvailableFiles(view, dates, model::download)
                            InstalledFiles(view, dates, expansions, toggle)
                        }
                    }
                }
            }
        }
    }

    if (state.confirmMetered.isNotEmpty()) {
        val size = formatBytes(state.confirmMetered.sumOf { it.size })
        val subject = state.confirmMetered.singleOrNull()?.type?.title ?: databaseCount(state.confirmMetered.size)
        DownloadConfirmation(
            "Use metered data?", "Downloading $subject will use about $size on this connection.",
            "Download", model::dismissMetered, confirm = model::approveMetered,
        )
    }
    if (delete) {
        DownloadConfirmation(
            "Delete all data?",
            "Remove all downloaded databases from this device? You’ll need to download them again. " +
                "Favorites, checklists, settings and saved PDFs will be kept.",
            "Delete all", { delete = false }, destructive = true,
        ) {
            delete = false
            model.deleteAll()
        }
    }
    if (leave) {
        DownloadConfirmation(
            "Stop downloading?", "Completed databases will be kept. You can download the remaining files later.",
            "Stop and leave", { leave = false },
        ) {
            leave = false
            leaving = true
            model.stop()
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DownloadsBar(
    view: DownloadDisplay, behavior: TopAppBarScrollBehavior, back: () -> Unit, refresh: () -> Unit,
    delete: () -> Unit,
) {
    var more by rememberSaveable { mutableStateOf(false) }
    TopAppBar(
        title = { Text(stringResource(R.string.downloads), maxLines = 1, overflow = TextOverflow.Ellipsis) },
        subtitle = { Text(view.subtitle, maxLines = 1, overflow = TextOverflow.Ellipsis) },
        navigationIcon = {
            IconButton(onClick = back) { Icon(painterResource(R.drawable.ic_outline_arrow_back_24), "Back") }
        },
        actions = {
            IconButton(onClick = refresh, enabled = !view.state.busy) {
                Icon(painterResource(R.drawable.ic_outline_refresh_24), stringResource(R.string.refresh))
            }
            if (view.installed.isNotEmpty() && view.state.canRead) {
                Box {
                    IconButton(onClick = { more = true }, enabled = !view.state.busy) {
                        Icon(painterResource(R.drawable.ic_outline_more_vert_24), "More options")
                    }
                    DropdownMenu(expanded = more, onDismissRequest = { more = false }) {
                        DropdownMenuItem(
                            text = { Text("Delete all data") },
                            leadingIcon = { Icon(painterResource(R.drawable.ic_outline_delete_24), null) },
                            onClick = {
                                more = false
                                delete()
                            },
                        )
                    }
                }
            }
        },
        scrollBehavior = behavior,
    )
}

@Composable
private fun DownloadNotice(view: DownloadDisplay, retry: () -> Unit, retryTransfer: () -> Unit, delete: () -> Unit) {
    val problem = view.state.problem
    val message = when {
        !view.state.canRead -> problem?.message ?: return
        view.offline -> if (view.installed.isEmpty()) "You’re offline. Connect to download data."
            else "You’re offline. Installed data is still available."
        problem == DownloadProblem.CHECK && view.state.manifest == null -> "Couldn’t check for updates."
        problem != null -> listOfNotNull(view.state.failedFile?.title, problem.message).joinToString("\n")
        else -> return
    }
    val neutral = view.offline || problem == DownloadProblem.STOPPED || problem == DownloadProblem.METERED
    Card(
        colors = CardDefaults.cardColors(
            containerColor = if (neutral) MaterialTheme.colorScheme.secondaryContainer
                else MaterialTheme.colorScheme.errorContainer,
        ),
    ) {
        Row(
            Modifier.fillMaxWidth().padding(start = 16.dp, end = 8.dp, top = 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(message, Modifier.weight(1f).padding(vertical = 4.dp), style = MaterialTheme.typography.bodyMedium)
            if (view.retrySeparately && !view.offline && view.state.canRead) {
                TextButton(onClick = retryTransfer) { Text(if (problem == DownloadProblem.STOPPED) "Resume" else "Retry") }
            } else if (view.offline || !view.state.canRead || problem == DownloadProblem.CHECK ||
                problem == DownloadProblem.DELETE || problem == DownloadProblem.CLEANUP ||
                problem == DownloadProblem.SPACE && view.state.failedFile == null
            ) {
                val action = if (problem == DownloadProblem.DELETE && !view.offline) delete else retry
                TextButton(onClick = action, enabled = !view.state.busy) { Text("Retry") }
            }
        }
    }
}

@Composable
private fun DownloadConfirmation(
    title: String, message: String, action: String, dismiss: () -> Unit,
    destructive: Boolean = false, confirm: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = dismiss,
        title = { Text(title) },
        text = { Text(message) },
        confirmButton = {
            TextButton(onClick = confirm) {
                Text(action, color = if (destructive) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary)
            }
        },
        dismissButton = { TextButton(onClick = dismiss) { Text("Cancel") } },
    )
}

@Composable
internal fun formatBytes(bytes: Long): String =
    if (bytes < 1_000_000) Formatter.formatShortFileSize(LocalContext.current, bytes)
    else String.format(LocalLocale.current.platformLocale, "%.1f MB", bytes / 1_000_000.0)
