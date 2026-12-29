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

package com.nadmm.airports.checklists

import com.nadmm.airports.checklists.list.ChecklistListViewModel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ChecklistFormatTest {
    private val sample = """
        # N12345 Cessna 172S
        > Club aircraft
        > From the 1998 POH

        == Normal
        ## Preflight
        Fuel quantity -- CHECK
        Oil -- 6-8 QTS
        // Walk around clockwise
        Fuel sumps -- DRAIN AND CHECK

        ## Before Start
        Seat belts -- SECURE
        Brakes

        == Emergency
        ## Engine Failure After Takeoff
        ! Airspeed -- 68 KIAS
        !Mixture -- IDLE CUTOFF
        Flaps -- AS REQUIRED
    """.trimIndent()

    private fun parse(text: String): Checklist {
        val result = ChecklistFormat.parse(text)
        assertTrue("errors: ${result.errors}", result.errors.isEmpty())
        return result.checklist!!
    }

    private fun errors(text: String): List<String> {
        val result = ChecklistFormat.parse(text)
        assertNull(result.checklist)
        return result.errors.map { it.toString() }
    }

    @Test
    fun readsNameNoteSectionsAndItems() {
        val checklist = parse(sample)
        assertEquals("N12345 Cessna 172S", checklist.name)
        assertEquals("Club aircraft\nFrom the 1998 POH", checklist.note)
        assertEquals(listOf("Preflight", "Before Start", "Engine Failure After Takeoff"),
            checklist.sections.map { it.name })
        assertEquals(listOf(SectionKind.NORMAL, SectionKind.NORMAL, SectionKind.EMERGENCY),
            checklist.sections.map { it.kind })
        val preflight = checklist.sections[0].items
        assertEquals(3, preflight.size)
        assertEquals(ChecklistItem("Oil", "6-8 QTS", false), preflight[1])
    }

    @Test
    fun itemsCanHaveNoResponseAndCanBeMemoryItems() {
        val checklist = parse(sample)
        assertEquals(ChecklistItem("Brakes", "", false), checklist.sections[1].items[1])
        val emergency = checklist.sections[2].items
        assertEquals(ChecklistItem("Airspeed", "68 KIAS", true), emergency[0])
        assertEquals(ChecklistItem("Mixture", "IDLE CUTOFF", true), emergency[1])
        assertEquals(false, emergency[2].memory)
    }

    @Test
    fun acceptsDotsAndEllipsesAsSeparators() {
        val items = parse("# X\n## S\nFuel selector........BOTH\nMixture … RICH\nFlaps ...UP")
            .sections.single().items
        assertEquals(ChecklistItem("Fuel selector", "BOTH", false), items[0])
        assertEquals(ChecklistItem("Mixture", "RICH", false), items[1])
        assertEquals(ChecklistItem("Flaps", "UP", false), items[2])
    }

    @Test
    fun sectionsBeforeAnyTabAreNormal() {
        val checklist = parse("# X\n## Run-up\nMags -- CHECK")
        assertEquals(SectionKind.NORMAL, checklist.sections.single().kind)
    }

    @Test
    fun tabNamesIgnoreCase() {
        val checklist = parse("# X\n== EMERGENCY\n## Fire\nFuel -- OFF")
        assertEquals(SectionKind.EMERGENCY, checklist.sections.single().kind)
    }

    @Test
    fun emptySectionsAreKept() {
        val checklist = parse("# X\n## Preflight\n## Before Start\nBelts -- ON")
        assertEquals(0, checklist.sections[0].items.size)
        assertEquals(1, checklist.sections[1].items.size)
    }

    @Test
    fun writesTextThatReadsBackTheSame() {
        val checklist = parse(sample)
        assertEquals(checklist, parse(ChecklistFormat.write(checklist)))
    }

    @Test
    fun writesTheTabBeforeEachChangeOfTab() {
        val text = ChecklistFormat.write(parse("# X\n## A\nOne\n== Emergency\n## B\nTwo\n== Normal\n## C\nThree"))
        assertEquals(2, Regex("== Normal").findAll(text).count())
        assertEquals(1, Regex("== Emergency").findAll(text).count())
    }

    @Test
    fun reportsAMissingName() {
        assertEquals(listOf("Line 1: Start with the checklist's name, such as # N12345 Cessna 172S"),
            errors("## Preflight\nFuel -- CHECK"))
    }

    @Test
    fun reportsItemsOutsideASection() {
        assertEquals(listOf("Line 2: An item has to be in a section; start one with ##"),
            errors("# X\nFuel -- CHECK\n## Preflight\nOil -- CHECK"))
    }

    @Test
    fun reportsBadLinesWithTheirNumbers() {
        assertEquals(
            listOf(
                "Line 2: The checklist already has a name",
                "Line 3: Use == Normal or == Emergency",
                "Line 4: A section needs a name after ##",
                "Line 6: An item needs something to check before the --",
            ),
            errors("# X\n# Y\n== Abnormal\n##\n## S\n-- CHECK")
        )
    }

    @Test
    fun theExampleChecklistReadsCleanly() {
        // Unit tests run from the module's folder
        val text = java.io.File("src/main/assets/${ChecklistListViewModel.EXAMPLE_ASSET}").readText()
        val checklist = parse(text)
        assertEquals("Example: Cessna 172S", checklist.name)
        assertTrue(checklist.note.contains("POH"))
        assertTrue(checklist.sections.any { it.kind == SectionKind.NORMAL })
        assertTrue(checklist.sections.any { it.kind == SectionKind.EMERGENCY })
        assertTrue(checklist.sections.flatMap { it.items }.any { it.memory })
        assertEquals(checklist, parse(ChecklistFormat.write(checklist)))
    }

    @Test
    fun reportsAChecklistWithNoSections() {
        assertEquals(listOf("Line 2: Add a section, starting with ##"), errors("# X\n> Note"))
    }
}
