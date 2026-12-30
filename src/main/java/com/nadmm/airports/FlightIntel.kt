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
import androidx.activity.viewModels
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.withResumed
import com.google.firebase.messaging.FirebaseMessaging
import com.nadmm.airports.afd.AfdMainActivity
import com.nadmm.airports.data.DownloadActivity
import com.nadmm.airports.utils.ExternalStorageActivity
import com.nadmm.airports.utils.SystemUtils
import com.nadmm.airports.wx.WxMainActivity
import kotlinx.coroutines.launch

internal fun appMessageTopics(homeAirport: String): List<String> = buildList {
    add("all")
    if (homeAirport == "TEST") add("test")
}

class FlightIntel : ActivityBase() {
    private val startup by viewModels<StartupViewModel>()

    override fun onCreate(savedInstanceState: Bundle?) {
        val splash = installSplashScreen()
        super.onCreate(savedInstanceState)
        // This activity only routes. Let the destination draw the first frame.
        splash.setKeepOnScreenCondition { true }

        lifecycleScope.launch {
            val installed = startup.checkDatabases(dbManager::readyForLaunch)
            lifecycle.withResumed {
                if (isFinishing || isChangingConfigurations) return@withResumed
                val destination = startup.takeDestination(
                    prefDisclaimerAgreed,
                    installed.takeIf { SystemUtils.isExternalStorageAvailable },
                    prefHomeScreen,
                )
                if (destination != null) open(destination)
                finish()
            }
        }
    }

    private fun open(destination: LaunchDestination) {
        val messaging = FirebaseMessaging.getInstance()
        for (topic in appMessageTopics(prefHomeAirport)) messaging.subscribeToTopic(topic)

        val intent = when (destination) {
            LaunchDestination.DISCLAIMER -> Intent(this, DisclaimerActivity::class.java)
            LaunchDestination.STORAGE -> Intent(this, ExternalStorageActivity::class.java)
            LaunchDestination.DOWNLOADS -> Intent(this, DownloadActivity::class.java)
            LaunchDestination.AIRPORTS -> Intent(this, AfdMainActivity::class.java)
            LaunchDestination.WEATHER -> Intent(this, WxMainActivity::class.java)
        }
        // Skip the in-app fade during the system splash handoff.
        startActivity(intent, null)
    }
}
