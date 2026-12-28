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

package com.nadmm.airports.afd.navaid

import android.content.Intent
import android.os.Bundle
import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.fragment.app.viewModels
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nadmm.airports.FragmentBase
import com.nadmm.airports.afd.AirportDestination
import com.nadmm.airports.afd.SearchActivity
import com.nadmm.airports.afd.airportHost
import com.nadmm.airports.data.DatabaseManager.Airports
import com.nadmm.airports.ui.composeView

class NearbyNavaidsFragment : FragmentBase() {
    private val model: NearbyNavaidsViewModel by viewModels()
    private var localTime by mutableStateOf(false)

    override fun onCreateView(
        inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?,
    ) = composeView {
        val page by model.state.collectAsStateWithLifecycle()
        NearbyNavaidsScreen(
            page, model.map, localTime,
            navigate = activityBase.onBackPressedDispatcher::onBackPressed,
            search = { startActivity(Intent(requireContext(), SearchActivity::class.java)) },
            retry = ::load,
            open = { station ->
                val site = requireArguments().getString(Airports.SITE_NUMBER).orEmpty()
                val destination = AirportDestination.Navaid(station.rowId, station.ident, station.type, station.name)
                airportHost.openPage(
                    NavaidDetailsFragment::class.java, NavaidDetailsFragment.arguments(site, destination),
                )
            },
        )
    }

    override fun onStart() {
        super.onStart()
        localTime = activityBase.prefShowLocalTime
        if (model.state.value.data?.origin?.radiusNm != activityBase.prefNearbyRadius) load()
    }

    private fun load() {
        val radius = activityBase.prefNearbyRadius
        model.map.recenter()
        requestNavaids(model) { nearby(radius) }
    }
}
