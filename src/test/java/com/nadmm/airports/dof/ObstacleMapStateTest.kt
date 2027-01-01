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

import androidx.lifecycle.SavedStateHandle
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import org.osmdroid.util.BoundingBox
import org.osmdroid.util.GeoPoint
import org.osmdroid.util.TileSystemWebMercator

class ObstacleMapStateTest {
    private fun obstacle(id: Long, code: String?, latitude: Double = 40.3) =
        ObstacleRow(id, latitude, -74.7, 220, 260, "TOWER", 1, "R", "N", "O", "1", "B", code)

    private val original = obstacle(1, "34-000012")
    private val different = obstacle(1, "34-000044")
    private val updated = obstacle(23, "34-000012")
    private val center = GeoPoint(40.28, -74.8)

    private fun saved(follow: Boolean = false, row: ObstacleRow = original): ObstacleMapState =
        ObstacleMapState(12.5).apply {
            center = this@ObstacleMapStateTest.center
            following = follow
            selected = row
        }

    @Test fun aRestoredSelectionWaitsForTheSamePublishedObstacleEvenIfTheRowIdChanges() {
        val values = saved().save(device = false)
        val restored = ObstacleMapState.restore(values)
        assertNull(restored.selected)
        assertNull(restored.viewport)
        assertEquals(center, restored.center)
        assertEquals(12.5, restored.zoom, 0.0)
        assertFalse(restored.following)
        // A second recreation can happen while the first read is still pending.
        val again = ObstacleMapState.restore(restored.save(device = false))
        again.reconcile(listOf(different, updated))
        assertSame(updated, again.selected)
    }

    @Test fun changingTheEditionDropsTheOldRowAndVerifiesTheNewOne() {
        val map = saved()
        map.deferSelection()
        assertNull(map.selected)
        map.reconcile(listOf(updated))
        assertSame(updated, map.selected)
        map.deferSelection()
        map.reconcile(listOf(different))
        assertNull(map.selected)
        map.reconcile(listOf(updated))
        assertNull(map.selected)
    }

    @Test fun missingAmbiguousOrMovedObstacleCannotReopenTheSheet() {
        for (rows in listOf(
            emptyList(), listOf(different), listOf(obstacle(1, original.oasCode, 40.31)),
            listOf(original, updated),
        )) {
            val map = ObstacleMapState.restore(saved().save(device = false))
            map.reconcile(rows)
            assertNull(map.selected)
        }
        for (code in listOf(null, "", "  ")) {
            val row = obstacle(1, code)
            val map = saved(row = row)
            map.reconcile(listOf(row))
            assertSame(row, map.selected)
            val restored = ObstacleMapState.restore(map.save(device = false))
            restored.reconcile(listOf(row))
            assertNull(restored.selected)
        }
    }

    @Test fun aFollowingDeviceReacquiresItsFixButRetainsZoomAndManualPans() {
        val following = saved(follow = true)
        val reacquired = ObstacleMapState.restore(following.save(device = true))
        assertTrue(reacquired.following)
        assertNull(reacquired.center)
        assertEquals(12.5, reacquired.zoom, 0.0)
        assertEquals(center, ObstacleMapState.restore(following.save(device = false)).center)
        assertEquals(center, ObstacleMapState.restore(saved().save(device = true)).center)
        reacquired.recenter()
        reacquired.reconcile(listOf(updated))
        assertNull(reacquired.selected)
    }

    @Test fun returningWithAnExpiredFixKeepsTheManualViewButRequiresNewRows() {
        val manual = saved().apply { viewport = BoundingBox(40.4, -74.6, 40.2, -74.8) }
        manual.clearPosition(reacquiring = true)
        // The wait for a new fix can time out before a late position arrives.
        manual.clearPosition(reacquiring = true)
        assertNull(manual.viewport)
        assertNull(manual.selected)
        assertFalse(manual.following)
        assertEquals(center, manual.center)
        assertEquals(12.5, manual.zoom, 0.0)
        manual.reconcile(listOf(updated))
        assertSame(updated, manual.selected)

        val following = saved(follow = true)
        following.clearPosition(reacquiring = true)
        assertTrue(following.following)
        assertNull(following.center)
        assertEquals(12.5, following.zoom, 0.0)
        following.clearPosition(reacquiring = false)
        following.reconcile(listOf(updated))
        assertNull(following.selected)
        assertEquals(0.0, following.zoom, 0.0)
    }

    @Test fun aNewVisitKeepsScaleAndSortButHasNoCenterSelectionOrViewport() {
        val saved = SavedStateHandle()
        val page = NearbyObstaclesViewModel(emptyMap(), saved, ObstacleOrder.HIGHEST, 12.25) { ObstacleProblem.UNAVAILABLE }
        assertEquals(ObstacleOrder.HIGHEST, page.order)
        assertEquals(12.25, page.map.zoom, 0.0)
        assertNull(page.map.center)
        assertNull(page.map.viewport)
        assertNull(page.map.selected)
        page.sort(ObstacleOrder.NEAREST)
        val restored = NearbyObstaclesViewModel(emptyMap(), saved) { ObstacleProblem.UNAVAILABLE }
        assertEquals(ObstacleOrder.NEAREST, restored.order)
    }

    @Test fun rotatingIntoAShorterWindowDoesNotMoveTheCameraOrCloseTheSheet() {
        val state = saved()
        state.viewport = BoundingBox(40.29, -74.6, 40.27, -75.0)
        state.reconcile(emptyList())
        assertSame(original, state.selected)
        assertEquals(center, state.center)
        state.deferSelection()
        state.reconcile(emptyList())
        assertNull(state.selected)
    }

    @Test fun repeatedRestoresKeepBothAxesOnTheSamePixelAtFractionalZoom() {
        val tiles = TileSystemWebMercator()
        val world = 2_463_142.92
        for (position in listOf(center, GeoPoint(39.87, -75.24), GeoPoint(51.87, 179.99999), GeoPoint(52.0, -179.99))) {
            val x = tiles.getMercatorXFromLongitude(position.longitude, world, true)
            val y = tiles.getMercatorYFromLatitude(position.latitude, world, true)
            var next = position
            repeat(5) {
                next = tiles.obstacleCameraCenter(
                    tiles.getMercatorXFromLongitude(next.longitude, world, true),
                    tiles.getMercatorYFromLatitude(next.latitude, world, true), world,
                )
            }
            assertEquals(x, tiles.getMercatorXFromLongitude(next.longitude, world, true))
            assertEquals(y, tiles.getMercatorYFromLatitude(next.latitude, world, true))
        }
    }

    @Test fun keepTheSelectionClearOfTheSheetAndScreenEdgesWhenThereIsRoom() {
        assertEquals(0, obstacleSheetOffset(360, 420, 16))
        assertEquals(-96, obstacleSheetOffset(500, 420, 16))
        assertEquals(-296, obstacleSheetOffset(700, 420, 16))
        assertEquals(148, obstacleSheetOffset(-100, 420, 16))
        assertEquals(0, obstacleSheetOffset(700, 40, 16))
    }
}
