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
package com.nadmm.airports.wx.taf

import com.nadmm.airports.wx.SkyCondition
import com.nadmm.airports.wx.WxSymbol
import org.xml.sax.Attributes
import org.xml.sax.helpers.DefaultHandler
import java.io.File
import java.time.Instant
import java.time.format.DateTimeParseException
import javax.xml.parsers.SAXParserFactory

class TafParser {

    fun parse(xmlFile: File, stationId: String? = null): Taf {
        val handler = TafHandler()
        SAXParserFactory.newInstance().newSAXParser().parse(xmlFile, handler)
        return handler.reports.filter { stationId == null || it.stationId == stationId }
            .maxByOrNull { it.issueTime }?.apply { fetchTime = xmlFile.lastModified() } ?: Taf()
    }

    private class TafHandler : DefaultHandler() {
        val reports = mutableListOf<Taf>()
        private var taf = Taf()
        private var forecast: Forecast? = null
        private var temperature: Temperature? = null
        private val sb = StringBuilder()

        override fun characters(ch: CharArray, start: Int, length: Int) {
            sb.append(ch, start, length)
        }

        override fun startElement(
            uri: String, localName: String, qName: String,
            attributes: Attributes
        ) {
            sb.setLength(0)

            when (qName.lowercase()) {
                "taf" -> taf = Taf()
                "forecast" -> forecast = Forecast()
                "temperature" -> temperature = Temperature()
                "sky_condition" -> {
                    val name = attributes.getValue("sky_cover") ?: return
                    val cloudBase = attributes.getValue("cloud_base_ft_agl")?.toIntOrNull() ?: 0
                    val skyCondition = SkyCondition.of(name, cloudBase, attributes.getValue("cloud_type"))
                    forecast?.skyConditions?.add(skyCondition)
                }
                "turbulence_condition" -> {
                    val turbulence = TurbulenceCondition().apply {
                        intensity = attributes.getValue("turbulence_intensity").measurement()
                        minAltitudeFeetAGL = attributes.getValue("turbulence_min_alt_ft_agl").measurement()
                        maxAltitudeFeetAGL = attributes.getValue("turbulence_max_alt_ft_agl").measurement()
                    }
                    forecast?.turbulenceConditions?.add(turbulence)
                }
                "icing_condition" -> {
                    val icing = IcingCondition().apply {
                        intensity = attributes.getValue("icing_intensity").measurement()
                        minAltitudeFeetAGL = attributes.getValue("icing_min_alt_ft_agl").measurement()
                        maxAltitudeFeetAGL = attributes.getValue("icing_max_alt_ft_agl").measurement()
                    }
                    forecast?.icingConditions?.add(icing)
                }
            }
        }

        override fun endElement(uri: String, localName: String, qName: String) {
            val text = sb.trim().toString()

            when (qName.lowercase()) {
                "raw_text" -> taf.rawText = text
                "station_id" -> taf.stationId = text
                "issue_time" -> taf.issueTime = safeParseTime(text)
                "bulletin_time" -> taf.bulletinTime = safeParseTime(text)
                "valid_time_from" -> taf.validTimeFrom = safeParseTime(text)
                "valid_time_to" -> taf.validTimeTo = safeParseTime(text)
                "elevation_m" -> taf.stationElevationMeters = text.toFloatOrNull() ?: Float.MAX_VALUE
                "remarks" -> taf.remarks = text
                "forecast" -> {
                    // The timeline needs the entire forecast, including earlier prevailing conditions.
                    forecast?.let(taf.forecasts::add)
                    forecast = null
                }
                "temperature" -> {
                    temperature?.let { forecast?.temperatures?.add(it) }
                    temperature = null
                }
                "wx_string" -> forecast?.let { WxSymbol.parseWxSymbols(it.wxList, text) }
                "fcst_time_from" -> forecast?.timeFrom = safeParseTime(text)
                "fcst_time_to" -> forecast?.timeTo = safeParseTime(text)
                "time_becoming" -> forecast?.timeBecoming = safeParseTime(text)
                "change_indicator" -> forecast?.changeIndicator = text
                "probability" -> forecast?.probability = text.measurement()
                "wind_dir_degrees" -> forecast?.windDirDegrees = if (text == "VRB") 0 else text.measurement()
                "wind_speed_kt" -> forecast?.windSpeedKnots = text.measurement()
                "wind_gust_kt" -> forecast?.windGustKnots = text.measurement()
                "wind_shear_dir_degrees" -> forecast?.windShearDirDegrees = text.measurement()
                "wind_shear_speed_kt" -> forecast?.windShearSpeedKnots = text.measurement()
                "wind_shear_hgt_ft_agl" -> forecast?.windShearHeightFeetAGL = text.measurement()
                "visibility_statute_mi" -> forecast?.visibilitySM =
                    if (text == "6+") 6.1f else text.toFloatOrNull() ?: Float.MAX_VALUE
                "altim_in_hg" -> forecast?.altimeterHg = text.toFloatOrNull() ?: Float.MAX_VALUE
                "vert_vis_ft" -> forecast?.vertVisibilityFeet = text.measurement()
                "valid_time" -> temperature?.validTime = safeParseTime(text)
                "sfc_temp_c" -> temperature?.surfaceTempCentigrade = text.toFloatOrNull() ?: Float.MAX_VALUE
                "taf" -> {
                    taf.isValid = true
                    reports.add(taf)
                }
            }
        }

        private fun String?.measurement() = this?.toIntOrNull()?.takeIf { it >= 0 } ?: Int.MAX_VALUE

        private fun safeParseTime(timeStr: String): Long = try {
            Instant.parse(timeStr).toEpochMilli()
        } catch (_: DateTimeParseException) {
            0L
        }
    }
}
