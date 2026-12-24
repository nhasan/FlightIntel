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

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

/**
 * The terminal procedures' cycle and its 28 days, and the [volume] they're
 * in when given; once the cycle has ended, a way to Downloads for the new one.
 */
@Composable
fun TppCycleCard(
    cycle: String?, starts: Date?, expires: Date?, onDownloads: () -> Unit, volume: String? = null,
    heading: @Composable () -> Unit = {},
) {
    val now = System.currentTimeMillis()
    val expired = expires != null && expires.time < now
    val upcoming = starts != null && starts.time > now
    Card(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (expired) MaterialTheme.colorScheme.errorContainer
            else MaterialTheme.colorScheme.surfaceContainerHigh,
        ),
    ) {
        heading()
        Row(Modifier.padding(start = 16.dp, top = 12.dp, end = 8.dp, bottom = 12.dp),
            verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(
                    "Cycle ${cycle ?: "unknown"}" + (volume?.let { " · Volume $it" } ?: ""),
                    style = MaterialTheme.typography.titleMedium,
                )
                // A line each, so neither wraps
                starts?.let {
                    Text((if (upcoming) "Effective from " else "Effective ") + tppDate(it),
                        style = MaterialTheme.typography.bodyMedium)
                }
                expires?.let {
                    Text((if (expired) "Expired " else "Expires ") + tppDate(it),
                        style = MaterialTheme.typography.bodyMedium)
                }
                if (expired) {
                    Text("Install the new cycle from Downloads.", style = MaterialTheme.typography.bodyMedium)
                }
            }
            if (expired) TextButton(onClick = onDownloads) { Text("Downloads") }
        }
    }
}

/** A dialog that asks before [action], such as Download or Delete */
@Composable
fun Confirm(title: String, text: String, action: String, onConfirm: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = { Text(text) },
        confirmButton = { TextButton(onClick = { onDismiss(); onConfirm() }) { Text(action) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

/** A number of charts: 1 chart, 1,000 charts */
fun chartCount(charts: Int) = if (charts == 1) "1 chart" else String.format(Locale.US, "%,d charts", charts)

/** A cycle's date and time, in UTC: 24 Dec 2026 09:01Z */
fun tppDate(date: Date): String = tppDateFormat.format(date)

private val tppDateFormat = SimpleDateFormat("d MMM yyyy HH:mm'Z'", Locale.US).apply {
    timeZone = TimeZone.getTimeZone("UTC")
}
