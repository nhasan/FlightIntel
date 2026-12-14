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
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.rememberNestedScrollInteropConnection
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.fragment.app.viewModels
import com.nadmm.airports.FragmentBase
import com.nadmm.airports.R
import com.nadmm.airports.data.DownloadActivity
import com.nadmm.airports.ui.DownloadNetwork
import com.nadmm.airports.ui.DownloadNetworkNote
import com.nadmm.airports.ui.composeView
import com.nadmm.airports.utils.SystemUtils

/**
 * An airport's instrument procedures: its cycle and volume, then its charts
 * by type, each to open, downloading it first if need be, and all of them
 * to download or delete at once.
 */
class DtppFragment : FragmentBase() {
    private val model: DtppViewModel by viewModels()

    override fun onCreateView(
        inflater: LayoutInflater, container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View = composeView {
        LaunchedEffect(model.faaCode) {
            model.faaCode?.let { setActionBarTitle("$it Procedures", model.airportName.orEmpty()) }
        }
        DtppScreen(
            model,
            onRead = { SystemUtils.startPDFViewer(requireContext(), it) },
            onDownloads = { startActivity(Intent(requireContext(), DownloadActivity::class.java)) },
        )
    }

    override fun onResume() {
        super.onResume()
        model.refreshNetwork()
    }
}

@Composable
private fun DtppScreen(model: DtppViewModel, onRead: (String) -> Unit, onDownloads: () -> Unit) {
    val snackbar = remember { SnackbarHostState() }
    // A chart from an expired cycle, to open once the pilot says so
    var expiredChart by remember { mutableStateOf<String?>(null) }
    var confirmingDownload by remember { mutableStateOf(false) }
    var confirmingDelete by remember { mutableStateOf(false) }
    // The groups folded away, by title, kept when the screen is turned
    var folded by rememberSaveable { mutableStateOf(emptySet<String>()) }
    LaunchedEffect(model) {
        model.events.collect { event ->
            when (event) {
                is DtppEvent.Open -> if (event.expired) expiredChart = event.path else onRead(event.path)
                is DtppEvent.Message -> snackbar.showSnackbar(event.text)
            }
        }
    }

    Box(Modifier.fillMaxSize()) {
        if (!model.loaded) {
            CircularProgressIndicator(Modifier.align(Alignment.Center))
        } else LazyColumn(
            Modifier.fillMaxSize().nestedScroll(rememberNestedScrollInteropConnection()),
            contentPadding = WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom)
                .asPaddingValues(),
        ) {
            item(key = "cycle") {
                TppCycleCard(model.cycle, model.starts, model.expires, onDownloads, volume = model.volume)
            }
            if (model.network == DownloadNetwork.OFFLINE) {
                item(key = "network") {
                    DownloadNetworkNote(
                        model.network,
                        offline = "No internet connection. Charts on this device can still be opened.",
                        metered = "",
                        onSettings = {},
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                    )
                }
            }
            item(key = "actions") {
                Actions(
                    model,
                    onDownloadAll = {
                        // On mobile data, ask first, as a whole airport's charts add up
                        if (model.network == DownloadNetwork.METERED) confirmingDownload = true else model.downloadAll()
                    },
                    onDeleteAll = { confirmingDelete = true },
                )
            }
            model.groups.forEach { group ->
                val open = group.title !in folded
                item(key = "group-${group.title}") {
                    GroupHeader(group.title, group.charts.size, open) {
                        folded = if (open) folded + group.title else folded - group.title
                    }
                }
                if (open) {
                    itemsIndexed(group.charts, key = { i, chart -> "${group.title}/$i/${chart.pdfName}" }) { _, chart ->
                        ChartRow(model, chart)
                    }
                }
            }
        }
        SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter))
    }

    expiredChart?.let { path ->
        Confirm(
            title = "This chart has expired",
            text = "Cycle ${model.cycle} ended ${model.expires?.let { tppDate(it) } ?: ""}, so this chart may be " +
                "out of date. Install the new cycle from Downloads.",
            action = "Open anyway",
            onConfirm = { onRead(path) },
            onDismiss = { expiredChart = null },
        )
    }
    if (confirmingDownload) {
        Confirm(
            title = "Download on mobile data?",
            text = "${chartCount(model.missing)} to download for ${model.faaCode}.",
            action = "Download",
            onConfirm = { model.downloadAll() },
            onDismiss = { confirmingDownload = false },
        )
    }
    if (confirmingDelete) {
        Confirm(
            title = "Delete ${model.faaCode}'s charts?",
            text = "Its ${chartCount(model.downloadedCount)} on this device will be deleted. You can download them again.",
            action = "Delete",
            onConfirm = { model.deleteAll() },
            onDismiss = { confirmingDelete = false },
        )
    }
}

/** A group's heading, with how many charts it has; tapped, it folds the group away or opens it */
@Composable
private fun GroupHeader(title: String, count: Int, open: Boolean, onToggle: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(onClick = onToggle)
            .padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            title,
            Modifier.weight(1f),
            color = MaterialTheme.colorScheme.primary,
            style = MaterialTheme.typography.titleSmall,
        )
        Text(
            count.toString(),
            Modifier.padding(horizontal = 8.dp),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            style = MaterialTheme.typography.labelLarge,
        )
        Icon(
            painterResource(R.drawable.ic_outline_expand_more_24),
            contentDescription = if (open) "Fold $title" else "Show $title",
            modifier = Modifier.rotate(if (open) 180f else 0f),
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/** Download all, with how many and then its progress and a way to stop; and Delete all */
@Composable
private fun Actions(model: DtppViewModel, onDownloadAll: () -> Unit, onDeleteAll: () -> Unit) {
    val modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp)
    val done = model.allDone
    when {
        done != null -> Row(modifier, verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Downloading $done of ${chartCount(model.allTotal)}", style = MaterialTheme.typography.bodyMedium)
                LinearProgressIndicator(
                    progress = { if (model.allTotal > 0) done.toFloat() / model.allTotal else 0f },
                    modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
                )
            }
            IconButton(onClick = model::stopAll) {
                Icon(painterResource(R.drawable.ic_outline_stop_circle_24), contentDescription = "Stop download")
            }
        }
        model.deleting -> Column(modifier) {
            Text("Deleting", style = MaterialTheme.typography.bodyMedium)
            LinearProgressIndicator(Modifier.fillMaxWidth().padding(top = 6.dp))
        }
        else -> Row(modifier, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            val missing = model.missing
            if (missing > 0) {
                FilledTonalButton(onClick = onDownloadAll) {
                    Icon(painterResource(R.drawable.ic_outline_download_24), contentDescription = null,
                        modifier = Modifier.size(18.dp))
                    Text("Download all ($missing)", Modifier.padding(start = 8.dp))
                }
            }
            if (model.downloadedCount > 0) {
                OutlinedButton(onClick = onDeleteAll) { Text("Delete all") }
            }
        }
    }
}

/**
 * A chart: its name, its procedure's code and whether it's new or changed
 * this cycle; at its end, a download button, its progress, or a check mark
 * once on this device. One deleted from the cycle is shown, faded, but
 * can't be opened.
 */
@Composable
private fun ChartRow(model: DtppViewModel, chart: TppChart) {
    val state = model.state(chart)
    val action = ChartChange.of(chart.userAction)
    ListItem(
        modifier = Modifier
            .clickable(enabled = !chart.deleted) { model.open(chart) }
            .alpha(if (chart.deleted) 0.5f else 1f),
        headlineContent = { Text(chart.name) },
        supportingContent = if (chart.code.isNotEmpty() || action != null) {
            {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    action?.let { ActionBadge(it) }
                    if (chart.code.isNotEmpty()) {
                        Text(chart.code, style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.outline)
                    }
                }
            }
        } else null,
        trailingContent = if (chart.deleted) null else {
            {
                when (state) {
                    TppChartState.NotDownloaded -> IconButton(onClick = { model.open(chart) }) {
                        Icon(painterResource(R.drawable.ic_outline_download_24), contentDescription = "Download and open")
                    }
                    TppChartState.Downloading -> CircularProgressIndicator(Modifier.size(24.dp), strokeWidth = 3.dp)
                    is TppChartState.Downloaded -> Icon(
                        painterResource(R.drawable.ic_outline_check_circle_24),
                        contentDescription = "On this device",
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(end = 12.dp),
                    )
                }
            }
        },
    )
}

/** What's become of a chart this cycle */
private enum class ChartChange(val label: String) {
    ADDED("Added"), CHANGED("Changed"), DELETED("Deleted");

    companion object {
        fun of(userAction: String) = when (userAction.take(1)) {
            "A" -> ADDED
            "C" -> CHANGED
            "D" -> DELETED
            else -> null
        }
    }
}

@Composable
private fun ActionBadge(action: ChartChange) {
    val colors = MaterialTheme.colorScheme
    val [container, content] = when (action) {
        ChartChange.DELETED -> colors.errorContainer to colors.onErrorContainer
        else -> colors.tertiaryContainer to colors.onTertiaryContainer
    }
    Surface(color = container, contentColor = content, shape = MaterialTheme.shapes.small) {
        Text(action.label, Modifier.padding(horizontal = 6.dp, vertical = 1.dp), style = MaterialTheme.typography.labelSmall)
    }
}

