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

import androidx.lifecycle.SavedStateHandle
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PermissionCoordinatorTest {
    private val state = SavedStateHandle()
    private val visit = PermissionCoordinator(state)
    private val now = 2.minutes.inWholeNanoseconds

    @Test
    fun missingPermissionDistinguishesNewRequestDenialAndSystemSettings() {
        assertEquals(
            LocationPermissionState.FIRST_USE, missingLocationPermission(requested = false, canAskAgain = false),
        )
        assertEquals(LocationPermissionState.DENIED, missingLocationPermission(requested = true, canAskAgain = true))
        assertEquals(LocationPermissionState.BLOCKED, missingLocationPermission(requested = true, canAskAgain = false))
        // Android can retain a prior denial when the preference is absent.
        assertEquals(LocationPermissionState.DENIED, missingLocationPermission(requested = false, canAskAgain = true))
    }

    @Test
    fun disabledLocationAndAdditionalSettingsHaveDifferentRecoveryActions() {
        assertEquals(LocationPermissionState.OFF, locationFailure(enabled = false, resolvable = false))
        assertEquals(LocationPermissionState.OFF, locationFailure(enabled = false, resolvable = true))
        assertEquals(LocationPermissionState.SETTINGS, locationFailure(enabled = true, resolvable = true))
        assertEquals(LocationPermissionState.UNAVAILABLE, locationFailure(enabled = true, resolvable = false))
    }

    @Test
    fun nearbyWaitsForBothLocationAndLoadedContentWhileFavoritesOnlyWaitsForContent() {
        assertFalse(visit.canOfferNotifications(nearby = false, loaded = false))
        for (reason in LocationPermissionState.entries - LocationPermissionState.READY) {
            visit.clear(reason)
            assertFalse(visit.canOfferNotifications(nearby = true, loaded = true))
            assertTrue(visit.canOfferNotifications(nearby = false, loaded = true))
        }
        visit.begin(now, retry = true)
        assertTrue(visit.accept(40.0, -74.0, now, now))
        assertFalse(visit.canOfferNotifications(nearby = true, loaded = false))
        assertTrue(visit.canOfferNotifications(nearby = true, loaded = true))
    }

    @Test
    fun returningFromLocationOrSwitchingSourceDoesNotChainNotificationPrompts() {
        visit.deferNotifications()
        visit.begin(now)
        assertTrue(visit.accept(40.0, -74.0, now, now))
        assertFalse(visit.canOfferNotifications(nearby = true, loaded = true))
        assertFalse(visit.canOfferNotifications(nearby = false, loaded = true))
        assertFalse(PermissionCoordinator(state).canOfferNotifications(nearby = false, loaded = true))
        assertTrue(PermissionCoordinator(SavedStateHandle()).canOfferNotifications(nearby = false, loaded = true))
    }

    @Test
    fun waitingAcrossRotationOrSourceChangesKeepsTheOriginalDeadline() {
        visit.begin(now)
        assertEquals(15.seconds, visit.remaining(now))
        val later = now + 11.seconds.inWholeNanoseconds
        visit.begin(later)
        assertEquals(4.seconds, visit.remaining(later))
        val end = now + 15.seconds.inWholeNanoseconds
        assertFalse(visit.expire(end - 1))
        assertTrue(visit.expire(end))
        assertEquals(LocationPermissionState.TIMED_OUT, visit.location)
        assertFalse(visit.expire(end))
    }

    @Test
    fun aLateFixRecoversWithoutRetry() {
        visit.begin(now)
        val later = now + 16.seconds.inWholeNanoseconds
        assertTrue(visit.expire(later))
        visit.begin(later)
        assertEquals(LocationPermissionState.TIMED_OUT, visit.location)
        assertTrue(visit.accept(40.0, -74.0, later, later))
        assertEquals(LocationPermissionState.READY, visit.location)
    }

    @Test
    fun retryAfterTimeoutStartsANewWait() {
        visit.begin(now)
        val later = now + 16.seconds.inWholeNanoseconds
        assertTrue(visit.expire(later))
        visit.begin(later, retry = true)
        assertEquals(LocationPermissionState.FINDING, visit.location)
        assertEquals(15.seconds, visit.remaining(later))
    }

    @Test
    fun aDaysOldFusedPositionImmediatelyEndsTheWaitAndSurvivesResumeUntilReplaced() {
        val opened = now + 3.days.inWholeNanoseconds
        visit.begin(opened)
        assertTrue(visit.accept(40.0, -74.0, now, opened))
        assertEquals(LocationPermissionState.READY, visit.location)
        assertEquals(0.seconds, visit.remaining(opened))
        assertFalse(visit.expire(opened + 15.seconds.inWholeNanoseconds))
        val resumed = opened + 1.hours.inWholeNanoseconds
        visit.begin(resumed)
        assertEquals(LocationPermissionState.READY, visit.location)
        assertFalse(visit.accept(41.0, -75.0, now - 1, resumed))
        assertTrue(visit.accept(41.0, -75.0, resumed, resumed))
        assertEquals(LocationPermissionState.FINDING, PermissionCoordinator(state).location)
    }

    @Test
    fun lateCacheCannotDisplaceNewerLiveFixEvenWhenStationary() {
        visit.begin(now)
        assertTrue(visit.accept(40.0, -74.0, now, now))
        assertFalse(visit.accept(41.0, -75.0, now - 1, now))
        assertFalse(visit.accept(41.0, -75.0, now, now))
        val next = now + 5.seconds.inWholeNanoseconds
        assertTrue(visit.accept(40.0, -74.0, next, next))
        assertFalse(visit.expire(now + 1.minutes.inWholeNanoseconds))
        assertFalse(visit.accept(40.0, -74.0, now, next))
    }

    @Test
    fun queuedFixesCannotRestoreNearbyAfterLosingAccessOrDisablingLocation() {
        for (reason in listOf(
            LocationPermissionState.DENIED, LocationPermissionState.BLOCKED,
            LocationPermissionState.OFF, LocationPermissionState.UNAVAILABLE,
        )) {
            visit.begin(now)
            assertTrue(visit.accept(40.0, -74.0, now, now))
            visit.clear(reason)
            assertFalse(visit.accept(40.0, -74.0, now, now))
            assertEquals(reason, visit.location)
            assertEquals(0.seconds, visit.remaining(now))
            assertFalse(visit.canOfferNotifications(nearby = true, loaded = true))
        }
    }

    @Test
    fun anAvailableFixCanResolveAnAccuracySuggestionWithoutAnotherRequest() {
        visit.clear(LocationPermissionState.SETTINGS)
        assertTrue(visit.accept(40.0, -74.0, now, now))
        assertEquals(LocationPermissionState.READY, visit.location)
    }

    @Test
    fun rejectsUndatedFutureAndInvalidDevicePositions() {
        visit.begin(now)
        assertFalse(visit.accept(40.0, -74.0, -1, now))
        assertFalse(visit.accept(40.0, -74.0, 0, now))
        assertFalse(visit.accept(40.0, -74.0, now + 1, now))
        assertFalse(visit.accept(90.1, -74.0, now, now))
        assertFalse(visit.accept(40.0, -180.1, now, now))
        assertFalse(visit.accept(Double.NaN, -74.0, now, now))
        assertFalse(visit.accept(0.0, Double.POSITIVE_INFINITY, now, now))
        assertEquals(LocationPermissionState.FINDING, visit.location)
        assertTrue(visit.accept(0.0, 0.0, now, now))
    }
}
