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
import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import androidx.compose.ui.platform.toClipEntry
import androidx.core.net.toUri
import com.nadmm.airports.utils.DataUtils
import kotlinx.coroutines.launch

internal fun Context.tryStart(intent: Intent) = tryLaunch { startActivity(intent) }

internal inline fun tryLaunch(launch: () -> Unit): Boolean = try {
    launch()
    true
} catch (_: ActivityNotFoundException) {
    false
} catch (_: SecurityException) {
    false
}

internal suspend fun copyFeedback(label: String, sdk: Int, write: suspend () -> Unit): String? = try {
    write()
    if (sdk < Build.VERSION_CODES.TIRAMISU) "$label copied" else null
} catch (_: SecurityException) {
    "Clipboard unavailable"
}

internal fun Feedback.copy(label: String, text: String) {
    scope.launch {
        copyFeedback(label, Build.VERSION.SDK_INT) {
            clipboard.setClipEntry(ClipData.newPlainText(label, text).toClipEntry())
        }?.let(::show)
    }
}

internal fun Feedback.share(label: String, text: String, link: String? = null) {
    val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text)
    // The chooser itself can launch even when no app accepts the payload.
    if (send.resolveActivity(context.packageManager) != null &&
        context.tryStart(Intent.createChooser(send, "Share $label"))) return
    if (link != null) offer("No sharing app available", "Copy link", link) { copy("Link", link) }
    else offer("No sharing app available", "Copy text", text) { copy(label, text) }
}

internal fun Feedback.dial(number: String) {
    val digits = DataUtils.decodePhoneNumber(number)
    if (!context.tryStart(Intent(Intent.ACTION_DIAL, Uri.fromParts("tel", digits, null)))) {
        offer("No phone app available", "Copy number", digits) { copy("Phone number", digits) }
    }
}

internal fun Feedback.openMap(uri: String) {
    if (!context.tryStart(Intent(Intent.ACTION_VIEW, uri.toUri()))) {
        val coordinates = uri.removePrefix("geo:").substringBefore('?')
        offer("No map app available", "Copy coordinates", coordinates) { copy("Coordinates", coordinates) }
    }
}
