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
import kotlinx.coroutines.CoroutineScope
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
    val failed: Set<ScratchPadTemplate> = emptySet(),
    val previous: Set<ScratchPadTemplate> = emptySet(),
) {
    val retryable get() = template.takeIf { it in failed } ?: failed.firstOrNull()
    val unacknowledged get() = template.takeIf { it in previous } ?: previous.firstOrNull()

    fun saved(template: ScratchPadTemplate, success: Boolean) = copy(
        failed = if (success) failed - template else failed + template,
        previous = previous - template,
    )
}

/** Own all three pads for this visit, including their undo histories and any temporary ink. */
internal class ScratchPadViewModel(application: Application) : AndroidViewModel(application) {
    private val repository = ScratchPadRepository(application)
    private val pads = mutableMapOf<ScratchPadTemplate, ScratchPad>()
    private val mutableState = MutableStateFlow(ScratchPadState(repository.selected))
    val state = mutableState.asStateFlow()
    private var loading: Job? = null
    private val autosave = PadAutosave(viewModelScope, ::save)

    init {
        viewModelScope.launch {
            val previous = repository.previousFailures()
            mutableState.value = state.value.copy(previous = previous)
        }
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
        mutableState.value = state.value.copy(template = template, pad = pad, revision = pad?.strokes?.revision ?: 0)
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
        autosave.schedule(pad)
    }

    fun flush() = autosave.flush(pads.values)

    fun retry(template: ScratchPadTemplate) {
        pads[template]?.let(autosave::submit)
    }

    fun acknowledge(template: ScratchPadTemplate) {
        if (template !in state.value.previous) return
        repository.acknowledge(template)
        mutableState.value = state.value.copy(previous = state.value.previous - template)
    }

    private fun save(pad: ScratchPad, revision: Long) {
        repository.save(pad) { success ->
            if (pad.saves.complete(revision, success) && viewModelScope.isActive) {
                mutableState.value = state.value.saved(pad.template, success)
            }
        }
    }
}

/** Only the idle delay belongs to the entry. A flush queues committed changes even as the entry closes. */
internal class PadAutosave(private val scope: CoroutineScope, private val write: (ScratchPad, Long) -> Unit) {
    private var idle: Job? = null

    fun schedule(pad: ScratchPad) {
        if (pad.temporary) return
        idle?.cancel()
        idle = scope.launch {
            delay(750)
            submit(pad)
        }
    }

    fun flush(pads: Collection<ScratchPad>) {
        idle?.cancel()
        idle = null
        pads.forEach(::submit)
    }

    fun submit(pad: ScratchPad) {
        val revision = pad.strokes.revision
        if (pad.saves.submit(revision)) write(pad, revision)
    }
}
