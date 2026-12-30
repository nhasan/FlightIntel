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
 * along with this program. If not, see <http://www.gnu.org/licenses/>.
 */
package com.nadmm.airports.library

import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.lifecycle.viewmodel.compose.viewModel
import com.nadmm.airports.ActivityBase
import com.nadmm.airports.data.DatabaseType
import com.nadmm.airports.ui.FlightIntelTheme
import com.nadmm.airports.ui.navigation.DrawerDestination
import com.nadmm.airports.ui.navigation.SingleScreenHost
import com.nadmm.airports.ui.navigation.SingleScreenLifecycle

class LibraryActivity : ActivityBase() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            FlightIntelTheme {
                SingleScreenHost(DrawerDestination.LIBRARY, DatabaseType.LIBRARY) { drawer, settings, downloads ->
                    val model: LibraryViewModel = viewModel()
                    SingleScreenLifecycle(onResume = model::resume, onLeave = model::dismissViewer)
                    LibraryScreen(model, drawer, settings, downloads)
                }
            }
        }
    }
}
