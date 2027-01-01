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

package com.nadmm.airports.permissions

import kotlin.math.abs
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class NearbyQueryTest {
    private val query = NearbyQuery { current: Float, anchor: Float -> abs(current - anchor) }

    @Test
    fun aNewActiveCatalogAndRadiusTriggerOneNearbyLookupOnTheNextValidFix() {
        val device = FacilityQueries(7) { current: Float, anchor: Float -> abs(current - anchor) }
        assertTrue(device.update(0f, 30))
        device.resume(7)
        assertFalse(device.update(400f, 30))
        device.resume(8)
        assertTrue(device.update(400f, 30))
        device.resume(9)
        assertTrue(device.update(1_000f, 50))
        device.resume(9)
        assertFalse(device.update(1_000f, 50))
        device.clear()
        assertTrue(device.update(1_000f, 50))
    }

    @Test
    fun favoritesRefreshWithoutALocationOnlyWhenTheCatalogOrIdsChange() = runBlocking {
        val device = FacilityQueries(7) { current: Float, anchor: Float -> abs(current - anchor) }
        val ids = MutableStateFlow(setOf("KTTN"))
        val requests = Channel<Pair<Set<String>, Float?>>(Channel.UNLIMITED)
        val collector = launch { device.favorites(ids).collect(requests::send) }
        withTimeout(3_000) {
            assertEquals(ids.value to null, requests.receive())
            device.resume(8)
            assertEquals(ids.value to null, requests.receive())
            device.resume(8)
            ids.value = setOf("KTTN", "KSYR")
            assertEquals(ids.value to null, requests.receive())
            device.update(200f, 30)
            assertEquals(ids.value to 200f, requests.receive())
            device.clear()
            assertEquals(ids.value to null, requests.receive())
        }
        collector.cancelAndJoin()
    }

    @Test
    fun stationaryFixesAndCumulativeMovementUseTheLastQueryAsTheAnchor() {
        assertTrue(query.update(0f, 30))
        assertFalse(query.update(0f, 30))
        assertFalse(query.update(300f, 30))
        assertFalse(query.update(500f, 30))
        assertEquals(0f, query.origin)
        assertTrue(query.update(501f, 30))
        assertFalse(query.update(1f, 30))
    }

    @Test
    fun aRadiusChangeReanchorsOnceEvenWhenTheDeviceAlsoMoved() {
        assertTrue(query.update(0f, 30))
        assertTrue(query.update(0f, 10))
        assertFalse(query.update(0f, 10))
        assertTrue(query.update(850f, 50))
        assertFalse(query.update(850f, 50))
        assertFalse(query.update(1_350f, 50))
        assertTrue(query.update(1_351f, 50))
    }

    @Test
    fun theFirstFixAfterLosingThePositionAlwaysRestartsTheQuery() {
        assertTrue(query.update(120f, 30))
        query.clear()
        assertNull(query.origin)
        assertTrue(query.update(120f, 30))
    }

    @Test
    fun obstacleQueriesUseTheShorterThresholdAndNoRadius() {
        val obstacles = NearbyQuery(50f) { current: Float, anchor: Float -> abs(current - anchor) }
        assertTrue(obstacles.update(50f))
        assertFalse(obstacles.update(100f))
        assertTrue(obstacles.update(101f))
        assertFalse(obstacles.update(51f))
        assertTrue(obstacles.update(50f))
    }
}
