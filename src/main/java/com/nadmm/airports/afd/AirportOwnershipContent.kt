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

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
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
    val secondary = MaterialTheme.colorScheme.onSurfaceVariant
    val number = contact.dial
    Column(modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
        FlowRow(
            Modifier.fillMaxWidth().padding(vertical = if (number == null) 8.dp else 0.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            itemVerticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                contact.role, Modifier.padding(end = 12.dp).semantics { heading() },
                style = MaterialTheme.typography.titleSmall,
            )
            if (contact.phone.isNotEmpty()) {
                val action = if (number == null) Modifier else {
                    Modifier.clickable(role = Role.Button, onClickLabel = "Dial " + contact.phone) { dial(number) }
                        .heightIn(min = 48.dp)
                }
                Phone(contact.phone, number != null, action)
            }
        }
        if (contact.name.isNotEmpty() || contact.address.isNotEmpty() || contact.remarks.isNotEmpty()) {
            SelectionContainer {
                Column(Modifier.padding(bottom = 12.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    if (contact.name.isNotEmpty()) {
                        Text(contact.name, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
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
    }
}
