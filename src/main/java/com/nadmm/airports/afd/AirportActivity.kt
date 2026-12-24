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
import android.view.MotionEvent
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.core.view.isVisible
import com.nadmm.airports.FragmentActivityBase
import com.nadmm.airports.FragmentBase
import com.nadmm.airports.R
import com.nadmm.airports.datis.DatisFragment
import com.nadmm.airports.ui.FlightIntelTheme

class AirportActivity : FragmentActivityBase(R.layout.activity_airport) {
    private var heading by mutableStateOf("Airport Details")
    private var subtitle by mutableStateOf<String?>(null)
    private var showRefresh by mutableStateOf(false)
    private var startedBelowTop = false

    @OptIn(ExperimentalMaterial3Api::class)
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        findViewById<ComposeView>(R.id.airport_toolbar).setContent {
            FlightIntelTheme {
                AirportToolbar(
                    heading, subtitle, onBackPressedDispatcher::onBackPressed,
                    search = { startActivity(Intent(this, SearchActivity::class.java)) },
                ) {
                    if (showRefresh) {
                        IconButton(onClick = ::requestDataRefresh) {
                            Icon(painterResource(R.drawable.ic_outline_refresh_24), stringResource(R.string.refresh))
                        }
                    }
                }
            }
        }
        addFragment(AirportDetailsFragment::class.java, intent.extras)
    }

    // A long swipe back to the top can leave unconsumed scroll for the refresh layout.
    // Only a new pull from the top should request another round of downloads.
    override fun dispatchTouchEvent(event: MotionEvent): Boolean {
        if (event.actionMasked == MotionEvent.ACTION_DOWN) startedBelowTop = super.canSwipeRefreshChildScrollUp()
        return super.dispatchTouchEvent(event)
    }

    override fun canSwipeRefreshChildScrollUp() = startedBelowTop || super.canSwipeRefreshChildScrollUp()

    override fun onFragmentStarted(fragment: FragmentBase) {
        super.onFragmentStarted(fragment)
        // Nearby Airports owns its bar so sorting and counts follow its list.
        findViewById<ComposeView>(R.id.airport_toolbar).isVisible = fragment !is NearbyAirportsFragment
        showRefresh = fragment is DatisFragment
    }

    override fun setActionBarTitle(title: String, subtitle: String?) {
        heading = title
        this.subtitle = subtitle
    }

    override fun setActionBarSubtitle(subtitle: String) {
        this.subtitle = subtitle
    }
}
