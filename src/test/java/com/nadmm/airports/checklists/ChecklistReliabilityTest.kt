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

import com.nadmm.airports.checklists.editor.ChecklistDraftStore
import com.nadmm.airports.checklists.editor.Validation
import com.nadmm.airports.checklists.editor.lineSelection
import java.io.IOException
import java.util.UUID
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class ChecklistReliabilityTest {
    @get:Rule val temp = TemporaryFolder()

    @Test fun abandonedWaiterCannotCancelAnAcceptedWriteOrLetLaterReadsPassIt() = runBlocking {
        val scope = CoroutineScope(Dispatchers.IO)
        val gate = CountDownLatch(1)
        try {
            val queue = ChecklistQueue(scope)
            val events = mutableListOf<String>()
            val first = queue.submit {
                check(gate.await(5, TimeUnit.SECONDS))
                events += "check"
            }
            first.cancel()
            val second = queue.submit { events += "reset" }
            val read = queue.submit { events.toList() }
            gate.countDown()
            assertEquals(listOf("check", "reset"), read.await())
            assertTrue(second.isCompleted)
        } finally {
            gate.countDown()
            scope.cancel()
        }
    }

    @Test fun failedTapsCoalesceWithNewValuesAndRetryOnlyTheAffectedChecklist() {
        var fail = true
        val persisted = mutableMapOf<Long, Boolean>()
        val writes = ChecklistWrites {
            if (fail) throw IOException("no space")
            persisted.putAll(it)
        }
        assertThrows(IOException::class.java) { writes.save(1, mapOf(11L to true, 12L to true)) }
        assertThrows(IOException::class.java) { writes.save(2, mapOf(15L to false)) }
        assertEquals(setOf(1L, 2L), writes.failed.value)
        fail = false
        writes.save(1, mapOf(12L to false))
        assertEquals(setOf(2L), writes.failed.value)
        assertEquals(mapOf(11L to true, 12L to false), persisted)
        writes.save(2)
        assertFalse(persisted.getValue(15))
        assertTrue(writes.failed.value.isEmpty())
    }

    @Test fun privateDraftSurvivesReopeningAndDiscardFollowsPendingWrites() = runBlocking {
        val key = UUID.randomUUID().toString()
        val dir = temp.newFolder()
        val drafts = ChecklistDraftStore { dir }
        val text = "Large file\n".repeat(95000)
        drafts.write(key, text).await()
        assertEquals(text, ChecklistDraftStore { dir }.read(key))
        drafts.write(key, "changed")
        drafts.discard(key)
        assertNull(drafts.read(key))
        assertTrue(dir.listFiles().orEmpty().isEmpty())
    }

    @Test fun failedReplacementLeavesTheLastReadableDraft() = runBlocking {
        val key = UUID.randomUUID().toString()
        val dir = temp.newFolder()
        val drafts = ChecklistDraftStore { dir }
        drafts.write(key, "initial").await()
        val blocked = dir.resolve("$key.tmp")
        assertTrue(blocked.mkdir())
        blocked.resolve("child").writeText("test")
        val error = runCatching { drafts.write(key, "modified").await() }.exceptionOrNull()
        assertTrue(error is IOException)
        assertEquals("initial", drafts.read(key))
    }

    @Test fun syntaxProblemsSelectTheReportedLineWithAnyCommonLineEnding() {
        for (ending in listOf("\n", "\r", "\r\n")) {
            val text = listOf("# Name", "## Start", "OK", "== Unexpected", "##").joinToString(ending)
            val result = Validation.check(text)
            assertNull(result.preview)
            assertEquals(listOf(4, 5), result.errors.map { it.line })
            val selections = result.errors.map { error ->
                val range = lineSelection(text, error.line)
                text.substring(range.start, range.end)
            }
            assertEquals(listOf("== Unexpected", "##"), selections)
        }
    }

    @Test fun previewReadsBothKindsWithoutProgress() {
        val result = Validation.check("# Test\n## A\nFirst\n== Emergency\n## B\n! Second")
        assertEquals("2 sections · 2 items", result.summary)
        assertTrue(result.errors.isEmpty())
        val preview = requireNotNull(result.preview)
        assertTrue(preview.checkedItems().isEmpty())
        assertTrue(preview.sections.last().items.single().item.memory)
        assertNull(Validation.check("   ").preview)
    }
}
