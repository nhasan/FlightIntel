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

package com.nadmm.airports.aeronav

internal enum class ProcedureFileState { MISSING, QUEUED, DOWNLOADING, SAVED, FAILED }

/**
 * Only one transfer runs at a time. A tap moves that file to the front of the waiting list.
 * The last tap owns the one pending viewer request, whether the transfer started individually or in a batch.
 */
internal data class ProcedureDownloads(
    val saved: Map<String, String> = emptyMap(),
    val failed: Set<String> = emptySet(),
    val active: String? = null,
    val waiting: List<String> = emptyList(),
    val total: Int = 0,
    val stopping: Boolean = false,
    val requested: ProcedureChart? = null,
    val retryBatch: Boolean = false,
) {
    val bulk get() = total > 0
    val done get() = if (bulk) total - waiting.size - 1 else 0
    val removable get() = saved.keys.filterNot { it.isSharedLegend() }
    val viewer get() = requested?.takeIf { it.pdfName in saved }

    fun status(name: String) = when (name) {
        in saved -> ProcedureFileState.SAVED
        active -> ProcedureFileState.DOWNLOADING
        in waiting -> ProcedureFileState.QUEUED
        in failed -> ProcedureFileState.FAILED
        else -> ProcedureFileState.MISSING
    }

    fun request(chart: ProcedureChart): ProcedureDownloads {
        val name = chart.pdfName
        return when {
            chart.deleted -> this
            name in saved || name == active -> copy(requested = chart)
            stopping -> this
            active == null -> copy(active = name, requested = chart)
            else -> copy(
                waiting = listOf(name) + (waiting - name), requested = chart,
                total = if (bulk && name !in waiting) total + 1 else total,
            )
        }
    }

    /** A newer tap, a changed file or a second callback invalidates a pending launch. */
    fun consume(chart: ProcedureChart, path: String): ProcedureDownloads? =
        if (viewer == chart && saved[chart.pdfName] == path) copy(requested = null) else null

    /** Reconcile the idle queue with files found when returning to the same catalog. */
    fun inspected(files: Map<String, String>, catalogSize: Int) = copy(
        saved = files, failed = failed - files.keys,
        requested = viewer?.takeIf { files[it.pdfName] == saved[it.pdfName] },
        retryBatch = retryBatch && files.size < catalogSize,
    )

    fun downloadAll(files: List<String>): ProcedureDownloads {
        if (active != null) return this
        val missing = files.distinct().filterNot { it in saved }
        if (missing.isEmpty()) return this
        return copy(active = missing.first(), waiting = missing.drop(1), total = missing.size)
    }

    /** Finish the file in flight, keeping previous successes and discarding unstarted work. */
    fun stop() = if (!bulk || stopping) this else copy(
        stopping = true, waiting = emptyList(), total = done + 1,
        requested = requested?.takeIf { it.pdfName == active || it.pdfName in saved },
    )

    fun interrupted() = ProcedureDownloads(saved, failed, requested = viewer, retryBatch = retryBatch || bulk)

    fun completed(name: String, path: String?): ProcedureDownloads {
        if (active != name) return this
        val more = waiting.isNotEmpty()
        val failures = if (path == null) failed + name else failed - name
        return copy(
            saved = if (path == null) saved else saved + (name to path),
            failed = failures, retryBatch = failures.isNotEmpty() && (retryBatch || bulk && path == null),
            active = waiting.firstOrNull(), waiting = waiting.drop(1),
            total = if (more) total else 0, stopping = false,
            requested = requested?.takeUnless { it.pdfName == name && path == null },
        )
    }
}
