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

import com.nadmm.airports.utils.remainingTime
import java.time.Duration
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

internal fun databaseCount(count: Int) = if (count == 1) "1 database" else "$count databases"

internal fun databaseColumns(files: List<DatabaseFile>): List<Pair<String, List<DatabaseFile>>> {
    val [indexes, data] = files.partition { it.type.indexOnly }
    if (indexes.isEmpty() || data.isEmpty()) return emptyList()
    return listOf("Airspace data" to data, "PDF indexes" to indexes)
}

internal class DownloadDates(val now: Instant, local: Boolean) {
    private val zone = if (local) ZoneId.systemDefault() else ZoneId.of("UTC")
    private val date = DateTimeFormatter.ofPattern("MMM d, yyyy", Locale.US).withZone(zone)
    private val full = DateTimeFormatter.ofPattern("MMM d, yyyy  HH:mm z", Locale.US).withZone(zone)
    private val time = DateTimeFormatter.ofPattern("HH:mm z", Locale.US).withZone(zone)

    fun at(instant: Instant): String = full.format(instant)

    fun installed(instant: Instant): String = "Installed ${date.format(instant)}"

    fun checked(instant: Instant): String =
        if (instant.atZone(zone).toLocalDate() == now.atZone(zone).toLocalDate()) time.format(instant)
        else at(instant)

    fun countdown(cycle: DataCycle): String? = when {
        now < cycle.start -> remainingTime(Duration.between(now, cycle.start))?.let { "Starts in $it" }
        else -> remainingTime(Duration.between(now, cycle.end))?.let { "Ends in $it" }
    }
}

internal data class InstalledGroup(
    val cycle: DataCycle, val status: EditionStatus, val files: List<DatabaseFile>,
) {
    val damaged = files.count { !it.readable }
    val countLabel = when (damaged) {
        0, files.size -> databaseCount(files.size)
        1 -> databaseCount(files.size - 1) + " · 1 needs repair"
        else -> databaseCount(files.size - damaged) + " · $damaged need repair"
    }
}

internal enum class DownloadExit { BACK, CONFIRM_STOP, WAIT, RECOVERY }

/** Dates belong to an edition, never to the entire catalog when effective dates differ. */
internal class DownloadDisplay(
    val state: DownloadState, val inventory: DownloadInventory, val offline: Boolean, val setup: Boolean,
    target: DatabaseType? = null,
) {
    val files = state.progress?.files ?: inventory.updates
    val focus = target?.let(inventory::forType)
    val retry = inventory.outstanding(state.interrupted)
    val retryLabel get() = if (state.problem == DownloadProblem.STOPPED) "Resume download" else "Retry download"
    val focusedOnly = focus?.offer != null && files.singleOrNull() == focus.offer &&
        (state.work == DownloadWork.IDLE || state.work == DownloadWork.CHECKING)
    val retrySeparately = retry.isNotEmpty() && retry != files && retry != listOfNotNull(focus?.offer)
    val available = files.groupBy { it.cycle }
    val installed = inventory.installed.groupBy { it.cycle }.map { [cycle, files] ->
        val status = when {
            files.none { it.readable } -> EditionStatus.DAMAGED
            inventory.now < cycle.start -> EditionStatus.UPCOMING
            inventory.now >= cycle.end -> EditionStatus.EXPIRED
            else -> EditionStatus.CURRENT
        }
        InstalledGroup(cycle, status, files)
    }.sortedWith(compareBy<InstalledGroup> { it.status }.thenByDescending { it.cycle.start })
    val checking = state.work == DownloadWork.CHECKING
    val transferring = state.work == DownloadWork.TRANSFERRING
    val canContinue = setup && inventory.ready && state.canRead && !state.busy
    val needsSetup = inventory.needsSetup || setup && !inventory.ready
    val repairing = files.isNotEmpty() && files.all { file -> inventory.damaged.any { it.id == file.id } }
    val checked = !offline && state.problem != DownloadProblem.CHECK && state.manifest != null
    val upToDate = state.canRead && checked && inventory.currentComplete && files.isEmpty() &&
        inventory.damaged.isEmpty() && !state.busy
    val summaryCycle = if (files.isNotEmpty()) available.keys.singleOrNull()
        else inventory.current.map { it.cycle }.distinct().singleOrNull()
    val summaryDates = summaryCycle?.takeUnless { it == (focus?.offer ?: focus?.installed)?.cycle }
    val showSummary = !focusedOnly && !(upToDate && focus != null && summaryDates == null)

    /** The focused card or a single-file summary already offers that edition. */
    fun showIndividualDownload(file: DatabaseFile) =
        state.progress == null && files.size > 1 && file != focus?.offer

    /** A regular Back never has to wait for the online manifest. Local writes must finish first. */
    fun exit(requiresData: Boolean) = when {
        state.work == DownloadWork.DELETING || state.stopping -> DownloadExit.WAIT
        transferring -> DownloadExit.CONFIRM_STOP
        requiresData && checking && state.installed == null -> DownloadExit.WAIT
        requiresData && (!state.canRead || !inventory.ready) -> DownloadExit.RECOVERY
        else -> DownloadExit.BACK
    }

    val subtitle = when {
        checking -> "Checking for updates…"
        transferring -> if (state.stopping) "Stopping…" else "Downloading databases"
        state.work == DownloadWork.DELETING -> "Deleting data…"
        !state.canRead -> "Data unavailable"
        offline -> "Offline"
        state.problem == DownloadProblem.CHECK -> "Update check failed"
        repairing -> "Repair required"
        files.isNotEmpty() && needsSetup -> "Setup required"
        files.isNotEmpty() -> if (files.size == 1) "1 update available" else "${files.size} updates available"
        inventory.expiredInUse -> "Expired data"
        inventory.currentComplete -> "All databases current"
        else -> databaseCount(inventory.current.size) + " current"
    }

    val title = when {
        repairing -> "Data needs repair"
        needsSetup -> "Download required data"
        files.isNotEmpty() && summaryCycle != null && inventory.current.none { it.cycle == summaryCycle } ->
            "New cycle available"
        files.isNotEmpty() -> "Updates available"
        inventory.expiredInUse -> "Data has expired"
        inventory.missing.isNotEmpty() -> "Missing databases"
        upToDate -> "Databases are up to date"
        else -> "Current cycle"
    }
}
