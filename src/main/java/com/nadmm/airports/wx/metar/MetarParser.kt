/*
 * FlightIntel for Pilots
 *
 * Copyright 2011-2025 Nadeem Hasan <nhasan@nadmm.com>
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
package com.nadmm.airports.wx.metar

import com.nadmm.airports.wx.SkyCondition
import com.nadmm.airports.wx.WxSymbol
import com.nadmm.airports.wx.utils.WxUtils
import com.nadmm.airports.wx.utils.WxUtils.computeFlightCategory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.xml.sax.Attributes
import org.xml.sax.helpers.DefaultHandler
import java.io.File
import java.time.Instant
import java.time.format.DateTimeParseException
import javax.xml.parsers.SAXParserFactory

class MetarParser {

    suspend fun parse(xmlFile: File, stationIds: List<String>): List<Metar> {
        val parsedMetars = mutableMapOf<String, Metar>()
        val handler = MetarHandler(xmlFile, parsedMetars)

        withContext(Dispatchers.Default) {
            val factory = SAXParserFactory.newInstance()
            factory.newSAXParser().parse(xmlFile, handler)
            // Now put the missing ones
            for (id in stationIds) {
                if (id !in parsedMetars) parsedMetars[id] = Metar(stationId = id)
            }
        }

        return parsedMetars.values.toList()
    }

    private inner class MetarHandler(
        private val xmlFile: File,
        private val parsedMetars: MutableMap<String, Metar>
    ) : DefaultHandler() {
        private lateinit var metar: Metar
        private val sb = StringBuilder()

        override fun characters(ch: CharArray, start: Int, length: Int) {
            sb.append(ch, start, length)
        }

        override fun startElement(
            uri: String, localName: String, qName: String,
            attributes: Attributes
        ) {
            sb.clear()
            if (qName.equals("metar", ignoreCase = true)) {
                metar = Metar(fetchTime = xmlFile.lastModified())
            } else if (qName.equals("sky_condition", ignoreCase = true)) {
                val skyCover = attributes.getValue("sky_cover") ?: return
                val cloudBaseAGL = attributes.getValue("cloud_base_ft_agl")?.toIntOrNull() ?: 0
                val skyCondition = SkyCondition.of(skyCover, cloudBaseAGL)
                metar.skyConditions.add(skyCondition)
            }
        }

        // In endElement function
        override fun endElement(uri: String, localName: String, qName: String) {
            val text = sb.trim().toString()

            when (qName.lowercase()) {
                "metar" -> {
                    metar.isValid = !metar.stationId.isNullOrBlank() && !metar.rawText.isNullOrBlank()
                    if (metar.isValid) {
                        parseRemarks(metar)
                        setMissingFields(metar)
                    }
                    metar.stationId?.let { id ->
                        if (metar.isValid && metar.observationTime >= (parsedMetars[id]?.observationTime ?: 0L)) {
                            parsedMetars[id] = metar
                        }
                    }
                }
                "raw_text" -> metar.rawText = text
                "observation_time" -> {
                    try {
                        val time = Instant.parse(text)
                        metar.observationTime = time.toEpochMilli()
                    } catch (_: DateTimeParseException) { // Use a more specific exception
                    }
                }
                "station_id" -> metar.stationId = text
                "elevation_m" -> metar.stationElevationMeters = text.toFloatOrNull() ?: Float.MAX_VALUE
                "temp_c" -> metar.tempCelsius = text.toFloatOrNull() ?: Float.MAX_VALUE
                "dewpoint_c" -> metar.dewpointCelsius = text.toFloatOrNull() ?: Float.MAX_VALUE
                "wind_dir_degrees" -> metar.windDirDegrees =
                    if (text == "VRB") 0 else text.toIntOrNull() ?: Int.MAX_VALUE
                "wind_speed_kt" -> metar.windSpeedKnots = text.toIntOrNull() ?: Int.MAX_VALUE
                "wind_gust_kt" -> metar.windGustKnots = text.toIntOrNull() ?: Int.MAX_VALUE
                "visibility_statute_mi" -> metar.visibilitySM =
                    if (text == "10+") 10.1f else text.toFloatOrNull() ?: Float.MAX_VALUE
                "altim_in_hg" -> metar.altimeterHg = text.toFloatOrNull() ?: Float.MAX_VALUE
                "sea_level_pressure_mb" -> metar.seaLevelPressureMb = text.toFloatOrNull() ?: Float.MAX_VALUE
                "wx_string" -> WxSymbol.parseWxSymbols(metar.wxList, text)
                "flight_category" -> metar.flightCategory = text
                "three_hr_pressure_tendency_mb" -> metar.pressureTend3HrMb = text.toFloatOrNull() ?: Float.MAX_VALUE
                "maxt_c" -> metar.maxTempCelsiusLast6Hours = text.toFloatOrNull() ?: Float.MAX_VALUE
                "mint_c" -> metar.minTempCelsiusLast6Hours = text.toFloatOrNull() ?: Float.MAX_VALUE
                "maxt24hr_c" -> metar.maxTempCelsiusLast24Hours = text.toFloatOrNull() ?: Float.MAX_VALUE
                "mint24hr_c" -> metar.minTempCelsiusLast24Hours = text.toFloatOrNull() ?: Float.MAX_VALUE
                "precip_in" -> metar.precipInches = text.toFloatOrNull() ?: Float.MAX_VALUE
                "pcp3hr_in" -> metar.precip3HrInches = text.toFloatOrNull() ?: Float.MAX_VALUE
                "pcp6hr_in" -> metar.precip6HrInches = text.toFloatOrNull() ?: Float.MAX_VALUE
                "pcp24hr_in" -> metar.precip24HrInches = text.toFloatOrNull() ?: Float.MAX_VALUE
                "snow_in" -> metar.snowInches = text.toFloatOrNull() ?: Float.MAX_VALUE
                "vert_vis_ft" -> metar.vertVisibilityFeet = text.toIntOrNull() ?: Int.MAX_VALUE
                "metar_type" -> metar.metarType = text

                // Flags
                "auto", "auto_station" -> if (text.isTrue()) metar.flags.add(MetarFlag.AUTOMATED_STATION)
                "corrected" -> if (text.isTrue()) metar.flags.add(MetarFlag.CORRECTED)
                "maintenance_indicator_on" -> if (text.isTrue()) metar.flags.add(MetarFlag.MAINTENANCE_INDICATOR_ON)
                "present_weather_sensor_off" -> if (text.isTrue()) metar.flags.add(MetarFlag.PRESENT_WEATHER_SENSOR_OFF)
                "lightning_sensor_off" -> if (text.isTrue()) metar.flags.add(MetarFlag.LIGHTNING_SENSOR_OFF)
                "freezing_rain_sensor_off" -> if (text.isTrue()) metar.flags.add(MetarFlag.FREEZING_RAIN_SENSOR_OFF)
                "no_signal" -> if (text.isTrue()) metar.flags.add(MetarFlag.NO_SIGNAL)
            }
        }
    }

    private fun parseRemarks(metar: Metar) {
        val rawText = metar.rawText ?: return
        val index = rawText.indexOf("RMK")
        if (index == -1) {
            return
        }
        val remarks = rawText.substring(index + 3).trimStart()
            .split("\\s+".toRegex())
            .dropLastWhile { it.isEmpty() }
        val it = remarks.iterator()
        while (it.hasNext()) {
            var rmk = it.next()
            when (rmk) {
                "PRESRR" -> metar.weatherPhenomena.add(WeatherPhenomenon.PRESSURE_RISING_RAPIDLY)
                "PRESFR" -> metar.weatherPhenomena.add(WeatherPhenomenon.PRESSURE_FALLING_RAPIDLY)
                "SNINCR" -> metar.weatherPhenomena.add(WeatherPhenomenon.SNOW_INCREASING_RAPIDLY)
                "WSHFT" -> metar.weatherPhenomena.add(WeatherPhenomenon.WIND_SHIFT)
                "FROPA" -> metar.weatherPhenomena.add(WeatherPhenomenon.FRONTAL_PASSAGE)
                "LTG" -> metar.weatherPhenomena.add(WeatherPhenomenon.LIGHTNING)
                "PNO" -> metar.flags.add(MetarFlag.RAIN_SENSOR_OFF)
                "PK" -> {
                    rmk = if (it.hasNext()) it.next() else ""
                    if (rmk == "WND" && it.hasNext()) {
                        parsePeakWind(it.next(), metar)
                    }
                }
            }

        }
    }

    companion object {
        // dddff(f)/(hh)mm: direction, speed in knots, and the time, as hours
        // and minutes or minutes past the hour
        private val PEAK_WIND = Regex("""(\d{3})(\d{2,3})/(\d{2})?(\d{2})""")

        /**
         * Reads a peak wind remark's group, such as 25026/1620, into [metar];
         * one it can't read is left out rather than misread.
         */
        fun parsePeakWind(group: String, metar: Metar) {
            val match = PEAK_WIND.matchEntire(group) ?: return
            val [dir, speed, hour, minute] = match.destructured
            metar.windPeakDirDegrees = dir.toInt()
            metar.windPeakKnots = speed.toInt()
            metar.windPeakHour = hour.toIntOrNull() ?: -1
            metar.windPeakMinute = minute.toInt()
        }
    }

    private fun setMissingFields(metar: Metar) {
        // Without visibility and sky data the default sentinel values would produce VFR.
        if (metar.flightCategory == WxUtils.FLIGHT_CATEGORY_UNKN &&
            metar.visibilitySM in 0f..<Float.MAX_VALUE && metar.skyConditions.isNotEmpty()) {
            metar.flightCategory = computeFlightCategory(metar.skyConditions, metar.visibilitySM)
        }
        if (metar.vertVisibilityFeet < Int.MAX_VALUE && metar.skyConditions.none { it.skyCover == "OVX" }) {
            metar.skyConditions.add(SkyCondition.of("OVX", 0))
        }
        if (metar.skyConditions.isEmpty()) {
            // Sky condition is not available in the METAR
            metar.skyConditions.add(SkyCondition.of("SKM", 0))
        }
    }

    private fun CharSequence.isTrue(): Boolean {
        return this.toString().equals("true", ignoreCase = true)
    }
}
