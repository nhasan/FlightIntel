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
import java.io.IOException
import java.io.RandomAccessFile
import java.net.HttpURLConnection
import java.net.URI
import javax.net.ssl.HttpsURLConnection

// Airport and whole-volume downloads share the same PDFs and .part files. Serialize one file at a time.
private val fileAccess = Mutex()

internal fun String.isSharedLegend() = this == LEGENDS || this == "legendAD.pdf"

private fun String.isFileName() = isNotBlank() && this != "." && this != ".." && '/' !in this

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

    fun download(name: String): String? = path(name) { temp -> fetchChart(cycle.name, name, temp) }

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

    fun count() = folder.listFiles()?.count { it.extension.equals("pdf", ignoreCase = true) && it.length() > 0L } ?: 0
}

// A successful HTTP response can still contain a truncated PDF or an HTML error page.
// Check existing files as well, so an interrupted save from an older version can be repaired.
internal fun completePdf(file: File): Boolean = try {
    RandomAccessFile(file, "r").use { pdf ->
        if (pdf.length() < 10) return false
        val header = ByteArray(5)
        pdf.readFully(header)
        if (header.toString(Charsets.US_ASCII) != "%PDF-") return false
        val tail = ByteArray(minOf(1024L, pdf.length()).toInt())
        pdf.seek(pdf.length() - tail.size)
        pdf.readFully(tail)
        "%%EOF" in tail.toString(Charsets.ISO_8859_1)
    }
} catch (_: IOException) {
    false
} catch (_: SecurityException) {
    false
}

private fun fetchChart(cycle: String, name: String, temp: File): Boolean = try {
    val url = URI("https", AeroNavService.AERONAV_HOST, "/d-tpp/$cycle/$name", null).toURL()
    val connection = url.openConnection() as HttpsURLConnection
    try {
        connection.connectTimeout = 15_000
        connection.readTimeout = 20_000
        connection.useCaches = false
        connection.setRequestProperty("Accept-Encoding", "identity")
        if (connection.responseCode != HttpURLConnection.HTTP_OK) return false
        val expected = connection.contentLengthLong
        val bytes = connection.inputStream.use { input -> temp.outputStream().use { input.copyTo(it) } }
        expected < 0 || bytes == expected
    } finally {
        connection.disconnect()
    }
} catch (_: IOException) {
    false
}
