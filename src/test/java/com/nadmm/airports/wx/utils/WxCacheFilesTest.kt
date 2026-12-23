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

package com.nadmm.airports.wx.utils

import com.nadmm.airports.wx.metar.Metar
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class WxCacheFilesTest {
    @get:Rule val folder = TemporaryFolder()
    private val metar = Metar(stationId = "KAAA", observationTime = 1_780_000_000_000L,
        rawText = "METAR KAAA", isValid = true, flightCategory = "VFR")

    @Test
    fun missingFileReadsAsNothing() {
        assertNull(readJsonOrNull<Metar>(folder.root.resolve("absent.json")))
    }

    @Test
    fun emptyFileIsDiscardedInsteadOfCrashing() {
        val file = folder.newFile("metar_KAAA.json")
        assertNull(readJsonOrNull<Metar>(file))
        assertFalse(file.exists())
    }

    @Test
    fun truncatedFileIsDiscardedInsteadOfCrashing() {
        val file = folder.newFile("metar_KAAA.json").apply { writeText("""{"stationId":"KA""") }
        assertNull(readJsonOrNull<Metar>(file))
        assertFalse(file.exists())
    }

    @Test
    fun writtenObjectReadsBackWithoutLeavingTemporaryFile() {
        val file = folder.root.resolve("metar_KAAA.json")
        writeJson(file, metar)
        writeJson(file, metar.copy(rawText = "METAR KAAA 2"))
        val read = readJsonOrNull<Metar>(file)
        assertEquals("KAAA", read?.stationId)
        assertEquals("METAR KAAA 2", read?.rawText)
        assertEquals(listOf("metar_KAAA.json"), folder.root.list()?.toList())
    }
}
