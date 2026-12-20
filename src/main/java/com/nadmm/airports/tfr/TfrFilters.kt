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

import android.content.SharedPreferences
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.core.content.edit
import com.nadmm.airports.R
import com.nadmm.airports.tfr.TfrList.Tfr

private val whitespace = Regex("""\s+""")

/** Allow a phrase to span lines of FAA text, but never join unrelated fields. */
internal fun Tfr.searchText(): String =
    listOfNotNull(notamId, name, city, state, type, reason, text.noticeText()).joinToString("\n") {
        it.replace(whitespace, " ").lowercase()
    }

/** Search the time- and distance-scoped rows in their existing order, before counting filter choices. */
internal fun List<TfrRow>.matchingText(query: String): List<TfrRow> {
    val term = query.trim().replace(whitespace, " ").lowercase()
    return if (term.isEmpty()) this else filter { term in it.searchText }
}

internal enum class TfrField(val title: String, val prefKey: String) {
    STATE("State", "tfr_filter_state"),
    CENTER("Center", "tfr_filter_center"),
    TYPE("Type", "tfr_filter_type"),
    STATUS("Status", "tfr_filter_status"),
}

/** Both pager tabs share one set of choices. Airport searches never read them. */
internal class TfrFilterState(private val prefs: SharedPreferences) {
    var selected by mutableStateOf(TfrField.entries.mapNotNull { field ->
        prefs.getString(field.prefKey, null)?.let { field to it }
    }.toMap())
        private set

    fun choose(field: TfrField, value: String?) {
        selected = if (value == null) selected - field else selected + (field to value)
        prefs.edit { putString(field.prefKey, value) }
    }
}

internal data class TfrChoice(val value: String?, val label: String, val count: Int)

private val statusOptions = listOf(TfrStatus.ACTIVE, TfrStatus.UPCOMING)

/** Use the card's whole-notice status and one clock for both tabs and all counts. */
internal class TfrFilters(
    rows: List<TfrRow>,
    now: Long,
    selected: Map<TfrField, String>,
) {
    // Ignore a saved status that the menu no longer offers.
    val selected = selected.filter { (field, value) ->
        field != TfrField.STATUS || statusOptions.any { it.name == value }
    }

    private class Item(val row: TfrRow, val status: TfrStatus) {
        fun key(field: TfrField): String = when (field) {
            TfrField.STATE -> row.tfr.state
            TfrField.CENTER -> row.tfr.facility
            TfrField.TYPE -> row.tfr.type
            TfrField.STATUS -> status.name
        }.orEmpty()
    }

    private val items = rows.mapNotNull { row ->
        val status = row.timingAt(now).status
        if (status == TfrStatus.EXPIRED) null else Item(row, status)
    }

    val visible = matching().map { it.row }

    private fun matching(except: TfrField? = null) = items.filter { item ->
        selected.all { (field, value) -> field == except || item.key(field) == value }
    }

    /** Only the other filters narrow the choices and the All count. */
    fun choices(field: TfrField): List<TfrChoice> {
        val candidates = matching(except = field)
        val counts = candidates.groupingBy { it.key(field) }.eachCount()
        val keys = if (field == TfrField.STATUS) {
            statusOptions.map { it.name }
        } else {
            // Keep a saved choice available even if it now has no matches.
            (counts.keys + listOfNotNull(selected[field])).sortedWith(compareBy(
                { label(field, it) in setOf("None", "Unknown") },
                { label(field, it).lowercase() },
            ))
        }
        return listOf(TfrChoice(null, "All", candidates.size)) + keys.map {
            TfrChoice(it, label(field, it), counts[it] ?: 0)
        }
    }

    fun label(field: TfrField, key: String): String = when {
        field == TfrField.STATUS -> statusOptions.firstOrNull { it.name == key }?.label ?: field.title
        field == TfrField.CENTER && (key.isEmpty() || key == "Not") -> "None"
        field == TfrField.CENTER -> items.firstNotNullOfOrNull { item ->
            val tfr = item.row.tfr
            tfr.facilityName?.takeIf { tfr.facility == key && it.isNotBlank() }
        } ?: key
        key.isEmpty() -> "Unknown"
        else -> key
    }
}

@Composable
internal fun TfrFilterBar(
    filters: TfrFilters?,
    choose: (TfrField, String?) -> Unit,
    timeChips: @Composable () -> Unit,
) {
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        // On a landscape phone leave room for the map and its popup.
        val controls = @Composable {
            ChipRow(timeChips)
            if (filters != null) FilterChoices(filters, choose)
        }
        if (maxWidth >= 640.dp) Row { controls() } else Column { controls() }
    }
}

@Composable
private fun ChipRow(content: @Composable () -> Unit) {
    Row(
        Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) { content() }
}

@Composable
private fun FilterChoices(filters: TfrFilters, choose: (TfrField, String?) -> Unit) {
    ChipRow {
        for (field in TfrField.entries) {
            val value = filters.selected[field]
            var expanded by remember { mutableStateOf(false) }
            val chip = remember { BringIntoViewRequester() }
            LaunchedEffect(value) {
                if (value != null) chip.bringIntoView()
            }
            Box(Modifier.bringIntoViewRequester(chip)) {
                FilterChip(
                    selected = value != null,
                    onClick = { expanded = true },
                    label = { Text(value?.let { filters.label(field, it) } ?: field.title) },
                    trailingIcon = {
                        if (value == null) {
                            Icon(painterResource(R.drawable.ic_outline_arrow_drop_down_24),
                                "Choose ${field.title.lowercase()}", Modifier.size(18.dp))
                        } else {
                            Icon(painterResource(R.drawable.ic_cancel_24),
                                "Clear ${field.title.lowercase()} filter",
                                Modifier.size(18.dp).clickable { choose(field, null) })
                        }
                    },
                )
                DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
                    for ((value, label, count) in filters.choices(field)) {
                        DropdownMenuItem(
                            text = { Text("$label ($count)") },
                            onClick = {
                                expanded = false
                                choose(field, value)
                            },
                        )
                    }
                }
            }
        }
    }
}
