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

package com.nadmm.airports.scratchpad

import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.core.content.FileProvider
import java.io.File
import java.io.IOException
import kotlin.time.Duration.Companion.days
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Freeze the requested page at the tap. The user can keep writing during PNG compression. */
internal fun ScratchPad.shareImage(style: PadStyle): ScratchPadImage? {
    val form = size ?: return null
    val snapshot = strokes.snapshot()
    return ScratchPadImage(template, form, style, snapshot, legacy?.mask?.takeIf { snapshot.background })
}

internal suspend fun ScratchPadImage.shareIntent(context: Context): Intent? {
    return withContext(Dispatchers.IO) {
        try {
            val file = writePng(File(context.cacheDir, "shared"))
            val uri = FileProvider.getUriForFile(context, ScratchPadFileProvider.AUTHORITY, file)
            val send = Intent(Intent.ACTION_SEND)
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                .setType("image/png")
                .putExtra(Intent.EXTRA_STREAM, uri)
                .apply { clipData = ClipData.newRawUri(null, uri) }
            if (send.resolveActivity(context.packageManager) == null) throw ActivityNotFoundException()
            Intent.createChooser(send, "Share Scratch Pad")
        } catch (_: IOException) {
            null
        } catch (_: IllegalArgumentException) {
            null
        } catch (_: SecurityException) {
            null
        }
    }
}

private fun ScratchPadImage.writePng(directory: File): File {
    directory.mkdirs()
    // A previous share may still be in use when another pad is shared.
    val cutoff = System.currentTimeMillis() - 1.days.inWholeMilliseconds
    directory.listFiles()?.filter {
        it.name.startsWith("scratchpad-") && it.extension == "png" && it.lastModified() < cutoff
    }?.forEach { it.delete() }
    val file = File.createTempFile("scratchpad-", ".png", directory)
    val bitmap = render().asAndroidBitmap()
    try {
        if (!file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 0, it) }) {
            throw IOException("Unable to write scratch pad PNG")
        }
        return file
    } catch (failure: IOException) {
        file.delete()
        throw failure
    } finally {
        bitmap.recycle()
    }
}
