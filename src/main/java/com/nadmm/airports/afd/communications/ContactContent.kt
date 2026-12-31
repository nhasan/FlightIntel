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

package com.nadmm.airports.afd.communications

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.material3.Card
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.nadmm.airports.R
import com.nadmm.airports.afd.SectionHeading
import com.nadmm.airports.afd.SectionPair
import com.nadmm.airports.ui.facilityCardColors

internal fun LazyListScope.contactContent(
    data: Communications, wide: Boolean, expanded: MutableState<Set<String>>, dial: (String) -> Unit,
) {
    val airport = data.contacts[ContactSection.AIRPORT]
    val control = data.contacts[ContactSection.ATC]
    val fss = data.contacts[ContactSection.FLIGHT_SERVICE]
    val alongside = wide && airport != null && control != null
    item("offices") {
        SectionPair(alongside, first = {
            airport?.let { ContactCard(ContactSection.AIRPORT, it, dial) }
            if (alongside && data.clearance.isNotEmpty()) ClearanceCard(data.clearance, dial)
            if (alongside && fss != null) ContactCard(ContactSection.FLIGHT_SERVICE, fss, dial)
        }) {
            control?.let { ContactCard(ContactSection.ATC, it, dial) }
            if (!alongside && data.clearance.isNotEmpty()) ClearanceCard(data.clearance, dial)
            if (!alongside && fss != null) ContactCard(ContactSection.FLIGHT_SERVICE, fss, dial)
        }
    }
    data.contacts[ContactSection.REGIONAL]?.let { contacts ->
        item("regional") {
            AdditionalCard(ContactSection.REGIONAL.title, contacts.size, expanded) {
                ContactRows(contacts, dial)
                Text(
                    "Outside business hours, facilities can be reached through the regional duty officer.",
                    Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun ContactCard(section: ContactSection, contacts: List<Contact>, dial: (String) -> Unit) {
    SectionHeading(section.title)
    Card(Modifier.fillMaxWidth(), colors = facilityCardColors()) { ContactRows(contacts, dial) }
}

@Composable
internal fun ContactRows(contacts: List<Contact>, dial: (String) -> Unit, minInlineWidth: Dp = 320.dp) {
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val narrow = maxWidth < minInlineWidth * LocalDensity.current.fontScale.coerceAtLeast(1f)
        Column {
            for ([index, contact] in contacts.withIndex()) {
                if (index > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                val stacked = narrow || contact.phone.length > 17
                val phone = contact.phone.takeIf { it.isNotBlank() }?.let { text ->
                    @Composable {
                        val layout = if (stacked) Modifier.fillMaxWidth().padding(top = 4.dp) else Modifier
                        Phone(text, contact.dial != null, layout)
                    }
                }
                ListItem(
                    modifier = Modifier.dialAction(contact.phone, contact.dial, dial).heightIn(min = 52.dp),
                    colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    trailingContent = phone.takeUnless { stacked },
                    supportingContent = phone.takeIf { stacked },
                ) { Roles(contact.roles) }
            }
        }
    }
}

@Composable
private fun Roles(roles: List<ContactRole>) {
    Column {
        for ([detail, shared] in roles.groupBy { it.detail }) {
            val labels = shared.joinToString(if (detail.isBlank()) " / " else "\n") { it.label }
            Text(labels, style = MaterialTheme.typography.bodyMedium)
            if (detail.isNotBlank()) {
                Text(
                    detail, style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

internal fun Modifier.dialAction(phone: String, number: String?, dial: (String) -> Unit): Modifier =
    if (number == null) this else clickable(role = Role.Button, onClickLabel = "Dial $phone") { dial(number) }
        .heightIn(min = 48.dp)

@Composable
internal fun Phone(text: String, callable: Boolean, modifier: Modifier = Modifier) {
    Row(
        modifier, verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.End),
    ) {
        if (callable) {
            Icon(
                painterResource(R.drawable.ic_outline_phone_16), null, Modifier.size(16.dp),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Text(
            text, style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.End,
            color = MaterialTheme.colorScheme.onSurface,
        )
    }
}

@Composable
private fun ClearanceCard(instructions: List<ClearanceInstruction>, dial: (String) -> Unit) {
    SectionHeading("Clearance delivery")
    Card(Modifier.fillMaxWidth(), colors = facilityCardColors()) {
        for ([index, entry] in instructions.withIndex()) {
            if (index > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            if (entry.contact != null) {
                ContactRows(listOf(entry.contact), dial)
                continue
            }
            Text(
                entry.text, Modifier.padding(start = 16.dp, end = 16.dp, top = 12.dp),
                style = MaterialTheme.typography.bodyMedium,
            )
            for (phone in entry.phones) {
                val number = dialNumber(phone) ?: continue
                ListItem(
                    modifier = Modifier.dialAction(phone, number, dial),
                    colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                    contentPadding = PaddingValues(horizontal = 16.dp),
                ) { Phone(phone, true, Modifier.fillMaxWidth()) }
            }
        }
    }
}
