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

package com.nadmm.airports.checklists.viewer

import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.setValue
import com.nadmm.airports.checklists.SectionKind
import com.nadmm.airports.checklists.StoredItem
import com.nadmm.airports.checklists.StoredSection

/** Normal precedes Emergency even when an imported checklist starts with emergency sections. */
internal fun checklistTabs(sections: List<StoredSection>): Map<SectionKind, List<StoredSection>> =
    sections.groupByTo(sortedMapOf(), StoredSection::kind)

internal sealed interface Line {
    val key: Long
    data class Header(val section: StoredSection) : Line {
        override val key get() = -section.id
    }
    data class Item(val item: StoredItem, val index: Int, val count: Int) : Line {
        override val key get() = item.id
    }
}

internal fun lines(sections: List<StoredSection>, expanded: Set<Long>): List<Line> = buildList {
    for (section in sections) {
        add(Line.Header(section))
        if (section.id in expanded) {
            section.items.forEachIndexed { i, item -> add(Line.Item(item, i, section.items.size)) }
        }
    }
}

internal fun List<StoredSection>.nextSection() = firstOrNull { section -> section.items.any { !it.checked } }

internal fun initiallyOpen(kind: SectionKind, sections: List<StoredSection>) =
    if (kind == SectionKind.NORMAL) setOfNotNull(sections.nextSection()?.id) else emptySet()

internal data class TabPosition(val expanded: Set<Long>, val index: Int, val offset: Int, val anchor: Long?) {
    fun indexIn(rows: List<Line>): Int =
        rows.indexOfFirst { it.key == anchor }.takeIf { it >= 0 } ?: index.coerceAtMost(rows.size)
}

/** One position per kind. Row IDs survive checklist edits and reordering. */
internal class ChecklistTabState(
    private val kind: SectionKind,
    sections: List<StoredSection>,
    restored: TabPosition? = null,
    val sectionList: LazyListState = LazyListState(),
) {
    var expanded by mutableStateOf(restored?.expanded ?: initiallyOpen(kind, sections))
    private val first = restored?.indexIn(lines(sections, expanded)) ?: 0
    val list = LazyListState(first, restored?.offset ?: 0)
    var followNext by mutableStateOf(restored == null && kind == SectionKind.NORMAL)

    fun position() = TabPosition(
        expanded, list.firstVisibleItemIndex, list.firstVisibleItemScrollOffset,
        list.layoutInfo.visibleItemsInfo.firstOrNull { it.index == list.firstVisibleItemIndex }?.key as? Long,
    )

    fun jumpTo(sectionId: Long, rows: List<Line>) {
        // Expanding a section only adds rows after its header.
        val header = rows.indexOfFirst { it is Line.Header && it.section.id == sectionId }
        if (header < 0) return
        followNext = false
        expanded += sectionId
        list.requestScrollToItem(header)
    }

    fun reset(sections: List<StoredSection>) {
        expanded = initiallyOpen(kind, sections)
        followNext = kind == SectionKind.NORMAL
        list.requestScrollToItem(0)
        sectionList.requestScrollToItem(0)
    }

    fun restore(position: TabPosition, sections: List<StoredSection>) {
        expanded = position.expanded
        followNext = false
        list.requestScrollToItem(position.indexIn(lines(sections, expanded)), position.offset)
    }

    fun advance(sections: List<StoredSection>, itemId: Long) {
        if (kind != SectionKind.NORMAL) return
        val section = sections.firstOrNull { group -> group.items.any { it.id == itemId } } ?: return
        if (section.items.all { it.checked }) expanded -= section.id
        val next = sections.nextSection() ?: return
        expanded += next.id
        followNext = true
    }

    companion object {
        fun saver(kind: SectionKind, sections: List<StoredSection>) = listSaver<ChecklistTabState, Any>(
            save = {
                val position = it.position()
                listOf(
                    position.expanded.toLongArray(), position.index, position.offset, position.anchor ?: 0L,
                    it.sectionList.firstVisibleItemIndex, it.sectionList.firstVisibleItemScrollOffset,
                )
            },
            restore = { values ->
                ChecklistTabState(
                    kind, sections,
                    TabPosition((values[0] as LongArray).toSet(), values[1] as Int, values[2] as Int, values[3] as Long),
                    // Earlier viewer states contained only the checklist rows.
                    LazyListState(values.getOrNull(4) as? Int ?: 0, values.getOrNull(5) as? Int ?: 0),
                )
            },
        )
    }
}
