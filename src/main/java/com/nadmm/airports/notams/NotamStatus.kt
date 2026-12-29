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

package com.nadmm.airports.notams

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.nadmm.airports.ui.InlineFeedback
import com.nadmm.airports.ui.NoticePreviewIndicator
import com.nadmm.airports.ui.screenInsets
import com.nadmm.airports.ui.screenSideInsets
import java.time.Instant
import java.time.ZoneId

/** Always measure fetch time against the live clock, including on a future preview. */
@Composable
internal fun NotamIndicators(
    feed: NotamState.Loaded?, preview: Instant?, live: Instant, zone: ZoneId?,
    onNow: (() -> Unit)? = null, retry: (() -> Unit)? = null, refreshing: Boolean = false,
) {
    val saved = feed?.savedAt
    if (preview == null && saved == null) return
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val inline = maxWidth >= 700.dp && preview != null && saved != null
        val time = @Composable {
            if (preview != null) NoticePreviewIndicator(NotamDisplay.previewLabel(preview, zone, live), onNow)
        }
        val warning = @Composable {
            if (saved != null) {
                val colors = MaterialTheme.colorScheme
                Surface(color = colors.errorContainer) {
                    val stamp = NotamDisplay.time(saved, zone, live)
                    val reason = if (inline || retry == null) "" else "\n${feed.error}"
                    InlineFeedback(
                        "Saved NOTAMs from $stamp$reason",
                        Modifier.windowInsetsPadding(screenSideInsets).padding(start = 16.dp, end = 8.dp),
                        color = colors.onErrorContainer, enabled = !refreshing, onAction = retry,
                    )
                }
            }
        }
        if (inline) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.weight(1f)) { time() }
                Box(Modifier.weight(1f)) { warning() }
            }
        } else {
            Column {
                time()
                warning()
            }
        }
    }
}

@Composable
internal fun NotamLoading() {
    Box(Modifier.fillMaxSize().windowInsetsPadding(screenInsets), contentAlignment = Alignment.Center) {
        CircularProgressIndicator()
    }
}

@Composable
internal fun NotamUnavailable(message: String, retry: (() -> Unit)? = null, back: (() -> Unit)? = null) {
    Column(
        Modifier.fillMaxSize().windowInsetsPadding(screenInsets).verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(message)
        if (retry != null) Button(onClick = retry) { Text("Retry") }
        if (back != null) TextButton(onClick = back) { Text("Back to NOTAMs") }
    }
}
