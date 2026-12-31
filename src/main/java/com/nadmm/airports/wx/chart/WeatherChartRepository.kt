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

package com.nadmm.airports.wx.chart

import android.content.Context
import android.graphics.ImageDecoder
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import com.nadmm.airports.utils.NetworkUtils
import com.nadmm.airports.utils.SystemUtils
import com.nadmm.airports.wx.NoaaService
import com.nadmm.airports.wx.ReportStatus
import java.io.File
import java.io.IOException
import java.net.NoRouteToHostException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn

internal object WeatherChartRepository {
    fun charts(context: Context, request: ChartState<ImageBitmap>, force: Boolean): Flow<ChartState<ImageBitmap>> = flow {
        val product = request.chart.product
        val directory = SystemUtils.getCacheDir(context, product.cacheDirectory)
        val latest = load(directory, request, force, decode = { decode(it, product) }, onCached = { emit(it) }) { file ->
            NetworkUtils.doHttpsGet(context, NoaaService.AWC_HOST, request.chart.path, file).also {
                if (!it) throw NoRouteToHostException()
            }
        }
        emit(latest)
    }.flowOn(Dispatchers.IO)

    internal fun decode(file: File, product: ChartProduct): ImageBitmap? = try {
        // ImageDecoder rejects partial images. Check the header before allocating the full bitmap.
        ImageDecoder.decodeBitmap(ImageDecoder.createSource(file)) { _, info, _ ->
            if (!product.accepts(info.mimeType, info.size.width, info.size.height)) {
                throw IOException("Invalid $product chart")
            }
        }.asImageBitmap()
    } catch (_: IOException) {
        null
    }

    internal fun <T : Any> cached(directory: File, request: ChartState<T>, decode: (File) -> T?): ChartState<T> {
        val file = directory.resolve(request.chart.cacheName)
        val modified = file.lastModified()
        if (modified <= request.fetched || !file.isFile) return request
        val image = decode(file) ?: return request
        return request.copy(image = image, fetched = modified)
    }

    internal suspend fun <T : Any> load(
        directory: File,
        request: ChartState<T>,
        force: Boolean,
        decode: (File) -> T?,
        now: () -> Long = System::currentTimeMillis,
        onCached: suspend (ChartState<T>) -> Unit = {},
        fetch: suspend (File) -> Boolean,
    ): ChartState<T> {
        val file = directory.resolve(request.chart.cacheName)
        val previous = cached(directory, request, decode)
        if (!force && previous.isFresh(now())) return previous.copy(status = ReportStatus.AVAILABLE)
        if (previous !== request) onCached(previous)

        val failed = previous.copy(status = ReportStatus.FAILED)
        return try {
            currentCoroutineContext().ensureActive()
            // Rapid switches can leave an earlier download unwinding, even for the same product.
            val temp = File.createTempFile(request.chart.product.folder, ".part", directory)
            try {
                if (!fetch(temp)) return failed
                currentCoroutineContext().ensureActive()
                val image = decode(temp) ?: return failed
                val fetched = now()
                currentCoroutineContext().ensureActive()
                // Replace atomically. Even if storage disappears, the decoded chart is usable in memory.
                temp.setLastModified(fetched)
                temp.renameTo(file)
                ChartState(request.chart, image, fetched, ReportStatus.AVAILABLE)
            } finally {
                temp.delete()
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: NetworkUtils.NoContentException) {
            previous.copy(status = ReportStatus.UNAVAILABLE)
        } catch (e: Exception) {
            previous.copy(status = ReportStatus.failure(e))
        }
    }
}
