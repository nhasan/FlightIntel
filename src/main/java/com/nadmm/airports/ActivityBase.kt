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
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteQueryBuilder
import android.os.Bundle
import androidx.activity.OnBackPressedCallback
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.app.ActivityOptionsCompat
import androidx.fragment.app.commit
import com.nadmm.airports.data.DatabaseManager
import com.nadmm.airports.data.DatabaseManager.Airports
import com.nadmm.airports.data.DatabaseManager.Companion.DB_FADDS
import com.nadmm.airports.data.DatabaseManager.Companion.instance
import com.nadmm.airports.data.DatabaseManager.States
import com.nadmm.airports.data.DatabaseUnavailableException
import com.nadmm.airports.data.DownloadActivity
import com.nadmm.airports.settings.FlightSettings
import com.nadmm.airports.settings.flightPreferences
import com.nadmm.airports.utils.ExternalStorageActivity

abstract class ActivityBase : AppCompatActivity() {

    lateinit var dbManager: DatabaseManager
        private set

    private lateinit var settings: FlightSettings

    /** Return true when this screen handled Back, for example to confirm leaving Clocks. */
    protected open fun deferBack(): Boolean = false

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

        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                if (supportFragmentManager.backStackEntryCount > 0) {
                    supportFragmentManager.popBackStack()
                } else if (!deferBack()) {
                    // Lastly, it will rely on the system behavior for back
                    isEnabled = false
                    onBackPressedDispatcher.onBackPressed()
                    isEnabled = true
                }
            }
        })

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

    open fun onFragmentStarted(fragment: FragmentBase) {}

    /** Leave the restored root and any open child pages in the fragment manager on recreation. */
    protected fun addFragment(type: Class<out FragmentBase>, args: Bundle?) {
        val tag = type.simpleName
        if (supportFragmentManager.findFragmentByTag(tag) == null) {
            supportFragmentManager.commit { add(R.id.fragment_container, type, args, tag) }
        }
    }

    fun getAirportDetails(siteNumber: String): Cursor? {
        val db = getDatabase(DB_FADDS)
        val builder = SQLiteQueryBuilder()
        builder.tables = "${Airports.TABLE_NAME} a LEFT OUTER JOIN ${States.TABLE_NAME} s " +
                "ON a.${Airports.ASSOC_STATE} = s.${States.STATE_CODE}"
        var c = builder.query(db, arrayOf("*"), "${Airports.SITE_NUMBER} = ?",
                arrayOf(siteNumber), null, null, null, null)
        if (!c.moveToFirst()) {
            c.close()
            c = null
        }

        return c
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

    private fun showDatabaseUnavailable() {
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
