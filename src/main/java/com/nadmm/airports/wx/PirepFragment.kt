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

import android.os.Bundle
import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.fragment.app.activityViewModels
import androidx.fragment.app.viewModels
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import com.nadmm.airports.FragmentBase
import com.nadmm.airports.ui.composeView
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

class PirepFragment : FragmentBase() {
    private val station: StationDetailViewModel by activityViewModels()
    private val model: PirepViewModel by viewModels()
    private var localTime by mutableStateOf(false)

    override fun onCreateView(
        inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?,
    ) = composeView {
        val state by model.state.collectAsStateWithLifecycle()
        PirepScreen(
            station.id, state, localTime, refresh = { load(force = true) },
            copy = ::copyReport, share = ::shareReport,
        )
    }

    override fun onResume() {
        super.onResume()
        localTime = activityBase.prefShowLocalTime
        load(force = false)
    }

    private fun load(force: Boolean) {
        // Reuse the header's station coordinates. The AWC query itself only needs the ID.
        viewLifecycleOwner.lifecycleScope.launch {
            val header = station.state.first { it.details != null || it.stationUnavailable }
            model.load(header.details?.station, force)
        }
    }
}
