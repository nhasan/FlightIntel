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

package com.nadmm.airports.wx.metar

import com.nadmm.airports.R
import com.nadmm.airports.wx.ReportStatus
import com.nadmm.airports.wx.SkyCondition
import com.nadmm.airports.wx.StationDetails
import com.nadmm.airports.wx.WeatherStation
import com.nadmm.airports.wx.WxSymbol
import com.nadmm.airports.wx.utils.ReportField
import com.nadmm.airports.wx.utils.WindBarb
import java.time.Instant
import java.time.ZoneId
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class MetarDetailsTest {
    @get:Rule val folder = TemporaryFolder()

    private val sample = Metar(
        stationId = "KAAA", isValid = true, flightCategory = "MVFR",
        observationTime = Instant.parse("2026-12-21T17:56:00Z").toEpochMilli(),
        fetchTime = Instant.parse("2026-12-21T18:12:00Z").toEpochMilli(),
        rawText = "KAAA 211756Z 28012G20KT 6SM -RA FEW005 BKN025 14/11 A2998",
        windDirDegrees = 280, windSpeedKnots = 12, windGustKnots = 20, visibilitySM = 6f,
        tempCelsius = 14f, dewpointCelsius = 11f, altimeterHg = 29.98f, stationElevationMeters = 5f,
        skyConditions = mutableListOf(SkyCondition.of("FEW", 500), SkyCondition.of("BKN", 2500)),
        wxList = mutableListOf(WxSymbol("-RA", 0, "Light rain")),
    )
    private val station = StationDetails(
        WeatherStation("KAAA", "Example", "City, CA", "ASOS", 16, "123.450", "", -11f),
        listOf("Station remark"),
    )

    private fun MetarDetails.overview(label: String) = overview.singleOrNull { it.label == label }?.value
    private fun MetarDetails.value(label: String) = sections.flatMap { it.fields }.singleOrNull { it.label == label }?.value
    private fun MetarDetails.skyValues() = sections.single { it.title == "Sky & weather" }.fields.map { it.value }

    @Test fun overviewUsesObservedUtcTimeTrueWindAndLowestCeiling() {
        val details = MetarDetails(sample, station)
        assertEquals("Dec 21, 17:56 UTC", details.observed)
        assertEquals("W 280° true at 12 kt G20", details.overview("Wind"))
        val wind = details.overview.first()
        assertEquals(WindBarb(269, 12), wind.barb)
        assertEquals("6 SM", details.overview("Visibility"))
        assertEquals("2,500 ft AGL", details.overview("Ceiling"))
        assertEquals("Light rain", details.overview("Weather"))
        assertEquals(R.drawable.l_ra, details.overview.single { it.label == "Weather" }.icon)
        assertEquals("14°C (57°F)", details.overview("Temperature"))
        assertEquals("11°C (52°F)", details.overview("Dew point"))
        assertNull(details.value("Temperature (RMK)"))
        assertNull(details.value("Dew point (RMK)"))
        assertTrue(details.overview("Altimeter")!!.startsWith("29.98"))
        assertEquals("8 kt", details.value("Gust factor"))
        assertTrue(details.sections.first().fields.last().value.contains("4 kt"))
        assertTrue(details.value("Density altitude at KAAA")!!.endsWith(" ft"))
        assertTrue(details.value("Pressure altitude at KAAA")!!.endsWith(" ft"))
    }

    @Test fun derivedAltitudesIdentifyTheReportingStationAndUseOnlyItsObservation() {
        val report = sample.copy(stationId = "KMCE")
        val fromReport = MetarDetails(report, null)
        val withCatalog = MetarDetails(report, station)
        val missingElevation = MetarDetails(report.copy(stationElevationMeters = Float.MAX_VALUE), station)
        val missingId = MetarDetails(report.copy(stationId = null), null)
        for (label in listOf("Density altitude", "Pressure altitude")) {
            val value = requireNotNull(fromReport.value("$label at KMCE"))
            assertEquals(value, withCatalog.value("$label at KMCE"))
            assertNull(missingElevation.value("$label at KMCE"))
            assertEquals(value, missingId.value(label))
        }
    }

    @Test fun weatherLabelAppearsOnlyOnTheFirstVisibleEntry() {
        val conditions = mutableListOf(WxSymbol("BR", 0, " "))
        WxSymbol.parseWxSymbols(conditions, "-RA BR")
        val fields = MetarDetails(Metar(wxList = conditions), null).overview
        assertEquals(listOf("Weather", null), fields.map { it.label })
        assertEquals(listOf("Light rain", "Mist"), fields.map { it.value })
        assertEquals(listOf(R.drawable.l_ra, R.drawable.br), fields.map { it.icon })
        assertTrue(fields.last().continuation)
    }

    @Test fun publishedBodyAndHourlyRemarkStayDistinctEvenWhenTheFeedHasTenths() {
        val raw = "METAR KTTN 212353Z 27005KT 10SM CLR 08/M11 A2995 RMK AO2 SLP139 T00831106 10128 20078"
        val report = sample.copy(rawText = raw, tempCelsius = 8.3f, dewpointCelsius = -10.6f)
        val details = MetarDetails(report, null)
        assertEquals("8°C (46°F)", details.overview("Temperature"))
        assertEquals("-11°C (12°F)", details.overview("Dew point"))
        assertEquals("8.3°C (46.9°F)", details.value("Temperature (RMK)"))
        assertEquals("-10.6°C (12.9°F)", details.value("Dew point (RMK)"))
        assertEquals(raw, report.rawText)
        val whole = MetarDetails(report.copy(tempCelsius = 8f, dewpointCelsius = -11f), null)
        assertEquals(details.value("Relative humidity"), whole.value("Relative humidity"))
        assertEquals(details.value("Density altitude at KAAA"), whole.value("Density altitude at KAAA"))
    }

    @Test fun signedZeroPartialGroupsAndUnrelatedRemarksStayDistinct() {
        val below = MetarDetails(Metar(rawText = "KAAA M00/M01 A3000\nRMK T10021015="), null)
        assertEquals("-0°C (32°F)", below.overview("Temperature"))
        assertEquals("-1°C (30°F)", below.overview("Dew point"))
        assertEquals("-0.2°C (31.6°F)", below.value("Temperature (RMK)"))
        assertEquals("-1.5°C (29.3°F)", below.value("Dew point (RMK)"))
        val single = MetarDetails(Metar(rawText = "KAAA 03/ A3000 RMK T0026"), null)
        assertEquals("3°C (37°F)", single.overview("Temperature"))
        assertEquals("2.6°C (36.7°F)", single.value("Temperature (RMK)"))
        assertNull(single.overview("Dew point"))
        assertNull(single.value("Dew point (RMK)"))
        assertNull(single.value("Relative humidity"))
        val malformed = MetarDetails(Metar(rawText = "KAAA T01230056 RMK 18/04 T21230056 T001122"), null)
        assertTrue(malformed.overview.isEmpty())
        assertTrue(malformed.sections.isEmpty())
    }

    @Test fun observationAndFetchUseTheSelectedZoneAcrossMidnightAndLeaveTheOriginalAlone() {
        val report = sample.copy(
            observationTime = Instant.parse("2026-12-22T00:15:00Z").toEpochMilli(),
            fetchTime = Instant.parse("2026-12-22T00:41:00Z").toEpochMilli(),
            rawText = "KAAA 220015Z 00000KT",
        )
        val local = MetarDetails(report, null, ZoneId.of("America/New_York"))
        assertEquals("Dec 21, 19:15 EST", local.observed)
        assertEquals("Dec 21, 19:41 EST", local.fetched)
        val utc = MetarDetails(report, null, ZoneId.of("UTC"))
        assertEquals("Dec 22, 00:15 UTC", utc.observed)
        assertEquals("Dec 22, 00:41 UTC", utc.fetched)
        assertEquals("KAAA 220015Z 00000KT", report.rawText)
    }

    @Test fun omittedFieldsNeverProduceMeasurementsOrEmptyCards() {
        val empty = MetarDetails(Metar(skyConditions = mutableListOf(SkyCondition.of("SKM"))), null)
        assertTrue(empty.overview.isEmpty())
        assertTrue(empty.sections.isEmpty())
        val temperature = MetarDetails(Metar(tempCelsius = 0f), null)
        assertEquals("0.0°C (32°F)", temperature.overview("Temperature"))
        assertNull(temperature.overview("Dew point"))
        assertTrue(temperature.sections.isEmpty())
        val partial = MetarDetails(Metar(tempCelsius = 4f, dewpointCelsius = 4f, altimeterHg = 30f), null)
        assertEquals("100%", partial.value("Relative humidity"))
        assertNull(partial.value("Density altitude"))
        assertNull(partial.value("Pressure altitude"))
        val incomplete = MetarDetails(Metar(pressureTend3HrMb = -1f, minTempCelsiusLast6Hours = -7f), null)
        assertEquals("-1.00 mb", incomplete.value("3-hour tendency"))
        assertEquals("-7.0°C (19°F)", incomplete.value("6-hour low"))
    }

    @Test fun overviewShowsOnlyTheCeilingAndSkyCardKeepsAllLayersInReportOrder() {
        val details = MetarDetails(Metar(skyConditions = mutableListOf(
            SkyCondition.of("FEW", 500), SkyCondition.of("BKN", 2500), SkyCondition.of("OVC", 4200),
        )), null)
        assertEquals("Ceiling", details.overview.single().label)
        assertEquals("2,500 ft AGL", details.overview("Ceiling"))
        assertEquals(listOf(
            "Few clouds at 500 ft AGL", "Broken clouds at 2,500 ft AGL", "Overcast clouds at 4,200 ft AGL",
        ), details.skyValues())
    }

    @Test fun clearAndScatteredSkiesAppearOnlyInTheSkyCard() {
        for ((val code = first, val description = second) in listOf(
            "SKC" to "Sky clear", "CLR" to "Clear below 12,000 ft AGL", "NSC" to "No significant clouds",
        )) {
            val details = MetarDetails(Metar(skyConditions = mutableListOf(SkyCondition.of(code))), null)
            assertTrue(details.overview.isEmpty())
            assertEquals(listOf(description), details.skyValues())
        }
        val details = MetarDetails(Metar(skyConditions = mutableListOf(
            SkyCondition.of("FEW", 500), SkyCondition.of("SCT", 900), SkyCondition.of("SCT", 3000),
        )), null)
        assertTrue(details.overview.isEmpty())
        assertEquals(listOf(
            "Few clouds at 500 ft AGL", "Scattered clouds at 900 ft AGL", "Scattered clouds at 3,000 ft AGL",
        ), details.skyValues())
    }

    @Test fun skyCardKeepsLayersWithoutHeightsAndDistinguishesVerticalVisibility() {
        val overcast = MetarDetails(Metar(skyConditions = mutableListOf(SkyCondition.of("OVC"))), null)
        assertEquals("Overcast clouds", overcast.overview("Ceiling"))
        assertEquals(listOf("Overcast clouds"), overcast.skyValues())
        val obscured = MetarDetails(Metar(
            skyConditions = mutableListOf(SkyCondition.of("OVX")), vertVisibilityFeet = 300,
        ), null)
        assertEquals("Indefinite", obscured.overview("Ceiling"))
        assertEquals("300 ft AGL", obscured.value("Vertical visibility"))
        assertEquals(listOf("300 ft AGL", "Indefinite ceiling"), obscured.skyValues())
        assertNull(obscured.overview("Visibility"))
    }

    @Test fun calmAndVariableWindsHaveNoDirectionalBarb() {
        fun wind(dir: Int, speed: Int) =
            MetarDetails(Metar(windSpeedKnots = speed, windDirDegrees = dir), null).overview.single()
        assertEquals(ReportField("Wind", "Calm"), wind(0, 0))
        assertEquals(ReportField("Wind", "Variable at 5 kt"), wind(0, 5))
        assertEquals(ReportField("Wind", "5 kt"), wind(Int.MAX_VALUE, 5))
    }

    @Test fun remarksUseReportTimeForAnAbbreviatedPeakAndAppearOnlyOnce() {
        val metar = sample.copy(
            flags = mutableSetOf(MetarFlag.AUTOMATED_STATION), visibilitySM = 10f,
            weatherPhenomena = mutableSetOf(WeatherPhenomenon.WIND_SHIFT, WeatherPhenomenon.FRONTAL_PASSAGE),
        )
        MetarParser.parsePeakWind("28025/15", metar)
        repeat(2) {
            val report = MetarDetails(metar, station)
            assertEquals("10+ SM", report.overview("Visibility"))
            val remarks = report.sections.single { it.title == "Remarks" }.fields.map { it.value }
            assertEquals(listOf("Station remark", "Automated station", "Peak wind from W 280° true at 25 kt at 1715Z"), remarks)
            assertTrue(report.sections.first().fields.last().value.endsWith("frontal passage"))
        }
    }

    @Test fun blankFieldsStayAbsentAndReportedZerosRemainVisible() = runBlocking {
        val xml = folder.newFile("partial.xml")
        xml.writeText("""
            <data><METAR><station_id>KAAA</station_id><raw_text>KAAA 211756Z</raw_text>
              <observation_time>2026-12-21T17:56:00Z</observation_time>
              <wx_string/><three_hr_pressure_tendency_mb/><maxt_c/><mint_c>0</mint_c>
              <pcp3hr_in>0</pcp3hr_in><snow_in/><precip_in/><pcp24hr_in/>
            </METAR></data>
        """.trimIndent())
        val report = MetarDetails(MetarParser().parse(xml, listOf("KAAA")).single(), null)
        assertTrue(report.overview.isEmpty())
        assertEquals(listOf("6-hour low", "3-hour total"), report.sections.flatMap { it.fields }.map { it.label })
        assertEquals("0.00 in", report.value("3-hour total"))
    }

    @Test fun lateAndFailedRefreshesRetainOriginalTimesAndRawReport() {
        val correction = sample.copy(rawText = "COR ${sample.rawText}", fetchTime = sample.fetchTime + 1000)
        val late = StationReport(sample, ReportStatus.AVAILABLE).keepingNewer(correction)
        assertEquals(correction, late.metar)
        assertFalse(late.saved)
        for (status in listOf(ReportStatus.FAILED, ReportStatus.UNAVAILABLE)) {
            val failed = StationReport(null, status).keepingNewer(sample)
            assertTrue(failed.saved)
            assertEquals(sample, failed.metar)
        }
        val old = StationReport(sample.copy(observationTime = sample.observationTime - 1), ReportStatus.AVAILABLE)
        assertEquals(StationReport(sample, ReportStatus.UNAVAILABLE), old.keepingNewer(sample))
    }
}
