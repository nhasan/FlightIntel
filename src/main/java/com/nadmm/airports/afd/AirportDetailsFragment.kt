/*
 * FlightIntel for Pilots
 *
 * Copyright 2011-2026 Nadeem Hasan <nhasan@nadmm.com>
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

package com.nadmm.airports.afd

import android.content.ActivityNotFoundException
import android.content.Intent
import android.database.Cursor
import android.graphics.Rect
import android.location.Location
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.compose.runtime.getValue
import androidx.core.net.toUri
import androidx.core.view.isVisible
import androidx.core.widget.NestedScrollView
import androidx.fragment.app.viewModels
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.nadmm.airports.FragmentBase
import com.nadmm.airports.PreferencesActivity
import com.nadmm.airports.R
import com.nadmm.airports.WebViewActivity
import com.nadmm.airports.aeronav.AeroNavService
import com.nadmm.airports.aeronav.ClassBService
import com.nadmm.airports.aeronav.DafdService
import com.nadmm.airports.aeronav.DtppActivity
import com.nadmm.airports.data.DatabaseManager.Airports
import com.nadmm.airports.data.DatabaseManager.Companion.DB_DAFD
import com.nadmm.airports.data.DatabaseManager.Companion.DB_DTPP
import com.nadmm.airports.data.DatabaseManager.Companion.DB_FADDS
import com.nadmm.airports.data.DatabaseManager.LocationColumns
import com.nadmm.airports.data.DatabaseManager.Runways
import com.nadmm.airports.databinding.AirportDetailViewBinding
import com.nadmm.airports.datis.DatisFragment
import com.nadmm.airports.dof.NearbyObstaclesActivity
import com.nadmm.airports.notams.AirportNotamActivity
import com.nadmm.airports.tfr.TfrListActivity
import com.nadmm.airports.ui.composeView
import com.nadmm.airports.utils.ClassBUtils
import com.nadmm.airports.utils.CoroutineIntentService
import com.nadmm.airports.utils.DataUtils
import com.nadmm.airports.utils.FormatUtils
import com.nadmm.airports.utils.GeoUtils
import com.nadmm.airports.utils.NetworkUtils
import com.nadmm.airports.utils.ServiceStarter
import com.nadmm.airports.utils.SystemUtils
import com.nadmm.airports.utils.TimeUtils
import com.nadmm.airports.utils.UiUtils
import com.nadmm.airports.wx.NearbyWxActivity
import com.nadmm.airports.wx.NoaaService
import com.nadmm.airports.wx.WxDetailActivity
import java.util.TimeZone
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.filterIsInstance
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class AirportDetailsFragment : FragmentBase() {
    private val model: AirportDetailsViewModel by viewModels()
    private lateinit var mLocation: Location
    private var mDeclination = 0f
    private lateinit var mIcaoCode: String
    private var mRadius = 0
    private lateinit var mHome: String
    private lateinit var mSiteNumber: String

    private var _binding: AirportDetailViewBinding? = null
    private val binding get() = requireNotNull(_binding)

    override fun onCreateView(
        inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?,
    ): View? {
        _binding = AirportDetailViewBinding.inflate(inflater, container, false)
        return createContentView(binding.root)
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        setActionBarTitle("Airport Details", "")
        mRadius = activityBase.prefNearbyRadius
        mHome = activityBase.prefHomeAirport
        mSiteNumber = arguments?.getString(Airports.SITE_NUMBER).orEmpty()

        viewLifecycleOwner.lifecycleScope.launch(Dispatchers.IO) {
            // Only the remaining view-based sections need the airport cursor. Close it on cancellation too.
            getAirportDetails(mSiteNumber).use { airport ->
                if (airport == null) {
                    withContext(Dispatchers.Main) {
                        setContentMsg("Airport details unavailable.")
                        setFragmentContentShown(true)
                    }
                    return@launch
                }
                val data = getDatabase(DB_FADDS).airportDetails(
                    airport, mRadius, mHome, getDatabase(DB_DTPP), getDatabase(DB_DAFD),
                )
                withContext(Dispatchers.Main) { showDetails(airport, data) }
            }
        }

        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                launch { model.messages.collect { UiUtils.showToast(requireContext(), it) } }
                launch {
                    CoroutineIntentService.Events.events.filterIsInstance<DafdService.Result>()
                        .filter { it.action == AeroNavService.ACTION_GET_AFD && it.path.isNotEmpty() }
                        .collect { SystemUtils.startPDFViewer(requireContext(), it.path) }
                }
                launch {
                    CoroutineIntentService.Events.events.filterIsInstance<ClassBService.Result>()
                        .filter { it.action == ClassBService.ACTION_GET_CLASSB_GRAPHIC }.collect { result ->
                            result.path?.takeIf(String::isNotEmpty)?.let { SystemUtils.startPDFViewer(requireContext(), it) }
                        }
                }
            }
        }
    }

    override fun onDestroyView() {
        _binding = null
        super.onDestroyView()
    }

    override fun isRefreshable() = true

    override fun canSwipeRefreshChildScrollUp() = _binding?.root?.canScrollVertically(-1) == true

    override fun requestDataRefresh() {
        model.refresh(savedWeatherOnly())
        if (!model.refreshing.value) isRefreshing = false
    }

    private fun savedWeatherOnly() = !NetworkUtils.canDownloadData(activityBase)

    private fun getAfdPage(afdCycle: String, pdfName: String) {
        val service = Intent(activity, DafdService::class.java)
        service.action = AeroNavService.ACTION_GET_AFD
        service.putExtra(AeroNavService.CYCLE_NAME, afdCycle)
        service.putExtra(AeroNavService.PDF_NAME, pdfName)
        ServiceStarter.start(activityBase, service)
    }

    private fun getClassBGraphic(faaCode: String) {
        val service = Intent(activity, ClassBService::class.java)
        service.action = ClassBService.ACTION_GET_CLASSB_GRAPHIC
        service.putExtra(Airports.FAA_CODE, faaCode)
        ServiceStarter.start(activityBase, service)
    }

    private fun showDetails(apt: Cursor, data: AirportDetailsData) {
        val airport = data.overview.airport
        mLocation = data.location
        mDeclination = data.declination
        mIcaoCode = data.overview.stationId
        activityBase.showFaddsEffectiveDate(apt)
        showOverview(data)
        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                model.start(data, activityBase.prefShowLocalTime, savedWeatherOnly())
                model.refreshing.collect { isRefreshing = it }
            }
        }
        binding.detailRemarksLabel.isVisible = data.remarks.isNotEmpty()
        binding.detailRemarksLayout.isVisible = data.remarks.isNotEmpty()
        data.remarks.forEach { addBulletedRow(binding.detailRemarksLayout, it) }
        showHomeDistance(data.home)
        showNearbyFacilities(airport)
        showCharts(apt, data.classBAirports)
        showOperationsDetails(apt, data)
        showAeroNavDetails(data)
        showServicesDetails(apt)
        showOtherDetails()
        setFragmentContentShown(true)
    }

    private fun showOverview(data: AirportDetailsData) {
        val overview = data.overview
        val airport = overview.airport
        val scroll = binding.root
        val actions = AirportOverviewActions(
            favorite = { model.setFavorite(mSiteNumber, it) },
            map = { uri ->
                try {
                    startActivity(Intent(Intent.ACTION_VIEW, uri.toUri()))
                } catch (_: ActivityNotFoundException) {
                    UiUtils.showToast(requireContext(), "No map app available.")
                }
            },
            notams = {
                startActivity(Intent(requireContext(), AirportNotamActivity::class.java)
                    .putExtra(Airports.SITE_NUMBER, mSiteNumber))
            },
            tfrs = { startActivity(TfrListActivity.nearAirport(requireContext(), airport.code, mLocation)) },
            retry = { model.refresh(savedWeatherOnly(), it) },
            station = { id ->
                startActivity(Intent(requireContext(), WxDetailActivity::class.java).apply {
                    putExtra(NoaaService.STATION_ID, id)
                    putExtra(Airports.SITE_NUMBER, mSiteNumber)
                })
            },
            nearbyWeather = {
                startActivity(Intent(requireContext(), NearbyWxActivity::class.java).apply {
                    putExtra(LocationColumns.LOCATION, mLocation)
                    putExtra(LocationColumns.RADIUS, mRadius)
                    putExtra(Airports.ICAO_CODE, airport.icao)
                    putExtra(Airports.FAA_CODE, airport.faa)
                })
            },
            dial = { phone ->
                try {
                    startActivity(Intent(Intent.ACTION_DIAL, "tel:${DataUtils.decodePhoneNumber(phone)}".toUri()))
                } catch (_: ActivityNotFoundException) {
                    UiUtils.showToast(requireContext(), "No phone app available.")
                }
            },
            charts = {
                // Include the Chart Supplement and procedures immediately above the VFR and IFR charts.
                val target = binding.detailAeronavLabel
                val rect = Rect()
                target.getDrawingRect(rect)
                scroll.offsetDescendantRectToMyCoords(target, rect)
                scroll.smoothScrollTo(0, rect.top)
            },
            communications = { activityBase.replaceFragment(CommunicationsFragment::class.java, arguments, true) },
            datis = { code ->
                val args = Bundle().apply { putString(Airports.ICAO_CODE, code) }
                activityBase.replaceFragment(DatisFragment::class.java, args, true)
            },
            runway = { id ->
                val args = Bundle().apply {
                    putString(Airports.SITE_NUMBER, mSiteNumber)
                    putString(Runways.RUNWAY_ID, id)
                }
                activityBase.replaceFragment(RunwaysFragment::class.java, args, true)
            },
        )
        var headerHeight = 0
        var pinned = false
        fun updateSubtitle() {
            val pastHeader = headerHeight > 0 && scroll.scrollY >= headerHeight
            if (pinned == pastHeader || !isResumed) return
            pinned = pastHeader
            setActionBarSubtitle(if (pinned) overview.toolbarSubtitle else "")
        }
        scroll.setOnScrollChangeListener(NestedScrollView.OnScrollChangeListener { _, _, _, _, _ -> updateSubtitle() })
        binding.detailOverview.addView(composeView {
            val favoriteIds by model.favoriteIds.collectAsStateWithLifecycle(emptySet())
            val tfrs by model.tfrs.collectAsStateWithLifecycle()
            val notams by model.notams.collectAsStateWithLifecycle()
            val weather by model.weather.collectAsStateWithLifecycle()
            val refreshing by model.refreshing.collectAsStateWithLifecycle()
            val warning = tfrs?.cachedAt?.let {
                getString(R.string.tfr_cached_warning, TimeUtils.formatDateTimeYear(activityBase, it))
            }
            AirportOverviewContent(
                data, mSiteNumber in favoriteIds, tfrs, warning, notams, weather, refreshing, actions,
            ) {
                headerHeight = it
                updateSubtitle()
            }
        })
    }

    private fun showHomeDistance(home: AirportHome?) {
        val layout = binding.detailHomeLayout
        if (mHome.isEmpty()) {
            val runnable = Runnable {
                if (activity != null) {
                    val prefs = Intent(activity, PreferencesActivity::class.java)
                    startActivity(prefs)
                    activity?.finish()
                }
            }
            addClickableRow(layout, "Tap here to set home airport", runnable)
        } else if (home != null) {
            if (home.site == mSiteNumber) {
                addRow(layout, "This is your home airport")
            } else {
                val results = FloatArray(3)
                Location.distanceBetween(home.latitude, home.longitude,
                        mLocation.latitude, mLocation.longitude, results)
                val distance = (results[0] / GeoUtils.METERS_PER_NAUTICAL_MILE).roundToInt()
                val initialBearing = ((results[1] + mDeclination + 360f) % 360).roundToInt()
                val finalBearing = ((results[2] + mDeclination + 360f) % 360).roundToInt()

                val strDistance = FormatUtils.formatNauticalMiles(distance.toFloat())
                val strBearing = GeoUtils.getCardinalDirection(initialBearing.toFloat())
                addRow(layout, "Distance from $mHome", "$strDistance $strBearing")
                addRow(layout, "Initial bearing",
                        FormatUtils.formatDegrees(initialBearing) + " M")
                if (abs(finalBearing - initialBearing) >= 10) {
                    addRow(layout, "Final bearing",
                            FormatUtils.formatDegrees(finalBearing) + " M")
                }
            }
        } else {
            addRow(layout, "Home airport '$mHome' not found")
        }
    }

    private fun showNearbyFacilities(airport: AirportListDataModel) {
        val layout = binding.detailNearbyLayout

        arguments?.putParcelable(LocationColumns.LOCATION, mLocation)
        val nearbyAirports = Bundle(requireArguments()).apply {
            putString(Airports.ICAO_CODE, airport.icao)
            putString(Airports.FAA_CODE, airport.faa)
        }
        addClickableRow(layout, "Airports", NearbyAirportsFragment::class.java, nearbyAirports)
        addClickableRow(layout, "FSS outlets", NearbyFssFragment::class.java, arguments)
        addClickableRow(layout, "Navaids", NearbyNavaidsFragment::class.java, arguments)
        // The Obstacles screen, with its list and map, around this airport
        val obstacles = Intent(activity, NearbyObstaclesActivity::class.java)
        obstacles.putExtra(LocationColumns.LOCATION, mLocation)
        val name = airport.name
        obstacles.putExtra(NearbyObstaclesActivity.EXTRA_PLACE_NAME,
            if (name.isBlank()) airport.code else "${airport.code} - $name")
        addClickableRow(layout, "Obstacles", obstacles)
    }

    private fun showCharts(apt: Cursor, classBAirports: List<String>) {
        val layout = binding.detailChartsLayout
        var sectional: String? = apt.getString(apt.getColumnIndexOrThrow(Airports.SECTIONAL_CHART))
        if (sectional.isNullOrEmpty()) {
            sectional = "N/A"
        }
        val lat = apt.getString(apt.getColumnIndexOrThrow(Airports.REF_LATTITUDE_DEGREES))
        val lon = apt.getString(apt.getColumnIndexOrThrow(Airports.REF_LONGITUDE_DEGREES))
        if (lat.isNotEmpty() && lon.isNotEmpty()) {
            // The charts at VFRMap around the airport, shown in the app
            fun vfrMap(type: String, title: String): Intent = WebViewActivity.intent(
                requireContext(),
                "https://vfrmap.com/?type=$type&lat=$lat&lon=$lon&zoom=10",
                title, mIcaoCode
            )
            addClickableRow(layout, "$sectional Sectional VFR", null,
                vfrMap("vfrc", "$sectional Sectional"))
            addClickableRow(layout, "Low-altitude IFR", vfrMap("ifrlc", "Low-altitude IFR"))
            addClickableRow(layout, "High-altitude IFR", vfrMap("ehc", "High-altitude IFR"))
        } else {
            addRow(layout, "Sectional chart", sectional)
        }

        val seen = mutableSetOf<String>()
        for (faaCode in classBAirports) {
            val name = ClassBUtils.getClassBName(faaCode) ?: continue
            if (seen.add(name)) addClickableRow(layout, "$name Class B airspace", Runnable { getClassBGraphic(faaCode) })
        }
    }

    private fun showOperationsDetails(apt: Cursor, data: AirportDetailsData) {
        val layout = binding.detailOperationsLayout
        val use = apt.getString(apt.getColumnIndexOrThrow(Airports.FACILITY_USE))
        addRow(layout, "Operation", DataUtils.decodeFacilityUse(use))
        val distance = apt.getString(apt.getColumnIndexOrThrow(Airports.DISTANCE_FROM_CITY_NM))?.toFloatOrNull()
        val direction = apt.getString(apt.getColumnIndexOrThrow(Airports.DIRECTION_FROM_CITY)).orEmpty()
        if (distance != null) {
            addRow(layout, "From city center", "${FormatUtils.formatNauticalMiles(distance)} $direction".trim())
        }
        val faaCode = apt.getString(apt.getColumnIndexOrThrow(Airports.FAA_CODE))
        addRow(layout, "FAA code", faaCode)
        val timezoneId = apt.getString(apt.getColumnIndexOrThrow(Airports.TIMEZONE_ID))
        if (timezoneId.isNotBlank()) {
            val tz = TimeZone.getTimeZone(timezoneId)
            addRow(layout, "Local time zone", TimeUtils.getTimeZoneAsString(tz))
        }
        val activation = apt.getString(apt.getColumnIndexOrThrow(Airports.ACTIVATION_DATE))
        if (activation.isNotBlank()) {
            addRow(layout, "Activation date", activation)
        }
        data.airspace?.let { addRow(layout, "Airspace", DataUtils.decodeAirspace(it.types), it.hours) }
        val tower = apt.getString(apt.getColumnIndexOrThrow(Airports.TOWER_ON_SITE))
        addRow(layout, "Control tower", if (tower == "Y") "Yes" else "No")
        if (data.radar.isNotEmpty()) addRow(layout, "Tower radar", data.radar)

        val windIndicator = apt.getString(apt.getColumnIndexOrThrow(Airports.WIND_INDICATOR))
        addRow(layout, "Wind indicator", DataUtils.decodeWindIndicator(windIndicator))
        val circle = apt.getString(apt.getColumnIndexOrThrow(Airports.SEGMENTED_CIRCLE))
        addRow(layout, "Segmented circle", if (circle == "Y") "Yes" else "No")
        val beacon = apt.getString(apt.getColumnIndexOrThrow(Airports.BEACON_COLOR))
        addRow(layout, "Beacon", DataUtils.decodeBeacon(beacon))
        var lighting = apt.getString(apt.getColumnIndexOrThrow(Airports.LIGHTING_SCHEDULE))
        if (lighting.isNotBlank()) {
            addRow(layout, "Airport lighting", lighting)
        }
        lighting = apt.getString(apt.getColumnIndexOrThrow(Airports.BEACON_LIGHTING_SCHEDULE))
        if (lighting.isNotBlank()) {
            addRow(layout, "Beacon lighting", lighting)
        }

        val landingFee = apt.getString(apt.getColumnIndexOrThrow(Airports.LANDING_FEE))
        addRow(layout, "Landing fee", if (landingFee == "Y") "Yes" else "No")
        var dir = apt.getString(apt.getColumnIndexOrThrow(Airports.MAGNETIC_VARIATION_DIRECTION))
        if (dir.isNotBlank()) {
            val variation = apt.getInt(apt.getColumnIndexOrThrow(Airports.MAGNETIC_VARIATION_DEGREES))
            val year = apt.getString(apt.getColumnIndexOrThrow(Airports.MAGNETIC_VARIATION_YEAR))
            if (year.isNotBlank()) {
                addRow(layout, "Magnetic variation", "$variation\u00B0 $dir ($year)")
            } else {
                addRow(layout, "Magnetic variation", "$variation\u00B0 $dir")
            }
        } else {
            val variation = GeoUtils.getMagneticDeclination(mLocation).roundToInt()
            dir = if (variation >= 0) "W" else "E"
            addRow(layout, "Magnetic variation", "${abs(variation)}\u00B0 $dir (actual)")
        }
        val intlEntry = apt.getString(apt.getColumnIndexOrThrow(Airports.INTL_ENTRY_AIRPORT))
        if (intlEntry == "Y") {
            addRow(layout, "International entry", "Yes")
        }
        val customs = apt.getString(apt.getColumnIndexOrThrow(Airports.CUSTOMS_LANDING_RIGHTS_AIRPORT))
        if (customs == "Y") {
            addRow(layout, "Customs landing rights", "Yes")
        }
        val jointUse = apt.getString(apt.getColumnIndexOrThrow(Airports.CIVIL_MILITARY_JOINT_USE))
        if (jointUse == "Y") {
            addRow(layout, "Civil/military joint use", "Yes")
        }
        val militaryRights = apt.getString(apt.getColumnIndexOrThrow(Airports.MILITARY_LANDING_RIGHTS))
        if (militaryRights != null && militaryRights == "Y") {
            addRow(layout, "Military landing rights", "Yes")
        }
        val medical = apt.getString(apt.getColumnIndexOrThrow(Airports.MEDICAL_USE))
        if (medical == "Y") {
            addRow(layout, "Medical use", "Yes")
        }
    }

    private fun showAeroNavDetails(data: AirportDetailsData) {
        val layout = binding.detailAeronavLayout
        when {
            data.chartCycle == null -> addRow(layout, "d-CS data not found")
            data.chartPage == null -> addRow(layout, "d-CS page is not available for this airport")
            else -> addClickableRow(layout, "d-CS page", Runnable { getAfdPage(data.chartCycle, data.chartPage) })
        }
        if (data.hasProcedures) {
            val intent = Intent(activity, DtppActivity::class.java).putExtra(Airports.SITE_NUMBER, mSiteNumber)
            addClickableRow(layout, "Instrument procedures", intent)
        } else {
            addRow(layout, "No instrument procedures available")
        }
    }

    private fun showServicesDetails(apt: Cursor) {
        val layout = binding.detailServicesLayout
        var fuelTypes = DataUtils.decodeFuelTypes(
                apt.getString(apt.getColumnIndexOrThrow(Airports.FUEL_TYPES)))
        if (fuelTypes.isBlank()) {
            fuelTypes = "No"
        }
        addRow(layout, "Fuel available", fuelTypes)
        var repair = apt.getString(apt.getColumnIndexOrThrow(Airports.AIRFRAME_REPAIR_SERVICE)) ?: ""
        if (repair.isBlank()) {
            repair = "No"
        }
        addRow(layout, "Airframe repair", repair)
        repair = apt.getString(apt.getColumnIndexOrThrow(Airports.POWER_PLANT_REPAIR_SERVICE)) ?: ""
        if (repair.isBlank()) {
            repair = "No"
        }
        addRow(layout, "Power plant repair", repair)
        addClickableRow(layout, "Other services", ServicesFragment::class.java, arguments)
    }

    private fun showOtherDetails() {
        val layout = binding.detailOtherLayout
        addClickableRow(layout, "Ownership and contact", OwnershipFragment::class.java, arguments)
        addClickableRow(layout, "Aircraft operations", AircraftOpsFragment::class.java, arguments)
        addClickableRow(layout, "Additional remarks", RemarksFragment::class.java, arguments)
        addClickableRow(layout, "Attendance", AttendanceFragment::class.java, arguments)
        addClickableRow(layout, "Sunrise and sunset", AlmanacFragment::class.java, arguments)
    }
}
