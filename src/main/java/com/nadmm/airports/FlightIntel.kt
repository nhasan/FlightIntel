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

import android.os.Bundle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.res.stringResource
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.viewmodel.compose.rememberViewModelStoreProvider
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.withResumed
import com.google.firebase.messaging.FirebaseMessaging
import com.nadmm.airports.about.DisclaimerScreen
import com.nadmm.airports.data.DownloadScreen
import com.nadmm.airports.ui.FlightIntelTheme
import com.nadmm.airports.ui.navigation.AppNavDisplay
import com.nadmm.airports.ui.navigation.MainDestination
import com.nadmm.airports.ui.navigation.appEntry
import com.nadmm.airports.utils.SystemUtils

internal fun appMessageTopics(homeAirport: String): List<String> = buildList {
    add("all")
    if (homeAirport == "TEST") add("test")
}

class FlightIntel : ActivityBase() {
    override fun onCreate(savedInstanceState: Bundle?) {
        val splash = installSplashScreen()
        super.onCreate(savedInstanceState)
        var ready = false
        splash.setKeepOnScreenCondition { !ready }
        setContent {
            FlightIntelTheme {
                if (appNavigation.checking) LaunchedEffect(appNavigation) {
                    val installed = appNavigation.checkDatabases(dbManager::readyForLaunch)
                    lifecycle.withResumed {
                        if (!isFinishing && !isChangingConfigurations) {
                            appNavigation.takeDestination(
                                prefDisclaimerAgreed,
                                installed.takeIf { SystemUtils.isExternalStorageAvailable },
                                prefHomeScreen,
                            )
                        }
                    }
                }
                appNavigation.current?.let { current ->
                    AppNavDisplay(listOf(current), rememberViewModelStoreProvider(), ::finish) { page ->
                        appEntry(page) { Destination(page) }
                    }
                    SideEffect { ready = true }
                }
            }
        }
        if (savedInstanceState == null) {
            val messaging = FirebaseMessaging.getInstance()
            for (topic in appMessageTopics(prefHomeAirport)) messaging.subscribeToTopic(topic)
        }
    }

    @Composable
    private fun Destination(page: AppRoute) {
        val entry = LocalLifecycleOwner.current.lifecycle
        fun active() = !isFinishing && appNavigation.current == page && !appNavigation.checking &&
            entry.currentState == Lifecycle.State.RESUMED
        fun exit() {
            if (active()) finish()
        }
        fun retry() {
            if (active()) appNavigation.retry(page)
        }
        when (page) {
            AppRoute.DISCLAIMER -> {
                BackHandler(onBack = ::exit)
                DisclaimerScreen { agreed ->
                    if (!active()) return@DisclaimerScreen
                    if (!agreed) return@DisclaimerScreen finish()
                    prefDisclaimerAgreed = true
                    appNavigation.retry(page)
                }
            }
            AppRoute.STORAGE -> AlertDialog(
                onDismissRequest = ::exit,
                title = { Text(stringResource(R.string.database_storage_unavailable)) },
                text = { Text(stringResource(R.string.database_storage_retry)) },
                confirmButton = {
                    TextButton(onClick = ::retry) { Text(stringResource(R.string.try_again)) }
                },
                dismissButton = {
                    TextButton(onClick = ::exit) { Text(stringResource(android.R.string.cancel)) }
                },
            )
            AppRoute.SETUP -> DownloadScreen(
                model = viewModel(), setup = true, localTime = prefShowLocalTime,
                back = ::exit, onContinue = ::retry,
            )
            else -> MainDestination(page)
        }
    }
}
