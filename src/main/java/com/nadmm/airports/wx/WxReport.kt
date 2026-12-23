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

package com.nadmm.airports.wx

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.os.Build
import android.widget.Toast
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.Card
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import com.nadmm.airports.R
import com.nadmm.airports.wx.utils.ReportField

@Composable
internal fun RetryMessage(message: String, refresh: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(start = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(message, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
        TextButton(onClick = refresh) { Text("Retry") }
    }
}

@Composable
internal fun ReportCard(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Card(modifier.fillMaxWidth(), colors = weatherCardColors()) {
        Column(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            content = content,
        )
    }
}

@Composable
internal fun Measurement(field: ReportField, tint: Color) {
    // Wrap the whole reading below its label if large text or a long weather description needs the room.
    FlowRow(
        Modifier.fillMaxWidth().semantics(mergeDescendants = true) {},
        horizontalArrangement = if (field.continuation) Arrangement.End else Arrangement.SpaceBetween,
    ) {
        if (field.label != null) {
            Text(
                field.label, Modifier.align(Alignment.CenterVertically).padding(end = 8.dp),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodyMedium,
            )
        }
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (field.icon != 0) {
                Icon(painterResource(field.icon), null, Modifier.size(22.dp).rotate(field.rotation), tint = tint)
            }
            Text(field.value, style = MaterialTheme.typography.bodyMedium)
        }
    }
}

@Composable
internal fun RawReport(
    type: String, text: String, expanded: Boolean, toggle: () -> Unit, copy: (String) -> Unit, share: (String) -> Unit,
    displayText: String = text,
) {
    Card(Modifier.fillMaxWidth(), colors = weatherCardColors()) {
        RawReportContent(type, text, expanded, toggle, copy, share, displayText)
    }
}

@Composable
internal fun RawReportContent(
    type: String, text: String, expanded: Boolean, toggle: () -> Unit, copy: (String) -> Unit, share: (String) -> Unit,
    displayText: String = text,
) {
    val tint = MaterialTheme.colorScheme.onSurfaceVariant
    Row(
        Modifier.fillMaxWidth().clickable(
            role = Role.Button, onClickLabel = if (expanded) "Collapse raw $type" else "Expand raw $type",
            onClick = toggle,
        ).padding(start = 16.dp, end = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text("Raw $type", Modifier.weight(1f).semantics { heading() }, style = MaterialTheme.typography.titleMedium)
        IconButton(onClick = { copy(text) }) {
            Icon(painterResource(R.drawable.ic_outline_content_copy_24), "Copy raw $type", tint = tint)
        }
        IconButton(onClick = { share(text) }) {
            Icon(painterResource(R.drawable.ic_outline_share_24), "Share raw $type", tint = tint)
        }
        Icon(
            painterResource(R.drawable.ic_outline_expand_more_24), null,
            Modifier.rotate(if (expanded) 180f else 0f), tint = tint,
        )
    }
    if (expanded) SelectionContainer {
        Text(
            displayText, Modifier.padding(start = 16.dp, end = 16.dp, bottom = 14.dp),
            style = MaterialTheme.typography.bodyMedium, fontFamily = FontFamily.Monospace,
        )
    }
}

@Suppress("UsePropertyAccessSyntax")
internal fun Context.copyReport(type: String, text: String) {
    getSystemService(ClipboardManager::class.java)
        .setPrimaryClip(ClipData.newPlainText(type, text))
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
        Toast.makeText(this, "$type copied", Toast.LENGTH_SHORT).show()
    }
}

internal fun Context.shareReport(type: String, text: String) {
    val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text)
    startActivity(Intent.createChooser(send, "Share $type"))
}
