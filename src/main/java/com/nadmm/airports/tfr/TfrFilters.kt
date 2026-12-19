/*
 * FlightIntel for Pilots
 *
 * Copyright 2012-2026 Nadeem Hasan <nhasan@nadmm.com>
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
package com.nadmm.airports.tfr

import androidx.preference.PreferenceManager
import com.nadmm.airports.databinding.TfrFiltersBinding
import com.nadmm.airports.tfr.TfrList.Tfr
import com.nadmm.airports.utils.FilterChips

/** Nationwide preferences apply to both tabs, never to an airport search. */
internal class TfrFilters(
    binding: TfrFiltersBinding,
    private val rows: List<TfrRow>,
    private val onChange: (List<TfrRow>) -> Unit,
) {
    /** What a TFR can be filtered by, and where the choice is remembered. */
    private enum class Field(val title: String, val prefKey: String) {
        STATE("State", "tfr_filter_state"),
        CENTER("Center", "tfr_filter_center"),
        TYPE("Type", "tfr_filter_type");

        fun keyOf(tfr: Tfr): String = when (this) {
            STATE -> tfr.state
            CENTER -> tfr.facility
            TYPE -> tfr.type
        }.orEmpty()
    }

    private val bar: FilterChips
    private val filters: Map<Field, FilterChips.Filter>

    init {
        val prefs = PreferenceManager.getDefaultSharedPreferences(binding.root.context)
        bar = FilterChips(binding.root, binding.tfrFilterChips, prefs) {
            barChanged()
        }
        filters = mapOf(
            Field.STATE to binding.tfrFilterState,
            Field.CENTER to binding.tfrFilterCenter,
            Field.TYPE to binding.tfrFilterType,
        ).mapValues { (field, chip) ->
            bar.add(bar.Filter(chip, field.title, field.prefKey,
                label = { label(field, it) },
                allCount = { rows.count { matches(it.tfr, except = field) } },
                choices = { choices(field) }))
        }
        bar.update()
    }

    private fun barChanged() {
        bar.update()
        onChange(matching())
    }

    fun matching() = rows.filter { matches(it.tfr) }

    /** The values of [field] among the TFRs the other filters let through. */
    private fun choices(field: Field): List<FilterChips.Choice> {
        val counts = rows.filter { matches(it.tfr, except = field) }
            .groupingBy { field.keyOf(it.tfr) }.eachCount()
        // Alphabetical, with no center or an unknown value last
        return counts.keys.sortedWith(compareBy(
            { label(field, it) in setOf(NO_VALUE_CENTER, NO_VALUE) },
            { label(field, it).lowercase() }))
            .map { FilterChips.Choice(it, label(field, it), counts[it]) }
    }

    private fun matches(tfr: Tfr, except: Field? = null): Boolean =
        filters.all { (field, filter) ->
            field == except || filter.value == null || field.keyOf(tfr) == filter.value
        }

    /** How a filter value reads on its chip and in its menu. */
    private fun label(field: Field, key: String): String = when {
        field == Field.CENTER && (key.isEmpty() || key == NO_CENTER) -> NO_VALUE_CENTER
        field == Field.CENTER ->
            rows.firstNotNullOfOrNull { row ->
                row.tfr.facilityName?.takeIf { row.tfr.facility == key && it.isNotBlank() }
            } ?: key
        key.isEmpty() -> NO_VALUE
        else -> key
    }

    companion object {
        // What the TFR list has for the facility of TFRs with no center, such
        // as those nationwide
        private const val NO_CENTER = "Not"
        // Labels for TFRs with no center, or no state or type
        private const val NO_VALUE_CENTER = "None"
        private const val NO_VALUE = "Unknown"
    }
}
