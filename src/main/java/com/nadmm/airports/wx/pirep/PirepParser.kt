/*
 * FlightIntel for Pilots
 *
 * Copyright 2012-2025 Nadeem Hasan <nhasan@nadmm.com>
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

import com.nadmm.airports.wx.WxSymbol
import org.xml.sax.Attributes
import org.xml.sax.SAXException
import org.xml.sax.helpers.DefaultHandler
import java.io.File
import java.time.OffsetDateTime
import java.time.format.DateTimeParseException
import javax.xml.parsers.SAXParserFactory

internal object PirepParser {
    fun parse(xml: File): List<PirepEntry> {
        val handler = Handler()
        SAXParserFactory.newInstance().newSAXParser().parse(xml, handler)
        // A truncated, unrelated or error response must never clear a saved list.
        require(handler.expected == handler.entries.size)
        return handler.entries
    }

    private class Handler : DefaultHandler() {
        val entries = mutableListOf<PirepEntry>()
        var expected: Int? = null
        private var depth = 0
        private var inData = false
        private var entry: PirepEntry? = null
        private val content = StringBuilder()

        override fun resolveEntity(publicId: String?, systemId: String?): Nothing =
            throw SAXException("Unexpected external entity")

        override fun characters(ch: CharArray, start: Int, length: Int) {
            content.append(ch, start, length)
        }

        override fun startElement(uri: String, localName: String, qName: String, attributes: Attributes) {
            content.setLength(0)
            depth++
            if (depth == 1) require(qName.equals("response", ignoreCase = true))
            fun value(name: String) = attributes.getValue(name).orEmpty().trim()
            fun height(name: String) = value(name).toIntOrNull()
            when (qName.lowercase()) {
                "error" -> throw SAXException("Aircraft report request failed")
                "data_source" -> require(value("name").equals("aircraftreport", ignoreCase = true))
                "data" -> {
                    require(depth == 2 && expected == null)
                    inData = true
                    expected = value("num_results").toInt()
                }
                "aircraftreport" -> {
                    require(inData && depth == 3 && entry == null)
                    entry = PirepEntry()
                }
                "sky_condition" -> entry?.skyConditions?.add(PirepSkyCondition(
                    value("sky_cover"), height("cloud_base_ft_msl"), height("cloud_top_ft_msl"),
                ))
                "turbulence_condition" -> entry?.turbulenceConditions?.add(PirepTurbulenceCondition(
                    value("turbulence_type"), value("turbulence_intensity"), value("turbulence_freq"),
                    height("turbulence_base_ft_msl"), height("turbulence_top_ft_msl"),
                ))
                "icing_condition" -> entry?.icingConditions?.add(PirepIcingCondition(
                    value("icing_type"), value("icing_intensity"), height("icing_base_ft_msl"), height("icing_top_ft_msl"),
                ))
            }
        }

        override fun endElement(uri: String, localName: String, qName: String) {
            depth--
            if (qName.equals("data", ignoreCase = true)) inData = false
            if (qName.equals("errors", ignoreCase = true)) require(content.isBlank())
            val report = entry ?: return
            val text = content.toString().trim()
            fun flag(value: PirepFlags) {
                if (text.equals("true", ignoreCase = true)) report.flags += value
            }
            when (qName.lowercase()) {
                "raw_text" -> report.rawText = content.toString()
                "report_type" -> report.reportType = text
                "observation_time" -> report.observationTime = try {
                    OffsetDateTime.parse(text).toInstant().toEpochMilli()
                } catch (_: DateTimeParseException) {
                    null
                }
                "wx_string" -> WxSymbol.parseWxSymbols(report.wxList, text)
                "aircraft_ref" -> report.aircraftRef = text
                "latitude" -> report.latitude = text.toDoubleOrNull()?.takeIf { it in -90.0..90.0 }
                "longitude" -> report.longitude = text.toDoubleOrNull()?.takeIf { it in -180.0..180.0 }
                "altitude_ft_msl" -> report.altitudeFeetMsl = text.toIntOrNull()
                "visibility_statute_mi" -> report.visibilitySM = text.toIntOrNull()
                "temp_c" -> report.tempCelsius = text.toFloatOrNull()?.takeIf(Float::isFinite)
                "wind_dir_degrees" -> report.windDirDegrees = text.toIntOrNull()
                "wind_speed_kt" -> report.windSpeedKnots = text.toIntOrNull()
                "vert_gust_kt" -> report.vertGustKnots = text.toIntOrNull()
                "no_time_stamp" -> flag(PirepFlags.NoTimeStamp)
                "above_ground_level_indicated" -> flag(PirepFlags.AglIndicated)
                "bad_location" -> flag(PirepFlags.BadLocation)
                "no_flt_lvl" -> flag(PirepFlags.NoFlightLevel)
                "flt_lvl_range" -> flag(PirepFlags.FlightLevelRange)
                "aircraftreport" -> {
                    require(report.rawText.isNotBlank())
                    entries += report
                    entry = null
                }
            }
        }
    }
}
