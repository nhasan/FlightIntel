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

package com.nadmm.airports.clocks

import android.text.format.DateUtils
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.dimensionResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import com.nadmm.airports.R
import java.util.Locale

/** A timer's time, mm:ss.t, or hh:mm:ss.t once it passes an hour */
fun formatTimer(millis: Long): String {
    val hrs = millis / DateUtils.HOUR_IN_MILLIS
    val mins = millis % DateUtils.HOUR_IN_MILLIS / DateUtils.MINUTE_IN_MILLIS
    val secs = millis % DateUtils.MINUTE_IN_MILLIS / DateUtils.SECOND_IN_MILLIS
    val tenths = millis % DateUtils.SECOND_IN_MILLIS / (DateUtils.SECOND_IN_MILLIS / 10)
    return if (hrs > 0) String.format(Locale.US, "%02d:%02d:%02d.%01d", hrs, mins, secs, tenths)
    else String.format(Locale.US, "%02d:%02d.%01d", mins, secs, tenths)
}

/** The shaded panel the clocks and timers show their time in */
@Composable
fun ClockPanel(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Card(
        modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHighest),
    ) {
        Column(
            Modifier.fillMaxWidth().padding(vertical = 12.dp, horizontal = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            content = content,
        )
    }
}

/**
 * A timer's time, large: its first part bold, its tenths small, as
 * **04**:04.8. While [blinking], as when it's paused or has run out, it
 * fades nearly out and back in.
 */
@Composable
fun TimerDigits(time: String, blinking: Boolean, modifier: Modifier = Modifier) {
    val fade by rememberInfiniteTransition(label = "fade").animateFloat(
        initialValue = 1f,
        targetValue = FADED_ALPHA,
        animationSpec = infiniteRepeatable(tween(FADE_MILLIS, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "fade",
    )
    // The sizes the views had: 64 sp, and the tenths 36 sp
    val digitsSize = with(LocalDensity.current) { dimensionResource(R.dimen.clock_text_size).toSp() }
    val tenthsSize = with(LocalDensity.current) { dimensionResource(R.dimen.clock_tenths_text_size).toSp() }
    val colon = time.indexOf(':')
    val dot = time.lastIndexOf('.')
    Text(
        buildAnnotatedString {
            withStyle(SpanStyle(fontWeight = FontWeight.Bold)) { append(time.substring(0, colon)) }
            append(time.substring(colon, dot))
            withStyle(SpanStyle(fontSize = tenthsSize)) { append(time.substring(dot)) }
        },
        // Read while drawing, so the fade doesn't recompose the text
        modifier.graphicsLayer { alpha = if (blinking) fade else 1f },
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        fontSize = digitsSize,
        textAlign = TextAlign.Center,
    )
}

/**
 * Keeps the screen on while [on], as while a timer is in use, so it doesn't
 * lock part way through an approach; set again whenever the screen is
 * rebuilt, as after it's turned.
 */
@Composable
fun KeepScreenOn(on: Boolean) {
    val view = LocalView.current
    DisposableEffect(view, on) {
        view.keepScreenOn = on
        onDispose { view.keepScreenOn = false }
    }
}

/** How long the time takes to fade out, and again to fade back in */
private const val FADE_MILLIS = 700
/** How faint it gets: nearly gone, but still there */
private const val FADED_ALPHA = 0.1f
