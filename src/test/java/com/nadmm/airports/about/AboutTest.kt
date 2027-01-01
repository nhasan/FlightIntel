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

package com.nadmm.airports.about

import java.net.URI
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AboutTest {
    @Test fun identifiesTheInstalledBuildForFeedbackAndCopying() {
        val version = AppVersion("1.2.3", 9876543210L)
        assertEquals("Version 1.2.3", version.label)
        assertEquals("FlightIntel 1.2.3 (build 9876543210)", version.description)
        for (name in listOf(null, "", " ")) {
            assertEquals("Build 123", AppVersion(name, 123).label)
            assertEquals("FlightIntel (build 123)", AppVersion(name, 123).description)
        }
    }

    @Test fun aWorkingPlayStoreDoesNotAlsoOpenTheBrowser() {
        val requests = mutableListOf<String>()
        assertNull(openStore("example.app") { requests.add(it) })
        assertEquals(listOf("market://details?id=example.app"), requests)
    }

    @Test fun fallsBackToHttpsAndOffersThatAddressOnlyIfBothAttemptsFail() {
        val web = "https://play.google.com/store/apps/details?id=example.app"
        for (browser in listOf(true, false)) {
            val requests = mutableListOf<String>()
            val unavailable = openStore("example.app") {
                requests.add(it)
                browser && it == web
            }
            assertEquals(listOf("market://details?id=example.app", web), requests)
            assertEquals(if (browser) null else web, unavailable)
        }
    }

    @Test fun webLinksIncludeProviderCreditsAndTheProjectResources() {
        val sources = AboutContent.sources
        assertEquals(sources.size, sources.distinctBy { it.name }.size)
        val links = listOf(AboutContent.GUIDE, AboutContent.SOURCE, AboutContent.ISSUES, AboutContent.LICENSE) +
            sources.map { it.url }
        for (link in links) {
            val uri = URI(link)
            assertEquals("https", uri.scheme)
            assertTrue(link, !uri.host.isNullOrBlank())
        }
        assertEquals("nms.aim.faa.gov", URI(sources.single { it.name == "NOTAMs" }.url).host)
        assertTrue("© OpenStreetMap contributors" in sources.single { it.name == "Maps" }.attribution)
        for (label in listOf("Winds aloft", "Weather symbols")) {
            val credit = sources.single { it.name == label }.attribution
            assertTrue("CC BY 4.0" in credit.replace('\u00a0', ' '))
        }
    }

    @Test fun noticesRetainTheNavigationWarningAndDistinguishTheTwoCoordinateRequests() {
        val disclaimer = AboutContent.disclaimer.joinToString(" ") { it.text }
        assertTrue("14 CFR 91.103" in disclaimer)
        assertTrue("Do not use the navigation and location information as a primary means of navigation" in disclaimer)
        assertTrue(AboutContent.INDEPENDENCE in disclaimer)
        assertTrue(AboutContent.license.any { AboutContent.LICENSE in it })
        val privacy = AboutContent.privacy.joinToString(" ") { it.text }
        assertTrue("weather station’s coordinates to Open-Meteo" in privacy)
        assertTrue("airport’s coordinates to VFRmap" in privacy)
        assertTrue("Firebase Cloud Messaging" in privacy)
    }
}
