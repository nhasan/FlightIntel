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

import android.content.Context
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.Clipboard
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.LocalLifecycleOwner
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

internal enum class Delivery { SHOW, AFTER_UNDO, IGNORE }

internal data class FeedbackMessage(val text: String, val action: String? = null, val target: Any? = null) {
    val duration get() = if (action == null) SnackbarDuration.Short else SnackbarDuration.Long

    fun delivery(current: FeedbackMessage?) = when {
        current == this -> Delivery.IGNORE
        current?.action != null && action == null -> Delivery.IGNORE
        current?.action == "Undo" && action != "Undo" -> Delivery.AFTER_UNDO
        else -> Delivery.SHOW
    }
}

/** One screen or open sheet owns its messages and action callbacks. Never queue a stream of old errors. */
internal class Feedback(
    val context: Context, val clipboard: Clipboard, val scope: CoroutineScope, private val lifecycle: Lifecycle,
) {
    val host = SnackbarHostState()
    private var current: FeedbackMessage? = null
    private var pending: Pair<FeedbackMessage, () -> Unit>? = null
    private var job: Job? = null

    fun show(text: String) = present(FeedbackMessage(text)) {}

    fun offer(text: String, action: String, target: Any? = null, perform: () -> Unit) =
        present(FeedbackMessage(text, action, target), perform)

    private fun present(message: FeedbackMessage, perform: () -> Unit) {
        if (!lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) return
        when (message.delivery(current)) {
            Delivery.IGNORE -> return
            Delivery.AFTER_UNDO -> {
                pending = message to perform
                return
            }
            Delivery.SHOW -> dismiss()
        }
        current = message
        job = scope.launch {
            val result = host.showSnackbar(message.text, message.action, duration = message.duration)
            current = null
            val next = pending
            pending = null
            if (result == SnackbarResult.ActionPerformed) perform()
            next?.let { [queued, action] -> present(queued, action) }
        }
    }

    fun dismissTarget(target: Any) {
        if (pending?.first?.target == target) pending = null
        if (current?.target == target) {
            val next = pending
            dismiss()
            next?.let { [queued, action] -> present(queued, action) }
        }
    }

    fun dismiss() {
        pending = null
        current = null
        job?.cancel()
        host.currentSnackbarData?.dismiss()
    }

    /** Clocks and E6B keep a reset snapshot until the action is used, invalidated or dismissed. */
    suspend fun awaitUndo(message: String): Boolean =
        host.showSnackbar(message, "Undo", duration = SnackbarDuration.Long) == SnackbarResult.ActionPerformed
}

@Composable
internal fun rememberFeedback(): Feedback {
    val context = LocalContext.current
    val clipboard = LocalClipboard.current
    val scope = rememberCoroutineScope()
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val feedback = remember(context, clipboard, scope, lifecycle) { Feedback(context, clipboard, scope, lifecycle) }
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) { feedback.dismiss() }
    return feedback
}

/** The map buttons leave about 350 dp on a phone. Keep a short action beside the message there. */
internal fun stackFeedbackAction(width: Dp, fontScale: Float, action: String?): Boolean {
    if (action == null) return false
    val minimum = if (action.length <= 5) 300.dp else 360.dp
    return width < minimum * fontScale.coerceAtLeast(1f)
}

/** The host supplies safe insets. Keep Material's accessibility-aware timeout. */
@Composable
internal fun FeedbackHost(feedback: Feedback, modifier: Modifier = Modifier) {
    BoxWithConstraints(modifier.fillMaxWidth(), contentAlignment = Alignment.BottomCenter) {
        val width = maxWidth.coerceAtMost(560.dp)
        val scale = LocalDensity.current.fontScale
        SnackbarHost(feedback.host, Modifier.widthIn(max = width)) { data ->
            val colors = MaterialTheme.colorScheme
            Snackbar(
                snackbarData = data, actionOnNewLine = stackFeedbackAction(width, scale, data.visuals.actionLabel),
                containerColor = colors.inverseSurface, contentColor = colors.inverseOnSurface,
                actionColor = colors.inversePrimary,
            )
        }
    }
}

/** Keep a failed operation and its recovery action beside the data, even after a rotation. */
@Composable
internal fun InlineFeedback(
    message: String,
    modifier: Modifier = Modifier,
    color: Color = MaterialTheme.colorScheme.onSurfaceVariant,
    actionLabel: String = "Retry",
    enabled: Boolean = true,
    onAction: (() -> Unit)? = null,
) {
    Row(modifier.fillMaxWidth().heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(
            message,
            Modifier.weight(1f).padding(vertical = 6.dp).semantics { liveRegion = LiveRegionMode.Polite },
            style = MaterialTheme.typography.bodyMedium, color = color,
        )
        if (onAction != null) TextButton(onClick = onAction, enabled = enabled) { Text(actionLabel) }
    }
}
