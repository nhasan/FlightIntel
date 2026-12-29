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
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.core.content.edit
import com.nadmm.airports.R
import com.nadmm.airports.notams.NotamChange
import com.nadmm.airports.notams.matchesChange
import com.nadmm.airports.ui.NoticeChangeChips

/** Search the time- and distance-scoped rows in their existing order, before counting filter choices. */
internal fun List<TfrRow>.matchingText(query: String): List<TfrRow> {
    val term = query.normalizedSearchText()
    return if (term.isEmpty()) this else filter { term in it.tfr.searchText }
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

    fun clear() {
        selected = emptyMap()
        prefs.edit { TfrField.entries.forEach { remove(it.prefKey) } }
    }
}

internal data class TfrChoice(val value: String?, val label: String, val count: Int)

private val statusOptions = listOf(TfrStatus.ACTIVE, TfrStatus.UPCOMING)

/** Use the card's whole-notice status and one clock for both tabs and all counts. */
internal class TfrFilters(
    rows: List<TfrRow>,
    now: Long,
    selected: Map<TfrField, String>,
    val changes: Set<NotamChange> = emptySet(),
) {
    // Ignore a saved status that the menu no longer offers.
    val selected = selected.filter { [field, value] ->
        field != TfrField.STATUS || statusOptions.any { it.name == value }
    }
    val filterCount get() = selected.size + changes.size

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

    private fun List<Item>.matching(except: TfrField? = null) = filter { item ->
        selected.all { [field, value] -> field == except || item.key(field) == value }
    }

    // Each chip counts its own changes regardless of which change chips are selected.
    private val candidates = items.matching()
    val changeCounts = candidates.groupingBy { it.row.change }.eachCount()
    val showChanges = changes.isNotEmpty() || changeCounts.keys.any { it != null }
    val visible = candidates.mapNotNull { it.row.takeIf { row -> changes.matchesChange(row.change) } }

    /** Only the other filters narrow the choices and the All count. */
    fun choices(field: TfrField): List<TfrChoice> {
        val matching = items.matching(except = field).filter { changes.matchesChange(it.row.change) }
        val counts = matching.groupingBy { it.key(field) }.eachCount()
        val keys = if (field == TfrField.STATUS) {
            statusOptions.map { it.name }
        } else {
            // Keep a saved choice available even if it now has no matches.
            (counts.keys + listOfNotNull(selected[field])).sortedWith(compareBy(
                { label(field, it) in setOf("None", "Unknown") },
                { label(field, it).lowercase() },
            ))
        }
        return listOf(TfrChoice(null, "All", matching.size)) + keys.map {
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
    filters: TfrFilters,
    nationwide: Boolean,
    choose: (TfrField, String?) -> Unit,
    onChanges: (Set<NotamChange>) -> Unit,
    clearFilters: () -> Unit,
    timeChips: @Composable () -> Unit,
) {
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        // Long state and center names can push a trailing action offscreen. Keep it on
        // the first row, outside the scroller. Empty results have their own recovery action.
        val clear = clearFilters.takeIf { filters.filterCount > 1 && filters.visible.isNotEmpty() }
        // Keep all the controls reachable on short maps, even with preview and saved data.
        val changeChips = @Composable {
            Text("Since last visit", style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
            NoticeChangeChips(filters.changeCounts, filters.changes, onChanges)
        }
        val showChanges = filters.showChanges
        val short = maxHeight < 400.dp
        val inline = short || maxWidth >= 640.dp
        Column {
            ChipRow(clear) {
                timeChips()
                if (inline && nationwide) FilterChoices(filters, choose)
                if (short && showChanges) changeChips()
            }
            if (!inline && nationwide) ChipRow { FilterChoices(filters, choose) }
            if (!short && showChanges) ChipRow(content = changeChips)
        }
    }
}

@Composable
private fun ChipRow(clear: (() -> Unit)? = null, content: @Composable () -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Row(
            Modifier.weight(1f).horizontalScroll(rememberScrollState()).padding(horizontal = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) { content() }
        if (clear != null) TextButton(onClick = clear) { Text("Clear filters") }
    }
}

@Composable
private fun FilterChoices(filters: TfrFilters, choose: (TfrField, String?) -> Unit) {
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
                for ([value, label, count] in filters.choices(field)) {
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
