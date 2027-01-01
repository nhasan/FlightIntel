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

package com.nadmm.airports.afd.runway

import com.nadmm.airports.R
import com.nadmm.airports.afd.LandingArea
import com.nadmm.airports.afd.RunwayWind
import com.nadmm.airports.utils.DataUtils
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RunwayDetailsTest {
    private val runway = LandingArea("06/24", 6006, 150, "Asphalt · Good", "06", "24", emptyList(), 58)
    private val pad = LandingArea("H1", 64, 64, "Asphalt · Good", "H1", "", emptyList(), null)

    private fun ends(vararg values: Pair<String, String>, area: LandingArea = runway, declination: Float = 0f) =
        runwayEnds(area, declination, emptyMap(), values.toMap()::get)

    private fun EndTable.values(label: String) = rows.single { it.label == label }.values

    @Test fun runwaySymbolsChangeOnlyAboveEachPublishedLengthThreshold() {
        val symbols = listOf(
            R.drawable.runway0_24, R.drawable.runway1_24, R.drawable.runway2_24, R.drawable.runway3_24,
            R.drawable.runway4_24, R.drawable.runway5_24, R.drawable.runway6_24, R.drawable.runway7_24,
            R.drawable.runway8_24, R.drawable.runway9_24,
        )
        for ([index, length] in (2000..10000 step 1000).withIndex()) {
            assertEquals(symbols[index], runway.copy(length = length).symbol())
            assertEquals(symbols[index + 1], runway.copy(length = length + 1).symbol())
        }
    }

    @Test fun helipadSymbolTakesPrecedenceOverRunwayLength() {
        assertEquals(R.drawable.helipad_24, pad.symbol())
        assertEquals(R.drawable.helipad_24, pad.copy(id = "h2", length = 3100).symbol())
    }

    @Test fun trentonKeepsBothArrestingDevicesAndLinksTheIlsOnlyTo06() {
        val columns = mapOf(
            "BASE_END_HEADING" to "46", "RECIPROCAL_END_HEADING" to "226",
            "BASE_END_ILS_TYPE" to "ILS", "BASE_END_APCH_LIGHT_SYSTEM" to "MALSR",
            "BASE_END_REIL_AVAILABLE" to "", "RECIPROCAL_END_REIL_AVAILABLE" to "Y",
            "RECIPROCAL_END_VISUAL_GLIDE_SLOPE" to "P4L", "RECIPROCAL_END_GLIDE_ANGLE" to "3.0",
        )
        val devices = mapOf("06" to listOf("EMAS"), "24" to listOf("EMAS"))
        val ends = runwayEnds(runway, 12f, devices, columns::get) { id, type -> id == "06" && type == "ILS" }
        assertEquals(listOf("06", "24"), ends.map { it.id })
        assertEquals(listOf("058°", "238°"), ends.endTable().values("Magnetic heading"))
        assertEquals(listOf("EMAS", "EMAS"), ends.endTable().values("Arresting device"))
        val aids = ends.aidsTable()
        assertEquals(listOf("ILS", null), aids.rows.single { it.ils }.values)
        assertTrue(ends.first().aids.hasIlsDetails)
        assertFalse(ends.last().aids.hasIlsDetails)
        assertEquals(listOf(null, "Yes"), aids.values("REIL"))
        assertEquals(listOf(null, "PAPI-4L"), aids.values("Visual glide slope"))
        assertEquals(listOf(null, "3.00°"), aids.values("Glide angle"))
        assertTrue(ends.approachDescriptions().single().contains("MALSR"))
    }

    @Test fun showThePublishedAidButOnlyLinkToMatchingDetails() {
        val area = runway.copy(id = "01L/19R", base = "01L", reciprocal = "19R")
        val columns = mapOf("BASE_END_ILS_TYPE" to "MLS", "RECIPROCAL_END_ILS_TYPE" to "ILS/DME")
        val records = setOf("19R" to "ILS/DME", "01L" to "ILS", "01R" to "MLS")
        val ends = runwayEnds(area, 0f, emptyMap(), columns::get) { id, type -> id to type in records }
        assertEquals(listOf("MLS", "ILS/DME"), ends.aidsTable().values("Landing system"))
        assertFalse(ends.first().aids.hasIlsDetails)
        assertTrue(ends.last().aids.hasIlsDetails)
    }

    @Test fun retainNonpositiveElevationsAndDistinguishUnreportedFromNo() {
        val ends = ends(
            "BASE_END_RUNWAY_ELEVATION" to "-55.1", "RECIPROCAL_END_RUNWAY_ELEVATION" to "0",
            "BASE_END_RIGHT_TRAFFIC" to "", "RECIPROCAL_END_RIGHT_TRAFFIC" to "Y",
            "BASE_END_MARKING_TYPE" to "NONE", "RECIPROCAL_END_MARKING_TYPE" to "",
            "BASE_END_REIL_AVAILABLE" to "N", "RECIPROCAL_END_REIL_AVAILABLE" to "",
            "BASE_END_TDZ_ELEVATION" to "-50",
        )
        assertEquals(listOf("-55.1 ft", "0 ft"), ends.endTable().values("Elevation MSL"))
        assertEquals(listOf(null, "Right"), ends.endTable().values("Traffic pattern"))
        assertEquals(listOf("None", null), ends.endTable().values("Markings"))
        assertEquals(listOf("No", null), ends.aidsTable().values("REIL"))
        assertEquals(listOf("-50 ft", null), ends.distancesTable().values("TDZ elevation MSL"))
        assertEquals("Threshold and touchdown zone", ends.distanceHeading())
        assertFalse(ends.endTable().rows.any { it.label == "Displaced threshold" })
    }

    @Test fun separateParallelRunwayEndsAndNeverInferDeclaredDistances() {
        val area = runway.copy(id = "04L/22R", base = "04L", reciprocal = "22R")
        val ends = ends(
            "BASE_END_TORA" to "11351", "RECIPROCAL_END_TORA" to "12079",
            "BASE_END_LDA" to "11010", "RECIPROCAL_END_LDA" to "7795",
            "BASE_END_DISPLACED_THRESHOLD_LENGTH" to "460", "RECIPROCAL_END_DISPLACED_THRESHOLD_LENGTH" to "3424",
            "RECIPROCAL_END_LAHSO_DISTANCE" to "3800", "RECIPROCAL_END_LAHSO_RUNWAY" to "13R",
            "BASE_END_CENTERLINE_LIGHTS_AVAILABLE" to "Y", "RECIPROCAL_END_TOUCHDOWN_LIGHTS_AVAILABLE" to "N",
            area = area,
        )
        assertEquals(listOf("Yes", null), ends.aidsTable().values("Centerline lights"))
        assertEquals(listOf(null, "No"), ends.aidsTable().values("Touchdown lights"))
        assertTrue(ends(area = area).aidsTable().rows.isEmpty())
        assertEquals(listOf("460 ft", "3,424 ft"), ends.endTable().values("Displaced threshold"))
        val distances = ends.distancesTable()
        assertEquals("Declared distances", ends.distanceHeading())
        assertEquals(listOf("11,351 ft", "12,079 ft"), distances.values("TORA"))
        assertEquals(listOf("11,010 ft", "7,795 ft"), distances.values("LDA"))
        assertEquals(listOf(null, "3,800 ft to 13R"), distances.values("LAHSO"))
        assertEquals(listOf("TORA", "LDA", "LAHSO"), distances.rows.map { it.label })
        assertTrue(ends(area = area).distancesTable().rows.isEmpty())
    }

    @Test fun padUsesItsOwnElevationAndKeepsOnlyItsOwnRemarksAndSharedLighting() {
        val end = ends(
            "BASE_END_MARKING_TYPE" to "BSC", "BASE_END_MARKING_CONDITION" to "G",
            "BASE_END_RUNWAY_ELEVATION" to "204", "BASE_END_HEADING" to "120", area = pad,
        ).single()
        assertEquals("H1", end.id)
        assertNull(end.traffic)
        assertNull(end.heading)
        assertEquals(204f, end.elevation)
        assertEquals("Basic", end.markings)
        assertEquals("Good", end.condition)
        val notes = listOf("A30-H1" to "LOCATION", "A30-H2" to "OTHER", "A31-H1" to "LOCATION", "A81-APT" to "LIGHTS")
        val grouped = groupRemarks(pad, listOf(end), notes)
        assertEquals(mapOf("Helipad H1" to listOf("LOCATION"), "Airport lighting" to listOf("LIGHTS")), grouped)
    }

    @Test fun loneEndRemarksRemainVisibleAndDoNotLeakBetweenRunways() {
        val notes = listOf("A58-24" to "POLE", "A33-06/24" to "SURFACE", "A58-24L" to "OTHER", "A42-06" to "NOTE")
        val grouped = groupRemarks(runway, ends(), notes)
        assertEquals(listOf("Runway 06/24", "Runway 06", "Runway 24"), grouped.keys.toList())
        assertEquals(listOf("POLE"), grouped["Runway 24"])
        assertEquals(mapOf("Runway 06" to listOf("NOTE")), groupRemarks(runway, ends(), notes.takeLast(1)))
    }

    @Test fun monteVistaKeepsBothRunwayRemarksAndExcludesTheOtherLandingArea() {
        val area = runway.copy(id = "10/28", base = "10", reciprocal = "28")
        val notes = listOf(
            "A33-10/28" to "EXTREME CROSSWIND USE ONLY.", "A33-10/28 1" to "SOFT WHEN WET.",
            "A33-16/34" to "SANDY & SOFT.", "A33-16/34 1" to "OTHER",
        )
        assertEquals(
            mapOf("Runway 10/28" to listOf("EXTREME CROSSWIND USE ONLY.", "SOFT WHEN WET.")),
            groupRemarks(area, ends(area = area), notes),
        )
    }

    @Test fun numberedEndRemarksMatchTheCompleteIdAndOnlyANumericSequenceIsRemoved() {
        val area = runway.copy(id = "09L/27R", base = "09L", reciprocal = "27R")
        val notes = listOf(
            "A42-09L 1" to "NO CNTRLN.", "A42-09R 1" to "OTHER", "A42-09L B" to "OTHER",
            "A42-27R 12" to "MARKINGS", "A42-09 1" to "OTHER", "A42-09L/27R 1" to "BOTH",
        )
        assertEquals(
            mapOf("Runway 09L/27R" to listOf("BOTH"), "Runway 09L" to listOf("NO CNTRLN."),
                "Runway 27R" to listOf("MARKINGS")),
            groupRemarks(area, ends(area = area), notes),
        )
    }

    @Test fun helipadSequencesKeepHyphensAndDoNotMatchJustTheLastPartOfTheId() {
        val notes = listOf(
            "A42-H1" to "FATO", "A42-H1 1" to "FADED YELLOW OUTLINE.", "A42-H11 1" to "OTHER",
            "A30-H-A" to "WEST", "A30-H-A 1" to "MARKED", "A30-X-H1" to "OTHER",
        )
        assertEquals(
            mapOf("Helipad H1" to listOf("FATO", "FADED YELLOW OUTLINE.")),
            groupRemarks(pad, ends(area = pad), notes),
        )
        val area = pad.copy(id = "H-A", base = "H-A")
        assertEquals(mapOf("Helipad H-A" to listOf("WEST", "MARKED")), groupRemarks(area, ends(area = area), notes))
    }

    @Test fun paloAltoBermsAreNotRepeatedAndOnlyTheMatchingEndsAreFiltered() {
        val area = runway.copy(id = "13/31", base = "13", reciprocal = "31")
        val ends = ends(
            "BASE_END_CONTROLLING_OBJECT" to "BERM", "BASE_END_CONTROLLING_OBJECT_HEIGHT" to "8",
            "BASE_END_CONTROLLING_OBJECT_DISTANCE" to "300", "BASE_END_CONTROLLING_OBJECT_LIGHTED" to "L",
            "RECIPROCAL_END_CONTROLLING_OBJECT" to "BERM", "RECIPROCAL_END_CONTROLLING_OBJECT_HEIGHT" to "5",
            "RECIPROCAL_END_CONTROLLING_OBJECT_DISTANCE" to "230", "RECIPROCAL_END_CONTROLLING_OBJECT_LIGHTED" to "L",
            area = area,
        )
        val notes = listOf(
            "A57-13" to "RY 13 +8 FT DIKE 300 FT FROM RY END, OBSTN LGTD.",
            "A57-31" to "RY 31 +5 FT DIKE 230 FT FROM RY END, OBSTN LGTD.",
        )
        assertTrue(groupRemarks(area, ends, notes).isEmpty())
        assertTrue(groupRemarks(area, ends, notes.map { [code, text] -> "$code 1" to text }).isEmpty())
        val withLighting = groupRemarks(area, ends, notes + ("A81-APT" to "LIGHTING"))
        assertEquals(mapOf("Airport lighting" to listOf("LIGHTING")), withLighting)
        val withoutObjects = groupRemarks(area, ends(area = area), notes)
        assertEquals(listOf(notes.first().second), withoutObjects["Runway 13"])
        assertEquals(listOf(notes.last().second), withoutObjects["Runway 31"])
    }

    @Test fun preserveAdditionalObstaclesOffsetsAndQualificationsOnTheSameEnd() {
        val ends = ends(
            "BASE_END_CONTROLLING_OBJECT" to "TREE", "BASE_END_CONTROLLING_OBJECT_HEIGHT" to "87",
            "BASE_END_CONTROLLING_OBJECT_DISTANCE" to "2120", "BASE_END_CONTROLLING_OBJECT_OFFSET" to "790R",
            "BASE_END_CONTROLLING_OBJECT_SLOPE" to "22",
        )
        val duplicate = "RWY 06, 87 FT TREE 2,120 FT FM RWY END 790 FT R."
        val pole = "RWY 06, 185 FT LGTD POLE; 100 FT FROM THRESHOLD, 500 FT R."
        val other = listOf(
            pole, "APCH RATIO 22:1 TO DTHR.", "87 FT LGTD TREE 2120 FT FM RWY END.",
            "87 FT TREE 2120 FT FM RWY END 790 FT L.", "$duplicate SEE ADDITIONAL MARKINGS.",
        )
        val notes = other.map { "A58-06" to it } + listOf(
            "A58-06" to duplicate, "A57-06" to "APCH SLOPE 22:1.", "A52-24" to "TREE",
        )
        val grouped = groupRemarks(runway, ends, notes)
        assertEquals(other, grouped["Runway 06"])
        assertEquals(listOf("TREE"), grouped["Runway 24"])
    }

    @Test fun oppositeEndsReverseHeadTailAndCrosswindsAndKeepTheSameGustFactor() {
        val ends = ends("BASE_END_HEADING" to "46", "RECIPROCAL_END_HEADING" to "226", declination = 14f)
        val wind = RunwayWind("KTTN", 100L, 90, 12, 20)
        val table = wind.components(ends)
        assertEquals(listOf("10 kt", null), table.values("Headwind"))
        assertEquals(listOf(null, "10 kt"), table.values("Tailwind"))
        assertEquals(listOf("6 kt right", "6 kt left"), table.values("Crosswind"))
        assertEquals(listOf("4 kt", "4 kt"), table.values("Gust factor"))
        val aligned = wind.copy(magneticDirection = 240, gust = null).components(ends)
        assertEquals(listOf("0 kt", "0 kt"), aligned.values("Crosswind"))
        assertEquals(listOf("12 kt", null), aligned.values("Tailwind"))
        assertFalse(aligned.rows.any { it.label == "Gust factor" })
        assertTrue(wind.components(ends(area = pad)).rows.isEmpty())
    }

    @Test fun headingsUseTheOppositeAxisBeforeFallingBackToTheEndNumber() {
        val fromReciprocal = ends("RECIPROCAL_END_HEADING" to "226", declination = 12f)
        assertEquals(listOf("058°", "238°"), fromReciprocal.endTable().values("Magnetic heading"))
        assertEquals(listOf("060° (est.)", "240° (est.)"), ends().endTable().values("Magnetic heading"))
        assertEquals("360°", 0.headingText())
        val single = ends(area = runway.copy(id = "B1", base = "B1", reciprocal = ""))
        assertNull(single.single().heading)
        assertTrue(single.endTable().rows.isEmpty())
    }

    @Test fun obstructionsKeepOffsetLightingAndSlopeWithTheCorrectEnd() {
        val ends = ends(
            "BASE_END_CONTROLLING_OBJECT" to "TREE", "BASE_END_CONTROLLING_OBJECT_HEIGHT" to "87",
            "BASE_END_CONTROLLING_OBJECT_DISTANCE" to "2120", "BASE_END_CONTROLLING_OBJECT_OFFSET" to "790R",
            "BASE_END_CONTROLLING_OBJECT_LIGHTED" to "LM", "BASE_END_CONTROLLING_OBJECT_SLOPE" to "22",
            "RECIPROCAL_END_CONTROLLING_OBJECT_SLOPE" to "34",
        )
        val tree = requireNotNull(ends.first().obstruction)
        assertEquals("Tree", tree.name)
        assertEquals(87, tree.height)
        assertEquals(2120, tree.distance)
        assertEquals("790 ft right", tree.offset)
        assertEquals("Marked and lighted", tree.lighting)
        assertEquals(22, tree.slope)
        assertNull(ends.last().obstruction)
        assertEquals("125 ft", DataUtils.decodeControllingObjectOffset("125"))
        assertEquals("100 ft both sides", DataUtils.decodeControllingObjectOffset("100B"))
        assertEquals("Both sides", DataUtils.decodeControllingObjectOffset("L/R"))
        assertEquals("Left", DataUtils.decodeControllingObjectOffset("L"))
        assertEquals("Power line", DataUtils.decodeControllingObject("PLINE"))
        assertEquals("PLINE TREE", DataUtils.decodeControllingObject("PLINE TREE"))
        assertEquals("UNK", DataUtils.decodeControllingObjectOffset("UNK"))
    }

    @Test fun aLongEquipmentListDoesNotLoseAnyValues() {
        val devices = mapOf("24" to listOf("BAK-12B", "BAK-14"))
        val ends = runwayEnds(runway, 0f, devices, mapOf(
            "BASE_END_RVR_LOCATIONS" to "TMR", "RECIPROCAL_END_ILS_TYPE" to "LOC/DME",
            "BASE_END_APCH_LIGHT_SYSTEM" to "ALSF2", "RECIPROCAL_END_APCH_LIGHT_SYSTEM" to "ALSF2",
        )::get)
        assertEquals(listOf(null, "BAK-12B\nBAK-14"), ends.endTable().values("Arresting device"))
        assertEquals(listOf("Touchdown, Midpoint, Rollout", null), ends.aidsTable().values("RVR equipment"))
        assertEquals(listOf(null, "LOC/DME"), ends.aidsTable().values("Landing system"))
        assertFalse(ends.last().aids.hasIlsDetails)
        assertEquals(1, ends.approachDescriptions().size)
    }
}
