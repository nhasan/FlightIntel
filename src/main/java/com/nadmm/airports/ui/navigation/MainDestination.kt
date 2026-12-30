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
package com.nadmm.airports.ui.navigation

import androidx.compose.runtime.Composable
import androidx.lifecycle.viewmodel.compose.LocalViewModelStoreOwner
import androidx.lifecycle.viewmodel.compose.viewModel
import com.nadmm.airports.ActivityBase
import com.nadmm.airports.AppRoute
import com.nadmm.airports.aeronav.ChartDownloads
import com.nadmm.airports.aeronav.ChartsViewModel
import com.nadmm.airports.afd.AirportHost
import com.nadmm.airports.checklists.ChecklistHost
import com.nadmm.airports.clocks.ClocksScreen
import com.nadmm.airports.clocks.ClocksViewModel
import com.nadmm.airports.data.DatabaseType
import com.nadmm.airports.dof.ObstacleSource
import com.nadmm.airports.dof.ObstaclesPage
import com.nadmm.airports.e6b.E6bScreen
import com.nadmm.airports.e6b.E6bViewModel
import com.nadmm.airports.library.LibraryScreen
import com.nadmm.airports.library.LibraryViewModel
import com.nadmm.airports.scratchpad.ScratchPadScreen
import com.nadmm.airports.tfr.TfrHost
import com.nadmm.airports.tfr.rememberTfrModel
import com.nadmm.airports.wx.WeatherHost

/** Feature stacks and their shared models live only as long as this main entry. */
@Composable
internal fun ActivityBase.MainDestination(page: AppRoute) {
    when (page) {
        AppRoute.AIRPORTS -> AirportHost()
        AppRoute.WEATHER -> WeatherHost(viewModel())
        AppRoute.OBSTACLES -> SingleScreenHost(DrawerDestination.OBSTACLES, DatabaseType.OBSTACLES) { drawer, _, downloads ->
            ObstaclesPage(ObstacleSource.Device, drawer, downloads)
        }
        AppRoute.TFRS -> TfrHost(rememberTfrModel(checkNotNull(LocalViewModelStoreOwner.current)))
        AppRoute.LIBRARY -> SingleScreenHost(DrawerDestination.LIBRARY, DatabaseType.LIBRARY) { drawer, settings, downloads ->
            val model = viewModel<LibraryViewModel>()
            SingleScreenLifecycle(onResume = model::resume, onLeave = model::dismissViewer)
            LibraryScreen(model, drawer, settings, downloads)
        }
        AppRoute.CHARTS -> SingleScreenHost(DrawerDestination.CHARTS, DatabaseType.PROCEDURES) { drawer, settings, downloads ->
            val model = viewModel<ChartsViewModel>()
            SingleScreenLifecycle(onResume = { model.resume(prefHomeAirport) }, onLeave = model::stop)
            ChartDownloads(model, rememberLocalTimePreference(), drawer, settings, downloads)
        }
        AppRoute.SCRATCH_PAD -> SingleScreenHost(DrawerDestination.SCRATCH_PAD, database = null) { drawer, _, _ ->
            ScratchPadScreen(viewModel(), drawer, share = ::startActivity)
        }
        AppRoute.CLOCKS -> SingleScreenHost(database = null) { navigation, active, open ->
            val model = viewModel<ClocksViewModel>()
            SingleScreenLifecycle(onResume = model::refreshPreferences, onLeave = model::leave)
            AppDrawerContent(
                DrawerDestination.CLOCKS, navigation.drawer, active, open, confirmExit = model::confirmExit,
            ) { drawer ->
                ClocksScreen(model, drawer) { destination ->
                    if (active()) {
                        if (destination == null) finish() else appNavigation.switch(DrawerDestination.CLOCKS, destination)
                    }
                }
            }
        }
        AppRoute.E6B -> SingleScreenHost(DrawerDestination.E6B, database = null) { drawer, _, _ ->
            val model = viewModel<E6bViewModel>()
            SingleScreenLifecycle(onLeave = { model.finishUndo(false) })
            E6bScreen(model, drawer)
        }
        AppRoute.CHECKLISTS -> ChecklistHost()
        AppRoute.DISCLAIMER, AppRoute.STORAGE, AppRoute.SETUP -> error("Startup page in the drawer")
    }
}
