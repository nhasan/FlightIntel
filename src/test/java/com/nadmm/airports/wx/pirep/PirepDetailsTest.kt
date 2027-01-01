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

package com.nadmm.airports.wx.pirep

import com.nadmm.airports.wx.ReportStatus
import com.nadmm.airports.wx.utils.WindBarb
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.time.Instant

class PirepDetailsTest {
    @get:Rule val folder = TemporaryFolder()

    private fun read(report: String): PirepEntry {
        val xml = folder.newFile().apply {
            writeText("""
                <response><errors/><data num_results="1"><AircraftReport>
                $report
                </AircraftReport></data></response>
            """.trimIndent())
        }
        return PirepParser.parse(xml).single()
    }

    private fun PirepEntry.details() = PirepDetails(this, null, 0f)

    @Test fun retryHidesTheWarningWithoutRestartingTheInitialLoad() {
        assertTrue(PirepState(refreshing = true).initialLoad)
        val failed = PirepState(status = ReportStatus.OFFLINE)
        assertFalse(failed.initialLoad)
        assertEquals(ReportStatus.OFFLINE.failure, failed.warning)

        val retry = failed.copy(refreshing = true)
        assertFalse(retry.initialLoad)
        assertNull(retry.warning)
    }

    @Test fun anEmptyReportListIsStillAResultDuringRefresh() {
        val empty = PirepState(reports = Pirep(1234L, "KSFO", emptyList()), status = ReportStatus.AVAILABLE)
        assertFalse(empty.initialLoad)
        assertFalse(empty.copy(status = ReportStatus.NOT_FETCHED, refreshing = true).initialLoad)
    }

    @Test fun bulletinHeaderDoesNotBecomeTheFacilityAndTheOriginalTextIsPreserved() {
        val raw = "000 UBNM91 KWBC 220455 NM 220455\nABQ UUA /OV KABQ/TM 0444/FL001/TP B738/RM +/- 15 KTS 100 FT AGL"
        val entry = read("""
            <observation_time>2026-12-22T04:44:00.000Z</observation_time>
            <aircraft_ref>B738</aircraft_ref><altitude_ft_msl>100</altitude_ft_msl>
            <report_type>Urgent PIREP</report_type><raw_text>$raw</raw_text>
        """)
        val card = entry.details()
        assertEquals("ABQ", card.facility)
        assertEquals("Urgent", card.type)
        assertTrue(card.urgent)
        assertEquals("100 ft AGL", card.altitude)
        assertEquals("Boeing 737-800", card.aircraftName)
        assertEquals(Instant.parse("2026-12-22T04:44:00Z").toEpochMilli(), card.observed)
        assertEquals("+/- 15 KTS 100 FT AGL", card.remarks)
        assertEquals(raw, card.raw)
    }

    @Test fun distinguishReportedTypesWithoutInferringUrgencyFromWeatherOrRemarks() {
        val report = PirepEntry(rawText = "ABC UA /TB SEV/RM DEN UUA", reportType = "PIREP").details()
        assertEquals("ABC", report.facility)
        assertFalse(report.urgent)
        assertEquals("Routine", report.type)
        assertTrue(PirepEntry(rawText = "UUA /OV KSEA").details().urgent)
        assertNull(PirepEntry(rawText = "000 UUA /OV KSEA").details().facility)
        assertNull(PirepEntry(rawText = "000 UACN01 CYQX 220518 QX UUA /OV 53N030W").details().facility)
        for (source in listOf("AIREP", "AMDAR")) {
            val other = PirepEntry(rawText = "ARP TEST 5120N", reportType = source, aircraftRef = "B737").details()
            assertEquals(source, other.type)
            assertEquals(source, other.rawType)
            assertNull(other.aircraftName)
            assertNull(other.facility)
            assertFalse(other.urgent)
        }
    }

    @Test fun multipleLayersRetainTheirOwnHeightsWithOneLabelPerGroup() {
        val item = read("""
            <sky_condition sky_cover="BKN" cloud_base_ft_msl="2500" cloud_top_ft_msl="3800"/>
            <sky_condition cloud_top_ft_msl="8000"/>
            <turbulence_condition turbulence_type="CHOP" turbulence_freq="OCNL"
                turbulence_intensity="LGT-MOD" turbulence_base_ft_msl="7000" turbulence_top_ft_msl="9000"/>
            <turbulence_condition turbulence_type="LLWS"/>
            <turbulence_condition turbulence_intensity="NEG" turbulence_base_ft_msl="11000"/>
            <icing_condition icing_type="RIME" icing_intensity="LGT" icing_base_ft_msl="3500" icing_top_ft_msl="4000"/>
            <icing_condition icing_intensity="NEG" icing_top_ft_msl="3000"/>
            <raw_text>SEA UA /OV SEA/TM 2322/FL080/TP B737/RM DURD</raw_text>
        """).details()
        assertEquals(listOf(
            PirepLayer("Turbulence", "Occasional light to moderate chop", "7,000–9,000 ft MSL"),
            PirepLayer(null, "None", "Base 11,000 ft MSL"),
            PirepLayer("Wind shear", "Low-level", null),
            PirepLayer("Icing", "Light rime", "3,500–4,000 ft MSL"),
            PirepLayer(null, "None", "Top 3,000 ft MSL"),
            PirepLayer("Sky", "Broken clouds", "2,500–3,800 ft MSL"),
            PirepLayer(null, "", "Tops 8,000 ft MSL"),
        ), item.layers)
        assertEquals("During descent", item.remarks)
    }

    @Test fun weatherAndWindAreDecodedAndSourceFractionsWinOverIntegerVisibility() {
        val entry = read("""
            <wx_string>-RA BR</wx_string><visibility_statute_mi>1</visibility_statute_mi>
            <temp_c>-3.5</temp_c><wind_dir_degrees>270</wind_dir_degrees>
            <wind_speed_kt>20</wind_speed_kt><vert_gust_kt>8</vert_gust_kt>
            <raw_text>SEA UA /WX FV1/2SM -RA BR/RM DURC. TEST</raw_text>
        """)
        val item = PirepDetails(entry, null, 12f)
        val readings = item.measurements
        assertEquals(listOf("Visibility", "Weather", null, "Wind", "Vertical gust", "Temperature"), readings.map { it.label })
        assertEquals("1/2 SM", readings[0].value)
        assertTrue(readings[2].continuation)
        assertEquals(WindBarb(282, 20), readings[3].barb)
        assertEquals("8 kt", readings[4].value)
        assertEquals("-3.5°C (26°F)", readings[5].value)
        assertEquals("During climb. TEST", item.remarks)
    }

    @Test fun preserveUndecodedHazardsAndDoNotTreatRemarksAsMoreLayers() {
        val entry = PirepEntry(rawText = "GSN UA /TB MOD-INTMT /SK B009/RM LLWS DURD /IC TEST")
        val item = entry.details()
        assertEquals(listOf(PirepLayer("Turbulence", "MOD-INTMT", null), PirepLayer("Sky", "B009", null)), item.layers)
        assertEquals("LLWS DURING DESCENT /IC TEST", item.remarks)
    }

    @Test fun flagsAndMissingValuesNeverBecomeRealReadings() {
        val entry = read("""
            <quality_control_flags><no_time_stamp>TRUE</no_time_stamp><bad_location>TRUE</bad_location>
            <no_flt_lvl>TRUE</no_flt_lvl><above_ground_level_indicated>FALSE</above_ground_level_indicated>
            </quality_control_flags><observation_time>2026-01-01T21:00:00Z</observation_time>
            <aircraft_ref>UNKN</aircraft_ref><latitude>41.5</latitude><longitude>-70.2</longitude>
            <altitude_ft_msl>3500</altitude_ft_msl><temp_c>NaN</temp_c><visibility_statute_mi>M</visibility_statute_mi>
            <sky_condition cloud_base_ft_msl="not-reported"/><wind_dir_degrees>100</wind_dir_degrees>
            <raw_text>ABC UA /OV XYZ</raw_text>
        """)
        val item = Pirep(1, "KAAA", listOf(entry)).details(0f) { _, _ -> error("Bad location") }.single()
        assertNull(item.location)
        assertNull(item.observed)
        assertNull(item.aircraft)
        assertNull(item.altitude)
        assertFalse(item.hasConditions)
        val missing = read("<observation_time>bad</observation_time><latitude>91</latitude><raw_text>UA</raw_text>")
        assertNull(missing.observationTime)
        assertNull(missing.latitude)
        assertNull(missing.longitude)
    }

    @Test fun flightPhaseRangeAndAglDoNotTurnIntoAnAssumedMslAltitude() {
        assertEquals("During descent", PirepEntry(altitudeFeetMsl = 0, rawText = "DEN UA /FLDURD/TP B737").details().altitude)
        assertNull(PirepEntry(altitudeFeetMsl = 0, rawText = "GUM UA /FLUNKN").details().altitude)
        assertEquals("7,000–9,000 ft MSL", PirepEntry(
            altitudeFeetMsl = 7000, rawText = "DEN UA /FL070-090", flags = mutableListOf(PirepFlags.FlightLevelRange),
        ).details().altitude)
        assertEquals("700 ft AGL", read("""
            <quality_control_flags><above_ground_level_indicated>TRUE</above_ground_level_indicated></quality_control_flags>
            <altitude_ft_msl>700</altitude_ft_msl><raw_text>ABC UA /FL007</raw_text>
        """).details().altitude)
    }

    @Test fun filterBeforeRoundingAndSortByObservationWithUnknownTimesLast() {
        val entries = listOf(
            PirepEntry(rawText = "AAA UA /OV AAA", observationTime = Long.MAX_VALUE),
            PirepEntry(rawText = "BBB UUA /OV BBB", observationTime = 10L, latitude = 10.0, longitude = -71.0),
            PirepEntry(rawText = "CCC UA /OV CCC", observationTime = 30L, latitude = 20.0, longitude = -71.0),
            PirepEntry(rawText = "DDD UA /OV DDD", observationTime = 20L, latitude = 30.0, longitude = -71.0),
        )
        val items = Pirep(1, "KAAA", entries + entries[1]).details(15f) { lat, lon ->
            assertEquals(-71.0, lon, 0.0)
            val meters = when (lat) {
                10.0 -> 80_467.2f
                20.0 -> 80_467.3f
                else -> 0f
            }
            PirepPosition(meters, 0f)
        }
        assertEquals(listOf("DDD", "BBB", "AAA"), items.map { it.facility })
        assertEquals("Over station", items.first().location)
        assertEquals("43.4 NM NNE", items[1].location)
        assertNull(items.last().location)
        assertEquals("3 reports · 1 urgent", PirepState(items = items).count)
        assertEquals("1 report", PirepState(items = items.take(1)).count)
    }
}
