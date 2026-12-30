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
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager.PERMISSION_GRANTED
import android.location.Location
import android.location.LocationManager
import android.os.Looper
import android.os.SystemClock.elapsedRealtimeNanos
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.core.content.edit
import com.google.android.gms.common.api.ResolvableApiException
import com.google.android.gms.location.LocationCallback
import com.google.android.gms.location.LocationResult
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.LocationSettingsRequest
import com.nadmm.airports.ActivityBase
import com.nadmm.airports.settings.flightPreferences
import com.nadmm.airports.utils.GeoUtils
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Owns device callbacks only while the host is resumed and needs a position. */
internal class LocationSession(
    private val activity: ActivityBase,
    private val scope: CoroutineScope,
    val coordinator: PermissionCoordinator,
    private val onPosition: (Location) -> Unit,
    private val onUnavailable: () -> Unit,
    private val onReacquiring: () -> Unit,
) {
    private val prefs get() = activity.flightPreferences
    private val fused by lazy { LocationServices.getFusedLocationProviderClient(activity.applicationContext) }
    private var subscription: Subscription? = null
    private var resumed = false
    private var launching = false
    private val modeChanges = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            if (resumed && !launching) restart()
        }
    }

    fun resume() {
        if (resumed) return
        resumed = true
        launching = false
        ContextCompat.registerReceiver(
            activity, modeChanges, IntentFilter(LocationManager.MODE_CHANGED_ACTION).apply {
                addAction(LocationManager.PROVIDERS_CHANGED_ACTION)
            },
            ContextCompat.RECEIVER_NOT_EXPORTED,
        )
        restart()
    }

    fun pause() {
        if (!resumed) return
        resumed = false
        activity.unregisterReceiver(modeChanges)
        stopSubscription()
    }

    fun deactivate() {
        pause()
        clearLocation(LocationPermissionState.FINDING)
    }

    /** Only a tap on the inline Nearby action may open a permission or settings prompt. */
    fun request(launch: (LocationPermissionState, ResolvableApiException?) -> Unit) {
        if (!resumed || launching) return
        when (val state = coordinator.location) {
            LocationPermissionState.FINDING, LocationPermissionState.READY -> return
            LocationPermissionState.UNAVAILABLE, LocationPermissionState.TIMED_OUT -> restart(retry = true)
            else -> {
                coordinator.deferNotifications()
                launching = true
                launch(state, subscription?.resolution)
            }
        }
    }

    fun launchFailed() {
        launching = false
        stopSubscription()
        clearLocation(LocationPermissionState.UNAVAILABLE)
    }

    fun onRequestFinished(grants: Map<String, Boolean> = emptyMap()) {
        if (grants.isNotEmpty()) prefs.edit { putBoolean(KEY_REQUESTED, grants.values.none { it }) }
        // Results can arrive before resume or synchronously while still resumed.
        val recheck = resumed && (launching || grants.isNotEmpty())
        launching = false
        if (recheck) restart()
    }

    private fun hasAccess() = activity.checkSelfPermission(ACCESS_FINE_LOCATION) == PERMISSION_GRANTED ||
        activity.checkSelfPermission(ACCESS_COARSE_LOCATION) == PERMISSION_GRANTED

    private fun permissionNeeded() = missingLocationPermission(
        requested = prefs.getBoolean(KEY_REQUESTED, false),
        canAskAgain = ActivityCompat.shouldShowRequestPermissionRationale(activity, ACCESS_COARSE_LOCATION) ||
            ActivityCompat.shouldShowRequestPermissionRationale(activity, ACCESS_FINE_LOCATION),
    )

    private fun locationEnabled() =
        activity.getSystemService(LocationManager::class.java)?.isLocationEnabled == true

    private fun restart(retry: Boolean = false) {
        stopSubscription()
        if (!hasAccess()) {
            clearLocation(permissionNeeded())
            return
        }
        // A one-time grant can expire. Let Android ask again next time.
        if (prefs.getBoolean(KEY_REQUESTED, false)) prefs.edit { remove(KEY_REQUESTED) }
        val next = Subscription()
        subscription = next
        if (locationEnabled()) {
            val hadFix = coordinator.location == LocationPermissionState.READY
            coordinator.begin(elapsedRealtimeNanos(), retry)
            if (hadFix) {
                if (coordinator.location == LocationPermissionState.READY) {
                    // Re-evaluate the radius immediately, even if the provider has no cached position.
                    coordinator.position?.let(onPosition)
                } else onReacquiring()
            }
            // Google Play services can still report the previous setting just after a change.
            // Start listening as soon as Android allows it. Resolve settings only if needed.
            next.subscribe()
        } else {
            clearLocation(LocationPermissionState.OFF)
            next.checkSettings()
        }
    }

    private fun stopSubscription() {
        val previous = subscription
        subscription = null
        previous?.stop()
    }

    private fun clearLocation(reason: LocationPermissionState) {
        coordinator.clear(reason)
        onUnavailable()
    }

    /** Ignore late settings, cache and update callbacks once this session has ended. */
    private inner class Subscription : LocationCallback() {
        private val request = GeoUtils.buildLocationRequest(5_000, activity.prefUseGps)
        private var timer: Job? = null
        private var subscribed = false
        var resolution: ResolvableApiException? = null
            private set

        fun checkSettings() {
            val reason = coordinator.location
            val settings = LocationSettingsRequest.Builder().addLocationRequest(request).build()
            LocationServices.getSettingsClient(activity).checkLocationSettings(settings)
                .addOnCompleteListener { task ->
                    if (subscription !== this || coordinator.location != reason) return@addOnCompleteListener
                    val wasEnabled = reason != LocationPermissionState.OFF
                    if (!hasAccess() || locationEnabled() != wasEnabled) {
                        restart()
                        return@addOnCompleteListener
                    }
                    resolution = task.exception as? ResolvableApiException
                    if (wasEnabled && resolution != null) coordinator.clear(LocationPermissionState.SETTINGS)
                }
        }

        fun subscribe() {
            if (coordinator.location == LocationPermissionState.TIMED_OUT) checkSettings() else watchPosition()
            try {
                subscribed = true
                fused.requestLocationUpdates(request, this, Looper.getMainLooper())
                    .addOnCompleteListener { task ->
                        if (subscription === this && subscribed && !task.isSuccessful) failed(task.exception)
                    }
                fused.lastLocation.addOnSuccessListener { if (it != null) receive(it) }
            } catch (error: SecurityException) {
                failed(error)
            }
        }

        private fun failed(error: Exception?) {
            stop()
            resolution = error as? ResolvableApiException
            val reason = if (hasAccess()) locationFailure(locationEnabled(), resolution != null) else permissionNeeded()
            clearLocation(reason)
        }

        override fun onLocationResult(result: LocationResult) {
            result.lastLocation?.let(::receive)
        }

        private fun receive(location: Location) {
            if (subscription !== this || !subscribed) return
            if (!hasAccess() || !locationEnabled()) {
                restart()
                return
            }
            if (!coordinator.accept(location, elapsedRealtimeNanos())) return
            watchPosition()
            onPosition(location)
        }

        private fun watchPosition() {
            timer?.cancel()
            timer = scope.launch {
                var remaining = coordinator.remaining(elapsedRealtimeNanos())
                while (remaining.isPositive()) {
                    delay(remaining)
                    remaining = coordinator.remaining(elapsedRealtimeNanos())
                }
                // Retry is now available, but we're still listening. Keep a manual map view
                // while waiting for a late fix, just as on return with an expired one.
                if (subscription === this@Subscription && coordinator.expire(elapsedRealtimeNanos())) {
                    onReacquiring()
                    checkSettings()
                }
            }
        }

        fun stop() {
            timer?.cancel()
            if (subscribed) {
                subscribed = false
                fused.removeLocationUpdates(this)
            }
        }
    }

    private companion object {
        const val KEY_REQUESTED = "location_permission_requested"
    }
}
