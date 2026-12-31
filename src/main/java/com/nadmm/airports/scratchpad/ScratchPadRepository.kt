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

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.core.content.edit
import androidx.core.graphics.createBitmap
import androidx.core.graphics.get
import com.nadmm.airports.settings.flightPreferences
import com.nadmm.airports.utils.SystemUtils
import kotlin.math.sqrt
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** The old PNG is kept in memory for as long as a Clear can still be undone. */
internal class LegacyInk(val mask: ImageBitmap, val png: ByteArray)

/** One session per template. Only the stroke list and form dimensions survive a fresh launch. */
internal class ScratchPad(
    val template: ScratchPadTemplate,
    val strokes: ScratchPadStrokes = ScratchPadStrokes(),
    val legacy: LegacyInk? = null,
    val temporary: Boolean = false,
    var size: PadSize? = null,
) {
    val saves = PadSaveState(temporary)
    var offset = PadOffset()
}

internal class ScratchPadRepository(private val context: Context) {
    private val prefs = context.flightPreferences

    var selected: ScratchPadTemplate
        get() = ScratchPadTemplate.of(prefs.getString(TEMPLATE_KEY, null))
        set(value) = prefs.edit { putString(TEMPLATE_KEY, value.name) }

    // Queue this read behind the previous visit's last write. Store only the template, never its ink.
    suspend fun previousFailures(): Set<ScratchPadTemplate> = withContext(files) {
        ScratchPadTemplate.entries.filterTo(mutableSetOf()) { prefs.getBoolean(failureKey(it), false) }
    }

    fun acknowledge(template: ScratchPadTemplate) {
        fileScope.launch { prefs.edit { remove(failureKey(template)) } }
    }

    private fun directory() = try {
        SystemUtils.getExternalDir(context, "tmp")
    } catch (_: SecurityException) {
        null
    }

    suspend fun load(template: ScratchPadTemplate): ScratchPad = withContext(files) {
        val restored = readScratchPad(directory(), template) { png ->
            BitmapFactory.decodeByteArray(png, 0, png.size)?.let { bitmap ->
                try {
                    LegacyInk(bitmap.inkMask().asImageBitmap(), png)
                } finally {
                    bitmap.recycle()
                }
            }
        } ?: return@withContext ScratchPad(template, temporary = true)
        val [strokes, legacy] = restored
        // Older versions remembered a single upright form size for all three pads.
        val size = if (strokes.isEmpty) null else {
            PadSize.parse(prefs.getString(sizeKey(template), null)) ?: PadSize.parse(prefs.getString(PAGE_KEY, null))
        }
        ScratchPad(template, strokes, legacy, size = size)
    }

    /** Snapshot on the UI thread. The next visit's read queues behind all saves, even after the activity closes. */
    fun save(pad: ScratchPad, complete: (Boolean) -> Unit) {
        val snapshot = pad.strokes.snapshot()
        val size = pad.size
        val template = pad.template
        val png = pad.legacy?.png
        fileScope.launch {
            val success = writeScratchPad(directory(), template, snapshot, png)
            prefs.edit {
                if (success) {
                    remove(failureKey(template))
                    if (size != null) putString(sizeKey(template), size.encode())
                } else putBoolean(failureKey(template), true)
            }
            withContext(Dispatchers.Main.immediate) { complete(success) }
        }
    }

    private companion object {
        const val TEMPLATE_KEY = "scratchpad_template"
        const val PAGE_KEY = "scratchpad_page"
        fun failureKey(template: ScratchPadTemplate) = "scratchpad_unsaved_${template.name}"
        fun sizeKey(template: ScratchPadTemplate) = "${PAGE_KEY}_${template.name}"

        val files = Dispatchers.IO.limitedParallelism(1)
        val fileScope = CoroutineScope(SupervisorJob() + files)
    }
}

/** Convert older image-only notes to an alpha mask so the ink follows the current theme. */
private fun Bitmap.inkMask(): Bitmap {
    val w = width
    val h = height
    val paper = legacyPaperColor(w, h) { x, y -> this[x, y] }
    val pr = Color.red(paper)
    val pg = Color.green(paper)
    val pb = Color.blue(paper)
    val ink = createBitmap(w, h, Bitmap.Config.ALPHA_8)
    val row = IntArray(w)
    val alpha = IntArray(w)
    for (y in 0 until h) {
        getPixels(row, 0, w, 0, y, w, 1)
        for (x in 0 until w) {
            val c = row[x]
            val dr = Color.red(c) - pr
            val dg = Color.green(c) - pg
            val db = Color.blue(c) - pb
            // How far from the paper, as a share of the furthest a colour can be
            val d = sqrt((dr * dr + dg * dg + db * db).toFloat()) / 441.7f
            alpha[x] = Color.argb(((d * 2f).coerceAtMost(1f) * 255).toInt(), 0, 0, 0)
        }
        ink.setPixels(alpha, 0, w, 0, y, w, 1)
    }
    return ink
}
