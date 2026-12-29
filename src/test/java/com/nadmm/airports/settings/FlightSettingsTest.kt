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

package com.nadmm.airports.settings

import android.content.SharedPreferences
import com.nadmm.airports.appMessageTopics
import com.nadmm.airports.afd.AirportListDataModel
import java.lang.reflect.Proxy
import java.time.Instant
import java.time.ZoneId
import java.time.ZoneOffset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FlightSettingsTest {
    // Exercise the real keys, value types and individual edits on the JVM.
    private val saved = mutableMapOf<String, Any>()
    private val preferences = Proxy.newProxyInstance(
        javaClass.classLoader, arrayOf(SharedPreferences::class.java, SharedPreferences.Editor::class.java),
    ) { proxy, method, args ->
        when (method.name) {
            "getString", "getBoolean" -> saved[args[0]] ?: args[1]
            "edit" -> proxy
            "putString", "putBoolean" -> proxy.also { saved[args[0] as String] = args[1] }
            "remove" -> proxy.also { saved.remove(args[0]) }
            "apply" -> null
            else -> error("Unexpected preference operation: ${method.name}")
        }
    } as SharedPreferences
    private val settings = FlightSettings(preferences)

    @Test fun onlyAirportVisitsOfferAShortcutAndEitherExistingIdentifierHidesIt() {
        val airport = AirportListDataModel(
            siteNumber = "123A", icao = "KTTN", faa = "TTN", name = "Trenton Mercer", city = "Trenton", state = "NJ",
            use = "PU", tower = "Y", status = "O", elevation = 190f, ctaf = "", unicom = "", fuel = "",
        )
        val drawer = SettingsState(settings.read())
        assertNull(drawer.suggestion)
        val details = drawer.copy(origin = airport)
        assertEquals(airport, details.suggestion)
        assertEquals("TTN", details.copy(origin = airport.copy(icao = null)).suggestion?.code)
        for (code in listOf("TTN", "KTTN")) {
            assertNull(details.copy(values = details.values.copy(homeAirport = code)).suggestion)
        }
        settings.homeAirport = "ZZZZ"
        assertEquals("KTTN", details.copy(values = settings.read()).suggestion?.code)
        assertEquals("ZZZZ", settings.homeAirport)
    }

    @Test fun undoRestoresAnUnresolvedHomeButNeverOverwritesANewerSelection() {
        settings.homeAirport = "KTTN"
        val edit = HomeChange("ZZZZ", "KTTN")
        edit.undo(settings)
        assertEquals("ZZZZ", settings.homeAirport)
        settings.homeAirport = "KSJC"
        edit.undo(settings)
        assertEquals("KSJC", settings.homeAirport)
        HomeChange("", "KSJC").undo(settings)
        assertFalse("home_airport" in saved)
    }

    @Test fun freshInstallUsesLocalTimeAndAccurateLocationWithoutWritingDefaults() {
        assertEquals(
            SettingsValues("", HomeScreen.AIRPORTS, alwaysNearby = false, localTime = true,
                useGps = true, radiusNm = 30, mobileData = false),
            settings.read(),
        )
        assertFalse(settings.disclaimerAgreed)
        assertTrue(saved.isEmpty())
    }

    @Test fun upgradePreservesUtcAndEveryOtherChoiceEvenWhenEditingAnotherSetting() {
        val original = mapOf(
            "home_screen" to "Weather", "home_airport" to " ttn ", "show_local_time" to false,
            "always_show_nearby" to true, "location_use_gps" to false, "location_nearby_radius" to "50",
            "auto_download_on_3G" to true, "disclaimer_agreed" to true, "notification_permission_asked" to true,
            "recent_searches" to "airports", "recent_weather_searches" to "stations",
        )
        saved.putAll(original)
        assertEquals(
            SettingsValues("TTN", HomeScreen.WEATHER, alwaysNearby = true, localTime = false,
                useGps = false, radiusNm = 50, mobileData = true),
            settings.read(),
        )
        assertTrue(settings.disclaimerAgreed)
        assertEquals(original, saved)
        settings.radiusNm = 10
        assertEquals(original + ("location_nearby_radius" to "10"), saved)
        assertFalse(FlightSettings(preferences).localTime)
    }

    @Test fun writesStayCompatibleAcrossLaunches() {
        settings.homeScreen = HomeScreen.AIRPORTS
        settings.homeAirport = "kttn"
        settings.alwaysNearby = true
        settings.localTime = false
        settings.useGps = false
        settings.radiusNm = 30
        settings.mobileData = true
        settings.disclaimerAgreed = true
        assertEquals(
            mapOf("home_screen" to "A/FD", "home_airport" to "KTTN", "show_local_time" to false,
                "always_show_nearby" to true, "location_use_gps" to false, "location_nearby_radius" to "30",
                "auto_download_on_3G" to true, "disclaimer_agreed" to true),
            saved,
        )
        settings.homeScreen = HomeScreen.WEATHER
        settings.localTime = true
        assertEquals("Weather", saved["home_screen"])
        assertTrue(FlightSettings(preferences).localTime)
    }

    @Test fun missingOrUnsupportedChoicesFallBackWithoutOverwritingSavedValues() {
        saved["home_screen"] = "Unknown"
        for (value in listOf("", "abc", "0", "100")) {
            saved["location_nearby_radius"] = value
            assertEquals(30, settings.radiusNm)
            assertEquals(value, saved["location_nearby_radius"])
        }
        assertEquals(HomeScreen.AIRPORTS, settings.homeScreen)
    }

    @Test fun clearingAndRestoringHomeKeepsFaaCodesAndTheTestTopic() {
        for (code in listOf("47N", "TTN", "KTTN", "TEST")) {
            settings.homeAirport = code
            val before = settings.homeAirport
            settings.homeAirport = ""
            assertFalse("home_airport" in saved)
            assertEquals("", settings.homeAirport)
            settings.homeAirport = before
            assertEquals(code, settings.homeAirport)
        }
        assertEquals(listOf("all", "test"), appMessageTopics(settings.homeAirport))
    }

    @Test fun previewUsesTheDeviceZoneAtTheDisplayedInstant() {
        val zone = ZoneId.of("America/New_York")
        val before = Instant.parse("2026-03-08T06:59:00Z")
        val after = before.plusSeconds(60)
        assertEquals("01:59 EST · 06:59 UTC", timePreview(before, zone))
        assertEquals("03:00 EDT · 07:00 UTC", timePreview(after, zone))
        assertEquals("07:00 UTC · Same as local time", timePreview(after, ZoneOffset.UTC))
    }
}
