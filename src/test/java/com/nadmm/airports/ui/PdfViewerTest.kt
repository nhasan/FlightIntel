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

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class PdfViewerTest {
    @get:Rule val folder = TemporaryFolder()

    @Test fun fileChecksDistinguishStorageFromMissingOrIncompleteFiles() {
        val pdf = folder.root.resolve("handbook.pdf")
        assertEquals(PdfIssue.STORAGE, pdfIssue(null, pdf))
        assertEquals(PdfIssue.FILE, pdfIssue(folder.root, pdf))
        pdf.writeText("%PDF-1.7\nIncomplete")
        assertEquals(PdfIssue.FILE, pdfIssue(folder.root, pdf))
        pdf.appendText("\n%%EOF")
        assertNull(pdfIssue(folder.root, pdf))
    }

    @Test fun onlyAMissingViewerOffersAnExternalAction() {
        assertEquals("Find a viewer", PdfIssue.VIEWER.confirmLabel)
        assertEquals("Cancel", PdfIssue.VIEWER.dismissLabel)
        for (issue in PdfIssue.entries - PdfIssue.VIEWER) {
            assertEquals("Close", issue.confirmLabel)
            assertNull(issue.dismissLabel)
            assertNull(issue.confirm { error("Closing $issue must not launch $it") })
        }
    }

    @Test fun findingAViewerStopsAtTheFirstSuccessfulLaunch() {
        val launches = mutableListOf<String>()
        val market = "market://search?q=pdf%20viewer&c=apps"
        val web = "https://play.google.com/store/search?q=pdf%20viewer&c=apps"
        assertNull(PdfIssue.VIEWER.confirm { launches.add(it) })
        assertEquals(listOf(market), launches)
        launches.clear()
        assertNull(PdfIssue.VIEWER.confirm { launches.add(it) && it == web })
        assertEquals(listOf(market, web), launches)
        launches.clear()
        assertEquals(PdfIssue.STORE, PdfIssue.VIEWER.confirm { !launches.add(it) })
        assertEquals(listOf(market, web), launches)
    }
}
