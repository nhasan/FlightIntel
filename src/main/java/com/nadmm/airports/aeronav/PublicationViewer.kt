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

import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import com.nadmm.airports.data.DownloadDates
import com.nadmm.airports.ui.rememberPdfViewer
import java.time.Instant

/** Keep launch and confirmation outside the lazy row, which can scroll offscreen during a download. */
@Composable
internal fun PublicationViewer(model: PublicationViewModel, localTime: Boolean) {
    val state by model.state.collectAsStateWithLifecycle()
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val read = rememberPdfViewer()
    val document = state.viewer ?: return
    val cycle = document.cycle
    val dates = DownloadDates(Instant.now(), localTime)
    var confirmed by rememberSaveable(document.name) { mutableStateOf(false) }
    if (!confirmed && cycle != null && cycle.validity(dates.now) != ProcedureValidity.CURRENT) {
        val expired = dates.now >= cycle.expires
        AlertDialog(
            onDismissRequest = model::dismiss,
            title = { Text(if (expired) "Chart Supplement expired" else "Chart Supplement not yet effective") },
            text = {
                Text(if (expired) "This edition expired ${dates.at(cycle.expires)}. Check Downloads for an update."
                    else "This edition takes effect ${dates.at(cycle.starts)}.")
            },
            confirmButton = { TextButton(onClick = { confirmed = true }) { Text("Open anyway") } },
            dismissButton = { TextButton(onClick = model::dismiss) { Text("Cancel") } },
        )
        return
    }
    LaunchedEffect(document, lifecycle) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            val path = model.takeFile(document) ?: return@repeatOnLifecycle
            read(path)
        }
    }
}
