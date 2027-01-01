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

import androidx.compose.ui.geometry.Rect
import androidx.lifecycle.SavedStateHandle
import com.nadmm.airports.dof.ObstacleField.HEIGHT
import com.nadmm.airports.dof.ObstacleField.LIGHTING
import com.nadmm.airports.dof.ObstacleField.TYPE
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import org.osmdroid.util.BoundingBox
import org.osmdroid.util.GeoPoint

class ObstacleResultsTest {
    private fun obstacle(id: Long, agl: Int, msl: Int, type: String, lighting: String?) =
        ObstacleRow(id, 37.0, -122.0, agl, msl, type, 1, lighting, "N", "O", "1", "B")

    private val rows = listOf(
        obstacle(1, 500, 510, "TOWER", "R"),
        obstacle(2, 230, 300, "BLDG", "R"),
        obstacle(3, 200, 890, "TOWER", null),
        obstacle(4, 100, 510, "TOWER", "S"),
        obstacle(5, 50, 150, "TOWER", "N"),
    )

    @Test fun toolbarDistinguishesAnEmptyViewFromNoMatchingObstacles() {
        val filters = mapOf(HEIGHT to "500", LIGHTING to "unlit")
        val empty = ObstacleResults(emptyList(), filters)
        assertEquals("0 in view", empty.countLabel)
        assertFalse(empty.filteredEmpty)
        val filtered = ObstacleResults(rows, filters)
        assertEquals("0 of 5 in view", filtered.countLabel)
        assertTrue(filtered.filteredEmpty)
        val cleared = ObstacleResults(rows, emptyMap())
        assertEquals("5 in view", cleared.countLabel)
        assertFalse(cleared.filteredEmpty)
        val many = ObstacleResults(List(1000) { rows.first() } + rows, mapOf(HEIGHT to "500"))
        assertEquals("1,001 of 1,005 in view", many.countLabel)
    }

    @Test fun onlyTheTopmostDrawnHeightLabelOwnsATapAndPreviousFramesAreForgotten() {
        val labels = ObstacleLabels()
        labels.add(rows[0], Rect(10f, 10f, 120f, 30f))
        labels.add(rows[1], Rect(90f, 15f, 180f, 40f))
        assertSame(rows[0], labels.hit(80f, 20f))
        assertSame(rows[1], labels.hit(100f, 20f))
        assertNull(labels.hit(121f, 11f))
        labels.clear()
        assertNull(labels.hit(100f, 20f))
        labels.add(rows[2], Rect(10f, 10f, 120f, 30f))
        assertSame(rows[2], labels.hit(100f, 20f))
        assertNull(labels.hit(170f, 20f))
    }

    @Test fun obstacleSheetDismissalLeavesTheCameraAloneAndRecenterResumesFollowing() {
        val state = ObstacleMapState()
        val center = GeoPoint(40.3, -74.7)
        state.center = center
        state.zoom = 11.5
        state.following = false
        state.selected = rows.first()
        state.selected = null
        assertSame(center, state.center)
        assertEquals(11.5, state.zoom, 0.0)
        assertFalse(state.following)
        assertEquals(0, state.recenterRequest)
        state.selected = rows.last()
        state.recenter()
        assertNull(state.selected)
        assertTrue(state.following)
        assertEquals(1, state.recenterRequest)
    }

    @Test fun losingLocationClearsTheOldViewportAndSelectionButKeepsTheListOrder() {
        val filters = mapOf(HEIGHT to "200")
        val model = NearbyObstaclesViewModel(filters, SavedStateHandle()) { ObstacleProblem.UNAVAILABLE }
        model.sort(ObstacleOrder.NEAREST)
        val oldView = BoundingBox(40.4, -74.6, 40.2, -74.8)
        model.map.viewport = oldView
        model.map.center = GeoPoint(40.3, -74.7)
        model.map.zoom = 11.5
        model.map.following = false
        model.map.selected = rows.first()
        model.clearPosition()
        model.onViewportChanged(oldView)
        assertNull(model.map.viewport)
        assertNull(model.map.center)
        assertEquals(0.0, model.map.zoom, 0.0)
        assertNull(model.map.selected)
        assertTrue(model.map.following)
        assertEquals(filters, model.filters)
        assertEquals(ObstacleOrder.NEAREST, model.order)
    }

    @Test fun theTallSymbolUsesAboveGroundHeightAtTheThousandFootBoundary() {
        assertFalse(obstacle(1, 999, 1800, "TOWER", null).tall)
        assertTrue(obstacle(2, 1000, 1000, "TOWER", null).tall)
    }

    @Test fun menuCountsIncludeOtherFiltersAndThresholdsAreInclusive() {
        val results = ObstacleResults(rows, mapOf(HEIGHT to "200", LIGHTING to "lighted", TYPE to "Tower"))
        assertEquals(5, results.inView)
        assertEquals(listOf(1L), results.visible.map { it.id })
        fun counts(field: ObstacleField) = results.choices.getValue(field).associate { it.value to it.count }
        assertEquals(mapOf(null to 2, "50" to 2, "200" to 1, "500" to 1), counts(HEIGHT))
        assertEquals(mapOf(null to 2, "lighted" to 1, "unlit" to 1), counts(LIGHTING))
        assertEquals(mapOf(null to 2, "Building" to 1, "Tower" to 1), counts(TYPE))
    }

    @Test fun allIsFirstAndCountsOnlyTheOtherFiltersEvenWithNoMatches() {
        val selected = mapOf(HEIGHT to "500", LIGHTING to "unlit", TYPE to "Tower")
        val results = ObstacleResults(rows, selected)
        assertTrue(results.visible.isEmpty())
        for (field in ObstacleField.entries) {
            val options = results.choices.getValue(field)
            val all = options.first()
            assertEquals("All", all.label)
            assertNull(all.value)
            assertEquals(ObstacleResults(rows, selected - field).visible.size, all.count)
            assertEquals(1, options.count { it.value == null })
        }
    }

    @Test fun unknownLightingIsIncludedWithUnlitAndTheMapStaysTallestFirst() {
        val results = ObstacleResults(rows, mapOf(LIGHTING to "unlit", HEIGHT to "50"))
        assertEquals(listOf(3L, 5L), results.visible.map { it.id })
    }

    @Test fun distinguishUnknownLightingFromAnExplicitUnlitCodeOnCards() {
        assertEquals(ObstacleLighting.UNKNOWN, DofListDataModel.lighting(null))
        assertEquals(ObstacleLighting.UNKNOWN, DofListDataModel.lighting("?"))
        assertEquals(ObstacleLighting.UNLIT, DofListDataModel.lighting("N"))
        assertEquals(ObstacleLighting.LIGHTED, DofListDataModel.lighting("D"))
    }

    @Test fun absentSavedTypeIsStillOfferedWithZeroMatches() {
        val results = ObstacleResults(rows, mapOf(TYPE to "Crane"))
        assertTrue(results.visible.isEmpty())
        assertEquals(0, results.choices.getValue(TYPE).single { it.value == "Crane" }.count)
        assertEquals(5, results.choices.getValue(TYPE).first().count)
    }

    @Test fun tallestTenGetLabelsWithoutProximityColor() {
        val ranked = (1L..11L).map { obstacle(it, 500 - it.toInt(), 600, "TOWER", "R") }
        val highlights = ObstacleHighlights(ranked) { false }
        assertEquals(ranked.take(10), highlights.labeled.toList())
        assertTrue(highlights.near.isEmpty())
    }

    @Test fun proximityColorRequiresAtLeast100FeetRegardlessOfRank() {
        val highlights = ObstacleHighlights(rows) { it.id != 2L }
        assertEquals(listOf(1L, 3L, 4L), highlights.near.map { it.id })
        assertEquals(listOf(1L, 2L, 3L, 4L), highlights.labeled.map { it.id })
    }

    @Test fun proximityAndRankingUseDifferentHeightThresholds() {
        val items = listOf(101, 100, 99).map { obstacle(it.toLong(), it, 1400, "TOWER", null) }
        val distant = ObstacleHighlights(items)
        assertEquals(listOf(items.first()), distant.labeled.toList())
        val nearby = ObstacleHighlights(items) { true }
        assertEquals(items.take(2), nearby.near.toList())
        assertEquals(nearby.near, nearby.labeled)
    }

    @Test fun theOneMileBoundaryIsInclusiveAndFarRowsSkipTheDistanceCalculation() {
        assertTrue(withinOneNm(0.0) { 1851.9f })
        assertTrue(withinOneNm(-1.0 / 60) { 1852f })
        assertFalse(withinOneNm(0.0) { 1852.1f })
        assertFalse(withinOneNm(.02) { error("Already too far north") })
        assertFalse(withinOneNm(-.02) { error("Already too far south") })
    }

    @Test fun elevationOrderKeepsHeightOrderOnTiesWithoutChangingTheMap() {
        val results = ObstacleResults(rows, emptyMap())
        val tallest = ObstacleOrder.TALLEST.arrange(results.visible) { error("Unexpected distance") }
        val highest = ObstacleOrder.HIGHEST.arrange(results.visible) { error("Unexpected distance") }
        assertEquals(listOf(3L, 1L, 4L, 2L, 5L), highest.map { it.id })
        assertSame(results.visible, tallest)
        assertEquals(rows, tallest)
    }

    @Test fun nearestUsesUnroundedDistancesOncePerRowAndPreservesTies() {
        val distances = listOf(2.02f, 1.9f, 2.01f, 2.01f, 1f)
        var measured = 0
        val nearest = ObstacleOrder.NEAREST.arrange(rows) {
            measured++
            distances[it.id.toInt() - 1]
        }
        assertEquals(rows.size, measured)
        assertEquals(listOf(5L, 2L, 3L, 4L, 1L), nearest.map { it.id })
    }
}
