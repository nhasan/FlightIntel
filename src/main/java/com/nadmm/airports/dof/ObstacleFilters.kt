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

import android.content.SharedPreferences
import androidx.core.content.edit
import java.util.Locale
import kotlinx.serialization.Serializable

internal enum class ObstacleField(val title: String, val prefKey: String) {
    HEIGHT("Height", "dof_filter_height"),
    LIGHTING("Lighting", "dof_filter_lighting"),
    TYPE("Type", "dof_filter_type");

    fun label(value: String): String = when (this) {
        HEIGHT -> "$value ft+ AGL"
        LIGHTING -> if (value == "lighted") "Lighted" else "Unlit"
        TYPE -> value
    }
}

internal data class ObstacleChoice(val value: String?, val label: String, val count: Int)

/** Saved filter keys match the previous chip bar. */
internal fun SharedPreferences.obstacleFilters() = ObstacleField.entries.mapNotNull { field ->
    getString(field.prefKey, null)?.let { field to it }
}.toMap()

internal fun SharedPreferences.saveObstacleFilters(filters: Map<ObstacleField, String>) {
    edit {
        for (field in ObstacleField.entries) putString(field.prefKey, filters[field])
    }
}

/** Build the map rows and menu counts together off the UI thread. Each menu excludes only its own filter. */
internal class ObstacleResults(rows: List<ObstacleRow>, val selected: Map<ObstacleField, String>) {
    val inView = rows.size
    val visible: List<ObstacleRow>
    val choices: Map<ObstacleField, List<ObstacleChoice>>
    val countLabel: String
    val filteredEmpty get() = inView > 0 && visible.isEmpty()

    init {
        val matches = ArrayList<ObstacleRow>()
        val minAgl = selected[ObstacleField.HEIGHT]?.toIntOrNull() ?: Int.MIN_VALUE
        val light = selected[ObstacleField.LIGHTING]
        val type = selected[ObstacleField.TYPE]
        val heights = linkedMapOf(50 to 0, 200 to 0, 500 to 0)
        var allHeights = 0
        var lighted = 0
        var unlit = 0
        val types = sortedMapOf<String, Int>(String.CASE_INSENSITIVE_ORDER)
        if (type != null) types[type] = 0
        for (row in rows) {
            val heightMatches = row.aglHeight >= minAgl
            // Unknown lighting counts as unlit, but the card still says it is unknown.
            val lightMatches = light == null || row.isLighted == (light == "lighted")
            val typeMatches = type == null || row.typeName == type
            if (lightMatches && typeMatches) {
                allHeights++
                for (entry in heights.entries) {
                    if (row.aglHeight >= entry.key) entry.setValue(entry.value + 1)
                }
                if (heightMatches) matches.add(row)
            }
            if (heightMatches && typeMatches) {
                if (row.isLighted) lighted++ else unlit++
            }
            if (heightMatches && lightMatches) {
                types[row.typeName] = types.getOrDefault(row.typeName, 0) + 1
            }
        }
        visible = matches
        countLabel = if (matches.size < inView) "%,d of %,d in view".format(Locale.US, matches.size, inView)
            else "%,d in view".format(Locale.US, inView)
        fun all(count: Int) = ObstacleChoice(null, "All", count)
        choices = mapOf(
            ObstacleField.HEIGHT to listOf(all(allHeights)) + heights.map { [height, count] ->
                ObstacleChoice(height.toString(), ObstacleField.HEIGHT.label(height.toString()), count)
            },
            ObstacleField.LIGHTING to listOf(
                all(lighted + unlit), ObstacleChoice("lighted", "Lighted", lighted),
                ObstacleChoice("unlit", "Unlit", unlit),
            ),
            ObstacleField.TYPE to listOf(all(types.values.sum())) + types.map { [name, count] ->
                ObstacleChoice(name, name, count)
            },
        )
    }
}

/** Rows come tallest first. Rank adds map labels, while proximity alone controls red styling. */
internal class ObstacleHighlights(
    rows: List<ObstacleRow> = emptyList(),
    withinOneNm: (ObstacleRow) -> Boolean = { false },
) {
    val near = rows.asSequence().takeWhile { it.aglHeight >= 100 }.filter(withinOneNm).toSet()
    val labeled = rows.take(10).filter { it.aglHeight > 100 }.toSet() + near
}

/** Only the List tab changes order. The overlay always needs descending AGL, even for distance ties. */
@Serializable
internal enum class ObstacleOrder(val title: String) {
    TALLEST("Tallest first (AGL)"), NEAREST("Nearest first"), HIGHEST("Highest elevation (MSL)");

    fun arrange(rows: List<ObstacleRow>, distance: (ObstacleRow) -> Float): List<ObstacleRow> = when (this) {
        TALLEST -> rows
        HIGHEST -> rows.sortedByDescending { it.mslHeight }
        // Compute one unrounded distance per row, never one per comparison.
        NEAREST -> rows.map { it to distance(it) }.sortedBy { it.second }.map { it.first }
    }
}
