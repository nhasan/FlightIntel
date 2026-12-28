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

package com.nadmm.airports.about

import android.content.Intent
import android.net.Uri
import android.os.Build
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.core.net.toUri
import com.nadmm.airports.ui.Feedback
import com.nadmm.airports.ui.copy
import com.nadmm.airports.ui.rememberFeedback
import com.nadmm.airports.ui.tryStart

internal data class AppVersion(val name: String?, val build: Long) {
    val label = if (name.isNullOrBlank()) "Build $build" else "Version $name"
    val description = if (name.isNullOrBlank()) "FlightIntel (build $build)" else "FlightIntel $name (build $build)"
}

/** Try the store first. Some devices only have a browser. */
internal fun openStore(packageName: String, launch: (String) -> Boolean): String? {
    val web = "https://play.google.com/store/apps/details?id=$packageName"
    return if (launch("market://details?id=$packageName") || launch(web)) null else web
}

@Composable
internal fun rememberAboutLinks(): AboutLinks {
    val feedback = rememberFeedback()
    return remember(feedback) { AboutLinks(feedback) }
}

internal class AboutLinks(val feedback: Feedback) {
    private val context get() = feedback.context

    fun open(url: String) {
        if (!launch(url)) unavailable("No app can open this link.", url)
    }

    fun rate() {
        openStore(context.packageName, ::launch)?.let { unavailable("Google Play is unavailable.", it) }
    }

    fun contact(version: AppVersion) {
        val uri = "mailto:${AboutContent.EMAIL}?subject=${Uri.encode(version.description)}"
        if (!launch(uri)) unavailable("No email app is available.", AboutContent.EMAIL)
    }

    private fun launch(address: String): Boolean {
        val action = if (address.startsWith("mailto:")) Intent.ACTION_SENDTO else Intent.ACTION_VIEW
        return context.tryStart(Intent(action, address.toUri()))
    }

    private fun unavailable(message: String, address: String) {
        feedback.offer(message, "Copy", address) { copy("Address", address) }
    }

    fun copy(label: String, text: String) = feedback.copy(label, text)
}
