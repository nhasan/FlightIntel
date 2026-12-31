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
import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFontFamilyResolver
import androidx.compose.ui.platform.LocalLocaleList
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.compose.currentStateAsState
import com.nadmm.airports.ui.FeedbackHost
import com.nadmm.airports.ui.keepScreenOnIf
import com.nadmm.airports.ui.navigation.LocalDrawerOpen
import com.nadmm.airports.ui.rememberFeedback

@Composable
internal fun ScratchPadScreen(model: ScratchPadViewModel, openDrawer: () -> Unit, share: (Intent) -> Unit) {
    val state by model.state.collectAsStateWithLifecycle()
    val context = LocalContext.current.applicationContext
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val phase by lifecycle.currentStateAsState()
    val active = phase == Lifecycle.State.RESUMED && !LocalDrawerOpen.current
    val feedback = rememberFeedback()
    var request by remember { mutableStateOf<ScratchPadImage?>(null) }
    val sharing = request != null
    var menu by remember { mutableStateOf<PadMenu?>(null) }
    BackHandler(enabled = active && menu != null) { menu = null }
    val style = rememberPadStyle()

    fun dismiss() {
        menu = null
        feedback.dismiss()
    }

    fun leave() {
        request = null
        dismiss()
    }

    // Pushing a shared destination pauses this entry while the activity stays resumed.
    LifecycleResumeEffect(model) {
        onPauseOrDispose {
            leave()
            model.flush()
        }
    }

    fun select(template: ScratchPadTemplate) {
        leave()
        model.select(template)
    }

    fun clearPad() {
        val pad = state.pad ?: return
        if (pad.strokes.isEmpty) return
        dismiss()
        model.clear()
        val cleared = pad.strokes.revision
        val message = when (pad.template) {
            ScratchPadTemplate.BLANK -> "Scratch pad cleared"
            else -> "${pad.template.title} pad cleared"
        }
        feedback.offer(message, "Undo", cleared) {
            if (pad === model.state.value.pad && cleared == pad.strokes.revision) model.undo()
        }
    }

    fun sharePad() {
        val pad = state.pad ?: return
        if (!active || request != null) return
        dismiss()
        request = pad.shareImage(style)
        if (request == null) feedback.show("Unable to share the scratch pad")
    }

    val image = request
    if (active && image != null) {
        LaunchedEffect(image) {
            try {
                val intent = image.shareIntent(context)
                if (request !== image || lifecycle.currentState != Lifecycle.State.RESUMED) return@LaunchedEffect
                if (intent == null) feedback.show("Unable to share the scratch pad") else share(intent)
            } catch (_: ActivityNotFoundException) {
                feedback.show("No app can share this image")
            } catch (_: SecurityException) {
                feedback.show("Unable to share the scratch pad")
            } finally {
                if (request === image) request = null
            }
        }
    }

    Scaffold(
        modifier = Modifier.keepScreenOnIf(active),
        contentWindowInsets = WindowInsets.safeDrawing,
        topBar = {
            ScratchPadToolbar(
                state = state, sharing = sharing, select = ::select,
                openDrawer = {
                    leave()
                    openDrawer()
                },
                choose = {
                    menu = null
                    model.choose(it)
                },
                undo = {
                    dismiss()
                    model.undo()
                },
                redo = {
                    dismiss()
                    model.redo()
                },
                share = ::sharePad,
                menu = { requested -> menu = requested.takeUnless { it == menu } },
            )
        },
        snackbarHost = { FeedbackHost(feedback) },
    ) { padding ->
        Box(Modifier.fillMaxSize().padding(padding).consumeWindowInsets(padding)) {
            Column(Modifier.fillMaxSize()) {
                if (state.pad?.temporary == true) StorageWarning("Temporary pad · Changes won’t be saved")
                val retry = state.retryable
                val previous = state.unacknowledged
                if (retry != null) {
                    StorageWarning("Couldn’t save the ${retry.title} pad", "Retry") { model.retry(retry) }
                } else if (previous != null) {
                    StorageWarning("Last changes to the ${previous.title} pad weren’t saved", "Dismiss") {
                        model.acknowledge(previous)
                    }
                }
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    ScratchPadCanvas(
                        state, style, interactive = active && menu == null,
                        onStart = { feedback.dismiss() }, onChange = model::changed,
                    )
                    if (state.pad == null) CircularProgressIndicator()
                }
            }
            menu?.let {
                ScratchPadMenu(it, state, sharing, ::select, ::sharePad, ::clearPad) { menu = null }
            }
        }
    }
}

@Composable
private fun rememberPadStyle(): PadStyle {
    val colors = MaterialTheme.colorScheme
    val body = MaterialTheme.typography.bodySmall
    val density = LocalDensity.current
    val fonts = LocalFontFamilyResolver.current
    val locales = LocalLocaleList.current
    return remember(colors, body, density, fonts, locales) {
        // The page transform applies display density. Only scale the label for the user's font size here.
        val size = with(density) { 12.sp.toDp().value.sp }
        val label = TextStyle(fontFamily = body.fontFamily, fontWeight = body.fontWeight, fontSize = size)
        PadStyle(colors.surface, colors.onSurface, density.density, label, fonts, locales)
    }
}

@Composable
private fun StorageWarning(message: String, action: String? = null, onAction: () -> Unit = {}) {
    Surface(color = MaterialTheme.colorScheme.errorContainer) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(
                message,
                Modifier.weight(1f).padding(vertical = 8.dp), style = MaterialTheme.typography.bodyMedium,
            )
            if (action != null) TextButton(onClick = onAction) { Text(action) }
        }
    }
}
