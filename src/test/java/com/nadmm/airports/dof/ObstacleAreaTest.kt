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

package com.nadmm.airports.dof

import com.nadmm.airports.afd.AirportListDataModel
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import org.osmdroid.util.BoundingBox

class ObstacleAreaTest {
    private val view = BoundingBox(37.5, -122.0, 37.3, -122.2)
    private val shifted = BoundingBox(37.6, -121.9, 37.4, -122.1)
    private val distant = BoundingBox(40.4, -74.6, 40.2, -74.8)

    private val field = AirportListDataModel(
        "123A", "KPAO", "PAO", "Palo Alto", "Palo Alto", "CA", "PU", "Y", "O", 6f, "", "", "",
        latitude = 37.46, longitude = -122.11,
    )

    @Test fun theAirportReferenceUsesTheCatalogIdentifierAndElevationInMeters() {
        val origin = requireNotNull(field.fixedOrigin())
        assertEquals("KPAO", origin.code)
        assertEquals(1.8288, origin.altitudeMeters, 0.0001)
        assertEquals("PAO", field.copy(icao = null).fixedOrigin()?.code)
        assertEquals(0.0, requireNotNull(field.copy(elevation = null).fixedOrigin()).altitudeMeters, 0.0)
    }

    @Test fun incompleteAndInvalidAirportReferencesAreRejected() {
        assertNull(field.copy(icao = null, faa = " ").fixedOrigin())
        for (lat in listOf(null, 90.01, -90.01, Double.NaN)) {
            assertNull(field.copy(latitude = lat).fixedOrigin())
        }
        for (lon in listOf(null, -180.01, 180.01, Double.POSITIVE_INFINITY)) {
            assertNull(field.copy(longitude = lon).fixedOrigin())
        }
    }

    @Test fun rotationAndSmallPansReusePendingAndCompletedReads() = runCacheTest {
        var reads = 0
        val started = CompletableDeferred<Unit>()
        val release = CompletableDeferred<Unit>()
        val cache = ObstacleAreaCache(this) { box ->
            reads++
            started.complete(Unit)
            release.await()
            ObstacleArea(box, emptyList())
        }
        val initial = async { cache.forView(view) }
        started.await()
        initial.cancelAndJoin()
        val moved = async { cache.forView(shifted) }
        release.complete(Unit)
        val loaded = requireNotNull(moved.await())
        assertSame(loaded, cache.forView(view))
        assertSame(loaded, cache.forView(view.clone()))
        assertEquals(1, reads)
        cache.clear()
        assertNotSame(loaded, cache.forView(view))
        assertEquals(2, reads)
    }

    @Test fun aRepairInvalidatesBothTheBufferedAreaAndAnInFlightRead() = runCacheTest {
        var revision = 1L
        val started = CompletableDeferred<Unit>()
        val release = CompletableDeferred<Unit>()
        val original = ObstacleAreaCache(this, { revision == 1L }) { box ->
            if (box.covers(distant)) {
                started.complete(Unit)
                release.await()
            }
            ObstacleArea(box, emptyList())
        }
        assertTrue(requireNotNull(original.forView(view)).box.covers(view))
        val load = async { original.forView(distant) }
        started.await()
        revision++
        release.complete(Unit)
        assertNull(load.await())
        assertFalse(original.isCurrent)
        assertNull(original.forView(view))

        val replacement = ObstacleAreaCache(this, { revision == 2L }) { box ->
            ObstacleArea(box, listOf(row(27, 37.41, -122.12)))
        }
        assertEquals(27L, requireNotNull(replacement.forView(view)).visibleIn(view).single().id)
    }

    @Test fun leavingTheBufferedAreaCancelsTheObsoleteRead() = runCacheTest {
        val started = CompletableDeferred<Unit>()
        val cache = ObstacleAreaCache(this) { box ->
            if (box.covers(view)) {
                started.complete(Unit)
                awaitCancellation()
            }
            ObstacleArea(box, emptyList())
        }
        val obsolete = async { cache.forView(view) }
        started.await()
        val current = requireNotNull(cache.forView(distant))
        obsolete.join()
        assertTrue(obsolete.isCancelled)
        assertTrue(current.box.covers(distant))
        assertFalse(current.box.covers(view))
        assertSame(current, cache.forView(distant))
    }

    @Test fun returningToTheLoadedAreaCancelsAPendingReadElsewhere() = runCacheTest {
        val started = CompletableDeferred<Unit>()
        val cache = ObstacleAreaCache(this) { box ->
            if (box.covers(distant)) {
                started.complete(Unit)
                awaitCancellation()
            }
            ObstacleArea(box, emptyList())
        }
        val previous = requireNotNull(cache.forView(view))
        val other = async { cache.forView(distant) }
        started.await()
        assertSame(previous, cache.forView(shifted))
        other.join()
        assertTrue(other.isCancelled)
    }

    @Test fun aFailedReadCanRetryWithoutLosingTheLastUsableArea() = runCacheTest {
        var reads = 0
        val cache = ObstacleAreaCache(this) { box ->
            if (++reads == 2) null else ObstacleArea(box, emptyList())
        }
        val previous = requireNotNull(cache.forView(view))
        assertNull(cache.forView(distant))
        assertSame(previous, cache.forView(view))
        assertTrue(requireNotNull(cache.forView(distant)).box.covers(distant))
        assertEquals(3, reads)
    }

    @Test fun locationLossCancelsTheReadAndReacquiringTheSameFixStartsAgain() = runCacheTest {
        val started = CompletableDeferred<Unit>()
        var reads = 0
        val cache = ObstacleAreaCache(this) { box ->
            if (++reads == 1) {
                started.complete(Unit)
                awaitCancellation()
            }
            ObstacleArea(box, emptyList())
        }
        val first = async { cache.forView(view) }
        started.await()
        cache.clear()
        first.join()
        assertTrue(first.isCancelled)
        assertTrue(requireNotNull(cache.forView(view)).box.covers(view))
        assertEquals(2, reads)
    }

    @Test fun aViewportAcrossTheDateLineIncludesBothSidesAndPreservesHeightOrder() = runCacheTest {
        val bounds = BoundingBox(53.0, -179.0, 51.0, 179.0)
        val area = ObstacleArea(bounds, listOf(
            row(1, 52.0, 179.9), row(2, 52.0, 0.0), row(3, 51.0, -179.0), row(4, 53.1, 179.1),
        ))
        assertTrue(bounds.covers(BoundingBox(52.5, -179.8, 51.5, 179.8)))
        assertTrue(bounds.covers(BoundingBox(52.5, 179.9, 51.5, 179.5)))
        assertFalse(bounds.covers(BoundingBox(52.5, -178.8, 51.5, 179.8)))
        assertFalse(bounds.covers(BoundingBox(52.5, 179.8, 51.5, -179.8)))
        assertEquals(listOf(1L, 3L), area.visibleIn(bounds).map { it.id })
    }

    private fun row(id: Long, latitude: Double, longitude: Double) =
        ObstacleRow(id, latitude, longitude, 500 - id.toInt(), 550, "TOWER", 1, "R", "N", "O", "1", "B")

    private fun runCacheTest(block: suspend CoroutineScope.() -> Unit) = runBlocking {
        withTimeout(5_000, block)
    }
}
