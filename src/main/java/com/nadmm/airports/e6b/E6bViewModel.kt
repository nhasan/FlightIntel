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

package com.nadmm.airports.e6b

import android.app.Application
import android.os.Parcelable
import androidx.core.content.edit
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.SavedStateHandle
import com.nadmm.airports.settings.flightPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.parcelize.Parcelize

private const val RECENT = "e6b_recent"
private const val CATEGORY = "e6b_category"
private const val UNITS = "e6b_units_"

/** Flight numbers belong to this task. Only tool keys and unit preferences survive a fresh visit. */
@Parcelize
internal data class E6bWork(
    private val forms: Map<String, List<String>> = emptyMap(),
    val percent: Boolean = false,
    val conversion: Conversion = Conversion(),
) : Parcelable {
    fun texts(calculator: E6bCalculator) = forms[calculator.key] ?: calculator.defaults

    fun enter(calculator: E6bCalculator, index: Int, value: String): E6bWork {
        val values = texts(calculator).toMutableList()
        values[index] = value
        return copy(forms = forms + (calculator.key to values))
    }

    fun usePercent(enabled: Boolean): E6bWork {
        if (percent == enabled) return this
        // Changing the unit must never reinterpret a previously entered gradient.
        return enter(E6bMenus.climbRate, 0, "").copy(percent = enabled)
    }

    fun reset(tool: E6bEntry): E6bWork = when (tool) {
        is E6bCalculator -> copy(
            forms = forms - tool.key,
            percent = percent && tool.key != E6bMenus.climbRate.key,
        )
        is E6bUnitConverter -> copy(conversion = conversion.reset())
        is E6bMenu -> this
    }
}

internal fun recentCalculators(keys: List<String>) = keys.distinct()
    .mapNotNull { E6bMenus.find(it) as? E6bCalculator }.take(3)

internal enum class E6bBackAction { CLOSE_TOOL, CLOSE_SEARCH, SYSTEM }

/** On a tablet the tool stays alongside the catalog, including while searching. */
internal fun e6bBackAction(split: Boolean, tool: E6bEntry?, query: String?) = when {
    !split && tool != null -> E6bBackAction.CLOSE_TOOL
    query != null -> E6bBackAction.CLOSE_SEARCH
    else -> E6bBackAction.SYSTEM
}

internal class E6bViewModel(app: Application, saved: SavedStateHandle) : AndroidViewModel(app) {
    private val preferences = app.flightPreferences
    private val recent = MutableStateFlow(recentCalculators(preferences.getString(RECENT, "").orEmpty().split(',')))
    val recents = recent.asStateFlow()
    private val current = saved.getMutableStateFlow<String?>("calculator", null)
    val selected = current.asStateFlow()
    private val query = saved.getMutableStateFlow<String?>("query", null)
    val search = query.asStateFlow()
    private val draft = saved.getMutableStateFlow("work", E6bWork(conversion = preferredUnits()))
    val work = draft.asStateFlow()
    private val previous = MutableStateFlow<E6bWork?>(null)
    val undo = previous.asStateFlow()

    fun open(entry: E6bEntry) {
        previous.value = null
        current.value = entry.key
        if (entry is E6bCalculator) {
            recent.value = recentCalculators(listOf(entry.key) + recent.value.map { it.key })
            preferences.edit { putString(RECENT, recent.value.joinToString(",") { it.key }) }
        }
    }

    fun searchFor(text: String?) {
        previous.value = null
        query.value = text
    }

    fun closeTool() {
        previous.value = null
        current.value = null
    }

    fun enter(calculator: E6bCalculator, index: Int, text: String) {
        // A tablet can show an initial calculator without an explicit selection.
        // Keep it open on rotation once the pilot starts editing it.
        if (current.value == null) open(calculator)
        previous.value = null
        draft.value = draft.value.enter(calculator, index, text)
    }

    fun usePercent(enabled: Boolean) {
        if (current.value == null) open(E6bMenus.climbRate)
        previous.value = null
        draft.value = draft.value.usePercent(enabled)
    }

    fun convert(conversion: Conversion) {
        previous.value = null
        update(draft.value.copy(conversion = conversion))
    }

    fun reset(entry: E6bEntry) {
        previous.value = draft.value
        update(draft.value.reset(entry))
    }

    fun finishUndo(restore: Boolean) {
        if (restore) previous.value?.let(::update)
        previous.value = null
    }

    private fun update(next: E6bWork) {
        val old = draft.value.conversion
        val new = next.conversion
        draft.value = next
        if (old.category != new.category || old.pair != new.pair) {
            preferences.edit {
                putString(CATEGORY, new.category)
                putString(UNITS + new.category, "${new.from.symbol},${new.to.symbol}")
            }
        }
    }

    private fun preferredUnits(): Conversion {
        val category = preferences.getString(CATEGORY, null)?.takeIf { it in measureUnits } ?: "Speed"
        val selections = measureUnits.mapValues { [name, units] ->
            val symbols = preferences.getString(UNITS + name, null)?.split(',')
            fun index(position: Int) = units.indexOfFirst { it.symbol == symbols?.getOrNull(position) }
                .takeIf { it >= 0 } ?: position
            UnitPair(index(0), index(1))
        }
        return Conversion(category, selections)
    }
}
