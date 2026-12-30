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

import com.nadmm.airports.R
import com.nadmm.airports.wx.SkyCondition
import com.nadmm.airports.wx.metar.Metar
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class StationSymbolTest {
    @Test fun stationsSharingABarbUseTheirOwnFlightCategoryForTheWholeSymbol() {
        val kfzy = Metar(
            stationId = "KFZY", isValid = true, flightCategory = "VFR",
            windSpeedKnots = 4, windDirDegrees = 320,
            skyConditions = mutableListOf(SkyCondition.of("OVC", 4800)),
        )
        val kvgc = kfzy.copy(
            stationId = "KVGC", flightCategory = "MVFR", windSpeedKnots = 5,
            skyConditions = mutableListOf(SkyCondition.of("OVC", 2900)),
        )

        val green = WxUtils.stationSymbol(kfzy, 12f)
        val blue = WxUtils.stationSymbol(kvgc, 12f)
        assertEquals(R.drawable.ovc, green.sky)
        assertEquals(WindBarb(332, 4), green.barb)
        assertEquals(WindBarb(332, 5), blue.barb)
        assertEquals(0xFF00A020.toInt(), green.tint)
        assertEquals(green.copy(barb = WindBarb(332, 5), tint = 0xFF0090E0.toInt()), blue)
        assertEquals(green, WxUtils.stationSymbol(kfzy, 12f))
        assertEquals(blue, WxUtils.stationSymbol(kvgc, 12f))
    }

    @Test fun calmVariableAndMissingWindsKeepJustTheSkySymbol() {
        val metar = Metar(
            isValid = true, flightCategory = "IFR",
            skyConditions = mutableListOf(SkyCondition("BKN", 900, 0, "Broken clouds")),
        )
        for (observation in listOf(
            metar, metar.copy(windDirDegrees = 360, windSpeedKnots = 0),
            metar.copy(windDirDegrees = 0, windSpeedKnots = 8),
        )) {
            val symbol = WxUtils.stationSymbol(observation, 12f)
            assertEquals(R.drawable.bkn, symbol.sky)
            assertNull(symbol.barb)
            assertEquals(0xFFC02000.toInt(), symbol.tint)
        }
    }
}
