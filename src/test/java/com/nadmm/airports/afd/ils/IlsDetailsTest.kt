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

package com.nadmm.airports.afd.ils

import com.nadmm.airports.afd.AirportListDataModel
import com.nadmm.airports.afd.AirportOverview
import com.nadmm.airports.afd.AirportRecord
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class IlsDetailsTest {
    private fun row(vararg columns: Pair<String, String>) = IlsRow(mapOf(*columns)::get)

    private val airport = AirportListDataModel(
        siteNumber = "16269.*A", icao = "KSYR", faa = "SYR", name = "Syracuse Hancock Intl",
        city = "Syracuse", state = "NY", use = "PU", tower = "Y", status = "O", elevation = 421f,
        ctaf = "", unicom = "", fuel = "",
    )
    private val overview = AirportOverview(airport, null, null, emptyList(), emptyList())

    private fun system(category: String?, vararg remarks: String) =
        IlsDetails(overview, "I-SYR", category, null, null, null, null, emptyList(), remarks.toList())

    @Test fun moveOnlyTheFullClassificationLineIntoTheSummary() {
        val trenton = system("I", "OUTER MARKER FACILITY TYPE: COMLO", "ILS CLASSIFICATION CODE IB",
            "ILS UNMONITORED WHEN ATCT CLOSED.")
        assertEquals("IB", trenton.classification)
        assertNull(trenton.category)
        assertEquals(listOf("OUTER MARKER FACILITY TYPE: COMLO", "ILS UNMONITORED WHEN ATCT CLOSED."), trenton.remarks)

        val syracuse = system("II", "ILS CLASSIFICATION CODE IIE.")
        assertEquals("IIE", syracuse.classification)
        assertNull(syracuse.category)
        assertTrue(syracuse.remarks.isEmpty())
    }

    @Test fun preserveADistinctCategoryAlongsideTheFacilityClass() {
        val kennedy = system("IIIB", "ILS CLASSIFICATION CODE IIIE")
        assertEquals("IIIB", kennedy.category)
        assertEquals("IIIE", kennedy.classification)
        assertTrue(kennedy.remarks.isEmpty())
        val birmingham = system("I", "ILS CLASSIFICATION CODE IIE.")
        assertEquals("I", birmingham.category)
        assertEquals("IIE", birmingham.classification)
        assertNull(system(null, "ILS CLASSIFICATION CODE IB").category)
        assertEquals("II", system("II").category)
    }

    @Test fun acceptFaddsClassificationVariantsAndKeepTheCompleteCode() {
        val variants = listOf(
            "ILS CLASSIFICATION CODE: IE", "ILS CLASSIFICATION CODE OF  IE.", "ILS CLASSIFICATION 1E.",
            "ILS CLASSIFICATION CODE  'IE'.", "ILS CLASSIFICATION CODE \"IE\".", "ILS CLASSIFICATION I/E.",
            "classification code ie.", "ILS PERFORMANCE CLASS IE.", "ILS CLASSIFICATON CODE IE.",
        )
        for (text in variants) assertEquals(text, "IE", system("I", text).classification)
        val duplicate = system("I", *variants.toTypedArray())
        assertTrue(duplicate.remarks.isEmpty())
        assertEquals("IE", duplicate.classification)
        assertEquals("IIIE3", system("III", "ILS CLASSIFICATION CODE III/E/3.").classification)
    }

    @Test fun retainConflictingCodesMalformedRemarksAndOperationalQualifications() {
        val notes = listOf(
            "ILS CLASSIFICATION CODE IE.", "ILS CLASSIFICATION CODE IT.",
            "ILS CLASSIFICATION CODE IA WHEN TWR CLSD.", "ILS CLASSIFICATION CODE IF.",
            "ILS CLASSIFICATION CODE IIIE5", "CAT II ILS NOT AVBL WHEN TWR CLSD.",
        )
        val conflicting = system("I", *notes.toTypedArray())
        assertEquals("I", conflicting.category)
        assertNull(conflicting.classification)
        assertEquals(notes, conflicting.remarks)
        val qualified = system("I", *notes.drop(1).toTypedArray())
        assertEquals("IT", qualified.classification)
        assertEquals(notes.drop(2), qualified.remarks)
    }

    @Test fun magneticCourseKeepsTheSystemsFractionalBearingAndLeadingZeroes() {
        assertEquals("058.47°\u00a0M", magneticCourse("58.47"))
        assertEquals("280°\u00a0M", magneticCourse("280.0"))
        assertEquals("000.01°\u00a0M", magneticCourse("0.01"))
        assertEquals("360°\u00a0M", magneticCourse("360"))
        for (bearing in listOf(null, "", "NaN", "-1", "361")) assertNull(magneticCourse(bearing))
    }

    @Test fun syracuseEquipmentKeepsSeparateFrequenciesAndStatusDates() {
        val localizer = row(
            "LOCALIZER_FREQUENCY" to "109.90", "LOCALIZER_COURSE_WIDTH" to "3.90",
            "OPERATIONAL_STATUS" to "Operational IFR", "OPERATIONAL_EFFECTIVE_DATE" to "09/01/1949",
        ).localizer()!!
        val slope = row(
            "GLIDE_SLOPE_TYPE" to "GLIDE SLOPE", "GLIDE_SLOPE_FREQUENCY" to "333.80",
            "GLIDE_SLOPE_ANGLE" to "3.00", "OPERATIONAL_STATUS" to "Operational IFR",
            "OPERATIONAL_EFFECTIVE_DATE" to "01/01/1901",
        ).glideSlope()!!
        val dme = row(
            "DME_CHANNEL" to "36X", "OPERATIONAL_STATUS" to "Operational IFR",
            "OPERATIONAL_EFFECTIVE_DATE" to "05/05/1988",
        ).dme()!!
        assertEquals("109.90\u00a0MHz", localizer.frequency)
        assertEquals("3.90° (est.)", localizer.width)
        assertEquals("01 Sep 1949", localizer.status.effective)
        assertEquals("333.80\u00a0MHz", slope.frequency)
        assertEquals("3.00°", slope.angle)
        assertNull(slope.type)
        assertNull(slope.status.effective)
        assertEquals("Operational IFR", slope.status.text)
        assertEquals("36X", dme.channel)
        assertEquals("05 May 1988", dme.status.effective)
    }

    @Test fun aBackCourseRestrictionDoesNotRestrictTheLocalizer() {
        val loc = row(
            "OPERATIONAL_STATUS" to "Operational IFR", "LOCALIZER_FREQUENCY" to "111.10",
            "LOCALIZER_BACK_COURSE_STATUS" to "Restricted", "LOCALIZER_COURSE_WIDTH" to "",
        ).localizer()!!
        val details = IlsDetails(overview, "I-ARG", null, null, loc, null, null, emptyList(), emptyList())
        assertEquals("Restricted", loc.backCourse)
        assertNull(loc.width)
        assertTrue(details.warnings.isEmpty())
        assertNull(details.glideSlope)
        assertNull(details.dme)
    }

    @Test fun onlyTheAffectedEquipmentIsFlagged() {
        val loc = row("OPERATIONAL_STATUS" to "Operational Restricted").localizer()
        val gs = row("OPERATIONAL_STATUS" to "Operational IFR", "GLIDE_SLOPE_TYPE" to "GLIDE SLOPE/DME").glideSlope()
        val dme = row("OPERATIONAL_STATUS" to "OPERATIONAL VFR ONLY").dme()
        val outer = row("OPERATIONAL_STATUS" to "Shutdown", "MARKER_TYPE" to "OM").marker()!!
        val details = IlsDetails(overview, "I-ABC", "II", null, loc, gs, dme, listOf(outer), emptyList())
        assertEquals("GLIDE SLOPE/DME", gs?.type)
        assertEquals(listOf("Localizer", "DME", "Outer marker"), details.warnings.map { it.name })
        assertEquals(
            listOf(EquipmentAlert.RESTRICTED, EquipmentAlert.VFR_ONLY, EquipmentAlert.SHUTDOWN),
            details.warnings.map { it.status.alert },
        )
    }

    @Test fun decommissionedComponentsAreExcludedEvenWhenTheyHaveData() {
        val record = row(
            "OPERATIONAL_STATUS" to " Decommissioned ", "GLIDE_SLOPE_ANGLE" to "3.00", "DME_CHANNEL" to "36X",
            "LOCALIZER_FREQUENCY" to "111.30", "MARKER_TYPE" to "OM", "MARKER_BEACON_ID" to "TT",
        )
        assertNull(record.localizer())
        assertNull(record.glideSlope())
        assertNull(record.dme())
        assertNull(record.marker())
    }

    @Test fun markerLocatorFrequenciesUseKilohertzAndUnreportedDistancesStayAbsent() {
        val marker = row(
            "MARKER_TYPE" to "OM", "MARKER_DISTANCE" to "  ", "MARKER_BEACON_NAME" to " BOGGA ",
            "MARKER_BEACON_ID" to "AN", "MARKER_BEACON_FREQUENCY" to "211",
        ).marker()!!
        assertEquals("Outer marker", marker.name)
        assertEquals("AN", marker.identifier)
        assertEquals("BOGGA", marker.beacon)
        assertEquals("211\u00a0kHz", marker.frequency)
        assertNull(marker.distance)
        assertEquals("Inner marker", row("MARKER_TYPE" to "IM").marker()?.name)
        assertEquals("800 ft", row("MARKER_TYPE" to "MM", "MARKER_DISTANCE" to "800").marker()?.distance)
        assertNull(row("MARKER_TYPE" to "XX").marker())
    }

    @Test fun malformedEquipmentValuesDoNotAppearAsMeasurementsOrDates() {
        for (value in listOf("", "   ", "0", "-1", "NaN", "Infinity", "N/A")) {
            val record = row(
                "LOCALIZER_FREQUENCY" to value, "LOCALIZER_COURSE_WIDTH" to value,
                "GLIDE_SLOPE_ANGLE" to value, "GLIDE_SLOPE_FREQUENCY" to value,
            )
            assertNull(record.localizer()?.frequency)
            assertNull(record.localizer()?.width)
            assertNull(record.glideSlope()?.angle)
            assertNull(record.glideSlope()?.frequency)
        }
        assertNull(EquipmentStatus("Shutdown", "02/30/2025").effective)
        assertNull(EquipmentStatus(null, null).alert)
    }

    @Test fun unavailableDetailsCanRetryAndLoadedDetailsSurviveViewRecreation() = runBlocking {
        val model = AirportRecord<Unit, IlsDetails>(this)
        assertTrue(model.state.value.loading)
        model.load(Unit) { null }
        assertNull(model.state.first { !it.loading }.data)
        val data = IlsDetails(overview, "I-SYR", "II", "280°\u00a0M", null, null, null, emptyList(), emptyList())
        model.load(Unit) { data }
        assertSame(data, model.state.first { !it.loading }.data)
        model.load(Unit) { error("Returning to the same system should reuse the loaded details") }
        assertSame(data, model.state.value.data)
    }
}
