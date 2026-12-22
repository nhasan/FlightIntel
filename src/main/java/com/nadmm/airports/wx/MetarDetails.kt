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

package com.nadmm.airports.wx

import androidx.annotation.DrawableRes
import com.nadmm.airports.utils.FormatUtils
import com.nadmm.airports.utils.GeoUtils
import com.nadmm.airports.utils.WxUtils
import java.time.Instant
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.roundToInt

internal data class MetarField(
    val label: String?, val value: String, @param:DrawableRes val icon: Int = 0, val rotation: Float = 0f,
)

internal data class MetarSection(val title: String, val fields: List<MetarField>)

private val reportTime = DateTimeFormatter.ofPattern("MMM d, HH:mm z", Locale.US)
private val Float.reported get() = isFinite() && this != Float.MAX_VALUE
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

private fun preciseDegrees(value: Float) =
    "%.1f°C (%.1f°F)".format(Locale.US, value, WxUtils.celsiusToFahrenheit(value))

private fun direction(degrees: Int) =
    "${GeoUtils.getCardinalDirection(degrees.toFloat())} ${FormatUtils.formatDegrees(degrees)} true"

private fun Metar.detailWind(): String? {
    if (windSpeedKnots !in 0 until Int.MAX_VALUE) return null
    if (windSpeedKnots == 0) return "Calm"
    return buildString {
        when {
            windDirDegrees in 1..360 -> append(direction(windDirDegrees)).append(" at ")
            windDirDegrees == 0 || rawText?.contains(" VRB") == true -> append("Variable at ")
        }
        append("$windSpeedKnots kt")
        if (windGustKnots in 1 until Int.MAX_VALUE) append(" G$windGustKnots")
    }
}

private fun Metar.peakWind(): String? {
    if (windPeakKnots !in 1 until Int.MAX_VALUE || windPeakDirDegrees !in 1..360 || windPeakMinute !in 0..59) return null
    val hour = when (windPeakHour) {
        -1 -> Instant.ofEpochMilli(observationTime).atZone(ZoneOffset.UTC).hour
        in 0..23 -> windPeakHour
        else -> return null
    }
    val time = "%02d%02dZ".format(Locale.US, hour, windPeakMinute)
    return "Peak wind from ${direction(windPeakDirDegrees)} at $windPeakKnots kt at $time"
}

/** Format once per observation. Never derive an altitude or humidity from a missing measurement. */
internal class MetarDetails(metar: Metar, details: StationDetails?, zone: ZoneId = ZoneId.of("UTC")) {
    private val clock = reportTime.withZone(zone)
    private val temperatures = Temperatures(metar)
    val observed = clock.format(Instant.ofEpochMilli(metar.observationTime))
    val fetched = metar.fetchTime.takeIf { it > 0 }?.let { clock.format(Instant.ofEpochMilli(it)) }
    private val layers = metar.skyConditions.filter { it.skyCover != "SKM" }.map {
        // Cached drawable IDs can be from a previous version of the app.
        SkyCondition.of(it.skyCover, it.cloudBaseAGL.takeIf { height -> height in 1 until Int.MAX_VALUE } ?: 0)
    }
    private val ceiling = WxUtils.getCeiling(layers).takeUnless { it.skyCover == "NSC" }
    private val hasAltitudeInputs = metar.altimeterHg.reported && metar.altimeterHg > 0 &&
        metar.stationElevationMeters.reported

    val overview = with(metar) {
        buildList {
            detailWind()?.let { wind ->
                if (WxUtils.isWindAvailable(metar)) {
                    val rotation = GeoUtils.applyDeclination(windDirDegrees, details?.station?.declination ?: 0f)
                    add(MetarField("Wind", wind, WxUtils.windBarbResource(windSpeedKnots), rotation.toFloat()))
                } else add(MetarField("Wind", wind))
            }
            if (visibilitySM.reported && visibilitySM >= 0) {
                val aboveTen = visibilitySM == 10.1f || (visibilitySM == 10f && MetarFlag.AUTOMATED_STATION in flags)
                add(MetarField("Visibility", if (aboveTen) "10+ SM" else FormatUtils.formatStatuteMiles(visibilitySM)))
            }
            if (ceiling != null) {
                val value = when {
                    ceiling.skyCover == "OVX" -> "Indefinite"
                    ceiling.cloudBaseAGL == 0 -> ceiling.description
                    else -> FormatUtils.formatFeetAgl(ceiling.cloudBaseAGL.toFloat())
                }
                add(MetarField("Ceiling", value, ceiling.drawable))
            }
            for (wx in wxList) {
                if (wx.description.isNotBlank()) add(MetarField("Weather", wx.description, WxSymbol.iconFor(wx.symbol)))
            }
            temperatures.temperature?.let { add(MetarField("Temperature", it)) }
            temperatures.dewPoint?.let { add(MetarField("Dew point", it)) }
            if (altimeterHg.reported && altimeterHg > 0) add(MetarField("Altimeter", FormatUtils.formatAltimeter(altimeterHg)))
        }
    }

    val sections = with(metar) {
        buildList {
            fun section(title: String, rows: MutableList<MetarField>.() -> Unit) {
                val fields = buildList(rows)
                if (fields.isNotEmpty()) add(MetarSection(title, fields))
            }

            section("Wind details") {
                if (windSpeedKnots in 1 until Int.MAX_VALUE && windGustKnots in (windSpeedKnots + 1) until Int.MAX_VALUE) {
                    val factor = windGustKnots - windSpeedKnots
                    add(MetarField("Gust factor", "$factor kt"))
                    add(MetarField(null, "Add ${(factor / 2.0).roundToInt()} kt to your normal approach speed"))
                }
                if (WeatherPhenomenon.WIND_SHIFT in weatherPhenomena) {
                    val front = if (WeatherPhenomenon.FRONTAL_PASSAGE in weatherPhenomena) " due to frontal passage" else ""
                    add(MetarField(null, "Wind shift of 45° or more detected during the past hour$front"))
                }
            }
            section("Sky & weather") {
                if (vertVisibilityFeet in 0 until Int.MAX_VALUE) {
                    add(MetarField("Vertical visibility", FormatUtils.formatFeetAgl(vertVisibilityFeet.toFloat())))
                }
                for (layer in layers) {
                    add(MetarField(null, layer.toString(), layer.drawable))
                }
                if (WeatherPhenomenon.LIGHTNING in weatherPhenomena) {
                    add(MetarField(null, WeatherPhenomenon.LIGHTNING.description))
                }
            }
            section("Temperature & humidity") {
                temperatures.preciseTemperature?.let { add(MetarField("Temperature (RMK)", preciseDegrees(it))) }
                temperatures.preciseDewPoint?.let { add(MetarField("Dew point (RMK)", preciseDegrees(it))) }
                val readings = temperatures.measurements
                if (readings.tempCelsius.reported && readings.dewpointCelsius.reported) {
                    val humidity = WxUtils.getRelativeHumidity(readings)
                    add(MetarField("Relative humidity", "%.0f%%".format(Locale.US, humidity)))
                    if (hasAltitudeInputs) {
                        val altitude = WxUtils.getDensityAltitude(readings)
                        add(MetarField("Density altitude", FormatUtils.formatFeet(altitude.toFloat())))
                    }
                }
                fun temperature(label: String, value: Float) {
                    if (value.reported) add(MetarField(label, FormatUtils.formatTemperature(value)))
                }
                temperature("6-hour high", maxTempCelsiusLast6Hours)
                temperature("6-hour low", minTempCelsiusLast6Hours)
                temperature("24-hour high", maxTempCelsiusLast24Hours)
                temperature("24-hour low", minTempCelsiusLast24Hours)
            }
            section("Pressure") {
                if (seaLevelPressureMb.reported && seaLevelPressureMb > 0) {
                    add(MetarField("Sea level pressure", "${FormatUtils.formatNumber(seaLevelPressureMb)} mb"))
                }
                if (hasAltitudeInputs) {
                    add(MetarField("Pressure altitude", FormatUtils.formatFeet(WxUtils.getPressureAltitude(metar).toFloat())))
                }
                if (pressureTend3HrMb.reported) {
                    add(MetarField("3-hour tendency", "%+.2f mb".format(Locale.US, pressureTend3HrMb)))
                }
                for (change in listOf(WeatherPhenomenon.PRESSURE_FALLING_RAPIDLY, WeatherPhenomenon.PRESSURE_RISING_RAPIDLY)) {
                    if (change in weatherPhenomena) add(MetarField(null, change.description))
                }
            }
            section("Precipitation") {
                fun amount(hours: Int, value: Float) {
                    if (value.reported && value >= 0f) add(MetarField("$hours-hour total", "%.2f in".format(Locale.US, value)))
                }
                amount(1, precipInches)
                amount(3, precip3HrInches)
                amount(6, precip6HrInches)
                amount(24, precip24HrInches)
                if (snowInches.reported && snowInches >= 0) add(MetarField("Snow depth", "${FormatUtils.formatNumber(snowInches)} in"))
                if (WeatherPhenomenon.SNOW_INCREASING_RAPIDLY in weatherPhenomena) {
                    add(MetarField(null, WeatherPhenomenon.SNOW_INCREASING_RAPIDLY.description))
                }
            }
            section("Remarks") {
                for (remark in details?.remarks.orEmpty()) add(MetarField(null, remark))
                for (flag in flags) add(MetarField(null, flag.description))
                peakWind()?.let { add(MetarField(null, it)) }
            }
        }
    }
}
