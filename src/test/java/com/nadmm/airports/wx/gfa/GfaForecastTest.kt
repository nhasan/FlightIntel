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

package com.nadmm.airports.wx.gfa

import com.nadmm.airports.wx.ReportStatus
import com.nadmm.airports.wx.chart.ChartState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.time.Duration.Companion.minutes

class GfaForecastTest {
    @Test fun defaultsToContinentalUsThreeHourClouds() {
        val forecast = GfaForecast()
        assertEquals("F03_gfa_clouds_us.png", forecast.fileName)
        assertEquals("/data/products/gfa/F03_gfa_clouds_us.png", forecast.path)
        assertEquals("wx/gfa", forecast.product.cacheDirectory)
        assertEquals("Continental US, Clouds, 3 hour forecast", forecast.description)
        assertEquals("F18_gfa_sfc_sw.png", GfaForecast(GfaRegion.SOUTHWEST, GfaLayer.SURFACE, 18).fileName)
    }

    @Test fun allProductsUseTheExistingAwcFileNamesAndSelectorOrder() {
        val regions = listOf("us", "nw", "nc", "ne", "w", "c", "e", "sw", "sc", "se")
        assertEquals(regions, GfaRegion.entries.map { it.code })
        assertEquals(listOf("Clouds", "Surface"), GfaLayer.entries.map { it.label })
        assertEquals(listOf(3, 6, 9, 12, 15, 18), GfaForecast.hours)
        val names = buildSet {
            for (region in GfaRegion.entries) {
                for (layer in GfaLayer.entries) {
                    for (hour in GfaForecast.hours) add(GfaForecast(region, layer, hour).fileName)
                }
            }
        }
        val expected = buildSet {
            for (region in regions) {
                for (layer in listOf("clouds", "sfc")) {
                    for (hour in listOf("03", "06", "09", "12", "15", "18")) add("F${hour}_gfa_${layer}_$region.png")
                }
            }
        }
        assertEquals(expected, names)
    }

    @Test(expected = IllegalArgumentException::class)
    fun rejectsAnUnsupportedForecastHour() {
        GfaForecast(hour = 4)
    }

    @Test fun changingAnySelectorClearsThePreviousImageAndItsTimeImmediately() {
        val initial = GfaForecast()
        val shown = ChartState(initial, "clouds", 123L, ReportStatus.AVAILABLE)
        val refreshing = shown.beginLoad(initial)
        assertTrue(refreshing.loading)
        assertEquals("clouds", refreshing.image)
        assertEquals(123L, refreshing.fetched)
        for (forecast in listOf(
            initial.copy(hour = 9), initial.copy(region = GfaRegion.CENTRAL), initial.copy(layer = GfaLayer.SURFACE),
        )) {
            val next = shown.beginLoad(forecast)
            assertEquals(forecast, next.chart)
            assertTrue(next.loading)
            assertNull(next.image)
            assertEquals(0L, next.fetched)
        }
    }

    @Test fun cacheAgeExpiresAtThirtyMinutesAndRejectsFutureTimes() {
        val saved = ChartState(GfaForecast(), "chart", 1000L, ReportStatus.AVAILABLE)
        val expires = 1000L + 30.minutes.inWholeMilliseconds
        assertTrue(saved.isFresh(expires - 1))
        assertFalse(saved.isFresh(expires))
        assertFalse(saved.isFresh(999L))
        assertFalse(saved.copy(fetched = 0L).isFresh(1000L))
        assertFalse(saved.copy(image = null).isFresh(1000L))
    }
}
