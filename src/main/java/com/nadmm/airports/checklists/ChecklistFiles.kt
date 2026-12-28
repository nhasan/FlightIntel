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

package com.nadmm.airports.checklists

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.core.content.FileProvider
import com.nadmm.airports.utils.SystemUtils
import java.io.IOException

/** Reads and writes checklists as files, for importing, sharing and saving. */
object ChecklistFiles {
    internal class TooLarge : IOException()

    /** Larger than any checklist; a bigger file is something else. */
    private const val MAX_BYTES = 1024 * 1024

    private const val AUTHORITY = "com.nadmm.airports.fileprovider"

    // Some editors start a UTF-8 file with one; it isn't part of the text
    private val BYTE_ORDER_MARK = Char(0xFEFF).toString()

    /** A file name for a checklist, such as "N12345 Cessna 172S.checklist.txt". */
    fun fileName(name: String): String {
        val safe = name.replace(Regex("""[\\/:*?"<>|\p{Cntrl}]"""), " ").trim().ifEmpty { "Checklist" }
        return "$safe.checklist.txt"
    }

    /** The text of the file at [uri], or why it can't be read. */
    fun read(context: Context, uri: Uri): Result<String> = runCatching {
        context.contentResolver.openInputStream(uri)?.use { input ->
            val out = java.io.ByteArrayOutputStream()
            val buffer = ByteArray(8192)
            while (true) {
                val n = input.read(buffer)
                if (n < 0) break
                out.write(buffer, 0, n)
                if (out.size() > MAX_BYTES) throw TooLarge()
            }
            out.toString(Charsets.UTF_8.name()).removePrefix(BYTE_ORDER_MARK)
        } ?: throw IOException("The file can't be opened")
    }

    /** Writes [text] to the file at [uri], such as one the pilot picked to save to. */
    fun write(context: Context, uri: Uri, text: String): Result<Unit> = runCatching {
        context.contentResolver.openOutputStream(uri, "wt")?.use { it.write(text.toByteArray()) }
            ?: throw IOException("The file can't be written")
    }

    /**
     * An intent to send the checklist [text], named [name], to another app as
     * a file; a failure when the file can't be written, such as while shared
     * storage is unavailable.
     */
    fun shareIntent(context: Context, name: String, text: String): Result<Intent> = runCatching {
        val file = SystemUtils.getExternalFile(context, "tmp", fileName(name))
            ?: throw IOException("Storage is unavailable")
        file.parentFile?.mkdirs()
        file.writeText(text)
        val uri = FileProvider.getUriForFile(context, AUTHORITY, file)
        val send = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, name)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        if (send.resolveActivity(context.packageManager) == null) throw ActivityNotFoundException()
        Intent.createChooser(send, "Share checklist")
    }
}
