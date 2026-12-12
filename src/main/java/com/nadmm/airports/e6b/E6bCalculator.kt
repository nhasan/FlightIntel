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

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import com.nadmm.airports.ui.NumberKeys
import java.util.Locale
import kotlin.math.roundToInt

/** Something in the E6B's menus: a menu of more entries, or a screen to work out something */
sealed class E6bEntry(
    val key: String,
    val title: String,
    val summary: String,
    @param:DrawableRes val icon: Int? = null,
)

/** A menu of [entries] */
class E6bMenu(
    key: String,
    title: String,
    summary: String,
    @DrawableRes icon: Int? = null,
    val entries: List<E6bEntry>,
) : E6bEntry(key, title, summary, icon)

/** The screen that converts between units of measurement */
class E6bUnitConverter(
    key: String,
    title: String,
    summary: String,
    @DrawableRes icon: Int? = null,
) : E6bEntry(key, title, summary, icon)

/** A value the pilot gives a calculator, with [label] above its field */
sealed class E6bInput(@param:StringRes val label: Int) {
    /** The value [text] stands for, or null while it stands for none */
    abstract fun parse(text: String): Double?
}

/**
 * A number, in [unit], typed with [keys]. It starts as [initial]. [check]
 * says why a value is out of range, or null when it is in range.
 */
class NumberInput(
    @StringRes label: Int,
    @param:StringRes val unit: Int?,
    val keys: NumberKeys,
    val initial: String = "",
    val check: (Double) -> String? = { null },
) : E6bInput(label) {
    override fun parse(text: String) = text.toDoubleOrNull()
}

/** One of [choices], each named and standing for a value */
class ChoiceInput(@StringRes label: Int, val choices: List<Pair<String, Double>>) : E6bInput(label) {
    override fun parse(text: String) = choices.firstOrNull { it.first == text }?.second
}

/** A computed value, in [unit], with [label] above its field, or nothing above it when null */
class E6bOutput(@param:StringRes val label: Int?, @param:StringRes val unit: Int?)

/** A calculator's results, one for each output, and a message about them */
class E6bAnswer(val values: List<String>, val message: String? = null)

/**
 * A screen that works out its [outputs] from its [inputs] with [solve],
 * as soon as every input has a value in range. [note] tells more about it.
 */
class E6bCalculator(
    key: String,
    title: String,
    summary: String,
    val inputs: List<E6bInput>,
    val outputs: List<E6bOutput>,
    val note: String? = null,
    val solve: (DoubleArray) -> E6bAnswer,
) : E6bEntry(key, title, summary) {

    /** What the screen shows for [texts], the text in each input's field */
    class State(val errors: List<String?>, val values: List<String>, val message: String?)

    fun evaluate(texts: List<String>): State {
        val values = inputs.mapIndexed { i, input -> input.parse(texts[i]) }
        val errors = inputs.mapIndexed { i, input ->
            values[i]?.let { (input as? NumberInput)?.check(it) }
        }
        val answer = if (values.all { it != null } && errors.all { it == null }) {
            solve(DoubleArray(values.size) { values[it]!! })
        } else null
        return State(
            errors = errors,
            values = answer?.values ?: List(outputs.size) { "" },
            message = answer?.message ?: note,
        )
    }
}

/** [value] to the nearest whole number, or nothing when there is no such number */
internal fun whole(value: Double) = if (value.isFinite()) value.roundToInt().toString() else ""

/** [value] with [places] decimal places, or nothing when it is not a number */
internal fun decimal(value: Double, places: Int = 1) =
    if (value.isFinite()) String.format(Locale.US, "%.${places}f", value) else ""

/** A direction in [radians], in whole degrees, as a compass reads it */
internal fun direction(radians: Double) = whole(Math.toDegrees(normalizeDirection(radians)))

/** The angle from one direction to another, [radians], in whole degrees */
internal fun directionOffset(radians: Double) =
    whole(Math.toDegrees(normalizeDirection(radians - 2 * Math.PI)))

private fun normalizeDirection(radians: Double) = when {
    radians <= 0 -> radians + 2 * Math.PI
    radians > 2 * Math.PI -> radians - 2 * Math.PI
    else -> radians
}
