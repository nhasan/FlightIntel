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

import com.nadmm.airports.data.DatabaseManager.Companion.DB_DAFD
import com.nadmm.airports.data.DatabaseManager.Companion.DB_DOF
import com.nadmm.airports.data.DatabaseManager.Companion.DB_DTPP
import com.nadmm.airports.data.DatabaseManager.Companion.DB_FADDS
import com.nadmm.airports.data.DatabaseManager.Companion.DB_LIBRARY
import java.time.Duration
import java.time.Instant

/** Display order also puts the airport catalog ahead of the larger obstacle download. */
internal enum class DatabaseType(
    val code: String, val title: String, val detail: String, val indexOnly: Boolean = false,
) {
    AIRPORTS(DB_FADDS, "National Airspace System", "Airports, navaids and frequencies"),
    PROCEDURES(
        DB_DTPP, "Instrument Procedures",
        "Download individual charts from Airport Details or full volumes from Charts.", indexOnly = true,
    ),
    SUPPLEMENT(
        DB_DAFD, "Chart Supplement", "Download each page separately from Airport Details.", indexOnly = true,
    ),
    OBSTACLES(DB_DOF, "Obstacles", "Obstacle locations, types and heights"),
    LIBRARY(DB_LIBRARY, "Documents Library", "Download each PDF separately in Library.", indexOnly = true);

    companion object {
        fun from(code: String) = entries.find { it.code == code }
    }
}

internal data class DatabaseId(val type: DatabaseType, val version: Int)

internal data class DataCycle(val start: Instant, val end: Instant) {
    init {
        require(start < end)
    }

    operator fun contains(now: Instant) = now >= start && now < end
}

internal data class DatabaseFile(
    val id: DatabaseId,
    val cycle: DataCycle,
    val name: String,
    val description: String,
    val size: Long = 0, // Compressed bytes, only known for a published file
    val readable: Boolean = true,
    val installedAt: Instant? = null,
    val installedBytes: Long? = null,
) {
    val type get() = id.type
}

internal data class DownloadManifest(val files: List<DatabaseFile>, val checked: Instant) {
    fun fresh(now: Instant): Boolean {
        val age = Duration.between(checked, now)
        return !age.isNegative && age < Duration.ofMinutes(10)
    }
}

/** Keep the last effective edition available, even when expired, until its replacement takes effect. */
internal fun effectiveEditions(installed: List<DatabaseFile>, now: Instant) = installed
    .filter { it.readable && it.cycle.start <= now }
    .sortedByDescending { it.cycle.end }
    .groupBy { it.type }

internal fun expiredReplacements(
    installed: List<DatabaseFile>, opened: List<DatabaseFile>, now: Instant,
): List<DatabaseFile> {
    val current = opened.filter { it.readable && now in it.cycle }
    return installed.filter { old ->
        old.cycle.end <= now && current.any { it.type == old.type && it.name != old.name } &&
            installed.none { it.name == old.name && it.cycle.end > now }
    }
}

// Match the launcher's four-database minimum. A future cycle or duplicate cannot fill a missing slot.
internal fun readyForHome(types: Set<DatabaseType>) = DatabaseType.AIRPORTS in types && types.size >= 4

/** A preloaded cycle cannot satisfy today's needs. An unreadable file must be offered again. */
internal class DownloadInventory(
    val installed: List<DatabaseFile>,
    manifest: DownloadManifest?,
    val now: Instant,
) {
    private val usable = installed.filter { it.readable }
    private val installedIds = usable.mapTo(mutableSetOf()) { it.id }
    val current = usable.filter { now in it.cycle }
    val upcoming = usable.filter { now < it.cycle.start }
    val expired = usable.filter { now >= it.cycle.end }
    val damaged = installed.filterNot { it.readable }
    val ready = readyForHome(effectiveEditions(installed, now).keys)
    val updates = manifest?.files.orEmpty()
        .filter { now < it.cycle.end && it.id !in installedIds }
        .sortedWith(compareBy({ it.cycle.start }, { it.type }))
    val currentComplete = current.map { it.type }.toSet().containsAll(DatabaseType.entries)
    val expiredInUse = expired.any { old -> current.none { it.type == old.type } }
    val missing = DatabaseType.entries.filter { type -> usable.none { it.type == type && now >= it.cycle.start } }
    val needsSetup = usable.none { now >= it.cycle.start }

    /** Keep an explicit selection through confirmation and retry. Never substitute another edition. */
    fun outstanding(selection: List<DatabaseFile>) = updates.filter { it in selection }

    /** Prefer the edition the manager would open today. Never present a preload as a repair. */
    fun forType(type: DatabaseType): DatabaseFocus {
        val installedNow = current.filter { it.type == type }.maxByOrNull { it.cycle.end }
        val available = updates.filter { it.type == type }
        val update = available.filter { now in it.cycle }.maxByOrNull { it.cycle.end }
        val status = when {
            installedNow != null -> EditionStatus.CURRENT
            damaged.any { it.type == type && now in it.cycle } -> EditionStatus.DAMAGED
            expired.any { it.type == type } -> EditionStatus.EXPIRED
            else -> null
        }
        val preload = upcoming.filter { it.type == type }.minByOrNull { it.cycle.start }
        val offer = update ?: if (installedNow == null && preload == null) available.firstOrNull() else null
        return DatabaseFocus(type, status, offer, installedNow ?: preload)
    }
}

internal enum class EditionStatus(val label: String) {
    CURRENT("Current"), UPCOMING("Upcoming"), EXPIRED("Expired"), DAMAGED("Needs repair")
}

internal data class DatabaseFocus(
    val type: DatabaseType,
    val status: EditionStatus?,
    val offer: DatabaseFile?,
    val installed: DatabaseFile?,
)

/** The list stays stable for a transfer, including rows already committed to the catalog. */
internal data class DownloadProgress(
    val files: List<DatabaseFile>,
    val index: Int = 0,
    val bytes: Long = 0,
    val installing: Boolean = false,
) {
    val active get() = files[index]
    val total get() = files.sumOf { it.size }
    val transferred get() = files.take(index).sumOf { it.size } + bytes.coerceIn(0, active.size)
    val fraction get() = transferred.toFloat() / total
}
