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

package com.nadmm.airports.afd.communications

import com.nadmm.airports.afd.RadioAssignment
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FrequenciesTest {
    private val kennedy = RadioCalls("Kennedy", "New York", "New York")

    @Test fun toweredServicesPreserveRunwaysAndOrderPrimaryBeforeSecondary() {
        val frequencies = Frequencies(true).apply {
            add("GND/S", "121.65", kennedy)
            add("LCL/P", "123.9 ;RWY 04L/22R, 13R/31L", kennedy)
            add("GND/P", "121.9", kennedy)
            add("D-ATIS", "128.725 ;ARR/DEP")
            add("D-ATIS", "115.4 ;ARR-SW")
            add("LCL/P", "119.1 ;RWY 04R/22L, 13L/31R", kennedy)
            add("UNICOM", "122.95")
            add("RAMP CTL", "125.05")
            add("CD PRE TAXI CLNC", "135.05")
        }.groups().getValue(FrequencySection.LOCAL)
        assertEquals(listOf("TWR", "GND", "D-ATIS", "Clearance", "Ramp", "UNICOM"), frequencies.map { it.label })
        assertEquals("Kennedy", frequencies.first().facility)
        assertEquals(RadioAssignment("119.100", "RWY 04R/22L, 13L/31R"), frequencies.first().assignments.first())
        assertEquals(
            listOf(RadioAssignment("121.900", "Primary"), RadioAssignment("121.650", "Secondary")),
            frequencies[1].assignments,
        )
        assertEquals(listOf("Arrival · Southwest", "Arrival and departure"), frequencies[2].assignments.map { it.purpose })
        assertEquals("Pre-taxi", frequencies[3].assignments.single().purpose)
    }

    @Test fun identicalNonToweredChannelsAppearOnceWithBothRoles() {
        val groups = Frequencies(false).apply {
            add("ATIS", "117.8T")
            add("UNICOM", "123.000")
            add("CTAF", "123")
            add("APCH/P DEP/P", "126.125", RadioCalls(approach = "Syracuse", departure = "Syracuse"))
        }.groups()
        val local = groups.getValue(FrequencySection.LOCAL)
        assertEquals(listOf("CTAF / UNICOM", "ATIS"), local.map { it.label })
        assertEquals(listOf(RadioAssignment("123.000", "")), local.first().assignments)
        assertEquals("117.800T", local.last().assignments.single().frequency)
        val approach = groups.getValue(FrequencySection.APPROACH).single()
        assertEquals("Syracuse", approach.label)
        assertEquals(RadioAssignment("126.125", "Approach and departure"), approach.assignments.single())
    }

    @Test fun towerAndGroundShowUnqualifiedAliasesInline() {
        val groups = Frequencies(true).apply {
            add("CTAF", "120.700")
            add("LCL/P", "120.7")
            add("GND/P", "121.9")
            add("CD/P", "121.900")
            add("UNICOM", "122.95")
        }.groups().getValue(FrequencySection.LOCAL)
        assertEquals(listOf("TWR", "GND", "UNICOM"), groups.map { it.label })
        assertEquals("Also CTAF", groups[0].assignments.single().purpose)
        assertEquals("Also clearance", groups[1].assignments.single().purpose)
    }

    @Test fun preserveEachRestrictionEvenWithSharedFrequencies() {
        val groups = Frequencies(true).apply {
            add("GND/P", "121.9")
            add("CD/P", "121.9 ;WHEN TWR CLSD")
            add("LCL/P", "281.55 ;RWY 04L/22R")
            add("LCL/P", "281.550 ;RWY 04R/22L")
            add("LCL/P", "281.550 ;RWY 04R/22L")
            add("CLASS B", "281.55 ;WITHIN 8 NM")
            add("EMERG", "121.5")
            add("EMERG", "243.0")
        }.groups()
        val local = groups.getValue(FrequencySection.LOCAL)
        assertEquals("WHEN TWR CLSD", local.single { it.label == "Clearance" }.assignments.single().purpose)
        val uhf = groups.getValue(FrequencySection.UHF)
        assertEquals("RWY 04L/22R\nRWY 04R/22L", uhf.single { it.label == "TWR" }.assignments.single().purpose)
        assertEquals("WITHIN 8 NM", uhf.single { it.label == "Class B" }.assignments.single().purpose)
        val emergency = groups.getValue(FrequencySection.EMERGENCY).flatMap { it.assignments }
        assertEquals(setOf("121.500", "243.000"), emergency.map { it.frequency }.toSet())
    }

    @Test fun secondaryFrequenciesRetainSuffixAndExtraUsesWithoutSubstringsBecomingServices() {
        val groups = Frequencies(true).apply {
            add("APCH/S", "109.5T", kennedy)
            add("APCH/P IC", "128.125", kennedy)
            add("APCH/S DEP/S", "123.7R", kennedy)
            add("GNDLF STAR", "123.7")
            add("CITRUS DP", "123.7")
            add("PMSV METRO", "38.3FM")
            add("OPS", "3123X ;MOBILE AIR")
            add("D-ATIS", "")
        }.groups()
        assertFalse(FrequencySection.LOCAL in groups)
        assertEquals("Primary · IC", groups.getValue(FrequencySection.APPROACH).single().assignments.single().purpose)
        val extra = groups.getValue(FrequencySection.ADDITIONAL).associate { it.label to it.assignments.single() }
        assertEquals(RadioAssignment("109.500T", "Secondary"), extra["Approach"])
        assertEquals("123.700R", extra.getValue("New York").frequency)
        assertEquals("GNDLF", extra.getValue("STAR").purpose)
        assertEquals("CITRUS", extra.getValue("DP").purpose)
        assertEquals("38.300FM", extra.getValue("PMSV METRO").frequency)
        assertEquals(RadioAssignment("3123X", "MOBILE AIR"), extra["OPS"])
    }

    @Test fun centersKeepSiteAltitudeAndUnknownIdentifier() {
        val groups = Frequencies(false).apply {
            addCenter("ZAN", "125.2", "Bethel", "RCAG", "Low")
            addCenter("ZYZ", "135.1", "", "", "")
            addCenter("ZAN", "372.0", "Bethel", "RCAG", "Low")
        }.groups()
        val centers = groups.getValue(FrequencySection.CENTER)
        assertEquals(listOf("Anchorage Center", "ZYZ"), centers.map { it.label })
        assertEquals("Bethel RCAG · Low altitude", centers.first().assignments.single().purpose)
        assertEquals("372.000", groups.getValue(FrequencySection.UHF).single().assignments.single().frequency)
    }

    @Test fun centerNotesAndChartFlagsStayWithThePublishedAssignment() {
        val groups = Frequencies(false).apply {
            addCenter("ZAN", "132.75", "Dillingham", "RCAG", "Low", remark = "KING SALMON RCAG IS BACKUP.")
            addCenter("ZAN", "119.7", "Kenai", "RCAG", "Low/High", uncharted = true)
            addCenter("ZYL", "132.275", "El Centro", "RCAG", "Low/High", name = "Yuma Cerap")
        }.groups().getValue(FrequencySection.CENTER)
        val [anchorage, yuma] = groups
        assertEquals("Yuma Cerap", yuma.label)
        assertEquals("Kenai RCAG · Low/High altitude · Uncharted", anchorage.assignments.first().purpose)
        assertEquals("Dillingham RCAG · Low altitude · KING SALMON RCAG IS BACKUP.", anchorage.assignments.last().purpose)
    }

    @Test fun aSecondaryAirspaceChannelAndEmergencyBandsStayDistinct() {
        val groups = Frequencies(false).apply {
            add("CLASS C/S", "120.45")
            add("EMERG", "243")
            add("EMERG", "121.5")
        }.groups()
        assertEquals("Secondary", groups.getValue(FrequencySection.AIRSPACE).single().assignments.single().purpose)
        assertEquals(listOf("VHF", "UHF"), groups.getValue(FrequencySection.EMERGENCY).map { it.label })
    }

    @Test fun blankChannelsDoNotCreateGroupsAndUnknownValuesAreReadable() {
        val frequencies = Frequencies(false)
        frequencies.add("GND/P", " ;NO FREQ")
        frequencies.add("CTAF", " ")
        assertTrue(frequencies.groups().isEmpty())
        frequencies.add("CUSTOM", "unassigned ;AS PUBLISHED")
        val other = frequencies.groups().getValue(FrequencySection.ADDITIONAL).single()
        assertEquals(RadioAssignment("unassigned", "AS PUBLISHED"), other.assignments.single())
    }
}
