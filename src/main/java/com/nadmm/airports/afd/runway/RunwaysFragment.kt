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

package com.nadmm.airports.afd.runway

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.fragment.app.activityViewModels
import androidx.fragment.app.viewModels
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.nadmm.airports.FragmentBase
import com.nadmm.airports.afd.AirportDetailsData
import com.nadmm.airports.afd.AirportDetailsViewModel
import com.nadmm.airports.afd.IlsFragment
import com.nadmm.airports.afd.airportField
import com.nadmm.airports.afd.openAirportMap
import com.nadmm.airports.data.DatabaseManager.Airports
import com.nadmm.airports.data.DatabaseManager.Companion.DB_FADDS
import com.nadmm.airports.data.DatabaseManager.Ils1
import com.nadmm.airports.data.DatabaseManager.Runways
import com.nadmm.airports.ui.composeView
import com.nadmm.airports.ui.fragmentInsets
import com.nadmm.airports.utils.UiUtils
import kotlinx.coroutines.launch

class RunwaysFragment : FragmentBase() {
    private val airport: AirportDetailsViewModel by activityViewModels()
    private val model: RunwayDetailsViewModel by viewModels()
    private var localTime by mutableStateOf(false)

    override fun onCreateView(
        inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?,
    ) = composeView {
        val state by model.state.collectAsStateWithLifecycle()
        when (val page = state) {
            is RunwayDetails -> Content(page)
            else -> Column(
                Modifier.fillMaxSize().windowInsetsPadding(fragmentInsets),
                horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center,
            ) {
                if (page == RunwayState.Loading) CircularProgressIndicator()
                else {
                    Text("Landing area details unavailable.")
                    TextButton(onClick = ::requestDetails) { Text("Retry") }
                }
            }
        }
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        val id = arguments?.getString(Runways.RUNWAY_ID).orEmpty()
        val title = if (id.startsWith('H', ignoreCase = true)) "Helipad $id" else "Runway $id"
        setActionBarTitle(title, "")
        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                localTime = activityBase.prefShowLocalTime
                launch { airport.messages.collect { UiUtils.showToast(requireContext(), it) } }
                model.state.collect { page ->
                    if (page is RunwayDetails) {
                        val overview = page.field.overview
                        setActionBarTitle(title, overview.toolbarSubtitle)
                        if (!page.area.helipad && overview.airport.operational) {
                            airport.restoreRunwayWeather(overview.stationId)
                        }
                    }
                }
            }
        }
        requestDetails()
    }

    private fun requestDetails() {
        val site = arguments?.getString(Airports.SITE_NUMBER).orEmpty()
        val id = arguments?.getString(Runways.RUNWAY_ID).orEmpty()
        val current = (airport.details.value as? AirportDetailsData)?.field
        viewLifecycleOwner.lifecycleScope.launch {
            model.load {
                if (site.isBlank() || id.isBlank()) return@load null
                val db = getDatabase(DB_FADDS)
                val field = current?.takeIf { it.overview.airport.siteNumber == site }
                    ?: getAirportDetails(site)?.use { db.airportField(it) } ?: return@load null
                db.runwayDetails(field, id)
            }
        }
    }

    @Composable
    private fun Content(data: RunwayDetails) {
        val favorites by airport.favoriteIds.collectAsStateWithLifecycle(emptySet())
        val weather by airport.weather.collectAsStateWithLifecycle()
        val overview = data.field.overview
        val field = overview.airport
        RunwayDetailsScreen(
            data, field.siteNumber in favorites, weather.reports[overview.stationId], localTime,
            setFavorite = { airport.setFavorite(field.siteNumber, it) },
            map = ::openAirportMap,
            openIls = { end ->
                val args = Bundle().apply {
                    putString(Ils1.SITE_NUMBER, field.siteNumber)
                    putString(Ils1.RUNWAY_ID, end.id)
                    putString(Ils1.ILS_TYPE, end.aids.ils)
                    putString(Airports.ICAO_CODE, field.icao)
                }
                activityBase.replaceFragment(IlsFragment::class.java, args, true)
            },
        )
    }
}
