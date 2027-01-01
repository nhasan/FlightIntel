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

package com.nadmm.airports.data

import com.nadmm.airports.afd.AirportRoute
import com.nadmm.airports.checklists.ChecklistRoute
import com.nadmm.airports.tfr.TfrRoute
import com.nadmm.airports.ui.navigation.AppDestination
import com.nadmm.airports.ui.navigation.SingleScreenNavigation
import com.nadmm.airports.wx.WeatherRoute
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.temporal.ChronoUnit.DAYS

class DownloadDataTest {
    private val start = Instant.parse("2026-12-24T09:01:00Z")
    private val cycle = DataCycle(start, start.plus(28, DAYS))
    private val next = DataCycle(cycle.end, cycle.end.plus(28, DAYS))
    private val files = DatabaseType.entries.mapIndexed { index, type ->
        DatabaseFile(DatabaseId(type, 20261224), cycle, type.code + ".db", type.title, size = 100L + index)
    }
    private val future = files.map { it.copy(id = it.id.copy(version = 20270121), cycle = next) }
    private val manifest = DownloadManifest(files + future, start)

    @Test fun onlyIndexesPointToSeparateFileDownloads() {
        val details = DatabaseType.entries.associateWith { databaseDetails(it).text }
        val indexes = details.filterValues { it.startsWith("Index only.") }
        assertEquals(setOf(DatabaseType.PROCEDURES, DatabaseType.SUPPLEMENT, DatabaseType.LIBRARY), indexes.keys)
        assertTrue("Airport Details" in indexes.getValue(DatabaseType.PROCEDURES))
        assertTrue("Charts" in indexes.getValue(DatabaseType.PROCEDURES))
        assertTrue("Airport Details" in indexes.getValue(DatabaseType.SUPPLEMENT))
        assertTrue("Library" in indexes.getValue(DatabaseType.LIBRARY))
        for (type in listOf(DatabaseType.PROCEDURES, DatabaseType.SUPPLEMENT)) {
            val replacement = databaseDetails(type, "KSFO", replacement = true).text
            assertEquals("Replacement · KSFO · ${indexes.getValue(type)}", replacement)
        }
        assertEquals("Obstacles near KSFO", databaseDetails(DatabaseType.OBSTACLES, "KSFO").text)
    }

    @Test fun tabletColumnsSeparateIndexesWithoutChangingTheDownloadOrder() {
        val columns = databaseColumns(files)
        val data = columns.first().second
        val indexes = columns.last().second
        assertEquals(listOf(DatabaseType.AIRPORTS, DatabaseType.OBSTACLES), data.map { it.type })
        assertEquals(listOf(DatabaseType.PROCEDURES, DatabaseType.SUPPLEMENT, DatabaseType.LIBRARY),
            indexes.map { it.type })
        assertTrue(databaseColumns(data).isEmpty())
        assertTrue(databaseColumns(indexes).isEmpty())
        assertEquals(DatabaseType.entries, files.map { it.type })
    }

    @Test fun leavingDownloadsWaitsForLocalWritesButNotTheManifest() {
        fun DownloadState.exit(requiresData: Boolean = true) =
            DownloadDisplay(this, inventory(start), offline = false, setup = false).exit(requiresData)
        val checking = DownloadState(work = DownloadWork.CHECKING)
        assertEquals(DownloadExit.WAIT, checking.exit())
        assertEquals(DownloadExit.BACK, checking.exit(requiresData = false))
        assertEquals(DownloadExit.BACK, checking.copy(installed = files).exit())
        val active = DownloadState(work = DownloadWork.TRANSFERRING, installed = files.take(3))
        assertEquals(DownloadExit.CONFIRM_STOP, active.exit())
        assertEquals(DownloadExit.WAIT, active.copy(stopping = true).exit())
        assertEquals(DownloadExit.WAIT, DownloadState(work = DownloadWork.DELETING, installed = files).exit())
        assertEquals(DownloadExit.RECOVERY, DownloadState(installed = emptyList()).exit())
        assertEquals(DownloadExit.RECOVERY, DownloadState(installed = files.drop(1)).exit())
        assertEquals(DownloadExit.BACK, DownloadState(installed = files.take(4)).exit())
        assertEquals(DownloadExit.BACK, DownloadState(installed = emptyList()).exit(requiresData = false))
    }

    @Test fun onlyCatalogDependentHostsRequireSetupAfterDeletion() {
        fun DownloadState.exit(route: AppDestination.Downloads) =
            DownloadDisplay(this, inventory(start), offline = true, setup = false).exit(route.requiresData)
        val deleted = DownloadState(installed = emptyList())
        val unreadable = DownloadState(problem = DownloadProblem.CATALOG)
        for (route in listOf<AppDestination.Downloads>(AirportRoute.Downloads(), WeatherRoute.Downloads)) {
            assertEquals(DownloadExit.RECOVERY, deleted.exit(route))
            assertEquals(DownloadExit.RECOVERY, unreadable.exit(route))
        }
        for (route in listOf<AppDestination.Downloads>(TfrRoute.Downloads, ChecklistRoute.Downloads)) {
            assertNull(route.target)
            assertNull(route.airport)
            assertEquals(DownloadExit.BACK, deleted.exit(route))
            assertEquals(DownloadExit.BACK, unreadable.exit(route))
            assertEquals(DownloadExit.WAIT, deleted.copy(work = DownloadWork.DELETING).exit(route))
            val active = DownloadState(work = DownloadWork.TRANSFERRING, installed = files.take(2))
            assertEquals(DownloadExit.CONFIRM_STOP, active.exit(route))
            assertEquals(DownloadExit.WAIT, active.copy(stopping = true).exit(route))
        }
    }

    @Test fun optionalCatalogRepairsReturnToTheCallerUnlessSetupIsRequired() {
        for (type in listOf(DatabaseType.LIBRARY, DatabaseType.PROCEDURES)) {
            val route = SingleScreenNavigation(type).downloads
            val otherFiles = files.filterNot { it.type == type }
            val model = DownloadState(installed = otherFiles, manifest = DownloadManifest(files, start))
            val view = DownloadDisplay(model, model.inventory(start), offline = false, setup = false, target = route.target)
            assertEquals(files.single { it.type == type }, view.focus?.offer)
            assertTrue(view.focusedOnly)
            assertEquals(DownloadExit.BACK, view.exit(route.requiresData))
            val missing = model.copy(installed = otherFiles.take(3))
            val recovery = DownloadDisplay(missing, missing.inventory(start), offline = true, setup = false)
            assertEquals(DownloadExit.RECOVERY, recovery.exit(route.requiresData))
            assertEquals(DownloadExit.BACK, recovery.exit(SingleScreenNavigation(null).downloads.requiresData))
        }
    }

    @Test fun requestedEditionPrioritizesTodayAndNeverOffersAPreloadAsARepair() {
        val type = DatabaseType.PROCEDURES
        val index = files.single { it.type == type }
        val preload = future.single { it.type == type }
        val empty = DownloadInventory(emptyList(), manifest.copy(files = manifest.files.reversed()), start)
        assertEquals(index, empty.forType(type).offer)
        assertNull(empty.forType(type).installed)
        val installed = DownloadInventory(listOf(index), manifest, start)
        assertEquals(EditionStatus.CURRENT, installed.forType(type).status)
        assertNull(installed.forType(type).offer)
        assertTrue(preload in installed.updates)
        val missing = DownloadInventory(listOf(preload), manifest, start)
        assertNull(missing.forType(type).status)
        assertEquals(index, missing.forType(type).offer)
        val futureOnly = DownloadInventory(emptyList(), DownloadManifest(future, start), start)
        assertEquals(preload, futureOnly.forType(type).offer)
        assertFalse(start in futureOnly.forType(type).offer!!.cycle)
    }

    @Test fun targetStatusDistinguishesExpiredUnreadableAndUpcomingFiles() {
        val current = files.single { it.type == DatabaseType.OBSTACLES }
        val replacement = future.single { it.type == current.type }
        val expired = DownloadInventory(listOf(current), manifest, cycle.end).forType(current.type)
        assertEquals(EditionStatus.EXPIRED, expired.status)
        assertEquals(replacement, expired.offer)
        val damaged = DownloadInventory(listOf(current.copy(readable = false)), manifest, start).forType(current.type)
        assertEquals(EditionStatus.DAMAGED, damaged.status)
        assertEquals(current, damaged.offer)
        val preloaded = DownloadInventory(listOf(replacement), null, start).forType(current.type)
        assertNull(preloaded.status)
        assertEquals(replacement, preloaded.installed)
        assertNull(preloaded.offer)
    }

    @Test fun confirmationAndRetryKeepTheSelectedFileSizeAndVersion() {
        val file = files.single { it.type == DatabaseType.SUPPLEMENT }
        val selection = listOf(file)
        val waiting = DownloadState(installed = emptyList(), manifest = manifest, confirmMetered = selection)
        val inventory = waiting.inventory(start)
        assertEquals(file.size, waiting.confirmMetered.sumOf { it.size })
        assertEquals(selection, inventory.outstanding(waiting.confirmMetered))
        assertTrue(waiting.inventory(cycle.end).outstanding(selection).isEmpty())
        assertTrue(inventory.outstanding(listOf(file.copy(size = file.size + 1))).isEmpty())
        val interrupted = waiting.copy(installed = listOf(files.first()), interrupted = listOf(files.first(), file))
        val view = DownloadDisplay(interrupted, interrupted.inventory(start), offline = false, setup = false)
        assertEquals(selection, view.retry)
        assertTrue(view.retrySeparately)
        assertTrue(view.files.size > view.retry.size)
    }

    @Test fun meteredApprovalSkipsInstalledAndChangedFilesWithoutAddingNewEditions() {
        val [installed, resized, pending] = files
        val selection = listOf(installed, resized, pending)
        val updated = manifest.copy(files = manifest.files - resized + resized.copy(size = resized.size + 1))
        val waiting = DownloadState(
            installed = listOf(installed), manifest = updated, confirmMetered = selection,
        )
        assertEquals(listOf(pending), waiting.inventory(start).outstanding(waiting.confirmMetered))
    }

    @Test fun oneOutstandingTargetHasOnlyOneActionAndPreloadingKeepsItsOwnAction() {
        val type = DatabaseType.PROCEDURES
        val required = files.single { it.type == type }
        val state = DownloadState(installed = files - required + future, manifest = manifest, interrupted = listOf(required))
        val view = DownloadDisplay(state, state.inventory(start), false, false, type)
        assertTrue(view.focusedOnly)
        assertFalse(view.retrySeparately)
        assertEquals(listOf(required), view.retry)
        val others = state.copy(installed = files - required)
        val multiple = DownloadDisplay(others, others.inventory(start), false, false, type)
        assertFalse(multiple.focusedOnly)
        assertFalse(multiple.retrySeparately)
        assertEquals(required, multiple.focus?.offer)
        assertTrue(multiple.files.containsAll(future))
        val completed = state.copy(installed = files + future)
        val ready = DownloadDisplay(completed, completed.inventory(start), false, false, type)
        assertTrue(ready.retry.isEmpty())
        assertNull(ready.focus?.offer)
        assertEquals(EditionStatus.CURRENT, ready.focus?.status)
        assertFalse(ready.showSummary)
        assertNull(ready.summaryDates)
        val deleting = completed.copy(work = DownloadWork.DELETING)
        assertTrue(DownloadDisplay(deleting, deleting.inventory(start), false, false, type).showSummary)
    }

    @Test fun onlyIndependentEditionsHaveAnIndividualDownloadButton() {
        val required = files.single { it.type == DatabaseType.PROCEDURES }
        val state = DownloadState(installed = files - required, manifest = manifest)
        fun DownloadState.display(target: DatabaseType? = null) =
            DownloadDisplay(this, inventory(start), offline = false, setup = false, target)

        val focused = state.display(required.type)
        assertFalse(focused.showIndividualDownload(required))
        assertTrue(future.all(focused::showIndividualDownload))
        val single = state.copy(installed = files - required + future).display()
        assertFalse(single.showIndividualDownload(required))

        val transfer = state.copy(
            work = DownloadWork.TRANSFERRING, progress = DownloadProgress(state.display().files, index = 1),
        ).display()
        assertTrue(transfer.files.none(transfer::showIndividualDownload))
    }

    @Test fun effectiveIsInclusiveAndExpirationIsExclusive() {
        val inventory = DownloadInventory(files, manifest, start)
        assertEquals(files, inventory.current)
        assertEquals(future, inventory.updates)
        assertTrue(inventory.currentComplete)
        assertTrue(inventory.expired.isEmpty())

        val expired = DownloadInventory(files, manifest, cycle.end)
        assertEquals(files, expired.expired)
        assertEquals(future, expired.updates)
        assertTrue(expired.expiredInUse)
        assertFalse(expired.currentComplete)
        assertEquals(future, DownloadInventory(emptyList(), manifest, cycle.end).updates)
    }

    @Test fun preloadingDoesNotReplaceActiveDatabasesUntilTheBoundary() {
        val installed = future + files
        val before = DownloadInventory(installed, manifest, cycle.end.minusMillis(1))
        assertTrue(before.updates.isEmpty())
        assertEquals(files, before.current)
        assertEquals(future, before.upcoming)
        assertEquals(files, effectiveEditions(installed, before.now).values.map { it.first() })
        assertEquals(future, effectiveEditions(installed, cycle.end).values.map { it.first() })
        assertFalse(DownloadInventory(installed, manifest, cycle.end).expiredInUse)
        assertEquals(files, effectiveEditions(files, cycle.end).values.map { it.first() })
    }

    @Test fun anUnreadableFileIsOfferedAgainAndRetryOmitsSuccesses() {
        val interrupted = DownloadInventory(files.take(2), manifest, start)
        assertEquals(files.drop(2) + future, interrupted.updates)
        val damaged = files.first().copy(readable = false)
        val repair = DownloadInventory(files.drop(1) + damaged, manifest, start)
        assertEquals(listOf(damaged), repair.damaged)
        assertEquals(listOf(files.first()) + future, repair.updates)
        assertEquals(listOf(DatabaseType.AIRPORTS), repair.missing)
        assertFalse(repair.ready)
    }

    @Test fun cleanupRequiresAnOpenedReplacementOfTheSameTypeThatIsEffectiveNow() {
        val replacement = future.first().copy(name = "new.db")
        val entries = files + replacement
        assertTrue(expiredReplacements(entries, listOf(replacement), start).isEmpty())
        assertTrue(expiredReplacements(entries, emptyList(), next.start).isEmpty())
        assertTrue(expiredReplacements(entries, listOf(replacement.copy(readable = false)), next.start).isEmpty())
        assertEquals(listOf(files.first()), expiredReplacements(entries, listOf(replacement), next.start))
        assertTrue(expiredReplacements(entries, listOf(replacement), next.end).isEmpty())
    }

    @Test fun preloadedCycleRetiresAllFivePreviousFilesAtActivationWithoutAnotherDownload() {
        val preloaded = future.map { it.copy(name = "next_" + it.name) }
        val installed = files + preloaded
        fun expired(at: Instant): List<DatabaseFile> {
            val opened = effectiveEditions(installed, at).values.map { it.first() }
            return expiredReplacements(installed, opened, at)
        }
        assertTrue(expired(next.start.minusMillis(1)).isEmpty())
        assertEquals(files, expired(next.start))
        assertEquals(files, expired(next.start.plus(2, DAYS)))
        assertTrue(expiredReplacements(preloaded, preloaded, next.start).isEmpty())
    }

    @Test fun cleanupKeepsFallbacksWithMissingDamagedOrFutureReplacements() {
        val now = next.start
        val airport = future[0].copy(name = "new-airports.db")
        val damaged = future[1].copy(name = "new-procedures.db", readable = false)
        val later = future[2].copy(name = "new-supplement.db", cycle = DataCycle(now.plusSeconds(1), next.end))
        val older = files[0].copy(name = "old-airports.db", cycle = DataCycle(start.minus(28, DAYS), start))
        val installed = files + listOf(older, airport, damaged, later)
        val opened = effectiveEditions(installed, now).values.map { it.first() }
        assertEquals(listOf(files[0], older), expiredReplacements(installed, opened, now))
    }

    @Test fun cleanupNeverDeletesAFileReferencedByACurrentOrUpcomingEntry() {
        val old = files.first()
        val replacement = future.first().copy(name = "new.db")
        for (shared in listOf(future[1], future[1].copy(cycle = DataCycle(next.end, next.end.plus(28, DAYS))))) {
            val catalog = listOf(old, replacement, shared.copy(name = old.name))
            assertTrue(expiredReplacements(catalog, listOf(replacement), next.start).isEmpty())
        }
    }

    @Test fun launcherDoesNotCountDuplicateOrFutureEditions() {
        fun ready(entries: List<DatabaseFile>) = DownloadInventory(entries, manifest, start).ready
        assertFalse(ready(future))
        assertFalse(ready(files.take(3) + files.take(3) + future))
        assertTrue(ready(files.take(4)))
        assertTrue(ready(files))
    }

    @Test fun newInstallShowsAllOutstandingFilesInCycleAndDisplayOrder() {
        val published = manifest.copy(files = manifest.files.reversed())
        val state = DownloadState(installed = emptyList(), manifest = published)
        val view = DownloadDisplay(state, state.inventory(start), offline = false, setup = true)
        assertTrue(view.needsSetup)
        assertFalse(view.canContinue)
        assertEquals(files + future, view.files)
        assertEquals(listOf(cycle, next), view.available.keys.toList())
        assertTrue(view.installed.isEmpty())
        assertNull(view.summaryCycle)
    }

    @Test fun installedGroupsSeparateOldActiveAndFutureDates() {
        val past = files.map { it.copy(cycle = DataCycle(start.minus(28, DAYS), start)) }
        val state = DownloadState(installed = past + files + future, manifest = manifest)
        val view = DownloadDisplay(state, state.inventory(start), offline = false, setup = true)
        assertTrue(view.canContinue)
        assertTrue(view.upToDate)
        assertEquals(cycle, view.summaryCycle)
        assertEquals(listOf(EditionStatus.CURRENT, EditionStatus.UPCOMING, EditionStatus.EXPIRED),
            view.installed.map { it.status })
    }

    @Test fun repairingOneFileKeepsItsHealthyPeersInTheSameDateGroup() {
        val damaged = files.first().copy(readable = false)
        val state = DownloadState(installed = files.drop(1) + damaged, manifest = manifest.copy(files = files))
        val view = DownloadDisplay(state, state.inventory(start), offline = false, setup = true)
        assertTrue(view.repairing)
        assertFalse(view.canContinue)
        assertEquals(listOf(files.first()), view.files)
        assertEquals(5, view.installed.single().files.size)
        assertEquals("4 databases · 1 needs repair", view.installed.single().countLabel)
        assertEquals("Data needs repair", view.title)
    }

    @Test fun mixedCyclesCountOnlyReadableCopiesAsCurrent() {
        val installed = files.mapIndexed { index, file -> file.copy(readable = index < 3) }
        val state = DownloadState(installed = installed)
        val group = DownloadDisplay(state, state.inventory(start), offline = true, setup = false).installed.single()
        assertEquals(EditionStatus.CURRENT, group.status)
        assertEquals("3 databases · 2 need repair", group.countLabel)
        val damaged = state.copy(installed = installed.filterNot { it.readable })
        val unreadable = DownloadDisplay(damaged, damaged.inventory(start), offline = true, setup = false).installed.single()
        assertEquals(EditionStatus.DAMAGED, unreadable.status)
        assertEquals("2 databases", unreadable.countLabel)
    }

    @Test fun offlineAndFailedChecksKeepTheCatalogWithoutClaimingThatItIsUpToDate() {
        val state = DownloadState(installed = files, manifest = manifest.copy(files = files))
        for (offline in listOf(true, false)) {
            val snapshot = if (offline) state else state.copy(problem = DownloadProblem.CHECK)
            val view = DownloadDisplay(snapshot, snapshot.inventory(start), offline, setup = false)
            assertEquals(files, view.installed.single().files)
            assertFalse(view.upToDate)
            assertFalse(view.canContinue)
        }
    }

    @Test fun aggregateProgressMeasuresBytesAndKeepsVersionsDistinct() {
        val current = files.first()
        val upcoming = future.first().copy(size = 900)
        val transfer = DownloadProgress(listOf(current, upcoming), index = 1, bytes = 150)
        assertEquals(upcoming.id, transfer.active.id)
        assertEquals(1000L, transfer.total)
        assertEquals(250L, transfer.transferred)
        assertEquals(0.25f, transfer.fraction)
        assertEquals(1f, transfer.copy(bytes = 901).fraction)
    }

    @Test fun cacheExpiresAtTenMinutesAndClockRollbackRequiresAnotherCheck() {
        assertTrue(manifest.fresh(start.plusSeconds(599)))
        assertFalse(manifest.fresh(start.plusSeconds(600)))
        assertFalse(manifest.fresh(start.minusSeconds(1)))
    }

    @Test fun countdownsFollowPublishedWindowRulesAcrossNewYear() {
        fun dates(instant: Instant) = DownloadDates(instant, local = false)
        assertNull(dates(cycle.end.minus(10, DAYS)).countdown(cycle))
        assertEquals("Ends in 3 d", dates(cycle.end.minus(3, DAYS)).countdown(cycle))
        assertEquals("Starts in 2 d 1 h", dates(cycle.end.minusSeconds(49 * 3600)).countdown(next))
        assertEquals("Ends in <1 min", dates(cycle.end.minusSeconds(10)).countdown(cycle))
        assertNull(dates(cycle.end).countdown(cycle))
        assertEquals("Jan 21, 2027  09:01 UTC", dates(start).at(cycle.end))
        assertEquals("09:01 UTC", dates(start).checked(start))
    }
}
