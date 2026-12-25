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
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.core.net.toUri
import androidx.fragment.app.activityViewModels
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
import com.nadmm.airports.afd.communications.CommunicationsFragment
import com.nadmm.airports.afd.navaid.NavaidDetailsFragment
import com.nadmm.airports.afd.navaid.NearbyNavaidsFragment
import com.nadmm.airports.afd.runway.RunwaysFragment
import com.nadmm.airports.data.DatabaseManager.Airports
import com.nadmm.airports.data.DatabaseManager.Companion.DB_DAFD
import com.nadmm.airports.data.DatabaseManager.Companion.DB_DTPP
import com.nadmm.airports.data.DatabaseManager.Companion.DB_FADDS
import com.nadmm.airports.data.DatabaseManager.LocationColumns
import com.nadmm.airports.data.DatabaseManager.Runways
import com.nadmm.airports.dof.NearbyObstaclesActivity
import com.nadmm.airports.notams.AirportNotamActivity
import com.nadmm.airports.tfr.TfrListActivity
import com.nadmm.airports.ui.composeView
import com.nadmm.airports.ui.fragmentInsets
import com.nadmm.airports.utils.CoroutineIntentService
import com.nadmm.airports.utils.DataUtils
import com.nadmm.airports.utils.NetworkUtils
import com.nadmm.airports.utils.ServiceStarter
import com.nadmm.airports.utils.SystemUtils
import com.nadmm.airports.utils.TimeUtils
import com.nadmm.airports.utils.UiUtils
import com.nadmm.airports.wx.NearbyWxActivity
import com.nadmm.airports.wx.NoaaService
import com.nadmm.airports.wx.WxDetailActivity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.filterIsInstance
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class AirportDetailsFragment : FragmentBase() {
    private val model: AirportDetailsViewModel by activityViewModels()
    private var localTime by mutableStateOf(false)

    override fun onCreateView(
        inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?,
    ): View = composeView {
        val details by model.details.collectAsStateWithLifecycle()
        when (val page = details) {
            is AirportDetailsData -> Content(page)
            else -> Box(Modifier.fillMaxSize().windowInsetsPadding(fragmentInsets), contentAlignment = Alignment.Center) {
                if (page == AirportDetailsState.Loading) CircularProgressIndicator()
                else Text("Airport details unavailable.")
            }
        }
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        setActionBarTitle("Airport Details", "")
        val site = arguments?.getString(Airports.SITE_NUMBER).orEmpty()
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

                localTime = activityBase.prefShowLocalTime
                val home = activityBase.prefHomeAirport.trim().uppercase()
                val radius = activityBase.prefNearbyRadius
                val current = model.details.value as? AirportDetailsData
                val data = current?.takeIf { it.homeCode == home && it.radius == radius } ?: withContext(Dispatchers.IO) {
                    getAirportDetails(site)?.use { row ->
                        getDatabase(DB_FADDS).airportDetails(row, radius, home, getDatabase(DB_DTPP), getDatabase(DB_DAFD))
                    }
                }
                model.start(data, localTime, savedWeatherOnly())
            }
        }
    }

    private fun savedWeatherOnly() = !NetworkUtils.canDownloadData(activityBase)

    @Composable
    private fun Content(data: AirportDetailsData) {
        val favoriteIds by model.favoriteIds.collectAsStateWithLifecycle(emptySet())
        val tfrs by model.tfrs.collectAsStateWithLifecycle()
        val notams by model.notams.collectAsStateWithLifecycle()
        val weather by model.weather.collectAsStateWithLifecycle()
        val datis by model.datis.collectAsStateWithLifecycle()
        val refreshing by model.refreshing.collectAsStateWithLifecycle()
        val overview = data.overview
        val warning = tfrs?.cachedAt?.let {
            getString(R.string.tfr_cached_warning, TimeUtils.formatDateTimeYear(activityBase, it))
        }
        AirportDetailsScreen(
            data, overview.airport.siteNumber in favoriteIds, tfrs, warning, notams, weather, refreshing,
            datis, localTime, remember(data) { actions(data) },
        ) { hidden -> setActionBarSubtitle(if (hidden) overview.toolbarSubtitle else "") }
    }

    private fun actions(data: AirportDetailsData): AirportOverviewActions {
        val airport = data.overview.airport
        val site = airport.siteNumber
        return AirportOverviewActions(
            favorite = { model.setFavorite(site, it) },
            map = ::openAirportMap,
            notams = {
                startActivity(Intent(requireContext(), AirportNotamActivity::class.java)
                    .putExtra(Airports.SITE_NUMBER, site))
            },
            tfrs = { startActivity(TfrListActivity.nearAirport(requireContext(), airport.code, data.location)) },
            retry = { model.refresh(savedWeatherOnly(), it) },
            refresh = { model.refresh(savedWeatherOnly()) },
            stationActions = model.stationActions,
            station = { id ->
                startActivity(Intent(requireContext(), WxDetailActivity::class.java).apply {
                    putExtra(NoaaService.STATION_ID, id)
                    putExtra(Airports.SITE_NUMBER, site)
                })
            },
            nearbyWeather = {
                startActivity(Intent(requireContext(), NearbyWxActivity::class.java).apply {
                    putExtra(LocationColumns.LOCATION, data.location)
                    putExtra(LocationColumns.RADIUS, data.radius)
                    putExtra(Airports.ICAO_CODE, airport.icao)
                    putExtra(Airports.FAA_CODE, airport.faa)
                })
            },
            dial = { phone ->
                try {
                    startActivity(Intent(Intent.ACTION_DIAL, "tel:${DataUtils.decodePhoneNumber(phone)}".toUri()))
                } catch (_: ActivityNotFoundException) {
                    model.stationActions.dialUnavailable()
                }
            },
            open = { open(it, data) },
            toggleDatis = model::toggleDatis,
            runway = { id ->
                val args = Bundle().apply {
                    putString(Airports.SITE_NUMBER, site)
                    putString(Runways.RUNWAY_ID, id)
                }
                activityBase.replaceFragment(RunwaysFragment::class.java, args, true)
            },
        )
    }

    private fun open(destination: AirportDestination, data: AirportDetailsData) {
        val airport = data.overview.airport
        fun child(type: Class<out FragmentBase>) {
            val args = Bundle(requireArguments()).apply {
                putString(Airports.ICAO_CODE, airport.icao)
                putString(Airports.FAA_CODE, airport.faa)
                putParcelable(LocationColumns.LOCATION, data.location)
            }
            activityBase.replaceFragment(type, args, true)
        }

        when (destination) {
            is AirportDestination.Supplement -> getAfdPage(destination.cycle, destination.page)
            is AirportDestination.ClassB -> getClassBGraphic(destination.faa)
            is AirportDestination.Chart -> startActivity(
                WebViewActivity.intent(requireContext(), destination.url, destination.title, airport.code),
            )
            is AirportDestination.Navaid -> activityBase.replaceFragment(
                NavaidDetailsFragment::class.java, NavaidDetailsFragment.arguments(airport.siteNumber, destination), true,
            )
            is AirportDetailPage -> when (destination) {
                AirportDetailPage.PROCEDURES -> startActivity(
                    Intent(requireContext(), DtppActivity::class.java).putExtra(Airports.SITE_NUMBER, airport.siteNumber),
                )
                AirportDetailPage.AIRPORTS -> child(NearbyAirportsFragment::class.java)
                AirportDetailPage.NAVAIDS -> child(NearbyNavaidsFragment::class.java)
                AirportDetailPage.OBSTACLES -> startActivity(Intent(requireContext(), NearbyObstaclesActivity::class.java).apply {
                    putExtra(LocationColumns.LOCATION, data.location)
                    val name = listOf(airport.code, airport.name).filter(String::isNotBlank).joinToString(" - ")
                    putExtra(NearbyObstaclesActivity.EXTRA_PLACE_NAME, name)
                })
                AirportDetailPage.FREQUENCIES, AirportDetailPage.CONTACTS -> {
                    val args = Bundle().apply {
                        putString(Airports.SITE_NUMBER, airport.siteNumber)
                        putBoolean(CommunicationsFragment.START_CONTACTS, destination == AirportDetailPage.CONTACTS)
                    }
                    activityBase.replaceFragment(CommunicationsFragment::class.java, args, true)
                }
                AirportDetailPage.OWNERSHIP -> child(OwnershipFragment::class.java)
                AirportDetailPage.AIRCRAFT_OPS -> child(AircraftOpsFragment::class.java)
                AirportDetailPage.REMARKS -> child(RemarksFragment::class.java)
                AirportDetailPage.ATTENDANCE -> child(AttendanceFragment::class.java)
                AirportDetailPage.ALMANAC -> child(AlmanacFragment::class.java)
                AirportDetailPage.SETTINGS -> startActivity(Intent(requireContext(), PreferencesActivity::class.java))
            }
        }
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
}

internal fun FragmentBase.openAirportMap(uri: String) {
    try {
        startActivity(Intent(Intent.ACTION_VIEW, uri.toUri()))
    } catch (_: ActivityNotFoundException) {
        UiUtils.showToast(requireContext(), "No map app available.")
    }
}
