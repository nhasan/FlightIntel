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

package com.nadmm.airports.clocks

import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.foundation.text.input.toTextFieldBuffer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class DurationEditorTest {
    @Test fun rejectTheWholePasteButKeepTwoDigitsForRangeValidation() {
        fun paste(text: String): String {
            val buffer = TextFieldState("15").toTextFieldBuffer()
            buffer.replace(0, buffer.length, text)
            with(DurationDigits) { buffer.transformInput() }
            return buffer.toString()
        }
        for (text in listOf("012", "1a", "-1", "1 ", "٥", "3\n")) assertEquals("15", paste(text))
        for (text in listOf("", "0", "7", "01", "59", "60", "99")) assertEquals(text, paste(text))
        assertFalse(DurationInput(seconds = paste("60")).valid)
    }

    @Test fun paddingNeverChangesTheRawEdit() {
        for ([raw, shown] in listOf("" to "00", "5" to "05", "02" to "02", "99" to "99")) {
            val field = TextFieldState(raw)
            val buffer = field.toTextFieldBuffer()
            with(DurationPadding) { buffer.transformOutput() }
            assertEquals(shown, buffer.toString())
            assertEquals(raw, field.text.toString())
        }
    }

    @Test fun restoredEditsPresetsAndClearUseTheLatestPairOfFields() {
        val partial = DurationInput("", "7")
        val editor = DurationEditor(partial)
        assertEquals(partial, editor.input)
        editor.minutes.setTextAndPlaceCursorAtEnd("2")
        editor.seconds.setTextAndPlaceCursorAtEnd("13")
        assertEquals(133, editor.input.totalSeconds)
        editor.input = DurationInput.fromSeconds(90)
        assertEquals(DurationInput("1", "30"), editor.input)
        editor.input = DurationInput()
        assertEquals(DurationInput(), editor.input)
    }
}
