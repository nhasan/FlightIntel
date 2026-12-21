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
            ScratchPadStrokes.parse(directory.resolve(template.fileName).readText())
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
