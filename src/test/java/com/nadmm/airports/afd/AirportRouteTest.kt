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

import androidx.navigation3.runtime.NavBackStack
import androidx.navigation3.runtime.serialization.NavBackStackSerializer
import com.nadmm.airports.afd.chart.ChartLayer
import com.nadmm.airports.data.DatabaseType
import com.nadmm.airports.dof.ObstacleOrder
import com.nadmm.airports.tfr.nearbyTfrSwitch
import com.nadmm.airports.ui.FlightPreview
import com.nadmm.airports.ui.navigation.DrawerDestination
import com.nadmm.airports.wx.WeatherOrder
import com.nadmm.airports.wx.WeatherRoute
import com.nadmm.airports.wx.WeatherTab
import java.time.Instant
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class AirportRouteTest {
    private val airport = AirportRoute.Details("16269.*A")
    private val runway = AirportRoute.Runway("10/28")
    private val system = AirportRoute.Ils("28", "ILS/DME")
    private val nearby = AirportRoute.NearbyNavaids
    private val navaid = AirportRoute.Navaid(AirportDestination.Navaid(123L, "SYR", "VORTAC", "SYRACUSE"))
    private val other = AirportRoute.Details("15512.*A")
    private val home = AirportRoute.Home
    private val search = AirportRoute.Search
    private val area = AirportRoute.Nearby(AirportListOrigin.Fixed(airport.site, "KSYR", 43.11, -76.11, 128.0))
    private val picker = AirportRoute.SwitchAirport(airport.site)
    private val procedures = AirportRoute.Procedures
    private val procedurePicker = picker.copy(returnTo = procedures)

    private fun restore(vararg pages: AirportRoute): NavBackStack<AirportRoute> {
        val stack = NavBackStack<AirportRoute>(airport)
        for (page in pages) assertTrue(stack.openFrom(stack.last(), page))
        val serializer = NavBackStackSerializer<AirportRoute>()
        return Json.decodeFromString(serializer, Json.encodeToString(serializer, stack)).also {
            assertEquals(stack.toList(), it.toList())
        }
    }

    @Test fun allThreeTemporaryPagesStayInsideTheAirportsDrawerHost() {
        val destinations = DrawerDestination.entries.mapNotNull(airportDrawer::route)
        assertEquals(listOf(AirportRoute.Settings, AirportRoute.Downloads(), AirportRoute.About), destinations)
        for (page in destinations) {
            val stack = mutableListOf<AirportRoute>(home)
            assertTrue(stack.openFrom(home, page))
            assertFalse(stack.openFrom(home, page))
            assertFalse(stack.openFrom(page, page))
            val serializer = NavBackStackSerializer<AirportRoute>()
            val visit = NavBackStack<AirportRoute>(home, page)
            assertEquals(stack, Json.decodeFromString(serializer, Json.encodeToString(serializer, visit)).toList())
            assertEquals(null, stack.airportEntries().last().visit)
            stack.popPage()
            assertEquals(home, stack.single())
        }
        assertFalse(mutableListOf<AirportRoute>(airport).openFrom(airport, AirportRoute.About))
    }

    @Test fun homePickerBelongsToSettingsAndPickingNeverReplacesTheAirportVisit() {
        val settings = AirportRoute.Settings
        val choose = AirportRoute.ChooseHomeAirport
        val stack = restore(area, other, settings, choose)
        val entries = stack.airportEntries()
        assertEquals(entries[2].visit, entries.last().visit)
        assertNotEquals(entries.last().key, entries[3].key)
        assertFalse(stack.openFrom(choose, settings))
        assertFalse(stack.openFrom(settings, choose))
        stack.chooseAirport(choose, airport.site)
        assertEquals(entries, stack.airportEntries())
        stack.popPage()
        assertEquals(settings, stack.last())
        stack.popPage()
        assertEquals(other, stack.last())
        assertFalse(stack.openFrom(other, choose))
        assertFalse(mutableListOf<AirportRoute>(home).openFrom(home, choose))
    }

    @Test fun databaseLinksRestoreTheCatalogTargetAndExactCaller() {
        val proceduresIndex = AirportRoute.Downloads(DatabaseType.PROCEDURES, "KSYR")
        val supplement = AirportRoute.Downloads(DatabaseType.SUPPLEMENT, "KSYR")
        val obstacles = AirportRoute.Obstacles(list = true, order = ObstacleOrder.TALLEST, zoom = 13.0)
        val obstacleData = AirportRoute.Downloads(DatabaseType.OBSTACLES, "KSYR")
        for (page in listOf(proceduresIndex, supplement)) {
            val direct = restore(page)
            direct.popPage()
            assertEquals(airport, direct.single())
        }
        for ([caller, link] in listOf(procedures to proceduresIndex, obstacles to obstacleData)) {
            val stack = restore(area, other, caller, link)
            assertEquals(link, stack.last())
            assertFalse(stack.openFrom(caller, link))
            assertFalse(stack.openFrom(link, picker))
            stack.popPage()
            assertEquals(caller, stack.last())
            assertFalse(stack.openFrom(caller, supplement))
            assertFalse(stack.openFrom(caller, AirportRoute.Settings))
            stack.popPage()
            assertEquals(other, stack.last())
            assertFalse(stack.openFrom(other, AirportRoute.Downloads()))
            assertFalse(stack.openFrom(other, obstacleData))
        }
        assertFalse(mutableListOf<AirportRoute>(home).openFrom(home, proceduresIndex))
    }

    @Test fun directAndNearbyWeatherShareTheAirportVisitAndRestoreTheOriginalCaller() {
        val list = AirportRoute.NearbyWeather()
        val report = AirportRoute.WeatherStation(WeatherRoute.Station("KFZY"))
        val direct = restore(report)
        direct.popPage()
        assertEquals(airport, direct.single())
        val stack = restore(area, other, list, report)
        val entries = stack.airportEntries()
        assertEquals(entries[2].visit, entries[4].visit)
        assertEquals(entries[3].visit, entries[4].visit)
        assertFalse(stack.openFrom(report, picker.copy(site = other.site)))
        assertFalse(stack.openFrom(list, report))
        assertFalse(stack.openFrom(report, report))
        stack.popPage()
        assertEquals(list, stack.last())
        assertFalse(stack.openFrom(list, list))
        assertFalse(stack.openFrom(list, AirportRoute.WeatherStation(WeatherRoute.Station(" "))))
        stack.popPage()
        assertEquals(other, stack.last())
        assertFalse(stack.openFrom(other, list.copy(map = true)))
        assertFalse(stack.openFrom(other, AirportRoute.WeatherStation(WeatherRoute.Station("KFZY", WeatherTab.TAF))))
    }

    @Test fun nearbyWeatherAirportSwitchKeepsOnlyTheTabAndOrderInANewVisit() {
        val list = AirportRoute.NearbyWeather()
        for (map in listOf(false, true)) for (order in WeatherOrder.entries) {
            val next = AirportRoute.NearbyWeather(map, order)
            val switch = AirportRoute.SwitchAirport(other.site, next)
            val stack = restore(area, other, list, switch)
            val before = stack.airportEntries()
            stack.chooseAirport(switch, airport.site)
            assertEquals(listOf(airport, area, airport, next), stack.toList())
            val after = stack.airportEntries()
            assertEquals(before.take(2), after.take(2))
            assertNotEquals(after[0].visit, after[3].visit)
            assertNotEquals(before[3].key, after[3].key)
            stack.popPage()
            assertEquals(airport, stack.last())
            stack.popPage()
            assertEquals(area, stack.last())
        }
    }

    @Test fun choosingTheSameAirportOrCancellingKeepsTheOriginalWeatherEntry() {
        val list = AirportRoute.NearbyWeather()
        val switch = picker.copy(returnTo = list.copy(map = true, order = WeatherOrder.LATEST))
        val stack = restore(list, switch)
        val before = stack.airportEntries().take(2)
        stack.chooseAirport(switch, airport.site)
        assertEquals(before, stack.airportEntries())
        assertTrue(stack.openFrom(list, switch))
        stack.popPage()
        stack.chooseAirport(switch, other.site)
        assertEquals(before, stack.airportEntries())
        assertFalse(stack.openFrom(list, picker))
        assertFalse(stack.openFrom(list, switch.copy(site = other.site)))
        assertFalse(stack.openFrom(list, picker.copy(returnTo = AirportRoute.NearbyTfrs())))
    }

    @Test fun weatherStationPickerReplacesOnlyTheReportOnTheSelectedTab() {
        val list = AirportRoute.NearbyWeather()
        val first = AirportRoute.WeatherStation(WeatherRoute.Station("KTTN"))
        for (tab in WeatherTab.entries) {
            val select = AirportRoute.SwitchStation(WeatherRoute.SwitchStation("KTTN", tab))
            if (!tab.stationReport) {
                assertFalse(restore(first).openFrom(first, select))
                continue
            }
            val stack = restore(list, first, select)
            val original = stack.airportEntries().take(2)
            stack.chooseWeatherStation(select, "KPHL")
            val next = AirportRoute.WeatherStation(WeatherRoute.Station("KPHL", tab))
            assertEquals(listOf(airport, list, next), stack.toList())
            stack.chooseWeatherStation(select, "KDEN")
            assertEquals(next, stack.last())
            assertFalse(stack.openFrom(next, select))
            stack.popPage()
            assertEquals(original, stack.airportEntries())
        }
    }

    @Test fun invalidSameAndCancelledStationSwitchesPreserveTheCurrentReport() {
        val first = AirportRoute.WeatherStation(WeatherRoute.Station("KTTN"))
        val select = AirportRoute.SwitchStation(WeatherRoute.SwitchStation("KTTN", WeatherTab.TAF))
        val stack = restore(first, select)
        val entry = stack[1]
        stack.chooseWeatherStation(select, "  ")
        assertEquals(select, stack.last())
        stack.chooseWeatherStation(select, "KTTN")
        assertSame(entry, stack.last())
        assertTrue(stack.openFrom(first, select))
        stack.popPage()
        stack.chooseWeatherStation(select, "KPHL")
        assertSame(entry, stack.last())
        stack.popPage()
        assertEquals(airport, stack.single())
        assertFalse(stack.openFrom(airport, select))
    }

    @Test fun nearbyTfrDetailsRestoreByIdAndFollowTheActualAirportPath() {
        val list = AirportRoute.NearbyTfrs()
        val detail = AirportRoute.TfrDetails("6/1234")
        val stack = restore(area, other, list, detail)
        assertEquals("""{"id":"6/1234"}""", Json.encodeToString(detail))
        val entries = stack.airportEntries()
        assertEquals(entries[2].visit, entries[3].visit)
        assertEquals(entries[3].visit, entries[4].visit)
        assertFalse(stack.openFrom(detail, picker.copy(site = other.site)))
        assertFalse(stack.openFrom(list, detail))
        assertFalse(stack.openFrom(detail, detail))
        stack.popPage()
        assertEquals(list, stack.last())
        assertFalse(stack.openFrom(list, detail.copy(id = " ")))
        assertFalse(stack.openFrom(list, list))
        stack.popPage()
        assertEquals(other, stack.last())
        assertFalse(stack.openFrom(other, detail))
        assertFalse(stack.openFrom(other, list.copy(map = true)))
        stack.popPage()
        assertEquals(area, stack.last())
    }

    @Test fun switchingFromNearbyTfrsPreservesOnlyTheViewAndExactInstantInTheCurrentVisit() {
        val list = AirportRoute.NearbyTfrs()
        val instant = Instant.parse("2026-12-29T21:10:00Z")
        for (map in listOf(false, true)) {
            for (preview in listOf(null, FlightPreview(instant), FlightPreview.after(6, instant))) {
                val switch = nearbyTfrSwitch(other.site, map, preview)
                val stack = restore(area, other, list, switch)
                val before = stack.airportEntries()
                val next = AirportRoute.NearbyTfrs(map, preview?.instant?.toEpochMilli(), preview?.presetHours)
                stack.chooseAirport(switch, airport.site)
                assertEquals(listOf(airport, area, airport, next), stack.toList())
                val after = stack.airportEntries()
                assertEquals(before.take(2), after.take(2))
                assertNotEquals(after[0].visit, after[3].visit)
                assertNotEquals(before[3].key, after[3].key)
                stack.popPage()
                assertEquals(airport, stack.last())
                stack.popPage()
                assertEquals(area, stack.last())
            }
        }
    }

    @Test fun sameAirportCancellationAndOutgoingEventsLeaveNearbyTfrsAlone() {
        val list = AirportRoute.NearbyTfrs()
        val switch = nearbyTfrSwitch(airport.site, true, null)
        val stack = restore(list, switch)
        val original = stack.airportEntries().take(2)
        stack.chooseAirport(switch, airport.site)
        assertEquals(original, stack.airportEntries())
        assertTrue(stack.openFrom(list, switch))
        stack.popPage()
        stack.chooseAirport(switch, other.site)
        assertEquals(original, stack.airportEntries())
        assertFalse(stack.openFrom(list, picker))
        assertFalse(stack.openFrom(list, picker.copy(returnTo = AirportRoute.Notams())))
        assertFalse(stack.openFrom(list, switch.copy(site = other.site)))
        assertFalse(stack.openFrom(list, AirportRoute.NotamMap("6/1234")))
    }

    @Test fun restoredLandingSystemGoesBackToItsRunwayThenAirport() {
        val stack = restore(runway, system)
        assertEquals("ILS/DME · Runway 28", (stack.last() as AirportRoute.Ils).title(compact = false))
        stack.popPage()
        assertEquals("Runway 10/28", (stack.last() as AirportRoute.Runway).title())
        stack.popPage()
        stack.popPage()
        assertEquals(airport, stack.single())
    }

    @Test fun selectedEndHelipadAndBothCommunicationsEntryPointsSurviveRecreation() {
        assertEquals("06 LOC", AirportRoute.Ils("06", "LOCALIZER").title(compact = true))
        assertEquals("Helipad H1", (restore(AirportRoute.Runway("H1")).last() as AirportRoute.Runway).title())
        for (contacts in listOf(true, false)) {
            val page = AirportRoute.Communications(contacts)
            assertEquals(page, restore(page).last())
        }
    }

    @Test fun fssOutletBypassesNearbyWhileAListOrMapVisitReturnsThere() {
        val direct = restore(navaid)
        direct.popPage()
        assertEquals(airport, direct.single())
        val fromNearby = restore(nearby, navaid)
        fromNearby.popPage()
        assertEquals(nearby, fromNearby.last())
    }

    @Test fun airportNotamsAndMapReturnToTheActualCallerWithTheSameVisit() {
        val map = AirportRoute.NotamMap("DOM:12/049")
        for (stack in listOf(
            restore(AirportRoute.Notams(), map), restore(AirportRoute.Notams("DOM:12/049"), map),
            restore(runway, system, AirportRoute.Notams(), map),
        )) {
            val visit = requireNotNull(stack.airportEntries().notamEntry())
            assertEquals(null, visit.station)
            assertEquals(map, stack.last())
            assertFalse(stack.openFrom(map, map.copy(key = "DOM:12/050")))
            assertFalse(stack.openFrom(map, picker))
            stack.popPage()
            assertEquals(visit, stack.airportEntries().notamEntry())
            assertEquals(visit.list.route, stack.last())
            stack.popPage()
            assertEquals(null, stack.airportEntries().notamEntry())
            assertEquals(if (stack.size == 1) airport else system, stack.last())
        }
    }

    @Test fun navaidNotamsResolveTheSelectedRadioViaFssOrNearbyAndCannotSwitchAirports() {
        val list = AirportRoute.NavaidNotams
        val map = AirportRoute.NotamMap("DOM:12/049")
        for (stack in listOf(restore(navaid, list, map), restore(nearby, navaid, list, map))) {
            val entry = requireNotNull(stack.airportEntries().notamEntry())
            assertEquals(navaid.station, entry.station)
            assertEquals(list, entry.list.route)
            stack.popPage()
            assertFalse(stack.openFrom(list, picker))
            assertFalse(stack.openFrom(list, picker.copy(returnTo = AirportRoute.Notams())))
            assertFalse(stack.openFrom(list, AirportRoute.Notams()))
            stack.popPage()
            assertEquals(navaid, stack.last())
            stack.popPage()
            assertEquals(if (stack.size == 1) airport else nearby, stack.last())
        }
    }

    @Test fun notamSwitchCarriesOnlyTheFixedTimeAndPreservesTheOuterAirportAndSearch() {
        val original = AirportRoute.Notams("DOM:12/049")
        val next = AirportRoute.Notams(previewMillis = 1_893_499_200_000L, presetHours = 6)
        val change = AirportRoute.SwitchAirport(other.site, next)
        val stack = restore(area, search, other, original, change)
        val before = stack.airportEntries()
        stack.chooseAirport(change, other.site)
        assertEquals(before.dropLast(1), stack.airportEntries())
        assertTrue(stack.openFrom(original, change))
        stack.popPage()
        assertEquals(before.notamEntry(), stack.airportEntries().notamEntry())
        assertFalse(stack.openFrom(original, change.copy(returnTo = original)))
        assertTrue(stack.openFrom(original, change))
        stack.chooseAirport(change, airport.site)
        assertEquals(listOf(airport, area, search, airport, next), stack.toList())
        assertNotEquals(before.notamEntry()?.list?.key, stack.airportEntries().notamEntry()?.list?.key)
        stack.popPage()
        assertEquals(airport, stack.last())
        stack.popPage()
        assertEquals(before.take(3), stack.airportEntries())
    }

    @Test fun notamSwitchFromIlsReplacesRunwayAndLandingSystemAndInvalidLaunchesAreIgnored() {
        val list = AirportRoute.Notams()
        val switch = picker.copy(returnTo = list)
        val stack = restore(runway, system, list, switch)
        stack.chooseAirport(switch, other.site)
        assertEquals(listOf(other, list), stack.toList())
        assertFalse(stack.openFrom(list, AirportRoute.NotamMap(" ")))
        assertFalse(stack.openFrom(list, list))
        assertFalse(stack.openFrom(list, picker))
        assertFalse(stack.openFrom(list, switch))
        assertFalse(stack.openFrom(list, procedurePicker.copy(site = other.site)))
        assertFalse(restore().openFrom(airport, AirportRoute.NavaidNotams))
        assertFalse(restore().openFrom(airport, AirportRoute.NotamMap("key")))
        assertFalse(restore().openFrom(airport, AirportRoute.Notams(" ")))
        assertFalse(restore(runway, system).openFrom(system, AirportRoute.Notams("key")))
        assertFalse(restore(navaid).openFrom(navaid, list))
        assertFalse(restore(nearby).openFrom(nearby, list))
    }

    @Test fun doubleTapsAndOutgoingCallbacksCannotPushAnotherEntry() {
        val stack = mutableListOf<AirportRoute>(airport)
        assertTrue(stack.openFrom(airport, runway))
        assertFalse(stack.openFrom(airport, runway))
        assertFalse(stack.openFrom(airport, nearby))
        assertTrue(stack.openFrom(runway, system))
        assertFalse(stack.openFrom(runway, system))
        stack.popPage()
        stack.popPage()
        assertFalse(stack.openFrom(runway, system))
        assertEquals(airport, stack.single())
    }

    @Test fun invalidKeysOrParentsCannotChangeTheStack() {
        val stack = mutableListOf<AirportRoute>(airport)
        assertFalse(stack.openFrom(airport, airport))
        assertFalse(stack.openFrom(airport, system))
        assertFalse(stack.openFrom(airport, AirportRoute.Runway(" ")))
        assertFalse(stack.openFrom(airport, AirportRoute.Navaid(navaid.station.copy(rowId = 0))))
        assertFalse(stack.openFrom(airport, AirportRoute.Navaid(navaid.station.copy(ident = ""))))
        assertTrue(stack.openFrom(airport, runway))
        assertFalse(stack.openFrom(runway, navaid))
        assertFalse(stack.openFrom(runway, system.copy(end = "")))
        assertFalse(stack.openFrom(runway, system.copy(system = "")))
        assertEquals(listOf(airport, runway), stack)
        val empty = AirportRoute.Details("")
        assertFalse(mutableListOf<AirportRoute>(empty).openFrom(empty, nearby))
    }

    @Test fun searchesStartedFromHomeAndNearbyReturnToTheirCaller() {
        for (root in listOf(home, area)) {
            val stack = NavBackStack<AirportRoute>(root)
            assertTrue(stack.openFrom(root, search))
            stack.chooseAirport(search, airport.site)
            stack.chooseAirport(search, other.site)
            assertEquals(airport, stack.last())
            stack.popPage()
            assertEquals(search, stack.last())
            stack.popPage()
            assertEquals(root, stack.single())
        }
    }

    @Test fun switchingObstaclesCarriesTheChosenViewAndReplacesOnlyTheLatestVisit() {
        val initial = AirportRoute.Obstacles()
        assertEquals(AirportRoute.Obstacles(false, ObstacleOrder.TALLEST, null), initial)
        for (list in listOf(false, true)) for (order in ObstacleOrder.entries) {
            val next = AirportRoute.Obstacles(list, order, 12.75)
            val change = AirportRoute.SwitchAirport(other.site, next)
            val stack = restore(area, search, other, initial, change)
            val before = stack.airportEntries()
            stack.chooseAirport(change, airport.site)
            stack.chooseAirport(change, other.site)
            assertEquals(listOf(airport, area, search, airport, next), stack.toList())
            val after = stack.airportEntries()
            assertNotEquals(before[4].key, after.last().key)
            assertEquals(after[3].key, after.last().visit?.key)
            stack.popPage()
            assertEquals(airport, stack.last())
            stack.popPage()
            assertEquals(before.take(3), stack.airportEntries())
        }
    }

    @Test fun obstaclePickerCannotChangeTheVisitOnCancelSameSiteOrAnOutgoingCallback() {
        val initial = AirportRoute.Obstacles()
        val change = picker.copy(returnTo = AirportRoute.Obstacles(true, ObstacleOrder.NEAREST, 11.5))
        val stack = restore(initial, change)
        val before = stack.airportEntries().dropLast(1)
        stack.chooseAirport(change, airport.site)
        assertEquals(before, stack.airportEntries())
        assertTrue(stack.openFrom(initial, change))
        assertFalse(stack.openFrom(initial, change))
        stack.popPage()
        stack.chooseAirport(change, other.site)
        assertEquals(before, stack.airportEntries())
        for (wrong in listOf(search, picker, procedurePicker, change.copy(site = other.site), initial)) {
            assertFalse(stack.openFrom(initial, wrong))
        }
        assertFalse(mutableListOf<AirportRoute>(home).openFrom(home, initial))
        assertFalse(mutableListOf<AirportRoute>(airport, procedures).openFrom(procedures, change))
    }

    @Test fun switchingChartsFollowsTheLiveLayerAndScaleThenReturnsToTheNewDetailsAndOriginalResults() {
        val initial = AirportRoute.Charts()
        assertEquals(AirportRoute.Charts(ChartLayer.SECTIONAL, 10), initial)
        for (layer in ChartLayer.entries) {
            val selected = AirportRoute.Charts(layer, 8)
            val switch = AirportRoute.SwitchAirport(other.site, selected)
            val stack = restore(area, search, other, initial, switch)
            val before = stack.airportEntries()
            stack.chooseAirport(switch, airport.site)
            stack.chooseAirport(switch, other.site)
            assertEquals(listOf(airport, area, search, airport, selected), stack.toList())
            val after = stack.airportEntries()
            assertNotEquals(before[4].key, after.last().key)
            assertEquals(after[3].key, after.last().visit?.key)
            stack.popPage()
            assertEquals(airport, stack.last())
            stack.popPage()
            assertEquals(before.take(3), stack.airportEntries())
        }
    }

    @Test fun restoredChartPickerKeepsTheOriginalEntryOnCancelOrSameSite() {
        val initial = AirportRoute.Charts()
        val switch = picker.copy(returnTo = AirportRoute.Charts(ChartLayer.LOW_IFR, 9))
        val stack = restore(initial, switch)
        val before = stack.airportEntries().take(2)
        stack.chooseAirport(switch, airport.site)
        assertEquals(before, stack.airportEntries())
        assertTrue(stack.openFrom(initial, switch))
        assertFalse(stack.openFrom(initial, switch))
        stack.popPage()
        stack.chooseAirport(switch, other.site)
        assertEquals(before, stack.airportEntries())
        assertFalse(stack.openFrom(initial, search))
        assertFalse(stack.openFrom(initial, procedurePicker))
        assertFalse(stack.openFrom(initial, picker))
        assertFalse(stack.openFrom(initial, switch.copy(site = other.site)))
        stack.popPage()
        assertFalse(stack.openFrom(airport, switch))
        assertFalse(mutableListOf<AirportRoute>(home).openFrom(home, initial))
    }

    @Test fun explorationCanRevisitTheSameSiteWithIndependentStateAndTheOriginalBackPath() {
        val nextArea = AirportRoute.Nearby(checkNotNull(area.origin).copy(siteNumber = other.site, code = "KFZY"))
        val stack = restore(area, other, nextArea, airport, runway, system)
        val entries = stack.airportEntries()
        assertEquals(entries.size, entries.map { it.key }.toSet().size)
        assertNotEquals(entries.first().visit, entries[4].visit)
        assertEquals(entries[4].key, entries.last().visit?.key)
        for (page in listOf(runway, airport, nextArea, other, area, airport)) {
            stack.popPage()
            assertEquals(page, stack.last())
            assertEquals(entries.take(stack.size), stack.airportEntries())
        }
    }

    @Test fun repeatedSearchAndNestedSwitchDoNotReplaceTheOuterAirportOrResults() {
        val stack = NavBackStack<AirportRoute>(home, search, airport, area, search, other)
        val switch = AirportRoute.SwitchAirport(other.site)
        assertTrue(stack.openFrom(other, switch))
        val before = stack.airportEntries()
        assertNotEquals(before[1].key, before[4].key)
        stack.chooseAirport(switch, airport.site)
        assertEquals(listOf(home, search, airport, area, search, airport), stack.toList())
        assertNotEquals(stack.airportEntries()[2].key, stack.airportEntries().last().key)
        stack.popPage()
        assertEquals(before.take(5), stack.airportEntries())
    }

    @Test fun selectingTheSameAirportOrCancellingPreservesTheCurrentChild() {
        val stack = mutableListOf<AirportRoute>(home, airport, runway, system)
        assertTrue(stack.openFrom(system, picker))
        stack.chooseAirport(picker, airport.site)
        assertSame(system, stack.last())
        assertTrue(stack.openFrom(system, picker))
        stack.popPage()
        stack.chooseAirport(picker, other.site)
        assertSame(system, stack.last())
        assertEquals(4, stack.size)
    }

    @Test fun switchingDropsAirportSpecificChildrenButKeepsTheCaller() {
        for (stack in listOf(
            restore(picker), restore(runway, picker), restore(runway, system, picker),
            restore(nearby, picker), restore(nearby, navaid, picker), restore(navaid, picker),
        )) {
            stack.add(0, search)
            stack.chooseAirport(picker, other.site)
            assertEquals(listOf(search, other), stack.toList())
            stack.popPage()
            assertEquals(search, stack.single())
        }
    }

    @Test fun switchingCommunicationsTracksTheSelectedTabAndReplacesItsStoreEvenOnTheSameTab() {
        for (initial in listOf(true, false)) for (selected in listOf(true, false)) {
            val switch = picker.copy(returnTo = AirportRoute.Communications(selected))
            val stack = restore(AirportRoute.Communications(initial), switch)
            val old = stack.airportEntries()[1]
            stack.chooseAirport(switch, other.site)
            assertEquals(listOf(other, AirportRoute.Communications(selected)), stack.toList())
            val entries = stack.airportEntries()
            assertNotEquals(old.key, entries.last().key)
            assertEquals(entries.first().key, entries.last().visit?.key)
        }
    }

    @Test fun proceduresSwitchOnlyTheCurrentVisitAndBackReturnsToItsDetailsThenTheOriginalList() {
        val stack = restore(area, other, procedures, procedurePicker.copy(site = other.site))
        val before = stack.airportEntries()
        stack.chooseAirport(stack.last(), airport.site)
        assertEquals(listOf(airport, area, airport, procedures), stack.toList())
        val after = stack.airportEntries()
        assertEquals(before.take(2), after.take(2))
        assertNotEquals(before[3].key, after.last().key)
        assertNotEquals(after[0].key, after.last().visit?.key)
        assertEquals(after[2].key, after.last().visit?.key)
        stack.popPage()
        assertEquals(airport, stack.last())
        stack.popPage()
        assertEquals(before.take(2), stack.airportEntries())
    }

    @Test fun restoredProcedurePickerKeepsTheSameEntryOnCancelOrReselect() {
        val stack = restore(procedures, procedurePicker)
        val entries = stack.airportEntries().take(2)
        stack.chooseAirport(procedurePicker, airport.site)
        assertEquals(entries, stack.airportEntries())
        assertTrue(stack.openFrom(procedures, procedurePicker))
        stack.popPage()
        stack.chooseAirport(procedurePicker, other.site)
        assertEquals(entries, stack.airportEntries())
        assertFalse(stack.openFrom(procedures, picker))
        assertFalse(stack.openFrom(procedures, picker.copy(returnTo = AirportRoute.Communications(true))))
        assertFalse(stack.openFrom(procedures, procedures))
        stack.popPage()
        assertFalse(stack.openFrom(airport, procedurePicker))
        assertFalse(stack.openFrom(procedures, procedurePicker))
        assertFalse(mutableListOf<AirportRoute>(home).openFrom(home, procedures))
    }

    @Test fun fixedOriginsNeverBecomeDeviceLookupsAndInvalidSelectionsStayPut() {
        val invalid = AirportRoute.Nearby(null)
        val stack = restore(invalid)
        stack.chooseAirport(invalid, other.site)
        assertEquals(invalid, stack.last())
        assertTrue(stack.openFrom(invalid, search))
        stack.chooseAirport(search, " ")
        assertEquals(search, stack.last())
        val valid = restore(area)
        valid.chooseAirport(area, airport.site)
        assertEquals(listOf(airport, area, airport), valid.toList())
        assertNotEquals(valid.airportEntries().first().key, valid.airportEntries().last().key)
        valid.popPage()
        assertEquals(area, valid.last())
        valid.chooseAirport(area, other.site)
        assertEquals(other, valid.last())
        assertFalse(valid.openFrom(other, area))
        assertFalse(valid.openFrom(other, picker))
        assertFalse(valid.openFrom(other, picker.copy(site = other.site, returnTo = AirportRoute.Communications(true))))
        assertFalse(valid.openFrom(other, search))
        assertFalse(valid.openFrom(other, home))
    }
}
