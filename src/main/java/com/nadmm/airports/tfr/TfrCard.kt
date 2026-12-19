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
package com.nadmm.airports.tfr

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.nadmm.airports.ActivityBase
import com.nadmm.airports.tfr.TfrList.Tfr
import kotlinx.coroutines.delay

/** Share a single minute tick across the visible cards and update immediately on return. */
@Composable
internal fun rememberTfrTime(): State<Long> {
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    return produceState(System.currentTimeMillis(), lifecycle) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (true) {
                value = System.currentTimeMillis()
                delay(60_000 - value % 60_000)
            }
        }
    }
}

@Composable
internal fun TfrCard(
    activity: ActivityBase,
    row: TfrRow,
    now: Long,
    containerColor: Color = MaterialTheme.colorScheme.surfaceContainer,
    onClick: () -> Unit,
) {
    val tfr = row.tfr
    val colors = MaterialTheme.colorScheme
    val typography = MaterialTheme.typography
    Card(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = containerColor, contentColor = colors.onSurface),
    ) {
        Column(
            Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            TfrHeader(tfr, now, compact = true)
            row.distance?.let {
                Text(it, style = typography.titleSmall, color = colors.primary)
            }
            Column {
                Text(tfr.formatTimeRange(activity), style = typography.bodyMedium)
                Text(tfr.formatAltitudeRange(), style = typography.bodyMedium)
            }
        }
    }
}

@Composable
internal fun TfrHeader(tfr: Tfr, now: Long, compact: Boolean = false) {
    val colors = MaterialTheme.colorScheme
    val typography = MaterialTheme.typography
    @Composable
    fun Badge(text: String, background: Color, foreground: Color) {
        Surface(color = background, contentColor = foreground, shape = MaterialTheme.shapes.small) {
            Text(
                text,
                Modifier.padding(horizontal = if (compact) 5.dp else 8.dp, vertical = if (compact) 2.dp else 4.dp),
                style = typography.labelMedium,
            )
        }
    }

    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(if (compact) 4.dp else 8.dp),
        verticalArrangement = Arrangement.spacedBy(if (compact) 4.dp else 6.dp),
        itemVerticalAlignment = Alignment.CenterVertically,
    ) {
        tfr.notamId?.takeIf { it.isNotBlank() }?.let {
            Text(it, style = if (compact) typography.titleMedium else typography.titleLarge)
        }
        val status = tfr.statusAt(now)
        when (status) {
            TfrStatus.ACTIVE -> Badge(status.label, colors.errorContainer, colors.onErrorContainer)
            TfrStatus.UPCOMING -> Badge(status.label, colors.tertiaryContainer, colors.onTertiaryContainer)
            TfrStatus.EXPIRED -> Badge(status.label, colors.surfaceVariant, colors.onSurfaceVariant)
        }
        tfr.type?.takeIf { it.isNotBlank() }?.let {
            Badge(it, colors.secondaryContainer, colors.onSecondaryContainer)
        }
        tfr.countdown(now)?.let { Badge(it, colors.primaryContainer, colors.onPrimaryContainer) }
    }
    val name = tfr.displayName
    val location = tfr.formatLocation()
    if (name != null || location.isNotBlank()) {
        Column(verticalArrangement = Arrangement.spacedBy(if (compact) 0.dp else 2.dp)) {
            if (name != null) Text(name, style = if (compact) typography.titleSmall else typography.titleMedium)
            if (location.isNotBlank()) {
                Text(location, style = typography.bodyMedium, color = colors.onSurfaceVariant)
            }
        }
    }
}
