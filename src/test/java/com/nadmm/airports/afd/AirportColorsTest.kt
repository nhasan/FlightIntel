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

package com.nadmm.airports.afd

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import com.nadmm.airports.afd.map.AirportMarker
import com.nadmm.airports.afd.map.AirportSymbolRenderer
import com.nadmm.airports.ui.FlightIntelDarkColors
import com.nadmm.airports.ui.FlightIntelLightColors
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AirportColorsTest {
    private val fallbacks = listOf(FlightIntelLightColors.onSurface, FlightIntelDarkColors.onSurface, Color.DarkGray)
    private val field = AirportListDataModel(
        siteNumber = "123A", icao = "KZZZ", faa = "ZZZ", name = "Alpine", city = "Example",
        state = "CA", use = "PU", tower = "Y", status = "O", elevation = 321f,
        ctaf = "", unicom = "", fuel = "",
    )

    private fun labelColor(tower: String) =
        AirportSymbolRenderer.labelColor(AirportMarker(field.copy(tower = tower)))

    @Test fun identifiersAndSymbolsKeepTheSameColorsInBothThemes() {
        for (fallback in fallbacks) {
            assertEquals(Color(0xFF4080C0), AirportBaseColors.forTower("Y", fallback))
            assertEquals(Color(0xFFA0305C), AirportBaseColors.forTower("N", fallback))
        }
    }

    @Test fun jointUseBadgeKeepsAmberDistinctAndTextReadableInBothThemes() {
        for ([dark, colors] in listOf(false to FlightIntelLightColors, true to FlightIntelDarkColors)) {
            val background = jointUseContainer(dark)
            assertTrue(background.red > background.green && background.green > background.blue)
            val text = colors.onSurface.luminance()
            val fill = background.luminance()
            assertTrue((maxOf(text, fill) + 0.05f) / (minOf(text, fill) + 0.05f) >= 4.5f)
        }
    }

    @Test fun mapLabelsKeepTheirOriginalDarkerTones() {
        assertEquals(Color(0xFF356697), labelColor("Y"))
        assertEquals(Color(0xFF8D2E55), labelColor("N"))
    }

    @Test fun unknownTowerCodesKeepTheNeutralColorsForIdentifiersSymbolsAndLabels() {
        for (code in listOf("", " ", "U", "y", "n")) {
            for (fallback in fallbacks) {
                assertEquals(fallback, AirportBaseColors.forTower(code, fallback))
            }
            assertEquals(Color(0xFF17212B), labelColor(code))
        }
    }
}
