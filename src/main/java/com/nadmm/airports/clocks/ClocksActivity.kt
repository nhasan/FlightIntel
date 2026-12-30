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

package com.nadmm.airports.clocks

import android.os.Build
import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.lifecycle.viewmodel.compose.viewModel
import com.nadmm.airports.ActivityBase
import com.nadmm.airports.ui.FlightIntelTheme
import com.nadmm.airports.ui.navigation.AppDrawerContent
import com.nadmm.airports.ui.navigation.DrawerDestination
import com.nadmm.airports.ui.navigation.SingleScreenHost
import com.nadmm.airports.ui.navigation.SingleScreenLifecycle
import com.nadmm.airports.ui.navigation.openDestination

class ClocksActivity : ActivityBase() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (savedInstanceState != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            // Reveal restored timers immediately when their first frame is ready.
            splashScreen.setOnExitAnimationListener { it.remove() }
        }
        setContent {
            FlightIntelTheme {
                SingleScreenHost(database = null) { navigation, active, open ->
                    val model = viewModel<ClocksViewModel>()
                    SingleScreenLifecycle(onResume = model::refreshPreferences, onLeave = model::leave)
                    AppDrawerContent(
                        DrawerDestination.CLOCKS, navigation.drawer, active, open, confirmExit = model::confirmExit,
                    ) { drawer ->
                        ClocksScreen(model, drawer) { destination ->
                            if (active()) {
                                if (destination == null) finish() else openDestination(destination)
                            }
                        }
                    }
                }
            }
        }
    }
}
