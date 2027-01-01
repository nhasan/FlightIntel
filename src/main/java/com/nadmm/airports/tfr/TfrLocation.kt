/*
 * FlightIntel for Pilots
 *
 * Copyright 2012-2026 Nadeem Hasan <nhasan@nadmm.com>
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
package com.nadmm.airports.tfr

import android.Manifest.permission.ACCESS_COARSE_LOCATION
import android.Manifest.permission.ACCESS_FINE_LOCATION
import android.content.Context
import android.content.pm.PackageManager.PERMISSION_GRANTED
import android.location.Location
import android.location.LocationManager
import android.os.SystemClock.elapsedRealtimeNanos
import com.google.android.gms.location.CurrentLocationRequest
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import com.google.android.gms.tasks.CancellationTokenSource
import com.google.android.gms.tasks.Task
import com.nadmm.airports.permissions.usableFix
import com.nadmm.airports.settings.FlightSettings
import com.nadmm.airports.settings.flightPreferences
import kotlin.coroutines.resume
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.nanoseconds
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull

private fun Context.canLocate(): Boolean {
    if (checkSelfPermission(ACCESS_FINE_LOCATION) != PERMISSION_GRANTED &&
        checkSelfPermission(ACCESS_COARSE_LOCATION) != PERMISSION_GRANTED) return false
    return getSystemService(LocationManager::class.java)?.isLocationEnabled == true
}

/** Nationwide uses the fused cache and at most one current fix per load, without prompting. */
internal fun deviceLocations(context: Context) = flow {
    if (!context.canLocate()) return@flow
    val fused = LocationServices.getFusedLocationProviderClient(context)
    // A one-time grant can expire between either access check and the provider call.
    val cached = try {
        context.locationResult(fused.lastLocation)
    } catch (_: SecurityException) {
        null
    }
    if (cached != null) {
        emit(cached)
        if ((elapsedRealtimeNanos() - cached.elapsedRealtimeNanos).nanoseconds < 1.minutes) return@flow
    }
    if (!context.canLocate()) return@flow
    val useGps = FlightSettings(context.flightPreferences).useGps
    val request = CurrentLocationRequest.Builder()
        .setPriority(if (useGps) Priority.PRIORITY_HIGH_ACCURACY else Priority.PRIORITY_BALANCED_POWER_ACCURACY)
        .setMaxUpdateAgeMillis(0)
        .build()
    val token = CancellationTokenSource()
    val current = try {
        context.locationResult(fused.getCurrentLocation(request, token.token), cached)
    } catch (_: SecurityException) {
        null
    } finally {
        token.cancel()
    }
    if (current != null) emit(current)
}

private suspend fun Context.locationResult(
    request: Task<out Location?>, previous: Location? = null,
): Location? = withTimeoutOrNull(3.seconds) {
    suspendCancellableCoroutine<Location?> { continuation ->
        request.addOnCompleteListener { task ->
            continuation.resume(if (task.isSuccessful) task.result else null)
        }
    }
}?.takeIf {
    canLocate() && usableFix(
        it.latitude, it.longitude, it.elapsedRealtimeNanos, elapsedRealtimeNanos(), previous?.elapsedRealtimeNanos,
    )
}
