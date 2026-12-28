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

import java.io.File
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.io.RandomAccessFile
import java.net.HttpURLConnection
import java.net.URI
import javax.net.ssl.HttpsURLConnection

internal fun String.isFileName() = isNotBlank() && this != "." && this != ".." &&
    none { it == '/' || it == '\\' || it.isISOControl() }

/** Never construct a relative chart path when the external directory is unavailable. */
internal fun chartCycleDirectory(root: File?, cycle: String): File? {
    if (root == null || !root.isDirectory || !cycle.isFileName()) return null
    val dir = root.resolve(cycle)
    return dir.takeIf { it.isDirectory || it.mkdir() }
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

/** Only the caller can publish the staged file, after completePdf also verifies its contents. */
internal fun fetchPdf(path: String, temp: File, progress: (Int) -> Unit = {}): PublicationError? = try {
    val url = URI("https", "aeronav.faa.gov", path, null).toURL()
    val connection = url.openConnection() as HttpsURLConnection
    try {
        connection.connectTimeout = 15_000
        connection.readTimeout = 20_000
        connection.useCaches = false
        connection.setRequestProperty("Accept-Encoding", "identity")
        when (connection.responseCode) {
            HttpURLConnection.HTTP_OK -> connection.inputStream.use { input ->
                try {
                    temp.outputStream().use { copyPdf(input, it, connection.contentLengthLong, progress) }
                } catch (_: IOException) {
                    PublicationError.STORAGE
                }
            }
            HttpURLConnection.HTTP_NOT_FOUND, HttpURLConnection.HTTP_GONE -> PublicationError.UNAVAILABLE
            else -> PublicationError.TRANSFER
        }
    } finally {
        connection.disconnect()
    }
} catch (_: IOException) {
    PublicationError.TRANSFER
}

/** Report whole percentage changes. Unknown lengths stay indeterminate until the file is verified. */
internal fun copyPdf(input: InputStream, output: OutputStream, expected: Long, progress: (Int) -> Unit): PublicationError? {
    var bytes = 0L
    var last = -1
    val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
    while (true) {
        val count = try {
            input.read(buffer)
        } catch (_: IOException) {
            return PublicationError.TRANSFER
        }
        if (count < 0) break
        output.write(buffer, 0, count)
        bytes += count
        if (expected > 0) {
            val percent = (bytes.toDouble() * 100 / expected).toInt().coerceAtMost(99)
            if (percent != last) progress(percent)
            last = percent
        }
    }
    return if (bytes == 0L || expected >= 0 && expected != bytes) PublicationError.INCOMPLETE else null
}
