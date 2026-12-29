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

import androidx.compose.foundation.ScrollState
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
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import com.nadmm.airports.R
import com.nadmm.airports.ui.NoticeChangeChips
import java.time.Instant
import kotlinx.serialization.Serializable

internal enum class NotamFilter(val label: String) { ALL("All"), ACTIVE("Active"), UPCOMING("Upcoming") }

@Serializable
internal data class NotamFilters(
    val status: NotamFilter = NotamFilter.ALL,
    val serious: Boolean = false,
    val subject: NotamSubject? = null,
    val changes: Set<NotamChange> = emptySet(),
) {
    val applied get() = status != NotamFilter.ALL || serious || subject != null || changes.isNotEmpty()
}

/** The feed and clock determine order. Search and chips only narrow that ordered set. */
internal class NotamIndex(items: List<NotamItem>, now: Instant, val changes: Map<String, NotamChange>) {
    val current = NotamDisplay.ordered(NotamDisplay.current(items, now), now)
    val subjects = current.map { it.item.subject }.distinct()
}

internal class NotamResults(private val index: NotamIndex, query: String, val filters: NotamFilters) {
    private val term = query.notamSearchText()
    private val searched = index.current.filter { term in it.item.searchText }
    private fun NotamDisplay.Timed.passes(status: NotamFilter) = when (status) {
        NotamFilter.ALL -> true
        NotamFilter.ACTIVE -> active
        NotamFilter.UPCOMING -> next != null
    }

    private fun NotamDisplay.Timed.matchesSubject() = filters.subject == null || item.subject == filters.subject
    private fun NotamDisplay.Timed.matchesChange() = filters.changes.matchesChange(index.changes[item.key])
    private fun NotamDisplay.Timed.matchesClosure() = !filters.serious || item.restriction?.serious == true

    // Count each option with the other filters applied, excluding its own selection.
    private val candidates = searched.filter { it.matchesChange() && it.matchesClosure() }
    private val ofSubject = candidates.filter { it.matchesSubject() }
    private val timed = searched.filter { it.matchesSubject() && it.passes(filters.status) }
    val statusCounts = NotamFilter.entries.associateWith { status -> ofSubject.count { it.passes(status) } }
    val subjects = (index.subjects + listOfNotNull(filters.subject)).distinct().sorted()
    val subjectCounts = candidates.filter { it.passes(filters.status) }.groupingBy { it.item.subject }.eachCount()
    val changeCounts = timed.filter { it.matchesClosure() }.groupingBy { index.changes[it.item.key] }.eachCount()
    val showChanges = filters.changes.isNotEmpty() || NotamChange.entries.any { it in changeCounts }
    val seriousCount = timed.count { it.item.restriction?.serious == true && it.matchesChange() }
    val groups = ofSubject.filter { it.passes(filters.status) }.groupBy({ it.item.subject }, { it.item })

    /** A truly empty feed has nothing to narrow. Always leave a way to undo the current choices. */
    fun showFilters(preview: Boolean) = index.current.isNotEmpty() || preview || term.isNotBlank() || filters.applied

    /** Account for the filter bar, each section header and only the rows in expanded groups. */
    fun jumpTo(key: String, folded: Set<String>): NotamJump? {
        var position = 1
        for ([subject, items] in groups) {
            position++
            val index = items.indexOfFirst { it.identified && it.key == key }
            if (index >= 0) return NotamJump(position + index, folded - subject.name)
            if (subject.name !in folded) position += items.size
        }
        return null
    }
}

internal data class NotamJump(val index: Int, val folded: Set<String>)

@Composable
internal fun NotamFilterBar(
    results: NotamResults, select: (NotamFilters) -> Unit, resetAll: () -> Unit,
    timeChips: @Composable () -> Unit,
) {
    val filters = results.filters
    val statusChips = @Composable {
        for (status in NotamFilter.entries) {
            val selected = filters.status == status
            FilterChip(
                selected = selected,
                onClick = {
                    if (selected && status == NotamFilter.ALL) resetAll() else select(filters.copy(status = status))
                },
                label = { Text("${status.label} ${results.statusCounts.getValue(status)}") },
            )
        }
    }
    val changes = @Composable {
        NoticeChangeChips(results.changeCounts, filters.changes) { select(filters.copy(changes = it)) }
    }
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val wide = maxWidth >= 600.dp * LocalDensity.current.fontScale.coerceAtLeast(1f)
        val clear: (() -> Unit)? = if (filters.applied && results.groups.isNotEmpty()) {
            { select(NotamFilters()) }
        } else null
        Column {
            ChipRow(clear = clear.takeUnless { wide || results.showChanges }) {
                timeChips()
                if (wide) statusChips()
            }
            if (!wide) ChipRow { statusChips() }
            if (!wide && results.showChanges) ChipRow(clear = clear) { changes() }
            // Scroll only the horizontal row. A request to move the whole sticky header
            // into view can pull on the refresh container above the list.
            val choices = rememberScrollState()
            LaunchedEffect(filters.subject, choices.maxValue) {
                if (filters.subject != null) choices.scrollTo(choices.maxValue)
            }
            ChipRow(clear = clear.takeIf { wide }, scroll = choices) {
                if (wide && results.showChanges) changes()
                FilterChip(
                    filters.serious, { select(filters.copy(serious = !filters.serious)) },
                    { Text("Closures & outages ${results.seriousCount}") },
                )
                if (results.subjects.size > 1 || filters.subject != null) {
                    SubjectMenu(results) { select(filters.copy(subject = it)) }
                }
            }
        }
    }
}

@Composable
private fun ChipRow(
    clear: (() -> Unit)? = null, scroll: ScrollState = rememberScrollState(), content: @Composable () -> Unit,
) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Row(
            Modifier.weight(1f).horizontalScroll(scroll).padding(horizontal = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) { content() }
        if (clear != null) TextButton(onClick = clear) { Text("Clear filters") }
    }
}

@Composable
private fun SubjectMenu(results: NotamResults, select: (NotamSubject?) -> Unit) {
    val subject = results.filters.subject
    var expanded by remember { mutableStateOf(false) }
    Box {
        FilterChip(
            selected = subject != null,
            onClick = { expanded = true },
            label = { Text(subject?.title ?: "Subject") },
            trailingIcon = {
                Icon(painterResource(R.drawable.ic_outline_arrow_drop_down_24), "Choose subject", Modifier.size(18.dp))
            },
        )
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            for (choice in listOf(null) + results.subjects) {
                val count = if (choice == null) results.subjectCounts.values.sum() else results.subjectCounts[choice] ?: 0
                DropdownMenuItem(
                    text = { Text("${choice?.title ?: "All subjects"} ($count)") },
                    trailingIcon = if (choice == subject) {
                        { Icon(painterResource(R.drawable.ic_outline_check_24), "Selected") }
                    } else null,
                    onClick = {
                        expanded = false
                        select(choice)
                    },
                )
            }
        }
    }
    if (subject != null) {
        IconButton(onClick = { select(null) }) {
            Icon(painterResource(R.drawable.ic_cancel_24), "Clear subject filter", Modifier.size(20.dp))
        }
    }
}
