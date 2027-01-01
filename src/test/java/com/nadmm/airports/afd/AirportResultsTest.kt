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

import androidx.lifecycle.SavedStateHandle
import com.nadmm.airports.afd.AirportFilter.FUEL
import com.nadmm.airports.afd.AirportFilter.PUBLIC
import com.nadmm.airports.afd.AirportFilter.TOWERED
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.mapNotNull
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AirportResultsTest {
    private val field = AirportListDataModel(
        siteNumber = "123A", icao = "KZZZ", faa = "ZZZ", name = "Alpine", city = "Example",
        state = "CA", use = "PU", tower = "Y", status = "O", elevation = 321f,
        ctaf = "118.600", unicom = "122.800", fuel = "100LLA", distance = 1.04f, bearing = 9f,
    )
    private val strip = field.copy(siteNumber = "777A", icao = null, faa = "2XX", name = "birch",
        tower = "N", fuel = "100LL", distance = 1.01f, elevation = -50f)
    private val privateField = field.copy(siteNumber = "444H", icao = "KABC", name = "Central",
        use = "PR", fuel = "A+", distance = 20f, elevation = 5500f)
    private val rows = listOf(field, strip, privateField)

    @Test fun militaryBadgeRequiresBothPrivateUseAndMilitaryOwnership() {
        for (owner in listOf("MA", "MN", "MR", "CG")) {
            assertTrue(owner, privateField.copy(ownershipType = owner).showMilitaryBadge)
        }
        for (owner in listOf("PU", "PR", "", "M", "XX")) {
            assertFalse(owner, privateField.copy(ownershipType = owner).showMilitaryBadge)
        }
    }

    @Test fun publicAndUnknownUseHideTheMilitaryBadgeEvenWithMilitaryOwnership() {
        for (use in listOf("PU", "", "XX")) {
            val airport = field.copy(use = use)
            for (owner in listOf("MA", "MN", "MR", "CG")) {
                assertFalse(owner, airport.copy(ownershipType = owner).showMilitaryBadge)
            }
        }
    }

    @Test fun jointUseRequiresThePublishedCivilMilitaryFlag() {
        val charleston = field.copy(icao = "KCHS", faa = "CHS", ownershipType = "MA", jointUseCode = "Y")
        assertTrue(charleston.showJointUseBadge)
        assertFalse(charleston.showMilitaryBadge)
        for (code in listOf("", "N", "XX")) {
            assertFalse(charleston.copy(jointUseCode = code).showJointUseBadge)
        }
    }

    @Test fun badgesReplaceOnlyTheUseLabelOnCards() {
        val military = privateField.copy(ownershipType = "MR")
        val joint = field.copy(ownershipType = "MR", jointUseCode = "Y")
        val search = joint.copy(distance = null, bearing = null, longestRunway = AirportRunway("15/33", 9997))
        assertEquals("Example, CA\u00a0· Heliport", military.subtitle)
        assertTrue(military.showMilitaryBadge)
        assertFalse(military.showJointUseBadge)
        assertEquals("Example, CA", joint.subtitle)
        assertEquals("Example, CA\u00a0· 321\u00a0ft\u00a0MSL", search.subtitle)
        assertTrue(search.showJointUseBadge)
        assertFalse(search.showMilitaryBadge)
        assertEquals("", joint.copy(city = "", state = "").subtitle)
    }

    @Test fun publicFilterStillUsesPublishedUseWhenABadgeReplacesTheLabel() {
        val military = privateField.copy(ownershipType = "MR")
        val joint = field.copy(ownershipType = "MR", jointUseCode = "Y")
        val options = AirportOptions(AirportOrder.RELEVANCE, setOf(PUBLIC))
        val results = AirportResults(listOf(military, joint, strip), options)
        assertEquals(listOf(joint, strip), results.visible)
        assertEquals(listOf(joint), results.visible.filter { it.showJointUseBadge })
    }

    @Test fun elevationStaysWithItsUnitsAndLeavesTheSubtitleWhenDistanceIsShown() {
        assertEquals("Example, CA\u00a0· Public", field.subtitle)
        assertEquals("321\u00a0ft\u00a0MSL", field.elevationLabel)
        assertEquals("-50\u00a0ft\u00a0MSL", strip.elevationLabel)
        assertEquals("5,500\u00a0ft\u00a0MSL", privateField.elevationLabel)
    }

    @Test fun elevationRemainsInTheSubtitleWhenThereIsNoDistanceLine() {
        val subtitle = "Example, CA\u00a0· Public\u00a0· 321\u00a0ft\u00a0MSL"
        assertEquals(subtitle, field.copy(distance = null, bearing = null).subtitle)
        assertEquals(subtitle, field.copy(bearing = null).subtitle)
        assertEquals(subtitle, field.copy(distance = null).subtitle)
        assertEquals(subtitle.replace("Public", "Private"), field.copy(use = "PR", distance = null).subtitle)
    }

    @Test fun heliportCardsShowFacilityTypeAndKeepZeroElevation() {
        val heliport = privateField.copy(elevation = 0f)
        assertEquals("Example, CA\u00a0· Heliport\u00a0· Private", heliport.subtitle)
        assertEquals("0\u00a0ft\u00a0MSL", heliport.elevationLabel)
        assertEquals("Example, CA · Heliport · Public · 0 ft MSL",
            heliport.copy(use = "PU", distance = null).subtitle.replace('\u00a0', ' '))
    }

    @Test fun largestHelipadUsesPublishedAreaRatherThanLength() {
        val longest = largestHelipad(null, "H5", 2125, 40)
        val largest = largestHelipad(longest, " H6 ", 1850, 100)
        assertEquals(AirportHelipad("H6", 1850, 100), largest)
        assertEquals(largest, largestHelipad(largest, "H7", 1840, 100))
        assertEquals(largest, largestHelipad(largest, "H5", 2125, 40))
        val airport = privateField.copy(largestHelipad = largest)
        assertEquals("Helipad H6 · 1,850 × 100 ft", airport.landingAreaLabel?.replace('\u00a0', ' '))
        assertEquals(privateField.fuels, airport.fuels)
    }

    @Test fun helipadAreaTiesUseTheFirstIdAndIgnoreIncompleteOrNonPadRecords() {
        val h1 = AirportHelipad("H1", 60, 60)
        val h2 = AirportHelipad("H2", 90, 40)
        assertEquals(h1, largestHelipad(h1, "H2", 90, 40))
        assertEquals(h1, largestHelipad(h2, "H1", 60, 60))
        assertNull(largestHelipad(null, "04/22", 8000, 120))
        assertNull(largestHelipad(null, "", 40, 40))
        assertNull(largestHelipad(null, "H3", 0, 80))
        assertNull(largestHelipad(null, "H1", 80, -1))
        assertEquals(h1, largestHelipad(h1, "H3", 200, 0))
    }

    @Test fun helipadsReplaceRunwayTextOnlyAtHeliportsAndDoNotCountAsRunways() {
        val runway = AirportRunway("07/25", 3981)
        val pad = AirportHelipad("H3", 120, 120)
        val mixed = privateField.copy(longestRunway = runway, largestHelipad = pad)
        assertEquals(pad.label, mixed.landingAreaLabel)
        assertEquals(runway.label, mixed.copy(siteNumber = "444A").landingAreaLabel)
        assertEquals(runway.label, mixed.copy(largestHelipad = null).landingAreaLabel)
        assertNull(mixed.copy(status = "CI").landingAreaLabel)
        val padOnly = privateField.copy(largestHelipad = AirportHelipad("H1", 2200, 400))
        val airstrip = strip.copy(longestRunway = AirportRunway("09/27", 1800))
        assertEquals(listOf(airstrip, padOnly), AirportOrder.LONGEST_RUNWAY.arrange(listOf(padOnly, airstrip)))
    }

    @Test fun omitsElevationAndSeparatorWhenUnavailableOrClosed() {
        val subtitle = "Example, CA\u00a0· Public"
        for (airport in listOf(field.copy(elevation = null), field.copy(status = "CI"))) {
            assertNull(airport.elevationLabel)
            assertEquals(subtitle, airport.subtitle)
            assertEquals(subtitle, airport.copy(distance = null, bearing = null).subtitle)
        }
    }

    @Test fun longestRunwayUsesPublishedEndIdsAndLengthInFeet() {
        val first = longestRunway(null, "06R/24L", 10885)
        val longer = longestRunway(first, " 07L/25R ", 12923)
        val airport = field.copy(longestRunway = longestRunway(longer, "07R/25L", 11095))
        assertEquals(AirportRunway("07L/25R", 12923), airport.longestRunway)
        assertEquals("Rwy\u00a007L/25R · 12,923\u00a0ft", airport.longestRunway?.label)
        assertEquals(field.fuels, airport.fuels)
    }

    @Test fun rightTrafficIncludesBothRunwayEndsAndShorterRunwaysOnce() {
        val runways = AirportRunways().apply {
            add("10R/28L", 5694, 150, 0, 0, null, "10R", null)
            add("10L/28R", 3108, 75, 0, 0, null, null, "28R")
            add("10L/28R", 3108, 75, 0, 0, null, null, "28R")
        }
        val airport = field.copy(
            longestRunway = runways.runway, rightTraffic = runways.rightTraffic.toList(), towerHours = "0700-2100",
        )
        assertEquals("10R/28L", airport.longestRunway?.id)
        assertEquals("RP 10R,28R", airport.rightTrafficLabel)
        assertEquals("RP 10R,28R", airport.copy(distance = null, bearing = null).rightTrafficLabel)
        assertEquals("RP 30", strip.copy(rightTraffic = listOf("30")).rightTrafficLabel)
    }

    @Test fun rightTrafficFollowsMapVisibilityAndLeavesNoPlaceholder() {
        val airport = field.copy(rightTraffic = listOf("31"), towerHours = "0700-2100")
        assertEquals("RP 31", airport.rightTrafficLabel)
        assertNull(airport.copy(rightTraffic = emptyList()).rightTrafficLabel)
        assertNull(airport.copy(status = "CI").rightTrafficLabel)
        assertNull(airport.copy(siteNumber = "123H").rightTrafficLabel)
        assertNull(airport.copy(use = "PR").rightTrafficLabel)
        for (hours in listOf("24", "SEE RMRKS", "")) {
            assertNull(airport.copy(towerHours = hours).rightTrafficLabel)
        }
    }

    @Test fun mapRetainsAllValidRunwaySurfacesAndAxesIndependentlyOfTheCard() {
        val runways = AirportRunways(includeMapData = true).apply {
            add(" 01W/19W ", 8000, 200, 12, 192, null, null, null, " WATER ")
            add("09/27", 5200, 75, 0, 268, null, null, null, " ASPH-CONC-G ")
            add("12/30", 1800, 50, 361, 0, null, null, null, "TURF")
            add(" H1 ", 100, 100, 0, 0, null, null, null, "CONC")
            add(" ", 7500, 100, 11, 191, null, null, null, "ASPH")
            add("06/24", 0, 100, 65, 245, null, null, null, "ASPH")
        }
        assertEquals(
            listOf(
                AirportRunway("01W/19W", 8000, 12, "WATER"),
                AirportRunway("09/27", 5200, 268, "ASPH-CONC-G"),
                AirportRunway("12/30", 1800, null, "TURF"),
            ),
            runways.mapRunways,
        )
        assertEquals(AirportRunway("01W/19W", 8000, 12), runways.runway)
        assertEquals(AirportHelipad("H1", 100, 100), runways.helipad)
    }

    @Test fun mapPreservesBothRunwayEndsWithoutAssumingAHeadingOrChangingCardData() {
        val ends = runwayEnds(37.6256123, -122.3914123, 37.6137123, -122.3566123)
        assertEquals(RunwayEnds(37.6256123, -122.3914123, 37.6137123, -122.3566123), ends)
        val runways = AirportRunways(includeMapData = true)
        runways.add("10L/28R", 11870, 200, 0, 0, null, null, null, "ASPH", ends)
        assertEquals(ends, runways.mapRunways.single().ends)
        assertNull(runways.mapRunways.single().trueHeading)
        assertEquals(AirportRunway("10L/28R", 11870), runways.runway)
    }

    @Test fun incompleteInvalidOrCoincidentRunwayEndsLeaveThePatternToTheHeading() {
        assertNull(runwayEnds(null, -122.4, 37.61, -122.36))
        assertNull(runwayEnds(37.62, -122.4, 37.61, null))
        assertNull(runwayEnds(Double.NaN, -122.4, 37.61, -122.36))
        assertNull(runwayEnds(37.62, -122.4, 37.61, Double.POSITIVE_INFINITY))
        assertNull(runwayEnds(91.0, -122.4, 37.61, -122.36))
        assertNull(runwayEnds(37.62, -122.4, 37.61, -181.0))
        assertNull(runwayEnds(0.0, 0.0, 37.61, -122.36))
        assertNull(runwayEnds(37.62, -122.4, 0.0, 0.0))
        assertNull(runwayEnds(37.62, -122.4, 37.62, -122.4))
    }

    @Test fun cardOnlyQueriesDoNotCollectMapRunways() {
        val runways = AirportRunways()
        runways.add("09/27", 4000, 75, 91, 271, null, null, null, "ASPH")
        assertTrue(runways.mapRunways.isEmpty())
        assertEquals(AirportRunway("09/27", 4000, 91), runways.runway)
    }

    @Test fun longestRunwayKeepsItsOwnHeading() {
        val first = longestRunway(null, "12/30", 4100, 133, 313)
        assertEquals(AirportRunway("12/30", 4100, 133), first)
        assertEquals(first, longestRunway(first, "05/23", 3900, 57, 237))
        val tied = longestRunway(first, "05/23", 4100, 0, 237)
        assertEquals(AirportRunway("05/23", 4100, 237), tied)
        assertEquals(tied, longestRunway(tied, "H1", 4300, 79, 259))
        assertEquals(AirportRunway("18/36", 4400), longestRunway(tied, "18/36", 4400, 361, 0))
        assertEquals(360, longestRunway(null, "18/36", 4400, null, 360)?.trueHeading)
    }

    @Test fun tiedRunwayLengthsUseTheSameIdInEitherOrder() {
        val left = AirportRunway("12L/30R", 11000)
        val right = AirportRunway("12R/30L", 11000)
        assertEquals(left, longestRunway(left, right.id, right.lengthFeet))
        assertEquals(left, longestRunway(right, left.id, left.lengthFeet))
    }

    @Test fun helipadsAndIncompleteRunwaysNeverReplaceAPublishedRunway() {
        val runway = AirportRunway("13/31", 2441)
        assertNull(longestRunway(null, "H1", 2200))
        assertNull(longestRunway(null, "  ", 6000))
        assertNull(longestRunway(null, "02/20", 0))
        assertEquals(runway, longestRunway(runway, "H2", 3000))
        assertEquals(runway, longestRunway(runway, "01/19", -1))
        assertNull(field.longestRunway)
        assertEquals(listOf("100LL", "JET-A"), field.fuels)
    }

    @Test fun showsIdentifierAndFrequencyFallbacks() {
        assertEquals("KZZZ", field.code)
        assertEquals("2XX", strip.code)
        assertEquals("ZZZ", field.copy(icao = " ").code)
        assertEquals(listOf("CTAF 118.600"), field.frequencies)
        assertEquals(listOf("UNICOM 122.800"), field.copy(ctaf = "").frequencies)
        assertTrue(field.copy(ctaf = "", unicom = "").frequencies.isEmpty())
    }

    @Test fun toweredAirportsUsePublishedPrimaryChannelsWithoutRelabelingCtaf() {
        val channels = TowerFrequencies().apply {
            add("GND/P", "118.025")
            add("LCL/P IC", "119.0")
            add("LCL/P", "119.000")
            add("LCL/S", "118.9")
            add("GND METERING", "121.675")
            add("GND/S", "121.65")
            add("LCL/P", "326.2")
            add("ATIS", "128.25")
        }.channels()
        val towered = field.copy(channels = channels)
        assertEquals(listOf("TWR 119.000", "GND 118.025", "ATIS 128.250"), towered.frequencies)
        assertEquals(listOf("CTAF 118.600", "ATIS 128.250"), towered.copy(tower = "N").frequencies)
        assertTrue(towered.copy(status = "CI").frequencies.isEmpty())
        val groundOnly = channels.copy(tower = null, atisFrequencies = emptyList())
        assertEquals(listOf("GND 118.025"), field.copy(channels = groundOnly).frequencies)
    }

    @Test fun atisUsesDistinctVhfChannelsAcrossArrivalAndDepartureRecords() {
        val radio = TowerFrequencies().apply {
            add("LCL/P", "119.8")
            add("D-ATIS", "135.0 ;ARR")
            add("D-ATIS", "135.000 ;DEP")
            add("ATIS", "273.5")
            add("ATIS", "NOT AVBL")
        }
        assertEquals(listOf("TWR 119.800", "ATIS 135.000"), field.copy(channels = radio.channels()).frequencies)
        radio.add("ATIS", "125.55 ;DEP")
        assertEquals(listOf("TWR 119.800", "ATIS Multiple"), field.copy(channels = radio.channels()).frequencies)
    }

    @Test fun atisCanUseANavigationFrequencyAndKeepsTheRadioFallback() {
        val radio = TowerFrequencies().apply {
            add("LCL/P", "115.2")
            add("GND/P", "115.2")
            add("ATIS", "115.2T")
        }
        val airport = field.copy(channels = radio.channels())
        assertEquals(listOf("CTAF 118.600", "ATIS 115.200"), airport.frequencies)
        assertEquals(listOf("UNICOM 122.800", "ATIS 115.200"), airport.copy(tower = "N", ctaf = "").frequencies)
        assertEquals(listOf("ATIS 115.200"), airport.copy(ctaf = "", unicom = "").frequencies)
    }

    @Test fun frequencyLabelsUseTheSpaceAvailableOnEachCard() {
        val compact = listOf("TWR 118.600", "GND Multiple", "ATIS 135.275")
        val full = listOf("Tower 118.600", "Ground Multiple", "ATIS 135.275")
        fun fit(width: Int) = fitFrequencyLabels(compact, width, spacing = 2, measure = String::length)

        assertEquals(full, fit(44))
        assertEquals(listOf("Tower 118.600", "GND Multiple", "ATIS 135.275"), fit(43))
        assertEquals(compact, fit(39))
        assertEquals(full, fit(30))
        // ATIS can move beside Ground on the second line, leaving room for Tower.
        assertEquals(listOf("Tower 118.600", "GND Multiple", "ATIS 135.275"), fit(26))
        assertEquals(compact, fit(25))
        assertEquals(full, fit(15))
        assertEquals(compact, fit(12))
    }

    @Test fun frequencyLabelsKeepOtherServiceNamesAndExpandGroundWithoutTower() {
        val other = listOf("CTAF 118.600", "ATIS Multiple")
        assertEquals(other, fitFrequencyLabels(other, 60, 2, String::length))
        assertEquals(listOf("Ground 121.400"), fitFrequencyLabels(listOf("GND 121.400"), 14, 2, String::length))
        assertEquals("GND/P", frequencyTitle("GND/P"))
    }

    @Test fun multipleIsIndependentForTowerAndGroundAndCountsDistinctFrequencies() {
        val radio = TowerFrequencies()
        radio.add("LCL/P", "120.75 ;RWY 04R/22L")
        radio.add("LCL/P", "120.750 ;RWY 10C/28C")
        radio.add("GND/P", "121.4 ;WEST")
        assertEquals(listOf("TWR 120.750", "GND 121.400"), field.copy(channels = radio.channels()).frequencies)
        radio.add("LCL/P IC", "121.15 ;RWY 09C/27C")
        assertEquals(listOf("TWR Multiple", "GND 121.400"), field.copy(channels = radio.channels()).frequencies)
        radio.add("GND/P", "121.65 ;NORTH-CMPLX")
        assertEquals(listOf("TWR Multiple", "GND Multiple"), field.copy(channels = radio.channels()).frequencies)
    }

    @Test fun multipleGroundFrequenciesKeepSingleTowerFrequency() {
        val radio = TowerFrequencies()
        radio.add("GND/P", "121.9")
        radio.add("GND/P", "121.65")
        radio.add("LCL/P", "118.8")
        assertEquals(listOf("TWR 118.800", "GND Multiple"), field.copy(channels = radio.channels()).frequencies)
    }

    @Test fun missingAndMalformedChannelsLeaveTheFallbackAvailable() {
        val radio = TowerFrequencies()
        for (value in listOf("", "NOT AVBL", "40.8FM", "121.5.6", "0", "257.8", "122.1234")) {
            radio.add("LCL/P", value)
        }
        assertEquals(listOf("CTAF 118.600"), field.copy(channels = radio.channels()).frequencies)
        radio.add("LC/P", "125")
        assertEquals(listOf("TWR 125.000"), field.copy(channels = radio.channels()).frequencies)
    }

    @Test fun compactPositionKeepsTheCompassDirectionAndThreeDigitMagneticCourse() {
        val east = field.copy(distance = 8.2f, bearing = 103f)
        assertEquals("1.0 NM N · 009°\u00a0M", field.position)
        assertEquals("8.2 NM ESE · 103°\u00a0M", east.position)
    }

    @Test fun positionIsOmittedWithoutBothDistanceAndBearing() {
        assertNull(field.copy(distance = null, bearing = null).position)
        assertNull(field.copy(distance = null).position)
        assertNull(field.copy(bearing = null).position)
    }

    @Test fun nearbyAndFavoritePositionsConvertMetersAndApplyMagneticVariationAtTheOrigin() {
        assertEquals(AirportPosition(1f, 351f), AirportPosition.fromMeters(1852f, 3f, -12f))
        assertEquals(AirportPosition(2.5f, 5f), AirportPosition.fromMeters(4630f, -4f, 9f))
        assertEquals(AirportPosition(60f, 270f), AirportPosition.fromMeters(111120f, -90f, 0f))
    }

    @Test fun favoritesKeepNameOrderAndDistantAirportsWithOrWithoutAFix() {
        val far = field.copy(distance = 950.4f, bearing = 270f)
        val options = AirportOptions(AirportOrder.NAME)
        val favorites = AirportResults(listOf(strip, far), options)
        assertEquals(listOf(far, strip), favorites.visible)
        assertEquals("950.4 NM W · 270°\u00a0M", favorites.visible.first().position)
        val noFix = AirportResults(favorites.visible.map { it.copy(distance = null, bearing = null) }, options)
        assertEquals(favorites.visible.map { it.code }, noFix.visible.map { it.code })
        assertTrue(noFix.visible.all { it.position == null })
    }

    @Test fun closedFacilitiesKeepStatusAndSuppressOperationalServices() {
        val closed = field.copy(status = "CI")
        assertFalse(closed.operational)
        assertTrue(closed.frequencies.isEmpty())
        assertTrue(closed.fuels.isEmpty())
        assertFalse(FUEL.matches(closed))
    }

    @Test fun fuelMatchesAnyPublishedFuelOnAnOperationalAirport() {
        assertEquals(listOf("100LL", "JET-A"), field.fuels)
        for (fuel in listOf("100LL", "A+", "A1", "100", "MOGAS", "UL94")) {
            assertTrue(fuel, FUEL.matches(field.copy(fuel = fuel)))
        }
        assertFalse(FUEL.matches(field.copy(fuel = "     ")))
        val unknown = field.copy(use = "", tower = "", fuel = "")
        assertTrue(AirportFilter.entries.none { it.matches(unknown) })
        assertEquals(listOf(unknown), AirportResults(listOf(unknown), AirportOptions(AirportOrder.NAME)).visible)
    }

    @Test fun chipsCombineAndToggleOffIndependentlyWithoutChangingOrder() {
        assertEquals(listOf("Public", "Towered", "Fuel"), AirportFilter.entries.map { it.label })
        val noFuel = field.copy(siteNumber = "567A", name = "Delta", fuel = "")
        val airports = rows + noFuel
        val all = AirportOptions(AirportOrder.NAME)
        fun matches(options: AirportOptions) = AirportResults(airports, options).visible
        assertEquals(airports, matches(all))
        val public = all.toggle(PUBLIC)
        assertEquals(listOf(field, strip, noFuel), matches(public))
        val towered = public.toggle(TOWERED)
        assertEquals(listOf(field, noFuel), matches(towered))
        val fueled = towered.toggle(FUEL)
        assertEquals(listOf(field), matches(fueled))
        assertEquals("1 of 4 airports", AirportResults(airports, fueled).countLabel)
        assertEquals(listOf(field, privateField), matches(fueled.toggle(PUBLIC)))
        assertEquals(listOf(field, strip), matches(fueled.toggle(TOWERED)))
        assertEquals(towered, fueled.toggle(FUEL))
        assertEquals(all, fueled.toggle(PUBLIC).toggle(TOWERED).toggle(FUEL))
    }

    @Test fun emptyIntersectionCanBeClearedWithoutChangingSort() {
        val all = AirportOptions(AirportOrder.DISTANCE)
        val airports = listOf(privateField, strip)
        val filtered = all.toggle(PUBLIC).toggle(TOWERED)
        val results = AirportResults(airports, filtered)
        assertTrue(results.visible.isEmpty())
        assertEquals("0 of 2 airports", results.countLabel)
        assertEquals(listOf(strip), AirportResults(airports, filtered.toggle(TOWERED)).visible)
        assertEquals(listOf(strip, privateField), AirportResults(airports, filtered.copy(filters = emptySet())).visible)
    }

    @Test fun consecutiveTapsBeforeResultsArriveKeepEverySelectionAndClearPreservesSort() = runBlocking {
        val scope = CoroutineScope(Dispatchers.Default)
        try {
            val page = AirportPage(scope, AirportSource.NEARBY, SavedStateHandle())
            page.toggle(PUBLIC)
            page.toggle(FUEL)
            assertTrue(page.sort(AirportOrder.CODE))
            page.toggle(TOWERED)
            page.load { rows }
            suspend fun resultsWith(filters: Set<AirportFilter>) = withTimeout(5_000) {
                page.state.mapNotNull { it.results }.first { it.options.filters == filters }
            }
            assertEquals(listOf(field), resultsWith(setOf(PUBLIC, TOWERED, FUEL)).visible)
            page.clearFilters()
            val all = resultsWith(emptySet())
            assertEquals(AirportOrder.CODE, all.options.order)
            assertEquals(listOf(strip, privateField, field), all.visible)
        } finally {
            scope.cancel()
        }
    }

    @Test fun orderingUsesRawDistanceAndStableTieBreakers() {
        assertEquals(listOf(strip, field, privateField), AirportOrder.DISTANCE.arrange(rows))
        assertEquals(rows, AirportOrder.NAME.arrange(rows.reversed()))
        assertEquals(listOf(strip, privateField, field), AirportOrder.CODE.arrange(rows))
        val tied = field.copy(icao = "KAAA")
        assertEquals(listOf(tied, field), AirportOrder.NAME.arrange(listOf(field, tied)))
    }

    @Test fun longestRunwaySortsByFeetThenNameAndIdentifierWithMissingLengthsLast() {
        val longest = strip.copy(longestRunway = AirportRunway("09/27", 10000))
        val shorter = field.copy(longestRunway = AirportRunway("01/19", 9000))
        val sameLength = shorter.copy(siteNumber = "456A", icao = "KAAA", longestRunway = AirportRunway("04/22", 9000))
        val sameLengthLaterName = shorter.copy(siteNumber = "789A", name = "Delta", icao = "KDDD")
        val airports = listOf(privateField, sameLengthLaterName, shorter, longest, sameLength)
        val options = AirportOptions(AirportOrder.LONGEST_RUNWAY)
        assertEquals(
            listOf(longest, sameLength, shorter, sameLengthLaterName, privateField),
            AirportResults(airports, options).visible,
        )
        assertEquals(
            listOf(sameLength, shorter, sameLengthLaterName, privateField),
            AirportResults(airports, options.toggle(TOWERED)).visible,
        )
    }

    @Test fun relevancePreservesRankThroughFilteringAndSortChanges() {
        val ranked = listOf(privateField, strip, field)
        val options = AirportOptions(AirportOrder.RELEVANCE)
        val matches = AirportResults(ranked, options)
        assertEquals(ranked, matches.visible)
        assertEquals("3 airports", matches.countLabel)
        val filtered = options.toggle(PUBLIC)
        val results = AirportResults(ranked, filtered)
        assertEquals(listOf(strip, field), results.visible)
        assertEquals("2 of 3 airports", results.countLabel)
        assertEquals(listOf(field, strip), AirportResults(ranked, filtered.copy(order = AirportOrder.NAME)).visible)
        assertEquals("1 airport", AirportResults(listOf(field), options).countLabel)
    }

    @Test fun airportSuggestionsAreBoundedAndFullResultsAreNot() {
        assertEquals("50", AirportSearch("KSJ", false).limit)
        assertNull(AirportSearch("KSJ", true).limit)
    }

    @Test fun airportSortMenuOffersRunwayLengthAlongsideTheExistingNameCodeAndDistanceOrders() {
        assertEquals(
            listOf("Relevance", "Nearest first", "Airport name", "Identifier", "Longest runway"),
            AirportOrder.entries.map { it.label },
        )
    }
}
