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
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import com.nadmm.airports.R

@Composable
internal fun DisclaimerScreen(decide: (Boolean) -> Unit) {
    val links = rememberAboutLinks()
    val privacy = rememberExpansion()
    val license = rememberExpansion()
    Scaffold(
        contentWindowInsets = WindowInsets.safeDrawing,
        bottomBar = { DecisionBar(decide) },
        snackbarHost = { SnackbarHost(links.snackbar) },
    ) { padding ->
        Column(
            Modifier.fillMaxSize().padding(padding).consumeWindowInsets(padding)
                .verticalScroll(rememberScrollState()).padding(vertical = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            AppIcon(Modifier.size(56.dp))
            Text(
                stringResource(R.string.app_name), Modifier.padding(top = 6.dp, bottom = 16.dp),
                style = MaterialTheme.typography.titleLarge,
            )
            Column(
                Modifier.widthIn(max = 680.dp).fillMaxWidth().padding(horizontal = 16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                InformationCard("Disclaimer") { NoticeText(AboutContent.disclaimer) }
                InformationCard {
                    InformationSection("Privacy", privacy) { NoticeText(AboutContent.privacy) }
                    RowDivider()
                    InformationSection("License", license) {
                        LicenseText(links)
                        RowDivider()
                        LinkRow("Source code on GitHub") { links.open(AboutContent.SOURCE) }
                    }
                }
            }
        }
    }
}

@Composable
private fun DecisionBar(decide: (Boolean) -> Unit) {
    val agree = stringResource(R.string.agree)
    val disagree = stringResource(R.string.disagree)
    val measure = rememberTextMeasurer()
    val style = MaterialTheme.typography.labelLarge
    val labelWidth = maxOf(measure.measure(agree, style).size.width, measure.measure(disagree, style).size.width)
    val rowWidth = with(LocalDensity.current) { 2 * (labelWidth + 48.dp.roundToPx()) + 12.dp.roundToPx() }
    Surface(color = MaterialTheme.colorScheme.surfaceContainer) {
        Column(
            Modifier.fillMaxWidth()
                .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom)),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            BoxWithConstraints(Modifier.widthIn(max = 680.dp).fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)) {
                val spacing = Arrangement.spacedBy(12.dp)
                val buttons: @Composable (Modifier) -> Unit = { modifier ->
                    OutlinedButton(onClick = { decide(false) }, modifier = modifier) { Text(disagree) }
                    Button(onClick = { decide(true) }, modifier = modifier) { Text(agree) }
                }
                if (constraints.maxWidth >= rowWidth) {
                    Row(horizontalArrangement = spacing) { buttons(Modifier.weight(1f)) }
                } else {
                    Column(verticalArrangement = spacing) { buttons(Modifier.fillMaxWidth()) }
                }
            }
        }
    }
}
