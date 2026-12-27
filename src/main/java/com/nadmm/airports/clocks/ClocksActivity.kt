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
import android.view.View
import androidx.activity.viewModels
import androidx.compose.ui.platform.ComposeView
import com.nadmm.airports.ActivityBase
import com.nadmm.airports.R
import com.nadmm.airports.ui.FlightIntelTheme

class ClocksActivity : ActivityBase() {
    private val model: ClocksViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (savedInstanceState != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            // Reveal restored timers immediately when their first frame is ready.
            splashScreen.setOnExitAnimationListener { it.remove() }
        }
        setContentView(R.layout.activity_compose_drawer)
        findViewById<ComposeView>(R.id.compose_view).setContent {
            FlightIntelTheme {
                ClocksScreen(model, openDrawer = ::openNavDrawer) { destination ->
                    if (destination == View.NO_ID) finish() else goToNavDrawerItem(destination)
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        model.refreshPreferences()
    }

    override fun deferExit(destination: Int) = model.confirmExit(destination)

    override val selfNavDrawerItem: Int
        get() = R.id.navdrawer_clocks
}
