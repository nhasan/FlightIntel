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

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nadmm.airports.data.DownloadDates
import com.nadmm.airports.utils.TimeUtils
import java.time.Instant

/** Keep the regular navigation links between the airport supplement and nearby Class B areas. */
@Composable
internal fun PublicationRows(
    model: PublicationViewModel, now: Long, localTime: Boolean, downloads: () -> Unit,
    links: @Composable (ProcedureAvailability?) -> Unit,
) {
    val state by model.state.collectAsStateWithLifecycle()
    val dates = remember(now, localTime) { DownloadDates(Instant.ofEpochMilli(now), localTime) }
    val index = state.supplement
    val divider = MaterialTheme.colorScheme.outlineVariant
    val offline = model.offline
    when {
        !state.loaded -> PublicationRow("Chart Supplement", busy = true)
        index == null -> PublicationRow("Chart Supplement", "Index unavailable", action = "Downloads", open = downloads)
        index.pages.isEmpty() -> PublicationRow("Chart Supplement", "No page for this airport")
        else -> {
            index.pages.forEachIndexed { position, document ->
                if (position > 0) HorizontalDivider(color = divider)
                val date = if (position == 0) index.cycle.supplementDate(dates) else ""
                PublicationDocument(document, state.files.getValue(document), offline, now, date, model::request)
            }
        }
    }
    if (index != null && index.cycle.validity(dates.now) == ProcedureValidity.EXPIRED) {
        HorizontalDivider(color = divider)
        PublicationRow("Check for a new edition", action = "Downloads", open = downloads)
    }
    HorizontalDivider(color = divider)
    links(state.procedures)
    for ([document, file] in state.files) {
        if (document.cycle != null) continue
        HorizontalDivider(color = divider)
        PublicationDocument(document, file, offline, now, "", model::request)
    }
}

@Composable
private fun PublicationDocument(
    document: Publication, file: PublicationFile, offline: Boolean, now: Long,
    edition: String, request: (Publication) -> Unit,
) {
    val status = document.displayFile(file, now)
    val transfer = status as? PublicationFile.Transferring
    val action = status.action(offline)
    val note = when {
        transfer != null -> ""
        status == PublicationError.STORAGE -> PublicationError.STORAGE.message
        status == PublicationFile.Stale && offline -> "Saved copy expired. Connect to update."
        status == PublicationFile.Stale -> "Saved copy expired"
        status is PublicationFile.Saved && document.cycle == null ->
            "Saved ${TimeUtils.formatElapsedTime(now, status.modified)}"
        status is PublicationFile.Saved -> if (offline) "Available offline" else ""
        offline -> "Internet connection required"
        status == PublicationError.OFFLINE -> ""
        status is PublicationError -> status.message
        else -> ""
    }
    PublicationRow(
        document.title, document.detail, edition, note, action,
        busy = transfer != null, percent = transfer?.percent,
        error = status is PublicationError && !offline && status != PublicationError.OFFLINE,
        expired = document.cycle?.let { now >= it.expires.toEpochMilli() } == true,
        open = action?.let { { request(document) } },
    )
}

/** A single accessible action across the entire row, with a quiet text label on the right. */
@Composable
private fun PublicationRow(
    title: String, detail: String = "", edition: String = "", note: String = "", action: String? = null,
    busy: Boolean = false, percent: Int? = null, error: Boolean = false, expired: Boolean = false,
    open: (() -> Unit)? = null,
) {
    val colors = MaterialTheme.colorScheme
    val modifier = if (open == null) Modifier else Modifier.clickable(role = Role.Button, onClickLabel = action, onClick = open)
    val status: @Composable (() -> Unit)? = when {
        percent != null -> { { Text("$percent%", style = MaterialTheme.typography.labelLarge) } }
        busy -> { { CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp) } }
        action != null -> { { Text(action, style = MaterialTheme.typography.labelLarge, color = colors.primary) } }
        else -> null
    }
    // Place the status beside the title alone when the supporting text or progress bar needs the full width.
    val fullWidth = LocalDensity.current.fontScale >= 1.3f || percent != null
    ListItem(
        modifier = modifier.heightIn(min = 48.dp),
        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
        verticalAlignment = Alignment.CenterVertically,
        trailingContent = if (fullWidth) null else status,
        supportingContent = {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                if (detail.isNotEmpty()) Text(detail.replace("Page ", "Page\u00a0"))
                if (edition.isNotEmpty()) Text(edition, color = if (expired) colors.error else colors.onSurfaceVariant)
                if (note.isNotEmpty()) Text(note, color = if (error) colors.error else colors.onSurfaceVariant)
                if (percent != null) {
                    LinearProgressIndicator(progress = { percent / 100f }, modifier = Modifier.fillMaxWidth().padding(top = 6.dp))
                }
            }
        },
    ) {
        if (fullWidth && status != null) {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(title, Modifier.weight(1f))
                status()
            }
        } else Text(title)
    }
}
