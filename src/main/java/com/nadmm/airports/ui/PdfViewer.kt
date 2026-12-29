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

package com.nadmm.airports.ui

import android.content.ActivityNotFoundException
import android.content.Intent
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.core.net.toUri
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.withResumed
import com.nadmm.airports.aeronav.completePdf
import com.nadmm.airports.utils.SystemUtils
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

internal enum class PdfIssue(val title: String, val detail: String) {
    VIEWER("PDF viewer needed", "Install a PDF viewer, then open the saved file again."),
    STORE("App store unavailable", "Install a PDF viewer from your preferred app store, then try again."),
    STORAGE("Storage unavailable", "Reconnect storage and open the file again."),
    FILE("PDF unavailable", "The saved file is missing or unreadable. Download it again."),
    OPEN("Unable to open PDF", "Check that your PDF viewer can open this file and try again."),
}

internal fun pdfIssue(root: File?, file: File): PdfIssue? = when {
    root == null || !root.isDirectory || !root.canRead() -> PdfIssue.STORAGE
    !file.isFile || !file.canRead() || !completePdf(file) -> PdfIssue.FILE
    else -> null
}

internal fun findPdfViewer(launch: (String) -> Boolean): PdfIssue? {
    val query = "search?q=pdf%20viewer&c=apps"
    return if (launch("market://$query") || launch("https://play.google.com/store/$query")) null else PdfIssue.STORE
}

/** Keep the prompt outside the requesting row, even if it scrolls away while a file is downloading. */
@Composable
internal fun rememberPdfViewer(onMissing: (String) -> Boolean = { false }): (String) -> Unit {
    var requested by rememberSaveable { mutableStateOf<String?>(null) }
    PdfViewer(requested, onMissing = onMissing, consume = { path ->
        if (requested != path) false else {
            requested = null
            true
        }
    })
    return remember { { path: String -> requested = path } }
}

/** Check ownership after file IO and immediately before launch. Two rows can share the same PDF. */
@Composable
internal fun PdfViewer(
    requested: String?, requestId: Long? = null, consume: (String) -> Boolean,
    onMissing: (String) -> Boolean, onOpened: () -> Unit = {},
) {
    val context = LocalContext.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    var problem by rememberSaveable { mutableStateOf<PdfIssue?>(null) }
    LaunchedEffect(requested, requestId) {
        val path = requested ?: return@LaunchedEffect
        val issue = withContext(Dispatchers.IO) {
            try {
                pdfIssue(SystemUtils.getExternalDir(context, null), File(path))
            } catch (_: SecurityException) {
                PdfIssue.STORAGE
            }
        }
        lifecycle.withResumed {
            if (!consume(path)) return@withResumed
            if (issue == PdfIssue.FILE && onMissing(path)) return@withResumed
            problem = issue ?: try {
                context.startActivity(SystemUtils.pdfIntent(context, path))
                onOpened()
                null
            } catch (_: ActivityNotFoundException) {
                PdfIssue.VIEWER
            } catch (_: SecurityException) {
                PdfIssue.OPEN
            } catch (_: IllegalArgumentException) {
                PdfIssue.OPEN
            }
        }
    }
    problem?.let { issue ->
        val close = { problem = null }
        AlertDialog(
            onDismissRequest = close,
            title = { Text(issue.title) },
            text = { Text(issue.detail) },
            confirmButton = {
                if (issue == PdfIssue.VIEWER) {
                    TextButton(onClick = {
                        problem = findPdfViewer { context.tryStart(Intent(Intent.ACTION_VIEW, it.toUri())) }
                    }) { Text("Find a viewer") }
                } else TextButton(onClick = close) { Text("Close") }
            },
            dismissButton = {
                if (issue == PdfIssue.VIEWER) TextButton(onClick = close) { Text("Cancel") }
            },
        )
    }
}
