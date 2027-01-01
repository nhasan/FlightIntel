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

package com.nadmm.airports.clocks

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.flow
import java.time.Instant
import java.time.ZoneId

private val seconds = flow {
    while (true) {
        val now = Instant.now()
        emit(now)
        delay(1000L - now.toEpochMilli() % 1000L)
    }
}

@Composable
internal fun TimeScreen(preferences: ClockPreferences) {
    val now by seconds.collectAsStateWithLifecycle(Instant.now(), minActiveState = Lifecycle.State.RESUMED)
    val clocks = preferences.readings(now, ZoneId.systemDefault())
    BoxWithConstraints(Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
        val gap = 12.dp
        val minimum = 210.dp * LocalDensity.current.fontScale.coerceAtLeast(1f)
        val count = ((maxWidth + gap) / (minimum + gap)).toInt().coerceIn(1, clocks.size)
        Column(
            modifier = Modifier.align(Alignment.TopCenter).widthIn(max = 520.dp * count)
                .fillMaxSize().verticalScroll(rememberScrollState()).padding(vertical = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(gap),
        ) {
            for (row in clocks.chunked(count)) {
                Row(horizontalArrangement = Arrangement.spacedBy(gap)) {
                    for (clock in row) {
                        ClockCard(Modifier.weight(1f)) {
                            Text(
                                if (clock.label == clock.zone) clock.label else "${clock.label} · ${clock.zone}",
                                style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center,
                            )
                            ClockDigits(clock.time)
                            Text(
                                clock.date, style = MaterialTheme.typography.bodyLarge,
                                color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center,
                            )
                        }
                    }
                }
            }
        }
    }
}
