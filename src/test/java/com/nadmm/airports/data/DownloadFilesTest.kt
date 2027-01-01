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

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.time.Instant
import java.util.concurrent.CancellationException
import java.util.zip.GZIPOutputStream
import kotlin.random.Random

class DownloadFilesTest {
    @get:Rule val folder = TemporaryFolder()
    private val entry = """
        <datafile>
            <type>FADDS</type><version>20261224</version>
            <filename>fadds_261224.db</filename><size>5550080</size>
            <start>2026-12-24T09:01:00Z</start><end>2027-01-21T09:01:00Z</end>
            <desc>National Airspace System (FAA)</desc>
        </datafile>
    """.trimIndent()

    private fun parse(entries: String) = parseDownloadManifest("<manifest>$entries</manifest>")

    @Test fun badCatalogFieldsAreIsolatedToTheirOwnEdition() {
        fun installed(version: String = "20261224", start: String = "2026-12-24T09:01:00Z") =
            catalogFile(DatabaseType.AIRPORTS, version, "fadds_261224.db", "FAA", start, "2027-01-21T09:01:00Z")
        assertNull(installed(version = "unknown"))
        assertNull(installed(start = "bad date"))
        assertNull(installed(start = "2027-01-21T09:01:00Z"))
        assertEquals(DatabaseId(DatabaseType.AIRPORTS, 20261224), installed()?.id)
    }

    @Test fun installDateIsIndependentOfTheEffectiveDateAndOptionalForOlderFiles() {
        fun installed(date: String?) = requireNotNull(catalogFile(
            DatabaseType.AIRPORTS, "20261224", "fadds_261224.db", "FAA",
            "2026-12-24T09:01:00Z", "2027-01-21T09:01:00Z", date,
        ))
        val file = installed("2026-12-23T23:45:00Z")
        val dates = DownloadDates(file.cycle.start, local = false)
        assertEquals("Installed Dec 23, 2026", dates.installed(requireNotNull(file.installedAt)))
        assertNull(installed("bad date").installedAt)
        assertNull(installed(null).installedAt)
        assertNull(parse(entry).single().installedBytes)
        assertNull(parse(entry).single().installedAt)
    }

    @Test fun manifestRetainsBothEditionsAndCompressedByteCounts() {
        val second = entry.replace("261224", "270121")
            .replace("2027-01-21", "2027-02-18").replace("2026-12-24", "2027-01-21")
        val files = parse(entry + second)
        assertEquals(listOf(20261224, 20270121), files.map { it.id.version })
        assertEquals(Instant.parse("2026-12-24T09:01:00Z"), files.first().cycle.start)
        assertEquals(5550080L, files.first().size)
        assertEquals(files.first().cycle.end, files.last().cycle.start)
    }

    @Test fun invalidEntriesCannotInheritFieldsOrReplaceTheLastKnownManifest() {
        for (broken in listOf(
            entry.replace("<size>5550080</size>", ""),
            entry.replace("5550080", "-1"),
            entry.replace("2026-12-24", "bad date"),
            entry.replace("2027-01-21", "2026-12-23"),
            entry.replace("fadds_261224.db", "../catalog.db"),
            entry.replace("fadds_261224.db", "/data/elsewhere.db"),
            entry.replace("fadds_261224.db", "different.db"),
            entry.replace("<version>20261224", "<version>20270121"),
        )) {
            assertThrows(IllegalArgumentException::class.java) { parse(entry + broken) }
        }
        assertEquals(1, parse(entry + entry).size)
        assertThrows(IllegalArgumentException::class.java) { parse("") }
        assertThrows(IllegalArgumentException::class.java) { parseDownloadManifest("<!DOCTYPE manifest><manifest/>") }
    }

    @Test fun failedManifestRefreshLeavesTheCachedCopyIntact() {
        val file = folder.newFile("manifest.xml").apply { writeText("<manifest>$entry</manifest>") }
        assertThrows(IllegalArgumentException::class.java) {
            file.stagedWrite { temp ->
                temp.writeText("<manifest/>")
                parseDownloadManifest(temp.readText())
            }
        }
        assertEquals(parse(entry), parseDownloadManifest(file.readText()))
        assertFalse(file.resolveSibling("manifest.xml.part").exists())
    }

    @Test fun registrationMustSucceedBeforeAReplacementIsPublished() {
        val current = folder.newFile("edition.db").apply { writeText("previous") }
        assertThrows(IOException::class.java) {
            current.stagedWrite(commit = { throw IOException("No room to insert into catalog") }) {
                it.writeText("replacement")
            }
        }
        assertEquals("previous", current.readText())
        assertFalse(current.resolveSibling("edition.db.part").exists())
        current.stagedWrite(commit = { publish ->
            assertEquals("previous", current.readText())
            publish()
            assertEquals("replacement", current.readText())
        }) { it.writeText("replacement") }
    }

    private val contents = Random(7).nextBytes(512 * 1024)
    private val compressed = ByteArrayOutputStream().also { buffer ->
        GZIPOutputStream(buffer).use { it.write(contents) }
    }.toByteArray()

    @Test fun progressMeasuresNetworkBytesIncludingGzipHeadersAndTrailer() {
        val destination = folder.newFile("data.db")
        val reported = mutableListOf<Long>()
        destination.stagedWrite { temp ->
            unpackDatabase(compressed.inputStream(), temp, compressed.size.toLong(), {}, reported::add)
        }
        assertArrayEquals(contents, destination.readBytes())
        assertTrue(reported.size > 2)
        assertTrue(reported.zipWithNext().all { [first, second] -> first <= second })
        assertEquals(compressed.size.toLong(), reported.last())
        assertFalse(destination.resolveSibling("data.db.part").exists())
    }

    @Test fun damagedTruncatedAndWrongSizedFilesCannotReplaceCurrentData() {
        val destination = folder.newFile("data.db").apply { writeText("current") }
        val damaged = compressed.clone().apply { this[lastIndex - 4] = (this[lastIndex - 4] + 1).toByte() }
        for ([body, size] in listOf(
            damaged to damaged.size, compressed.copyOf(compressed.size - 1) to compressed.size,
            compressed to compressed.size - 1, compressed to compressed.size + 1,
        )) {
            assertThrows(IOException::class.java) {
                destination.stagedWrite { unpackDatabase(body.inputStream(), it, size.toLong(), {}, {}) }
            }
            assertEquals("current", destination.readText())
            assertFalse(destination.resolveSibling("data.db.part").exists())
        }
    }

    @Test fun cancellationDiscardsOnlyTheUnfinishedFileAndAllowsRetry() {
        val destination = folder.root.resolve("incoming.db")
        var cancel = false
        assertThrows(CancellationException::class.java) {
            destination.stagedWrite { temp ->
                unpackDatabase(compressed.inputStream(), temp, compressed.size.toLong(), {
                    if (cancel) throw CancellationException()
                }) { cancel = it >= 65_536 }
            }
        }
        assertFalse(destination.exists())
        assertFalse(destination.resolveSibling("incoming.db.part").exists())
        destination.stagedWrite { unpackDatabase(compressed.inputStream(), it, compressed.size.toLong(), {}, {}) }
        assertArrayEquals(contents, destination.readBytes())
    }
}
