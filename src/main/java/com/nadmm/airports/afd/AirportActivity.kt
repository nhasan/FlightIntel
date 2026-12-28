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

package com.nadmm.airports.afd

import android.content.Intent
import android.os.Bundle
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.ui.platform.ComposeView
import androidx.core.view.isVisible
import androidx.fragment.app.commit
import com.nadmm.airports.ActivityBase
import com.nadmm.airports.FragmentBase
import com.nadmm.airports.R
import com.nadmm.airports.afd.navaid.NearbyNavaidsFragment
import com.nadmm.airports.ui.FlightIntelTheme

/** Only pages opened inside Airport Details use its toolbar and child back stack. */
internal val FragmentBase.airportHost: AirportActivity get() = activityBase as AirportActivity

class AirportActivity : ActivityBase() {
    internal val toolbar = AirportToolbarState()

    @OptIn(ExperimentalMaterial3Api::class)
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_airport)
        findViewById<ComposeView>(R.id.airport_toolbar).setContent {
            FlightIntelTheme {
                AirportToolbar(
                    toolbar.title, toolbar.subtitle, onBackPressedDispatcher::onBackPressed,
                    search = { startActivity(Intent(this, SearchActivity::class.java)) },
                )
            }
        }
        addFragment(AirportDetailsFragment::class.java, intent.extras)
    }

    override fun onFragmentStarted(fragment: FragmentBase) {
        super.onFragmentStarted(fragment)
        // Nearby pagers own their toolbar so sorting and counts follow the selected tab.
        findViewById<ComposeView>(R.id.airport_toolbar).isVisible =
            fragment !is NearbyAirportsFragment && fragment !is NearbyNavaidsFragment
    }

    internal fun openPage(type: Class<out FragmentBase>, args: Bundle) {
        val tag = type.simpleName
        supportFragmentManager.commit {
            replace(R.id.fragment_container, type, args, tag)
            addToBackStack(tag)
        }
    }
}
