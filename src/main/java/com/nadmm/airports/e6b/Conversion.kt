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

import android.os.Parcelable
import com.nadmm.airports.ui.NumberKeys
import java.math.BigDecimal
import java.math.MathContext
import java.text.DecimalFormatSymbols
import kotlinx.parcelize.Parcelize

@Parcelize
internal data class UnitPair(val from: Int = 0, val to: Int = 1) : Parcelable

/**
 * Keep the original measurement while swapping, so a displayed, rounded result never
 * becomes the input for the next calculation. Only editing From changes that reference.
 */
@Parcelize
internal data class Conversion(
    val category: String = "Speed",
    val selections: Map<String, UnitPair> = emptyMap(),
    private val amount: String = "",
    private val originalUnit: Int? = null,
) : Parcelable {
    val units get() = measureUnits.getValue(category)
    val pair get() = selections[category] ?: UnitPair()
    val from get() = units[pair.from]
    val to get() = units[pair.to]
    val keys get() = if (from.signed) NumberKeys.SignedDecimal else NumberKeys.Decimal

    private fun value(unit: MeasureUnit): Double? {
        val source = originalUnit?.let { units[it] } ?: from
        return parseNumber(amount, keys)?.let { source.convert(it, unit) }?.takeIf { it.isFinite() }
    }

    val input: String get() = if (originalUnit == null || originalUnit == pair.from) amount
        else value(from)?.let(::formatConversion).orEmpty()
    val result: String get() = value(to)?.let { if (from === to) input else formatConversion(it) }.orEmpty()
    val error: String? get() = when {
        value(from) == null -> numberError(amount, keys)
        value(to) == null -> "Result out of range"
        else -> null
    }

    fun enter(text: String) = copy(amount = text, originalUnit = null)

    fun select(category: String) = if (this.category == category) this
        else copy(category = category, amount = "", originalUnit = null)

    fun selectFrom(index: Int): Conversion {
        if (index == pair.from) return this
        return enter(input).withPair(pair.copy(from = index))
    }

    fun selectTo(index: Int) = withPair(pair.copy(to = index))

    fun swap(): Conversion {
        if (from === to || (amount.isNotBlank() && value(to) == null)) return this
        return withPair(UnitPair(pair.to, pair.from)).copy(originalUnit = originalUnit ?: pair.from)
    }

    fun reset() = enter("").withPair(UnitPair())

    private fun withPair(pair: UnitPair) = copy(selections = selections + (category to pair))
}

/** Use significant digits so a small nonzero conversion never displays as zero. */
private fun formatConversion(value: Double): String =
    BigDecimal.valueOf(value).round(MathContext(6)).stripTrailingZeros().toPlainString()
        .replace('.', DecimalFormatSymbols.getInstance().decimalSeparator)
