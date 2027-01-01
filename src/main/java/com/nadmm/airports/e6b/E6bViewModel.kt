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
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.snapshotFlow
import androidx.core.content.edit
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.SavedStateHandleSaveableApi
import androidx.lifecycle.viewmodel.compose.saveable
import com.nadmm.airports.settings.flightPreferences
import com.nadmm.airports.ui.SearchFieldState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.launch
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

/** Only user edits replace the original measurement behind a rounded Swap result. */
internal class E6bEditor(initial: E6bWork) {
    private val numbers = mutableStateMapOf<Pair<E6bCalculator, Int>, TextFieldState>()
    val amount = TextFieldState(initial.conversion.input)

    fun field(calculator: E6bCalculator, index: Int, work: E6bWork) = numbers.getOrPut(calculator to index) {
        TextFieldState(work.texts(calculator)[index])
    }

    /** A command can run before the observer sees the last keystroke. Read from the editors at the tap. */
    fun read(saved: E6bWork): E6bWork {
        var work = saved
        for ([key, field] in numbers) {
            val [calculator, index] = key
            val text = field.text.toString()
            if (text != work.texts(calculator)[index]) work = work.enter(calculator, index, text)
        }
        val text = amount.text.toString()
        val conversion = work.conversion
        return if (text == conversion.input) work else work.copy(conversion = conversion.enter(text))
    }

    /** Keep keyboard Undo from reinterpreting values after a reset or a change of units. */
    fun show(tool: E6bEntry, work: E6bWork) {
        when (tool) {
            is E6bCalculator -> work.texts(tool).forEachIndexed { index, text ->
                numbers[tool to index]?.replaceNumber(text)
            }
            is E6bUnitConverter -> amount.replaceNumber(work.conversion.input)
            is E6bMenu -> Unit
        }
    }

    private fun TextFieldState.replaceNumber(value: String) {
        if (text.toString() != value) setTextAndPlaceCursorAtEnd(value)
        undoState.clearHistory()
    }
}

internal class E6bViewModel(app: Application, saved: SavedStateHandle) : AndroidViewModel(app) {
    private val preferences = app.flightPreferences
    private val recent = MutableStateFlow(recentCalculators(preferences.getString(RECENT, "").orEmpty().split(',')))
    val recents = recent.asStateFlow()
    private val current = saved.getMutableStateFlow<String?>("calculator", null)
    val selected = current.asStateFlow()
    @OptIn(SavedStateHandleSaveableApi::class)
    val search = saved.saveable("search", saver = SearchFieldState.saver) {
        SearchFieldState(saved.remove<String>("query")?.let { TextFieldState(it) })
    }
    private val draft = saved.getMutableStateFlow("work", E6bWork(conversion = preferredUnits()))
    val work = draft.asStateFlow()
    private val previous = MutableStateFlow<E6bWork?>(null)
    val undo = previous.asStateFlow()

    val editor = E6bEditor(draft.value)

    init {
        viewModelScope.launch {
            snapshotFlow { search.query }.drop(1).collect { previous.value = null }
        }
        viewModelScope.launch {
            snapshotFlow { editor.read(draft.value) }.collect { edited ->
                if (edited == draft.value) return@collect
                // Pin the initial tablet calculator once the pilot edits it.
                if (current.value == null) open(defaultCalculator)
                previous.value = null
                draft.value = edited
            }
        }
    }

    val defaultCalculator get() = recent.value.firstOrNull() ?: E6bMenus.groups.first().entries.first()

    fun open(entry: E6bEntry) {
        previous.value = null
        current.value = entry.key
        if (entry is E6bCalculator) {
            recent.value = recentCalculators(listOf(entry.key) + recent.value.map { it.key })
            preferences.edit { putString(RECENT, recent.value.joinToString(",") { it.key }) }
        }
    }

    fun closeTool() {
        draft.value = editor.read(draft.value)
        previous.value = null
        current.value = null
    }

    fun enter(calculator: E6bCalculator, index: Int, text: String) {
        if (current.value == null) open(calculator)
        previous.value = null
        draft.value = editor.read(draft.value).enter(calculator, index, text)
    }

    fun usePercent(enabled: Boolean) {
        if (current.value == null) open(E6bMenus.climbRate)
        previous.value = null
        update(E6bMenus.climbRate, editor.read(draft.value).usePercent(enabled))
    }

    fun convert(change: (Conversion) -> Conversion) {
        previous.value = null
        val work = editor.read(draft.value)
        update(E6bMenus.converter, work.copy(conversion = change(work.conversion)))
    }

    fun reset(entry: E6bEntry) {
        val work = editor.read(draft.value)
        previous.value = work
        update(entry, work.reset(entry))
    }

    fun finishUndo(restore: Boolean) {
        val tool = E6bMenus.find(current.value) ?: defaultCalculator
        if (restore && editor.read(draft.value) == draft.value) previous.value?.let { update(tool, it) }
        previous.value = null
    }

    private fun update(tool: E6bEntry, next: E6bWork) {
        val old = draft.value.conversion
        val new = next.conversion
        draft.value = next
        editor.show(tool, next)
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
