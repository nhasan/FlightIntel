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

/**
 * A unit of measurement, converted through its category's base unit:
 * [toBase] turns a value in this unit into the base unit, and [fromBase]
 * turns it back. A [signed] unit can measure below zero.
 */
class MeasureUnit(
    val symbol: String,
    val signed: Boolean = false,
    private val toBase: (Double) -> Double,
    private val fromBase: (Double) -> Double,
) {
    fun convert(value: Double, to: MeasureUnit) = to.fromBase(toBase(value))

    override fun toString() = symbol
}

/** A unit that is [factor] of its category's base unit */
private fun scaled(symbol: String, factor: Double, signed: Boolean = false) =
    MeasureUnit(symbol, signed, { it * factor }, { it / factor })

/** The units the converter offers, by category; see http://en.wikipedia.org/wiki/Conversion_of_units */
val measureUnits: Map<String, List<MeasureUnit>> = sortedMapOf(
    // Via meters
    "Length" to listOf(
        scaled("mi", 1609.344),
        scaled("nm", 1852.0),
        scaled("yd", 0.9144),
        scaled("ft", 0.3048),
        scaled("in", 0.0254),
        scaled("km", 1000.0),
        scaled("cm", 0.01),
        scaled("mm", 0.001),
        scaled("m", 1.0),
    ),
    // Via grams
    "Mass" to listOf(
        scaled("lb", 453.59237),
        scaled("oz", 28.349523),
        scaled("kg", 1000.0),
        scaled("g", 1.0),
    ),
    // Via millibars
    "Pressure" to listOf(
        scaled("inHg", 33.863753),
        scaled("hPa", 1.0),
        scaled("mbar", 1.0),
    ),
    // Via meters per second
    "Speed" to listOf(
        scaled("knot", 0.514444),
        scaled("mi/h", 0.44704),
        scaled("km/h", 0.277778),
        scaled("ft/s", 0.3048),
        scaled("m/s", 1.0),
    ),
    // Via kelvins
    "Temperature" to listOf(
        MeasureUnit("°C", signed = true, { it + 273.15 }, { it - 273.15 }),
        MeasureUnit("°F", signed = true, { (it + 459.67) * 5.0 / 9.0 }, { it * 9 / 5 - 459.67 }),
        scaled("°Ra", 5.0 / 9.0, signed = true),
        scaled("K", 1.0, signed = true),
    ),
    // Via liters
    "Volume" to listOf(
        scaled("gal", 3.785411784),
        scaled("L", 1.0),
        scaled("qt", 0.946353),
        scaled("fl oz", 0.0295735296),
        scaled("mL", 0.001),
    ),
)
