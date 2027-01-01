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

package com.nadmm.airports.notams

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Test
import java.io.IOException
import java.net.SocketTimeoutException
import java.net.UnknownHostException

class NotamFailureTest {
    @Test fun malformedArraysCannotReplaceAReadableCache() {
        fun parse(json: String) = NotamParser.parse(json.byteInputStream())
        assertEquals(emptyList<Notam>(), parse("[]"))
        assertEquals("RWY 10 CLSD", parse("""[{"text":"RWY 10 CLSD"}]""").single().text)
        for (input in listOf("[null]", """[{"text":"RWY 10 CLSD"}]{}""", "[{")) {
            assertThrows(input, Exception::class.java) { parse(input) }
        }
    }

    @Test fun connectionAndTimeoutHaveSpecificGuidanceWithoutLeakingTechnicalDetails() {
        assertEquals("Check your internet connection and try again.", notamFailure(UnknownHostException()))
        assertEquals("The NOTAM service took too long to respond.", notamFailure(SocketTimeoutException()))
        assertFalse(notamFailure(IOException("private/path/NOTAM.part")).contains("private"))
    }
}
