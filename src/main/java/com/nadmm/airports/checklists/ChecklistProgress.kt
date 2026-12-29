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

package com.nadmm.airports.checklists

/** A repeated line belongs to one occurrence, even when several lines have identical text. */
internal fun Checklist.withProgress(previous: StoredChecklist? = null): StoredChecklist {
    val sectionsByName = previous?.sections.orEmpty().byOccurrence { it.kind to it.name }
    var nextItem = -1L
    return StoredChecklist(previous?.id ?: -1L, name, note, sections.mapIndexed { index, section ->
        val old = sectionsByName[section.kind to section.name]?.removeFirstOrNull()
        val byItem = old?.items.orEmpty().byOccurrence { it.item }
        val items = section.items.map { item ->
            byItem[item]?.removeFirstOrNull() ?: StoredItem(nextItem--, item, false)
        }
        StoredSection(old?.id ?: -1L - index, section.kind, section.name, items)
    })
}

private inline fun <T, K> List<T>.byOccurrence(key: (T) -> K): Map<K, ArrayDeque<T>> =
    groupBy(key).mapValues { [_, values] -> ArrayDeque(values) }

internal fun StoredChecklist.applyChecks(changes: Map<Long, Boolean>): StoredChecklist {
    if (changes.isEmpty()) return this
    return copy(sections = sections.map { section ->
        if (section.items.none { it.id in changes }) section
        else section.copy(items = section.items.map { item ->
            changes[item.id]?.let { item.copy(checked = it) } ?: item
        })
    })
}

/** Snapshot just the affected items for a reset and its inverse. */
internal fun StoredChecklist.checkedItems(sectionId: Long? = null): Map<Long, Boolean> = buildMap {
    for (section in sections) {
        if (sectionId != null && section.id != sectionId) continue
        for (item in section.items) if (item.checked) put(item.id, true)
    }
}
