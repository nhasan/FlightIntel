/*
 * FlightIntel for Pilots
 *
 * Copyright 2011-2027 Nadeem Hasan <nhasan@nadmm.com>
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
import com.nadmm.airports.wx.utils.floatMeasurement
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.xml.sax.Attributes
import org.xml.sax.SAXException
import org.xml.sax.helpers.DefaultHandler
import java.io.File
import java.time.Instant
import java.time.format.DateTimeParseException
import javax.xml.parsers.SAXParserFactory
import kotlin.time.Duration.Companion.hours

class MetarParser {

    suspend fun parse(xmlFile: File, stationIds: List<String>): List<Metar> {
        val parsedMetars = mutableMapOf<String, Metar>()
        decode(xmlFile) { report ->
            val id = report.stationId ?: return@decode
            if (report.observationTime >= (parsedMetars[id]?.observationTime ?: 0L)) parsedMetars[id] = report
        }
        for (id in stationIds) {
            if (id !in parsedMetars) parsedMetars[id] = Metar(stationId = id)
        }
        return parsedMetars.values.toList()
    }

    /** Keep irregular observations (including SPECI) and prefer a correction in either feed order. */
    internal suspend fun parseHistory(xmlFile: File, id: String, fetched: Long): List<Metar> {
        val observations = mutableMapOf<Pair<Long, String>, Metar>()
        val window = (fetched - 24.hours.inWholeMilliseconds).coerceAtLeast(1L)..fetched
        val count = decode(xmlFile, fetched) { report ->
            if (report.stationId != id || report.observationTime !in window) return@decode
            val header = report.rawText.orEmpty().substringBefore(" RMK ")
            val type = if (report.metarType == "SPECI" || header.startsWith("SPECI ")) "SPECI" else "METAR"
            report.metarType = type
            if (CORRECTION.containsMatchIn(header)) report.flags.add(MetarFlag.CORRECTED)
            val key = report.observationTime to type
            val previous = observations[key]
            if (previous == null || MetarFlag.CORRECTED !in previous.flags || MetarFlag.CORRECTED in report.flags) {
                observations[key] = report
            }
        }
        // A valid empty response can replace a saved history. A response with no usable rows cannot.
        require(count == 0 || observations.isNotEmpty())
        return observations.values.sortedWith(observationOrder)
    }

    private suspend fun decode(
        file: File, historyFetch: Long? = null, onReport: (Metar) -> Unit,
    ): Int = withContext(Dispatchers.Default) {
        val handler = MetarHandler(historyFetch ?: file.lastModified(), historyFetch != null, onReport)
        SAXParserFactory.newInstance().newSAXParser().parse(file, handler)
        if (historyFetch != null) require(handler.expected == handler.count)
        handler.count
    }

    private inner class MetarHandler(
        private val fetched: Long,
        private val checkResponse: Boolean,
        private val onReport: (Metar) -> Unit,
    ) : DefaultHandler() {
        var expected: Int? = null
        var count = 0
        private var depth = 0
        private var inData = false
        private var current: Metar? = null
        private val sb = StringBuilder()

        override fun resolveEntity(publicId: String?, systemId: String?): Nothing =
            throw SAXException("Unexpected external entity")

        override fun characters(ch: CharArray, start: Int, length: Int) {
            sb.append(ch, start, length)
        }

        override fun startElement(
            uri: String, localName: String, qName: String,
            attributes: Attributes
        ) {
            sb.clear()
            depth++
            if (checkResponse) {
                if (depth == 1) require(qName.equals("response", ignoreCase = true))
                if (depth == 3 && inData) require(qName.equals("metar", ignoreCase = true))
                when (qName.lowercase()) {
                    "error" -> throw SAXException("METAR request failed")
                    "data_source" -> require(attributes.getValue("name").equals("metar", ignoreCase = true))
                    "data" -> {
                        require(depth == 2 && expected == null)
                        inData = true
                        expected = attributes.getValue("num_results").orEmpty().toInt()
                    }
                    "metar" -> require(inData && depth == 3)
                }
            }
            if (qName.equals("metar", ignoreCase = true)) {
                current = Metar(fetchTime = fetched)
            } else if (qName.equals("sky_condition", ignoreCase = true)) {
                val skyCover = attributes.getValue("sky_cover") ?: return
                val cloudBaseAGL = attributes.getValue("cloud_base_ft_agl")?.toIntOrNull() ?: 0
                val skyCondition = SkyCondition.of(skyCover, cloudBaseAGL)
                current?.skyConditions?.add(skyCondition)
            }
        }

        override fun endElement(uri: String, localName: String, qName: String) {
            depth--
            if (qName.equals("data", ignoreCase = true)) inData = false
            if (checkResponse && qName.equals("errors", ignoreCase = true)) require(sb.isBlank())
            val metar = current ?: return
            val text = sb.trim().toString()

            when (qName.lowercase()) {
                "metar" -> {
                    count++
                    metar.isValid = !metar.stationId.isNullOrBlank() && !metar.rawText.isNullOrBlank()
                    if (metar.isValid) {
                        parseRemarks(metar)
                        setMissingFields(metar)
                        onReport(metar)
                    }
                    current = null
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
                "elevation_m" -> metar.stationElevationMeters = text.floatMeasurement()
                "temp_c" -> metar.tempCelsius = text.floatMeasurement()
                "dewpoint_c" -> metar.dewpointCelsius = text.floatMeasurement()
                "wind_dir_degrees" -> metar.windDirDegrees =
                    if (text == "VRB") 0 else text.toIntOrNull() ?: Int.MAX_VALUE
                "wind_speed_kt" -> metar.windSpeedKnots = text.toIntOrNull() ?: Int.MAX_VALUE
                "wind_gust_kt" -> metar.windGustKnots = text.toIntOrNull() ?: Int.MAX_VALUE
                "visibility_statute_mi" -> metar.visibilitySM =
                    if (text == "10+") 10.1f else text.floatMeasurement()
                "altim_in_hg" -> metar.altimeterHg = text.floatMeasurement()
                "sea_level_pressure_mb" -> metar.seaLevelPressureMb = text.floatMeasurement()
                "wx_string" -> WxSymbol.parseWxSymbols(metar.wxList, text)
                "flight_category" -> metar.flightCategory = text
                "three_hr_pressure_tendency_mb" -> metar.pressureTend3HrMb = text.floatMeasurement()
                "maxt_c" -> metar.maxTempCelsiusLast6Hours = text.floatMeasurement()
                "mint_c" -> metar.minTempCelsiusLast6Hours = text.floatMeasurement()
                "maxt24hr_c" -> metar.maxTempCelsiusLast24Hours = text.floatMeasurement()
                "mint24hr_c" -> metar.minTempCelsiusLast24Hours = text.floatMeasurement()
                "precip_in" -> metar.precipInches = text.floatMeasurement()
                "pcp3hr_in" -> metar.precip3HrInches = text.floatMeasurement()
                "pcp6hr_in" -> metar.precip6HrInches = text.floatMeasurement()
                "pcp24hr_in" -> metar.precip24HrInches = text.floatMeasurement()
                "snow_in" -> metar.snowInches = text.floatMeasurement()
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
        private val CORRECTION = Regex("""(?:^|\s)COR(?:\s|$)""")

        // dddff(f)/(hh)mm: direction, speed in knots, and the time, as hours
        // and minutes or minutes past the hour
        private val PEAK_WIND = Regex("""(?<dir>\d{3})(?<speed>\d{2,3})/(?<hour>\d{2})?(?<minute>\d{2})""")

        /**
         * Reads a peak wind remark's group, such as 25026/1620, into [metar];
         * one it can't read is left out rather than misread.
         */
        fun parsePeakWind(group: String, metar: Metar) {
            val groups = PEAK_WIND.matchEntire(group)?.groups ?: return
            metar.windPeakDirDegrees = groups["dir"]?.value?.toInt() ?: return
            metar.windPeakKnots = groups["speed"]?.value?.toInt() ?: return
            metar.windPeakHour = groups["hour"]?.value?.toInt() ?: -1
            metar.windPeakMinute = groups["minute"]?.value?.toInt() ?: return
        }
    }

    private fun setMissingFields(metar: Metar) {
        if (metar.vertVisibilityFeet in 0 until Int.MAX_VALUE && metar.skyConditions.none { it.skyCover == "OVX" }) {
            metar.skyConditions.add(SkyCondition.of("OVX", 0))
        }
        if (metar.skyConditions.isEmpty()) {
            // Sky condition is not available in the METAR
            metar.skyConditions.add(SkyCondition.of("SKM", 0))
        }
        if (metar.flightCategory != WxUtils.FLIGHT_CATEGORY_UNKN || metar.visibilitySM !in 0f..<Float.MAX_VALUE) return
        val feet = when (val ceiling = metar.ceiling) {
            MetarCeiling.Clear -> Int.MAX_VALUE
            is MetarCeiling.CloudBase -> ceiling.feet
            is MetarCeiling.VerticalVisibility -> ceiling.feet ?: return
            null -> return
        }
        metar.flightCategory = computeFlightCategory(feet, metar.visibilitySM)
    }

    private fun CharSequence.isTrue(): Boolean {
        return this.toString().equals("true", ignoreCase = true)
    }
}
