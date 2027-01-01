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

package com.nadmm.airports.ui

import androidx.compose.material3.SnackbarDuration
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.yield
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class FeedbackTest {
    private val undo = FeedbackMessage("KTTN removed from favorites", "Undo", "KTTN")
    private val retry = FeedbackMessage("Couldn’t add KSYR to favorites", "Retry", "KSYR")
    private val info = FeedbackMessage("METAR copied")

    @Test fun duplicatesDoNotRestartTheTimeoutOrQueueIdenticalActions() {
        for (message in listOf(info, undo, retry)) {
            assertEquals(Delivery.SHOW, message.delivery(null))
            assertEquals(Delivery.IGNORE, message.copy().delivery(message))
        }
        val copy = FeedbackMessage("No phone app available", "Copy number", "8005550100")
        assertEquals(Delivery.SHOW, copy.copy(target = "8005550101").delivery(copy))
    }

    @Test fun anActionOutlastsRoutineMessagesAndTheLastRemovalOwnsUndo() {
        assertEquals(Delivery.IGNORE, info.delivery(undo))
        assertEquals(Delivery.IGNORE, info.delivery(retry))
        assertEquals(Delivery.AFTER_UNDO, retry.delivery(undo))
        assertEquals(Delivery.SHOW, undo.copy(target = "KJFK").delivery(undo))
        assertEquals(Delivery.SHOW, undo.delivery(info))
        assertEquals(SnackbarDuration.Short, info.duration)
        assertEquals(SnackbarDuration.Long, retry.duration)
        assertEquals(SnackbarDuration.Long, undo.duration)
    }

    @Test fun shortMapActionsFitBesideTheMessageAndLargeTypeGetsASeparateLine() {
        assertFalse(stackFeedbackAction(351.dp, 1f, "Undo"))
        assertFalse(stackFeedbackAction(320.dp, 1f, "Retry"))
        assertTrue(stackFeedbackAction(280.dp, 1f, "Undo"))
        assertTrue(stackFeedbackAction(351.dp, 1.5f, "Undo"))
        assertTrue(stackFeedbackAction(351.dp, 1f, "Copy coordinates"))
        assertFalse(stackFeedbackAction(560.dp, 1.5f, "Copy coordinates"))
        assertFalse(stackFeedbackAction(240.dp, 2f, null))
    }

    @Test fun aCopyWritesOnceAndOnlyConfirmsSuccessBelowAndroid13() = runBlocking {
        var writes = 0
        val write: suspend () -> Unit = {
            yield()
            writes++
        }
        assertEquals("METAR copied", copyFeedback("METAR", 32, write))
        assertEquals(1, writes)
        assertNull(copyFeedback("TAF", 33, write))
        assertEquals(2, writes)
        assertNull(copyFeedback("App version", 37, write))
        assertEquals(3, writes)
    }

    @Test fun aDeniedWriteReportsTheFailureOnEitherSideOfAndroid13() = runBlocking {
        for (sdk in listOf(32, 33, 37)) {
            val message = copyFeedback("NOTAM", sdk) {
                yield()
                throw SecurityException("blocked")
            }
            assertEquals("Clipboard unavailable", message)
        }
    }

    @Test fun copyCancellationPropagatesWithoutReportingFailure() {
        assertThrows(CancellationException::class.java) {
            runBlocking { copyFeedback("TFR", 37) { throw CancellationException() } }
        }
    }

    @Test fun aBlockedExternalActionCanOfferAnotherWayToUseTheContent() {
        assertFalse(tryLaunch { throw SecurityException("blocked") })
        assertTrue(tryLaunch {})
    }
}
