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
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

/** The E6B's menus and calculators */
object E6bMenus {

    private fun checkDirection(value: Double) =
        if (value == 0.0 || value > 360) "Valid values: 1 to 360" else null

    private fun checkDeclination(value: Double) =
        if (value < -45 || value > 45) "Valid values: -45 to +45" else null

    private fun checkAltitude(value: Double) =
        if (value < 0 || value > 65620) "Valid values: 0 to 65,620" else null

    private fun checkRunway(value: Double) =
        if (value < 1 || value > 36) "Valid values: 1 to 36" else null

    // Wind

    private val crossWind = E6bCalculator(
        key = "cross_wind",
        title = "Crosswind and Headwind",
        summary = "Cross wind and head wind for a runway",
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
    ) { [windSpeed, windDirection, declination, runway] ->
        val windDir = GeoUtils.applyDeclination(windDirection, declination)
        val headWind = WxUtils.getHeadWindComponent(windSpeed, windDir, runway * 10)
        val crossWind = WxUtils.getCrossWindComponent(windSpeed, windDir, runway * 10)
        val message = when {
            headWind > 0 && crossWind > 0 -> "Right quartering cross wind with head wind"
            headWind > 0 && crossWind < 0 -> "Left quartering cross wind with head wind"
            headWind > 0 -> "Head wind only, no cross wind"
            headWind == 0 && crossWind > 0 -> "Right cross wind only, no head wind"
            headWind == 0 && crossWind < 0 -> "Left cross wind only, no head wind"
            headWind < 0 && crossWind < 0 -> "Left quartering cross wind with tail wind"
            headWind < 0 && crossWind > 0 -> "Right quartering cross wind with tail wind"
            headWind < 0 -> "Tail wind only, no cross wind"
            else -> "Winds calm"
        }
        E6bAnswer(listOf(headWind.toString(), crossWind.toString()), message)
    }

    private val windTriangleWind = E6bCalculator(
        key = "wind_triangle_wind",
        title = "Find Wind Speed and Direction",
        summary = "WS and WDIR using Wind Triangle",
        inputs = listOf(
            NumberInput(R.string.tas, R.string.kts, Whole),
            NumberInput(R.string.gs, R.string.kts, Whole),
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
        val wdir = crs + atan2(tas * sin(hdg - crs), tas * cos(hdg - crs) - gs)
        E6bAnswer(listOf(whole(ws), direction(wdir), directionOffset(hdg - crs)))
    }

    private val windTriangleHeading = E6bCalculator(
        key = "wind_triangle_hdg_gs",
        title = "Find Heading and Ground Speed",
        summary = "HDG and GS using Wind Triangle",
        inputs = listOf(
            NumberInput(R.string.tas, R.string.kts, Whole),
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
        val hdg = crs + asin(swc)
        val gs = tas * sqrt(1.0 - swc.pow(2.0)) - ws * cos(wdir - crs)
        if (gs <= 0 || abs(swc) > 1) {
            E6bAnswer(listOf("", "", ""), "Course cannot be flown, wind is too strong.")
        } else {
            E6bAnswer(listOf(whole(gs), direction(hdg), directionOffset(hdg - crs)))
        }
    }

    private val windTriangleCourse = E6bCalculator(
        key = "wind_triangle_crs_gs",
        title = "Find Course and Ground Speed",
        summary = "CRS and GS using Wind Triangle",
        inputs = listOf(
            NumberInput(R.string.tas, R.string.kts, Whole),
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
        val wca = atan2(ws * sin(hdg - wdir), tas - ws * cos(hdg - wdir))
        val crs = (hdg + wca) % (2 * Math.PI)
        E6bAnswer(listOf(whole(gs), direction(crs), directionOffset(hdg - crs)))
    }

    // Time, speed and distance

    private val flightTime = E6bCalculator(
        key = "tsd_time",
        title = "Find Flight Time",
        summary = "Find flight time based on speed and distance",
        inputs = listOf(
            NumberInput(R.string.gs, R.string.kts, Decimal),
            NumberInput(R.string.distance_flown, R.string.nm, Decimal),
        ),
        outputs = listOf(E6bOutput(R.string.flight_time, R.string.min)),
    ) { [speed, distance] ->
        E6bAnswer(listOf(whole(distance * 60 / speed)))
    }

    private val groundSpeed = E6bCalculator(
        key = "tsd_speed",
        title = "Find Ground Speed",
        summary = "Find ground speed based on time and distance",
        inputs = listOf(
            NumberInput(R.string.distance_flown, R.string.nm, Decimal),
            NumberInput(R.string.time_flown, R.string.min, Decimal),
        ),
        outputs = listOf(E6bOutput(R.string.gs, R.string.kts)),
    ) { [distance, time] ->
        E6bAnswer(listOf(whole(distance / (time / 60))))
    }

    private val distanceFlown = E6bCalculator(
        key = "tsd_distance",
        title = "Find Distance Flown",
        summary = "Find distance flown based on time and speed",
        inputs = listOf(
            NumberInput(R.string.gs, R.string.kts, Decimal),
            NumberInput(R.string.time_flown, R.string.min, Decimal),
        ),
        outputs = listOf(E6bOutput(R.string.distance_flown, R.string.nm)),
    ) { [speed, time] ->
        E6bAnswer(listOf(decimal(time / 60 * speed)))
    }

    // Fuel

    private const val SUBSTITUTE_POUNDS = "You can directly substitute Gallons with Pounds for Jet fuel"

    private val endurance = E6bCalculator(
        key = "fuel_endurance",
        title = "Endurance",
        summary = "Find endurance in flight",
        inputs = listOf(
            NumberInput(R.string.total_fuel, R.string.gal, Decimal),
            NumberInput(R.string.burn_rate, R.string.gph, Decimal),
        ),
        outputs = listOf(E6bOutput(R.string.endurance, R.string.min)),
        note = SUBSTITUTE_POUNDS,
    ) { [fuelTotal, fuelRate] ->
        E6bAnswer(listOf(whole(fuelTotal / (fuelRate / 60))))
    }

    private val totalFuelBurned = E6bCalculator(
        key = "fuel_total_burned",
        title = "Total Fuel Burn",
        summary = "Find total fuel burned during the flight",
        inputs = listOf(
            NumberInput(R.string.burn_rate, R.string.gph, Decimal),
            NumberInput(R.string.endurance, R.string.min, Decimal),
        ),
        outputs = listOf(E6bOutput(R.string.total_fuel, R.string.gal)),
        note = SUBSTITUTE_POUNDS,
    ) { [fuelRate, endurance] ->
        E6bAnswer(listOf(whole(endurance / 60 * fuelRate)))
    }

    private val fuelBurnRate = E6bCalculator(
        key = "fuel_burn_rate",
        title = "Fuel Burn Rate",
        summary = "Find rate of fuel burn during the flight",
        inputs = listOf(
            NumberInput(R.string.total_fuel, R.string.gal, Decimal),
            NumberInput(R.string.endurance, R.string.min, Decimal),
        ),
        outputs = listOf(E6bOutput(R.string.burn_rate, R.string.gph)),
        note = SUBSTITUTE_POUNDS,
    ) { [fuelTotal, endurance] ->
        E6bAnswer(listOf(decimal(fuelTotal / (endurance / 60))))
    }

    private val specificRange = E6bCalculator(
        key = "fuel_specific_range",
        title = "Specific Range",
        summary = "Find range based on ground speed and fuel burn",
        inputs = listOf(
            NumberInput(R.string.total_fuel, R.string.gal, Whole),
            NumberInput(R.string.burn_rate, R.string.gph, Decimal),
            NumberInput(R.string.gs, R.string.kts, Whole),
        ),
        outputs = listOf(E6bOutput(R.string.range, R.string.nm)),
        note = "$SUBSTITUTE_POUNDS.",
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
        title = "Fuel Weight",
        summary = "Find weight in Pounds from Gallons",
        inputs = listOf(
            ChoiceInput(R.string.fuel_type, fuelDensities),
            NumberInput(R.string.total_fuel, R.string.gal, Whole),
        ),
        outputs = listOf(E6bOutput(R.string.total_weight, R.string.lbs)),
        note = "Fuel density used is valid at 15°C (59°F) and is an average" +
                " value. Actual weight varies and depends on the API gravity of the batch" +
                " and the ambient temperature. Use this calculator for only an estimate.",
    ) { [density, fuelTotal] ->
        E6bAnswer(listOf(decimal(fuelTotal * density)))
    }

    // Altimetry

    private val isa = E6bCalculator(
        key = "altimetry_isa",
        title = "Standard Atmosphere",
        summary = "ISA 1976 model",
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
        title = "Pressure & Density Altitude",
        summary = "Altimeter and temperature",
        inputs = listOf(
            NumberInput(R.string.elevation, R.string.ft, Whole),
            NumberInput(R.string.altimeter, R.string.inHg, Decimal),
            NumberInput(R.string.temperature, R.string.degC, SignedDecimal),
            NumberInput(R.string.dewpoint, R.string.degC, SignedDecimal),
        ),
        outputs = listOf(
            E6bOutput(R.string.pa, R.string.ft),
            E6bOutput(R.string.da, R.string.ft),
        ),
        note = "At sea level on a standard day, temperature is 15°C or 59°F" +
                " and pressure is 29.92126 inHg or 1013.25 mB.",
    ) { [elevation, altimeterHg, temperatureC, dewPointC] ->
        val altimeterMb = WxUtils.HG_TO_MBAR * altimeterHg
        val temperatureK = temperatureC + 273.16

        // Source: https://www.weather.gov/media/epz/wxcalc/pressureAltitude.pdf
        val pa = elevation + (1 - (altimeterMb / WxUtils.ISA_PRESSURE_MBAR).pow(0.190284)) * 145366.45

        // Source: https://www.weather.gov/media/epz/wxcalc/densityAltitude.pdf
        // Calculate vapor pressure first
        val e = 6.11 * 10.0.pow(7.5 * dewPointC / (237.7 + dewPointC))
        // Next, calculate virtual temperature in Kelvin
        var tv = temperatureK / (1 - (e / altimeterMb) * (1 - 0.622))
        // Convert Kelvin to Rankin to use in the next step
        tv = 9 * (tv - 273.16) / 5 + 32 + 459.69
        val da = elevation + 145366.45 * (1 - (17.326 * altimeterHg / tv).pow(0.235))
        E6bAnswer(listOf(whole(pa), whole(da)))
    }

    private val trueAirspeed = E6bCalculator(
        key = "altimetry_tas",
        title = "True Airspeed",
        summary = "True airspeed at a given altitude and temperature",
        inputs = listOf(
            NumberInput(R.string.ias, R.string.kts, Whole),
            NumberInput(R.string.altitude, R.string.ft, Whole),
            NumberInput(R.string.altimeter, R.string.inHg, Decimal),
            NumberInput(R.string.temperature, R.string.degC, SignedDecimal),
        ),
        outputs = listOf(E6bOutput(R.string.tas, R.string.kts)),
        note = "True airspeed is affected by density altitude. True airspeed" +
                " exceeds indicated airspeed as density altitude increases.",
    ) { [ias, altitude, altimeter, temperatureC] ->
        val delta = 145442.2 * (1 - (altimeter / 29.92126).pow(0.190261))
        val pa = altitude + delta
        val stdTempK = 15.0 - 0.0019812 * altitude + 273.15
        val actTempK = temperatureC + 273.15
        val da = pa + stdTempK / 0.0019812 * (1 - (stdTempK / actTempK).pow(0.234969))
        val factor = sqrt(((stdTempK - da * 0.0019812) / stdTempK).pow(1 / 0.234969))
        val tas = ias / factor
        E6bAnswer(listOf(if (tas.isFinite()) (tas.roundToInt() - 1).toString() else ""))
    }

    private val machNumber = E6bCalculator(
        key = "altimetry_mach",
        title = "Mach Number",
        summary = "Supersonic or subsonic",
        inputs = listOf(
            NumberInput(R.string.tas, R.string.kts, Whole),
            NumberInput(R.string.oat, R.string.degC, SignedDecimal),
        ),
        outputs = listOf(E6bOutput(R.string.mach, null)),
        note = "Speed of sound and hence Mach number varies directly with OAT.",
    ) { [tas, oat] ->
        E6bAnswer(listOf(decimal(tas / (38.967854 * sqrt(oat + 273.15)), 2)))
    }

    private val outsideAirTemperature = E6bCalculator(
        key = "altimetry_oat",
        title = "Outside Air Temperature",
        summary = "Also known as True Air Temperature",
        inputs = listOf(
            NumberInput(R.string.iat, R.string.degC, SignedDecimal),
            NumberInput(R.string.recovery_factor, null, Decimal, initial = "0.95"),
            NumberInput(R.string.tas, R.string.kts, Whole),
        ),
        outputs = listOf(E6bOutput(R.string.oat, R.string.degC)),
        note = "The recovery factor depends on installation, and is usually" +
                " in the range of 0.95 to 1.0, but can be as low as 0.7.",
    ) { [iat, k, tas] ->
        E6bAnswer(listOf(decimal(iat - k * tas.pow(2.0) / 7592)))
    }

    private val trueAltitude = E6bCalculator(
        key = "altimetry_ta",
        title = "True Altitude",
        summary = "True altitude at a given altitude and temperature",
        inputs = listOf(
            NumberInput(R.string.ia, R.string.ft, Whole) {
                if (it > 65620) "Valid values: 0 to 65,620" else null
            },
            NumberInput(R.string.oat, R.string.degC, SignedDecimal),
            NumberInput(R.string.station_altitude, R.string.ft, Decimal),
        ),
        outputs = listOf(E6bOutput(R.string.ta, R.string.ft)),
        note = "Use altitude of the wx station whose altimeter setting is being used.",
    ) { [ia, oat, stationAltitude] ->
        val isaTempC = if (ia <= 36089.24) 15.0 - 0.0019812 * ia else -56.5
        E6bAnswer(listOf(whole(ia + (ia - stationAltitude) * (oat - isaTempC) / (273.15 + oat))))
    }

    // Climb and descent

    private val climbRate = E6bCalculator(
        key = "climb_rate",
        title = "Required Rate of Climb",
        summary = "Minimum rate of climb on a departure procedures",
        inputs = listOf(
            NumberInput(R.string.climb_grad, R.string.ftpnm, Whole),
            NumberInput(R.string.gs, R.string.kts, Whole),
        ),
        outputs = listOf(
            E6bOutput(R.string.climb_rate, R.string.ftpmin),
            E6bOutput(R.string.climb_grad, R.string.pct),
        ),
        note = "Find the minimum required climb rate for a departure procedure",
    ) { [climbGrad, gs] ->
        E6bAnswer(listOf(whole(climbGrad * gs / 60), decimal(climbGrad / 6076.115 * 100)))
    }

    private val descentRate = E6bCalculator(
        key = "descent_rate",
        title = "Required Rate of Descent",
        summary = "Rate of descent or climb to cross a fix",
        inputs = listOf(
            NumberInput(R.string.initial_alt, R.string.ft, Whole),
            NumberInput(R.string.crossing_alt, R.string.ft, Whole),
            NumberInput(R.string.gs, R.string.kts, Whole),
            NumberInput(R.string.fix_dist, R.string.nm, Decimal),
        ),
        outputs = listOf(E6bOutput(R.string.descent_rate, R.string.ftpmin)),
        note = "Find the required rate of descent or climb to arrive at a fix." +
                " A positive values indicates descent. A negative value indicates" +
                " a climb to the crossing altitude",
    ) { [initAlt, crossAlt, gs, fixDist] ->
        E6bAnswer(listOf(whole((initAlt - crossAlt) / (fixDist / gs * 60))))
    }

    private val topOfDescent = E6bCalculator(
        key = "top_of_descent",
        title = "Top of Descent",
        summary = "Calculate how far out to begin the descent",
        inputs = listOf(
            NumberInput(R.string.initial_alt, R.string.ft, Whole),
            NumberInput(R.string.desired_alt, R.string.ft, Whole),
            NumberInput(R.string.gs, R.string.kts, Whole),
            NumberInput(R.string.descent_rate, R.string.ftpmin, Whole),
        ),
        outputs = listOf(E6bOutput(R.string.distance, R.string.nm)),
        note = "Find the distance at which to start the descent to arrive at the" +
                " destination at the desired altitude.",
    ) { [initAlt, desiredAlt, gs, descentRate] ->
        E6bAnswer(listOf(decimal(gs * ((initAlt - desiredAlt) / (descentRate * 60)))))
    }

    // Menus

    val main = E6bMenu(
        key = "main",
        title = "E6B",
        summary = "",
        entries = listOf(
            E6bMenu(
                key = "wind",
                title = "Wind Calculations",
                summary = "Cross wind, head wind and wind triangle",
                icon = R.drawable.ic_outline_air_40,
                entries = listOf(crossWind, windTriangleWind, windTriangleHeading, windTriangleCourse),
            ),
            E6bMenu(
                key = "time_speed_distance",
                title = "Time, Speed and Distance",
                summary = "Solve for time, speed and distance",
                icon = R.drawable.ic_outline_access_time_40,
                entries = listOf(flightTime, groundSpeed, distanceFlown),
            ),
            E6bMenu(
                key = "fuel",
                title = "Fuel Calculations",
                summary = "Find endurance, burn rate and fuel required",
                icon = R.drawable.ic_outline_local_gas_station_40,
                entries = listOf(endurance, totalFuelBurned, fuelBurnRate, specificRange, fuelWeight),
            ),
            E6bMenu(
                key = "altimetry",
                title = "Altimetry",
                summary = "Altimeter, altitude and the standard atmosphere",
                icon = R.drawable.ic_outline_speed_40,
                entries = listOf(
                    isa, altitudes, trueAirspeed, machNumber, outsideAirTemperature, trueAltitude,
                ),
            ),
            E6bMenu(
                key = "climb_descent",
                title = "Climb and Descent",
                summary = "Climb and descent rates",
                icon = R.drawable.ic_outline_flight_takeoff_40,
                entries = listOf(climbRate, descentRate, topOfDescent),
            ),
            E6bUnitConverter(
                key = "unit_conversions",
                title = "Unit Conversions",
                summary = "Convert between units of measurement",
                icon = R.drawable.ic_outline_measure_40,
            ),
        ),
    )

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

    /** The menu or calculator with [key] */
    fun find(key: String?): E6bEntry? = key?.let(byKey::get)

    /** The menu that lists the entry with [key] */
    fun menuOf(key: String?): E6bMenu? = key?.let(menuByKey::get)
}
