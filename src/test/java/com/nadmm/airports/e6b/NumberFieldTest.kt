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

package com.nadmm.airports.e6b

import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.clearText
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.foundation.text.input.toTextFieldBuffer
import androidx.compose.ui.text.input.KeyboardType
import com.nadmm.airports.ui.LimitNumberLength
import com.nadmm.airports.ui.NumberKeys
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Test

class NumberFieldTest {
    private fun paste(text: String): String {
        val buffer = TextFieldState().toTextFieldBuffer()
        buffer.append(text)
        with(LimitNumberLength) { buffer.transformInput() }
        return buffer.toString()
    }

    @Test fun signedKeyboardsAllowIntermediateValuesAndKeepInvalidPastesVisible() {
        assertEquals(KeyboardType.NumberSigned, NumberKeys.SignedWhole.keyboard)
        assertEquals(KeyboardType.DecimalSigned, NumberKeys.SignedDecimal.keyboard)
        for (text in listOf("-", "+", ".", "−3.5", "12..5", "12 ft")) assertEquals(text, paste(text))
        assertEquals(-3.5, parseNumber(paste("−3.5"), NumberKeys.SignedDecimal))
        assertNull(parseNumber(paste("12 ft"), NumberKeys.Whole))
    }

    @Test fun aLongPasteCannotCalculateWithAnOtherwiseValidPrefix() {
        val prefix = "0".repeat(62) + "15"
        assertEquals(15.0, parseNumber(paste(prefix), NumberKeys.Whole))
        val limited = paste(prefix + "0".repeat(500))
        assertEquals(prefix + "…", limited)
        assertNull(parseNumber(limited, NumberKeys.Whole))
        assertEquals("", Conversion().enter(limited).result)
    }

    @Test fun switchingUnitsBeforeCollectionKeepsSpeedAndDiscardsTheOldGradient() {
        val tool = E6bMenus.climbRate
        val saved = E6bWork()
        val editor = E6bEditor(saved)
        val gradient = editor.field(tool, 0, saved)
        gradient.setTextAndPlaceCursorAtEnd("500")
        editor.field(tool, 1, saved).setTextAndPlaceCursorAtEnd("120")
        val switched = editor.read(saved).usePercent(true)
        editor.show(tool, switched)
        assertEquals(listOf("", "120"), editor.read(switched).texts(tool))
        assertFalse(gradient.undoState.canUndo)
        gradient.setTextAndPlaceCursorAtEnd("5")
        gradient.clearText()
        editor.show(tool, switched.usePercent(false))
        assertFalse(gradient.undoState.canUndo)
    }

    @Test fun swappingThenResettingAndUndoingBeforeCollectionPreservesTheOriginalAmount() {
        val tool = E6bMenus.converter
        val saved = E6bWork()
        val editor = E6bEditor(saved)
        editor.amount.setTextAndPlaceCursorAtEnd("120.000000123")
        val swapped = saved.copy(conversion = editor.read(saved).conversion.swap())
        editor.show(tool, swapped)
        val beforeReset = editor.read(swapped)
        val reset = beforeReset.reset(tool)
        editor.show(tool, reset)
        assertEquals("", editor.amount.text.toString())
        editor.show(tool, beforeReset)
        assertEquals(swapped.conversion.input, editor.amount.text.toString())
        assertEquals("120.000000123", editor.read(beforeReset).conversion.swap().input)
        editor.amount.setTextAndPlaceCursorAtEnd("42")
        val temperature = beforeReset.copy(conversion = editor.read(beforeReset).conversion.select("Temperature"))
        editor.show(tool, temperature)
        assertEquals("", editor.read(temperature).conversion.input)
        assertFalse(editor.amount.undoState.canUndo)
    }
}
