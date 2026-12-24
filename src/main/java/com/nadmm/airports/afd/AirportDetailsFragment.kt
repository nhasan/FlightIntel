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
import android.widget.TextView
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
import com.nadmm.airports.notams.NotamDisplay
import com.nadmm.airports.notams.NotamItem
import com.nadmm.airports.notams.NotamPlainLanguage
import com.nadmm.airports.notams.NotamRepository
import com.nadmm.airports.notams.NotamResult
import com.nadmm.airports.tfr.TfrListActivity
import com.nadmm.airports.tfr.TfrSearch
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
import com.nadmm.airports.wx.WeatherStation
import com.nadmm.airports.wx.WxDetailActivity
import com.nadmm.airports.wx.metar.Metar
import com.nadmm.airports.wx.metar.MetarService
import com.nadmm.airports.wx.utils.WxUtils
import java.time.DateTimeException
import java.time.Instant
import java.time.ZoneId
import java.util.Locale
import java.util.TimeZone
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.filterIsInstance
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** About how long a key NOTAM is shown on an airport's screen, in characters */
private const val KEY_NOTAM_CHARS = 70

class AirportDetailsFragment : FragmentBase() {
    private val model: AirportDetailsViewModel by viewModels()
    private val weatherRows = mutableMapOf<String, View>()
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
                    CoroutineIntentService.Events.events.filterIsInstance<NoaaService.Result>().collect { result ->
                        if (result.action != NoaaService.ACTION_GET_METAR) return@collect
                        val metar = result.result as? Metar ?: return@collect
                        if (metar.stationId !in weatherRows) return@collect
                        model.updateWind(metar, mIcaoCode, mDeclination)
                        if (metar.isValid) showWxInfo(metar)
                        isRefreshing = false
                    }
                }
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
        weatherRows.clear()
        _binding = null
        super.onDestroyView()
    }

    override fun isRefreshable() = true

    override fun requestDataRefresh() {
        model.refreshTfrs()
        if (weatherRows.isEmpty()) isRefreshing = false else requestMetars(true)
    }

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
        showOverview(data.overview)
        showKeyNotams(apt)
        val search = TfrSearch(mLocation.latitude, mLocation.longitude)
        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) { model.watchTfrs(search) }
        }
        binding.detailRemarksLabel.isVisible = data.remarks.isNotEmpty()
        binding.detailRemarksLayout.isVisible = data.remarks.isNotEmpty()
        data.remarks.forEach { addBulletedRow(binding.detailRemarksLayout, it) }
        showAwosDetails(data.weather, airport)
        showHomeDistance(data.home)
        showNearbyFacilities(airport)
        showCharts(apt, data.classBAirports)
        showOperationsDetails(apt, data)
        showAeroNavDetails(data)
        showServicesDetails(apt)
        showOtherDetails()
        requestMetars(false)
        setFragmentContentShown(true)
    }

    private fun notamsIntent() = Intent(requireContext(), AirportNotamActivity::class.java)
        .putExtra(Airports.SITE_NUMBER, mSiteNumber)

    private fun showOverview(overview: AirportOverview) {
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
            notams = { startActivity(notamsIntent()) },
            tfrs = { startActivity(TfrListActivity.nearAirport(requireContext(), airport.code, mLocation)) },
            retryTfrs = model::refreshTfrs,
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
        fun updateTitle() {
            val pastHeader = headerHeight > 0 && scroll.scrollY >= headerHeight
            if (pinned == pastHeader || !isResumed) return
            pinned = pastHeader
            setActionBarTitle(if (pinned) "Airport Details · ${airport.code}" else "Airport Details", "")
        }
        scroll.setOnScrollChangeListener(NestedScrollView.OnScrollChangeListener { _, _, _, _, _ -> updateTitle() })
        binding.detailOverview.addView(composeView {
            val favoriteIds by model.favoriteIds.collectAsStateWithLifecycle(emptySet())
            val tfrs by model.tfrs.collectAsStateWithLifecycle()
            val wind by model.wind.collectAsStateWithLifecycle()
            val warning = tfrs?.cachedAt?.let {
                getString(R.string.tfr_cached_warning, TimeUtils.formatDateTimeYear(activityBase, it))
            }
            AirportOverviewContent(overview, mSiteNumber in favoriteIds, tfrs, warning, wind, actions) {
                headerHeight = it
                updateTitle()
            }
        })
    }

    private fun showAwosDetails(weather: AirportWeather, airport: AirportListDataModel) {
        val layout = binding.detailAwosLayout
        for (station in weather.preview) {
            val row = addClickableRow(
                layout, listOf(station.id, station.name).filter(String::isNotBlank).joinToString(" - "),
                station.frequency, stationLocation(station), station.phone,
                Runnable {
                    cacheMetars()
                    startActivity(Intent(activity, WxDetailActivity::class.java).apply {
                        putExtra(NoaaService.STATION_ID, station.id)
                        putExtra(Airports.SITE_NUMBER, mSiteNumber)
                    })
                },
            )
            if (station.phone.isNotBlank()) makeClickToCall(row.findViewById(R.id.item_extra_value))
            weatherRows[station.id] = row
        }
        if (weather.hasMore) {
            val intent = Intent(activity, NearbyWxActivity::class.java).apply {
                putExtra(LocationColumns.LOCATION, mLocation)
                putExtra(LocationColumns.RADIUS, mRadius)
                putExtra(Airports.ICAO_CODE, airport.icao)
                putExtra(Airports.FAA_CODE, airport.faa)
            }
            addClickableRow(layout, "More...", intent)
        } else if (weather.preview.isEmpty()) {
            addRow(layout, "No Wx stations found nearby.")
        }
    }

    private fun stationLocation(station: WeatherStation): String {
        val where = when {
            station.id == mIcaoCode || station.distance == 0f -> "On-site"
            station.distance != null && station.bearing != null ->
                FormatUtils.formatNauticalMiles(station.distance) + " " + GeoUtils.getCardinalDirection(station.bearing)
            else -> return station.sensor
        }
        return listOf(station.sensor, where).filter(String::isNotBlank).joinToString(", ")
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

    /**
     * The NOTAMs that matter most here, such as a runway closed or an ILS
     * out of service, added to Airport Info once they're in; nothing when
     * there are none, or they can't be had.
     */
    private fun showKeyNotams(apt: Cursor) {
        val faaCode = apt.getString(apt.getColumnIndexOrThrow(Airports.FAA_CODE)) ?: return
        val zone = if (activityBase.prefShowLocalTime) {
            apt.getString(apt.getColumnIndexOrThrow(Airports.TIMEZONE_ID))?.takeIf { it.isNotBlank() }
                ?.let { try { ZoneId.of(it) } catch (_: DateTimeException) { null } } ?: ZoneId.systemDefault()
        } else null
        val repository = NotamRepository(requireContext())
        viewLifecycleOwner.lifecycleScope.launch {
            val result = repository.load(faaCode, force = false) as? NotamResult.Loaded ?: return@launch
            val now = Instant.now()
            val items = result.notams.map { NotamItem.from(it, faaCode) }
            val key = NotamDisplay.keyNotams(items, now)
            if (key.isEmpty()) return@launch
            binding.detailAirportInfoLabel.isVisible = true
            binding.detailAirportInfoLayout.isVisible = true
            val intent = notamsIntent()
            for (item in key) {
                val text = NotamDisplay.keyText(item) ?: NotamPlainLanguage.decode(item.text)
                addClickableTwoLineRow(
                    binding.detailAirportInfoLayout, shorten(text), NotamDisplay.keyStatus(item, zone, now), intent,
                )
            }
        }
    }

    /** [text] on one line, cut at a word to about [KEY_NOTAM_CHARS] */
    private fun shorten(text: String): String {
        val line = text.replace(Regex("\\s+"), " ").trim()
        if (line.length <= KEY_NOTAM_CHARS) return line
        val cut = line.lastIndexOf(' ', KEY_NOTAM_CHARS).takeIf { it > KEY_NOTAM_CHARS / 2 } ?: KEY_NOTAM_CHARS
        return line.take(cut).trimEnd(',', '.', ';') + "…"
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

    private fun cacheMetars() {
        requestMetars(NoaaService.ACTION_CACHE_METAR)
    }

    private fun requestMetars(force: Boolean) {
        val cacheOnly = !NetworkUtils.canDownloadData(activityBase)
        requestMetars(NoaaService.ACTION_GET_METAR, force, cacheOnly)
    }

    private fun requestMetars(action: String, force: Boolean = false, cacheOnly: Boolean = false) {
        if (weatherRows.isEmpty()) return
        activity?.let {
            val stationIds = ArrayList(weatherRows.keys)
            val service = Intent(activity, MetarService::class.java)
            service.action = action
            service.putExtra(NoaaService.STATION_IDS, stationIds)
            service.putExtra(NoaaService.TYPE, NoaaService.TYPE_TEXT)
            if (force) {
                service.putExtra(NoaaService.FORCE_REFRESH, true)
            } else if (cacheOnly) {
                service.putExtra(NoaaService.CACHE_ONLY, true)
            }
            ServiceStarter.start(it, service)
        }
    }

    private fun showWxInfo(metar: Metar) {
        val row = weatherRows[metar.stationId] ?: return
        var tv = row.findViewById<TextView>(R.id.item_label)
        WxUtils.setColorizedWxDrawable(tv, metar, mDeclination)
        tv = row.findViewById(R.id.item_extra_label2)
        tv.visibility = View.VISIBLE

        val info = StringBuilder()
        info.append(metar.flightCategory)

        if (metar.wxList.isNotEmpty()) {
            for (wx in metar.wxList) {
                if (wx.symbol != "NSW") {
                    info.append(", ")
                    info.append(wx.toString().lowercase(Locale.US))
                }
            }
        }

        if (metar.visibilitySM < java.lang.Float.MAX_VALUE) {
            info.append(", ")
            info.append(FormatUtils.formatStatuteMiles(metar.visibilitySM))
        }

        if (metar.windSpeedKnots < Integer.MAX_VALUE) {
            if (metar.windSpeedKnots == 0) {
                info.append(", winds calm")
            } else {
                info.append(", ${metar.windSpeedKnots} knots")
                when (metar.windDirDegrees) {
                    0 -> info.append(" variable")
                    in 1..360 -> info.append(" ").append(
                        GeoUtils.getCardinalDirection(metar.windDirDegrees.toFloat())
                    )
                }
                if (metar.windGustKnots < Integer.MAX_VALUE) {
                    info.append(" gusting")
                }
            }
        }

        info.append(", ")
        var sky = WxUtils.getCeiling(metar.skyConditions)
        var skyCover = sky.skyCover
        if (skyCover == "OVX") {
            info.append("Ceiling indefinite")
        } else if (skyCover != "NSC") {
            val ceiling = sky.cloudBaseAGL
            info.append("Ceiling ")
            info.append(FormatUtils.formatFeet(ceiling.toFloat()))
        } else {
            if (metar.skyConditions.isNotEmpty()) {
                sky = metar.skyConditions[0]
                skyCover = sky.skyCover
                if (skyCover == "CLR" || skyCover == "SKC") {
                    info.append("Sky clear")
                } else if (skyCover != "SKM") {
                    info.append(skyCover)
                    info.append(" ")
                    info.append(FormatUtils.formatFeet(sky.cloudBaseAGL.toFloat()))
                }
            }
        }

        tv.text = info.toString()
    }
}
