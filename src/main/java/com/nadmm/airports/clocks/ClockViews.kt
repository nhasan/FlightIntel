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

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.foundation.text.modifiers.TextAutoSizeLayoutScope
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp

@Composable
internal fun ClockCard(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Card(
        modifier = modifier,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
    ) {
        Column(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp),
            content = content,
        )
    }
}

/** The width of tabular digits only changes when the format changes. Avoid measuring
 * several candidate sizes ten times per second. */
private data class DigitSize(val maximum: TextUnit, val length: Int, val density: Density) : TextAutoSize {
    private val sizes = TextAutoSize.StepBased(14.sp, maximum, 2.sp)
    private var bounds: Constraints? = null
    private var size = TextUnit.Unspecified

    override fun TextAutoSizeLayoutScope.getFontSize(constraints: Constraints, text: AnnotatedString): TextUnit {
        if (constraints != bounds) {
            size = with(sizes) { getFontSize(constraints, text) }
            bounds = constraints
        }
        return size
    }
}

/** Shrink a long time as a unit, including its tenths. */
@Composable
internal fun ClockDigits(value: String, timer: Boolean = false, finished: Boolean = false, compact: Boolean = false) {
    val density = LocalDensity.current
    val size = remember(timer, compact, value.length, density) {
        val maximum = when {
            !timer -> 56.sp
            compact -> 60.sp
            else -> 76.sp
        }
        DigitSize(maximum, value.length, density)
    }
    val digits = buildAnnotatedString {
        append(value.substringBefore('.'))
        if (timer) withStyle(SpanStyle(fontSize = 0.65.em)) { append('.').append(value.substringAfter('.')) }
    }
    Text(
        digits, Modifier.fillMaxWidth(), autoSize = size,
        style = MaterialTheme.typography.displayLarge.copy(
            fontFeatureSettings = "tnum", fontWeight = FontWeight.Medium, lineHeight = 1.15.em,
        ),
        color = if (finished) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
        maxLines = 1, textAlign = TextAlign.Center,
    )
}

@Composable
internal fun TimerActions(
    primary: String, onPrimary: () -> Unit, enabled: Boolean = true,
    secondary: String? = null, secondaryEnabled: Boolean = true, onSecondary: () -> Unit = {},
) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        val button = Modifier.weight(1f).heightIn(min = 52.dp)
        val padding = PaddingValues(horizontal = 8.dp, vertical = 10.dp)
        if (secondary != null) {
            OutlinedButton(onClick = onSecondary, modifier = button, enabled = secondaryEnabled, contentPadding = padding) {
                Text(secondary, style = MaterialTheme.typography.titleMedium)
            }
        }
        Button(onClick = onPrimary, modifier = button, contentPadding = padding, enabled = enabled) {
            Text(primary, style = MaterialTheme.typography.titleMedium)
        }
    }
}
