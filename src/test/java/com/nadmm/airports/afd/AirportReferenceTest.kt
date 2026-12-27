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

package com.nadmm.airports.afd

import com.nadmm.airports.afd.chart.sectionalChart
import com.nadmm.airports.data.DatabaseManager.Airports
import com.nadmm.airports.utils.DataUtils
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AirportReferenceTest {
    private val field = AirportListDataModel(
        siteNumber = "02022.*A", icao = "KPAO", faa = "PAO", name = "Palo Alto", city = "Palo Alto", state = "CA",
        use = "PU", tower = "Y", status = "O", elevation = 6f, ctaf = "118.600", unicom = "122.950",
        fuel = "100LLA    ", latitude = 37.46, longitude = -122.11, lightingSchedule = "SEE RMK",
    )

    @Test fun airportInformationEndsWithInlineRemarksAndSunTimes() {
        assertEquals(
            listOf("Operations", "Services", "Ownership and contact", "Additional remarks", "Sunrise and sunset"),
            AirportGroup.entries.map { it.title },
        )
    }

    @Test fun publicationsKeepThePublishedPageAndOfferOneViewerCenteredOnTheAirport() {
        val links = field.publications("2612", "PAO.pdf", true, "San Francisco", listOf("SFO"))
        assertEquals(AirportDestination.Supplement("2612", "PAO.pdf"), links.first().destination)
        assertEquals(AirportDetailPage.PROCEDURES, links[1].destination)
        assertEquals(4, links.size)
        assertEquals(AirportLink("VFR & IFR charts", AirportDetailPage.CHARTS, "San Francisco Sectional"), links[2])
        assertEquals("https://vfrmap.com/?type=sectc&lat=37.46&lon=-122.11&zoom=10", field.sectionalChart()?.url)
        assertEquals(AirportDestination.ClassB("SFO"), links.last().destination)
    }

    @Test fun airportsInTheSameClassBShowOneGraphicUsingTheClosestFacility() {
        val links = field.publications(null, null, false, "", listOf("EWR", "JFK", "LGA", "XYZ", "MDW", "ORD"))
        assertEquals(
            listOf(
                AirportLink("New York Class B airspace", AirportDestination.ClassB("EWR")),
                AirportLink("Chicago Class B airspace", AirportDestination.ClassB("MDW")),
            ),
            links.filter { it.destination is AirportDestination.ClassB },
        )
        assertEquals(AirportLink("VFR & IFR charts", AirportDetailPage.CHARTS), links[2])
    }

    @Test fun unavailablePublicationsExplainWhyTheyCannotBeOpened() {
        val missing = field.publications(" ", "PAO.pdf", false, "", emptyList())
        assertEquals(AirportLink("Chart Supplement", null, "Data not installed"), missing.first())
        assertEquals(AirportLink("Instrument procedures", null, "None available"), missing[1])
        val noPage = field.copy(longitude = null).publications("2612", "", false, "San Francisco", emptyList())
        assertEquals("No page for this airport", noPage.first().note)
        assertEquals(
            AirportLink("VFR & IFR charts", null, "San Francisco Sectional · Airport coordinates unavailable"),
            noPage.last(),
        )
        assertTrue(noPage.all { it.destination == null })
        assertNull(field.copy(latitude = 91.0).sectionalChart())
        assertNull(field.copy(latitude = Double.NaN).sectionalChart())
        assertNull(field.copy(longitude = -181.0).sectionalChart())
        assertNull(field.copy(longitude = Double.POSITIVE_INFINITY).sectionalChart())
    }

    @Test fun operationsKeepAirspaceHoursAndPreferPublishedVariation() {
        val columns = mapOf(
            Airports.DISTANCE_FROM_CITY_NM to "2.5", Airports.DIRECTION_FROM_CITY to "E",
            Airports.ACTIVATION_DATE to "04/1940", Airports.WIND_INDICATOR to "Y-L",
            Airports.BEACON_COLOR to "CG", Airports.MILITARY_LANDING_RIGHTS to "Y",
            Airports.MAGNETIC_VARIATION_DEGREES to "015", Airports.MAGNETIC_VARIATION_DIRECTION to "E",
            Airports.MAGNETIC_VARIATION_YEAR to "1995", Airports.MEDICAL_USE to "N",
        )
        val airspace = AirportFact("Airspace", "Class D", "0700-2100")
        val operations = field.operationFacts("PST", airspace, "ASR", -12f) { columns[it].orEmpty() }
        assertTrue(airspace in operations)
        val values = operations.associate { it.label to it.value }
        assertEquals("2.5 NM E", values["From city center"])
        assertEquals("PST", values["Local time zone"])
        assertEquals("04/1940", values["Activation date"])
        assertEquals("ASR", values["Tower radar"])
        assertEquals("Lighted", values["Wind indicator"])
        assertEquals("White-green", values["Beacon"])
        assertEquals("SEE RMK", values["Airport lighting"])
        assertEquals("15° E (1995)", values["Magnetic variation"])
        assertEquals("Yes", values["Military landing rights"])
        assertNull(values["Medical use"])
    }

    @Test fun sparseOperationsUseModeledVariationAndOmitMissingValues() {
        val airport = field.copy(icao = null, use = "PR", tower = "N", lightingSchedule = "")
        val facts = airport.operationFacts(null, null, "", -12.3f) { "" }
        assertTrue(AirportFact("Use", "Private") in facts)
        assertTrue(AirportFact("Control tower", "No") in facts)
        assertTrue(AirportFact("Magnetic variation", "12° E (actual)") in facts)
        assertFalse(facts.any { it.value.isBlank() || it.label in listOf("Local time zone", "From city center") })
        assertTrue(AirportFact("Magnetic variation", "9° W (actual)") in airport.operationFacts(null, null, "", 9f) { "" })
    }

    @Test fun airspaceFlagsArePositionalEvenWhenTheRecordIsShort() {
        assertEquals("Class B, Class D, Class E", DataUtils.decodeAirspace("YNYY"))
        assertEquals("Class C", DataUtils.decodeAirspace(" Y"))
        assertEquals("Class B", DataUtils.decodeAirspace("Y"))
        assertEquals("", DataUtils.decodeAirspace(""))
    }

    @Test fun servicesDecodeFixedWidthFuelAndDistinguishUnpublishedRepairs() {
        val services = field.serviceFacts { if (it == Airports.AIRFRAME_REPAIR_SERVICE) "Major" else "" }
        assertEquals(listOf("100LL, JET-A", "Major", "None listed"), services.map { it.value })
        assertTrue(field.copy(fuel = "").serviceFacts { "" }.all { it.value == "None listed" })
    }

    @Test fun homeRouteUsesTheVariationAtEachEndOfTheTrip() {
        val route = homeRoute("KJFK", 4146500f, 282f, 250f, homeDeclination = 12f, airportDeclination = -13f)
        assertEquals("294° M", route.facts[1].value)
        assertEquals("237° M", route.facts[2].value)
        assertEquals("2239 NM WNW", route.facts.first().value)
    }

    @Test fun homeRouteUsesMagneticBearingsAndDoesNotMistakeCrossingNorthForALargeTurn() {
        assertEquals(
            listOf(AirportFact("Distance from KSFO", "10 NM N"), AirportFact("Initial bearing", "359° M")),
            homeRoute("KSFO", 18520f, 11f, 13f, -12f, -12f).facts,
        )
        assertEquals("000° M", homeRoute("SFO", 18520f, -0.4f, -1f, 0f, 0f).facts.last().value)
        assertEquals("005° M", homeRoute("SFO", 18520f, -5f, 5f, 0f, 0f).facts.last().value)
        assertEquals("355° M", homeRoute("SFO", 18520f, 5f, -5f, 0f, 0f).facts.last().value)
    }
}
