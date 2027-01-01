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

import android.app.Application
import com.nadmm.airports.checklists.editor.ChecklistDraftStore
import com.nadmm.airports.data.DatabaseManager
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/** Enqueue before returning to the UI. Leaving a page cancels the waiter, never an accepted write. */
internal class ChecklistQueue(scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)) {
    private val work = Channel<() -> Unit>(Channel.UNLIMITED)

    init {
        scope.launch { for (action in work) action() }
    }

    fun <T> submit(action: () -> T): Deferred<T> {
        val result = CompletableDeferred<T>()
        work.trySend {
            try {
                result.complete(action())
            } catch (failure: Exception) {
                result.completeExceptionally(failure)
            }
        }.getOrThrow()
        return result
    }
}

/** Accessed on the queue only. A later tap supersedes a failed write to the same item. */
internal class ChecklistWrites(private val persist: (Map<Long, Boolean>) -> Unit) {
    private val pending = mutableMapOf<Long, Map<Long, Boolean>>()
    private val _failed = MutableStateFlow<Set<Long>>(emptySet())
    val failed = _failed.asStateFlow()

    fun pendingFor(id: Long) = pending[id].orEmpty()

    fun save(id: Long, changes: Map<Long, Boolean> = emptyMap()) {
        val values = pendingFor(id) + changes
        if (values.isEmpty()) return
        try {
            persist(values)
            forget(id)
        } catch (e: Exception) {
            pending[id] = values
            _failed.value = pending.keys.toSet()
            throw e
        }
    }

    fun forget(id: Long) {
        if (pending.remove(id) != null) _failed.value = pending.keys.toSet()
    }
}

/** One application-owned queue orders progress, edits and the reads that follow them. */
internal class ChecklistRepository(private val application: Application) {
    private val queue = ChecklistQueue()
    private val store get() = ChecklistStore(DatabaseManager.instance(application).userDataDb)
    private val writes = ChecklistWrites { store.setChecked(it) }
    val failed = writes.failed
    @Volatile var revision = 0L
        private set
    val drafts = ChecklistDraftStore { application.noBackupFilesDir.resolve("checklist-drafts") }

    suspend fun list() = queue.submit { store.list() }.await()

    suspend fun load(id: Long) = queue.submit { store.load(id)?.applyChecks(writes.pendingFor(id)) }.await()

    suspend fun text(id: Long) = queue.submit { store.text(id) }.await()

    fun record(id: Long, changes: Map<Long, Boolean>) {
        queue.submit { writes.save(id, changes) }
    }

    suspend fun retry(id: Long) = queue.submit { writes.save(id) }.await()

    suspend fun save(id: Long?, checklist: Checklist) = queue.submit {
        if (id != null) writes.save(id)
        store.save(id, checklist).also { revision++ }
    }.await()

    suspend fun duplicate(id: Long) = queue.submit { store.duplicate(id) }.await()

    suspend fun delete(id: Long) = queue.submit {
        store.delete(id)
        writes.forget(id)
    }.await()

    suspend fun addExample(asset: String) = queue.submit {
        val text = application.assets.open(asset).bufferedReader().use { it.readText() }
        val example = ChecklistFormat.parse(text).checklist ?: return@submit null
        val db = store
        db.list().firstOrNull { it.name == example.name }?.id ?: db.save(null, example)
    }.await()
}
