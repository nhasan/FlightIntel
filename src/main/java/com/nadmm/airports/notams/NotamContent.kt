/*
 * FlightIntel for Pilots
 *
 * Copyright 2011-2026 Nadeem Hasan <nhasan@nadmm.com>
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
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.nadmm.airports.R
import com.nadmm.airports.ui.Feedback
import com.nadmm.airports.ui.NoticeChangeBadge
import com.nadmm.airports.ui.copy
import com.nadmm.airports.ui.share
import java.time.Instant
import java.time.ZoneId
import kotlinx.serialization.Serializable

@Serializable
internal data class NotamOptions(val raw: Boolean = false, val icao: Boolean = false, val qLine: Boolean = false)

/** The list and sheet edit the same selections. Save only the cards the user changed. */
@Stable
internal class NotamCards(state: MutableState<Map<String, NotamOptions>>) {
    private var selected by state
    private val defaults = NotamOptions()

    operator fun get(key: String) = selected[key] ?: defaults

    operator fun set(key: String, options: NotamOptions) {
        selected = if (options == defaults) selected - key else selected + (key to options)
    }
}

/** Shared by list cards and the map sheet. Only a list card can open the map. */
@Composable
internal fun NotamContent(
    item: NotamItem,
    change: NotamChange?,
    location: String,
    zone: ZoneId?,
    now: Instant,
    feedback: Feedback,
    cards: NotamCards,
    onShowMap: (() -> Unit)? = null,
) {
    val colors = MaterialTheme.colorScheme
    val options = cards[item.key]
    Column(Modifier.padding(start = 12.dp, bottom = 12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            val id = listOfNotNull(item.number.takeIf(String::isNotBlank), item.icaoNumber?.let { "($it)" })
                .joinToString(" ").ifEmpty { item.subject.title }
            Text(
                listOfNotNull(facility.find(item.text)?.value, id, item.otherLocation).joinToString(" · "),
                modifier = Modifier.weight(1f).padding(vertical = 8.dp),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
            )
            // Copy and Share give the text as issued, its times as shown
            val asText = { NotamDisplay.asText(item, location, zone, now) }
            CardAction(R.drawable.ic_outline_content_copy_24, "Copy NOTAM") { feedback.copy("NOTAM", asText()) }
            CardAction(R.drawable.ic_outline_share_24, "Share NOTAM") { feedback.share("NOTAM", asText()) }
        }
        Column(
            Modifier.padding(end = 12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                NoticeChangeBadge(change)
                // Not confirmed by the airport: a caution, as a closure is
                if (item.unverified) Badge("Unverified", colors.errorContainer, colors.onErrorContainer)
                item.restriction?.let {
                    if (it.serious) Badge(it.label, colors.errorContainer, colors.onErrorContainer)
                    else Badge(it.label, colors.surfaceContainerHighest, colors.onSurfaceVariant)
                }
                val inactive = !NotamDisplay.activeNow(item, now)
                Badge(
                    NotamDisplay.status(item, now),
                    if (inactive) colors.tertiaryContainer else colors.secondaryContainer,
                    if (inactive) colors.onTertiaryContainer else colors.onSecondaryContainer,
                )
                NotamDisplay.expirationLabel(item, now)?.let {
                    Badge(it, colors.surfaceContainerHighest, colors.onSurfaceVariant)
                }
            }
            SelectionContainer {
                Text(if (options.raw) item.text else item.decodedText, style = MaterialTheme.typography.bodyMedium)
            }
            Column {
                Detail(NotamDisplay.period(item, zone, now))
                NotamDisplay.fieldConditionObserved(item, zone, now)?.let { Detail(it) }
                NotamDisplay.scheduleText(item, zone, now)?.let { Detail(it) }
                item.issued?.let { issued ->
                    Detail(buildString {
                        append("Issued ").append(NotamDisplay.time(issued, zone, now))
                        item.updated?.takeIf { it != issued }?.let {
                            append(", updated ").append(NotamDisplay.time(it, zone, now))
                        }
                    })
                } ?: item.updated?.let { Detail("Updated ${NotamDisplay.time(it, zone, now)}") }
            }
            val qLine = NotamDisplay.qLineDetails(item)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(options.raw, { cards[item.key] = options.copy(raw = !options.raw) }, { Text("Raw") })
                if (item.icaoText != null) {
                    FilterChip(options.icao, { cards[item.key] = options.copy(icao = !options.icao) }, { Text("ICAO") })
                }
                if (qLine != null) {
                    FilterChip(options.qLine, { cards[item.key] = options.copy(qLine = !options.qLine) }, { Text("Q-line") })
                }
                if (onShowMap != null) {
                    AssistChip(
                        onClick = onShowMap,
                        label = { Text("Map") },
                        leadingIcon = {
                            Icon(
                                painterResource(R.drawable.ic_outline_map_24),
                                contentDescription = null,
                                modifier = Modifier.size(AssistChipDefaults.IconSize),
                            )
                        },
                    )
                }
            }
            if (options.icao) item.icaoText?.let { IcaoText(it) }
            if (options.qLine && qLine != null) Detail(qLine)
        }
    }
}

/** One of a card's actions, as an icon at its top right */
@Composable
private fun CardAction(icon: Int, description: String, onClick: () -> Unit) {
    IconButton(onClick = onClick) {
        Icon(
            painterResource(icon),
            contentDescription = description,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/** The whole NOTAM in ICAO format, Q-line and all, set off as written */
@Composable
private fun IcaoText(text: String) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceVariant,
        contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
        shape = MaterialTheme.shapes.small,
        modifier = Modifier.fillMaxWidth(),
    ) {
        SelectionContainer {
            Text(
                text,
                modifier = Modifier.padding(8.dp),
                style = MaterialTheme.typography.bodySmall,
                fontFamily = FontFamily.Monospace,
            )
        }
    }
}

@Composable
private fun Badge(label: String, container: Color, content: Color) {
    Surface(color = container, contentColor = content, shape = MaterialTheme.shapes.small) {
        Text(label, Modifier.padding(horizontal = 8.dp, vertical = 2.dp), style = MaterialTheme.typography.labelMedium)
    }
}

@Composable
private fun Detail(text: String) {
    Text(
        text,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        style = MaterialTheme.typography.bodySmall,
        textAlign = TextAlign.Start,
    )
}

private val facility = Regex("""\b(?:RWY|TWY) [A-Z0-9]+(?:/[A-Z0-9]+)*\b""")
