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

import android.database.sqlite.SQLiteException
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.nadmm.airports.checklists.ChecklistRepository
import com.nadmm.airports.checklists.SectionKind
import com.nadmm.airports.checklists.StoredChecklist
import com.nadmm.airports.checklists.StoredSection
import com.nadmm.airports.checklists.applyChecks
import com.nadmm.airports.checklists.checkedItems
import kotlinx.coroutines.launch

internal class SectionReset(
    val kind: SectionKind,
    val checks: Map<Long, Boolean>,
    val position: TabPosition,
)

internal class ChecklistViewModel(val id: Long, private val repository: ChecklistRepository) : ViewModel() {
    private var revision = -1L
    val failed = repository.failed
    var checklist by mutableStateOf<StoredChecklist?>(null)
        private set
    var loading by mutableStateOf(false)
        private set
    var readFailed by mutableStateOf(false)
        private set
    var missing by mutableStateOf(false)
        private set
    var undo by mutableStateOf<SectionReset?>(null)
        private set

    fun refresh() {
        val version = repository.revision
        if (loading || (revision == version && checklist != null)) return
        undo = null
        loading = true
        readFailed = false
        viewModelScope.launch {
            try {
                checklist = repository.load(id)
                missing = checklist == null
                revision = version
            } catch (_: SQLiteException) {
                readFailed = true
            } finally {
                loading = false
            }
        }
    }

    fun retry() {
        viewModelScope.launch {
            try {
                repository.retry(id)
            } catch (_: SQLiteException) {
                // The unsaved changes and Retry remain visible until the write succeeds.
            }
        }
    }

    fun toggle(itemId: Long, checked: Boolean) = update(mapOf(itemId to checked))

    fun resetSection(id: Long, kind: SectionKind, position: TabPosition) {
        val checks = checklist?.checkedItems(id).orEmpty()
        if (checks.isEmpty()) return
        update(checks.mapValues { false })
        undo = SectionReset(kind, checks, position)
    }

    fun finishUndo(reset: SectionReset, restore: Boolean) {
        if (reset !== undo) return
        if (restore) update(reset.checks) else undo = null
    }

    fun resetAll(): Map<SectionKind, List<StoredSection>> {
        update(checklist?.checkedItems().orEmpty().mapValues { false })
        // The old sections may all be complete. Pick the first open section after clearing them.
        return checklist?.sections.orEmpty().groupBy { it.kind }
    }

    private fun update(changes: Map<Long, Boolean>) {
        val current = checklist ?: return
        undo = null
        if (changes.isEmpty()) return
        checklist = current.applyChecks(changes)
        repository.record(id, changes)
    }
}
