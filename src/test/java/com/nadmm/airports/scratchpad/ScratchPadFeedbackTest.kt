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

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ScratchPadFeedbackTest {
    private val atis = ScratchPadTemplate.ATIS
    private val blank = ScratchPadTemplate.BLANK

    @Test fun aLateFailureNamesThePadEvenAfterSwitchingTemplates() {
        var state = ScratchPadState(blank).saved(atis, success = false)
        assertEquals(atis, state.retryable)
        state = state.saved(blank, success = false)
        assertEquals(blank, state.retryable)
        assertEquals(atis, state.copy(template = atis).retryable)
        state = state.saved(blank, success = true)
        assertEquals(atis, state.retryable)
        assertNull(state.saved(atis, success = true).retryable)
    }

    @Test fun aPreviousVisitHasNoLiveEditToRetryAndANewSaveClearsOnlyItsOwnWarning() {
        val restored = ScratchPadState(blank, previous = setOf(atis, blank))
        assertNull(restored.retryable)
        assertEquals(blank, restored.unacknowledged)
        val failure = restored.saved(blank, success = false)
        assertEquals(blank, failure.retryable)
        assertEquals(atis, failure.unacknowledged)
        assertEquals(setOf(atis), restored.saved(blank, success = true).previous)
    }

    @Test fun aLateWriteDoesNotPutBackAnOldFailureOrDismissANewerOne() {
        val saves = PadSaveState(temporary = false)
        assertTrue(saves.submit(1))
        assertTrue(saves.submit(2))
        assertFalse(saves.complete(1, success = false))
        assertTrue(saves.complete(2, success = false))
        assertFalse(saves.complete(1, success = true))
        assertTrue(saves.failed)
        assertTrue(saves.submit(2))
        assertTrue(saves.complete(2, success = true))
        assertFalse(saves.failed)
        assertFalse(PadSaveState(temporary = true).submit(1))
    }
}
