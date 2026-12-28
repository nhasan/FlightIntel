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
import android.view.View
import android.view.ViewGroup
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.fragment.app.viewModels
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nadmm.airports.FragmentBase
import com.nadmm.airports.R
import com.nadmm.airports.afd.AirportDestination
import com.nadmm.airports.afd.airportHost
import com.nadmm.airports.data.DatabaseManager.Airports
import com.nadmm.airports.data.DatabaseManager.Nav1
import com.nadmm.airports.notams.NavaidNotamActivity
import com.nadmm.airports.ui.composeView

class NavaidDetailsFragment : FragmentBase() {
    private val model: NavaidViewModel<NavaidDetails> by viewModels()
    private var localTime by mutableStateOf(false)

    override fun onCreateView(
        inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?,
    ) = composeView {
        val page by model.state.collectAsStateWithLifecycle()
        val data = page.data
        if (data == null) {
            NavaidStatus(page.loading, "Navaid details unavailable.", ::load)
        } else {
            NavaidDetailsScreen(data, localTime) {
                val station = data.navaid
                startActivity(Intent(requireContext(), NavaidNotamActivity::class.java).apply {
                    putExtra(Nav1.NAVAID_ID, station.ident)
                    putExtra(Nav1.NAVAID_TYPE, station.type)
                    putExtra(Nav1.NAVAID_NAME, station.name)
                })
            }
        }
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        airportHost.toolbar.showPage(getString(R.string.navaid_details))
        if (model.state.value.data == null) load()
    }

    override fun onStart() {
        super.onStart()
        localTime = activityBase.prefShowLocalTime
    }

    private fun load() {
        val args = requireArguments()
        requestNavaids(model) {
            details(
                args.getLong(ROW_ID), args.getString(Nav1.NAVAID_ID).orEmpty(),
                args.getString(Nav1.NAVAID_TYPE).orEmpty(), args.getString(Nav1.NAVAID_NAME).orEmpty(),
            )
        }
    }

    internal companion object {
        private const val ROW_ID = "navaid_row_id"

        fun arguments(site: String, station: AirportDestination.Navaid) = Bundle().apply {
            putString(Airports.SITE_NUMBER, site)
            putLong(ROW_ID, station.rowId)
            putString(Nav1.NAVAID_ID, station.ident)
            putString(Nav1.NAVAID_TYPE, station.type)
            putString(Nav1.NAVAID_NAME, station.name)
        }
    }
}
