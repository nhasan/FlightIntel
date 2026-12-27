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

import com.nadmm.airports.R
import com.nadmm.airports.ui.NumberKeys
import com.nadmm.airports.wx.metar.Metar
import com.nadmm.airports.wx.utils.WxUtils
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class E6bReliabilityTest {
    private fun calculator(key: String) = E6bMenus.find(key) as E6bCalculator
    private fun solve(key: String, vararg inputs: String) = calculator(key).evaluate(inputs.toList())

    @Test
    fun shortestCorrectionAcrossNorthInBothDirections() {
        val wind = calculator("wind_triangle_wind")
        val left = wind.evaluate(listOf("120", "120", "350", "010"))
        val right = wind.evaluate(listOf("120", "120", "010", "350"))
        assertEquals(listOf("42", "270", "-20"), left.values)
        assertEquals("Left", wind.readings(left).last().detail)
        assertEquals(listOf("42", "90", "20"), right.values)
        assertEquals("Right", wind.readings(right).last().detail)
        assertEquals("360", direction(Math.toRadians(0.2)))
        assertEquals("360", direction(Math.toRadians(-0.2)))
        assertEquals("0", directionOffset(Math.toRadians(-360.0)))
    }

    @Test
    fun windTriangleCanCrossNorthInTheOtherTwoCalculators() {
        val course = solve("wind_triangle_crs_gs", "100", "20", "100", "10")
        assertEquals(listOf("102", "359", "11"), course.values)
        val heading = solve("wind_triangle_hdg_gs", "100", "20", "280", "10")
        assertEquals(listOf("98", "358", "-12"), heading.values)
    }

    @Test
    fun noArtificialBearingForCalmWindOrNoGroundMovement() {
        assertEquals(listOf("0", "—", "0"), solve("wind_triangle_wind", "90", "90", "360", "360").values)
        val stationary = solve("wind_triangle_crs_gs", "100", "100", "90", "90")
        assertTrue(stationary.values.all { it.isEmpty() })
        assertNotNull(stationary.message)
        for (wind in listOf("180", "360")) {
            val noProgress = solve("wind_triangle_hdg_gs", "100", "100", wind, "90")
            assertTrue(noProgress.values.all { it.isEmpty() })
            assertNotNull(noProgress.message)
        }
        assertEquals(listOf("0", "0"), solve("cross_wind", "0", "360", "0", "36").values)
    }

    @Test
    fun signsBecomeDirectionsOnlyForDirectionalOutputs() {
        val cross = calculator("cross_wind")
        val [tailwind, crosswind] = cross.readings(cross.evaluate(listOf("20", "90", "0", "30")))
        assertEquals(R.string.tailwind, tailwind.label)
        assertEquals("17", tailwind.value)
        assertEquals("From right", crosswind.detail)
        val rate = calculator("descent_rate")
        val climb = rate.readings(rate.evaluate(listOf("1000", "4000", "120", "10"))).single()
        assertEquals(R.string.climb_rate, climb.label)
        assertEquals("600", climb.value)
        val oat = calculator("altimetry_oat")
        assertEquals("-2.8", oat.readings(oat.evaluate(listOf("0", "0.95", "150"))).single().value)
    }

    @Test
    fun invalidPasteAndInvalidRunwaysNeverLeaveNumbersOnScreen() {
        for (text in listOf("-1", "1.2", "NaN", "0x1.0p5", "Infinity", "1e308", "99999999999", "M12")) {
            val state = solve("cross_wind", text, "270", "0", "31")
            assertNotNull(text, state.errors.first())
            assertTrue(text, state.values.all { it.isBlank() })
        }
        for (text in listOf("-1", "0", "361")) {
            assertNotNull(text, solve("cross_wind", "10", text, "0", "31").errors[1])
        }
        for (text in listOf("0", "37", "2.5", "03L")) {
            assertNotNull(text, solve("cross_wind", "10", "360", "0", text).errors[3])
        }
        assertNull(numberError("-", NumberKeys.SignedWhole))
        assertEquals(-2.5, parseNumber("−2.5", NumberKeys.SignedDecimal))
        assertEquals("0", solve("cross_wind", "10", "45", "-45", "36").values[1])
    }

    @Test
    fun zeroDivisorsAreFieldErrorsAndZerosElsewhereStayValid() {
        val cases = mapOf(
            "wind_triangle_hdg_gs" to listOf("0", "10", "360", "90"),
            "tsd_time" to listOf("0", "120"),
            "tsd_speed" to listOf("120", "0"),
            "fuel_endurance" to listOf("40", "0"),
            "fuel_burn_rate" to listOf("40", "0"),
            "fuel_specific_range" to listOf("40", "0", "100"),
            "descent_rate" to listOf("5000", "1000", "120", "0"),
            "top_of_descent" to listOf("5000", "1000", "120", "0"),
        )
        for ([key, input] in cases) {
            val state = calculator(key).evaluate(input)
            assertNotNull(key, state.errors[input.indexOf("0")])
            assertTrue(key, state.values.all { it.isBlank() })
        }
        assertEquals("0", solve("tsd_time", "100", "0").values.single())
        assertEquals("0", solve("fuel_total_burned", "0", "120").values.single())
    }

    @Test
    fun durationUsesHoursAndTotalMinutesForLongerTrips() {
        val time = calculator("tsd_time")
        val trip = time.readings(time.evaluate(listOf("120", "180"))).single()
        assertEquals("1 h 30 min", trip.value)
        assertEquals("90 min", trip.detail)
        val fuel = calculator("fuel_endurance")
        assertEquals("2 h", fuel.readings(fuel.evaluate(listOf("20", "10"))).single().value)
        assertEquals("48", solve("tsd_speed", "120", "150").values.single())
        assertEquals("60.0", solve("tsd_distance", "120", "30").values.single())
    }

    @Test
    fun fuelCalculatorsAcceptPartialGallons() {
        assertEquals("60", solve("fuel_endurance", "10.5", "10.5").values.single())
        assertEquals("18", solve("fuel_total_burned", "12", "90").values.single())
        assertEquals("15.75", solve("fuel_total_burned", "10.5", "90").values.single())
        assertEquals("10.5", solve("fuel_burn_rate", "21", "120").values.single())
        assertEquals("210", solve("fuel_specific_range", "10.5", "5", "100").values.single())
        assertEquals("63.8", solve("fuel_weight", "100LL", "10.5").values.single())
    }

    @Test
    fun belowSeaLevelAndStandardDayAirspeed() {
        assertEquals("-200", solve("altimetry_altitudes", "-200", "29.92126", "15", "5").values.first())
        assertEquals("-200", solve("altimetry_ta", "-200", "15", "-200").values.single())
        assertEquals("100", solve("altimetry_tas", "100", "0", "29.92126", "15").values.single())
        assertEquals("0", solve("altimetry_tas", "0", "0", "29.92126", "15").values.single())
        assertNotNull(solve("altimetry_mach", "100", "-273.15").errors[1])
        assertNotNull(solve("altimetry_altitudes", "0", "29.92", "10", "15").message)
        assertNotNull(solve("altimetry_altitudes", "0", "0", "15", "0").errors[1])
        val isa = calculator("altimetry_isa")
        val readings = isa.readings(isa.evaluate(listOf("0")))
        assertEquals(2, readings.size)
        assertEquals("59.0", readings.first().detail)
    }

    @Test
    fun altitudeAtAnElevatedFieldUsesStationPressureJustOnce() {
        // A 5,000 ft field at 29.92 inHg has about 24.9 inHg station pressure.
        // The NWS virtual temperature formula gives roughly 7,400 ft, not 6,300 ft.
        val result = solve("altimetry_altitudes", "5000", "29.92", "25", "5")
        assertEquals(listOf("5002", "7407"), result.values)
        val metar = Metar(
            tempCelsius = 25f, dewpointCelsius = 5f, altimeterHg = 29.92f,
            stationElevationMeters = 1524f,
        )
        assertEquals(WxUtils.getPressureAltitude(metar).toString(), result.values[0])
        assertEquals(WxUtils.getDensityAltitude(metar).toString(), result.values[1])
        assertEquals(491.67f, WxUtils.kelvinToRankine(273.15f), 0.001f)
        val badPressure = solve("altimetry_altitudes", "5000", "0.3", "25", "5")
        assertTrue(badPressure.values.all { it.isEmpty() })
        assertNotNull(badPressure.message)
    }

    @Test
    fun trueAirspeedUsesTheDensityRatioAtPressureAltitude() {
        // At 10,000 ft on a standard day the density ratio is approximately 0.7385.
        assertEquals("116", solve("altimetry_tas", "100", "10000", "29.92126", "-4.8").values.single())
        assertEquals("137", solve("altimetry_tas", "100", "20000", "29.92126", "-24.6").values.single())
        assertNotNull(solve("altimetry_tas", "100", "65620", "28", "-56.5").message)
        assertNotNull(solve("altimetry_oat", "-273", "0.95", "250").message)
    }

    @Test
    fun equivalentClimbGradientsCalculateTheSameClimbRate() {
        // Five percent is 92.6 metres of climb over 1 NM.
        val feet = solve("climb_rate", "303.8058", "120")
        val percent = E6bMenus.climbPercent.evaluate(listOf("5", "120"))
        assertEquals(listOf("608", "5.00"), feet.values)
        assertEquals(listOf("608", "303.8"), percent.values)
        assertEquals("400", solve("climb_rate", "200", "120").values.first())
        assertEquals("800", solve("descent_rate", "5000", "1000", "120", "10").values.single())
        assertEquals("10.0", solve("top_of_descent", "5000", "1000", "120", "800").values.single())
        assertNotNull(solve("top_of_descent", "1000", "5000", "120", "800").message)
    }
}
