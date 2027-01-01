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
package com.nadmm.airports.utils

import java.io.File

/**
 * The path of [name] in [directory] once it's complete, downloading it first
 * with [download] when it's missing or empty. The download goes to a temporary
 * file that only replaces [name] when it succeeds and isn't empty, so a failed
 * or interrupted transfer never looks downloaded. Null when [directory] is
 * unavailable, so a relative path never reaches FileProvider.
 */
fun downloadedPath(
    directory: File?, name: String, valid: (File) -> Boolean = { true }, download: ((File) -> Boolean)? = null,
): String? {
    if (directory == null || !directory.isDirectory) return null
    val file = directory.resolve(name)
    if (!file.isFile || file.length() == 0L || !valid(file)) {
        if (download == null) return null
        val temp = directory.resolve("$name.part")
        try {
            if (!download(temp) || temp.length() == 0L || !valid(temp) || !temp.renameTo(file)) return null
        } finally {
            temp.delete()
        }
    }
    return file.absolutePath.takeIf { file.canRead() }
}
