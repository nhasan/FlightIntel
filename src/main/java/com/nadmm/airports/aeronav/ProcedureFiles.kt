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

package com.nadmm.airports.aeronav

import com.nadmm.airports.utils.downloadedPath
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.io.File
import java.time.Instant
import java.time.ZoneOffset

// Airport and whole-volume downloads share the same PDFs and .part files. Serialize one file at a time.
private val fileAccess = Mutex()

internal fun String.isSharedLegend() = this == LEGENDS || this == "legendAD.pdf"

private val editionCode = Regex("[0-9]{2}(0[1-9]|1[0-4])")

/** Retire only older d-TPP editions after opening a current catalog. An upcoming one may be preloaded. */
internal suspend fun retireOldProcedures(root: File?, cycle: ProcedureCycle, now: Instant = Instant.now()) {
    if (root == null || cycle.validity(now) != ProcedureValidity.CURRENT || !editionCode.matches(cycle.code)) return
    if (cycle.code.take(2).toInt() != cycle.starts.atZone(ZoneOffset.UTC).year % 100) return
    fileAccess.withLock {
        try {
            root.listFiles()?.filter {
                it.isDirectory && editionCode.matches(it.name) && it.name < cycle.code
            }?.forEach { it.deleteRecursively() }
        } catch (_: SecurityException) {
            // A later visit can retry cleanup when the external directory is available.
        }
    }
}

/** Listing a volume must not create a directory or count unrelated, incomplete or retired PDFs. */
internal suspend fun savedVolumeFiles(root: File?, cycle: String, volume: ChartVolume): Map<String, Long>? =
    fileAccess.withLock {
        if (root == null || !cycle.isFileName() || !volume.code.isFileName()) return@withLock null
        try {
            if (!root.isDirectory || !root.canRead()) return@withLock null
            val parent = root.resolve(cycle)
            if (!parent.exists()) return@withLock emptyMap()
            if (!parent.isDirectory || !parent.canRead()) return@withLock null
            val folder = parent.resolve(volume.code)
            if (!folder.exists()) return@withLock emptyMap()
            val names = folder.list() ?: return@withLock null
            buildMap {
                for (name in names) {
                    if (name !in volume.files || name.isSharedLegend()) continue
                    val pdf = folder.resolve(name)
                    if (pdf.isFile && completePdf(pdf)) put(name, pdf.length())
                }
            }
        } catch (_: SecurityException) {
            null
        }
    }

/** Resolve storage again for every operation. A missing directory must never produce a relative path. */
internal suspend fun <T> withProcedureFiles(
    root: File?, cycle: String, volume: String, action: ProcedureFiles.() -> T,
): T? = fileAccess.withLock {
    if (!cycle.isFileName() || !volume.isFileName()) return@withLock null
    try {
        val dir = chartCycleDirectory(root, cycle) ?: return@withLock null
        val folder = dir.resolve(volume)
        if (!folder.isDirectory && !folder.mkdir()) return@withLock null
        if (!folder.canRead()) return@withLock null
        ProcedureFiles(folder).action()
    } catch (_: SecurityException) {
        null
    }
}

internal class ProcedureFiles(private val folder: File) {
    private val cycle = requireNotNull(folder.parentFile)

    fun saved(name: String): String? = path(name, null)

    fun download(name: String, checkActive: () -> Unit = {}): String? = path(name) { temp ->
        checkActive()
        val error = fetchPdf("/d-tpp/${cycle.name}/$name", temp) { checkActive() }
        checkActive()
        error == null
    }

    private fun path(name: String, fetch: ((File) -> Boolean)?): String? {
        if (!name.isFileName()) return null
        return downloadedPath(if (name.isSharedLegend()) cycle else folder, name, ::completePdf, fetch)
    }

    /** Leave shared legends alone. A failed deletion must not clear a chart's saved status. */
    fun delete(name: String): Boolean {
        if (!name.isFileName() || name.isSharedLegend() || !folder.isDirectory || !folder.canRead()) return false
        val file = folder.resolve(name)
        return !file.exists() || (file.isFile && file.delete() && !file.exists())
    }
}
