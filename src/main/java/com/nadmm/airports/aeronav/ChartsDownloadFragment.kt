/*
 * FlightIntel for Pilots
 *
 * Copyright 2012-2026 Nadeem Hasan <nhasan@nadmm.com>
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

import android.content.Intent
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.rememberNestedScrollInteropConnection
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.fragment.app.viewModels
import com.nadmm.airports.FragmentBase
import com.nadmm.airports.PreferencesActivity
import com.nadmm.airports.R
import com.nadmm.airports.data.DownloadActivity
import com.nadmm.airports.ui.DownloadNetwork
import com.nadmm.airports.ui.DownloadNetworkNote
import com.nadmm.airports.ui.KeepScreenOn
import com.nadmm.airports.ui.composeView
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone

/**
 * The Charts screen: the AeroNav cycle's volumes of terminal procedures,
 * each to download at once, so a whole area's charts are on this device
 * before the connection is lost, or to delete.
 */
class ChartsDownloadFragment : FragmentBase() {
    private val model: ChartsViewModel by viewModels()

    override fun onCreateView(
        inflater: LayoutInflater, container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View = composeView {
        ChartsScreen(
            model,
            onSettings = { startActivity(Intent(requireContext(), PreferencesActivity::class.java)) },
            onDownloads = { startActivity(Intent(requireContext(), DownloadActivity::class.java)) },
        )
    }

    override fun onResume() {
        super.onResume()
        // The mobile data setting may have changed in Settings
        model.refreshNetwork()
    }
}

@Composable
private fun ChartsScreen(model: ChartsViewModel, onSettings: () -> Unit, onDownloads: () -> Unit) {
    val snackbar = remember { SnackbarHostState() }
    LaunchedEffect(model) {
        model.events.collect { event ->
            when (event) {
                is ChartsEvent.Message -> snackbar.showSnackbar(event.text)
            }
        }
    }
    // So the device doesn't lock part way through a volume
    KeepScreenOn(model.work is VolumeWork.Downloading)
    var downloading by remember { mutableStateOf<TppVolume?>(null) }
    var deleting by remember { mutableStateOf<TppVolume?>(null) }

    Box(Modifier.fillMaxSize()) {
        if (!model.loaded) {
            CircularProgressIndicator(Modifier.align(Alignment.Center))
        } else LazyColumn(
            Modifier.fillMaxSize().nestedScroll(rememberNestedScrollInteropConnection()),
            contentPadding = WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom)
                .asPaddingValues(),
        ) {
            item(key = "cycle") { CycleCard(model, onDownloads) }
            if (model.network != DownloadNetwork.OK && !model.expired) {
                item(key = "network") {
                    DownloadNetworkNote(
                        model.network,
                        offline = "No internet connection. Charts on this device can still be opened.",
                        metered = "On mobile data, charts download only if Use mobile data freely is on.",
                        onSettings = onSettings,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                    )
                }
            }
            item(key = "header") {
                Text(
                    "Volumes",
                    Modifier.padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 4.dp),
                    color = MaterialTheme.colorScheme.primary,
                    style = MaterialTheme.typography.titleSmall,
                )
            }
            items(model.volumes, key = { it.code }) { volume ->
                VolumeRow(model, volume, onDownload = { downloading = volume }, onDelete = { deleting = volume })
            }
            item(key = "footer") {
                Text(
                    "A volume is about 150 to 250 MB. Its charts are deleted when the cycle ends.",
                    Modifier.fillMaxWidth().padding(16.dp),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodySmall,
                    textAlign = TextAlign.Center,
                )
            }
        }
        SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter))
    }

    downloading?.let { volume ->
        val have = model.downloaded[volume.code] ?: 0
        val needed = (volume.total - have).coerceAtLeast(0)
        Confirm(
            title = "Download ${volume.code}?",
            text = "${count(needed)} to download${if (have > 0) ", of ${volume.total}" else ""}. " +
                "The screen stays on while they download. Leaving this screen stops the download, " +
                "and the volume carries on from there next time.",
            action = "Download",
            onConfirm = { model.download(volume) },
            onDismiss = { downloading = null },
        )
    }
    deleting?.let { volume ->
        Confirm(
            title = "Delete ${volume.code}'s charts?",
            text = "Its ${count(model.downloaded[volume.code] ?: 0)} on this device will be deleted. " +
                "You can download them again.",
            action = "Delete",
            onConfirm = { model.delete(volume) },
            onDismiss = { deleting = null },
        )
    }
}

/** The cycle and its 28 days; once it has ended, a way to the new one */
@Composable
private fun CycleCard(model: ChartsViewModel, onDownloads: () -> Unit) {
    val expired = model.expired
    val start = model.starts?.let { dateFormat.format(it) }
    val end = model.expires?.let { dateFormat.format(it) }
    Card(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (expired) MaterialTheme.colorScheme.errorContainer
            else MaterialTheme.colorScheme.surfaceContainerHigh,
        ),
    ) {
        Row(Modifier.padding(start = 16.dp, top = 12.dp, end = 8.dp, bottom = 12.dp),
            verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Cycle ${model.cycle ?: "unknown"}", style = MaterialTheme.typography.titleMedium)
                // A line each, so neither wraps
                start?.let {
                    Text((if (model.upcoming) "Effective from " else "Effective ") + it,
                        style = MaterialTheme.typography.bodyMedium)
                }
                end?.let {
                    Text((if (expired) "Expired " else "Expires ") + it, style = MaterialTheme.typography.bodyMedium)
                }
                if (expired) {
                    Text("Install the new cycle from Downloads.", style = MaterialTheme.typography.bodyMedium)
                }
            }
            if (expired) TextButton(onClick = onDownloads) { Text("Downloads") }
        }
    }
}

/**
 * A volume: its code and region, how many of its charts are on this device
 * or how far its download has got, and at its end, buttons to download,
 * stop or delete.
 */
@Composable
private fun VolumeRow(model: ChartsViewModel, volume: TppVolume, onDownload: () -> Unit, onDelete: () -> Unit) {
    val work = model.work
    val mine = work?.volume == volume.code
    val busy = work != null
    val have = model.downloaded[volume.code]
    val all = have != null && have >= volume.total
    ListItem(
        modifier = Modifier.clickable(enabled = !busy && !all && have != null, onClick = onDownload),
        headlineContent = { Text(volume.code) },
        supportingContent = {
            val quiet = MaterialTheme.colorScheme.outline
            // The region first, as Alaska · 601 charts
            val region = volume.region?.let { "$it · " }.orEmpty()
            when {
                mine && work is VolumeWork.Downloading -> Column {
                    Text("${region}Downloading ${work.done} of ${count(work.total)}",
                        style = MaterialTheme.typography.bodySmall, color = quiet)
                    LinearProgressIndicator(
                        progress = { if (work.total > 0) work.done.toFloat() / work.total else 0f },
                        modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
                    )
                }
                mine && work is VolumeWork.Deleting -> Column {
                    Text("${region}Deleting", style = MaterialTheme.typography.bodySmall, color = quiet)
                    LinearProgressIndicator(Modifier.fillMaxWidth().padding(top = 6.dp))
                }
                else -> Text(
                    region + when {
                        have == null || have == 0 -> count(volume.total)
                        all -> "All ${count(volume.total)} on this device"
                        else -> "$have of ${count(volume.total)} on this device"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = quiet,
                )
            }
        },
        trailingContent = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                when {
                    mine && work is VolumeWork.Downloading -> IconButton(onClick = model::stop) {
                        Icon(painterResource(R.drawable.ic_outline_stop_circle_24), contentDescription = "Stop download")
                    }
                    mine -> {}
                    have == null -> CircularProgressIndicator(Modifier.size(24.dp), strokeWidth = 3.dp)
                    else -> {
                        if (all) {
                            Icon(
                                painterResource(R.drawable.ic_outline_check_circle_24),
                                contentDescription = "All on this device",
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.padding(end = 12.dp),
                            )
                        } else {
                            IconButton(onClick = onDownload, enabled = !busy) {
                                Icon(painterResource(R.drawable.ic_outline_download_24),
                                    contentDescription = if (have > 0) "Download the rest" else "Download")
                            }
                        }
                        if (have > 0) {
                            IconButton(onClick = onDelete, enabled = !busy) {
                                Icon(painterResource(R.drawable.ic_outline_delete_24),
                                    contentDescription = "Delete from this device")
                            }
                        }
                    }
                }
            }
        },
    )
}

@Composable
private fun Confirm(title: String, text: String, action: String, onConfirm: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = { Text(text) },
        confirmButton = { TextButton(onClick = { onDismiss(); onConfirm() }) { Text(action) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

private fun count(charts: Int) = if (charts == 1) "1 chart" else String.format(Locale.US, "%,d charts", charts)

private val dateFormat = SimpleDateFormat("d MMM yyyy HH:mm'Z'", Locale.US).apply {
    timeZone = TimeZone.getTimeZone("UTC")
}

