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

import java.util.Locale

internal data class PirepLayer(val label: String?, val description: String, val height: String?)

private val terms = mapOf(
    "ISOL" to "isolated", "OCNL" to "occasional", "INT" to "intermittent", "CONT" to "continuous",
    "SMTH" to "smooth", "TRC" to "trace", "LGT" to "light", "MOD" to "moderate", "HVY" to "heavy",
    "SEV" to "severe", "EXTM" to "extreme", "NEG" to "none", "NEGclr" to "none (clear sky)",
    "CHOP" to "chop", "CAT" to "clear-air turbulence", "MWAVE" to "mountain wave", "LLWS" to "low-level",
    "RIME" to "rime", "CLEAR" to "clear", "MIXED" to "mixed",
)

private val rawLayer = Regex("""/(TB|IC|SK)\s+([^/]+)""")

private fun description(frequency: String, intensity: String, type: String): String {
    val strength = intensity.split('-').joinToString(" to ") { terms[it] ?: it }
    return listOf(terms[frequency] ?: frequency, strength, terms[type] ?: type)
        .filter(String::isNotBlank).joinToString(" ").replaceFirstChar(Char::uppercase)
}

private fun sky(cover: String) = when (cover) {
    "SKM" -> ""
    "CLR", "SKC" -> "Clear"
    "CAVOK" -> "Ceiling and visibility OK"
    "FEW" -> "Few clouds"
    "SCT" -> "Scattered clouds"
    "BKN" -> "Broken clouds"
    "OVC" -> "Overcast"
    "OVX" -> "Sky obscured"
    else -> cover
}

private fun layerHeight(base: Int?, top: Int?, clouds: Boolean): String? {
    val lower = base?.takeUnless { it == Int.MAX_VALUE }
    val upper = top?.takeUnless { it == Int.MAX_VALUE }
    return when {
        lower != null && upper == lower -> "%,d ft MSL".format(Locale.US, lower)
        lower == 0 && upper != null -> "Surface to %,d ft MSL".format(Locale.US, upper)
        lower != null && upper != null -> "%,d–%,d ft MSL".format(Locale.US, lower, upper)
        lower != null -> "Base %,d ft MSL".format(Locale.US, lower)
        upper != null -> (if (clouds) "Tops %,d ft MSL" else "Top %,d ft MSL").format(Locale.US, upper)
        else -> null
    }
}

internal fun PirepEntry.layers() = buildList {
    val labels = mutableSetOf<String>()
    fun layer(label: String, description: String, base: Int?, top: Int?) {
        val height = layerHeight(base, top, clouds = label == "Sky")
        if (description.isBlank() && height == null) return
        add(PirepLayer(label.takeIf(labels::add), description, height))
    }
    // A nonstandard group may be present only in the original. Keep its wording visible.
    val originals = rawLayer.findAll(rawText.substringBefore("/RM")).toList()
    fun fallback(code: String, label: String) {
        if (label in labels) return
        for (group in originals) {
            val [field, text] = group.destructured
            if (field == code) layer(label, text.trim(), null, null)
        }
    }
    // Keep the source order within each group and keep each height attached to its own reading.
    for (condition in turbulenceConditions.sortedBy { it.type == "LLWS" }) {
        val label = if (condition.type == "LLWS") "Wind shear" else "Turbulence"
        layer(
            label, description(condition.frequency, condition.intensity, condition.type),
            condition.baseFeetMSL, condition.topFeetMSL,
        )
    }
    if ("Wind shear" !in labels) fallback("TB", "Turbulence")
    for (condition in icingConditions) {
        layer("Icing", description("", condition.intensity, condition.type), condition.baseFeetMSL, condition.topFeetMSL)
    }
    fallback("IC", "Icing")
    for (condition in skyConditions) {
        layer("Sky", sky(condition.skyCover), condition.baseFeetMSL, condition.topFeetMSL)
    }
    fallback("SK", "Sky")
}
