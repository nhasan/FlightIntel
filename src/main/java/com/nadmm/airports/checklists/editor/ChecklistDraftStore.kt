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

package com.nadmm.airports.checklists.editor

import com.nadmm.airports.checklists.ChecklistQueue
import java.io.File
import java.io.IOException
import java.util.UUID

/** Private, unbacked text. The imported source and the aircraft's saved checklist stay untouched. */
internal class ChecklistDraftStore(private val directory: () -> File) {
    private val queue = ChecklistQueue()

    private fun file(key: String) = directory().resolve(UUID.fromString(key).toString())

    suspend fun read(key: String) = queue.submit {
        file(key).takeIf { it.exists() }?.readText()
    }.await()

    // The queue also orders a final pause flush and discard against any outstanding autosave.
    fun write(key: String, text: String) = queue.submit {
        val target = file(key)
        val dir = target.parentFile ?: throw IOException("Missing draft directory")
        if (!dir.isDirectory && !dir.mkdirs()) throw IOException("Cannot create draft directory")
        val temp = File(dir, "$key.tmp")
        try {
            temp.writeText(text)
            if (!temp.renameTo(target)) throw IOException("Cannot replace draft")
        } finally {
            temp.delete()
        }
    }

    fun discard(key: String) = queue.submit { file(key).delete() }
}
