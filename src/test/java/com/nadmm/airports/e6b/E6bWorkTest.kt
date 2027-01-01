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

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Locale

class E6bWorkTest {
    private val calculators = E6bMenus.groups.flatMap { it.entries }.filterIsInstance<E6bCalculator>()

    @Test
    fun compactBackReturnsThroughTheSearchThatOpenedTheTool() {
        for (entry in calculators + E6bMenus.converter) {
            for (query in listOf(null, "", "fuel")) {
                assertEquals(E6bBackAction.CLOSE_TOOL, e6bBackAction(false, entry, query))
            }
        }
        assertEquals(E6bBackAction.CLOSE_SEARCH, e6bBackAction(false, null, "fuel"))
        assertEquals(E6bBackAction.CLOSE_SEARCH, e6bBackAction(false, null, ""))
        assertEquals(E6bBackAction.SYSTEM, e6bBackAction(false, null, null))
    }

    @Test
    fun splitBackClosesOnlySearchAndLetsAndroidHandleRootBack() {
        for (entry in listOf(null, calculators.first(), E6bMenus.converter)) {
            assertEquals(E6bBackAction.CLOSE_SEARCH, e6bBackAction(true, entry, ""))
            assertEquals(E6bBackAction.CLOSE_SEARCH, e6bBackAction(true, entry, "wind"))
            assertEquals(E6bBackAction.SYSTEM, e6bBackAction(true, entry, null))
        }
    }

    @Test
    fun catalogListsEveryToolOnceAndRecognizesAbbreviations() {
        assertEquals(21, calculators.size)
        assertEquals(21, calculators.map { it.key }.distinct().size)
        for ([query, key] in mapOf(
            "TAS" to "altimetry_tas", " isa " to "altimetry_isa",
            "Density Altitude" to "altimetry_altitudes", "tod" to "top_of_descent",
            "cross wind" to "cross_wind",
        )) {
            assertEquals(query, key, calculators.single { E6bMenus.matches(it, query) }.key)
        }
        assertEquals(5, calculators.count { E6bMenus.matches(it, "Fuel") })
        assertTrue(E6bMenus.matches(E6bMenus.converter, "volume"))
        assertTrue(calculators.none { E6bMenus.matches(it, "no such calculator") })
    }

    @Test
    fun recentsIgnoreMissingToolsMenusAndDuplicates() {
        val keys = listOf("removed", "wind", "fuel_weight", "fuel_weight", "cross_wind", "tsd_time", "climb_rate")
        assertEquals(listOf("fuel_weight", "cross_wind", "tsd_time"), recentCalculators(keys).map { it.key })
    }

    @Test
    fun workIsIndependentAcrossToolsAndResetRestoresDefaults() {
        val oat = E6bMenus.find("altimetry_oat") as E6bCalculator
        val weight = E6bMenus.find("fuel_weight") as E6bCalculator
        val entered = E6bWork().enter(oat, 1, "0.8").enter(weight, 0, "JP-8").enter(weight, 1, "250")
        val cleared = entered.reset(oat)
        assertEquals(listOf("", "0.95", ""), cleared.texts(oat))
        assertEquals(listOf("JP-8", "250"), cleared.texts(weight))
        assertEquals(listOf("", "0.8", ""), entered.texts(oat))
        assertEquals(listOf("", ""), E6bWork().texts(weight))
    }

    @Test
    fun switchingGradientUnitsClearsTheGradientAndKeepsTheSpeed() {
        val rate = E6bMenus.climbRate
        val feet = E6bWork().enter(rate, 0, "200").enter(rate, 1, "120")
        val percent = feet.usePercent(true)
        assertEquals(listOf("", "120"), percent.texts(rate))
        assertEquals(percent, percent.usePercent(true))
        assertTrue(percent.reset(E6bMenus.converter).percent)
        assertEquals(E6bWork(), percent.reset(rate))
        assertEquals(listOf("200", "120"), feet.texts(rate))
    }

    @Test
    fun selectingTheCurrentGradientUnitKeepsTheEntryUntilTheUnitChanges() {
        val rate = E6bMenus.climbRate
        val feet = E6bWork().enter(rate, 0, "200").enter(rate, 1, "120")
        assertEquals(feet, feet.usePercent(false))
        val percent = feet.usePercent(true).enter(rate, 0, "5")
        assertEquals(percent, percent.usePercent(true))
        assertEquals(feet.enter(rate, 0, ""), percent.usePercent(false))
    }

    @Test
    fun pairwiseConversionsAreReversibleAcrossAllCategories() {
        for ([name, units] in measureUnits) {
            for (from in units.indices) {
                for (to in units.indices) {
                    val original = Conversion().select(name).selectFrom(from).selectTo(to).enter("37.123456789123")
                    val result = original.swap()
                    assertEquals(original.result, result.input)
                    assertEquals(units[to], result.from)
                    assertEquals(units[from], result.to)
                    assertEquals(original.input, result.swap().input)
                    assertEquals(original.result, result.swap().result)
                    val converted = units[from].convert(37.125, units[to])
                    assertEquals("$name ${units[from]} to ${units[to]}", 37.125, units[to].convert(converted, units[from]), 1e-8)
                }
            }
        }
    }

    @Test
    fun swapKeepsOriginalPrecisionUntilTheNextEdit() {
        val initial = Conversion().enter("120.000000123")
        var conversion = initial
        repeat(50) { conversion = conversion.swap() }
        assertEquals(initial.input, conversion.input)
        assertEquals(initial.result, conversion.result)
        assertEquals("120", initial.swap().result)
        assertEquals("1", initial.swap().enter("1").swap().swap().input)
        assertEquals("185.2", Conversion().selectTo(2).enter("100").result)
        assertEquals("0", Conversion().select("Temperature").swap().enter("32").result)
        assertEquals("-40", Conversion().select("Temperature").enter("-40").result)
        assertEquals("0.000001", Conversion().select("Length").selectFrom(7).selectTo(5).enter("1").result)
    }

    @Test
    fun conversionAcceptsAndDisplaysDecimalCommas() {
        val previous = Locale.getDefault(Locale.Category.FORMAT)
        try {
            Locale.setDefault(Locale.Category.FORMAT, Locale.GERMANY)
            val conversion = Conversion().selectTo(2).enter("100,5")
            assertEquals("186,126", conversion.result)
            assertEquals("100,5", conversion.swap().result)
        } finally {
            Locale.setDefault(Locale.Category.FORMAT, previous)
        }
    }

    @Test
    fun changingCategoryClearsTheAmountButKeepsEachUnitPair() {
        val pressure = Conversion().select("Pressure").selectFrom(1).selectTo(0).enter("1013")
        val speed = pressure.select("Speed").selectTo(2).enter("120")
        assertEquals("", speed.select("Pressure").input)
        assertEquals(pressure.pair, speed.select("Pressure").pair)
        assertEquals(speed.pair, speed.select("Pressure").select("Speed").pair)
        assertEquals(pressure, pressure.select("Pressure"))
        assertEquals(UnitPair(), speed.reset().pair)
        assertEquals("", speed.reset().input)
        assertEquals(pressure.pair, speed.reset().select("Pressure").pair)
    }

    @Test
    fun badConversionsNeverShowANonFiniteNumberOrAnEarlierAnswer() {
        val good = Conversion().enter("22")
        for (text in listOf("Infinity", "-1", "NaN", "1..2", "9E999", "9".repeat(400))) {
            val invalid = good.enter(text)
            assertNotNull(text, invalid.error)
            assertEquals("", invalid.result)
            assertEquals(invalid, invalid.swap())
        }
        assertNull(good.enter("").error)
        assertEquals("", good.enter("").result)
    }
}
