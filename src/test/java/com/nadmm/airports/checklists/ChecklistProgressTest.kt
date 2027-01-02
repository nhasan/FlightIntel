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

import androidx.compose.runtime.saveable.SaverScope
import com.nadmm.airports.checklists.viewer.ChecklistTabState
import com.nadmm.airports.checklists.viewer.Line
import com.nadmm.airports.checklists.viewer.SectionReset
import com.nadmm.airports.checklists.viewer.TabPosition
import com.nadmm.airports.checklists.viewer.checklistTabs
import com.nadmm.airports.checklists.viewer.initiallyOpen
import com.nadmm.airports.checklists.viewer.lines
import com.nadmm.airports.checklists.viewer.nextSection
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ChecklistProgressTest {
    private val normal = SectionKind.NORMAL
    private val emergency = SectionKind.EMERGENCY
    private val first = ChecklistItem("One", "A", false)
    private val second = ChecklistItem("Two", "B", true)
    private val previous = StoredChecklist(1, "Test", "Note", listOf(
        StoredSection(10, normal, "A", listOf(
            StoredItem(21, first, true), StoredItem(22, first, false), StoredItem(23, second, true),
        )),
        StoredSection(11, normal, "A", listOf(StoredItem(24, first, false))),
        StoredSection(12, emergency, "A", listOf(StoredItem(25, first, true))),
    ))

    @Test fun tabsKeepNormalFirstAndPreserveSectionOrderWithinEachKind() {
        val sections = previous.sections.reversed()
        val tabs = checklistTabs(sections)
        assertEquals(listOf("Normal", "Emergency"), tabs.keys.map { it.title })
        assertEquals(sections.drop(1), tabs.getValue(normal))
        assertEquals(sections.take(1), tabs.getValue(emergency))
    }

    @Test fun onlyKindsWithSectionsGetPages() {
        assertTrue(checklistTabs(emptyList()).isEmpty())
        assertEquals(listOf(normal), checklistTabs(previous.sections.take(2)).keys.toList())
        assertEquals(listOf(emergency), checklistTabs(previous.sections.takeLast(1)).keys.toList())
    }

    @Test fun repeatedLinesAndSectionNamesRetainOnlyTheirOwnProgress() {
        val saved = previous.toChecklist().withProgress(previous)
        assertEquals(previous, saved)
        val sections = previous.toChecklist().sections.toMutableList()
        sections[0] = sections[0].copy(items = listOf(second, first, first, first))
        val changed = previous.toChecklist().copy(sections = sections)
            .withProgress(previous)
        assertEquals(listOf(23L, 21L, 22L, -1L), changed.sections.first().items.map { it.id })
        assertEquals(listOf(true, true, false, false), changed.sections.first().items.map { it.checked })
        assertFalse(changed.sections[1].items.single().checked)
        assertTrue(changed.sections[2].items.single().checked)
    }

    @Test fun changesToMemoryFlagResponseSectionOrKindDoNotInheritChecks() {
        val section = previous.toChecklist().sections.first()
        for (replacement in listOf(
            section.copy(items = listOf(first.copy(memory = true))),
            section.copy(items = listOf(first.copy(response = "C"))),
            section.copy(name = "Different"), section.copy(name = "Other", kind = emergency),
        )) {
            val saved = previous.toChecklist().copy(sections = listOf(replacement)).withProgress(previous)
            assertTrue(saved.checkedItems().isEmpty())
        }
    }

    @Test fun previewHasUniqueRowKeysAndNoSavedChecks() {
        val preview = previous.toChecklist().withProgress()
        val keys = lines(preview.sections, preview.sections.map { it.id }.toSet()).map { it.key }
        assertEquals(keys.size, keys.toSet().size)
        assertTrue(preview.checkedItems().isEmpty())
        assertNotEquals(previous.id, preview.id)
    }

    @Test fun segmentedItemPositionsBelongToTheirOwnExpandedSection() {
        val sections = previous.sections.filter { it.kind == normal }
        fun items(vararg open: Long) = lines(sections, open.toSet()).filterIsInstance<Line.Item>()
        val rows = items(10, 11)
        assertEquals(listOf(0, 1, 2, 0), rows.map { it.index })
        assertEquals(listOf(3, 3, 3, 1), rows.map { it.count })
        assertEquals(rows.last(), items(11).single())
        assertEquals(rows.dropLast(1), items(10))
    }

    @Test fun sectionResetAndUndoDoNotChangeOtherSections() {
        val position = TabPosition(setOf(10L), 2, 45, 22)
        val snapshot = SectionReset(normal, previous.checkedItems(10), position)
        val reset = previous.applyChecks(snapshot.checks.mapValues { false })
        assertEquals(setOf(25L), reset.checkedItems().keys)
        assertEquals(previous, reset.applyChecks(snapshot.checks))
        assertTrue(previous.applyChecks(previous.checkedItems().mapValues { false }).checkedItems().isEmpty())
        assertEquals(2, position.indexIn(lines(reset.sections, position.expanded)))
        assertEquals(4, position.indexIn(lines(reset.sections.reversed(), position.expanded)))
    }

    @Test fun normalResumesFirstUnfinishedSectionAndEmergencyStartsCollapsed() {
        val sections = previous.sections.filter { it.kind == normal }
        assertEquals(setOf(10L), initiallyOpen(normal, sections))
        assertEquals(emptySet<Long>(), initiallyOpen(emergency, sections))
        val checked = previous.applyChecks(mapOf(22L to true))
        assertEquals(11L, checked.sections.nextSection()?.id)
        assertNull(checked.applyChecks(mapOf(24L to true)).sections.nextSection())
    }

    @Test fun jumpingByIdOpensTheRightRepeatedNameAndPreservesTheNextNormalItem() {
        val sections = checklistTabs(previous.sections).getValue(normal)
        val state = ChecklistTabState(normal, sections)
        assertTrue(state.followNext)
        state.jumpTo(11, lines(sections, state.expanded))
        assertFalse(state.followNext)
        assertEquals(setOf(10L, 11L), state.expanded)
        assertEquals(4, state.list.firstVisibleItemIndex)
        assertEquals(10L, sections.nextSection()?.id)
        assertEquals(listOf(2, 0), sections.map { it.checkedCount })

        state.jumpTo(10, lines(sections, state.expanded))
        assertEquals(0, state.list.firstVisibleItemIndex)
        assertEquals(setOf(10L, 11L), state.expanded)
        state.advance(previous.applyChecks(mapOf(22L to true)).sections.take(2), 22)
        assertTrue(state.followNext)
        assertEquals(setOf(11L), state.expanded)
    }

    @Test fun emergencyJumpsOpenOnlyRequestedSectionsAndKeepIndependentScrollPositions() {
        val alert = previous.sections.last()
        val sections = listOf(alert, alert.copy(id = 13, items = listOf(StoredItem(26, second, false))))
        val state = ChecklistTabState(emergency, sections)
        assertTrue(state.expanded.isEmpty())
        state.jumpTo(13, lines(sections, state.expanded))
        assertEquals(setOf(13L), state.expanded)
        assertEquals(1, state.list.firstVisibleItemIndex)
        state.sectionList.requestScrollToItem(0, 18)
        val restored = with(ChecklistTabState.saver(emergency, sections)) {
            val saved = checkNotNull(SaverScope { true }.save(state))
            checkNotNull(restore(saved))
        }
        assertEquals(setOf(13L), restored.expanded)
        assertEquals(1, restored.list.firstVisibleItemIndex)
        assertEquals(0, restored.sectionList.firstVisibleItemIndex)
        assertEquals(18, restored.sectionList.firstVisibleItemScrollOffset)
        restored.jumpTo(12, lines(sections, restored.expanded))
        assertEquals(setOf(12L, 13L), restored.expanded)
        assertFalse(restored.followNext)
        assertEquals(18, restored.sectionList.firstVisibleItemScrollOffset)
        restored.reset(sections)
        assertTrue(restored.expanded.isEmpty())
        assertEquals(0, restored.sectionList.firstVisibleItemScrollOffset)
    }

    @Test fun resettingACompletedChecklistOpensTheFirstNormalSectionAgain() {
        val completed = previous.applyChecks(mapOf(22L to true, 24L to true))
        assertTrue(initiallyOpen(normal, completed.sections.filter { it.kind == normal }).isEmpty())
        val cleared = completed.applyChecks(completed.checkedItems().mapValues { false })
        val groups = cleared.sections.groupBy { it.kind }
        assertEquals(setOf(10L), initiallyOpen(normal, groups.getValue(normal)))
        assertTrue(initiallyOpen(emergency, groups.getValue(emergency)).isEmpty())
    }

    @Test fun renamingTheChecklistAndReorderingKindsPreservesTheSectionsAndItems() {
        val original = previous.toChecklist()
        val saved = original.copy(
            name = "Renamed", note = "Revised",
            sections = listOf(original.sections.last()) + original.sections.take(2),
        ).withProgress(previous)
        assertEquals(listOf(12L, 10L, 11L), saved.sections.map { it.id })
        assertEquals(previous.checkedItems(), saved.checkedItems())
        assertEquals(previous.id, saved.id)
    }
}
