/*
 * FlightIntel for Pilots
 *
 * Copyright 2023-2026 Nadeem Hasan <nhasan@nadmm.com>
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

package com.nadmm.airports.datis

import androidx.annotation.Keep
import com.nadmm.airports.utils.DataUtils
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.time.Instant
import java.time.format.DateTimeParseException

internal enum class DatisType(val id: String) { Combined("C"), Arrival("A"), Departure("D") }

@Keep
internal data class Datis(
    val type: DatisType,
    val code: String,
    val issued: Instant?,
    val text: String,
) {
    val phonetic = DataUtils.getPhoneticAlphabet(code).uppercase()
    val decodedText = DatisPlainLanguage.decode(text)
}

internal object DatisParser {
    private val json = Json { ignoreUnknownKeys = true }

    @Serializable
    private class Report(
        val icaolocation: String,
        val atistype: String,
        val atiscode: String? = null,
        val issuedtimestamp: String? = null,
        val atisbody: String,
    )

    fun parse(location: String, jsonText: String): List<Datis> {
        val reports = json.decodeFromString<List<Report>>(jsonText)
        return reports.map { report ->
            require(report.icaolocation == location)
            val type = DatisType.entries.first { it.id == report.atistype }
            val issued = try {
                report.issuedtimestamp?.let(Instant::parse)
            } catch (_: DateTimeParseException) {
                null
            }
            // Strip the feed's leading dash without losing numbers, punctuation or line breaks.
            val text = report.atisbody.trim().removePrefix("- ").trimStart()
            require(text.isNotBlank() && text != "-")
            Datis(type, report.atiscode.orEmpty().trim().uppercase(), issued, text)
        }.sortedBy { it.type }
    }
}
