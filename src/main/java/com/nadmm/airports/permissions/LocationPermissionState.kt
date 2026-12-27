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

import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

internal enum class LocationPermissionState {
    FIRST_USE, DENIED, BLOCKED, OFF, SETTINGS, FINDING, TIMED_OUT, UNAVAILABLE, READY,
}

/** Android returns false for the rationale both before the first request and after a permanent denial. */
internal fun missingLocationPermission(requested: Boolean, canAskAgain: Boolean): LocationPermissionState = when {
    canAskAgain -> LocationPermissionState.DENIED
    requested -> LocationPermissionState.BLOCKED
    else -> LocationPermissionState.FIRST_USE
}

internal fun locationFailure(enabled: Boolean, resolvable: Boolean) = when {
    !enabled -> LocationPermissionState.OFF
    resolvable -> LocationPermissionState.SETTINGS
    else -> LocationPermissionState.UNAVAILABLE
}

internal val locationTimeout = 15.seconds
internal val maximumFixAge = 1.minutes

/** Use time since boot, independent of clock changes, for both cached and live device fixes. */
internal fun usableFix(
    latitude: Double, longitude: Double, measured: Long, now: Long, previous: Long?,
): Boolean = latitude in -90.0..90.0 && longitude in -180.0..180.0 &&
    measured > 0 && measured <= now && now - measured < maximumFixAge.inWholeNanoseconds &&
    (previous == null || measured >= previous)
