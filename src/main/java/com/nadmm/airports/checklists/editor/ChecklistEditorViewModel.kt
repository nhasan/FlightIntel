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

package com.nadmm.airports.checklists.editor

import android.database.sqlite.SQLiteException
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.text.TextRange
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.nadmm.airports.checklists.Checklist
import com.nadmm.airports.checklists.ChecklistError
import com.nadmm.airports.checklists.ChecklistFormat
import com.nadmm.airports.checklists.ChecklistRepository
import com.nadmm.airports.checklists.ChecklistRoute
import com.nadmm.airports.checklists.withProgress
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

internal data class Validation(
    val text: String,
    val checklist: Checklist?,
    val errors: List<ChecklistError>,
) {
    val preview = checklist?.withProgress()
    val summary: String = checklist?.let {
        val sections = it.sections.size
        val items = it.sections.sumOf { section -> section.items.size }
        val sectionText = if (sections == 1) "1 section" else "$sections sections"
        val itemText = if (items == 1) "1 item" else "$items items"
        "$sectionText · $itemText"
    }.orEmpty()

    companion object {
        fun check(text: String): Validation {
            if (text.isBlank()) return Validation(text, null, emptyList())
            val result = ChecklistFormat.parse(text)
            return Validation(text, result.checklist, result.errors)
        }
    }
}

/** Match the parser's one-based line numbers, including documents written with CRLF. */
internal fun lineSelection(text: CharSequence, number: Int): TextRange {
    var line = 1
    var start = 0
    while (line < number && start < text.length) {
        when (text[start++]) {
            '\n' -> line++
            '\r' -> {
                if (text.getOrNull(start) == '\n') start++
                line++
            }
        }
    }
    var end = start
    while (end < text.length && text[end] != '\n' && text[end] != '\r') end++
    return TextRange(start, end)
}

internal class ChecklistEditorViewModel(
    private val route: ChecklistRoute.Editor,
    private val repository: ChecklistRepository,
    private val saved: SavedStateHandle,
) : ViewModel() {
    val action = when {
        route.id != null -> "Edit"
        route.imported -> "Import"
        else -> "New"
    }
    var field by mutableStateOf<TextFieldState?>(null)
        private set
    private var original = ""
    private var lastDraft: String? = null
    private var closed = false
    private var result by mutableStateOf<Validation?>(null)
    val validation get() = result?.takeIf { it.text.contentEquals(field?.text) }
    val hasChanges get() = field?.let { !original.contentEquals(it.text) } == true
    val canSave get() = !saving && hasChanges && validation?.checklist != null
    var saving by mutableStateOf(false)
        private set
    var savedId by mutableStateOf(saved.get<Long>("result"))
        private set
    var missing by mutableStateOf(false)
        private set
    var readFailed by mutableStateOf(false)
        private set
    var draftFailed by mutableStateOf(false)
        private set
    var saveFailed by mutableStateOf(false)
        private set

    init {
        if (savedId == null) load()
    }

    fun load() {
        readFailed = false
        viewModelScope.launch {
            try {
                if (route.id != null) {
                    val stored = repository.text(route.id)
                    if (stored == null) {
                        missing = true
                        return@launch
                    }
                    original = stored
                }
                val draft = repository.drafts.read(route.draft)
                if (draft == null && (route.imported || saved.get<Boolean>("changed") == true)) {
                    throw IOException("Draft missing")
                }
                val initial = draft ?: original
                lastDraft = initial
                val start = (saved.get<Int>("start") ?: 0).coerceIn(0, initial.length)
                val end = (saved.get<Int>("end") ?: start).coerceIn(0, initial.length)
                val state = TextFieldState(initial, TextRange(start, end))
                field = state
                observe(state)
            } catch (_: SQLiteException) {
                readFailed = true
            } catch (_: IOException) {
                readFailed = true
            }
        }
    }

    private fun observe(state: TextFieldState) {
        viewModelScope.launch {
            snapshotFlow { state.selection }.collect { selection ->
                saved["start"] = selection.start
                saved["end"] = selection.end
            }
        }
        viewModelScope.launch {
            snapshotFlow { state.text.toString() }.collectLatest { text ->
                saveFailed = false
                saved["changed"] = text != original
                if (lastDraft != text) {
                    delay(250)
                    flush()
                }
                result = withContext(Dispatchers.Default) { Validation.check(text) }
            }
        }
    }

    fun flush() {
        val text = field?.text?.toString() ?: return
        if (closed || (text == lastDraft && !draftFailed)) return
        lastDraft = text
        val pending = repository.drafts.write(route.draft, text)
        viewModelScope.launch {
            try {
                pending.await()
                if (lastDraft == text) draftFailed = false
            } catch (_: IOException) {
                if (lastDraft == text) draftFailed = true
            }
        }
    }

    fun save() {
        if (!canSave) return
        val validated = validation?.checklist ?: return
        saving = true
        saveFailed = false
        viewModelScope.launch {
            try {
                val id = repository.save(route.id, validated)
                saved["result"] = id
                savedId = id
                discard()
            } catch (_: SQLiteException) {
                saving = false
                saveFailed = true
            }
        }
    }

    fun discard() {
        if (!closed) {
            closed = true
            repository.drafts.discard(route.draft)
        }
    }

    override fun onCleared() {
        // A clean predictive Back can pop the entry without using the toolbar.
        discard()
    }
}
