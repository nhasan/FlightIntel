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

package com.nadmm.airports.notams

import android.content.Context
import android.text.format.DateUtils
import android.util.Log
import com.nadmm.airports.utils.NetworkUtils
import com.nadmm.airports.utils.SystemUtils
import java.io.File
import java.io.FileNotFoundException
import java.io.IOException
import java.net.ConnectException
import java.net.SocketTimeoutException
import java.net.URL
import java.net.UnknownHostException
import java.time.Instant
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** What [NotamRepository.load] got */
sealed interface NotamResult {
    /** [notams] as of [fetchedAt]; [error] says why newer ones couldn't be had, when they couldn't */
    data class Loaded(val notams: List<Notam>, val fetchedAt: Instant, val error: String? = null) : NotamResult

    /** None could be had, for the reason in [error] */
    data class Failed(val error: String) : NotamResult
}

/**
 * NOTAMs for a location from FlightIntel-api, kept on the device a while:
 * a copy younger than [MAX_AGE] serves unless a refresh is asked for, and
 * an older one serves when no newer one can be had.
 */
class NotamRepository(private val context: Context) {
    suspend fun load(location: String, force: Boolean): NotamResult = withContext(Dispatchers.IO) {
        // Found again on each load: the app cache stands in while shared storage is unavailable
        val dir = SystemUtils.getCacheDir(context, DIR_NAME)
        removeOld(dir)
        val file = File(dir, "NOTAM_$location.json")
        val age = System.currentTimeMillis() - file.lastModified()
        if (!force && file.exists() && age < MAX_AGE) {
            readOrNull(file)?.let { return@withContext it }
        }
        fun failed(reason: String) = readOrNull(file)?.copy(error = reason) ?: NotamResult.Failed(reason)
        // Airport Details and the list may be refreshing the same airport at once.
        val download = try {
            File.createTempFile("NOTAM_$location-", ".part", dir)
        } catch (_: IOException) {
            return@withContext failed("Check available storage and try again.")
        } catch (_: SecurityException) {
            return@withContext failed("Check available storage and try again.")
        }
        try {
            val url = URL("https://api.flightintel.com/notams/$location")
            if (!NetworkUtils.doHttpGet(context, url, download, null, null, null)) {
                return@withContext failed("No internet connection.")
            }
            val loaded = readOrNull(download) ?: return@withContext failed("The response couldn’t be read.")
            if (!download.renameTo(file)) return@withContext failed("Check available storage and try again.")
            loaded
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (e: Exception) {
            failed(notamFailure(e))
        } finally {
            download.delete()
        }
    }

    private fun readOrNull(file: File): NotamResult.Loaded? = try {
        if (!file.exists()) null
        else NotamResult.Loaded(file.inputStream().use(NotamParser::parse), Instant.ofEpochMilli(file.lastModified()))
    } catch (e: Exception) {
        Log.w("NotamRepository", "Couldn't read ${file.name}", e)
        null
    }

    /** Copies too old to serve even when no newer one can be had */
    private fun removeOld(dir: File) {
        val now = System.currentTimeMillis()
        dir.listFiles()?.filter { now - it.lastModified() > MAX_KEEP }?.forEach { it.delete() }
    }

    companion object {
        private const val DIR_NAME = "notam"
        private const val MAX_AGE = 15 * DateUtils.MINUTE_IN_MILLIS
        private const val MAX_KEEP = DateUtils.DAY_IN_MILLIS
    }
}

internal fun notamFailure(error: Exception) = when (error) {
    is UnknownHostException, is ConnectException -> "Check your internet connection and try again."
    is SocketTimeoutException -> "The NOTAM service took too long to respond."
    is SecurityException, is FileNotFoundException -> "Check available storage and try again."
    else -> "The NOTAM service is unavailable. Try again later."
}
