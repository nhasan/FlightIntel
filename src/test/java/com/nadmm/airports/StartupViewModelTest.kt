package com.nadmm.airports

import com.nadmm.airports.settings.HomeScreen
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

class StartupViewModelTest {
    @Test fun disclaimerComesFirstEvenWhenStorageOrDataIsMissing() {
        for (installed in listOf(null, false, true)) {
            val startup = StartupViewModel()
            assertEquals(LaunchDestination.DISCLAIMER, startup.takeDestination(false, installed, HomeScreen.WEATHER))
        }
    }

    @Test fun storageRetryAndDatabaseSetupAreDifferentDestinations() {
        for (home in HomeScreen.entries) {
            assertEquals(LaunchDestination.STORAGE, StartupViewModel().takeDestination(true, null, home))
            assertEquals(LaunchDestination.DOWNLOADS, StartupViewModel().takeDestination(true, false, home))
        }
    }

    @Test fun onlyOneResumedLauncherOpensThePreferredScreen() {
        val startup = StartupViewModel()
        assertEquals(LaunchDestination.WEATHER, startup.takeDestination(true, true, HomeScreen.WEATHER))
        assertNull(startup.takeDestination(true, true, HomeScreen.WEATHER))
        assertEquals(LaunchDestination.AIRPORTS, StartupViewModel().takeDestination(true, true, HomeScreen.AIRPORTS))
    }

    @Test fun recreatingTheLauncherReusesTheInFlightCheckButRetryChecksAgain() = runBlocking {
        val startup = StartupViewModel()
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
        assertTrue(StartupViewModel().checkDatabases { true } == true)
    }
}
