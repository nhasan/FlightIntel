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

package com.nadmm.airports.wx.pirep

/** Reported phenomena only. The source's UA/UUA designation remains independent. */
internal enum class PirepHazard(val label: String) {
    TURBULENCE("Turbulence"),
    WIND_SHEAR("Wind shear"),
    ICING("Icing"),
    MOUNTAIN_WAVE("Mountain wave"),
    THUNDERSTORM("Thunderstorm"),
    HAIL("Hail"),
    MICROBURST("Microburst"),
    TORNADO("Tornado"),
    FUNNEL_CLOUD("Funnel cloud"),
    WATERSPOUT("Waterspout"),
    VOLCANIC_ASH("Volcanic ash"),
    FREEZING_RAIN("Freezing rain"),
    FREEZING_DRIZZLE("Freezing drizzle"),
    FREEZING_FOG("Freezing fog"),
    FOG("Fog"),
    SMOKE("Smoke"),
    BLOWING_SNOW("Blowing snow"),
    DUST_STORM("Dust storm"),
    SANDSTORM("Sandstorm"),
    SQUALL("Squall"),
}

private val intensity = Regex("""\b(?:TRC|TRACE|LGT|LIGHT|MOD|MDT|MODERATE|HVY|HEAVY|SEV|SVR|SEVERE|EXTM|EXTRM|EXTREME)\b""")
private val negative = Regex("""\b(?:NEG(?:CLR|ATIVE)?|NO|NONE|NIL|NOT|WITHOUT|UNK(?:N|NOWN)?|UNABLE|POSS(?:IBL[YE])?|FCST|FORECAST)\b""")
private val group = Regex("""/(TB|IC|WX)\s+([^/]+)""")
private val clause = Regex("""[.,;/]|\bBUT\b""")
private val shear = Regex("""\b(?:LLWS|WIND\s*SHEAR)\b""")
private val wave = Regex("""\b(?:(?:MTN|MOUNTAIN)\s+WAVES?|MWAVE)\b""")
private val turbulence = Regex("""\b(?:TURB(?:ULENCE)?|CHOP)\b""")
private val icing = Regex("""\b(?:ICG|ICING|(?:RIME|MIXED|CLEAR)\s+ICE)\b""")
private val thunderstorm = Regex("""\b(?:TS|TSTM|THUNDERSTORM)S?\b""")
private val hail = Regex("""\bHAIL\b""")

internal fun PirepEntry.hazards(): List<PirepHazard> {
    val found = mutableSetOf<PirepHazard>()
    for (layer in turbulenceConditions) {
        val strength = layer.intensity.uppercase()
        if (negative.containsMatchIn(strength) || strength in listOf("SMTH", "SMOOTH")) continue
        when (layer.type.uppercase()) {
            "LLWS" -> found += PirepHazard.WIND_SHEAR
            "MWAVE" -> found += PirepHazard.MOUNTAIN_WAVE
            "CAT", "CHOP" -> found += PirepHazard.TURBULENCE
            else -> if (intensity.containsMatchIn(strength)) found += PirepHazard.TURBULENCE
        }
    }
    for (layer in icingConditions) {
        val strength = layer.intensity.uppercase()
        if (negative.containsMatchIn(strength)) continue
        if (intensity.containsMatchIn(strength) || layer.type.uppercase() in listOf("RIME", "MIXED", "CLEAR")) {
            found += PirepHazard.ICING
        }
    }
    for (weather in wxList) found.weather(weather.symbol)

    // The feed can omit a nonstandard /TB or /IC group, or put LLWS only in /RM even
    // when a separate turbulence layer was decoded. Never scan identifiers or aircraft codes.
    val text = rawText.uppercase()
    for (match in group.findAll(text.substringBefore("/RM"))) {
        val [field, value] = match.destructured
        if (negative.containsMatchIn(value)) continue
        when (field) {
            "TB" -> {
                val hasShear = shear.containsMatchIn(value)
                val hasWave = wave.containsMatchIn(value)
                if (hasShear) found += PirepHazard.WIND_SHEAR
                if (hasWave) found += PirepHazard.MOUNTAIN_WAVE
                val strengthOnly = turbulenceConditions.isEmpty() && !hasShear && !hasWave && intensity.containsMatchIn(value)
                if (turbulence.containsMatchIn(value) || value.trim() == "CAT" || strengthOnly) {
                    found += PirepHazard.TURBULENCE
                }
            }
            "IC" -> if (icingConditions.isEmpty() && (intensity.containsMatchIn(value) || icing.containsMatchIn(value))) {
                found += PirepHazard.ICING
            }
            "WX" -> if (wxList.isEmpty()) value.split(' ').forEach { found.weather(it) }
        }
    }
    for (remark in text.substringAfter("/RM", "").split(clause)) {
        if (remark.isBlank() || negative.containsMatchIn(remark)) continue
        if (shear.containsMatchIn(remark)) found += PirepHazard.WIND_SHEAR
        if (wave.containsMatchIn(remark)) found += PirepHazard.MOUNTAIN_WAVE
        if (turbulence.containsMatchIn(remark)) found += PirepHazard.TURBULENCE
        if (icing.containsMatchIn(remark)) found += PirepHazard.ICING
        if (thunderstorm.containsMatchIn(remark)) found += PirepHazard.THUNDERSTORM
        if (hail.containsMatchIn(remark)) found += PirepHazard.HAIL
        if ("MICROBURST" in remark) found += PirepHazard.MICROBURST
        if ("TORNADO" in remark) found += PirepHazard.TORNADO
        if ("WATERSPOUT" in remark) found += PirepHazard.WATERSPOUT
        if ("VOLCANIC ASH" in remark) found += PirepHazard.VOLCANIC_ASH
    }
    return found.sorted()
}

private fun MutableSet<PirepHazard>.weather(symbol: String) {
    val code = symbol.trimStart('+', '-')
    when (code) {
        "TS", "TSRA", "TSSN", "TSPL", "TSGS", "TSGR" -> add(PirepHazard.THUNDERSTORM)
        "FZRA" -> add(PirepHazard.FREEZING_RAIN)
        "FZDZ" -> add(PirepHazard.FREEZING_DRIZZLE)
        "FZFG" -> add(PirepHazard.FREEZING_FOG)
        "FG", "BCFG", "PRFG", "MIFG" -> add(PirepHazard.FOG)
        "FU" -> add(PirepHazard.SMOKE)
        "BLSN" -> add(PirepHazard.BLOWING_SNOW)
        "VA" -> add(PirepHazard.VOLCANIC_ASH)
        "DS" -> add(PirepHazard.DUST_STORM)
        "SS" -> add(PirepHazard.SANDSTORM)
        "SQ" -> add(PirepHazard.SQUALL)
        "FC" -> add(if (symbol == "+FC") PirepHazard.TORNADO else PirepHazard.FUNNEL_CLOUD)
    }
    if (code in listOf("GR", "GS", "SHGR", "SHGS", "TSGR", "TSGS")) add(PirepHazard.HAIL)
}
