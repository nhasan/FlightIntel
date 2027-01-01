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

package com.nadmm.airports.afd

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.nadmm.airports.afd.communications.Phone

@Composable
internal fun AirportOwnershipContent(ownership: AirportOwnership, wide: Boolean, dial: (String) -> Unit) {
    (val summary, val contacts, val shared) = ownership
    val line = MaterialTheme.colorScheme.outlineVariant
    if (summary.isNotEmpty()) {
        Text(
            summary, Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
            style = MaterialTheme.typography.bodyLarge,
        )
    }
    if (contacts.isEmpty() && shared == null) {
        Text(
            "No contacts listed", Modifier.padding(start = 16.dp, end = 16.dp, bottom = 12.dp),
            style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        return
    }
    if (summary.isNotEmpty()) HorizontalDivider(color = line)
    if (wide && contacts.size == 2) {
        DividedColumns {
            Row(Modifier.fillMaxWidth()) {
                for (contact in contacts) ContactDetails(contact, dial, Modifier.weight(1f))
            }
        }
    } else {
        for ([index, contact] in contacts.withIndex()) {
            if (index > 0) HorizontalDivider(color = line)
            ContactDetails(contact, dial)
        }
    }
    if (shared != null) {
        if (contacts.isNotEmpty()) HorizontalDivider(color = line)
        ContactDetails(shared, dial)
    }
}

@Composable
private fun ContactDetails(contact: AirportContact, dial: (String) -> Unit, modifier: Modifier = Modifier) {
    val number = contact.dial
    val details = contact.name.isNotEmpty() || contact.address.isNotEmpty() || contact.remarks.isNotEmpty()
    ListItem(
        modifier = modifier.heightIn(min = if (number == null) 36.dp else 48.dp),
        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
        contentPadding = PaddingValues(horizontal = 16.dp),
        supportingContent = if (details) { { ContactAddress(contact) } } else null,
    ) {
        FlowRow(
            Modifier.fillMaxWidth().padding(vertical = if (number == null) 8.dp else 0.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            itemVerticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                contact.role, Modifier.padding(end = 12.dp).semantics { heading() },
                style = MaterialTheme.typography.titleSmall,
            )
            if (number != null) {
                Surface(
                    onClick = { dial(number) },
                    modifier = Modifier.heightIn(min = 48.dp).semantics {
                        role = Role.Button
                        onClick(label = "Dial ${contact.phone}", action = null)
                    },
                    color = Color.Transparent,
                ) { Phone(contact.phone, callable = true) }
            } else if (contact.phone.isNotEmpty()) {
                Phone(contact.phone, callable = false)
            }
        }
    }
}

@Composable
private fun ContactAddress(contact: AirportContact) {
    val secondary = MaterialTheme.colorScheme.onSurfaceVariant
    SelectionContainer {
        Column(Modifier.padding(bottom = 12.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            if (contact.name.isNotEmpty()) {
                Text(
                    contact.name, style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.Medium, color = MaterialTheme.colorScheme.onSurface,
                )
            }
            if (contact.address.isNotEmpty()) {
                Text(contact.address, style = MaterialTheme.typography.bodyMedium, color = secondary)
            }
            if (contact.remarks.isNotEmpty()) {
                Column(Modifier.padding(top = 4.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    for (remark in contact.remarks) RemarkRow(remark, secondary)
                }
            }
        }
    }
}
