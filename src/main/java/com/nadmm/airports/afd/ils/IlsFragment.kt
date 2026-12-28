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

package com.nadmm.airports.afd.ils

import android.content.Intent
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.fragment.app.activityViewModels
import androidx.fragment.app.viewModels
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import com.nadmm.airports.FragmentBase
import com.nadmm.airports.afd.AirportDetailsData
import com.nadmm.airports.afd.AirportDetailsViewModel
import com.nadmm.airports.afd.airportField
import com.nadmm.airports.afd.airportHost
import com.nadmm.airports.data.DatabaseManager.Airports
import com.nadmm.airports.data.DatabaseManager.Companion.DB_FADDS
import com.nadmm.airports.data.DatabaseManager.Ils1
import com.nadmm.airports.notams.AirportNotamActivity
import com.nadmm.airports.ui.composeView
import com.nadmm.airports.ui.fragmentInsets
import kotlinx.coroutines.launch

class IlsFragment : FragmentBase() {
    private val airport: AirportDetailsViewModel by activityViewModels()
    private val model: IlsDetailsViewModel by viewModels()
    private var localTime by mutableStateOf(false)
    private val end get() = arguments?.getString(Ils1.RUNWAY_ID).orEmpty()
    private val type get() = arguments?.getString(Ils1.ILS_TYPE).orEmpty()

    override fun onCreateView(
        inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?,
    ) = composeView {
        val state by model.state.collectAsStateWithLifecycle()
        when (val page = state) {
            is IlsDetails -> IlsDetailsScreen(page, localTime) {
                startActivity(Intent(requireContext(), AirportNotamActivity::class.java)
                    .putExtra(Airports.SITE_NUMBER, page.overview.airport.siteNumber))
            }
            else -> Column(
                Modifier.fillMaxSize().windowInsetsPadding(fragmentInsets),
                horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center,
            ) {
                if (page == IlsState.Loading) CircularProgressIndicator()
                else {
                    Text("Landing system details unavailable.")
                    TextButton(onClick = ::requestDetails) { Text("Retry") }
                }
            }
        }
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        val system = if (type == "LOCALIZER") "LOC" else type
        val config = resources.configuration
        // Reserve space for Back and Search. Keep the selected end visible even at large font sizes.
        val title = when {
            system.isBlank() || end.isBlank() -> "Landing system"
            config.screenWidthDp - 120 < 230 * config.fontScale -> "$end $system"
            else -> "$system · Runway $end"
        }
        airportHost.toolbar.showPage(title)
        requestDetails()
    }

    override fun onStart() {
        super.onStart()
        localTime = activityBase.prefShowLocalTime
    }

    private fun requestDetails() {
        val site = arguments?.getString(Ils1.SITE_NUMBER).orEmpty()
        val runway = end
        val system = type
        val current = (airport.details.value as? AirportDetailsData)?.overview
        viewLifecycleOwner.lifecycleScope.launch {
            model.load {
                if (site.isBlank() || runway.isBlank() || system.isBlank()) return@load null
                val db = getDatabase(DB_FADDS)
                val overview = current?.takeIf { it.airport.siteNumber == site }
                    ?: getAirportDetails(site)?.use { db.airportField(it).overview } ?: return@load null
                db.ilsDetails(overview, runway, system)
            }
        }
    }
}
