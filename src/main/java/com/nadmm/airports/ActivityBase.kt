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

package com.nadmm.airports

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.core.app.ActivityOptionsCompat
import com.nadmm.airports.data.DatabaseManager
import com.nadmm.airports.data.DatabaseManager.Companion.instance
import com.nadmm.airports.settings.FlightSettings
import com.nadmm.airports.settings.flightPreferences

abstract class ActivityBase : ComponentActivity() {

    internal val appNavigation by viewModels<AppNavigationViewModel>()

    lateinit var dbManager: DatabaseManager
        private set

    private lateinit var settings: FlightSettings

    val prefHomeAirport get() = settings.homeAirport
    val prefUseGps get() = settings.useGps
    val prefNearbyRadius get() = settings.radiusNm
    protected var prefDisclaimerAgreed: Boolean
        get() = settings.disclaimerAgreed
        set(value) { settings.disclaimerAgreed = value }
    val prefShowLocalTime get() = settings.localTime
    internal val prefHomeScreen get() = settings.homeScreen
    val prefAlwaysShowNearby get() = settings.alwaysNearby

    override fun onCreate(savedInstanceState: Bundle?) {
        settings = FlightSettings(flightPreferences)
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)

        dbManager = instance(this)
    }

    override fun startActivity(intent: Intent?) {
        val options = ActivityOptionsCompat.makeCustomAnimation(
            this,
            R.anim.fade_in, // Animation for the new Activity entering
            R.anim.fade_out  // Animation for the current Activity exiting
        )
        startActivity(intent, options.toBundle())
    }

    internal fun showDatabaseUnavailable() {
        if (!isFinishing && !isDestroyed) appNavigation.recover(storageAvailable = dbManager.databaseDirectory != null)
    }
}
