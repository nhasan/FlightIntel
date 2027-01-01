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

package com.nadmm.airports.ui.navigation

import androidx.compose.runtime.Composable
import androidx.lifecycle.viewmodel.compose.viewModel
import com.nadmm.airports.ActivityBase
import com.nadmm.airports.about.AboutScreen
import com.nadmm.airports.data.DownloadScreen
import com.nadmm.airports.settings.SettingsViewModel

@Composable
internal fun ActivityBase.AppDestinationContent(
    page: AppDestination, settings: SettingsViewModel?, active: () -> Boolean, pop: () -> Unit, chooseHome: () -> Unit,
) {
    fun back() {
        if (active()) pop()
    }
    fun recover() {
        if (active()) showDatabaseUnavailable()
    }
    when (page) {
        is AppDestination.Settings, is AppDestination.ChooseHomeAirport -> SettingsNavigation(
            checkNotNull(settings), page is AppDestination.ChooseHomeAirport, active, pop, chooseHome,
        )
        is AppDestination.Downloads -> DownloadScreen(
            model = viewModel(), setup = false, localTime = rememberLocalTimePreference(), back = ::back,
            target = page.target, airport = page.airport,
            recovery = if (page.requiresData) ::recover else null,
        )
        is AppDestination.About -> AboutScreen(back = ::back)
    }
}
