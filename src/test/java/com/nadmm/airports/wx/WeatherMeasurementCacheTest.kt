/*
 * FlightIntel for Pilots
 *
 * Copyright 2027 Nadeem Hasan <nhasan@nadmm.com>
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

import com.nadmm.airports.wx.metar.Metar
import com.nadmm.airports.wx.metar.MetarParser
import com.nadmm.airports.wx.metar.MetarRepository
import com.nadmm.airports.wx.taf.Taf
import com.nadmm.airports.wx.taf.TafParser
import com.nadmm.airports.wx.taf.TafRepository
import com.nadmm.airports.wx.utils.readJsonOrNull
import com.nadmm.airports.wx.utils.reported
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class WeatherMeasurementCacheTest {
    @get:Rule val folder = TemporaryFolder()

    @Test fun nonFiniteMetarReadingsDoNotPreventCachingFractionalVisibility() = runBlocking {
        val xml = folder.newFile("metar.xml")
        xml.writeText("""
            <data><METAR><station_id>KAAA</station_id><raw_text>KAAA 251200Z 21/2SM CLR</raw_text>
              <observation_time>2026-12-25T12:00:00Z</observation_time>
              <temp_c>NaN</temp_c><altim_in_hg>Infinity</altim_in_hg>
              <visibility_statute_mi>2.5</visibility_statute_mi><sky_condition sky_cover="CLR"/>
            </METAR></data>
        """.trimIndent())
        val result = MetarRepository.load(folder.root, listOf("KAAA"), force = true, cacheOnly = false) {
            MetarParser().parse(xml, it)
        }
        assertEquals(ReportStatus.AVAILABLE, result.getValue("KAAA").status)
        val saved = checkNotNull(readJsonOrNull<Metar>(folder.root.resolve("metar_KAAA.json")))
        assertFalse(saved.tempCelsius.reported)
        assertFalse(saved.altimeterHg.reported)
        assertEquals(2.5f, saved.visibilitySM)
        assertEquals("IFR", saved.flightCategory)
    }

    @Test fun overflowingTafVisibilityDoesNotDiscardOtherMeasurements() = runBlocking {
        val xml = folder.newFile("taf.xml")
        xml.writeText("""
            <data><TAF><station_id>KAAA</station_id><raw_text>TAF KAAA 251200Z</raw_text>
              <issue_time>2026-12-25T12:00:00Z</issue_time>
              <valid_time_from>2026-12-25T12:00:00Z</valid_time_from>
              <valid_time_to>2026-12-26T12:00:00Z</valid_time_to>
              <forecast>
                <fcst_time_from>2026-12-25T12:00:00Z</fcst_time_from>
                <fcst_time_to>2026-12-26T12:00:00Z</fcst_time_to>
                <visibility_statute_mi>1e900</visibility_statute_mi><altim_in_hg>29.91</altim_in_hg>
              </forecast>
            </TAF></data>
        """.trimIndent())
        val result = TafRepository.load(folder.root, "KAAA", force = true) { TafParser().parse(xml, "KAAA") }
        assertEquals(ReportStatus.AVAILABLE, result.status)
        val saved = checkNotNull(readJsonOrNull<Taf>(folder.root.resolve("taf_KAAA.json"))).forecasts.single()
        assertFalse(saved.visibilitySM.reported)
        assertEquals(29.91f, saved.altimeterHg)
    }
}
