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
import androidx.activity.viewModels
import com.nadmm.airports.ActivityBase
import com.nadmm.airports.ui.navigation.DrawerDestination
import com.nadmm.airports.ui.navigation.openDestination
import com.nadmm.airports.ui.navigation.setDrawerContent

class ClocksActivity : ActivityBase() {
    private val model: ClocksViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (savedInstanceState != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            // Reveal restored timers immediately when their first frame is ready.
            splashScreen.setOnExitAnimationListener { it.remove() }
        }
        setDrawerContent(DrawerDestination.CLOCKS, confirmExit = model::confirmExit) { openDrawer ->
            ClocksScreen(model, openDrawer = openDrawer) { destination ->
                if (destination == null) finish() else openDestination(destination)
            }
        }
    }

    override fun onResume() {
        super.onResume()
        model.refreshPreferences()
    }

    override fun deferBack() = model.confirmExit(null)
}
