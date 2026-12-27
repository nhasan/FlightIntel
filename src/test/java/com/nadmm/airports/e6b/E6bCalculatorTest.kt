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
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class E6bCalculatorTest {
    private fun calculator(key: String) = E6bMenus.find(key) as E6bCalculator

    @Test
    fun crossWindFromTheLeftOfTheRunway() {
        // 20 kt from 270 on runway 31: 40 degrees off the nose, from the left
        val state = calculator("cross_wind").evaluate(listOf("20", "270", "0", "31"))
        assertEquals(listOf("15", "-13"), state.values)
        val [head, cross] = calculator("cross_wind").readings(state)
        assertEquals(R.string.hwnd, head.label)
        assertEquals("13", cross.value)
        assertEquals("From left", cross.detail)
        assertNull(state.message)
    }

    @Test
    fun directionOutOfRangeSaysSoAndLeavesResultsBlank() {
        val state = calculator("cross_wind").evaluate(listOf("20", "400", "0", "31"))
        assertEquals(listOf(null, "Valid values: 1 to 360", null, null), state.errors)
        assertEquals(listOf("", ""), state.values)
    }

    @Test
    fun resultsWaitForEveryInput() {
        val state = calculator("cross_wind").evaluate(listOf("20", "270", "", "31"))
        assertEquals(listOf("", ""), state.values)
        assertNull(state.message)
    }

    @Test
    fun headingAndGroundSpeedWithWindFromTheNorth() {
        // Flying east at 100 kt TAS with 20 kt from the north: correct 11.5 degrees left
        val state = calculator("wind_triangle_hdg_gs").evaluate(listOf("100", "20", "360", "90"))
        assertEquals(listOf("98", "78", "-12"), state.values)
    }

    @Test
    fun windTooStrongForTheCourse() {
        val state = calculator("wind_triangle_hdg_gs").evaluate(listOf("100", "120", "360", "90"))
        assertEquals(listOf("", "", ""), state.values)
        assertEquals("Course cannot be flown, wind is too strong.", state.message)
    }

    @Test
    fun flightTime() {
        assertEquals(listOf("30"), calculator("tsd_time").evaluate(listOf("120", "60")).values)
    }

    @Test
    fun zeroSpeedExplainsWhyThereIsNoResult() {
        assertEquals("Enter a value greater than zero", calculator("tsd_time").evaluate(listOf("0", "60")).errors[0])
        assertEquals(listOf(""), calculator("tsd_time").evaluate(listOf("0", "0")).values)
        assertEquals(listOf(""), calculator("tsd_time").evaluate(listOf("0", "60")).values)
    }

    @Test
    fun fuelWeightNeedsAFuel() {
        val fuelWeight = calculator("fuel_weight")
        assertEquals(listOf(""), fuelWeight.evaluate(listOf("", "100")).values)
        assertEquals(listOf("684.0"), fuelWeight.evaluate(listOf("Jet A", "100")).values)
    }

    @Test
    fun standardAtmosphereAtSeaLevel() {
        val values = calculator("altimetry_isa").evaluate(listOf("0")).values
        assertEquals(listOf("15.0", "59.0", "29.92"), values.take(3))
    }

    @Test
    fun standardAtmosphereAboveTheTropopause() {
        val values = calculator("altimetry_isa").evaluate(listOf("40000")).values
        assertEquals(listOf("-56.5", "-69.7"), values.take(2))
    }

    @Test
    fun pressureAltitudeOnAStandardDay() {
        val values = calculator("altimetry_altitudes").evaluate(listOf("1000", "29.92126", "13", "0")).values
        assertEquals("1000", values[0])
    }

    @Test
    fun machNumberInTheStratosphere() {
        assertEquals(listOf("1.05"), calculator("altimetry_mach").evaluate(listOf("600", "-56.5")).values)
    }

    @Test
    fun recoveryFactorStartsAtItsUsualValue() {
        val oat = calculator("altimetry_oat")
        val initial = oat.inputs.map { (it as? NumberInput)?.initial ?: "" }
        assertEquals(listOf("", "0.95", ""), initial)
        // 0.95 x 150^2 / 7592 = 2.8 degrees of ram rise
        assertEquals(listOf("-2.8"), oat.evaluate(listOf("0", "0.95", "150")).values)
    }

    @Test
    fun knotsToMilesPerHour() {
        val speed = measureUnits.getValue("Speed")
        assertEquals(115.078, speed[0].convert(100.0, speed[1]), 0.001)
    }

    @Test
    fun inchesOfMercuryToHectopascals() {
        val pressure = measureUnits.getValue("Pressure")
        assertEquals(1013.203, pressure[0].convert(29.92, pressure[1]), 0.001)
    }

    @Test
    fun freezingInFahrenheit() {
        val temperature = measureUnits.getValue("Temperature")
        assertEquals(32.0, temperature[0].convert(0.0, temperature[1]), 1e-9)
        assertEquals(-40.0, temperature[1].convert(-40.0, temperature[0]), 1e-9)
    }

    @Test
    fun categoriesAreInAlphabeticalOrder() {
        assertEquals(listOf("Length", "Mass", "Pressure", "Speed", "Temperature", "Volume"), measureUnits.keys.toList())
    }

    @Test
    fun everyEntryCanBeFoundByItsKey() {
        fun check(entry: E6bEntry) {
            assertEquals(entry, E6bMenus.find(entry.key))
            if (entry is E6bMenu) entry.entries.forEach(::check)
        }
        check(E6bMenus.main)
    }

    @Test
    fun aCalculatorKnowsItsMenu() {
        assertEquals("Altimetry", E6bMenus.menuOf("altimetry_mach")?.title)
        assertEquals(E6bMenus.main, E6bMenus.menuOf("unit_conversions"))
        assertNull(E6bMenus.menuOf(E6bMenus.main.key))
    }
}
