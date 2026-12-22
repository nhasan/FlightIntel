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

package com.nadmm.airports.wx

import android.content.Context
import android.graphics.Bitmap
import android.graphics.ImageDecoder
import com.nadmm.airports.utils.NetworkUtils
import com.nadmm.airports.utils.SystemUtils
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import java.io.File
import java.io.IOException

internal object GfaRepository {
    fun charts(context: Context, request: GfaState<Bitmap>, force: Boolean): Flow<GfaState<Bitmap>> = flow {
        // WxCache removes expired files on construction. Keep this chart until a replacement decodes.
        val directory = SystemUtils.getCacheDir(context, "wx/gfa")
        val latest = load(directory, request, force, decode = ::decode, onCached = { emit(it) }) { file ->
            NetworkUtils.doHttpsGet(context, NoaaService.AWC_HOST, "/data/products/gfa/${request.forecast.fileName}", file)
        }
        emit(latest)
    }.flowOn(Dispatchers.IO)

    private fun decode(file: File): Bitmap? = try {
        // ImageDecoder rejects partial images. Check the header before allocating the full bitmap.
        ImageDecoder.decodeBitmap(ImageDecoder.createSource(file)) { _, info, _ ->
            if (info.mimeType != "image/png" || info.size.width.toLong() * info.size.height > 16_000_000) {
                throw IOException("Invalid GFA chart")
            }
        }
    } catch (_: IOException) {
        null
    }

    internal suspend fun <T : Any> load(
        directory: File,
        request: GfaState<T>,
        force: Boolean,
        decode: (File) -> T?,
        now: () -> Long = System::currentTimeMillis,
        onCached: suspend (GfaState<T>) -> Unit = {},
        fetch: suspend (File) -> Boolean,
    ): GfaState<T> {
        val file = directory.resolve(request.forecast.fileName)
        val modified = file.lastModified()
        val cached = if (modified > request.fetched && file.isFile) {
            decode(file)?.let { request.copy(image = it, fetched = modified) }
        } else null
        val previous = cached ?: request
        if (!force && previous.isFresh(now())) return previous.copy(status = ReportStatus.AVAILABLE)
        if (cached != null) onCached(cached)

        val failed = previous.copy(status = ReportStatus.FAILED)
        return try {
            currentCoroutineContext().ensureActive()
            // Rapid switches can leave an earlier download unwinding, even for the same product.
            val temp = File.createTempFile("gfa", ".part", directory)
            try {
                if (!fetch(temp)) return failed
                currentCoroutineContext().ensureActive()
                val image = decode(temp) ?: return failed
                val fetched = now()
                currentCoroutineContext().ensureActive()
                // Replace atomically. Even if storage disappears, the decoded chart is usable in memory.
                temp.setLastModified(fetched)
                temp.renameTo(file)
                GfaState(request.forecast, image, fetched, ReportStatus.AVAILABLE)
            } finally {
                temp.delete()
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: NetworkUtils.NoContentException) {
            previous.copy(status = ReportStatus.UNAVAILABLE)
        } catch (_: Exception) {
            failed
        }
    }
}
