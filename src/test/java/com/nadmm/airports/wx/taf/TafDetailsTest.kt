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

package com.nadmm.airports.wx.taf

import com.nadmm.airports.R
import com.nadmm.airports.wx.FlightCategory
import com.nadmm.airports.wx.SkyCondition
import com.nadmm.airports.wx.WxSymbol
import com.nadmm.airports.wx.utils.ReportField
import com.nadmm.airports.wx.utils.WindBarb
import com.nadmm.airports.wx.utils.weatherFields
import java.time.Instant
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class TafDetailsTest {
    @get:Rule val folder = TemporaryFolder()

    private val start = Instant.parse("2026-12-22T20:00:00Z").toEpochMilli()
    private val hour = 3_600_000L
    private val utc = ZoneId.of("UTC")

    @Test fun alternateTafShowsMagneticDirectionFromTheMetarStation() {
        assertEquals("8.5 NM NW of KSQL", tafPosition("KSQL", 8.51f, -41f, -13f))
        assertEquals("5 NM WNW of KABC", tafPosition("KABC", 5f, -46f, -13f))
        assertEquals("12 NM N of KABC", tafPosition("KABC", 12f, 348f, 14f))
        assertEquals("0 NM from KABC", tafPosition("KABC", 0f, 0f, 14f))
    }

    private fun period(
        from: Int, to: Int, indicator: String? = null, visibility: Float = Float.MAX_VALUE,
        vararg sky: SkyCondition,
    ) = Forecast(
        timeFrom = start + from * hour, timeTo = start + to * hour, changeIndicator = indicator,
        visibilitySM = visibility, skyConditions = arrayListOf(*sky),
    )

    private fun report(vararg groups: Forecast) = Taf(
        isValid = true, issueTime = start - hour, validTimeFrom = start, validTimeTo = start + 12 * hour,
        rawText = "TAF KAAA 221900Z 2220/2308 20008KT P6SM SCT030", forecasts = arrayListOf(*groups),
    )

    @Test fun timelineUsesTheSameChangeBoundaryAcrossTracksAndLeavesNoTrailingGap() {
        val details = TafDetails(report(period(0, 3), period(3, 12, "FM"), period(3, 6, "TEMPO")), utc)
        val [base, changes] = details.tracks
        assertEquals(0 to 28, details.timelinePlacement(base.first(), width = 121, gap = 2))
        assertEquals(30 to 91, details.timelinePlacement(base.last(), width = 121, gap = 2))
        assertEquals(30 to 29, details.timelinePlacement(changes.single(), width = 121, gap = 2))
    }

    @Test fun shortTimelineWindowsKeepOnePixelInsideTheTrack() {
        val brief = period(3, 4, "TEMPO").apply { timeTo = timeFrom + 60_000L }
        val last = period(11, 12, "PROB30").apply { timeFrom = timeTo - 60_000L }
        val details = TafDetails(report(period(0, 12), brief, last), utc)
        val windows = details.tracks.last()
        assertEquals(30 to 1, details.timelinePlacement(windows.first(), width = 120, gap = 2))
        assertEquals(119 to 1, details.timelinePlacement(windows.last(), width = 120, gap = 2))
    }

    @Test fun conditionalChangesDoNotAlterThePrevailingForecastOrEachOther() {
        val base = period(0, 12, null, 6.1f, SkyCondition.of("SCT", 3000))
        val rain = period(1, 4, "TEMPO", 2f, SkyCondition.of("OVC", 400))
        val mist = period(2, 3, "PROB", 4f).apply { probability = 30 }
        val cloud = period(4, 6, "TEMPO", Float.MAX_VALUE, SkyCondition.of("BKN", 1800)).apply { probability = 40 }
        val taf = report(base, rain, mist, cloud)
        repeat(2) {
            val details = TafDetails(taf, utc)
            assertEquals(listOf("VFR", "LIFR", "MVFR", "MVFR"), details.periods.map { it.category.name })
            assertNull(details.sharedProbability)
            assertEquals(listOf(listOf(0), listOf(1, 3), listOf(2)), details.tracks.map { row -> row.map { it.index } })
            assertEquals("30% probability", details.periods[2].groups.single().label)
            assertEquals("Temporary (TEMPO) · 40%", details.periods.last().groups.single().label)
            assertEquals(0.25f, details.fraction(start + 3 * hour))
            assertEquals("SCT", base.skyConditions.single().skyCover)
            assertEquals(6.1f, base.visibilitySM)
        }
    }

    @Test fun equalProbabilityWindowsShareALabelAndKeepTheirPublishedTimesAcrossWindChanges() {
        val early = period(0, 4, null, 6.1f, SkyCondition.of("SCT", 2500))
        val change = period(4, 6, "BECMG").apply { timeBecoming = start + 7 * hour }
        val later = period(6, 12, "BECMG").apply { timeBecoming = start + 8 * hour }
        val showers = period(1, 7, "PROB", 2f).apply { probability = 30 }
        val fog = period(9, 12, "PROB30", 0.5f)
        val details = TafDetails(report(early, showers, change, later, fog), utc)
        val [base, windows] = details.tracks
        assertEquals(start + 6 * hour, base[1].to)
        assertEquals(start + 7 * hour, base[1].groups.single().becoming)
        assertEquals("1 h", details.countdown(start + 6 * hour)?.value)
        assertEquals(2, windows.size)
        assertEquals(showers.timeFrom, windows.first().from)
        assertEquals(showers.timeTo, windows.first().to)
        assertEquals(listOf("IFR", "LIFR"), windows.map { it.category.name })
        assertEquals("30% probability", details.conditionalLabel)
        assertTrue(windows.all { it.groups.single().label == "30% probability" })
        assertEquals(30, details.sharedProbability)
    }

    @Test fun eachUpcomingCardCountsDownToItsOwnStartAndSwitchesAtItsBoundaries() {
        val initial = period(0, 5, null, 6f, SkyCondition.of("SKC"))
        val wind = period(5, 12, "FM", 6f, SkyCondition.of("SCT", 2500))
        val showers = period(6, 8, "PROB40", 2f)
        val [first, next, window] = report(initial, wind, showers).periods()
        val now = start + 3 * hour + 15 * 60_000L
        assertEquals("In 1 h", first.timing(start - hour))
        assertEquals("Now", first.timing(now))
        assertEquals("From", next.groups.single().label)
        assertEquals("In 1 h 45 min", next.timing(now))
        assertEquals("In 1 h 44 min", next.timing(now + 60_000L))
        assertEquals("40% probability", window.groups.single().label)
        assertEquals("In 2 h 45 min", window.timing(now))
        assertNull(first.timing(next.from))
        assertEquals("Now", next.timing(next.from))
        assertEquals("In <1 min", window.timing(window.from - 1L))
        assertEquals("In window", window.timing(window.from))
        assertNull(window.timing(window.to))
        assertNull(next.timing(next.to))
    }

    @Test fun changeAtTheBoundaryStartsANewPrevailingPeriodAndResolvesOverlappingWindows() {
        val before = period(0, 12, null, 6f, SkyCondition.of("SKC"))
        val after = period(5, 12, "FM", 6f, SkyCondition.of("BKN", 700))
        val window = period(3, 7, "TEMPO", 4f)
        val details = TafDetails(report(before, window, after), utc)
        val [base, changes] = details.tracks
        val boundary = start + 5 * hour
        assertEquals(boundary, base.first().to)
        assertFalse(base.first().contains(boundary))
        assertTrue(base.last().contains(boundary))
        assertEquals(listOf("MVFR", "IFR"), changes.map { it.category.name })
        assertEquals(boundary, changes.first().to)
        assertEquals(boundary, changes.last().from)
        assertEquals(4, details.periods.map { it.id }.distinct().size)
    }

    @Test fun becomingCarriesOnlyPrevailingConditionsAndFmStartsAfresh() {
        val early = period(0, 4, null, 6f, SkyCondition.of("SKC"))
        val temporary = period(1, 4, "TEMPO", 1f)
        val becoming = period(4, 9, "BECMG", Float.MAX_VALUE, SkyCondition.of("BKN", 1500)).apply {
            timeBecoming = start + 6 * hour
        }
        val missingClouds = period(9, 12, "FM", 6f)
        val details = TafDetails(report(early, temporary, becoming, missingClouds), utc)
        assertEquals(listOf("VFR", "IFR", "MVFR", "UNKNOWN"), details.periods.map { it.category.name })
        assertEquals(start + 6 * hour, details.periods[2].groups.single().becoming)
        assertEquals("2 h", details.countdown(start + 4 * hour)?.value)
        assertEquals("3 h", details.countdown(start + 6 * hour)?.value)
    }

    @Test fun simultaneousFmAndBecomingKeepBothWindReadingsInOneTimelinePeriod() {
        val before = period(0, 2, null, 6.1f, SkyCondition.of("SKC"))
        val fm = period(2, 12, "FM", 6.1f, SkyCondition.of("OVC", 4000)).apply {
            windDirDegrees = 100
            windSpeedKnots = 8
            windGustKnots = 18
        }
        val change = period(2, 10, "BECMG").apply {
            timeBecoming = start + 4 * hour
            windDirDegrees = 90
            windSpeedKnots = 8
        }
        val later = period(10, 12, "FM", 6.1f, SkyCondition.of("FEW", 6000))
        val details = TafDetails(report(before, fm, change, later), utc)
        val track = details.tracks.single()
        assertEquals(3, track.size)
        val transition = track[1]
        assertEquals(fm.timeFrom, transition.from)
        assertEquals(later.timeFrom, transition.to)
        assertEquals(FlightCategory.VFR, transition.category)
        assertEquals(listOf("From", "Becoming (BECMG)"), transition.groups.map { it.label })
        val winds = transition.groups.map { details.fields[it.index].first().value }
        assertTrue(winds.first().endsWith("100° true at 8 kt G18"))
        assertTrue(winds.last().endsWith("090° true at 8 kt"))
        assertEquals("2 h", details.countdown(fm.timeFrom)?.value)
    }

    @Test fun timesRespectTheChosenZoneMidnightAndDaylightSavingChanges() {
        val taf = report(period(0, 12, null, 6f, SkyCondition.of("SKC")))
        val details = TafDetails(taf, utc)
        assertEquals("Dec 22, 19:00 UTC", details.issued)
        assertEquals("Dec 22, 20:00 – Dec 23, 08:00 UTC", details.validity)
        assertEquals(ReportField("In", "1 h"), details.countdown(start - hour))
        assertEquals("Ends in", details.countdown(start)?.label)
        assertNull(details.countdown(taf.validTimeTo))
        val local = TafDetails(taf, ZoneId.of("America/New_York"))
        assertEquals("Dec 22, 15:00 – Dec 23, 03:00 EST", local.validity)
        assertEquals("Dec 22, 15:00 – 18:00 EST", local.range(start, start + 3 * hour))
        val fall = Instant.parse("2026-11-01T05:00:00Z").toEpochMilli()
        assertEquals("Nov 1, 01:00 EDT – 01:00 EST", local.range(fall, fall + hour))
    }

    @Test fun forecastAndPeriodCountdownsUseTheSamePrecisionAndCutoff() {
        val details = TafDetails(report(period(0, 12)), ZoneId.of("America/New_York"))
        val first = details.periods.single()
        val tenDaysBefore = start - 240 * hour
        assertNull(first.timing(tenDaysBefore))
        assertEquals(ReportField("Starts", "Dec 22, 15:00 EST"), details.countdown(tenDaysBefore))
        assertEquals("In 9 d", first.timing(tenDaysBefore + 1))
        assertEquals(ReportField("In", "3 d"), details.countdown(start - 72 * hour))
        assertEquals("In 2 d 23 h", first.timing(start - 72 * hour + 1))
    }

    @Test fun rawTextKeepsProbabilityWithTempoAndIgnoresRemarks() {
        val raw = "TAF AMD KAAA 221900Z 2220/2308 20008KT P6SM SCT030 PROB30 TEMPO 2221/2222 2SM " +
            "FM230100 VRB04KT BECMG 2302/2303 4SM RMK TEMPO TEST"
        val text = TafText(raw)
        assertEquals("Amended", text.revision)
        assertEquals("Corrected", TafText(raw.replace("AMD", "COR")).revision)
        assertEquals(4, text.formatted.lines().size)
        assertTrue(text.formatted.contains("\nPROB30 TEMPO 2221/2222 2SM\nFM230100"))
        assertEquals(raw, text.formatted.replace('\n', ' '))
        assertTrue(report().apply { rawText = "TAF KAAA 221900Z 2220/2308 CNL=" }.cancelled)
        assertFalse(report().apply { rawText = "TAF KAAA 221900Z 2220/2308 RMK NIL" }.cancelled)
    }

    @Test fun onlyTheMatchingWindShearGroupIsUsedWhenXmlOmitsIt() {
        val raw = "TAF KAAA 221900Z 2220/2308 20008KT P6SM SCT030 FM230100 15011KT P6SM FEW010 WS020/20040KT"
        val original = period(0, 5, null, 6.1f, SkyCondition.of("SCT", 3000))
        val fm = period(5, 12, "FM", 6.1f, SkyCondition.of("FEW", 1000))
        val taf = report(original, fm).apply { rawText = raw }
        val details = TafDetails(taf, utc)
        assertTrue(details.fields.first().none { it.label == "Wind shear" })
        assertEquals("SSW 200° true at 40 kt · 2,000 ft AGL", details.fields.last().last().value)
        assertNull(details.text.shear(1, period(4, 12, "FM")))
        assertNull(TafText(raw.replace("WS020", "RMK WS020")).shear(1, fm))
        fm.windShearSpeedKnots = 45
        assertEquals(45, details.text.shear(1, fm)?.speed)
        assertEquals(raw, taf.rawText)
    }

    @Test fun verticalVisibilityLayersWindAndHazardsUseReportedMeasurements() {
        val fog = period(0, 4, null, 4f).apply {
            vertVisibilityFeet = 300
            windSpeedKnots = 0
            icingConditions += IcingCondition(4, 2500)
            turbulenceConditions += TurbulenceCondition(6, 1000, 5000)
        }
        val fm = period(4, 12, "FM", 6.1f, SkyCondition.of("SCT", 400), SkyCondition.of("BKN", 2200)).apply {
            windDirDegrees = 270
            windSpeedKnots = 12
            windGustKnots = 21
        }
        val details = TafDetails(report(fog, fm), utc, -10f)
        assertEquals(listOf("LIFR", "MVFR"), details.periods.map { it.category.name })
        val [first, last] = details.fields
        assertEquals("Calm", first.first().value)
        assertEquals("300 ft AGL", first.single { it.label == "Vertical visibility" }.value)
        assertTrue(first.single { it.label == "Icing" }.value.contains("2,500 ft AGL and above"))
        assertTrue(first.single { it.label == "Turbulence" }.value.endsWith("1,000 to 5,000 ft AGL"))
        assertEquals(ReportField("Wind", "W 270° true at 12 kt G21", barb = WindBarb(260, 12)), last.first())
        assertEquals(listOf("6+ SM", "2,200 ft AGL", "Scattered clouds at 400 ft AGL", "Broken clouds at 2,200 ft AGL"),
            last.drop(1).map { it.value })
    }

    @Test fun savedWeatherSymbolsCannotReplaceLiveCodesOrDrawableIds() {
        val saved = WxSymbol("BR", 0, "Saved description")
        val parsed = mutableListOf<WxSymbol>()
        WxSymbol.parseWxSymbols(parsed, "  -SHRADZ BR  +TSRA  ")
        assertEquals(listOf("-SHRA", "DZ", "BR", "+TSRA"), parsed.map { it.symbol })
        assertEquals("Mist", parsed[2].description)
        assertEquals(R.drawable.br, parsed[2].drawable)
        assertEquals(R.drawable.br, listOf(saved).weatherFields().single().icon)
        assertEquals("Saved description", saved.description)
    }

    @Test fun multipleWeatherCodesKeepIntensityAndUseOneLabel() {
        val shower = period(1, 3, "PROB", 3f).apply {
            probability = 30
            WxSymbol.parseWxSymbols(wxList, "-SHRA -SHDZ BR")
        }
        val fields = TafDetails(report(shower), utc).fields.single().drop(1)
        assertEquals(listOf("Weather", null, null), fields.map { it.label })
        assertEquals(listOf(false, true, true), fields.map { it.continuation })
        assertEquals(listOf("Light rainshowers", "Light drizzle showers", "Mist"), fields.map { it.value })
    }

    @Test fun parseKeepsPastPeriodsStationIdentityAndMissingFields() {
        val xml = folder.newFile("taf.xml")
        xml.writeText("""
            <data><TAF><station_id>KAAA</station_id><raw_text>TAF KAAA 221900Z 2220/2308 VRB05KT P6SM SKC</raw_text>
              <issue_time>2020-12-22T19:00:00.000Z</issue_time>
              <valid_time_from>2020-12-22T20:00:00Z</valid_time_from><valid_time_to>2020-12-23T08:00:00Z</valid_time_to>
              <forecast>
                <fcst_time_from>2020-12-22T20:00:00Z</fcst_time_from><fcst_time_to>2020-12-23T08:00:00Z</fcst_time_to>
                <wind_dir_degrees>VRB</wind_dir_degrees><wind_speed_kt>5</wind_speed_kt>
                <visibility_statute_mi>6+</visibility_statute_mi><sky_condition sky_cover="SKC"/>
                <wind_gust_kt/><altim_in_hg/><vert_vis_ft/><wx_string/>
              </forecast>
              <forecast>
                <fcst_time_from>2020-12-22T21:00:00Z</fcst_time_from><fcst_time_to>2020-12-22T23:00:00Z</fcst_time_to>
                <change_indicator>TEMPO</change_indicator><probability>30</probability>
                <visibility_statute_mi>2</visibility_statute_mi><wx_string>-RA</wx_string>
                <sky_condition sky_cover="FEW" cloud_base_ft_agl="4000" cloud_type="TCU"/>
                <sky_condition sky_cover="SCT" cloud_base_ft_agl="5800" cloud_type="CB"/>
              </forecast>
            </TAF><TAF><station_id>KBBB</station_id></TAF></data>
        """.trimIndent())
        val taf = TafParser().parse(xml, "KAAA")
        assertEquals("KAAA", taf.stationId)
        assertEquals(2, taf.forecasts.size)
        val details = TafDetails(taf, utc)
        assertEquals(listOf("Variable at 5 kt", "6+ SM", "Sky clear"), details.fields.first().map { it.value })
        assertEquals("Temporary · 30%", details.conditionalLabel)
        assertEquals(listOf("Light rain", "Few clouds at 4,000 ft AGL (TCU)", "Scattered clouds at 5,800 ft AGL (CB)"),
            details.fields.last().takeLast(3).map { it.value })
        assertEquals(listOf("VFR", "IFR"), details.periods.map { it.category.name })
        assertFalse(TafParser().parse(xml, "KCCC").isValid)
    }
}
