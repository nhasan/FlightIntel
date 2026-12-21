/*
 * FlightIntel for Pilots
 *
 * Copyright 2012-2026 Nadeem Hasan <nhasan@nadmm.com>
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

import android.annotation.SuppressLint
import android.database.Cursor
import android.database.sqlite.SQLiteQueryBuilder
import android.location.Location
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import androidx.core.view.isNotEmpty
import androidx.lifecycle.lifecycleScope
import com.nadmm.airports.data.DatabaseManager
import com.nadmm.airports.data.DatabaseManager.Airports
import com.nadmm.airports.data.DatabaseManager.Awos1
import com.nadmm.airports.data.DatabaseManager.Awos2
import com.nadmm.airports.data.DatabaseManager.Wxs
import com.nadmm.airports.databinding.DetailRowItem2Binding
import com.nadmm.airports.databinding.MetarDetailViewBinding
import com.nadmm.airports.utils.FormatUtils.formatAltimeter
import com.nadmm.airports.utils.FormatUtils.formatDegrees
import com.nadmm.airports.utils.FormatUtils.formatFeet
import com.nadmm.airports.utils.FormatUtils.formatFeetAgl
import com.nadmm.airports.utils.FormatUtils.formatNumber
import com.nadmm.airports.utils.FormatUtils.formatTemperature
import com.nadmm.airports.utils.GeoUtils
import com.nadmm.airports.utils.TimeUtils
import com.nadmm.airports.utils.UiUtils.setTextViewDrawable
import com.nadmm.airports.utils.UiUtils.showToast
import com.nadmm.airports.utils.WxUtils.getCeiling
import com.nadmm.airports.utils.WxUtils.getDensityAltitude
import com.nadmm.airports.utils.WxUtils.getPressureAltitude
import com.nadmm.airports.utils.WxUtils.getRelativeHumidity
import com.nadmm.airports.utils.WxUtils.getWindBarbDrawable
import com.nadmm.airports.utils.WxUtils.showColorizedDrawable
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Calendar
import java.util.Locale
import java.util.TimeZone
import kotlin.math.roundToInt

class MetarFragment : WxFragmentBase(NoaaService.ACTION_GET_METAR) {
    private var location: Location? = null
    private var _binding: MetarDetailViewBinding? = null
    private val binding get() = _binding!!
    private var lastMetar = Metar()
    // The station's header and remarks, filled once per view: they do not
    // change, and refilling them on each return to the tab made it blink
    private var stationShown = false
    // The station's own remarks, shown above each METAR's flags
    private var stationRemarks: List<String> = emptyList()

    override fun onCreateView(
        inflater: LayoutInflater, container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View? {
        _binding = MetarDetailViewBinding.inflate(inflater, container, false)
        return createContentView(binding.root)
    }

    override fun onResume() {
        super.onResume()

        fetchMetar()
    }

    override fun onDestroyView() {
        super.onDestroyView()
        stationShown = false
        // The new view starts empty, so the next METAR must be drawn
        lastMetar = Metar()
        _binding = null
    }

    override fun isRefreshable() = true

    override fun requestDataRefresh() = fetchMetar(true)

    override fun processResult(result: NoaaService.Result) {
        val type = result.type
        if (NoaaService.TYPE_TEXT == type) {
            val metar = getResultObject(result, Metar::class.java)
            if (metar.stationId != arguments?.getString(NoaaService.STATION_ID)) return
            // Show the first result even when no report is available. Keep a good
            // report visible during a failed refresh or on returning to this tab.
            if (!lastMetar.isValid || metar.observationTime > lastMetar.observationTime
                || (metar.observationTime == lastMetar.observationTime
                    && metar.fetchTime > lastMetar.fetchTime)) {
                lastMetar = metar
                showMetar(metar)
            }
            isRefreshing = false
        }
    }

    private fun fetchMetar(refresh: Boolean = false) {
        arguments?.let {
            val stationId = it.getString(NoaaService.STATION_ID) ?: return
            if (stationShown) {
                MetarService.startService(requireActivity(), stationId, refresh)
                return
            }
            viewLifecycleOwner.lifecycleScope.launch {
                val result = withContext(Dispatchers.IO) {
                    doQuery(stationId)
                }
                fetchMetar(result, refresh)
            }
        }
    }

    private fun fetchMetar(result: Array<Cursor?>, refresh: Boolean) {
        val wxs = result[0]
        if (wxs?.moveToFirst() == true) {
            location = Location("").apply {
                latitude = wxs.getDouble(wxs.getColumnIndexOrThrow(Wxs.STATION_LATITUDE_DEGREES))
                longitude = wxs.getDouble(wxs.getColumnIndexOrThrow(Wxs.STATION_LONGITUDE_DEGREES))
            }

            // Remarks, shown with each METAR's flags
            stationRemarks = buildList {
                result[2]?.let { rmk ->
                    if (rmk.moveToFirst()) {
                        do {
                            add(rmk.getString(rmk.getColumnIndexOrThrow(Awos2.WX_STATION_REMARKS)))
                        } while (rmk.moveToNext())
                    }
                }
            }

            stationShown = true
            val stationId = arguments?.getString(NoaaService.STATION_ID) ?: return
            MetarService.startService(requireActivity(), stationId, refresh)
        } else {
            showToast(
                requireActivity().applicationContext,
                "Unable to get weather station info"
            )
            requireActivity().finish()
        }
        for (c in result) {
            c?.close()
        }
    }

    private fun doQuery(stationId: String): Array<Cursor?> {
        val cursors = arrayOfNulls<Cursor>(3)
        val db = activityBase.getDatabase(DatabaseManager.DB_FADDS)
        var builder = SQLiteQueryBuilder()
        builder.tables = Wxs.TABLE_NAME
        var c = builder.query(
            db,
            arrayOf("*"),
            Wxs.STATION_ID + "=?",
            arrayOf(stationId),
            null,
            null,
            null,
            null
        )
        cursors[0] = c
        val wxColumns = arrayOf(
            Awos1.WX_SENSOR_IDENT,
            Awos1.WX_SENSOR_TYPE,
            Awos1.STATION_FREQUENCY,
            Awos1.SECOND_STATION_FREQUENCY,
            Awos1.STATION_PHONE_NUMBER,
            Airports.ASSOC_CITY,
            Airports.ASSOC_STATE
        )
        builder = SQLiteQueryBuilder()
        builder.tables = (Airports.TABLE_NAME + " a"
                + " LEFT JOIN " + Awos1.TABLE_NAME + " w"
                + " ON a." + Airports.FAA_CODE + " = w." + Awos1.WX_SENSOR_IDENT)
        var selection =
            "a." + Airports.ICAO_CODE + "=? AND w." + Awos1.COMMISSIONING_STATUS + "='Y'"
        c = builder.query(
            db, wxColumns, selection, arrayOf(stationId),
            null, null, null
        )
        cursors[1] = c
        if (c.moveToFirst()) {
            val sensorId = c.getString(c.getColumnIndexOrThrow(Awos1.WX_SENSOR_IDENT))
            val sensorType = c.getString(c.getColumnIndexOrThrow(Awos1.WX_SENSOR_TYPE))
            builder = SQLiteQueryBuilder()
            builder.tables = Awos2.TABLE_NAME
            selection = String.format(
                "%s=? AND %s=?",
                Awos2.WX_SENSOR_IDENT, Awos2.WX_SENSOR_TYPE
            )
            c = builder.query(
                db, arrayOf(Awos2.WX_STATION_REMARKS),
                selection, arrayOf(sensorId, sensorType), null, null, null
            )
            cursors[2] = c
        }
        return cursors
    }

    @SuppressLint("SetTextI18n")
    private fun showMetar(metar: Metar) {
        binding.apply {
            wxStatusLayout.removeAllViews()
            if (!metar.isValid) {
                wxStatusLayout.visibility = View.VISIBLE
                statusMsg.visibility = View.VISIBLE
                statusMsg.text = "Unable to get METAR for this location"
                addRow(wxStatusLayout, "This could be due to the following reasons:")
                addBulletedRow(wxStatusLayout, "Network connection is not available")
                addBulletedRow(wxStatusLayout, "AWS does not publish METAR for this station")
                addBulletedRow(wxStatusLayout, "Station is currently out of service")
                addBulletedRow(wxStatusLayout, "Station has not updated the METAR for more than 3 hours")
                wxDetailLayout.visibility = View.GONE
                setFragmentContentShown(true)
                return
            } else {
                statusMsg.visibility = View.GONE
                wxStatusLayout.visibility = View.GONE
                wxDetailLayout.visibility = View.VISIBLE
            }
            // The station header above the tabs shows the flight category
            (activity as? WxDetailActivity)?.showFlightCategory(metar.flightCategory)
            wxReportNote.text = "Observed ${TimeUtils.formatElapsedTime(metar.observationTime)}"
            wxRawMetar.text = metar.rawText

            // Winds
            wxWindLayout.removeAllViews()
            if (metar.windSpeedKnots < Int.MAX_VALUE) {
                showWindInfo(wxWindLayout, metar)
            }
            wxWindLayout.visibility = if (wxWindLayout.isNotEmpty()) View.VISIBLE else View.GONE
            wxWindLabel.visibility = wxWindLayout.visibility

            // Visibility
            wxVisLayout.removeAllViews()
            if (metar.visibilitySM < Float.MAX_VALUE) {
                if (metar.flags.contains(MetarFlag.AUTOMATED_STATION) && metar.visibilitySM >= 10f) {
                    addRow(wxVisLayout, "10+ statute miles horizontal")
                } else {
                    addRow(
                        wxVisLayout, String.format(
                            "%s statute miles horizontal",
                            formatNumber(metar.visibilitySM)
                        )
                    )
                }
                if (metar.vertVisibilityFeet < Int.MAX_VALUE) {
                    addRow(
                        wxVisLayout, String.format(
                            "%s vertical",
                            formatFeetAgl(metar.vertVisibilityFeet.toFloat())
                        )
                    )
                }
            }
            wxVisLabel.visibility = if (wxVisLayout.isNotEmpty()) View.VISIBLE else View.GONE
            wxVisLayout.visibility = wxVisLabel.visibility

            // Weather
            wxWeatherLayout.removeAllViews()
            for (wx in metar.wxList) {
                addWeatherRow(wxWeatherLayout, wx, metar.flightCategory)
            }
            if (metar.weatherPhenomena.contains(WeatherPhenomenon.LIGHTNING)) {
                addRow(wxWeatherLayout, WeatherPhenomenon.LIGHTNING.toString())
            }
            wxWeatherLayout.visibility = if (wxWeatherLayout.isNotEmpty()) View.VISIBLE else View.GONE
            wxWeatherLabel.visibility = wxWeatherLayout.visibility

            // Sky Condition
            wxSkyCondLayout.removeAllViews()
            if (metar.skyConditions.isNotEmpty()) {
                val ceiling = getCeiling(metar.skyConditions)
                if (!listOf("NSC", "OVX").contains(ceiling.skyCover)) {
                    addRow(wxSkyCondLayout, "Ceiling is " + formatFeetAgl(ceiling.cloudBaseAGL.toFloat()))
                }
                for (sky in metar.skyConditions) {
                    addSkyConditionRow(wxSkyCondLayout, sky, metar.flightCategory)
                }
            }
            wxSkyCondLayout.visibility = if (wxSkyCondLayout.isNotEmpty()) View.VISIBLE else View.GONE
            wxSkyCondLabel.visibility = wxSkyCondLayout.visibility

            // Temperature
            wxTempLayout.removeAllViews()
            if (metar.tempCelsius < Float.MAX_VALUE && metar.dewpointCelsius < Float.MAX_VALUE) {
                addRow(wxTempLayout, "Temperature", formatTemperature(metar.tempCelsius))
                if (metar.dewpointCelsius < Float.MAX_VALUE) {
                    addRow(wxTempLayout, "Dew point", formatTemperature(metar.dewpointCelsius))
                    addRow(
                        wxTempLayout, "Relative humidity",
                        String.format(Locale.US, "%.0f%%", getRelativeHumidity(metar))
                    )
                    val denAlt = getDensityAltitude(metar).toLong()
                    addRow(wxTempLayout, "Density altitude", formatFeet(denAlt.toFloat()))
                } else {
                    addRow(wxTempLayout, "Dew point", "n/a")
                }
                if (metar.maxTempCelsiusLast6Hours < Float.MAX_VALUE) {
                    addRow(wxTempLayout, "6-hr max", formatTemperature(metar.maxTempCelsiusLast6Hours))
                }
                if (metar.minTempCelsiusLast6Hours < Float.MAX_VALUE) {
                    addRow(wxTempLayout, "6-hr min", formatTemperature(metar.minTempCelsiusLast6Hours))
                }
                if (metar.maxTempCelsiusLast24Hours < Float.MAX_VALUE) {
                    addRow(wxTempLayout, "24-hr max", formatTemperature(metar.maxTempCelsiusLast24Hours))
                }
                if (metar.minTempCelsiusLast24Hours < Float.MAX_VALUE) {
                    addRow(wxTempLayout, "24-hr min", formatTemperature(metar.minTempCelsiusLast24Hours))
                }
            }
            wxTempLayout.visibility = if (wxTempLayout.isNotEmpty()) View.VISIBLE else View.GONE
            wxTempLabel.visibility = wxTempLayout.visibility

            // Pressure
            wxPressureLayout.removeAllViews()
            if (metar.altimeterHg < Float.MAX_VALUE) {
                addRow(wxPressureLayout, "Altimeter", formatAltimeter(metar.altimeterHg))
                if (metar.seaLevelPressureMb < Float.MAX_VALUE) {
                    val slp = formatNumber(metar.seaLevelPressureMb)
                    addRow(wxPressureLayout, "Sea level pressure", "$slp mb")
                }
                val presAlt = getPressureAltitude(metar).toLong()
                addRow(wxPressureLayout, "Pressure altitude", formatFeet(presAlt.toFloat()))
                if (metar.pressureTend3HrMb < Float.MAX_VALUE) {
                    addRow(
                        wxPressureLayout, "3-hr tendency",
                        String.format(Locale.US, "%+.2f mb", metar.pressureTend3HrMb)
                    )
                }
                if (metar.weatherPhenomena.contains(WeatherPhenomenon.PRESSURE_FALLING_RAPIDLY)) {
                    addRow(wxPressureLayout, WeatherPhenomenon.PRESSURE_FALLING_RAPIDLY.toString())
                }
                if (metar.weatherPhenomena.contains(WeatherPhenomenon.PRESSURE_RISING_RAPIDLY)) {
                    addRow(wxPressureLayout, WeatherPhenomenon.PRESSURE_RISING_RAPIDLY.toString())
                }
            }
            wxPressureLayout.visibility = if (wxPressureLayout.isNotEmpty()) View.VISIBLE else View.GONE
            wxPressureLabel.visibility = wxPressureLayout.visibility

            // Precipitation
            wxPrecipLayout.removeAllViews()
            if (metar.precipInches < Float.MAX_VALUE) {
                addRow(
                    wxPrecipLayout, "1-hr precipitation",
                    String.format(Locale.US, "%.2f\"", metar.precipInches)
                )
            }
            if (metar.precip3HrInches < Float.MAX_VALUE) {
                addRow(
                    wxPrecipLayout, "3-hr precipitation",
                    String.format(Locale.US, "%.2f\"", metar.precip3HrInches)
                )
            }
            if (metar.precip6HrInches < Float.MAX_VALUE) {
                addRow(
                    wxPrecipLayout, "6-hr precipitation",
                    String.format(Locale.US, "%.2f\"", metar.precip6HrInches)
                )
            }
            if (metar.precip24HrInches < Float.MAX_VALUE) {
                addRow(
                    wxPrecipLayout, "24-hr precipitation",
                    String.format(Locale.US, "%.2f\"", metar.precip24HrInches)
                )
            }
            if (metar.snowInches < Float.MAX_VALUE) {
                addRow(wxPrecipLayout, "Snow depth", String.format(Locale.US, "%.0f\"", metar.snowInches))
            }
            if (metar.weatherPhenomena.contains(WeatherPhenomenon.SNOW_INCREASING_RAPIDLY)) {
                addRow(wxPrecipLayout, WeatherPhenomenon.SNOW_INCREASING_RAPIDLY.toString())
            }
            wxPrecipLayout.visibility = if (wxPrecipLayout.isNotEmpty()) View.VISIBLE else View.GONE
            wxPrecipLabel.visibility = wxPrecipLayout.visibility

            // Remarks: the station's, then this METAR's flags, afresh each time
            // so a refresh doesn't add the flags again
            wxRemarksLayout.removeAllViews()
            for (remark in stationRemarks) {
                addBulletedRow(wxRemarksLayout, remark)
            }
            for (flag in metar.flags) {
                addBulletedRow(wxRemarksLayout, flag.toString())
            }
            getPeakWindRemark(metar)?.let { addBulletedRow(wxRemarksLayout, it) }
            wxRemarksLayout.visibility = if (wxRemarksLayout.isNotEmpty()) View.VISIBLE else View.GONE
            wxRemarksLabel.visibility = wxRemarksLayout.visibility

            // Fetch time
            val fetched = TimeUtils.formatDateTime(activityBase, metar.fetchTime)
            wxFetchTime.text = "Fetched on $fetched"
            wxFetchTime.visibility = View.VISIBLE
        }
        setFragmentContentShown(true)
    }

    private fun getWindsDescription(metar: Metar): String {
        val s = StringBuilder()
        if (metar.windSpeedKnots == 0) {
            s.append("Winds are calm")
        } else {
            when (metar.windDirDegrees) {
                0 -> s.append("Winds variable at ${metar.windSpeedKnots} kt")
                in 1..360 -> {
                    val card = GeoUtils.getCardinalDirection(metar.windDirDegrees.toFloat())
                    val dir = formatDegrees(metar.windDirDegrees)
                    s.append("From $card ($dir true) at ${metar.windSpeedKnots} kt")
                }
                else -> s.append("Wind speed ${metar.windSpeedKnots} kt")
            }
            if (metar.windGustKnots < Int.MAX_VALUE)
                s.append(" gusting to ${metar.windGustKnots} kt")
            // The peak wind is in the remarks, with its direction and time
        }
        return s.toString()
    }

    /**
     * The peak wind since the last hourly report, from its PK WND remark, such
     * as "Peak wind from WSW (250° true) at 26 kt at 1620Z", or null without one.
     */
    private fun getPeakWindRemark(metar: Metar): String? {
        if (metar.windPeakKnots == Int.MAX_VALUE || metar.windPeakDirDegrees == Int.MAX_VALUE) return null
        val card = GeoUtils.getCardinalDirection(metar.windPeakDirDegrees.toFloat())
        val dir = formatDegrees(metar.windPeakDirDegrees)
        // Given as minutes alone, it's within the observation's hour
        val hour = metar.windPeakHour.takeIf { it >= 0 }
            ?: Calendar.getInstance(TimeZone.getTimeZone("UTC"))
                .apply { timeInMillis = metar.observationTime }.get(Calendar.HOUR_OF_DAY)
        return String.format(Locale.US, "Peak wind from %s (%s true) at %d kt at %02d%02dZ",
            card, dir, metar.windPeakKnots, hour, metar.windPeakMinute)
    }

    private fun showWindInfo(layout: LinearLayout, metar: Metar) {
        val row = addRow(layout, getWindsDescription(metar))
        DetailRowItem2Binding.bind(row).apply {
            if (metar.windDirDegrees in 1..360) {
                val declination = location?.let { GeoUtils.getMagneticDeclination(it) } ?: 0F
                val wind = getWindBarbDrawable(requireContext(), metar, declination)
                setTextViewDrawable(itemLabel, wind)
            }
            if (metar.windGustKnots < Int.MAX_VALUE) {
                val gustFactor = (metar.windGustKnots - metar.windSpeedKnots).toDouble()
                addRow(layout, "Add ${(gustFactor / 2).roundToInt()} kt to your normal approach speed")
            }
            if (metar.weatherPhenomena.contains(WeatherPhenomenon.WIND_SHIFT)) {
                val sb = StringBuilder()
                sb.append("Wind shift of 45\u00B0 or more detected during past hour")
                if (metar.weatherPhenomena.contains(WeatherPhenomenon.PRESSURE_FALLING_RAPIDLY)) {
                    sb.append(" due to frontal passage")
                }
                addRow(layout, sb.toString())
            }
        }
    }

    private fun addSkyConditionRow(layout: LinearLayout, sky: SkyCondition, flightCategory: String) {
        val row = addRow(layout, sky.toString())
        DetailRowItem2Binding.bind(row).apply {
            showColorizedDrawable(itemLabel, flightCategory, sky.drawable)
        }
    }

    private fun addWeatherRow(layout: LinearLayout, wx: WxSymbol, flightCategory: String) {
        val row = addRow(layout, wx.toString())
        if (wx.drawable != 0) {
            DetailRowItem2Binding.bind(row).apply {
                showColorizedDrawable(itemLabel, flightCategory, wx.drawable)
            }
        }
    }
}
