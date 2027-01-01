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

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import com.nadmm.airports.Application
import com.nadmm.airports.R
import com.nadmm.airports.ui.FeedbackHost
import com.nadmm.airports.ui.ToolbarNavigationIcon
import com.nadmm.airports.ui.facilityCardColors
import com.nadmm.airports.ui.screenLayout

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun AboutScreen(back: () -> Unit) {
    val version = Application.installedVersion
    val links = rememberAboutLinks()
    val scroll = rememberLazyListState()
    val helpScroll = rememberScrollState()
    val behavior = TopAppBarDefaults.pinnedScrollBehavior()
    val sources = rememberExpansion()
    val privacy = rememberExpansion()
    val disclaimer = rememberExpansion()
    val license = rememberExpansion()
    Scaffold(
        modifier = Modifier.nestedScroll(behavior.nestedScrollConnection),
        contentWindowInsets = WindowInsets.safeDrawing,
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.about)) },
                navigationIcon = {
                    ToolbarNavigationIcon(onClick = back)
                },
                scrollBehavior = behavior,
            )
        },
        snackbarHost = { FeedbackHost(links.feedback) },
    ) { padding ->
        BoxWithConstraints(Modifier.fillMaxSize().padding(padding).consumeWindowInsets(padding)) {
            val wide = screenLayout.fitsTwoColumns(maxWidth)
            Row(Modifier.fillMaxSize().padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                if (wide) {
                    AppDetails(version, links, Modifier.weight(1f).verticalScroll(helpScroll).padding(vertical = 8.dp))
                }
                LazyColumn(Modifier.weight(1f), state = scroll, contentPadding = PaddingValues(bottom = 12.dp)) {
                    // Keep the same list indices when Help moves to its own column on rotation.
                    item("help") {
                        Spacer(Modifier.height(8.dp))
                        if (!wide) AppDetails(version, links, Modifier.padding(bottom = 14.dp))
                    }
                    item("data") {
                        InformationCard("About the data") {
                            InformationSection("Data sources", sources) { DataSources(links) }
                            RowDivider()
                            InformationSection("Privacy", privacy) { NoticeText(AboutContent.privacy) }
                            RowDivider()
                            InformationSection("Disclaimer", disclaimer) { NoticeText(AboutContent.disclaimer) }
                        }
                    }
                    item("open-source") {
                        Spacer(Modifier.height(14.dp))
                        InformationCard("Open source") {
                            LinkRow("Source code") { links.open(AboutContent.SOURCE) }
                            RowDivider()
                            InformationSection("GNU GPL v3 or later", license) { LicenseText(links) }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AppDetails(version: AppVersion, links: AboutLinks, modifier: Modifier) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(14.dp)) {
        VersionCard(version, links)
        InformationCard("Help & feedback") {
            LinkRow("User Guide") { links.open(AboutContent.GUIDE) }
            RowDivider()
            LinkRow("Report an issue") { links.open(AboutContent.ISSUES) }
            RowDivider()
            LinkRow("Contact developer", AboutContent.EMAIL) { links.contact(version) }
            RowDivider()
            LinkRow("Rate FlightIntel", open = links::rate)
        }
    }
}

@Composable
private fun VersionCard(version: AppVersion, links: AboutLinks) {
    Card(
        onClick = { links.copy("App version", version.description) },
        modifier = Modifier.fillMaxWidth().semantics {
            role = Role.Button
            onClick(label = "Copy version and build number", action = null)
        },
        colors = facilityCardColors(),
    ) {
        BoxWithConstraints(Modifier.fillMaxWidth().padding(16.dp)) {
            val name = stringResource(R.string.app_name)
            val styles = MaterialTheme.typography
            val measure = rememberTextMeasurer()
            val textWidth = maxOf(
                measure.measure(name, styles.titleLarge).size.width,
                measure.measure(version.label, styles.bodyMedium).size.width,
                measure.measure(AboutContent.AUTHOR, styles.bodyMedium).size.width,
            )
            val icon = 64.dp
            val copy = 20.dp
            val gap = 14.dp
            val showIcon = maxWidth >= with(LocalDensity.current) { textWidth.toDp() } + icon + copy + gap * 2
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(gap)) {
                if (showIcon) AppIcon(Modifier.size(icon))
                Column(Modifier.weight(1f)) {
                    Text(name, style = styles.titleLarge)
                    Text(version.label, style = styles.bodyMedium)
                    Text(AboutContent.AUTHOR, style = styles.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Icon(
                    painterResource(R.drawable.ic_outline_content_copy_24), null,
                    Modifier.size(copy), tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun DataSources(links: AboutLinks) {
    for (source in AboutContent.sources) {
        LinkRow(source.name, source.attribution) { links.open(source.url) }
        RowDivider()
    }
    Text(
        "${AboutContent.INDEPENDENCE} Always check official sources before flight.",
        Modifier.padding(16.dp), style = MaterialTheme.typography.bodyMedium,
    )
}
