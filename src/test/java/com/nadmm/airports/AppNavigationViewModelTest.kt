package com.nadmm.airports

import androidx.lifecycle.SavedStateHandle
import com.nadmm.airports.settings.HomeScreen
import com.nadmm.airports.ui.navigation.DrawerDestination
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

class AppNavigationViewModelTest {
    private fun navigation() = AppNavigationViewModel(SavedStateHandle())

    @Test fun eachMainSelectionReplacesTheRootAndRestoresWithoutReplayingStartup() {
        val saved = SavedStateHandle()
        val app = AppNavigationViewModel(saved)
        app.takeDestination(true, true, HomeScreen.WEATHER)
        var current = DrawerDestination.WEATHER
        for (next in DrawerDestination.entries.filter { it.replacesScreen }) {
            app.switch(current, next)
            assertEquals(next.route, app.current)
            app.switch(current, current)
            assertEquals(next.route, app.current)
            val restored = AppNavigationViewModel(SavedStateHandle(saved.keys().associateWith { saved.get<Any>(it) }))
            assertFalse(restored.checking)
            assertNull(restored.takeDestination(true, true, HomeScreen.WEATHER))
            assertEquals(next.route, restored.current)
            current = next
        }
    }

    @Test fun temporaryPagesAndStaleEventsCannotReplaceTheRoot() {
        val app = navigation()
        app.switch(DrawerDestination.SETTINGS, DrawerDestination.CLOCKS)
        assertNull(app.current)
        app.takeDestination(true, true, HomeScreen.AIRPORTS)
        for (visit in DrawerDestination.entries.filterNot { it.replacesScreen }) {
            app.switch(DrawerDestination.AIRPORTS, visit)
            assertEquals(AppRoute.AIRPORTS, app.current)
        }
        app.retry(AppRoute.AIRPORTS)
        assertFalse(app.checking)
        app.recover(storageAvailable = false)
        app.switch(DrawerDestination.AIRPORTS, DrawerDestination.CLOCKS)
        app.recover(storageAvailable = true)
        assertEquals(AppRoute.STORAGE, app.current)
    }

    @Test fun acceptanceRetryAndSetupEachRecheckBeforeShowingThePreferredHome() {
        val saved = SavedStateHandle()
        val app = AppNavigationViewModel(saved)
        fun check(accepted: Boolean, installed: Boolean?) =
            app.takeDestination(accepted, installed, HomeScreen.WEATHER)
        assertEquals(AppRoute.DISCLAIMER, check(false, null))
        app.retry(AppRoute.STORAGE)
        assertFalse(app.checking)
        app.retry(AppRoute.DISCLAIMER)
        assertTrue(AppNavigationViewModel(saved).checking)
        assertEquals(AppRoute.STORAGE, check(true, null))
        app.retry(AppRoute.STORAGE)
        assertEquals(AppRoute.SETUP, check(true, false))
        app.retry(AppRoute.SETUP)
        assertEquals(AppRoute.WEATHER, check(true, true))
        app.recover(storageAvailable = true)
        assertEquals(AppRoute.SETUP, app.current)
        assertNull(check(true, true))
    }

    @Test fun disclaimerComesFirstEvenWhenStorageOrDataIsMissing() {
        for (installed in listOf(null, false, true)) {
            val startup = navigation()
            assertEquals(AppRoute.DISCLAIMER, startup.takeDestination(false, installed, HomeScreen.WEATHER))
        }
    }

    @Test fun storageRetryAndDatabaseSetupAreDifferentDestinations() {
        for (home in HomeScreen.entries) {
            assertEquals(AppRoute.STORAGE, navigation().takeDestination(true, null, home))
            assertEquals(AppRoute.SETUP, navigation().takeDestination(true, false, home))
        }
    }

    @Test fun onlyOneResumedLauncherOpensThePreferredScreen() {
        val startup = navigation()
        assertEquals(AppRoute.WEATHER, startup.takeDestination(true, true, HomeScreen.WEATHER))
        assertNull(startup.takeDestination(true, true, HomeScreen.WEATHER))
        assertEquals(AppRoute.AIRPORTS, navigation().takeDestination(true, true, HomeScreen.AIRPORTS))
    }

    @Test fun recreatingTheLauncherReusesTheInFlightCheckButRetryChecksAgain() = runBlocking {
        val startup = navigation()
        val started = CompletableDeferred<Unit>()
        val release = CountDownLatch(1)
        val original = launch {
            startup.checkDatabases {
                started.complete(Unit)
                check(release.await(5, TimeUnit.SECONDS))
                null
            }
        }
        try {
            withTimeout(5_000) { started.await() }
            original.cancelAndJoin()
        } finally {
            release.countDown()
        }
        assertNull(startup.checkDatabases { error("Duplicate database check") })
        startup.takeDestination(true, null, HomeScreen.WEATHER)
        startup.retry(AppRoute.STORAGE)
        assertTrue(startup.checkDatabases { true } == true)
    }
}
