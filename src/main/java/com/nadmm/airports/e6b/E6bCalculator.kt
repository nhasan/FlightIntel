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
import java.text.DecimalFormatSymbols
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

/** Something in the E6B's menus: a menu of more entries, or a screen to work out something */
sealed class E6bEntry(
    val key: String,
    val title: String,
    val keywords: String = "",
    @param:DrawableRes val icon: Int? = null,
)

/** A menu of [entries] */
class E6bMenu(
    key: String,
    title: String,
    @DrawableRes icon: Int? = null,
    val entries: List<E6bEntry>,
) : E6bEntry(key, title, icon = icon)

/** The screen that converts between units of measurement */
class E6bUnitConverter(
    key: String,
    title: String,
    keywords: String = "",
    @DrawableRes icon: Int? = null,
) : E6bEntry(key, title, keywords, icon)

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
    override fun parse(text: String) = parseNumber(text, keys)

    fun error(text: String, value: Double?): String? = when {
        value == null -> numberError(text, keys)
        abs(value) > Int.MAX_VALUE -> "Number is too large"
        else -> check(value)
    }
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
    keywords: String = "",
    val inputs: List<E6bInput>,
    val outputs: List<E6bOutput>,
    val note: String? = null,
    private val solve: (DoubleArray) -> E6bAnswer,
) : E6bEntry(key, title, keywords) {

    val defaults = inputs.map { (it as? NumberInput)?.initial.orEmpty() }

    /** A message describes a problem with the complete calculation. Field errors stay local. */
    class State(val errors: List<String?>, val values: List<String>, val message: String?)

    fun evaluate(texts: List<String>): State {
        val values = inputs.mapIndexed { i, input -> input.parse(texts[i]) }
        val errors = inputs.mapIndexed { i, input ->
            (input as? NumberInput)?.error(texts[i], values[i])
        }
        val empty = List(outputs.size) { "" }
        if (values.any { it == null } || errors.any { it != null }) return State(errors, empty, null)
        val answer = solve(DoubleArray(values.size) { values[it]!! })
        if (answer.values.any { it.isEmpty() }) {
            return State(errors, empty, answer.message ?: "Result out of range. Check the inputs.")
        }
        return State(errors, answer.values, answer.message)
    }
}

// Keyboard flags are hints. Validate pasted text, including signs and fractional
// parts, before it can reach trigonometry, rounding or a division.
internal fun parseNumber(text: String, keys: NumberKeys): Double? {
    if (text.isBlank()) return null
    val trimmed = text.trim().replace('−', '-')
    val normalized = if (keys.decimal) trimmed.replace(DecimalFormatSymbols.getInstance().decimalSeparator, '.')
        else trimmed
    val signed = keys.signed && (normalized.startsWith('-') || normalized.startsWith('+'))
    for (i in (if (signed) 1 else 0) until normalized.length) {
        val c = normalized[i]
        if (!c.isDigit() && !(keys.decimal && c == '.')) return null
    }
    return normalized.toDoubleOrNull()?.takeIf { it.isFinite() }
}

internal fun numberError(text: String, keys: NumberKeys): String? = when {
    text.isBlank() -> null
    keys.signed && text in listOf("-", "−", "+") -> null
    keys.decimal && (text == "." || text == DecimalFormatSymbols.getInstance().decimalSeparator.toString()) -> null
    !keys.signed && text.trimStart().let { it.startsWith('-') || it.startsWith('−') } -> "Enter zero or more"
    !keys.decimal -> "Enter a whole number"
    else -> "Enter a valid number"
}

/** [value] to the nearest whole number, or nothing when there is no such number */
internal fun whole(value: Double) =
    if (abs(value) <= Int.MAX_VALUE) value.roundToInt().toString() else ""

/** [value] with [places] decimal places, or nothing when it is not a number */
internal fun decimal(value: Double, places: Int = 1) =
    if (value.isFinite()) String.format(Locale.US, "%.${places}f", value) else ""

/** Round before wrapping so 359.8° and 0.2° both read 360°. */
internal fun direction(radians: Double): String {
    if (!radians.isFinite()) return ""
    val degrees = Math.toDegrees(radians).roundToInt().mod(360)
    return if (degrees == 0) "360" else degrees.toString()
}

/** The shortest signed angle, including a heading and course on opposite sides of north. */
internal fun directionOffset(radians: Double) =
    whole(Math.IEEEremainder(Math.toDegrees(radians), 360.0))
