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

import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.Card
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withLink
import androidx.compose.ui.unit.dp
import androidx.core.graphics.drawable.toBitmap
import com.nadmm.airports.R
import com.nadmm.airports.ui.ExpandableSection
import com.nadmm.airports.ui.facilityCardColors

@Composable
internal fun AppIcon(modifier: Modifier) {
    val context = LocalContext.current
    // Render the adaptive launcher icon with the same mask as the system.
    val icon = remember(context) { context.applicationInfo.loadIcon(context.packageManager).toBitmap().asImageBitmap() }
    Image(icon, contentDescription = null, modifier = modifier)
}

@Composable
internal fun InformationCard(title: String? = null, content: @Composable () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        if (title != null) {
            Text(title, Modifier.semantics { heading() }, style = MaterialTheme.typography.titleMedium)
        }
        Card(Modifier.fillMaxWidth(), colors = facilityCardColors()) { content() }
    }
}

@Composable
internal fun RowDivider() {
    HorizontalDivider(Modifier.padding(horizontal = 16.dp))
}

@Composable
internal fun LinkRow(label: String, detail: String? = null, open: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = open)
            .heightIn(min = 52.dp).padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(Modifier.weight(1f)) {
            Text(label, style = MaterialTheme.typography.bodyLarge)
            if (detail != null) {
                Text(detail, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        Icon(
            painterResource(R.drawable.ic_outline_open_in_new_24), null,
            Modifier.size(20.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

// Keep these states outside the layout branches so a change in column count preserves each section.
@Composable
internal fun rememberExpansion() = rememberSaveable { mutableStateOf(false) }

@Composable
internal fun InformationSection(title: String, expanded: MutableState<Boolean>, content: @Composable () -> Unit) {
    ExpandableSection(title, expanded.value, { expanded.value = !expanded.value }, content = content)
}

@Composable
internal fun NoticeText(paragraphs: List<Paragraph>) {
    SelectionContainer {
        Column(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            for (paragraph in paragraphs) {
                Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    paragraph.title?.let {
                        Text(it, Modifier.semantics { heading() }, style = MaterialTheme.typography.titleSmall)
                    }
                    Text(paragraph.text, style = MaterialTheme.typography.bodyMedium)
                }
            }
        }
    }
}

@Composable
internal fun LicenseText(links: AboutLinks) {
    val url = AboutContent.LICENSE
    val linkStyle = TextLinkStyles(
        style = SpanStyle(color = MaterialTheme.colorScheme.primary, textDecoration = TextDecoration.Underline),
    )
    SelectionContainer {
        Column(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            for (paragraph in AboutContent.license) {
                val notice = buildAnnotatedString {
                    append(paragraph.substringBefore(url))
                    if (url in paragraph) {
                        withLink(LinkAnnotation.Url(url, linkStyle) { links.open(url) }) { append(url) }
                        append(paragraph.substringAfter(url))
                    }
                }
                Text(notice, style = MaterialTheme.typography.bodyMedium)
            }
        }
    }
}
