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

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteException
import androidx.core.database.sqlite.transaction
import com.nadmm.airports.Application
import com.nadmm.airports.data.DatabaseManager.Catalog
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URI
import java.time.Instant
import javax.net.ssl.HttpsURLConnection

internal class DatabaseStorageUnavailable : IOException()
internal class DatabaseInstallFailure(cause: Throwable? = null) : IOException(cause)

/** Blocking operations, serialized on IO by DownloadViewModel. */
internal class DownloadRepository(context: Context) {
    private val manager = DatabaseManager.instance(context)
    private val cache = context.cacheDir.resolve("manifest.xml")
    private val directory get() = manager.databaseDirectory ?: throw DatabaseStorageUnavailable()

    fun installed(): List<DatabaseFile> {
        val folder = directory
        // A process death can leave an unfinished transfer, but never an installed entry for it.
        folder.listFiles()?.filter { it.name.endsWith(".db.part") }?.forEach { it.delete() }
        return manager.installedFiles().map { entry ->
            val file = folder.resolve(entry.name)
            val db = openCatalogFile(file, entry.type)
            db?.close()
            entry.copy(readable = db != null, installedBytes = file.takeIf(File::isFile)?.length())
        }.sortedBy { it.type }
    }

    fun savedManifest(): DownloadManifest? {
        if (!cache.isFile) return null
        return try {
            DownloadManifest(parseDownloadManifest(cache.readText()), Instant.ofEpochMilli(cache.lastModified()))
        } catch (_: Exception) {
            null
        }
    }

    fun fetchManifest(): DownloadManifest {
        val files = get(cache.name) { input ->
            cache.stagedWrite { temp ->
                temp.outputStream().use { input.copyTo(it) }
                parseDownloadManifest(temp.readText())
            }
        }
        return DownloadManifest(files, Instant.ofEpochMilli(cache.lastModified()))
    }

    fun install(
        file: DatabaseFile, checkActive: () -> Unit, progress: (Long) -> Unit, installing: () -> Unit,
    ) {
        val target = directory.resolve(file.name)
        // A published filename may never replace a different edition, even with a bad manifest.
        if (manager.installedFiles().any { it.name == file.name && it.id != file.id }) {
            throw DatabaseInstallFailure()
        }
        target.stagedWrite(commit = { publish -> register(file, target, publish) }) { temp ->
            get(file.name + ".gz") { input ->
                unpackDatabase(input, temp, file.size, checkActive, progress)
            }
            installing()
            openCatalogFile(temp, file.type, checkIntegrity = true)?.close() ?: throw DatabaseInstallFailure()
            checkActive()
        }
    }

    private fun register(file: DatabaseFile, target: File, publish: () -> Unit) = synchronized(manager) {
        val fields = ContentValues().apply {
            put(Catalog.TYPE, file.type.code)
            put(Catalog.DESCRIPTION, file.description)
            put(Catalog.VERSION, file.id.version)
            put(Catalog.START_DATE, file.cycle.start.toString())
            put(Catalog.END_DATE, file.cycle.end.toString())
            put(Catalog.DB_NAME, file.name)
            put(Catalog.INSTALL_DATE, Instant.now().toString())
        }
        val existed = target.exists()
        try {
            manager.catalogDb.transaction {
                // Roll back a failed rename. Neither a failed insert nor a duplicate can overwrite good data.
                delete(Catalog.TABLE_NAME, "TYPE=? AND VERSION=?", arrayOf(file.type.code, file.id.version.toString()))
                insertOrThrow(Catalog.TABLE_NAME, null, fields)
                publish()
            }
            manager.fileReplaced(file.type, target)
        } catch (e: SQLiteException) {
            if (!existed) target.delete()
            throw DatabaseInstallFailure(e)
        }
    }

    /** Select the effective editions before cleanup, even when checking offline. */
    fun refreshDatabases() = synchronized(manager) {
        val folder = directory
        val files = manager.openDatabases(folder) ?: throw IOException("Cannot read the database catalog")
        manager.deleteExpired(folder, files)
    }

    fun deleteAll() = synchronized(manager) {
        val files = manager.installedFiles()
        manager.closeDatabases()
        try {
            manager.deleteCatalogFiles(directory, files)
        } finally {
            manager.openDatabases(directory)
        }
    }

    private fun <T> get(name: String, read: (InputStream) -> T): T {
        val url = URI("https://commondatastorage.googleapis.com/flightintel/database/$name").toURL()
        val connection = url.openConnection() as HttpsURLConnection
        try {
            connection.connectTimeout = 15_000
            connection.readTimeout = 15_000
            connection.useCaches = false
            connection.setRequestProperty("User-Agent", "FlightIntel/" + Application.version + " (Android)")
            connection.setRequestProperty("Accept-Encoding", "identity")
            if (connection.responseCode != HttpURLConnection.HTTP_OK) throw IOException(connection.responseMessage)
            return connection.inputStream.use(read)
        } finally {
            connection.disconnect()
        }
    }
}
