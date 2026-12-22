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
package com.nadmm.airports.wx

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.fragment.app.activityViewModels
import androidx.fragment.app.viewModels
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.nadmm.airports.FragmentBase
import com.nadmm.airports.ui.composeView
import com.nadmm.airports.ui.flightTimeTicks
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

class WindsAloftFragment : FragmentBase() {
    private val station: StationDetailViewModel by activityViewModels()
    private val model: WindsAloftViewModel by viewModels()
    private var localTime by mutableStateOf(false)
    private var hour by mutableLongStateOf(forecastHour(System.currentTimeMillis()))

    override fun onCreateView(
        inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?,
    ) = composeView {
        val state by model.state.collectAsStateWithLifecycle()
        WindsAloftScreen(station.id, state, hour, localTime) {
            viewLifecycleOwner.lifecycleScope.launch { load(force = true) }
        }
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        viewLifecycleOwner.lifecycleScope.launch {
            // ViewPager also creates adjacent tabs. Only the visible tab follows the model hour.
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.RESUMED) {
                localTime = activityBase.prefShowLocalTime
                flightTimeTicks.map(::forecastHour).distinctUntilChanged().collect {
                    hour = it
                    load(force = false)
                }
            }
        }
    }

    private suspend fun load(force: Boolean) {
        if (force && station.state.value.stationUnavailable) station.refresh()
        val header = station.state.first { it.details != null || it.stationUnavailable }
        model.load(header.details?.station, force)
    }
}
