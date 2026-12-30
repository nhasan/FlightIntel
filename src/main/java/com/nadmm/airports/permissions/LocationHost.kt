/*
 * FlightIntel for Pilots
 *
 * Copyright 2026 Nadeem Hasan <nhasan@nadmm.com>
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

package com.nadmm.airports.permissions

import android.Manifest.permission.ACCESS_COARSE_LOCATION
import android.Manifest.permission.ACCESS_FINE_LOCATION
import android.content.ActivityNotFoundException
import android.content.Intent
import android.location.Location
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.core.net.toUri
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.viewmodel.compose.viewModel
import com.nadmm.airports.ActivityBase

/** Keep the launchers registered even while the initial source or a permission result is pending. */
@Composable
internal fun ActivityBase.rememberLocationHost(
    onPosition: (Location) -> Unit, onUnavailable: () -> Unit,
    onReacquiring: () -> Unit = onUnavailable,
): LocationHost {
    val coordinator: PermissionCoordinator = viewModel()
    val scope = rememberCoroutineScope()
    val position by rememberUpdatedState(onPosition)
    val unavailable by rememberUpdatedState(onUnavailable)
    val reacquiring by rememberUpdatedState(onReacquiring)
    val session = remember(this, coordinator, scope) {
        LocationSession(this, scope, coordinator, { position(it) }, { unavailable() }, { reacquiring() })
    }
    val permission = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions(), session::onRequestFinished,
    )
    val resolution = rememberLauncherForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) {
        session.onRequestFinished()
    }
    return remember(session, permission, resolution) {
        LocationHost(session) {
            session.request { state, prompt ->
                try {
                    when (state) {
                        LocationPermissionState.FIRST_USE, LocationPermissionState.DENIED ->
                            permission.launch(arrayOf(ACCESS_COARSE_LOCATION, ACCESS_FINE_LOCATION))
                        LocationPermissionState.BLOCKED -> startActivity(
                            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, "package:${packageName}".toUri())
                        )
                        LocationPermissionState.OFF, LocationPermissionState.SETTINGS -> {
                            if (prompt == null) startActivity(Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS))
                            else resolution.launch(IntentSenderRequest.Builder(prompt.resolution).build())
                        }
                        else -> Unit
                    }
                } catch (_: ActivityNotFoundException) {
                    session.launchFailed()
                } catch (_: SecurityException) {
                    session.launchFailed()
                }
            }
        }
    }
}

internal class LocationHost(private val session: LocationSession, val onAction: () -> Unit) {
    val state get() = session.coordinator.location

    /** Nonempty Favorites can use the same subscription as Nearby without showing its prompts. */
    @Composable
    fun ObserveSource(nearby: Boolean, hasFavorites: Boolean, loaded: Boolean) {
        Observe(active = nearby || hasFavorites)
        NotificationPermission(session.coordinator, nearby, loaded)
    }

    @Composable
    fun Observe(active: Boolean = true) {
        LifecycleResumeEffect(session, active) {
            if (active) session.resume() else session.deactivate()
            onPauseOrDispose { session.pause() }
        }
    }
}
