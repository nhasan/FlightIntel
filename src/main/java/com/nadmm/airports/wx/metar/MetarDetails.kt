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

package com.nadmm.airports.wx.metar

import com.nadmm.airports.utils.FormatUtils
import com.nadmm.airports.wx.StationDetails
import com.nadmm.airports.wx.utils.ReportField
import com.nadmm.airports.wx.utils.WxUtils
import com.nadmm.airports.wx.utils.ceilingField
import com.nadmm.airports.wx.utils.displayLayers
import com.nadmm.airports.wx.utils.reportTime
import com.nadmm.airports.wx.utils.reported
import com.nadmm.airports.wx.utils.weatherFields
import com.nadmm.airports.wx.utils.windDirection
import com.nadmm.airports.wx.utils.windField
import java.time.Instant
import java.time.ZoneId
import java.time.ZoneOffset
import java.util.Locale
import kotlin.math.roundToInt

internal data class MetarSection(val title: String, val fields: List<ReportField>)

private val whitespace = Regex("""\s+""")
private val bodyTemperature = Regex("""(M?\d{2})/(M?\d{2})?""")
private val hourlyTemperature = Regex("""T([01]\d{3})([01]\d{3})?""")

/** The feed may use the remark's tenths for its numeric fields. Preserve the body as published. */
private class Temperatures(metar: Metar) {
    private val groups = metar.rawText.orEmpty().trim().removeSuffix("=").split(whitespace)
    private val body = groups.takeWhile { it != "RMK" }.firstNotNullOfOrNull(bodyTemperature::matchEntire)
    private val remark = groups.dropWhile { it != "RMK" }.firstNotNullOfOrNull(hourlyTemperature::matchEntire)

    private fun whole(index: Int) = body?.groups?.get(index)?.value?.replace('M', '-')?.toFloat()
    private fun tenths(index: Int) = remark?.groups?.get(index)?.value?.let { group ->
        val value = group.drop(1).toInt() / 10f
        if (group.first() == '1') -value else value
    }

    private fun overview(index: Int, fallback: Float): String? {
        val degrees = whole(index)
        return when {
            degrees != null -> "%.0f°C (%s)".format(Locale.US, degrees, FormatUtils.formatTemperatureF(degrees))
            body == null && remark == null && fallback.reported -> FormatUtils.formatTemperature(fallback)
            else -> null
        }
    }

    val temperature = overview(1, metar.tempCelsius)
    val dewPoint = overview(2, metar.dewpointCelsius)
    val preciseTemperature = tenths(1)
    val preciseDewPoint = tenths(2)
    val measurements = metar.copy(
        tempCelsius = preciseTemperature ?: metar.tempCelsius.takeIf { it.reported } ?: whole(1) ?: Float.MAX_VALUE,
        dewpointCelsius = preciseDewPoint ?: metar.dewpointCelsius.takeIf { it.reported } ?: whole(2) ?: Float.MAX_VALUE,
    )
}

internal fun Metar.windReading(details: StationDetails?) = windField(
    windDirDegrees, windSpeedKnots, windGustKnots, details?.station?.declination ?: 0f,
    variable = rawText?.contains(" VRB") == true,
)

internal val Metar.visibilityAboveTen: Boolean
    get() = visibilitySM == 10.1f || (visibilitySM == 10f && MetarFlag.AUTOMATED_STATION in flags)

private fun MutableList<ReportField>.addTemperatures(readings: Temperatures) {
    readings.temperature?.let { add(ReportField("Temperature", it)) }
    readings.dewPoint?.let { add(ReportField("Dew point", it)) }
}

internal fun Metar.historyMeasurements(details: StationDetails?) = buildList {
    add(ReportField("Ceiling", historyCeiling))
    add(ReportField("Visibility", historyVisibility))
    windReading(details)?.let(::add)
    addTemperatures(Temperatures(this@historyMeasurements))
}

private fun preciseDegrees(value: Float) =
    "%.1f°C (%.1f°F)".format(Locale.US, value, WxUtils.celsiusToFahrenheit(value))

private fun Metar.peakWind(): String? {
    if (windPeakKnots !in 1 until Int.MAX_VALUE || windPeakDirDegrees !in 1..360 || windPeakMinute !in 0..59) return null
    val hour = when (windPeakHour) {
        -1 -> Instant.ofEpochMilli(observationTime).atZone(ZoneOffset.UTC).hour
        in 0..23 -> windPeakHour
        else -> return null
    }
    val time = "%02d%02dZ".format(Locale.US, hour, windPeakMinute)
    return "Peak wind from ${windDirection(windPeakDirDegrees)} at $windPeakKnots kt at $time"
}

/** Format once per observation. Never derive an altitude or humidity from a missing measurement. */
internal class MetarDetails(metar: Metar, details: StationDetails?, zone: ZoneId = ZoneId.of("UTC")) {
    private val clock = reportTime.withZone(zone)
    private val temperatures = Temperatures(metar)
    val observed = clock.format(Instant.ofEpochMilli(metar.observationTime))
    val fetched = metar.fetchTime.takeIf { it > 0 }?.let { clock.format(Instant.ofEpochMilli(it)) }
    private val layers = metar.skyConditions.displayLayers()
    private val hasAltitudeInputs = metar.altimeterHg.reported && metar.altimeterHg > 0 &&
        metar.stationElevationMeters.reported

    val overview = with(metar) {
        buildList {
            windReading(details)?.let(::add)
            if (visibilitySM.reported && visibilitySM >= 0) {
                add(ReportField("Visibility", if (visibilityAboveTen) "10+ SM" else FormatUtils.formatStatuteMiles(visibilitySM)))
            }
            layers.ceilingField()?.let(::add)
            addAll(wxList.weatherFields())
            addTemperatures(temperatures)
            if (altimeterHg.reported && altimeterHg > 0) add(ReportField("Altimeter", FormatUtils.formatAltimeter(altimeterHg)))
        }
    }

    val sections = with(metar) {
        buildList {
            fun section(title: String, rows: MutableList<ReportField>.() -> Unit) {
                val fields = buildList(rows)
                if (fields.isNotEmpty()) add(MetarSection(title, fields))
            }

            // The station header may be offscreen by the time these values come into view.
            fun altitude(label: String, feet: Int): ReportField {
                val id = stationId?.takeIf(String::isNotBlank)
                return ReportField(if (id == null) label else "$label at $id", FormatUtils.formatFeet(feet.toFloat()))
            }

            section("Wind details") {
                if (windSpeedKnots in 1 until Int.MAX_VALUE && windGustKnots in (windSpeedKnots + 1) until Int.MAX_VALUE) {
                    val factor = windGustKnots - windSpeedKnots
                    add(ReportField("Gust factor", "$factor kt"))
                    add(ReportField(null, "Add ${(factor / 2.0).roundToInt()} kt to your normal approach speed"))
                }
                if (WeatherPhenomenon.WIND_SHIFT in weatherPhenomena) {
                    val front = if (WeatherPhenomenon.FRONTAL_PASSAGE in weatherPhenomena) " due to frontal passage" else ""
                    add(ReportField(null, "Wind shift of 45° or more detected during the past hour$front"))
                }
            }
            section("Sky & weather") {
                if (vertVisibilityFeet in 0 until Int.MAX_VALUE) {
                    add(ReportField("Vertical visibility", FormatUtils.formatFeetAgl(vertVisibilityFeet.toFloat())))
                }
                for (layer in layers) {
                    add(ReportField(null, layer.toString(), layer.drawable))
                }
                if (WeatherPhenomenon.LIGHTNING in weatherPhenomena) {
                    add(ReportField(null, WeatherPhenomenon.LIGHTNING.description))
                }
            }
            section("Temperature & humidity") {
                temperatures.preciseTemperature?.let { add(ReportField("Temperature (RMK)", preciseDegrees(it))) }
                temperatures.preciseDewPoint?.let { add(ReportField("Dew point (RMK)", preciseDegrees(it))) }
                val readings = temperatures.measurements
                if (readings.tempCelsius.reported && readings.dewpointCelsius.reported) {
                    val humidity = WxUtils.getRelativeHumidity(readings)
                    add(ReportField("Relative humidity", "%.0f%%".format(Locale.US, humidity)))
                    if (hasAltitudeInputs) add(altitude("Density altitude", WxUtils.getDensityAltitude(readings)))
                }
                fun temperature(label: String, value: Float) {
                    if (value.reported) add(ReportField(label, FormatUtils.formatTemperature(value)))
                }
                temperature("6-hour high", maxTempCelsiusLast6Hours)
                temperature("6-hour low", minTempCelsiusLast6Hours)
                temperature("24-hour high", maxTempCelsiusLast24Hours)
                temperature("24-hour low", minTempCelsiusLast24Hours)
            }
            section("Pressure") {
                if (seaLevelPressureMb.reported && seaLevelPressureMb > 0) {
                    add(ReportField("Sea level pressure", "${FormatUtils.formatNumber(seaLevelPressureMb)} mb"))
                }
                if (hasAltitudeInputs) add(altitude("Pressure altitude", WxUtils.getPressureAltitude(metar)))
                if (pressureTend3HrMb.reported) {
                    add(ReportField("3-hour tendency", "%+.2f mb".format(Locale.US, pressureTend3HrMb)))
                }
                for (change in listOf(WeatherPhenomenon.PRESSURE_FALLING_RAPIDLY, WeatherPhenomenon.PRESSURE_RISING_RAPIDLY)) {
                    if (change in weatherPhenomena) add(ReportField(null, change.description))
                }
            }
            section("Precipitation") {
                fun amount(hours: Int, value: Float) {
                    if (value.reported && value >= 0f) add(ReportField("$hours-hour total", "%.2f in".format(Locale.US, value)))
                }
                amount(1, precipInches)
                amount(3, precip3HrInches)
                amount(6, precip6HrInches)
                amount(24, precip24HrInches)
                if (snowInches.reported && snowInches >= 0) add(ReportField("Snow depth", "${FormatUtils.formatNumber(snowInches)} in"))
                if (WeatherPhenomenon.SNOW_INCREASING_RAPIDLY in weatherPhenomena) {
                    add(ReportField(null, WeatherPhenomenon.SNOW_INCREASING_RAPIDLY.description))
                }
            }
            section("Remarks") {
                for (remark in details?.remarks.orEmpty()) add(ReportField(null, remark))
                for (flag in flags) add(ReportField(null, flag.description))
                peakWind()?.let { add(ReportField(null, it)) }
            }
        }
    }
}
