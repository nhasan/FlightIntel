/*
 * FlightIntel for Pilots
 *
 * Copyright 2015-2026 Nadeem Hasan <nhasan@nadmm.com>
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

import android.Manifest.permission.ACCESS_COARSE_LOCATION
import android.Manifest.permission.ACCESS_FINE_LOCATION
import android.content.ActivityNotFoundException
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager.PERMISSION_GRANTED
import android.location.Location
import android.location.LocationManager
import android.os.Bundle
import android.os.Looper
import android.os.SystemClock.elapsedRealtimeNanos
import android.provider.Settings
import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.core.content.edit
import androidx.core.net.toUri
import androidx.core.os.BundleCompat
import androidx.fragment.app.viewModels
import androidx.lifecycle.lifecycleScope
import com.google.android.gms.common.api.ResolvableApiException
import com.google.android.gms.location.LocationCallback
import com.google.android.gms.location.LocationResult
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.LocationSettingsRequest
import com.nadmm.airports.data.DatabaseManager.LocationColumns
import com.nadmm.airports.permissions.LocationPermissionState
import com.nadmm.airports.permissions.PermissionCoordinator
import com.nadmm.airports.permissions.locationFailure
import com.nadmm.airports.permissions.missingLocationPermission
import com.nadmm.airports.settings.flightPreferences
import com.nadmm.airports.utils.GeoUtils
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Nearby screens follow the device while visible, unless opened with a fixed airport or station. */
abstract class LocationFragmentBase : FragmentBase() {
    protected var isLocationUpdateEnabled = false
        private set
    protected var lastLocation: Location? = null
        private set
    protected val nearbyRadius get() = activityBase.prefNearbyRadius
    private val coordinator by viewModels<PermissionCoordinator>()
    internal val devicePermissions get() = if (isLocationUpdateEnabled) coordinator else null
    private val prefs get() = requireContext().flightPreferences
    private val fused by lazy { LocationServices.getFusedLocationProviderClient(applicationContext) }
    private lateinit var permissionLauncher: ActivityResultLauncher<Array<String>>
    private lateinit var resolutionLauncher: ActivityResultLauncher<IntentSenderRequest>
    private var session: DeviceSession? = null
    private var launching = false
    private val modeChanges = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            if (isResumed && !launching && locationUse != LocationUse.INACTIVE) resumeLocation()
        }
    }

    /** Favorites can use existing access. Empty Favorites and an undecided source need no updates. */
    protected enum class LocationUse { INACTIVE, OPTIONAL, REQUIRED }

    protected var locationUse = LocationUse.REQUIRED
        set(value) {
            if (field == value) return
            field = value
            if (isResumed && isLocationUpdateEnabled) resumeLocation()
        }

    protected fun selectLocationSource(nearby: Boolean, hasFavorites: Boolean) {
        if (!isLocationUpdateEnabled) return
        locationUse = when {
            nearby -> LocationUse.REQUIRED
            hasFavorites -> LocationUse.OPTIONAL
            else -> LocationUse.INACTIVE
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        lastLocation = arguments?.let {
            BundleCompat.getParcelable(it, LocationColumns.LOCATION, Location::class.java)
        }
        isLocationUpdateEnabled = lastLocation == null
        if (!isLocationUpdateEnabled) return

        permissionLauncher = registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { result ->
            if (result.isNotEmpty()) {
                prefs.edit { putBoolean(KEY_REQUESTED, result.values.none { it }) }
            }
            onRequestFinished()
        }
        resolutionLauncher = registerForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) {
            onRequestFinished()
        }
    }

    override fun onResume() {
        super.onResume()
        if (!isLocationUpdateEnabled) {
            startLocationTask()
            return
        }
        ContextCompat.registerReceiver(
            requireContext(), modeChanges, IntentFilter(LocationManager.MODE_CHANGED_ACTION).apply {
                addAction(LocationManager.PROVIDERS_CHANGED_ACTION)
            },
            ContextCompat.RECEIVER_NOT_EXPORTED,
        )
        launching = false
        if (locationUse != LocationUse.INACTIVE) resumeLocation()
    }

    override fun onPause() {
        if (isLocationUpdateEnabled) {
            requireContext().unregisterReceiver(modeChanges)
            stopSession()
        }
        super.onPause()
    }

    private fun onRequestFinished() {
        launching = false
        // Activity results can arrive before resume, or synchronously while still resumed.
        if (isResumed) resumeLocation()
    }

    private fun hasAccess() = requireContext().checkSelfPermission(ACCESS_FINE_LOCATION) == PERMISSION_GRANTED ||
        requireContext().checkSelfPermission(ACCESS_COARSE_LOCATION) == PERMISSION_GRANTED

    private fun permissionNeeded() = missingLocationPermission(
        requested = prefs.getBoolean(KEY_REQUESTED, false),
        canAskAgain = ActivityCompat.shouldShowRequestPermissionRationale(requireActivity(), ACCESS_COARSE_LOCATION) ||
            ActivityCompat.shouldShowRequestPermissionRationale(requireActivity(), ACCESS_FINE_LOCATION),
    )

    private fun locationEnabled() =
        requireContext().getSystemService(LocationManager::class.java)?.isLocationEnabled == true

    private fun resumeLocation(retry: Boolean = false) {
        stopSession()
        if (locationUse == LocationUse.INACTIVE) {
            clearLocation(LocationPermissionState.FINDING)
            return
        }
        if (!hasAccess()) {
            clearLocation(permissionNeeded())
            return
        }
        // A one-time grant can expire. Let Android ask again next time.
        if (prefs.getBoolean(KEY_REQUESTED, false)) prefs.edit { remove(KEY_REQUESTED) }
        val next = DeviceSession()
        session = next
        if (locationEnabled()) {
            val hadFix = coordinator.location == LocationPermissionState.READY
            coordinator.begin(elapsedRealtimeNanos(), retry)
            if (hadFix && coordinator.location != LocationPermissionState.READY) discardPosition()
            // Google Play services can still report the previous setting just after a change.
            // Start listening as soon as Android allows it. Resolve settings only if needed.
            next.subscribe()
        } else {
            clearLocation(LocationPermissionState.OFF)
            next.checkSettings()
        }
    }

    /** Only a tap in the inline Nearby state may launch a system prompt. */
    internal fun handleLocationAction() {
        if (launching || !isResumed || !isLocationUpdateEnabled || locationUse != LocationUse.REQUIRED) return
        val state = coordinator.location
        if (state == LocationPermissionState.FINDING || state == LocationPermissionState.READY) return
        if (state == LocationPermissionState.UNAVAILABLE || state == LocationPermissionState.TIMED_OUT) {
            resumeLocation(retry = true)
            return
        }
        coordinator.deferNotifications()
        launching = true
        try {
            when (state) {
                LocationPermissionState.FIRST_USE, LocationPermissionState.DENIED ->
                    permissionLauncher.launch(arrayOf(ACCESS_COARSE_LOCATION, ACCESS_FINE_LOCATION))
                LocationPermissionState.BLOCKED -> startActivity(
                    Intent(
                        Settings.ACTION_APPLICATION_DETAILS_SETTINGS, "package:${requireContext().packageName}".toUri(),
                    )
                )
                LocationPermissionState.OFF, LocationPermissionState.SETTINGS -> {
                    val resolution = session?.resolution
                    if (resolution == null) startActivity(Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS))
                    else resolutionLauncher.launch(IntentSenderRequest.Builder(resolution.resolution).build())
                }
            }
        } catch (_: ActivityNotFoundException) {
            launching = false
            clearLocation(LocationPermissionState.UNAVAILABLE)
        } catch (_: SecurityException) {
            launching = false
            clearLocation(LocationPermissionState.UNAVAILABLE)
        }
    }

    private fun stopSession() {
        val previous = session
        session = null
        previous?.stop()
    }

    private fun clearLocation(reason: LocationPermissionState) {
        coordinator.clear(reason)
        discardPosition()
    }

    private fun discardPosition() {
        lastLocation = null
        onLocationUnavailable()
    }

    /** Ignore late settings, cache and update callbacks once this session has ended. */
    private inner class DeviceSession : LocationCallback() {
        private val request = GeoUtils.buildLocationRequest(5_000, activityBase.prefUseGps)
        private var timer: Job? = null
        private var subscribed = false
        var resolution: ResolvableApiException? = null
            private set

        fun checkSettings() {
            val reason = coordinator.location
            val settings = LocationSettingsRequest.Builder().addLocationRequest(request).build()
            LocationServices.getSettingsClient(requireContext()).checkLocationSettings(settings)
                .addOnCompleteListener { task ->
                    if (session !== this || coordinator.location != reason) return@addOnCompleteListener
                    val wasEnabled = reason != LocationPermissionState.OFF
                    if (!hasAccess() || locationEnabled() != wasEnabled) {
                        resumeLocation()
                        return@addOnCompleteListener
                    }
                    resolution = task.exception as? ResolvableApiException
                    if (wasEnabled && resolution != null) coordinator.clear(LocationPermissionState.SETTINGS)
                }
        }

        fun subscribe() {
            if (coordinator.location == LocationPermissionState.TIMED_OUT) checkSettings() else watchPosition()
            try {
                fused.requestLocationUpdates(request, this, Looper.getMainLooper())
                    .addOnCompleteListener { task ->
                        if (session === this && !task.isSuccessful) failed(task.exception)
                    }
                subscribed = true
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
            if (session !== this || !subscribed) return
            if (!hasAccess() || !locationEnabled()) {
                resumeLocation()
                return
            }
            val accepted = coordinator.accept(
                location.latitude, location.longitude, location.elapsedRealtimeNanos, elapsedRealtimeNanos(),
            )
            if (!accepted) return
            watchPosition()
            onLocationUpdate(location)
            val previous = lastLocation
            if (previous == null || location.distanceTo(previous) > refreshDistanceMeters) {
                lastLocation = location
                startLocationTask()
            }
        }

        private fun watchPosition() {
            timer?.cancel()
            timer = viewLifecycleOwner.lifecycleScope.launch {
                var remaining = coordinator.remaining(elapsedRealtimeNanos())
                while (remaining.isPositive()) {
                    delay(remaining)
                    remaining = coordinator.remaining(elapsedRealtimeNanos())
                }
                // Leave the subscription active. A late fix can recover without a manual retry.
                if (session === this@DeviceSession && coordinator.expire(elapsedRealtimeNanos())) {
                    discardPosition()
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

    protected abstract fun startLocationTask()
    protected abstract fun onLocationUnavailable()

    /** The map can track every fix while the list only updates after significant movement. */
    protected open fun onLocationUpdate(location: Location) {}
    protected open val refreshDistanceMeters: Float = 500f

    private companion object {
        const val KEY_REQUESTED = "location_permission_requested"
    }
}
