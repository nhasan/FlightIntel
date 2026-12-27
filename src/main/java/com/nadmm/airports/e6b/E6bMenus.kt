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

package com.nadmm.airports.e6b

import com.nadmm.airports.R
import com.nadmm.airports.ui.NumberKeys.Decimal
import com.nadmm.airports.ui.NumberKeys.SignedDecimal
import com.nadmm.airports.ui.NumberKeys.SignedWhole
import com.nadmm.airports.ui.NumberKeys.Whole
import com.nadmm.airports.utils.GeoUtils
import com.nadmm.airports.wx.utils.WxUtils
import kotlin.math.abs
import kotlin.math.asin
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/** The E6B's menus and calculators */
object E6bMenus {

    private fun checkDirection(value: Double) =
        if (value !in 1.0..360.0) "Valid values: 1 to 360" else null

    private fun checkDeclination(value: Double) =
        if (value < -45 || value > 45) "Valid values: -45 to +45" else null

    private fun checkAltitude(value: Double) =
        if (value < 0 || value > 65620) "Valid values: 0 to 65,620" else null

    private fun signedAltitude(value: Double) =
        if (value > 65620) "Enter 65,620 ft or less" else null

    private fun checkRunway(value: Double) =
        if (value < 1 || value > 36) "Valid values: 1 to 36" else null

    private fun positive(value: Double) = if (value <= 0) "Enter a value greater than zero" else null

    private fun temperature(value: Double) = if (value <= -273.15) "Enter a temperature above −273.15 °C" else null

    // Wind

    private val crossWind = E6bCalculator(
        key = "cross_wind",
        title = "Crosswind & headwind",
        keywords = "cross wind head wind tailwind runway",
        inputs = listOf(
            NumberInput(R.string.ws, R.string.kts, Whole),
            NumberInput(R.string.wdir, R.string.deg, Whole, check = ::checkDirection),
            NumberInput(R.string.`var`, R.string.deg, SignedWhole, check = ::checkDeclination),
            NumberInput(R.string.rwy, null, Whole, check = ::checkRunway),
        ),
        outputs = listOf(
            E6bOutput(R.string.hwnd, R.string.kts),
            E6bOutput(R.string.xwnd, R.string.kts),
        ),
        note = "For true wind, enter west variation as positive and east as negative. Use 0 for magnetic wind.",
    ) { [windSpeed, windDirection, declination, runway] ->
        val windDir = GeoUtils.applyDeclination(windDirection, declination)
        val headWind = WxUtils.getHeadWindComponent(windSpeed, windDir, runway * 10)
        val crossWind = WxUtils.getCrossWindComponent(windSpeed, windDir, runway * 10)
        E6bAnswer(listOf(headWind.toString(), crossWind.toString()))
    }

    private val windTriangleWind = E6bCalculator(
        key = "wind_triangle_wind",
        title = "Wind speed & direction",
        keywords = "WS WDIR wind triangle WCA",
        inputs = listOf(
            NumberInput(R.string.tas, R.string.kts, Whole, check = ::positive),
            NumberInput(R.string.gs, R.string.kts, Whole, check = ::positive),
            NumberInput(R.string.hdg, R.string.deg, Whole, check = ::checkDirection),
            NumberInput(R.string.crs, R.string.deg, Whole, check = ::checkDirection),
        ),
        outputs = listOf(
            E6bOutput(R.string.ws, R.string.kts),
            E6bOutput(R.string.wdir, R.string.deg),
            E6bOutput(R.string.wca, R.string.deg),
        ),
    ) { [tas, gs, hdgDegrees, crsDegrees] ->
        val hdg = Math.toRadians(hdgDegrees)
        val crs = Math.toRadians(crsDegrees)
        val ws = sqrt((tas - gs).pow(2.0) + 4 * tas * gs * sin((hdg - crs) / 2).pow(2.0))
        if (ws == 0.0) return@E6bCalculator E6bAnswer(listOf("0", "—", "0"))
        val wdir = crs + atan2(tas * sin(hdg - crs), tas * cos(hdg - crs) - gs)
        E6bAnswer(listOf(whole(ws), direction(wdir), directionOffset(hdg - crs)))
    }

    private val windTriangleHeading = E6bCalculator(
        key = "wind_triangle_hdg_gs",
        title = "Heading & ground speed",
        keywords = "HDG GS groundspeed wind triangle WCA",
        inputs = listOf(
            NumberInput(R.string.tas, R.string.kts, Whole, check = ::positive),
            NumberInput(R.string.ws, R.string.kts, Whole),
            NumberInput(R.string.wdir, R.string.deg, Whole, check = ::checkDirection),
            NumberInput(R.string.crs, R.string.deg, Whole, check = ::checkDirection),
        ),
        outputs = listOf(
            E6bOutput(R.string.gs, R.string.kts),
            E6bOutput(R.string.hdg, R.string.deg),
            E6bOutput(R.string.wca, R.string.deg),
        ),
    ) { [tas, ws, wdirDegrees, crsDegrees] ->
        val wdir = Math.toRadians(wdirDegrees)
        val crs = Math.toRadians(crsDegrees)
        val swc = ws / tas * sin(wdir - crs)
        if (abs(swc) > 1) {
            return@E6bCalculator E6bAnswer(listOf("", "", ""), "Course cannot be flown, wind is too strong.")
        }
        val hdg = crs + asin(swc)
        val gs = tas * sqrt(1.0 - swc.pow(2.0)) - ws * cos(wdir - crs)
        // cos(270°) is slightly negative in floating point. Equal airspeed and
        // direct crosswind can leave a tiny residual, with no forward progress.
        if (gs <= 1e-9) {
            E6bAnswer(listOf("", "", ""), "Course cannot be flown, wind is too strong.")
        } else {
            E6bAnswer(listOf(whole(gs), direction(hdg), directionOffset(hdg - crs)))
        }
    }

    private val windTriangleCourse = E6bCalculator(
        key = "wind_triangle_crs_gs",
        title = "Course & ground speed",
        keywords = "CRS GS groundspeed wind triangle WCA",
        inputs = listOf(
            NumberInput(R.string.tas, R.string.kts, Whole, check = ::positive),
            NumberInput(R.string.ws, R.string.kts, Whole),
            NumberInput(R.string.wdir, R.string.deg, Whole, check = ::checkDirection),
            NumberInput(R.string.hdg, R.string.deg, Whole, check = ::checkDirection),
        ),
        outputs = listOf(
            E6bOutput(R.string.gs, R.string.kts),
            E6bOutput(R.string.crs, R.string.deg),
            E6bOutput(R.string.wca, R.string.deg),
        ),
    ) { [tas, ws, wdirDegrees, hdgDegrees] ->
        val wdir = Math.toRadians(wdirDegrees)
        val hdg = Math.toRadians(hdgDegrees)
        val gs = sqrt(ws.pow(2.0) + tas.pow(2.0) - 2 * ws * tas * cos(hdg - wdir))
        if (gs == 0.0) {
            return@E6bCalculator E6bAnswer(listOf("", "", ""), "No ground movement. Course is undefined.")
        }
        val wca = atan2(ws * sin(hdg - wdir), tas - ws * cos(hdg - wdir))
        val crs = (hdg + wca) % (2 * Math.PI)
        E6bAnswer(listOf(whole(gs), direction(crs), directionOffset(hdg - crs)))
    }

    // Time, speed and distance

    private val flightTime = E6bCalculator(
        key = "tsd_time",
        title = "Flight time",
        keywords = "ETE",
        inputs = listOf(
            NumberInput(R.string.gs, R.string.kts, Decimal, check = ::positive),
            NumberInput(R.string.distance_flown, R.string.nm, Decimal),
        ),
        outputs = listOf(E6bOutput(R.string.flight_time, R.string.min)),
    ) { [speed, distance] ->
        E6bAnswer(listOf(whole(distance * 60 / speed)))
    }

    private val groundSpeed = E6bCalculator(
        key = "tsd_speed",
        title = "Ground speed",
        keywords = "GS groundspeed",
        inputs = listOf(
            NumberInput(R.string.distance_flown, R.string.nm, Decimal),
            NumberInput(R.string.time_flown, R.string.min, Decimal, check = ::positive),
        ),
        outputs = listOf(E6bOutput(R.string.gs, R.string.kts)),
    ) { [distance, time] ->
        E6bAnswer(listOf(whole(distance / (time / 60))))
    }

    private val distanceFlown = E6bCalculator(
        key = "tsd_distance",
        title = "Distance flown",
        inputs = listOf(
            NumberInput(R.string.gs, R.string.kts, Decimal),
            NumberInput(R.string.time_flown, R.string.min, Decimal),
        ),
        outputs = listOf(E6bOutput(R.string.distance_flown, R.string.nm)),
    ) { [speed, time] ->
        E6bAnswer(listOf(decimal(time / 60 * speed)))
    }

    // Fuel

    private const val FUEL_NOTE = "For fuel in pounds, use pounds per hour for the burn rate."

    private val endurance = E6bCalculator(
        key = "fuel_endurance",
        title = "Endurance",
        keywords = "flight time",
        inputs = listOf(
            NumberInput(R.string.total_fuel, R.string.gal, Decimal),
            NumberInput(R.string.burn_rate, R.string.gph, Decimal, check = ::positive),
        ),
        outputs = listOf(E6bOutput(R.string.endurance, R.string.min)),
        note = FUEL_NOTE,
    ) { [fuelTotal, fuelRate] ->
        E6bAnswer(listOf(whole(fuelTotal / (fuelRate / 60))))
    }

    private val totalFuelBurned = E6bCalculator(
        key = "fuel_total_burned",
        title = "Total fuel burn",
        keywords = "fuel burned",
        inputs = listOf(
            NumberInput(R.string.burn_rate, R.string.gph, Decimal),
            NumberInput(R.string.endurance, R.string.min, Decimal),
        ),
        outputs = listOf(E6bOutput(R.string.total_fuel, R.string.gal)),
        note = FUEL_NOTE,
    ) { [fuelRate, endurance] ->
        val gallons = decimal(endurance / 60 * fuelRate, 2).trimEnd('0').trimEnd('.')
        E6bAnswer(listOf(gallons))
    }

    private val fuelBurnRate = E6bCalculator(
        key = "fuel_burn_rate",
        title = "Fuel burn rate",
        keywords = "GPH",
        inputs = listOf(
            NumberInput(R.string.total_fuel, R.string.gal, Decimal),
            NumberInput(R.string.endurance, R.string.min, Decimal, check = ::positive),
        ),
        outputs = listOf(E6bOutput(R.string.burn_rate, R.string.gph)),
        note = FUEL_NOTE,
    ) { [fuelTotal, endurance] ->
        E6bAnswer(listOf(decimal(fuelTotal / (endurance / 60))))
    }

    private val specificRange = E6bCalculator(
        key = "fuel_specific_range",
        title = "Specific range",
        inputs = listOf(
            NumberInput(R.string.total_fuel, R.string.gal, Decimal),
            NumberInput(R.string.burn_rate, R.string.gph, Decimal, check = ::positive),
            NumberInput(R.string.gs, R.string.kts, Whole),
        ),
        outputs = listOf(E6bOutput(R.string.range, R.string.nm)),
        note = FUEL_NOTE,
    ) { [fuelTotal, fuelRate, gs] ->
        E6bAnswer(listOf(whole(fuelTotal / fuelRate * gs)))
    }

    /** Pounds per gallon of each fuel, at 15°C */
    private val fuelDensities = listOf(
        "100LL" to 6.08,
        "JP-5" to 6.76,
        "JP-8" to 6.76,
        "Jet A" to 6.84,
        "Jet A1" to 6.71,
        "Jet B" to 6.36,
    )

    private val fuelWeight = E6bCalculator(
        key = "fuel_weight",
        title = "Fuel weight",
        keywords = "100LL Jet A",
        inputs = listOf(
            ChoiceInput(R.string.fuel_type, fuelDensities),
            NumberInput(R.string.total_fuel, R.string.gal, Decimal),
        ),
        outputs = listOf(E6bOutput(R.string.total_weight, R.string.lbs)),
        note = "Estimate based on average fuel density at 15 °C (59 °F). Actual weight varies by batch and temperature.",
    ) { [density, fuelTotal] ->
        E6bAnswer(listOf(decimal(fuelTotal * density)))
    }

    // Altimetry

    private val isa = E6bCalculator(
        key = "altimetry_isa",
        title = "Standard atmosphere",
        keywords = "ISA pressure temperature",
        inputs = listOf(NumberInput(R.string.altitude, R.string.ft, Whole, check = ::checkAltitude)),
        outputs = listOf(
            E6bOutput(R.string.temperature, R.string.degC),
            E6bOutput(null, R.string.degF),
            E6bOutput(R.string.pressure, R.string.inHg),
            E6bOutput(null, R.string.mbar),
        ),
        note = "ISA temperature lapse rate is 1.9812°C/1,000 ft" +
                " or 3.56°F/1,000 ft up to tropopause (36,089 ft, 11km), then constant at" +
                " -56.5°C or -69.7°F up to 65,620 ft (20km).",
    ) { [altitude] ->
        val isaTempC = if (altitude <= WxUtils.TROPOPAUSE_FT) {
            (15.0 - 0.0019812 * altitude).toFloat()
        } else {
            -56.5f
        }
        val isaTempF = WxUtils.celsiusToFahrenheit(isaTempC)
        val isaPressureInHg = WxUtils.isaPressureInHg(altitude)
        val isaPressureMbar = isaPressureInHg * WxUtils.HG_TO_MBAR
        E6bAnswer(listOf(
            decimal(isaTempC.toDouble()),
            decimal(isaTempF.toDouble()),
            decimal(isaPressureInHg, 2),
            decimal(isaPressureMbar),
        ))
    }

    private val altitudes = E6bCalculator(
        key = "altimetry_altitudes",
        title = "Pressure & density altitude",
        keywords = "PA DA altimeter",
        inputs = listOf(
            NumberInput(R.string.elevation, R.string.ft, SignedWhole, check = ::signedAltitude),
            NumberInput(R.string.altimeter, R.string.inHg, Decimal, check = ::positive),
            NumberInput(R.string.temperature, R.string.degC, SignedDecimal, check = ::temperature),
            NumberInput(R.string.dewpoint, R.string.degC, SignedDecimal) {
                if (it.toFloat() <= -243.04f) "Outside the vapor pressure formula’s range" else null
            },
        ),
        outputs = listOf(
            E6bOutput(R.string.pa, R.string.ft),
            E6bOutput(R.string.da, R.string.ft),
        ),
        note = "At sea level on a standard day, temperature is 15°C or 59°F" +
                " and pressure is 29.92126 inHg or 1013.25 mB.",
    ) { [elevation, altimeterHg, temperatureC, dewPointC] ->
        if (dewPointC > temperatureC) {
            return@E6bCalculator E6bAnswer(listOf("", ""), "Dew point cannot exceed temperature.")
        }
        // Both altitudes depend on pressure at the field. The station pressure
        // already accounts for elevation, so do not add it to the result.
        val pressure = WxUtils.getStationPressure(altimeterHg.toFloat(), (elevation * 0.3048).toFloat())
        val dewPoint = dewPointC.toFloat()
        if (pressure <= 0 || WxUtils.getVaporPressure(dewPoint) >= WxUtils.hgToMillibar(pressure)) {
            return@E6bCalculator E6bAnswer(listOf("", ""), "Check the pressure and dew point.")
        }
        val pa = WxUtils.pressureAltitudeFeet(pressure)
        val da = WxUtils.densityAltitudeFeet(temperatureC.toFloat(), dewPoint, pressure)
        E6bAnswer(listOf(whole(pa), whole(da)))
    }

    private val trueAirspeed = E6bCalculator(
        key = "altimetry_tas",
        title = "True airspeed",
        keywords = "TAS IAS",
        inputs = listOf(
            NumberInput(R.string.ias, R.string.kts, Whole),
            NumberInput(R.string.altitude, R.string.ft, SignedWhole, check = ::signedAltitude),
            NumberInput(R.string.altimeter, R.string.inHg, Decimal, check = ::positive),
            NumberInput(R.string.temperature, R.string.degC, SignedDecimal, check = ::temperature),
        ),
        outputs = listOf(E6bOutput(R.string.tas, R.string.kts)),
        note = "Estimate only. Assumes negligible instrument, position and compressibility errors.",
    ) { [ias, altitude, altimeter, temperatureC] ->
        // Treat indicated speed as equivalent airspeed. TAS = EAS / sqrt(ρ / ρ₀).
        // Use the ISA pressure at pressure altitude and the actual temperature.
        val pa = altitude + WxUtils.pressureAltitudeFeet(altimeter.toFloat())
        if (pa > 65620) {
            return@E6bCalculator E6bAnswer(listOf(""), "Pressure altitude is above 65,620 ft.")
        }
        val pressureRatio = WxUtils.isaPressureInHg(pa) / WxUtils.ISA_PRESSURE_HG
        val densityRatio = pressureRatio * 288.15 / (temperatureC + 273.15)
        E6bAnswer(listOf(whole(ias / sqrt(densityRatio))))
    }

    private val machNumber = E6bCalculator(
        key = "altimetry_mach",
        title = "Mach number",
        inputs = listOf(
            NumberInput(R.string.tas, R.string.kts, Whole),
            NumberInput(R.string.oat, R.string.degC, SignedDecimal, check = ::temperature),
        ),
        outputs = listOf(E6bOutput(R.string.mach, null)),
        note = "The speed of sound depends on outside air temperature.",
    ) { [tas, oat] ->
        E6bAnswer(listOf(decimal(tas / (38.967854 * sqrt(oat + 273.15)), 2)))
    }

    private val outsideAirTemperature = E6bCalculator(
        key = "altimetry_oat",
        title = "Outside air temperature",
        keywords = "OAT IAT",
        inputs = listOf(
            NumberInput(R.string.iat, R.string.degC, SignedDecimal, check = ::temperature),
            NumberInput(R.string.recovery_factor, null, Decimal, initial = "0.95") {
                if (it > 1) "Enter a factor between 0 and 1" else null
            },
            NumberInput(R.string.tas, R.string.kts, Whole),
        ),
        outputs = listOf(E6bOutput(R.string.oat, R.string.degC)),
        note = "The recovery factor depends on installation, and is usually" +
                " in the range of 0.95 to 1.0, but can be as low as 0.7.",
    ) { [iat, k, tas] ->
        val oat = iat - k * tas.pow(2.0) / 7592
        if (oat <= -273.15) E6bAnswer(listOf(""), "Check the temperature and airspeed.")
        else E6bAnswer(listOf(decimal(oat)))
    }

    private val trueAltitude = E6bCalculator(
        key = "altimetry_ta",
        title = "True altitude",
        keywords = "TA",
        inputs = listOf(
            NumberInput(R.string.ia, R.string.ft, SignedWhole, check = ::signedAltitude),
            NumberInput(R.string.oat, R.string.degC, SignedDecimal, check = ::temperature),
            NumberInput(R.string.station_altitude, R.string.ft, SignedDecimal),
        ),
        outputs = listOf(E6bOutput(R.string.ta, R.string.ft)),
        note = "Use the altitude of the station reporting the altimeter setting.",
    ) { [ia, oat, stationAltitude] ->
        val isaTempC = if (ia <= 36089.24) 15.0 - 0.0019812 * ia else -56.5
        E6bAnswer(listOf(whole(ia + (ia - stationAltitude) * (oat - isaTempC) / (273.15 + oat))))
    }

    // Climb and descent

    private const val FEET_PER_NM = 1852.0 / 0.3048
    val climbRate = climbCalculator(percent = false)
    val climbPercent = climbCalculator(percent = true)

    private fun climbCalculator(percent: Boolean) = E6bCalculator(
        key = "climb_rate",
        title = "Required climb rate",
        keywords = "gradient rate of climb ROC",
        inputs = listOf(
            NumberInput(R.string.climb_grad, if (percent) R.string.pct else R.string.ftpnm, Decimal),
            NumberInput(R.string.gs, R.string.kts, Whole, check = ::positive),
        ),
        outputs = listOf(
            E6bOutput(R.string.climb_rate, R.string.ftpmin),
            E6bOutput(R.string.climb_grad, if (percent) R.string.ftpnm else R.string.pct),
        ),
        note = "Use ground speed and the departure procedure’s climb gradient.",
    ) { [climbGrad, gs] ->
        val feetPerMile = if (percent) climbGrad / 100 * FEET_PER_NM else climbGrad
        val equivalent = if (percent) decimal(feetPerMile) else decimal(feetPerMile / FEET_PER_NM * 100, 2)
        E6bAnswer(listOf(whole(feetPerMile * gs / 60), equivalent))
    }

    private val descentRate = E6bCalculator(
        key = "descent_rate",
        title = "Required descent rate",
        keywords = "rate of descent ROD",
        inputs = listOf(
            NumberInput(R.string.initial_alt, R.string.ft, SignedWhole),
            NumberInput(R.string.crossing_alt, R.string.ft, SignedWhole),
            NumberInput(R.string.gs, R.string.kts, Whole, check = ::positive),
            NumberInput(R.string.fix_dist, R.string.nm, Decimal, check = ::positive),
        ),
        outputs = listOf(E6bOutput(R.string.descent_rate, R.string.ftpmin)),
        note = "Rate needed to reach the crossing altitude at the fix.",
    ) { [initAlt, crossAlt, gs, fixDist] ->
        E6bAnswer(listOf(whole((initAlt - crossAlt) / (fixDist / gs * 60))))
    }

    private val topOfDescent = E6bCalculator(
        key = "top_of_descent",
        title = "Top of descent",
        keywords = "TOD",
        inputs = listOf(
            NumberInput(R.string.initial_alt, R.string.ft, SignedWhole),
            NumberInput(R.string.desired_alt, R.string.ft, SignedWhole),
            NumberInput(R.string.gs, R.string.kts, Whole, check = ::positive),
            NumberInput(R.string.descent_rate, R.string.ftpmin, Whole, check = ::positive),
        ),
        outputs = listOf(E6bOutput(R.string.distance, R.string.nm)),
        note = "Find the distance at which to start the descent to arrive at the" +
                " destination at the desired altitude.",
    ) { [initAlt, desiredAlt, gs, descentRate] ->
        if (desiredAlt > initAlt) E6bAnswer(listOf(""), "Desired altitude is above the initial altitude.")
        else E6bAnswer(listOf(decimal(gs * ((initAlt - desiredAlt) / (descentRate * 60)))))
    }

    // Menus

    val main = E6bMenu(
        key = "main",
        title = "E6B Computer",
        entries = listOf(
            E6bMenu(
                key = "wind",
                title = "Wind",
                icon = R.drawable.ic_outline_air_40,
                entries = listOf(crossWind, windTriangleWind, windTriangleHeading, windTriangleCourse),
            ),
            E6bMenu(
                key = "time_speed_distance",
                title = "Time, speed & distance",
                icon = R.drawable.ic_outline_access_time_40,
                entries = listOf(flightTime, groundSpeed, distanceFlown),
            ),
            E6bMenu(
                key = "fuel",
                title = "Fuel",
                icon = R.drawable.ic_outline_local_gas_station_40,
                entries = listOf(endurance, totalFuelBurned, fuelBurnRate, specificRange, fuelWeight),
            ),
            E6bMenu(
                key = "altimetry",
                title = "Altimetry",
                icon = R.drawable.ic_outline_speed_40,
                entries = listOf(
                    isa, altitudes, trueAirspeed, machNumber, outsideAirTemperature, trueAltitude,
                ),
            ),
            E6bMenu(
                key = "climb_descent",
                title = "Climb & descent",
                icon = R.drawable.ic_outline_flight_takeoff_40,
                entries = listOf(climbRate, descentRate, topOfDescent),
            ),
            E6bUnitConverter(
                key = "unit_conversions",
                title = "Unit conversions",
                keywords = "length mass pressure speed temperature volume convert knots miles gallons",
                icon = R.drawable.ic_outline_measure_40,
            ),
        ),
    )

    val groups = main.entries.filterIsInstance<E6bMenu>()
    val converter = main.entries.filterIsInstance<E6bUnitConverter>().single()

    private val byKey = mutableMapOf<String, E6bEntry>()
    private val menuByKey = mutableMapOf<String, E6bMenu>()

    init {
        fun add(entry: E6bEntry, menu: E6bMenu?) {
            byKey[entry.key] = entry
            menu?.let { menuByKey[entry.key] = it }
            if (entry is E6bMenu) entry.entries.forEach { add(it, entry) }
        }
        add(main, null)
    }

    /** Top-level matches include all calculators in a matching category. */
    fun matches(entry: E6bEntry, query: String): Boolean {
        if (query.isBlank()) return true
        val words = listOfNotNull(entry.title, entry.keywords, menuOf(entry.key)?.title).joinToString(" ")
        return query.trim().split(' ').all { words.contains(it, ignoreCase = true) }
    }

    /** The menu or calculator with [key] */
    fun find(key: String?): E6bEntry? = key?.let(byKey::get)

    /** The menu that lists the entry with [key] */
    fun menuOf(key: String?): E6bMenu? = key?.let(menuByKey::get)
}
