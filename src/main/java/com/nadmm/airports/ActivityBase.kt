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
import android.database.sqlite.SQLiteDatabase
import android.os.Bundle
import androidx.activity.addCallback
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.app.ActivityOptionsCompat
import com.nadmm.airports.data.DatabaseManager
import com.nadmm.airports.data.DatabaseManager.Companion.instance
import com.nadmm.airports.data.DatabaseUnavailableException
import com.nadmm.airports.data.DownloadActivity
import com.nadmm.airports.settings.FlightSettings
import com.nadmm.airports.settings.flightPreferences
import com.nadmm.airports.utils.ExternalStorageActivity

abstract class ActivityBase : AppCompatActivity() {

    lateinit var dbManager: DatabaseManager
        private set

    private lateinit var settings: FlightSettings

    /** Only screens with an exit condition need to intercept the system's default Back gesture. */
    protected fun interceptBack(handle: () -> Boolean) {
        onBackPressedDispatcher.addCallback(this) {
            if (handle()) return@addCallback
            isEnabled = false
            try {
                onBackPressedDispatcher.onBackPressed()
            } finally {
                isEnabled = true
            }
        }
    }

    val prefHomeAirport get() = settings.homeAirport
    val prefUseGps get() = settings.useGps
    val prefNearbyRadius get() = settings.radiusNm
    val prefAutoDownloadOnMeteredNetwork get() = settings.mobileData
    val prefDisclaimerAgreed get() = settings.disclaimerAgreed
    val prefShowLocalTime get() = settings.localTime
    internal val prefHomeScreen get() = settings.homeScreen
    val prefAlwaysShowNearby get() = settings.alwaysNearby

    override fun onCreate(savedInstanceState: Bundle?) {
        settings = FlightSettings(flightPreferences)

        enableEdgeToEdge()

        // Follow system night mode setting
        AppCompatDelegate.setDefaultNightMode(AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM)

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

    /**
     * The database of [type], for a query a screen runs in a coroutine, often
     * off the main thread. When it can't be opened, this screen gives way to
     * the storage retry dialog or to Download, and the query is cancelled with
     * [DatabaseUnavailableException] rather than crashing the app.
     */
    fun getDatabase(type: String): SQLiteDatabase =
        dbManager.getDatabase(type) ?: run {
            runOnUiThread(::showDatabaseUnavailable)
            throw DatabaseUnavailableException(type)
        }

    internal fun showDatabaseUnavailable() {
        // Several queries can fail together; the first one redirects
        if (isFinishing || isDestroyed) return
        val intent = if (dbManager.databaseDirectory == null) {
            Intent(this, ExternalStorageActivity::class.java)
        } else {
            DownloadActivity.setupIntent(this)
        }
        startActivity(intent)
        finish()
    }
}
