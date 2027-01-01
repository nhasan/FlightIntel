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
import java.io.File
import java.io.IOException
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.time.format.DateTimeFormatterBuilder
import java.time.format.DateTimeParseException
import java.time.format.ResolverStyle
import java.util.Locale
import kotlin.time.Duration.Companion.days

internal sealed interface PublicationFile {
    data object Missing : PublicationFile
    data object Stale : PublicationFile
    data class Saved(val path: String, val modified: Long) : PublicationFile
    data class Transferring(val percent: Int? = null) : PublicationFile
}

internal enum class PublicationError(val message: String) : PublicationFile {
    STORAGE("Storage unavailable"),
    OFFLINE("Internet connection required"),
    TRANSFER("Download failed. Check your connection."),
    UNAVAILABLE("The FAA file is unavailable."),
    INCOMPLETE("Incomplete or invalid PDF."),
}

internal fun graphicExpired(modified: Long, now: Long) = now - modified > 1.days.inWholeMilliseconds

private val editionDate = DateTimeFormatterBuilder().parseCaseInsensitive().appendPattern("ddMMMuuuu")
    .toFormatter(Locale.US).withResolverStyle(ResolverStyle.STRICT)

private fun editionStart(code: String): LocalDate? = try {
    LocalDate.parse(code, editionDate)
} catch (_: DateTimeParseException) {
    null
}

/** A status check, an upcoming index or a failed download must never evict the previous edition. */
private fun retireOlderEditions(root: File, cycle: ProcedureCycle, now: Instant) {
    if (cycle.validity(now) != ProcedureValidity.CURRENT) return
    val start = cycle.starts.atZone(ZoneOffset.UTC).toLocalDate()
    if (editionStart(cycle.code) != start) return
    root.listFiles()?.forEach { directory ->
        val date = editionStart(directory.name) ?: return@forEach
        if (directory.isDirectory && date < start) directory.deleteRecursively()
    }
}

/** Lookups are read-only. Only a request with a transfer can create a directory or retire files. */
internal fun publicationFile(
    root: File?, document: Publication, now: Long,
    transfer: ((File) -> PublicationError?)? = null,
): PublicationFile {
    val cycle = document.cycle
    if (!document.name.isFileName() || cycle != null && !cycle.code.isFileName()) return PublicationError.UNAVAILABLE
    try {
        if (root == null || !root.isDirectory || !root.canRead()) return PublicationError.STORAGE
        val directory = when {
            cycle == null -> root
            transfer != null -> chartCycleDirectory(root, cycle.code) ?: return PublicationError.STORAGE
            else -> root.resolve(cycle.code).also { if (!it.exists()) return PublicationFile.Missing }
        }
        if (!directory.isDirectory || !directory.canRead()) return PublicationError.STORAGE
        val file = directory.resolve(document.name)
        if (cycle == null) {
            if (transfer == null && file.isFile && graphicExpired(file.lastModified(), now)) return PublicationFile.Stale
            if (transfer != null) {
                val files = root.listFiles() ?: return PublicationError.STORAGE
                for (other in files) {
                    if (other.isFile && other.extension.equals("pdf", true) && graphicExpired(other.lastModified(), now)) {
                        if (!other.delete() && other == file) return PublicationError.STORAGE
                    }
                }
            }
        }
        var failure: PublicationError? = null
        val fetch = transfer?.let { download ->
            { temp: File ->
                failure = download(temp)
                if (failure == null && !completePdf(temp)) failure = PublicationError.INCOMPLETE
                failure == null
            }
        }
        val path = downloadedPath(directory, document.name, ::completePdf, fetch)
            ?: return failure ?: if (transfer == null) PublicationFile.Missing else PublicationError.STORAGE
        if (cycle != null && transfer != null) retireOlderEditions(root, cycle, Instant.ofEpochMilli(now))
        return PublicationFile.Saved(path, file.lastModified())
    } catch (_: IOException) {
        return PublicationError.STORAGE
    } catch (_: SecurityException) {
        return PublicationError.STORAGE
    }
}

/** The visible card can stay open past the 24-hour limit without another disk check. */
internal fun Publication.displayFile(file: PublicationFile, now: Long): PublicationFile =
    if (cycle == null && file is PublicationFile.Saved && graphicExpired(file.modified, now)) PublicationFile.Stale
    else file

internal fun PublicationFile.action(offline: Boolean): String? = when {
    this is PublicationFile.Saved -> "Open"
    this is PublicationFile.Transferring -> null
    this == PublicationError.STORAGE -> "Retry"
    offline -> null
    this is PublicationError -> "Retry"
    else -> "Download"
}
