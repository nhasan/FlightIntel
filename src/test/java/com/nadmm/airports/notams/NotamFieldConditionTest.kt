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
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.Instant

/** With field condition reports as NOTAMs give them */
class NotamFieldConditionTest {
    private fun parse(text: String) = NotamFieldCondition.parse(text)!!

    @Test
    fun aRunwaysReport() {
        val ficon = parse("RWY 27 FICON 5/5/5 50 PCT 1/8IN DRY SN PLOWED AND SWEPT 150FT WID 24IN BERMS OBS AT 2612122343.")
        assertEquals("RWY 27", ficon.surface)
        assertEquals("5/5/5", ficon.codes)
        assertEquals("50% 1/8 in dry snow plowed and swept 150 ft wide 24 in berms", ficon.conditions)
        assertEquals(Instant.parse("2026-12-12T23:43:00Z"), ficon.observed)
        assertEquals("5/5/5, 50% 1/8 in dry snow plowed and swept 150 ft wide 24 in berms", ficon.summary)
        assertEquals("3/3/3, 75% compacted snow",
            parse("RWY 34 FICON 3/3/3 75 PCT COMPACTED SN OBS AT 2612131909.").summary)
        assertEquals("5/5/5, 100% wet", parse("RWY 36L FICON 5/5/5 100 PCT WET OBS AT 2612140143.").summary)
        assertEquals("100% 1/8 in dry snow over compacted snow",
            parse("RWY 10 FICON 100 PCT 1/8IN DRY SN OVER COMPACTED SN OBS AT 2612132041.").summary)
    }

    @Test
    fun taxiwaysApronsAndBrakingAction() {
        val twy = parse("TWY A FICON PATCHY 1/8IN DRY SN BA GOOD TO MEDIUM OBS AT 2612131700.")
        assertEquals("TWY A", twy.surface)
        assertNull(twy.codes)
        assertEquals("good to medium", twy.brakingAction)
        assertEquals("patchy 1/8 in dry snow, braking action good to medium", twy.summary)
        assertEquals("APRON ALL", parse("APRON ALL FICON ICE AND COMPACTED SN OBS AT 2612132126.").surface)
        assertEquals("ice and compacted snow", parse("APRON ALL FICON ICE AND COMPACTED SN OBS AT 2612132126.").summary)
    }

    @Test
    fun notMonitored() {
        val ficon = parse("RWY 14 FICON 25 PCT ICE OBS AT 2612132350. COND NOT MNT 2612132355-2612141300.")
        assertEquals("25% ice", ficon.summary)
        assertEquals(Instant.parse("2026-12-14T13:00:00Z"), ficon.notMonitoredUntil)
    }

    @Test
    fun notAReport() {
        assertNull(NotamFieldCondition.parse("RWY 06/24 CLSD"))
        assertNull(NotamFieldCondition.parse("FICON 5/5/5 WET"))
    }
}
