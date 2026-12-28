/*
 * FlightIntel for Pilots
 *
 * Copyright 2012-2026 Nadeem Hasan <nhasan@nadmm.com>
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

import java.io.File
import java.io.IOException

/** Blank pads saved before strokes were stored as an image. */
internal const val IMAGE_FILE = "scratchpad.png"

/** An old note can have ink in the top-left corner. Sample across the page to find the paper. */
internal fun legacyPaperColor(width: Int, height: Int, pixel: (Int, Int) -> Int): Int {
    val colors = buildList {
        for (y in 1..8) for (x in 1..8) add(pixel(x * width / 9, y * height / 9))
    }
    return colors.groupingBy { it }.eachCount().maxBy { it.value }.key
}

/**
 * The pad saved for [template] and, for the blank pad, the ink of an image
 * saved before strokes, decoded from its bytes by [decodeInk]. Null when the
 * files can't be read, as while shared storage is unavailable: only a
 * successful directory listing can establish that a pad is new. An image
 * that reads but won't decode is damaged for good, so the pad loads without
 * it, and the next save removes it.
 */
internal fun <T : Any> readScratchPad(
    directory: File?, template: ScratchPadTemplate, decodeInk: (ByteArray) -> T?,
): Pair<ScratchPadStrokes, T?>? {
    try {
        val names = directory?.list() ?: return null
        val strokes = if (template.fileName in names) {
            val text = directory.resolve(template.fileName).readText()
            // Never autosave a partially parsed pad over the original file.
            ScratchPadStrokes.parse(text) { return null }
        } else emptyList()
        val ink = if (template == ScratchPadTemplate.BLANK && IMAGE_FILE in names) {
            decodeInk(directory.resolve(IMAGE_FILE).readBytes())
        } else null
        val pad = ScratchPadStrokes().apply { load(strokes, background = ink != null) }
        return pad to ink
    } catch (_: IOException) {
        return null
    } catch (_: SecurityException) {
        return null
    }
}

/** Only a read of the original pad authorizes a later write. Completion refers to one snapshot. */
internal class PadSaveState(private val temporary: Boolean) {
    private var submitted = 0L
    var failed = false
        private set

    fun submit(revision: Long): Boolean {
        if (temporary || (revision == submitted && !failed)) return false
        submitted = revision
        failed = false
        return true
    }

    fun complete(revision: Long, success: Boolean): Boolean {
        if (revision != submitted) return false
        failed = !success
        return true
    }
}

/** Write the complete file alongside the old one before replacing it. Called on the serial file dispatcher. */
internal fun writeScratchPad(
    directory: File?, template: ScratchPadTemplate, snapshot: StrokeSnapshot, legacyImage: ByteArray?,
): Boolean {
    if (directory == null) return false
    try {
        val image = directory.resolve(IMAGE_FILE)
        val blank = template == ScratchPadTemplate.BLANK
        // Clear may already have autosaved when Undo restores ink from a pre-strokes installation.
        if (blank && snapshot.background && !image.exists()) {
            image.replaceWith(legacyImage ?: return false)
        }
        directory.resolve(template.fileName).replaceWith(snapshot.encode().toByteArray())
        return !blank || snapshot.background || !image.exists() || image.delete()
    } catch (_: IOException) {
        return false
    } catch (_: SecurityException) {
        return false
    }
}

private fun File.replaceWith(contents: ByteArray) {
    val temp = File(parentFile, "$name.tmp")
    try {
        temp.writeBytes(contents)
        if (!temp.renameTo(this)) throw IOException("Cannot replace $name")
    } finally {
        if (temp.isFile) temp.delete()
    }
}
