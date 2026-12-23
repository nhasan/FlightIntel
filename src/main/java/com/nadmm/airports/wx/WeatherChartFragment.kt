/*
 * FlightIntel for Pilots
 *
 * Copyright 2017-2026 Nadeem Hasan <nhasan@nadmm.com>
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.fragment.app.viewModels
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.nadmm.airports.FragmentBase
import com.nadmm.airports.ui.composeView

internal class GfaFragment : WeatherChartFragment(GfaForecast())
internal class SigmetFragment : WeatherChartFragment(SigmetCategory.ALL)
internal class IcingFragment : WeatherChartFragment(IcingForecast())

internal abstract class WeatherChartFragment(private val initial: WeatherChart) : FragmentBase() {
    private val model: WeatherChartViewModel by viewModels {
        viewModelFactory {
            initializer { WeatherChartViewModel(requireActivity().application, createSavedStateHandle(), initial) }
        }
    }
    private var localTime by mutableStateOf(false)

    override fun onCreateView(
        inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?,
    ) = composeView {
        val state by model.state.collectAsStateWithLifecycle()
        WeatherChartScreen(state, localTime, select = { model.load(it) }, refresh = { model.load(force = true) })
    }

    override fun onResume() {
        super.onResume()
        // ViewPager may create the adjacent tab before the user opens it.
        localTime = activityBase.prefShowLocalTime
        model.load()
    }
}
