/*
 * FlightIntel for Pilots
 *
 * Copyright 2027 Nadeem Hasan <nhasan@nadmm.com>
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
package com.nadmm.airports.utils

import com.nadmm.airports.Application
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertThrows
import org.junit.Test
import org.w3c.dom.Element
import java.io.File
import java.net.ProtocolException
import java.net.URI
import java.net.URL
import java.net.URLStreamHandler
import javax.net.ssl.HttpsURLConnection
import javax.xml.parsers.DocumentBuilderFactory

class NetworkUtilsTest {
    @Test
    fun httpsRetainsPlatformVerificationAndTimeouts() {
        val connection = NetworkUtils.openHttpsConnection(URI("https://api.flightintel.com/").toURL())
        assertSame(HttpsURLConnection.getDefaultHostnameVerifier(), connection.hostnameVerifier)
        assertSame(HttpsURLConnection.getDefaultSSLSocketFactory(), connection.sslSocketFactory)
        assertEquals(15_000, connection.connectTimeout)
        assertEquals(30_000, connection.readTimeout)
    }

    @Test
    fun onlyFaaHostsKeepTheDefaultUserAgent() {
        fun userAgent(host: String) = NetworkUtils.openHttpsConnection(URI("https://$host/").toURL())
            .getRequestProperty("User-Agent")

        assertNull(userAgent("faa.gov"))
        assertNull(userAgent("aeronav.FAA.gov"))
        val agent = "FlightIntel/${Application.version} (Android; nhasan@nadmm.com)"
        assertEquals(agent, userAgent("aviationweather.gov"))
        assertEquals(agent, userAgent("notfaa.gov"))
        assertEquals(agent, userAgent("faa.gov.example.org"))
    }

    @Test
    fun rejectsInsecureOrHostlessUrlsBeforeOpeningAConnection() {
        val handler = object : URLStreamHandler() {
            override fun openConnection(url: URL): Nothing = error("Opened $url")
        }
        for (address in listOf("http://aviationweather.gov/", "file:///tmp/test", "https:/missing-host")) {
            val url = URL(null, address, handler)
            assertThrows(ProtocolException::class.java) { NetworkUtils.openHttpsConnection(url) }
        }
    }

    @Test
    fun manifestBlocksCleartextWithoutDomainExceptions() {
        val builder = DocumentBuilderFactory.newInstance().newDocumentBuilder()
        val manifest = builder.parse(File("src/main/AndroidManifest.xml"))
        val app = manifest.getElementsByTagName("application").item(0) as Element
        assertEquals("@xml/network_security_config", app.getAttribute("android:networkSecurityConfig"))

        val policy = builder.parse(File("src/main/res/xml/network_security_config.xml"))
        val base = policy.getElementsByTagName("base-config").item(0) as Element
        assertEquals("false", base.getAttribute("cleartextTrafficPermitted"))
        assertEquals(0, policy.getElementsByTagName("domain-config").length)
    }
}
