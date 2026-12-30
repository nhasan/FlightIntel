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

package com.nadmm.airports.scratchpad

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.yield
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PadAutosaveTest {
    private fun ScratchPad.draw() = strokes.add(Stroke(floatArrayOf(10f, 10f, 20f, 30f), 2f))

    @Test fun leavingBeforeIdleSubmitsOnlyTheLatestCommittedInkOnce() = runBlocking {
        val pad = ScratchPad(ScratchPadTemplate.ATIS)
        val writes = mutableListOf<Pair<Long, String>>()
        val autosave = PadAutosave(this) { page, revision -> writes += revision to page.strokes.save() }
        repeat(2) {
            pad.draw()
            autosave.schedule(pad)
            yield()
        }
        assertTrue(writes.isEmpty())
        val ink = pad.strokes.save()
        pad.strokes.startErase()
        assertTrue(pad.strokes.eraseAt(10f, 10f, 2f))
        autosave.flush(listOf(pad))
        pad.strokes.cancelErase()
        autosave.flush(listOf(pad))
        assertEquals(listOf(2L to ink), writes)
        assertTrue(pad.strokes.undo())
        assertTrue(pad.strokes.canRedo)
        autosave.flush(listOf(pad))
        assertEquals(listOf(2L, 3L), writes.map { it.first })
        assertTrue(pad.strokes.canRedo)
    }

    @Test fun aFlushWhileAnIdleSaveIsPendingDoesNotResubmitUntilFailure() = runBlocking {
        val pad = ScratchPad(ScratchPadTemplate.CLEARANCE)
        val idle = CompletableDeferred<Unit>()
        val writes = mutableListOf<Long>()
        val autosave = PadAutosave(this) { _, revision ->
            writes += revision
            idle.complete(Unit)
        }
        pad.draw()
        autosave.schedule(pad)
        withTimeout(5_000) { idle.await() }
        autosave.flush(listOf(pad))
        assertEquals(listOf(1L), writes)
        assertTrue(pad.saves.complete(1, success = false))
        autosave.submit(pad)
        assertTrue(pad.saves.complete(1, success = true))
        autosave.flush(listOf(pad))
        assertEquals(listOf(1L, 1L), writes)
    }

    @Test fun closingTheEntryFlushesAllChangedPadsWithoutWritingTemporaryInk() {
        val entry = Job()
        val writes = mutableListOf<ScratchPadTemplate>()
        val autosave = PadAutosave(CoroutineScope(entry)) { pad, _ -> writes += pad.template }
        val pads = ScratchPadTemplate.entries.map { template ->
            ScratchPad(template, temporary = template == ScratchPadTemplate.ATIS).also { it.draw() }
        }
        entry.cancel()
        assertFalse(entry.isActive)
        autosave.flush(pads)
        assertEquals(listOf(ScratchPadTemplate.BLANK, ScratchPadTemplate.CLEARANCE), writes)
    }
}
