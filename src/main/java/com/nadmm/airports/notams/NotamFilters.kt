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
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.nadmm.airports.ui.ChoiceChipHorizontalPadding
import com.nadmm.airports.ui.FilterChipRow
import com.nadmm.airports.ui.FilterChoice
import com.nadmm.airports.ui.FilterMenuChip
import com.nadmm.airports.ui.FlightIntelChoiceChip
import com.nadmm.airports.ui.FlightIntelChoiceChipRow
import com.nadmm.airports.ui.FlightIntelToggleChip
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

    fun subjectChoices() = buildList<FilterChoice<NotamSubject>> {
        add(FilterChoice.all(subjectCounts.values.sum()))
        for (subject in subjects) add(FilterChoice(subject, subject.title, subjectCounts[subject] ?: 0))
    }

    /** A truly empty feed has nothing to narrow. Always leave a way to undo the current choices. */
    fun showFilters(preview: Boolean) = index.current.isNotEmpty() || preview || term.isNotBlank() || filters.applied

    fun jumpTo(key: String, folded: Set<String>): NotamJump? = jump(folded) { _, items ->
        val row = items.indexOfFirst { it.identified && it.key == key }
        if (row >= 0) row + 1 else null
    }

    fun jumpTo(subject: NotamSubject, folded: Set<String>): NotamJump? = jump(folded) { candidate, _ ->
        if (candidate == subject) 0 else null
    }

    /** Both layouts reserve item zero for controls. Only expanded groups contribute card rows. */
    private inline fun jump(
        folded: Set<String>, offset: (NotamSubject, List<NotamItem>) -> Int?,
    ): NotamJump? {
        var heading = 1
        for ((val subject = key, val items = value) in groups) {
            offset(subject, items)?.let { return NotamJump(heading + it, folded - subject.name) }
            heading++
            if (subject.name !in folded) heading += items.size
        }
        return null
    }
}

internal data class NotamJump(val index: Int, val folded: Set<String>)

@Composable
internal fun NotamFilterBar(
    results: NotamResults, select: (NotamFilters) -> Unit, resetAll: () -> Unit,
    timeChips: @Composable () -> Unit, inPane: Boolean,
) {
    val filters = results.filters
    val statusChips = @Composable {
        FlightIntelChoiceChipRow {
            for (status in NotamFilter.entries) {
                val selected = filters.status == status
                val reset = selected && status == NotamFilter.ALL
                FlightIntelChoiceChip(
                    "${status.label} ${results.statusCounts.getValue(status)}", selected,
                    horizontalPadding = if (inPane) 10.dp else ChoiceChipHorizontalPadding,
                    reselectLabel = if (reset) "Reset search, filters, preview and groups" else null,
                ) {
                    if (reset) resetAll() else select(filters.copy(status = status))
                }
            }
        }
    }
    val changes = @Composable {
        NoticeChangeChips(results.changeCounts, filters.changes) { select(filters.copy(changes = it)) }
    }
    val choices = @Composable {
        FlightIntelToggleChip("Closures & outages ${results.seriousCount}", filters.serious) {
            select(filters.copy(serious = !filters.serious))
        }
        if (results.subjects.size > 1 || filters.subject != null) {
            FilterMenuChip(
                title = "Subject", value = filters.subject, label = NotamSubject::title,
                onSelect = { select(filters.copy(subject = it)) },
                revealSelection = false, choices = results::subjectChoices,
            )
        }
    }
    val clear: (() -> Unit)? = if (filters.applied && results.groups.isNotEmpty()) {
        { select(NotamFilters()) }
    } else null
    if (inPane) {
        Row(Modifier.fillMaxWidth().heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("Filters", Modifier.weight(1f).semantics { heading() }, style = MaterialTheme.typography.titleMedium)
            if (clear != null) TextButton(onClick = clear) { Text("Clear filters") }
        }
        FilterChipRow(horizontalPadding = 0.dp) { timeChips() }
        FilterChipRow(horizontalPadding = 0.dp) { statusChips() }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (results.showChanges) changes()
            choices()
        }
        return
    }
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val wide = maxWidth >= 600.dp * LocalDensity.current.fontScale.coerceAtLeast(1f)
        Column {
            FilterChipRow(clear = clear.takeUnless { wide || results.showChanges }) {
                timeChips()
                if (wide) statusChips()
            }
            if (!wide) FilterChipRow { statusChips() }
            if (!wide && results.showChanges) FilterChipRow(clear = clear) { changes() }
            // Scroll only the horizontal row. A request to move the whole sticky header
            // into view can pull on the refresh container above the list.
            val scroll = rememberScrollState()
            LaunchedEffect(filters.subject, scroll.maxValue) {
                if (filters.subject != null) scroll.scrollTo(scroll.maxValue)
            }
            FilterChipRow(clear = clear.takeIf { wide }, scroll = scroll) {
                if (wide && results.showChanges) changes()
                choices()
            }
        }
    }
}
