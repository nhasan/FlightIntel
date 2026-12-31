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

package com.nadmm.airports.wx

import androidx.compose.ui.graphics.Color
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class FlightCategoryColorsTest {
    @Test fun everyCategoryKeepsItsMapAndLegendColor() {
        val expected = mapOf(
            FlightCategory.VFR to Color(0xFF00A020),
            FlightCategory.MVFR to Color(0xFF0090E0),
            FlightCategory.IFR to Color(0xFFC02000),
            FlightCategory.LIFR to Color(0xFFC800A0),
            FlightCategory.UNKNOWN to Color(0xFF888888),
        )
        assertEquals(expected, FlightCategory.entries.associateWith { it.baseColor })
    }

    @Test fun lightContentMatchesTheOriginalCardAndReportColors() {
        val expected = mapOf(
            FlightCategory.VFR to Color(0xFF007013),
            FlightCategory.MVFR to Color(0xFF00649E),
            FlightCategory.IFR to Color(0xFF871300),
            FlightCategory.LIFR to Color(0xFF8C0070),
            FlightCategory.UNKNOWN to Color(0xFF5E5E5E),
        )
        assertEquals(expected, FlightCategory.entries.associateWith { it.contentColor(dark = false) })
    }

    @Test fun darkContentMatchesTheOriginalCardAndReportColors() {
        val expected = mapOf(
            FlightCategory.VFR to Color(0xFF76C276),
            FlightCategory.MVFR to Color(0xFF75B7ED),
            FlightCategory.IFR to Color(0xFFFF6666),
            FlightCategory.LIFR to Color(0xFFE276C1),
            FlightCategory.UNKNOWN to Color(0xFFAFAFAF),
        )
        assertEquals(expected, FlightCategory.entries.associateWith { it.contentColor(dark = true) })
    }

    @Test fun darkIfrIsNeutralRedAndLifrStaysMagenta() {
        val red = FlightCategory.IFR.contentColor(dark = true)
        assertTrue(red.red > red.green)
        assertEquals(red.green, red.blue, 0f)
        val magenta = FlightCategory.LIFR.contentColor(dark = true)
        assertTrue(magenta.blue > magenta.green)
    }

    @Test fun missingAndUnsupportedReportCodesUseTheUnknownColor() {
        for (code in listOf(null, "", "UNKN", "OTHER")) {
            assertEquals(Color(0xFF888888), FlightCategory.of(code).baseColor)
        }
    }
}
