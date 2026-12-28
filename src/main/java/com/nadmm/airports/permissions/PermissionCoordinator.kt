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

import android.location.Location
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import kotlin.time.Duration
import kotlin.time.Duration.Companion.nanoseconds

/**
 * One visit to a device-relative screen. Rotation keeps the wait and latest fix in memory.
 * Only the notification deferral survives process recreation.
 */
internal class PermissionCoordinator(private val saved: SavedStateHandle) : ViewModel() {
    var location by mutableStateOf(LocationPermissionState.FINDING)
        private set
    private var deferred by mutableStateOf(saved[DEFERRED] ?: false)
    private var waitingSince: Long? = null
    private var lastFix: Long? = null
    var position: Location? = null
        private set

    fun deferNotifications() {
        deferred = true
        saved[DEFERRED] = true
    }

    fun canOfferNotifications(nearby: Boolean, loaded: Boolean): Boolean =
        !deferred && loaded && (!nearby || location == LocationPermissionState.READY)

    /** Keep the same deadline across source changes and rotation. */
    fun begin(now: Long, retry: Boolean = false) {
        if (location == LocationPermissionState.READY && remaining(now) > Duration.ZERO) return
        if (location == LocationPermissionState.TIMED_OUT && !retry) return
        if (waitingSince == null || retry) waitingSince = now
        lastFix = null
        position = null
        location = LocationPermissionState.FINDING
    }

    fun accept(fix: Location, now: Long): Boolean {
        if (!accept(fix.latitude, fix.longitude, fix.elapsedRealtimeNanos, now)) return false
        position = Location(fix)
        return true
    }

    fun accept(latitude: Double, longitude: Double, measured: Long, now: Long): Boolean {
        when (location) {
            LocationPermissionState.FINDING, LocationPermissionState.READY,
            LocationPermissionState.TIMED_OUT, LocationPermissionState.SETTINGS -> Unit
            else -> return false
        }
        if (!usableFix(latitude, longitude, measured, now, lastFix)) return false
        lastFix = measured
        waitingSince = null
        location = LocationPermissionState.READY
        return true
    }

    fun remaining(now: Long): Duration {
        lastFix?.let { return maximumFixAge - (now - it).nanoseconds }
        waitingSince?.let { return locationTimeout - (now - it).nanoseconds }
        return Duration.ZERO
    }

    fun expire(now: Long): Boolean {
        if ((lastFix == null && waitingSince == null) || remaining(now).isPositive()) return false
        clear(LocationPermissionState.TIMED_OUT)
        return true
    }

    fun clear(reason: LocationPermissionState) {
        lastFix = null
        position = null
        waitingSince = null
        location = reason
    }

    private companion object {
        const val DEFERRED = "defer_notifications"
    }
}
