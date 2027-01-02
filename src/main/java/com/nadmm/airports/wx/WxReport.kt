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

package com.nadmm.airports.wx

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.nadmm.airports.ui.ExpandableHeader
import com.nadmm.airports.ui.InlineFeedback
import com.nadmm.airports.ui.ReportActions
import com.nadmm.airports.ui.ScreenLayout
import com.nadmm.airports.ui.screenLayout
import com.nadmm.airports.wx.utils.ReportField
import com.nadmm.airports.wx.utils.WindBarbIcon

/** The pull-to-refresh container already shows the progress bar on retries. */
@Composable
internal fun WeatherLoading(message: String, initial: Boolean) {
    Box(Modifier.fillMaxWidth().padding(vertical = 24.dp), contentAlignment = Alignment.Center) {
        if (initial) {
            CircularProgressIndicator(Modifier.semantics { contentDescription = message })
        } else {
            Text(
                message, Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
internal fun RetryMessage(message: String, refresh: () -> Unit) {
    InlineFeedback(message, Modifier.padding(start = 8.dp), onAction = refresh)
}

@Composable
internal fun ReportCard(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Card(modifier.fillMaxWidth(), colors = weatherCardColors()) {
        Column(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            content = content,
        )
    }
}

@Composable
internal fun Measurement(field: ReportField, tint: Color) {
    // Wrap the whole reading below its label if large text or a long weather description needs the room.
    FlowRow(
        Modifier.fillMaxWidth().semantics(mergeDescendants = true) {},
        horizontalArrangement = if (field.continuation) Arrangement.End else Arrangement.SpaceBetween,
    ) {
        if (field.label != null) {
            Text(
                field.label, Modifier.align(Alignment.CenterVertically).padding(end = 8.dp),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodyMedium,
            )
        }
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            when {
                field.barb != null -> WindBarbIcon(field.barb, tint, Modifier.size(22.dp))
                field.icon != 0 -> Icon(painterResource(field.icon), null, Modifier.size(22.dp), tint = tint)
            }
            Text(field.value, style = MaterialTheme.typography.bodyMedium)
        }
    }
}

/** Follow the window size until the user chooses to expand or collapse this report. */
internal class RawReportExpansion(private val layout: ScreenLayout, private val choice: MutableState<Boolean?>) {
    val expanded get() = choice.value ?: layout.isTablet

    fun toggle() {
        choice.value = !expanded
    }
}

@Composable
internal fun rememberRawReportExpansion(key: String?): RawReportExpansion {
    val choice = rememberSaveable(key) { mutableStateOf<Boolean?>(null) }
    val layout = screenLayout
    return remember(choice, layout.isTablet) { RawReportExpansion(layout, choice) }
}

@Composable
internal fun RawReport(
    type: String, text: String, expanded: Boolean, toggle: () -> Unit, copy: (String) -> Unit, share: (String) -> Unit,
    displayText: String = text,
) {
    Card(Modifier.fillMaxWidth(), colors = weatherCardColors()) {
        RawReportContent(type, text, expanded, toggle, copy, share, displayText)
    }
}

@Composable
internal fun RawReportContent(
    type: String, text: String, expanded: Boolean, toggle: () -> Unit, copy: (String) -> Unit, share: (String) -> Unit,
    displayText: String = text,
) {
    ExpandableHeader(
        expanded, toggle,
        contentPadding = PaddingValues(start = 16.dp, end = 12.dp),
        onClickLabel = if (expanded) "Collapse raw $type" else "Expand raw $type",
        trailingContent = {
            ReportActions("Copy raw $type", "Share raw $type", onCopy = { copy(text) }, onShare = { share(text) })
        },
    ) {
        Text("Raw $type", style = MaterialTheme.typography.titleMedium)
    }
    if (expanded) SelectionContainer {
        Text(
            displayText, Modifier.padding(start = 16.dp, end = 16.dp, bottom = 14.dp),
            style = MaterialTheme.typography.bodyMedium, fontFamily = FontFamily.Monospace,
        )
    }
}
