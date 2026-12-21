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

import com.nadmm.airports.dof.ObstacleField.HEIGHT
import com.nadmm.airports.dof.ObstacleField.LIGHTING
import com.nadmm.airports.dof.ObstacleField.TYPE
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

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

    @Test fun menuCountsIncludeOtherFiltersAndThresholdsAreInclusive() {
        val results = ObstacleResults(rows, mapOf(HEIGHT to "200", LIGHTING to "lighted", TYPE to "Tower"))
        assertEquals(5, results.inView)
        assertEquals(listOf(1L), results.visible.map { it.id })
        fun counts(field: ObstacleField) = results.choices.getValue(field).associate { it.value to it.count }
        assertEquals(mapOf(null to 2, "50" to 2, "200" to 1, "500" to 1), counts(HEIGHT))
        assertEquals(mapOf(null to 2, "lighted" to 1, "unlit" to 1), counts(LIGHTING))
        assertEquals(mapOf(null to 2, "Building" to 1, "Tower" to 1), counts(TYPE))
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
