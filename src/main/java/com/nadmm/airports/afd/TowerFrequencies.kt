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

package com.nadmm.airports.afd

internal data class AirportChannels(val tower: String?, val ground: String?, val atis: String?)

/** Count distinct primary VHF channels for each service, even when several runways share one. */
internal class TowerFrequencies {
    private val tower = mutableSetOf<String>()
    private val ground = mutableSetOf<String>()
    private val atis = mutableSetOf<String>()

    fun add(use: String, published: String) {
        when (use.trim().substringBefore(' ')) {
            "LCL/P", "LC/P" -> tower.addChannel(published)
            "GND/P" -> ground.addChannel(published)
            "ATIS", "D-ATIS" -> atis.addChannel(published, allowNav = true)
        }
    }

    fun channels() = AirportChannels(tower.value(), ground.value(), atis.value())

    private fun MutableSet<String>.addChannel(published: String, allowNav: Boolean = false) {
        // Some ATIS broadcasts are published on a navigation frequency, e.g. 115.2T.
        val frequency = published.substringBefore(';').trim()
        val number = if (allowNav) frequency.removeSuffix("T") else frequency
        if (!channel.matches(number)) return
        val mhz = number.substringBefore('.')
        val band = if (allowNav) 108..136 else 118..136
        if (mhz.toInt() !in band) return
        add(mhz + "." + number.substringAfter('.', "").padEnd(3, '0'))
    }

    private fun Set<String>.value() = when (size) {
        0 -> null
        1 -> single()
        else -> "Multiple"
    }

    private companion object {
        val channel = Regex("""[0-9]{3}(?:\.[0-9]{1,3})?""")
    }
}
