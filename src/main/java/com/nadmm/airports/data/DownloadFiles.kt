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

import org.w3c.dom.Element
import org.xml.sax.InputSource
import java.io.File
import java.io.FilterInputStream
import java.io.IOException
import java.io.InputStream
import java.io.StringReader
import java.time.Instant
import java.time.format.DateTimeParseException
import java.util.zip.GZIPInputStream
import javax.xml.parsers.DocumentBuilderFactory

private val databaseName = Regex("[a-zA-Z0-9_-]+\\.db")

/** A bad catalog row must not prevent the other databases from opening or being repaired. */
internal fun catalogFile(
    type: DatabaseType, version: String, name: String, description: String, start: String, end: String,
    installDate: String? = null,
): DatabaseFile? {
    val edition = version.toIntOrNull() ?: return null
    if (edition <= 0 || !databaseName.matches(name)) return null
    val installedAt = try {
        installDate?.let(Instant::parse)
    } catch (_: DateTimeParseException) {
        // A missing or invalid installation timestamp does not affect the edition's validity.
        null
    }
    return try {
        val from = Instant.parse(start)
        val until = Instant.parse(end)
        if (from >= until) null
        else DatabaseFile(DatabaseId(type, edition), DataCycle(from, until), name, description, installedAt = installedAt)
    } catch (_: DateTimeParseException) {
        null
    }
}

/** Parse each entry independently. A partial or inconsistent manifest must not replace the cache. */
internal fun parseDownloadManifest(xml: String): List<DatabaseFile> {
    require("<!DOCTYPE" !in xml)
    val root = DocumentBuilderFactory.newInstance().newDocumentBuilder()
        .parse(InputSource(StringReader(xml))).documentElement
    require(root.tagName == "manifest")
    val nodes = root.getElementsByTagName("datafile")
    val files = buildList {
        for (index in 0 until nodes.length) {
            val entry = nodes.item(index) as Element
            fun field(name: String): String {
                val values = entry.getElementsByTagName(name)
                require(values.length == 1)
                return values.item(0).textContent.trim().also { require(it.isNotEmpty()) }
            }

            val type = DatabaseType.from(field("type")) ?: continue
            val size = field("size").toLong()
            require(size > 0)
            val file = catalogFile(type, field("version"), field("filename"), field("desc"), field("start"), field("end"))
            add(requireNotNull(file).copy(size = size))
        }
    }.distinct()
    require(files.isNotEmpty())
    require(files.distinctBy { it.id }.size == files.size && files.distinctBy { it.name }.size == files.size)
    return files
}

/** Complete and validate a sibling before publishing it. A database publishes inside its catalog transaction. */
internal fun <T> File.stagedWrite(
    commit: (publish: () -> Unit) -> Unit = { publish -> publish() },
    write: (File) -> T,
): T {
    val temp = resolveSibling("$name.part")
    try {
        val result = write(temp)
        if (temp.length() == 0L) throw IOException("Empty file")
        commit {
            if (!temp.renameTo(this)) throw IOException("Could not replace $name")
        }
        return result
    } finally {
        temp.delete()
    }
}

/** Count the compressed stream, including the gzip header, against the manifest's transfer size. */
internal fun unpackDatabase(
    source: InputStream, destination: File, size: Long,
    checkActive: () -> Unit, progress: (Long) -> Unit,
) {
    var received = 0L
    var reported = 0L
    val interval = maxOf(32_768L, size / 100)
    val counted = object : FilterInputStream(source) {
        private fun received(count: Int): Int {
            checkActive()
            if (count > 0) {
                received += count
                if (received > size) throw IOException("Larger than the published download size")
                if (received - reported >= interval) {
                    progress(received)
                    reported = received
                }
            }
            return count
        }

        override fun read(): Int = super.read().also { if (it != -1) received(1) }
        override fun read(buffer: ByteArray, offset: Int, length: Int) = received(super.read(buffer, offset, length))
    }
    GZIPInputStream(counted, 32_768).use { gzip ->
        destination.outputStream().use { output ->
            val buffer = ByteArray(65_536)
            while (true) {
                checkActive()
                val count = gzip.read(buffer)
                if (count == -1) break
                output.write(buffer, 0, count)
            }
            if (received != size) throw IOException("Incomplete download")
            output.fd.sync()
        }
    }
    checkActive()
    progress(received)
}
