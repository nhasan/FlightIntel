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

package com.nadmm.airports.scratchpad

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.nadmm.airports.utils.UiUtils.showToast
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

internal data class ScratchPadState(
    val template: ScratchPadTemplate,
    val pad: ScratchPad? = null,
    val tool: PadTool = PadTool.DRAW,
    val revision: Long = 0,
    val saveFailed: Boolean = false,
)

/** Own all three pads for this visit, including their undo histories and any temporary ink. */
internal class ScratchPadViewModel(application: Application) : AndroidViewModel(application) {
    private val repository = ScratchPadRepository(application)
    private val pads = mutableMapOf<ScratchPadTemplate, ScratchPad>()
    private val mutableState = MutableStateFlow(ScratchPadState(repository.selected))
    val state = mutableState.asStateFlow()
    private var loading: Job? = null
    private var autosave: Job? = null

    init {
        open(state.value.template)
    }

    fun select(template: ScratchPadTemplate) {
        if (template == state.value.template) return
        flush()
        repository.selected = template
        open(template)
    }

    private fun open(template: ScratchPadTemplate) {
        loading?.cancel()
        val pad = pads[template]
        mutableState.value = ScratchPadState(
            template, pad, state.value.tool, revision = pad?.strokes?.revision ?: 0,
            saveFailed = pad?.saves?.failed == true,
        )
        if (pad == null) loading = viewModelScope.launch {
            val loaded = repository.load(template)
            pads[template] = loaded
            mutableState.value = state.value.copy(pad = loaded)
        }
    }

    fun choose(tool: PadTool) {
        mutableState.value = state.value.copy(tool = tool)
    }

    fun undo() = edit { undo() }
    fun redo() = edit { redo() }
    fun clear() = edit { clear() }

    private inline fun edit(action: ScratchPadStrokes.() -> Unit) {
        val pad = state.value.pad ?: return
        val before = pad.strokes.revision
        pad.strokes.action()
        if (pad.strokes.revision != before) changed(pad)
    }

    fun changed(pad: ScratchPad) {
        if (pad !== state.value.pad) return
        mutableState.value = state.value.copy(revision = pad.strokes.revision)
        if (pad.temporary) return
        autosave?.cancel()
        autosave = viewModelScope.launch {
            delay(750)
            save(pad)
        }
    }

    /** Bypass the idle delay when leaving, switching templates or retrying a failed save. */
    fun flush() {
        autosave?.cancel()
        pads.values.forEach(::save)
    }

    private fun save(pad: ScratchPad) {
        val revision = pad.strokes.revision
        if (!pad.saves.submit(revision)) return
        repository.save(pad) { success ->
            pad.saves.complete(revision, success)
            if (state.value.pad === pad && viewModelScope.isActive) {
                mutableState.value = state.value.copy(saveFailed = pad.saves.failed)
            } else if (pad.saves.failed) {
                // A final write can finish after leaving this page, with no visible Retry button.
                showToast(getApplication(), "Unable to save the ${pad.template.title} pad")
            }
        }
    }
}
